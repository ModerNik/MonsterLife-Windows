package monsterlife;

import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import static java.nio.ByteOrder.LITTLE_ENDIAN;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Rebind authored geometry to the player's compatible BRES skeleton in memory. */
final class PaperRig {
    private record Primitive(int first, int last, int count, byte[] indices) {}
    private record Skin(byte[] map, int[] pointers) {}
    private record Shape(double[][] positions, int[] joints, byte[] vertices,
                         byte[] weights, Primitive[] primitives, Skin skin) {}
    private final Shape[] stages = new Shape[4];
    final byte[] palette;

    static PaperRig read(InputStream stream) throws IOException {
        if (stream==null) throw new IOException("Missing paper mesh. Rebuild the Windows host.");
        try (var gzip=new GZIPInputStream(stream)) {
            return new PaperRig(ByteBuffer.wrap(gzip.readNBytes(2_000_000)).order(LITTLE_ENDIAN));
        }
    }
    private static void check(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Incompatible paper mesh or local rig layout");
    }
    private static ByteBuffer allocate(int size) { return ByteBuffer.allocate(size).order(LITTLE_ENDIAN); }
    private static byte[] bytes(ByteBuffer b,int n) {
        check(n>=0 && n<=b.remaining());
        byte[] raw=new byte[n];
        b.get(raw);
        return raw;
    }
    private PaperRig(ByteBuffer in) {
        check("PPR1".equals(new String(bytes(in,4),US_ASCII)));
        palette=bytes(in,in.getInt());
        for (int stage=0;stage<4;stage++) {
            int n=in.getInt();
            boolean baby=stage==0;
            check(n>=3 && n<=65535);
            var positions=new double[n][3];
            int[] joints=new int[n];
            ByteBuffer vertices=allocate(4+n*(baby?36:32)).putInt(1);
            ByteBuffer weights=allocate(4+n*16).putInt(2);
            for (int i=0;i<n;i++) {
                for (int d=0;d<3;d++) vertices.putFloat((float)(positions[i][d]=in.getDouble()));
                for (int d=0;d<5;d++) vertices.putFloat(in.getFloat());
                if (baby) vertices.putInt(-1);
                joints[i]=in.getInt();
                check(joints[i]>=0 && joints[i]<(baby?5:12));
                weights.putInt(joints[i]).putFloat(1);
            }
            Primitive[] draws=new Primitive[baby?3:2];
            for (int j=0;j<draws.length;j++) {
                int first=in.getInt(),last=in.getInt(),count=in.getInt();
                check(first>=0 && first<=last && last<n && count>0 && count<=65535 && count%3==0);
                var out=allocate(4+((2*count+3)&~3)).putInt(1);
                for(int i=0;i<count;i++){
                    short index=in.getShort();
                    check(Short.toUnsignedInt(index)<=last-first);
                    out.putShort(index);
                }
                draws[j]=new Primitive(first,last,count,out.array());
            }
            int size=in.getInt(),nf=in.getInt();
            check(nf>0 && nf<64);
            byte[] map=bytes(in,size);
            int[] fields=new int[nf];
            for (int i=0;i<nf;i++) fields[i]=in.getInt();
            stages[stage]=new Shape(positions,joints,vertices.array(),weights.array(),draws,new Skin(map,fields));
        }
        check(!in.hasRemaining());
    }
    private static String name(ByteBuffer b, int field) {
        int p=b.getInt(field), end=p;
        check(p>=b.getInt(28) && p<b.getInt(32));
        while (end<b.getInt(32) && b.get(end)!=0) end++;
        return new String(b.array(),p,end-p,US_ASCII);
    }
    private static void bounds(ByteBuffer b,int offset,Shape s,int bone,int matrix) {
        for (int d=0;d<3;d++) {
            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
            int m=matrix+d*4;
            for (int i=0;i<s.positions.length;i++) {
                if (bone>=0 && s.joints[i]!=bone) continue;
                double[] p=s.positions[i];
                double v=bone<0?p[d]:p[0]*b.getFloat(m)+p[1]*b.getFloat(m+16)
                    +p[2]*b.getFloat(m+32)+b.getFloat(m+48);
                lo=Math.min(lo,v);
                hi=Math.max(hi,v);
            }
            check(Double.isFinite(lo) && Double.isFinite(hi));
            b.putFloat(offset+4*d,(float)lo);
            b.putFloat(offset+12+4*d,(float)hi);
        }
    }

