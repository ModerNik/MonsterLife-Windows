package monsterlife;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.ByteOrder.LITTLE_ENDIAN;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** A private, read-only mount built from the two verified expansion files.
 * Never edit the input archives or place derived files inside the import folder. */
final class LizardsterMount {
    private LizardsterMount() {}
    private static final String PREFIX="3D/characters/manderster/";
    private static final String DONOR="3D/characters/jagster/";
    private static final String SAVE="data/data/com.gameloft.android.ANMP.GloftMKHM";
    private static final String FILE="monsterkeeper.sav";
    private static final String CACHE="lizardster-v1";

    static Path prepare(Path root, Path inputs, String main, String patch, String expected) throws Exception {
        Path mount=root.resolve("runtime/native-host").resolve(CACHE);
        Path content=mount.resolve("original/agmod/payload");
        Files.createDirectories(content);
        if (!content.toRealPath().startsWith(root.resolve("runtime/native-host").toRealPath())
            || Files.isSameFile(content,inputs)) throw new IOException("Invalid local cache directory");
        install(inputs.resolve(patch), content.resolve(patch), NativeHost.sha(inputs.resolve(patch)),false);
        install(inputs.resolve(main), content.resolve(main),expected,true);
        return mount;
    }

    private static void install(Path src, Path dest, String digest, boolean addMesh) throws Exception {
        if (Files.isRegularFile(dest,LinkOption.NOFOLLOW_LINKS) && digest.equals(NativeHost.sha(dest))) return;
        if (Files.exists(dest) && Files.isSameFile(src,dest)) throw new IOException("Cache aliases input");
        Path tmp=Files.createTempFile(dest.getParent(),"assembling-",".tmp");
        try {
            if(addMesh) build(src,tmp);
            else Files.copy(src,tmp,StandardCopyOption.REPLACE_EXISTING);
            if(!digest.equals(NativeHost.sha(tmp)))
                throw new IOException("Unexpected generated Lizardster data. Rebuild the player before loading your ranch.");
            Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            StartupTrace.record("lizardster_cache_created","main",addMesh);
        } finally { Files.deleteIfExists(tmp); }
    }

    static void backupBeforeFirstUse(Path fs) throws IOException {
        Path source=fs.resolve(SAVE), backup=fs.resolveSibling("before-lizardster-v1");
        if (!Files.isRegularFile(source.resolve(FILE),LinkOption.NOFOLLOW_LINKS)) return;
        if (Files.isRegularFile(backup.resolve(FILE),LinkOption.NOFOLLOW_LINKS)
            && Files.size(backup.resolve(FILE))>0) return;
        if(Files.exists(backup)) throw new IOException("Incomplete pre-Lizardster backup. Check "+backup);
        Path stage=Files.createTempDirectory(fs.getParent(),"before-lizardster-");
        for(String name:List.of(FILE,"backupSaveFile.dat")) {
            Path file=source.resolve(name);
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) continue;
            Path copy=Files.copy(file,stage.resolve(name));
            if (Files.mismatch(file,copy)!=-1) throw new IOException("Save changed during backup");
        }
        if (Files.size(stage.resolve(FILE))==0) throw new IOException("Empty save before upgrade");
        Files.move(stage,backup);
        StartupTrace.record("lizardster_save_backup","directory",backup.getFileName().toString());
    }

    private static byte[] read(ZipFile zip,String name) throws IOException {
        ZipEntry item=zip.getEntry(DONOR+name);
        if (item==null || item.getSize()<1 || item.getSize()>4_000_000) throw new IOException("Missing rig file "+name);
        try(var input=zip.getInputStream(item)){return input.readAllBytes();}
    }

    private static void build(Path src,Path tmp) throws IOException {
        PaperRig rig=PaperRig.read(LizardsterMount.class.getResourceAsStream("/lizardster.mesh.gz"));
        var files=new LinkedHashMap<String,byte[]>();
        try (ZipFile zip=new ZipFile(src.toFile())) {
            for(String name:List.of("info.xml","shadow.tga","shadow_alpha.tga"))
                files.put(PREFIX+name,read(zip,name));
            files.put(PREFIX+"manderster.bdae",rig.bind(read(zip,"jagster.bdae"),false));
            files.put(PREFIX+"baby/baby_manderster.bdae",rig.bind(read(zip,"baby/baby_jagster.bdae"),true));
            files.put(PREFIX+"lizblue_diffuse.tga",rig.palette);
            files.put(PREFIX+"baby/baby_lizblue_diffuse.tga",rig.palette);
            for(String name:files.keySet()) if(zip.getEntry(name)!=null)
                throw new IOException("Refusing to replace an existing model");
        }
        append(src,tmp,files);
    }

    // The pinned input is a single-disk classic ZIP without a comment. Reuse its
    // compressed records byte-for-byte and append seven stored local records.
    static void append(Path src,Path tmp,Map<String,byte[]> files) throws IOException {
        if(Files.isSameFile(src,tmp)) throw new IOException("Separate output required");
        try(var input=new RandomAccessFile(src.toFile(),"r");var out=new RandomAccessFile(tmp.toFile(),"rw")){
            long end=input.length()-22;
            if(end<0 || end>Integer.MAX_VALUE)throw new IOException("Unsupported ZIP size");
            ByteBuffer footer=ByteBuffer.allocate(22).order(LITTLE_ENDIAN);
            input.seek(end);
            input.readFully(footer.array());
            int size=footer.getInt(12),start=footer.getInt(16);
            int count=Short.toUnsignedInt(footer.getShort(10))+files.size();
            if(footer.getInt(0)!=0x06054b50 || footer.getInt(4)!=0 || footer.getShort(20)!=0
                || size<0 || size>16_000_000 || start<0 || (long)size+start!=end || count>=65535)
                throw new IOException("Unsupported expansion directory");
            byte[] directory=new byte[size];
            input.seek(start);
            input.readFully(directory);
            out.setLength(0);
            long offset=0;
            while(offset<start){
                long written=input.getChannel().transferTo(offset,start-offset,out.getChannel());
                if(written<=0)throw new EOFException("Incomplete archive copy");
                offset+=written;
            }
            var index=new ByteArrayOutputStream();
            for(var entry:files.entrySet()){
                byte[] name=entry.getKey().getBytes(US_ASCII),body=entry.getValue();
                CRC32 crc=new CRC32();
                crc.update(body);
                int address=Math.toIntExact(out.getFilePointer());
                ByteBuffer record=ByteBuffer.allocate(30).order(LITTLE_ENDIAN);
                record.putInt(0x04034b50).putShort((short)20).putShort((short)0).putShort((short)0)
                    .putShort((short)0).putShort((short)0x2821).putInt((int)crc.getValue())
                    .putInt(body.length).putInt(body.length).putShort((short)name.length).putShort((short)0);
                out.write(record.array());
                out.write(name);
                out.write(body);
                index.write(ByteBuffer.allocate(46).order(LITTLE_ENDIAN).putInt(0x02014b50)
                    .putShort((short)20).put(record.array(),4,26).putShort((short)0).putShort((short)0)
                    .putShort((short)0).putInt(0x01800000).putInt(address).array());
                index.write(name);
            }
            footer.putShort(8,(short)count).putShort(10,(short)count).putInt(12,size+index.size())
                .putInt(16,Math.toIntExact(out.getFilePointer()));
            out.write(directory);
            out.write(index.toByteArray());
            out.write(footer.array());
        }
    }
}
