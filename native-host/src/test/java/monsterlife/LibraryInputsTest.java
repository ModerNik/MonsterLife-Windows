package monsterlife;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Private-input integration checks; the published test contains no game code bytes. */
public class LibraryInputsTest {
    @TempDir Path temporary;
    @Test void signedProfileUsesItsOwnPackagesAndSaves() throws Exception {
        Path root=ElfRuntimeTest.root();
        assertEquals(root.resolve("runtime/native-host/signed-115"),LibraryInputs.runtime(root));
        Path apk=root.resolve("original/signed-115/payload/10919-Monster-Life-v1.1.5.apk");
        assumeTrue(Files.exists(apk),"Requires the user's pinned private input");
        assertEquals(apk,LibraryInputs.verifyPackages(root));
        Path corrupt=LibraryInputs.payload(temporary).resolve(apk.getFileName());
        Files.createDirectories(corrupt.getParent());
        Files.write(corrupt,new byte[Math.toIntExact(Files.size(apk))]);
        assertThrows(java.io.IOException.class,()->LibraryInputs.verifyPackages(temporary));
    }
    @Test public void explicitBoundedCopyProfilePreservesOriginalAndEveryOtherByte()throws Exception{
        Path root=ElfRuntimeTest.root(),source=LibraryInputs.original(root);
        assumeTrue(Files.exists(source),"Requires the user's pinned private input");
        byte[] before=Files.readAllBytes(source);
        var baseline=LibraryInputs.select(root,"original");assertEquals(source,baseline.loaded());assertEquals(0,baseline.repairWindowBytes());
        var repaired=LibraryInputs.select(root,"renderer-bounds");assertNotEquals(source,repaired.loaded());assertEquals(12,repaired.repairWindowBytes());
        assertEquals(LibraryInputs.RENDERER_BOUNDS,NativeHost.sha(repaired.loaded()));
        byte[] after=Files.readAllBytes(repaired.loaded());assertEquals(before.length,after.length);
        int changes=0;for(int i=0;i<before.length;i++)if(before[i]!=after[i]){assertTrue(i>=0x2e5bf0&&i<0x2e5bfc);changes++;}
        assertTrue(changes>0);assertArrayEquals(before,Files.readAllBytes(source));
        assertThrows(IllegalArgumentException.class,()->LibraryInputs.select(root,"unrecognized"));
    }
    @Test public void foreignInputsAndExistingOutputsAreRejectedWithoutReplacement()throws Exception{
        Path source=LibraryInputs.original(temporary);Files.createDirectories(source.getParent());
        byte[] wrong={1,2,3,4};Files.write(source,wrong);
        assertThrows(IllegalArgumentException.class,()->LibraryInputs.select(temporary,"renderer-bounds"));assertArrayEquals(wrong,Files.readAllBytes(source));
        Path real=LibraryInputs.original(ElfRuntimeTest.root());
        assumeTrue(Files.exists(real),"Requires the user's pinned private input");
        Files.copy(real,source,StandardCopyOption.REPLACE_EXISTING);
        Path output=temporary.resolve("runtime/derived/renderer/libMonsterLife.so");Files.createDirectories(output.getParent());Files.write(output,wrong);
        assertThrows(IllegalStateException.class,()->LibraryInputs.select(temporary,"renderer-bounds"));
        assertArrayEquals(wrong,Files.readAllBytes(output));assertEquals(LibraryInputs.ORIGINAL,NativeHost.sha(source));
    }
}
