package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Write-ahead, per-file undo receipts and original replacement bytes.
 * The caller supplies a folder-specific verified storage adapter. No roster writes. */
final class FaceHistory {
    interface Access {
        byte[] read(int id)throws IOException; // null means definitely absent
        void write(int id,byte[] expected,byte[] data)throws IOException;
        void remove(int id,byte[] expected)throws IOException;
    }
    static final class Entry {
        final File file;final String folder,name;final int id;final long time;
        final byte[] after;final boolean replaced;final int backupSize;
        Entry(File file,String folder,String name,int id,long time,byte[] after,boolean replaced,int backupSize){
            this.file=file;this.folder=folder;this.name=name;this.id=id;this.time=time;this.after=after;this.replaced=replaced;this.backupSize=backupSize;
        }
        String label(){return name+" • png"+id+".iff • "+(replaced?"Restore original":"Remove installed face");}
    }
    static final int MAGIC=0x46434831;
    final File root;
    FaceHistory(File root){this.root=root;}
    static byte[] sha(byte[] b)throws IOException{return FacePack.digest().digest(b);}
    private static boolean equal(byte[] b,byte[] digest)throws IOException{return b!=null&&Arrays.equals(sha(b),digest);}
    private static void check(boolean ok,String message)throws IOException{if(!ok)throw new IOException(message);}
    private Entry readEntry(File f,byte[][] original)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
            check(in.readInt()==MAGIC,"Invalid face receipt.");
            String folder=in.readUTF(),name=in.readUTF();int id=in.readInt();long time=in.readLong();byte[] after=new byte[32];in.readFully(after);
            int length=in.readInt();check(FaceSync.validId(id)&&length>=-1&&length<=FaceSync.MAX_FACE_BYTES,"Invalid backup length or ID.");
            if(length>=0){
                byte[] digest=new byte[32];in.readFully(digest);
                if(original!=null){byte[] b=new byte[length];in.readFully(b);check(Arrays.equals(digest,sha(b)),"Original backup checksum mismatch.");original[0]=b;}
                else {long left=length;while(left>0){long n=in.skip(left);if(n<=0)throw new EOFException("Truncated backup.");left-=n;}}
            }
            check(in.read()==-1,"Unexpected backup data.");
            return new Entry(f,folder,name,id,time,after,length>=0,length);
        }
    }
    List<Entry> entries(String folder)throws IOException{
        List<Entry> out=new ArrayList<>();File[] files=root.listFiles((dir,name)->name.endsWith(".receipt"));
        if(files==null){if(root.exists())throw new IOException("Cannot open face history.");return out;}
        for(File f:files){Entry e=readEntry(f,null);if(e.folder.equals(folder))out.add(e);}
        out.sort(Comparator.comparingLong((Entry e)->e.time).reversed().thenComparing(e->e.file.getName(),Comparator.reverseOrder()));
        return out;
    }
    private Entry prepare(String folder,int id,String name,byte[] old,byte[] data)throws IOException{
        check(FaceSync.validId(id)&&data!=null&&data.length>0&&data.length<=FaceSync.MAX_FACE_BYTES&&(old==null||old.length<=FaceSync.MAX_FACE_BYTES),"Unsupported face size or ID.");
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create private face backup folder.");
        check(old==null||root.getUsableSpace()>=old.length+8L*1024*1024,"Not enough internal storage for a verified backup.");
        long time=System.currentTimeMillis();
        for(Entry e:entries(folder))if(e.id==id)time=Math.max(time,e.time+1);
        File tmp=File.createTempFile("face-",".tmp",root),dest=new File(root,tmp.getName().replace(".tmp",".receipt"));
        try{
            try(FileOutputStream raw=new FileOutputStream(tmp);DataOutputStream out=new DataOutputStream(new BufferedOutputStream(raw))){
                out.writeInt(MAGIC);out.writeUTF(folder);out.writeUTF(name);out.writeInt(id);out.writeLong(time);out.write(sha(data));out.writeInt(old==null?-1:old.length);
                if(old!=null){out.write(sha(old));out.write(old);}out.flush();raw.getFD().sync();
            }
            byte[][] verified={null};readEntry(tmp,verified);check(Arrays.equals(old,verified[0]),"Could not verify original backup.");
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE);
            return readEntry(dest,null);
        }finally{tmp.delete();}
    }
    void apply(String folder,String name,int id,byte[] data,boolean replace,Access fs)throws IOException{
        byte[] old=fs.read(id);
        check(replace?old!=null:old==null,replace?"Existing face disappeared. Check the target again.":"Face already exists. Enable explicit replacement first.");
        if(Arrays.equals(old,data))throw new IOException("The selected face is already identical.");
        Entry e=prepare(folder,id,name,old,data);
        try{
            fs.write(id,old,data);
            check(equal(fs.read(id),e.after),"Destination verification failed.");
        }catch(Exception failure){
            // SAF adapter attempts rollback on its own write failure. Retain the
            // original recovery receipt if the state cannot be positively verified.
            boolean restored=false;try{restored=Arrays.equals(old,fs.read(id));}catch(IOException ignored){}
            if(restored)e.file.delete();
            throw new IOException((failure.getMessage()==null?"Face write failed.":failure.getMessage())+(restored?" Original state verified.":" Recovery receipt retained. Check Face installation history before playing."),failure);
        }
    }
    byte[] backup(Entry e)throws IOException{
        byte[][] b={null};Entry r=readEntry(e.file,b);check(r.replaced&&b[0]!=null,"No older file exists for this installation.");return b[0];
    }
    void undo(String folder,Entry selected,Access fs)throws IOException{
        byte[][] original={null};Entry e=readEntry(selected.file,original);
        check(folder.equals(e.folder)&&e.id==selected.id,"Receipt belongs to another game folder.");
        for(Entry latest:entries(folder))if(latest.id==e.id){check(latest.file.equals(e.file),"Undo the newest change to this face first.");break;}
        byte[] current=fs.read(e.id),old=original[0];
        if(!Arrays.equals(current,old)){
            check(equal(current,e.after),"Face changed outside the app or a write was interrupted. Refusing to overwrite it; export the original backup if available.");
            if(e.replaced)fs.write(e.id,current,old);else fs.remove(e.id,current);
            check(Arrays.equals(fs.read(e.id),old),"Undo verification failed. Recovery receipt retained.");
        }
        check(e.file.delete(),"Original state verified, but receipt could not be removed.");
    }
}
