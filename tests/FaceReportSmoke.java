package com.cpfilmz.careercreator;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class FaceReportSmoke {
    static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);}
    static void entry(ZipOutputStream z,String name,String data)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(data.getBytes(StandardCharsets.UTF_8));z.closeEntry();
    }
    public static void main(String[] args)throws Exception{
        Path file=Files.createTempFile("face-report",".zip"),zip64=Files.createTempFile("face-report64",".zip");
        try{
            try(ZipOutputStream z=new ZipOutputStream(Files.newOutputStream(file))){
                entry(z,"Team/","");entry(z,"Team/png321.iff","PRIVATE_FACE_BYTES");entry(z,"Team/png322.iff","");entry(z,"Team/not-a-face.txt","No mapping here");entry(z,"inner.rar","PRIVATE_NESTED_BYTES");entry(z,"readme.pdf","PRIVATE_OTHER_BYTES");
            }
            FacePack.Catalog c=FacePack.scanZip(Files.newInputStream(file),null);
            ZipDirectoryProbe.Result r;
            try(FileChannel ch=FileChannel.open(file)){r=ZipDirectoryProbe.probe(ch);}
            check(r.complete&&r.entries.size()==6&&r.differences(c)==0,"central directory matches stream");
            check(c.inventory.size()==6&&c.assets.size()==1&&c.nested==1&&c.oversize==1,"all entries recorded");
            List<FaceSync.Player> players=Arrays.asList(new FaceSync.Player("Missing Player",123,true,"Team"),new FaceSync.Player("Present Player",99,true),new FaceSync.Player("Shared One",77,true),new FaceSync.Player("Shared Two",77,true));
            Set<Integer> installed=Collections.singleton(99);
            AutoFaceSync.Plan plan=AutoFaceSync.plan(players,c,installed,true,Collections.emptyMap());
            check(plan.matches.isEmpty()&&plan.unresolved.size()==1&&plan.ambiguous==2,"zero-match report fixture");
            StringWriter w=new StringWriter();FaceScanReport.write(w,"QOL2K.ROS","pack.zip",true,c,r,players,installed,plan,true,false,false,-1);
            String report=w.toString();
            for(String required:Arrays.asList("Team/png321.iff","IFF_EMPTY","NESTED_ARCHIVE_NOT_OPENED","NO_RECOGNIZED_MAP","Missing Player","UNRESOLVED","INSTALLED_FILENAME","SKIPPED_AMBIGUOUS_TARGET","ZIP_CENTRAL_DIRECTORY","END_OF_REPORT"))check(report.contains(required),"report missing "+required);
            check(!report.contains("PRIVATE_")," report contains file contents");
            FacePack.InventoryEntry removed=c.inventory.remove(0);check(r.differences(c)==1,"mismatch detected");c.inventory.add(0,removed);
            byte[] bytes=Files.readAllBytes(file);int eocd=bytes.length-22;ByteBuffer end=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            long cdSize=end.getInt(eocd+12)&0xffffffffL,cdOffset=end.getInt(eocd+16)&0xffffffffL;
            ByteBuffer footer=ByteBuffer.allocate(98).order(ByteOrder.LITTLE_ENDIAN);
            footer.putInt(0x06064b50).putLong(44).putShort((short)45).putShort((short)45).putInt(0).putInt(0).putLong(6).putLong(6).putLong(cdSize).putLong(cdOffset);
            footer.putInt(0x07064b50).putInt(0).putLong(eocd).putInt(1);
            footer.putInt(0x06054b50).putShort((short)0).putShort((short)0).putShort((short)-1).putShort((short)-1).putInt(-1).putInt(-1).putShort((short)0);
            try(OutputStream out=Files.newOutputStream(zip64)){out.write(bytes,0,eocd);out.write(footer.array());}
            try(FileChannel ch=FileChannel.open(zip64)){ZipDirectoryProbe.Result z=ZipDirectoryProbe.probe(ch);check(z.complete&&z.zip64&&z.differences(c)==0,"ZIP64 footer");}
            Files.write(zip64,Arrays.copyOf(bytes,bytes.length-8));
            try(FileChannel ch=FileChannel.open(zip64)){check(!ZipDirectoryProbe.probe(ch).complete,"truncated directory refused");}
            System.out.println("PASS FaceReportSmoke: zero-match full inventory, no data bytes, ZIP central parity, ZIP64 footer and truncated/mismatch checks");
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(zip64);}
    }
}