    byte[] bind(byte[] template,boolean baby) {
        ByteBuffer b=ByteBuffer.wrap(template.clone()).order(LITTLE_ENDIAN);
        check(b.getInt(0)==0x53455242 && b.getInt(8)==60 && b.getInt(12)==template.length);
        int root=b.getInt(32), table=b.getInt(40), count=b.getInt(48);
        int prefix=table+8*count, fixes=b.getInt(16);
        // Keep the material references the same length. String offsets remain valid.
        byte[] old="jagster_diffuse".getBytes(US_ASCII), next="lizblue_diffuse".getBytes(US_ASCII);
        for(int i=b.getInt(28);i<=root-old.length;i++)
            if(Arrays.equals(b.array(),i,i+old.length,old,0,old.length))
                System.arraycopy(next,0,b.array(),i,next.length);
        Map<String,Integer> skins=new HashMap<>();
        for(int i=0;i<b.getInt(root+144);i++){
            int p=b.getInt(root+148)+12*i;
            if(b.getInt(p)==0) skins.put(name(b,p+4),b.getInt(p+8));
        }
        Map<Integer,byte[]> replacement=new HashMap<>();
        Map<Integer,Skin> maps=new HashMap<>();
        Set<Integer> found=new HashSet<>();
        for(int i=0;i<b.getInt(root+132);i++){
            int p=b.getInt(root+136)+16*i;
            if(b.getInt(p+8)!=0) continue;
            String tag=name(b,p);
            if(!baby && !tag.startsWith("unique_")) continue;
            int stage=baby?0:tag.charAt(7)-'0';
            check(found.add(stage));
            Shape s=stages[stage];
            int mesh=b.getInt(p+12),skin=skins.get(tag+"-skin");
            int bones=b.getInt(skin+76);
            check(bones==(baby?5:12) && s.primitives.length==b.getInt(mesh+56)
                && s.primitives.length==b.getInt(skin+92));
            b.putInt(mesh+4,s.positions.length);
            bounds(b,mesh+64,s,-1,0);
            replacement.put(b.getInt(mesh+48),s.vertices);
            for(int j=0;j<s.primitives.length;j++){
                int q=b.getInt(mesh+60)+56*j;
                Primitive draw=s.primitives[j];
                b.putInt(q+8,draw.count/3);
                b.putInt(q+32,draw.first).putInt(q+36,draw.last).putInt(q+40,draw.count);
                replacement.put(b.getInt(q+44),draw.indices);
            }
            b.putInt(skin+84,2*s.positions.length);
            replacement.put(b.getInt(skin+88),s.weights);
            int k=b.getInt(skin+96);
            replacement.put(k,s.skin.map);
            maps.put(k,s.skin);
            for(int j=0;j<bones;j++)
                bounds(b,b.getInt(skin+104)+24*j,s,j,b.getInt(skin+4)+64*j);
        }
        check(found.size()==(baby?1:3));
        // Repack the data blocks and relocate both pointer values and fixup locations.
        int len=prefix;
        TreeMap<Integer,Integer> at=new TreeMap<>();
        for(int i=0;i<count;i++){
            int q=table+8*i,k=b.getInt(q+4);
            at.put(k,len);
            len+=replacement.containsKey(k)?replacement.get(k).length:b.getInt(q);
        }
        ByteBuffer out=allocate(len);
        out.put(b.array(),0,prefix);
        Map<Integer,Integer> fieldIndex=new HashMap<>();
        for(int i=0;i<count;i++){
            int q=table+8*i,k=b.getInt(q+4),dest=out.position();
            if (replacement.containsKey(k)) out.put(replacement.get(k));
            else out.put(template,k,b.getInt(q));
            out.putInt(q,out.position()-dest).putInt(q+4,dest);
            if(maps.containsKey(k)){
                for(int off:maps.get(k).pointers) out.putInt(dest+off,dest+out.getInt(dest+off));
            }
        }
        for(int i=0;i<fixes;i++){
            int q=60+4*i,field=b.getInt(q);
            if(field<table) {
                int target=b.getInt(field);
                if(at.containsKey(target)) out.putInt(field,at.get(target));
            } else if(field>=prefix){
                int owner=at.floorKey(field),dest=at.get(owner);
                if(maps.containsKey(owner)){
                    int ix=fieldIndex.merge(owner,1,Integer::sum)-1;
                    out.putInt(q,dest+maps.get(owner).pointers[ix]);
                } else {
                    int addr=dest+field-owner;
                    out.putInt(q,addr);
                    out.putInt(addr,dest+b.getInt(field)-owner);
                }
            }
        }
        for(var entry:maps.entrySet()) check(fieldIndex.get(entry.getKey())==entry.getValue().pointers.length);
        out.putInt(12,len).putInt(44,len-table);
        return out.array();
    }
}
