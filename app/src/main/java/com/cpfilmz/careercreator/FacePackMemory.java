package com.cpfilmz.careercreator;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Small private metadata cache; no game files, models or textures persisted here. */
final class FacePackMemory {
    static final int MAGIC=0x46504d32;
    private static final int MAX=FacePack.MAX_ENTRIES;
    final File file;
    FacePackMemory(File f){file=f;}
    private static int count(DataInputStream in,int max)throws IOException{
        int n=in.readInt();if(n<0||n>max)throw new IOException("Invalid cached count.");return n;
    }
    void save(String uri,FacePack.Catalog c,ZipDirectoryProbe.Result z)throws IOException{
        if(z==null||!z.complete||z.differences(c)!=0)return;
        File dir=file.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create pack cache.");
        File tmp=File.createTempFile("pack-",".tmp",dir);
        try{
            try(FileOutputStream raw=new FileOutputStream(tmp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(raw))){
                out.writeInt(MAGIC);out.writeUTF(uri);out.writeLong(z.bytes);
                out.writeInt(c.maps);out.writeInt(c.nested);out.writeInt(c.ignoredMetadata);out.writeInt(c.oversize);
                out.writeInt(c.inventory.size());
                for(FacePack.InventoryEntry e:c.inventory){out.writeUTF(e.path);out.writeLong(e.size);out.writeLong(e.compressed);out.writeLong(e.crc);out.writeUTF(e.status);}
                out.writeInt(c.assets.size());
                for(FacePack.Asset a:c.assets){out.writeUTF(a.path);out.writeLong(a.size);if(a.sha==null||a.sha.length!=32)throw new IOException("No verified asset digest.");out.write(a.sha);}
                out.writeInt(c.idNames.size());for(Map.Entry<Integer,Set<String>> e:c.idNames.entrySet()){out.writeInt(e.getKey());out.writeInt(e.getValue().size());for(String n:e.getValue())out.writeUTF(n);}
                out.flush();raw.getFD().sync();
            }
            Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{tmp.delete();}
    }
    FacePack.Catalog load(String uri,ZipDirectoryProbe.Result z)throws IOException{
        if(z==null||!z.complete||!file.isFile()||file.length()>64L*1024*1024)return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
            if(in.readInt()!=MAGIC||!in.readUTF().equals(uri)||in.readLong()!=z.bytes)return null;
            FacePack.Catalog c=new FacePack.Catalog();c.maps=count(in,MAX);c.nested=count(in,MAX);c.ignoredMetadata=count(in,MAX);c.oversize=count(in,MAX);
            int n=count(in,MAX);Set<String> paths=new HashSet<>();
            for(int i=0;i<n;i++){String p=FacePack.safePath(in.readUTF());if(!paths.add(p.toLowerCase(Locale.ROOT)))return null;c.record(p,in.readLong(),in.readLong(),in.readLong(),in.readUTF());}
            n=count(in,MAX);Set<String> assets=new HashSet<>();
            for(int i=0;i<n;i++){String p=FacePack.safePath(in.readUTF());long size=in.readLong();byte[] sha=new byte[32];in.readFully(sha);if(!assets.add(p)||!paths.contains(p.toLowerCase(Locale.ROOT)))return null;c.addAsset(p,size,sha);}
            n=count(in,65535);long total=0;for(int i=0;i<n;i++){int id=in.readInt(),names=count(in,MAX);total+=names;if(total>MAX*4L)return null;for(int j=0;j<names;j++)c.claim(in.readUTF(),id);}
            if(in.read()!=-1||z.differences(c)!=0)return null;
            return c;
        }catch(IOException|RuntimeException e){return null;}
    }
}
