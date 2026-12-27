package monsterlife;

import com.google.gson.Gson;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Explicit private input profiles. Original bytes are read locally, never embedded in this source. */
public final class LibraryInputs {
    private record Pin(String name, long size, String sha256) {}
    private record Lock(String profile, String armSha256, List<Pin> packages) {}
    private static Lock readLock() {
        try (var stream=LibraryInputs.class.getResourceAsStream("/runtime-lock.json")) {
            if (stream==null) throw new IllegalStateException("Missing runtime-lock.json");
            return new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Lock.class);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static final Lock LOCK=readLock();
    public static final String ORIGINAL=LOCK.armSha256();
    static Path runtime(Path root) { return root.resolve("runtime/native-host").resolve(LOCK.profile()); }
    static Path payload(Path root) { return root.resolve("original").resolve(LOCK.profile()).resolve("payload"); }
    static Path original(Path root) {
        return payload(root).resolveSibling("analysis/libMonsterLife.installed-original.so");
    }
    static Path verifyPackages(Path root) throws Exception {
        Path apk=null;
        for (Pin pin : LOCK.packages()) {
            Path file=payload(root).resolve(pin.name());
            if (Files.size(file)!=pin.size() || !pin.sha256().equals(NativeHost.sha(file)))
                throw new IOException("Unexpected signed game input: "+file);
            if (pin.name().endsWith(".apk")) apk=file;
        }
        return Objects.requireNonNull(apk,"Missing APK pin");
    }
    public static final String RENDERER_BOUNDS="8dc00b1b897218aefd6120df6d154e494aeb123b2d40ee44033b4f987fdd314c";
    public record Selection(Path original,Path loaded,String profile,String originalHash,String loadedHash,int repairWindowBytes){}
    private static String sha(byte[] bytes)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    public static Selection select(Path root,String profile)throws Exception{
        Path original=LibraryInputs.original(root);
        byte[] source=Files.readAllBytes(original);
        if(!ORIGINAL.equals(sha(source)))throw new IllegalArgumentException("Pinned original input mismatch");
        if(profile.equals("original"))return new Selection(original,original,profile,ORIGINAL,ORIGINAL,0);
        if(!profile.equals("renderer-bounds"))throw new IllegalArgumentException("Unknown explicit library profile: "+profile);
        byte[] derived=source.clone();
        // Previously verified repair: bounded C string copy into a 40-byte buffer,
        // then restore the original lowercasing loop's initial index. No game state is set.
        ByteBuffer patch=ByteBuffer.wrap(derived).order(ByteOrder.LITTLE_ENDIAN);
        patch.putInt(0x2e5bf0,0xe3a02028); // mov r2,#40
        patch.putInt(0x2e5bf4,0xebfffabc); // bl existing strlcpy@plt
        patch.putInt(0x2e5bf8,0xe3a04000); // mov r4,#0
        if(!RENDERER_BOUNDS.equals(sha(derived)))throw new IllegalStateException("Bounded-copy derivative does not match verified repair");
        for(int i=0;i<source.length;i++)if((i<0x2e5bf0||i>=0x2e5bfc)&&source[i]!=derived[i])throw new IllegalStateException("Repair escaped its window");
        Path target=root.resolve("runtime/derived/renderer/libMonsterLife.so");Files.createDirectories(target.getParent());
        if(!Files.exists(target))Files.write(target,derived,StandardOpenOption.CREATE_NEW);
        if(!RENDERER_BOUNDS.equals(NativeHost.sha(target))||!ORIGINAL.equals(NativeHost.sha(original)))
            throw new IllegalStateException("Existing derivative or original input mismatch; no file replaced");
        return new Selection(original,target,profile,ORIGINAL,RENDERER_BOUNDS,12);
    }
    private LibraryInputs(){}
}
