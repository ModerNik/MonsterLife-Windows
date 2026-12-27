package monsterlife;

import com.github.unidbg.AbstractEmulator;
import com.github.unidbg.Emulator;
import com.github.unidbg.arm.backend.Backend;
import com.github.unidbg.thread.Task;
import com.github.unidbg.thread.ThreadTask;
import com.github.unidbg.thread.ThreadContextSwitchException;
import com.github.unidbg.thread.Waiter;
import com.github.unidbg.signal.SignalTask;
import java.util.function.BooleanSupplier;
import java.util.concurrent.TimeUnit;

/** Safe-point service of cooperative guest threads. This is not a preemptive CPU deadline. */
public final class GuestThreadPump {
    private final Emulator<?> emulator;
    private final GuestThreadPriorities priorities;
    private final Thread owner=Thread.currentThread();
    private boolean pumping;
    public GuestThreadPump(Emulator<?> emulator){
        this(emulator,new GuestThreadPriorities(emulator));
    }
    public GuestThreadPump(Emulator<?> emulator,GuestThreadPriorities priorities){
        if(!emulator.is32Bit()||!emulator.getBackend().getClass().getName().contains("Dynarmic"))
            throw new IllegalArgumentException("Pinned ARM32 Dynarmic runtime required");
        this.emulator=emulator;this.priorities=priorities;
    }
    public record Result(int tasksBefore,int tasksAfter,long elapsedNanos,boolean ran){}
    public Result pump(long budgetMillis){
        if(budgetMillis<1||budgetMillis>1000)throw new IllegalArgumentException("Cooperative budget must be 1..1000 ms");
        if(Thread.currentThread()!=owner)throw new IllegalStateException("Guest execution must stay on its owner host thread");
        StartupTrace.check();
        var dispatcher=emulator.getThreadDispatcher();
        if(pumping||emulator.isRunning()||dispatcher.getRunningTask()!=null)
            throw new IllegalStateException("GuestThreadPump may only run between completed guest calls");
        if(dispatcher.getTaskList().stream().anyMatch(Task::isMainThread))
            throw new IllegalStateException("Suspended main call must finish before pumping background tasks");
        int before=dispatcher.getTaskCount();
        if(before==0)return new Result(0,0,0,false);
        Backend backend=emulator.getBackend();long context=backend.context_alloc();
        long stack=emulator.getMemory().getStackPoint(),start=System.nanoTime();
        Object taskKey=emulator.get(Task.TASK_KEY);
        boolean saved=false;pumping=true;
        try{
            backend.context_save(context);saved=true;
            // Upstream run() rejects an empty active list before promoting newly-created threads.
            // This host-only bookkeeping task has no guest instructions or game-facing return value.
            if(dispatcher.getTaskList().isEmpty())dispatcher.getTaskList().add(new ThreadTask(Integer.MIN_VALUE,emulator.getReturnAddress()){
                @Override protected Number runThread(AbstractEmulator<?> ignored){return 0;}
                @Override public String toThreadString(){return "host-pump-pending-queue-bootstrap";}
            });
            int hostPriority=priorities.enterSlice();
            try{dispatcher.runThreads(budgetMillis,TimeUnit.MILLISECONDS);}
            finally{GuestThreadPriorities.leaveSlice(hostPriority);}
            StartupTrace.check();
        }finally{
            try{
                emulator.getMemory().setStackPoint(stack);
                if(saved)backend.context_restore(context);
                emulator.set(Task.TASK_KEY,taskKey);
            }finally{backend.context_free(context);pumping=false;}
        }
        long elapsed=System.nanoTime()-start;
        StartupTrace.record("guest_thread_pump","tasks_before",before,"tasks_after",dispatcher.getTaskCount(),
            "cooperative_budget_ms",budgetMillis,"elapsed_ns",elapsed,"preemptive_deadline",false);
        return new Result(before,dispatcher.getTaskCount(),elapsed,true);
    }
    /** Call only after the real synchronous host write returned its actual accepted byte count. */
    public static int yieldAfterHostWrite(Emulator<?> emulator,int accepted){
        return yieldAfterHostWrite(emulator,accepted,()->true);
    }
    static int yieldAfterHostWrite(Emulator<?> emulator,int accepted,BooleanSupplier ready){
        if(!emulator.isRunning())return accepted;
        var task=emulator.getThreadDispatcher().getRunningTask();
        if(task==null)return accepted;
        // A cooperative slice can dispatch the same mixer repeatedly. A full
        // device would block the single ARM owner inside the next JavaSound write.
        if(task instanceof Task worker && !worker.isMainThread() && !ready.getAsBoolean()){
            task.setWaiter(emulator,new Waiter(){
                public boolean canDispatch(){return ready.getAsBoolean();}
                public void onContinueRun(Emulator<?> ignored){}
                public void onSignal(SignalTask signal){}
            });
        }
        throw new ThreadContextSwitchException().setReturnValue(accepted);
    }
}
