package monsterlife;

import com.github.unidbg.Emulator;
import com.github.unidbg.Module;
import com.github.unidbg.pointer.UnidbgPointer;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

/** Local Lizardster support for the 1.1.5 renderer profile. No save edits or currency grants. */
final class LocalLizardster {
    private static final String SUFFIX = "com.gameloft.android.ANMP.GloftMKHM.obb";
    private static final String MAIN = "main.111." + SUFFIX, PATCH = "patch.1159." + SUFFIX;
    static final String OVERLAY = "00d94440305e24a9eb7d451a369aa2d358fb1f5929f243c86288a9acb3acb677";
    static final String SPECIES = "af60f141-cb1b-4932-9594-89a534e1958e";
    static final String EGG = "7855e95c-b793-4c97-8a8c-1a14d0b58b14";
    private static final String BASE = "4e50e771-4f55-4e82-afa6-bd73c039b907";
    private static final String FOLDER = "3d/characters/manderster/";
    private static final int[] STATS = {72,76,80,84,88,100,104,108,112,116,128,132,136,140,144};
    private final Emulator<?> emulator;
    private final Module module;
    private long bound, catalog;
    private boolean reported;

    static boolean allowed(boolean isolated, String profile, String hash) {
        return isolated && "renderer-bounds".equals(profile) && OVERLAY.equals(hash);
    }

    static boolean matches(String egg, String species, String dependency, int coins, int crystals, int stones) {
        return EGG.equals(egg) && SPECIES.equals(species) && "MKpack_DLC4".equals(dependency)
            && coins == 0 && crystals == 0 && stones == 6000;
    }

    static Path mount(Path root, Path run, String profile) throws Exception {
        if (!Boolean.getBoolean("monsterlife.lizardLab")) {
            if (!Boolean.getBoolean("monsterlife.localLizardster")) return root;
            Path input=root.resolve("original/agmod/payload");
            if (!"renderer-bounds".equals(profile) || !LocalStructures.supported(
                    NativeHost.sha(input.resolve(MAIN)), NativeHost.sha(input.resolve(PATCH))))
                throw new IOException("The Lizardster profile requires the supported Android files.");
            var result=LizardsterMount.prepare(root,input,MAIN,PATCH,OVERLAY);
            boolean isolated=Boolean.getBoolean("monsterlife.isolatedRun");
            if (!isolated) LizardsterMount.backupBeforeFirstUse(root.resolve("runtime/native-host/fs"));
            StartupTrace.record("lizardster_archive","sha256",OVERLAY,"isolated",isolated);
            return result;
        }
        Path parent = root.resolve("logs/lizardster");
        if (!run.getParent().equals(parent) || !run.toRealPath().getParent().equals(parent.toRealPath())
            || Files.isSymbolicLink(run.resolve("fs"))
            || !run.resolve("fs").toRealPath().getParent().equals(run.toRealPath()))
            throw new IllegalArgumentException("Use a separate Lizardster test session");
        Path pack = root.resolve("build/lizard-lab/pack");
        Path original = root.resolve("original/agmod/payload");
        Path content = pack.resolve("original/agmod/payload");
        String sourceHash = NativeHost.sha(original.resolve(MAIN));
        if (!allowed(Boolean.getBoolean("monsterlife.isolatedRun"), profile, NativeHost.sha(content.resolve(MAIN)))
            || !LocalStructures.supported(sourceHash, NativeHost.sha(original.resolve(PATCH)))
            || !LocalStructures.supported(sourceHash, NativeHost.sha(content.resolve(PATCH))))
            throw new IllegalStateException("Lizardster archive or profile mismatch");
        StartupTrace.record("lizardster_archive", "sha256", OVERLAY, "isolated", true);
        return pack;
    }

    LocalLizardster(Emulator<?> emulator, Module module) {
        this.emulator = emulator;
        this.module = module;
    }
    private int call(int at, Object... args) {
        int value = module.callFunction(emulator, at, args).intValue();
        NativeHost.ensureReturned(emulator,"local rig " + Integer.toHexString(at));
        return value;
    }
    private static String string(UnidbgPointer obj, int offset) {
        var ptr = obj.getPointer(offset);
        if (ptr == null || ptr.getInt(-12) < 0 || ptr.getInt(-12) > 128
            || ptr.getByte(ptr.getInt(-12)) != 0) throw new IllegalStateException("Unexpected guest string");
        return ptr.getString(0);
    }
    private static UnidbgPointer node(UnidbgPointer tree, int offset, String id) {
        if (tree == null || tree.getPointer(offset) == null) return null;
        var todo = new ArrayDeque<UnidbgPointer>();
        var seen = new HashSet<Long>();
        todo.add(tree.getPointer(offset));
        while (!todo.isEmpty()) {
            var item = todo.remove();
            if (!seen.add(item.peer) || seen.size() > 2048) throw new IllegalStateException("Invalid catalog tree");
            if (id.equals(string(item,16))) return item;
            for (int child : new int[]{8,12}) if (item.getPointer(child)!=null) todo.add(item.getPointer(child));
        }
        return null;
    }

    private void withString(String value, Consumer<UnidbgPointer> fn) {
        var block = emulator.getMemory().malloc(160,true);
        try {
            var temp = block.getPointer();
            temp.setString(8,value);
            call(0xf12fc8,temp,temp.share(8),temp.share(4));
            try { fn.accept(temp); }
            finally { call(0xf13320,temp); }
        } finally { block.free(); }
    }

