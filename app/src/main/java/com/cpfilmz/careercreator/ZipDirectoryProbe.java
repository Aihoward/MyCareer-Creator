package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.*;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.*;
import java.util.*;

/** Independent bounded central-directory inventory, including ZIP64. Never inflates entries. */
public final class ZipDirectoryProbe {
    public static final class Entry {
        public final String path;public final long size,compressed,crc;public final int method,flags;
        Entry(String p,long s,long c,long crc,int m,int f){path=p;size=s;compressed=c;this.crc=crc;method=m;flags=f;}
    }
    public static final class Result {
        public final long bytes;public final boolean complete,zip64;public final String note;public final List<Entry> entries;
        Result(long b,boolean ok,boolean z,String n,List<Entry> e){bytes=b;complete=ok;zip64=z;note=n;entries=Collections.unmodifiableList(e);}
        static Result unavailable(long b,String n){return new Result(b,false,false,n,Collections.emptyList());}
        public int differences(FacePack.Catalog c){
            if(!complete)return -1;
            Map<String,FacePack.InventoryEntry> stream=new HashMap<>();
            for(FacePack.InventoryEntry e:c.inventory)stream.put(e.path,e);
            int differences=0;
            for(Entry e:entries){FacePack.InventoryEntry a=stream.remove(e.path);if(a==null||a.size!=e.size||(a.crc>=0&&a.crc!=e.crc))differences++;}
            return differences+stream.size();
        }
    }
    private static ByteBuffer read(SeekableByteChannel ch,long at,int length)throws IOException{
        if(at<0||length<0||at>ch.size()-length)throw new IOException("ZIP directory points outside the file.");
        ByteBuffer b=ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);ch.position(at);
        while(b.hasRemaining()){int n=ch.read(b);if(n<=0)throw new EOFException("Could not read ZIP directory.");}
        b.flip();return b;
    }
    private static int u16(ByteBuffer b,int i){return b.getShort(i)&65535;}
    private static long u32(ByteBuffer b,int i){return b.getInt(i)&0xffffffffL;}
    private static long u64(ByteBuffer b,int i)throws IOException{long n=b.getLong(i);if(n<0)throw new IOException("ZIP64 value exceeds supported range.");return n;}
    public static Result probe(SeekableByteChannel ch){
        long bytes=-1;boolean zip64=false;
        try{
            bytes=ch.size();int tail=(int)Math.min(bytes,65557);ByteBuffer end=read(ch,bytes-tail,tail);int p=-1;
            for(int i=tail-22;i>=0;i--)if(end.getInt(i)==0x06054b50&&i+22+u16(end,i+20)==tail){p=i;break;}
            if(p<0)throw new IOException("End of central directory missing (incomplete or non-standard ZIP).");
            long endAt=bytes-tail+p;
            if(u16(end,p+4)!=0||u16(end,p+6)!=0||u16(end,p+8)!=u16(end,p+10))throw new IOException("Multi-volume ZIP not supported.");
            long count=u16(end,p+10),length=u32(end,p+12),offset=u32(end,p+16),boundary=endAt;
            if(endAt>=20&&read(ch,endAt-20,4).getInt(0)==0x07064b50){
                zip64=true;ByteBuffer loc=read(ch,endAt-20,20);
                if(u32(loc,4)!=0||u32(loc,16)!=1)throw new IOException("Multi-volume ZIP64 not supported.");
                long at=u64(loc,8);ByteBuffer z=read(ch,at,56);
                if(z.getInt(0)!=0x06064b50||u64(z,4)<44||at>endAt-20-56||u32(z,16)!=0||u32(z,20)!=0||u64(z,24)!=u64(z,32))throw new IOException("Invalid ZIP64 directory.");
                count=u64(z,32);length=u64(z,40);offset=u64(z,48);boundary=at;
            }else if(count==65535||length==0xffffffffL||offset==0xffffffffL)throw new IOException("ZIP64 locator missing.");
            if(count>FacePack.MAX_ENTRIES||length>128L*1024*1024||offset>boundary||length>boundary-offset)throw new IOException("Directory exceeds bounds or diagnostic safety limits.");
            long pos=offset,stop=offset+length;List<Entry> entries=new ArrayList<>();
            for(long i=0;i<count;i++){
                if(Thread.currentThread().isInterrupted())throw new IOException("Directory scan cancelled.");
                if(pos>stop-46)throw new EOFException("Truncated directory entry.");
                ByteBuffer b=read(ch,pos,46);if(b.getInt(0)!=0x02014b50)throw new IOException("Invalid central entry signature.");
                int flags=u16(b,8),method=u16(b,10),nameLen=u16(b,28),extraLen=u16(b,30),commentLen=u16(b,32);
                long crc=u32(b,16),compressed=u32(b,20),size=u32(b,24),next=pos+46L+nameLen+extraLen+commentLen;
                if(next>stop||nameLen==0)throw new IOException("Invalid central entry length.");
                ByteBuffer variable=read(ch,pos+46,nameLen+extraLen);byte[] name=new byte[nameLen];variable.get(name);
                String path=new String(name,(flags&2048)!=0?StandardCharsets.UTF_8:Charset.forName("CP437")).replace('\\','/');
                if(size==0xffffffffL||compressed==0xffffffffL){
                    boolean found=false;
                    while(variable.remaining()>=4){int tag=variable.getShort()&65535,n=variable.getShort()&65535;int start=variable.position();if(n>variable.remaining())throw new IOException("Invalid extra field.");
                        if(tag==1){int off=start;if(size==0xffffffffL){if(off+8>start+n)throw new IOException("ZIP64 size missing.");size=u64(variable,off);off+=8;}if(compressed==0xffffffffL){if(off+8>start+n)throw new IOException("ZIP64 compressed size missing.");compressed=u64(variable,off);}found=true;break;}variable.position(start+n);
                    }
                    if(!found)throw new IOException("ZIP64 entry sizes missing.");
                }
                entries.add(new Entry(path,size,compressed,crc,method,flags));pos=next;
            }
            if(pos!=stop)throw new IOException("Directory length does not match entry listing.");
            return new Result(bytes,true,zip64,"Central directory read successfully.",entries);
        }catch(Exception e){return Result.unavailable(bytes,e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
    }
}
