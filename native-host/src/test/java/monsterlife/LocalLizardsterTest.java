package monsterlife;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

final class LocalLizardsterTest {
    @Test void exactProfileOnly() {
        String expected=LocalLizardster.OVERLAY;
        assertTrue(LocalLizardster.allowed(true,"renderer-bounds",expected));
        assertFalse(LocalLizardster.allowed(false,"renderer-bounds",expected));
        assertFalse(LocalLizardster.allowed(true,"original",expected));
        assertFalse(LocalLizardster.allowed(true,"renderer-bounds",""));
        assertFalse(LocalLizardster.allowed(true,"renderer-bounds",null));
    }
    @Test void exactOfferOnly() {
        String egg=LocalLizardster.EGG, id=LocalLizardster.SPECIES, pack="MKpack_DLC4";
        assertTrue(LocalLizardster.matches(egg,id,pack,0,0,6000));
        assertFalse(LocalLizardster.matches(egg,null,pack,0,0,6000));
        assertFalse(LocalLizardster.matches("other",id,pack,0,0,6000));
        assertFalse(LocalLizardster.matches(egg,id,"",0,0,6000));
        assertFalse(LocalLizardster.matches(egg,id,pack,0,1,6000));
        assertFalse(LocalLizardster.matches(egg,id,pack,1,0,6000));
        assertFalse(LocalLizardster.matches(egg,id,pack,0,0,0));
    }
    @Test void onlyDedicatedSessions(@TempDir Path root) throws Exception {
        String key="monsterlife.lizardLab";
        String old=System.getProperty(key);
        try {
            System.clearProperty(key);
            assertEquals(root,LocalLizardster.mount(root,root.resolve("logs/test"),"renderer-bounds"));
            System.setProperty(key,"true");
            assertThrows(IllegalArgumentException.class,()->LocalLizardster.mount(root,root.resolve("logs/test"),"renderer-bounds"));
        } finally {
            if(old==null) System.clearProperty(key);
            else System.setProperty(key,old);
        }
    }

    @Test void firstLaunchCopiesBothSavesAndNeverOverwritesThem(@TempDir Path root) throws Exception {
        Path fs=root.resolve("fs"), folder=fs.resolve("data/data/com.gameloft.android.ANMP.GloftMKHM");
        Files.createDirectories(folder);
        LizardsterMount.backupBeforeFirstUse(fs);
        assertFalse(Files.exists(root.resolve("before-lizardster-v1")));
        Files.writeString(folder.resolve("monsterkeeper.sav"),"original ranch");
        Files.writeString(folder.resolve("backupSaveFile.dat"),"previous ranch");
        LizardsterMount.backupBeforeFirstUse(fs);
        Files.writeString(folder.resolve("monsterkeeper.sav"),"new progress");
        LizardsterMount.backupBeforeFirstUse(fs);
        assertEquals("original ranch",Files.readString(root.resolve("before-lizardster-v1/monsterkeeper.sav")));
        assertEquals("previous ranch",Files.readString(root.resolve("before-lizardster-v1/backupSaveFile.dat")));
        assertEquals("new progress",Files.readString(folder.resolve("monsterkeeper.sav")));
    }

    @Test void generatedZipIsSeparateAndKeepsExistingEntries(@TempDir Path root) throws Exception {
        Path source=root.resolve("source.zip"), mounted=Files.createFile(root.resolve("mounted.zip"));
        try(var zip=new java.util.zip.ZipOutputStream(Files.newOutputStream(source))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("base"));
            zip.write(new byte[]{3,1,4});
            zip.closeEntry();
        }
        byte[] before=Files.readAllBytes(source);
        var files=java.util.Map.of("actors/new",new byte[]{2,7,1,8});
        LizardsterMount.append(source,mounted,files);
        assertArrayEquals(before,Files.readAllBytes(source));
        try(var zip=new java.util.zip.ZipFile(mounted.toFile())) {
            assertEquals(2,zip.size());
            assertArrayEquals(new byte[]{3,1,4},zip.getInputStream(zip.getEntry("base")).readAllBytes());
            assertArrayEquals(files.get("actors/new"),zip.getInputStream(zip.getEntry("actors/new")).readAllBytes());
        }
        assertThrows(java.io.IOException.class,()->LizardsterMount.append(source,source,files));
        assertArrayEquals(before,Files.readAllBytes(source));
    }

    @Test void rejectInvalidCacheOrMissingMesh(@TempDir Path root) throws Exception {
        Path input=Files.writeString(root.resolve("a"),"invalid");
        Path out=Files.createFile(root.resolve("b"));
        assertThrows(java.io.IOException.class,()->LizardsterMount.append(input,out,java.util.Map.of()));
        assertThrows(java.io.IOException.class,()->PaperRig.read(null));
        assertThrows(java.io.IOException.class,()->PaperRig.read(new java.io.ByteArrayInputStream(new byte[5])));
    }

    @Test void rejectUnsupportedProfileBeforeMounting(@TempDir Path root) {
        String key="monsterlife.localLizardster";
        String old=System.getProperty(key);
        try {
            System.setProperty(key,"true");
            assertThrows(java.io.IOException.class,()->LocalLizardster.mount(root,root.resolve("logs/test"),"original"));
            assertFalse(Files.exists(root.resolve("runtime")));
        } finally {
            if(old==null) System.clearProperty(key);
            else System.setProperty(key,old);
        }
    }
}