    private void bind(UnidbgPointer model, int frame) {
        if (!SPECIES.equals(string(model,8)) || !"PLACE_HOLDER_DLC".equals(string(model,20))
            || model.getInt(12)!=52340 || model.getFloat(72)!=48f || model.getFloat(100)!=54f
            || model.getFloat(128)!=59f) throw new IllegalStateException("Unexpected Lizardster data");
        // The shared rig descriptor includes generic combat defaults. Preserve the
        // game's own loaded species stats. XP, need timers and element stay on the original model.
        int[] values = Arrays.stream(STATS).map(model::getInt).toArray();
        withString("manderster", s -> call(0xf13c74,model.share(20),s));
        withString(FOLDER+"info.xml", s -> call(0x3819b8,model,s));
        for (int i=0;i<STATS.length;i++) model.setInt(STATS[i], values[i]);
        withString("icons/monsters/manderster.tga", s -> call(0xf13c74,model.share(172),s));
        withString("icons/monsters/manderster_baby.tga", s -> call(0xf13c74,model.share(176),s));
        if (!SPECIES.equals(string(model,8)) || !(FOLDER+"manderster.bdae").equals(string(model,156))
            || !(FOLDER+"baby/baby_manderster.bdae").equals(string(model,160))
            || !"./3D/misc/egg/egg.bdae".equals(string(model,164))
            || call(0x3726d8,model,1)!=240 || call(0x3726d8,model,2)!=480 || call(0x3726d8,model,3)!=960)
            throw new IllegalStateException("Incompatible creature descriptor");
        StartupTrace.record("lizardster_bound","frame",frame,"hp",List.of(model.getFloat(72),model.getFloat(100),model.getFloat(128)));
        bound = model.peer;
        catalog = 0;
    }

    private void offer(UnidbgPointer game, int frame) {
        var shop = game.getPointer(0x17578);
        var target = node(shop,8,EGG);
        var base = node(shop,8,BASE);
        if (target == null || base == null) return;
        var item = (UnidbgPointer)target.share(24);
        var id = item.getPointer(32);
        if (id == null || !SPECIES.equals(string(id,8))) throw new IllegalStateException("Unexpected egg SKU");
        String dependency = string(item,76);
        if (catalog == target.peer && dependency.isEmpty()) return;
        if (!matches(string(target,16),string(id,8),dependency,item.getInt(48),item.getInt(40),item.getInt(44))
            || !string(base,100).isEmpty() || call(0x30a1c8,game,base.share(24)) != 1)
            throw new IllegalStateException("Lizardster catalog mismatch");
        call(0xf13c74,item.share(76),base.share(100));
        if (call(0x30a1c8,game,item)!=1) throw new IllegalStateException("Missing local egg resources");
        catalog = target.peer;
        StartupTrace.record("lizardster_offer","frame",frame,"stones",item.getInt(44));
    }

    // Run between frames after the balance table is populated, before save deserialization.
    void afterFrame(int frame) {
        if (frame<30 || (bound!=0 && (frame<120 || frame % (catalog==0 ? 10 : 120)!=0))) return;
        var game = UnidbgPointer.pointer(emulator,Integer.toUnsignedLong(call(0x2f7ed4)));
        if (game==null) return;
        var manager = game.getPointer(0x176f4);
        var entry = node(manager,12,SPECIES);
        if (entry==null || entry.getPointer(20)==null) {
            if (frame>=165) throw new IllegalStateException("Missing Lizardster species in model table");
            return;
        }
        var model = entry.getPointer(20);
        if (model.peer!=bound || !"manderster".equals(string(model,20))) bind(model,frame);
        if (frame<120) return;
        offer(game,frame);
        if (!reported && frame>=150) {
            report(manager,"lizardster_instance");
            reported=true;
        }
    }

    // Ask the game's exit handler to save on the home ranch. Its own state
    // checks still decide whether a save is allowed (e.g. while transitioning).
    void finish() {
        if (!reported || catalog==0) return;
        var game=UnidbgPointer.pointer(emulator,Integer.toUnsignedLong(call(0x2f7ed4)));
        if (game==null) return;
        var mode=UnidbgPointer.pointer(emulator,Integer.toUnsignedLong(call(0x2f5fc4,game)));
        if (mode==null || Integer.toUnsignedLong(mode.getInt(0))!=module.base+0x108d268L
            || game.getInt(0x17758)!=0 || game.getInt(0x17754)!=(int)mode.peer) return;
        report(game.getPointer(0x176f4),"lizardster_on_exit");
        call(0x312308,game);
        StartupTrace.record("lizardster_save_on_exit_returned");
    }

    private void report(UnidbgPointer manager, String event) {
        var root = manager.getPointer(36);
        var queue = new ArrayDeque<UnidbgPointer>();
        if (root!=null) queue.add(root);
        int count=0;
        while (!queue.isEmpty()) {
            if (++count>1024) throw new IllegalStateException("Unexpected ranch tree");
            var pos=queue.remove();
            var actor=pos.getPointer(20);
            if (actor!=null && actor.getInt(0xc0)==(int)bound) {
                StartupTrace.record(event,"stage",call(0x36528c,actor),"xp",call(0x365294,actor),
                    "scene",actor.getPointer(80)!=null);
            }
            for (int i:new int[]{8,12}) if (pos.getPointer(i)!=null) queue.add(pos.getPointer(i));
        }
    }
}
