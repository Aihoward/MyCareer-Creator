package com.cpfilmz.careercreator;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class FacePackMemorySmoke{
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("face-cache-test").toFile();File zip=new File(dir,"test.zip");
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){
            out.putNextEntry(new ZipEntry("SD/png205.iff"));out.write(new byte[]{1,2,3,4});out.closeEntry();
            out.putNextEntry(new ZipEntry("names.txt"));out.write("Player Name = png205.iff".getBytes("UTF-8"));out.closeEntry();
        }
        FacePack.Catalog c=FacePack.scanZip(new FileInputStream(zip),null);
        ZipDirectoryProbe.Result z;try(java.nio.channels.SeekableByteChannel ch=Files.newByteChannel(zip.toPath())){z=ZipDirectoryProbe.probe(ch);}
        check(z.complete&&z.differences(c)==0,"Fixture parity");FacePackMemory cache=new FacePackMemory(new File(dir,"cache.bin"));cache.save("one",c,z);
        FacePack.Catalog loaded=cache.load("one",z);
        check(loaded!=null&&loaded.assets.size()==1&&Arrays.equals(loaded.assets.get(0).sha,c.assets.get(0).sha)&&loaded.idNames.equals(c.idNames)&&loaded.maps==c.maps,"Cache round-trip, digest and names");
        check(cache.load("other",z)==null,"Other pack blocked");
        List<ZipDirectoryProbe.Entry> changed=new ArrayList<>(z.entries);ZipDirectoryProbe.Entry a=changed.get(0);
        changed.set(0,new ZipDirectoryProbe.Entry(a.path,a.size,a.compressed,a.crc^1,a.method,a.flags));
        check(cache.load("one",new ZipDirectoryProbe.Result(z.bytes,true,z.zip64,z.note,changed))==null,"Changed CRC blocked");
        check(cache.load("one",ZipDirectoryProbe.Result.unavailable(z.bytes,"Unavailable"))==null,"Unverified ZIP cannot reuse");
        try(FileOutputStream bad=new FileOutputStream(cache.file)){bad.write(3);}
        check(cache.load("one",z)==null,"Corrupt cache ignored");
        for(File f:Objects.requireNonNull(dir.listFiles()))f.delete();dir.delete();
        System.out.println("PASS saved ZIP index: integrity parity, asset digests/name maps, changed CRC, different pack, unverified directory and malformed cache");
    }
}
