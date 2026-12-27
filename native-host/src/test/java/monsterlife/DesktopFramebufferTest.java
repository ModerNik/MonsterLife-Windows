package monsterlife;

import com.sun.jna.Pointer;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DesktopFramebufferTest {
    @Test void swapsFixedSizeWindowAndMapsResizedCanvasInput() throws Exception {
        String oldFrames=System.getProperty("monsterlife.windowTestFrames");
        String oldOffscreen=System.getProperty("monsterlife.offscreenWindow");
        System.setProperty("monsterlife.windowTestFrames","2");
        System.setProperty("monsterlife.offscreenWindow","true");
        var points=new ArrayList<java.awt.Point>();
        DesktopGameWindow window=null;
        try(var loop=new GuestEventLoop();
            var gl=new GraphicsHost(GraphicsHost.angleDirectory(ElfRuntimeTest.root()),2560,1440)){
            window=new DesktopGameWindow(gl);
            var panel=window.panel();
            window.attachInput(new GameInput(loop,2560,1440,(event,x,y,pointer)->points.add(new java.awt.Point(x,y))));
            for(int w:new int[]{800,1450}){
                SwingUtilities.invokeAndWait(()->{
                    var frame=SwingUtilities.getWindowAncestor(panel);
                    frame.setSize(w,660);
                    frame.validate();
                    var canvas=panel.canvas;
                    assertEquals(GameInput.viewport(panel.getWidth(),panel.getHeight(),2560,1440),canvas.getBounds());
                    canvas.dispatchEvent(new MouseEvent(canvas,MouseEvent.MOUSE_PRESSED,0,0,
                        canvas.getWidth()/2,canvas.getHeight()/2,1,false,MouseEvent.BUTTON1));
                });
                loop.drainDue();
                gl.call("glClearColor",0f,1f,0f,0f);
                gl.call("glClear",0x4000);
                assertEquals(0xff00ff00,gl.readbackImage().getRGB(2559,1439));
                window.presentFrame();
            }
            assertEquals("ABCDEFGHIJ",answerPrompt(window,"ABCDEFGHIJKL",JOptionPane.OK_OPTION));
            assertEquals("Old",answerPrompt(window,"  ",JOptionPane.OK_OPTION));
            assertEquals("Old",answerPrompt(window,"New",JOptionPane.CANCEL_OPTION));
            assertEquals(2,gl.windowSwaps());
            assertEquals(2,points.size());
            for(var point:points){
                assertTrue(Math.abs(1280-point.x)<=2);
                assertTrue(Math.abs(720-point.y)<=2);
            }
        }finally{
            if(window!=null)window.close();
            if(oldFrames==null)System.clearProperty("monsterlife.windowTestFrames");else System.setProperty("monsterlife.windowTestFrames",oldFrames);
            if(oldOffscreen==null)System.clearProperty("monsterlife.offscreenWindow");else System.setProperty("monsterlife.offscreenWindow",oldOffscreen);
        }
    }

    private static String answerPrompt(DesktopGameWindow window,String typed,int choice)throws Exception{
        var answer=new CompletableFuture<String>();
        window.promptText("Old",10,answer::complete);
        // Runs inside the modal dialog's own event pump.
        SwingUtilities.invokeLater(()->{
            for(var open:java.awt.Window.getWindows())if(open instanceof JDialog dialog&&dialog.isVisible()){
                var pane=(JOptionPane)dialog.getContentPane().getComponent(0);
                ((JTextField)pane.getMessage()).setText(typed);
                pane.setValue(choice);
            }
        });
        return answer.get(10,TimeUnit.SECONDS);
    }

    @Test void usesOneCompleteGraphicsDirectory(@TempDir Path root) throws IOException {
        Path local = Files.createDirectories(root.resolve("runtime/native-host/angle"));
        Path sdk = Files.createDirectories(root.resolve("runtime/android71/sdk/emulator/lib64/gles_angle"));
        Files.createFile(local.resolve("libGLESv2.dll"));
        Files.createFile(sdk.resolve("libEGL.dll"));
        assertThrows(IllegalStateException.class, () -> GraphicsHost.angleDirectory(root));
        Files.createFile(sdk.resolve("libGLESv2.dll"));
        assertEquals(sdk, GraphicsHost.angleDirectory(root));
        Files.createFile(local.resolve("libEGL.dll"));
        Files.createFile(local.resolve("d3dcompiler_47.dll"));
        assertEquals(local, GraphicsHost.angleDirectory(root));
    }

    @Test void presentsSurfaceRgbAndPreservesOffscreenTarget(){
        var angle=GraphicsHost.angleDirectory(ElfRuntimeTest.root());
        try(GraphicsHost gl=new GraphicsHost(angle,16,16)){
            // The display contains red even though the game's stored alpha is zero.
            gl.call("glClearColor",1f,0f,0f,0f);
            gl.call("glClear",0x4000);
            int[] texture={0},fbo={0},restored={0};
            gl.call("glGenTextures",1,texture);
            gl.call("glBindTexture",0x0de1,texture[0]);
            gl.call("glTexImage2D",0x0de1,0,0x1908,16,16,0,0x1908,0x1401,Pointer.NULL);
            gl.call("glGenFramebuffers",1,fbo);
            gl.call("glBindFramebuffer",0x8d40,fbo[0]);
            gl.call("glFramebufferTexture2D",0x8d40,0x8ce0,0x0de1,texture[0],0);
            assertEquals(0x8cd5,gl.integer("glCheckFramebufferStatus",0x8d40));
            gl.call("glClearColor",0f,0f,1f,1f);
            gl.call("glClear",0x4000);
            assertEquals(0xffff0000,gl.readbackImage().getRGB(6,8));
            gl.call("glGetIntegerv",0x8ca6,restored);
            assertArrayEquals(fbo,restored);
            assertEquals(0xff0000ff,GraphicsHost.rgbaImage(gl.readback(),16,16).getRGB(6,8));
        }
    }
}
