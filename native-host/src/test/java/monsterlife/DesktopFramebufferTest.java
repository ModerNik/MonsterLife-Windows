package monsterlife;

import com.sun.jna.Pointer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DesktopFramebufferTest {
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
