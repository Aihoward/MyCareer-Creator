package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

/** Portable, bounded backup: preserves the exact CMG and optional exact-name INIs. */
public final class CareerBackup {
    public static final int MAX_ARCHIVE=32*1024*1024;
    private static final String MANIFEST="manifest.properties";
    private CareerBackup(){}
    public static final class Backup {
        public final String name;
        final byte[] cmg;
        final Map<SlamAnimations.Kind,byte[]> maps;
        Backup(String name,byte[] cmg,Map<SlamAnimations.Kind,byte[]> maps){
            this.name=name;this.cmg=cmg.clone();EnumMap<SlamAnimations.Kind,byte[]> copy=new EnumMap<>(SlamAnimations.Kind.class);
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:maps.entrySet())copy.put(e.getKey(),e.getValue().clone());
            this.maps=Collections.unmodifiableMap(copy);
        }
        public int animationCount(){return maps.size();}
    }
    private static void require(boolean b,String msg){if(!b)throw new IllegalArgumentException(msg);}
    private static String path(SlamAnimations.Kind k,String name){return "SLAM/"+k.directory+"/rosters/"+name+".ini";}
    private static String digest(byte[] b)throws Exception{StringBuilder out=new StringBuilder();for(byte n:MessageDigest.getInstance("SHA-256").digest(b))out.append(String.format(Locale.ROOT,"%02x",n&255));return out.toString();}
    private static byte[] zip(Map<String,byte[]> entries)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(out)){for(Map.Entry<String,byte[]> e:entries.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}}return out.toByteArray();}
    public static Backup capture(String name,byte[] bytes,Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps){
        require(InstallNames.isExportedCareerName(name),"Choose a supported .CMG filename.");
        CareerEngine.parse(bytes,true);
        EnumMap<SlamAnimations.Kind,byte[]> sidecars=new EnumMap<>(SlamAnimations.Kind.class);
        for(Map.Entry<SlamAnimations.Kind,SlamAnimations.MapFile> e:maps.entrySet()){
            require(e.getValue().kind==e.getKey()&&e.getValue().filename.equalsIgnoreCase(name+".ini"),"Animation INI must match this career.");
            byte[] b=e.getValue().editorCopy(name,null,null);
            require(SlamAnimations.parseCareerIni(b,name,e.getKey()).count()>0,"Animation INI is empty.");
            sidecars.put(e.getKey(),b);
        }
        return new Backup(name,bytes,sidecars);
    }
    public static CareerEditor.Output archive(Backup backup)throws Exception{
        LinkedHashMap<String,byte[]> entries=new LinkedHashMap<>();Properties meta=new Properties();meta.setProperty("format","1");meta.setProperty("career",backup.name);
        entries.put("Saves/"+backup.name,backup.cmg);
        meta.setProperty("cmg.sha256",digest(backup.cmg));
        for(Map.Entry<SlamAnimations.Kind,byte[]> e:backup.maps.entrySet()){entries.put(path(e.getKey(),backup.name),e.getValue());meta.setProperty(e.getKey().name()+".sha256",digest(e.getValue()));}
        ByteArrayOutputStream m=new ByteArrayOutputStream();meta.store(m,"MyCareer Creator backup");entries.put(MANIFEST,m.toByteArray());
        byte[] raw=zip(entries);read(raw);String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date());
        return new CareerEditor.Output(backup.name.substring(0,backup.name.length()-4)+"_Backup_"+stamp+".zip","application/zip",backup.name,raw);
    }
    public static Backup read(byte[] raw)throws Exception{
        require(raw!=null&&raw.length>0&&raw.length<=MAX_ARCHIVE,"Backup exceeds supported ZIP size.");
        Map<String,byte[]> entries=new LinkedHashMap<>();
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(raw))){
            ZipEntry e;int total=0;
            while((e=z.getNextEntry())!=null){
                String name=e.getName();require(!e.isDirectory()&&name.length()<=180&&!entries.containsKey(name)&&entries.size()<4,"Invalid or duplicate backup entry.");
                int max;
                if(name.equals(MANIFEST))max=4096;
                else if(name.startsWith("Saves/")&&InstallNames.isExportedCareerName(name.substring(6)))max=CareerEngine.MAX_FILE_SIZE;
                else if(name.matches("SLAM/(SigExt|GotoShotExt)/rosters/[A-Za-z0-9_-]+(?: \\([0-9]+\\))?\\.[Cc][Mm][Gg]\\.ini"))max=SlamAnimations.MAX_INI_SIZE;
                else throw new IOException("Unexpected ZIP entry: "+name);
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[32768];int n;
                while((n=z.read(b))!=-1){require(n<=max-out.size()&&total+n<=CareerEngine.MAX_FILE_SIZE+2*SlamAnimations.MAX_INI_SIZE+4096,"Backup entry exceeds size limit.");out.write(b,0,n);total+=n;}
                entries.put(name,out.toByteArray());z.closeEntry();
            }
        }
        byte[] m=entries.remove(MANIFEST);require(m!=null,"Not a MyCareer Creator backup.");
        Properties meta=new Properties();meta.load(new ByteArrayInputStream(m));String name=meta.getProperty("career");
        require("1".equals(meta.getProperty("format"))&&InstallNames.isExportedCareerName(name),"Unsupported backup manifest.");
        byte[] cmg=entries.remove("Saves/"+name);require(cmg!=null&&digest(cmg).equals(meta.getProperty("cmg.sha256")),"Career checksum mismatch.");
        CareerEngine.parse(cmg,true);
        EnumMap<SlamAnimations.Kind,byte[]> maps=new EnumMap<>(SlamAnimations.Kind.class);
        for(SlamAnimations.Kind kind:SlamAnimations.Kind.values()){
            byte[] bytes=entries.remove(path(kind,name));String sha=meta.getProperty(kind.name()+".sha256");
            if(bytes!=null||sha!=null){require(bytes!=null&&digest(bytes).equals(sha),"Animation checksum mismatch.");require(SlamAnimations.parseCareerIni(bytes,name,kind).count()>0,"Invalid matching animation file.");maps.put(kind,bytes);}
        }
        require(entries.isEmpty(),"Unexpected files in backup.");
        return new Backup(name,cmg,maps);
    }
    public static CareerEditor.Output restore(Backup b,String newName,boolean includeSlam,boolean direct)throws Exception{
        require(InstallNames.isExportedCareerName(newName)&&!newName.equalsIgnoreCase(b.name),"Use a new unused .CMG filename.");
        CareerEngine.parse(b.cmg,true);
        if(!includeSlam||b.maps.isEmpty())return new CareerEditor.Output(newName,"application/octet-stream",newName,b.cmg.clone());
        EnumMap<SlamAnimations.Kind,byte[]> maps=new EnumMap<>(SlamAnimations.Kind.class);
        for(Map.Entry<SlamAnimations.Kind,byte[]> e:b.maps.entrySet()){SlamAnimations.parseCareerIni(e.getValue(),newName,e.getKey());maps.put(e.getKey(),e.getValue().clone());}
        if(direct)return new CareerEditor.Output(newName,"application/octet-stream",newName,b.cmg.clone(),maps);
        LinkedHashMap<String,byte[]> entries=new LinkedHashMap<>();entries.put("Saves/"+newName,b.cmg);
        for(Map.Entry<SlamAnimations.Kind,byte[]> e:maps.entrySet())entries.put(path(e.getKey(),newName),e.getValue());
        entries.put("README.txt",("Close the game. Copy Saves/"+newName+" into %APPDATA%/2K Sports/NBA 2K14/Saves in the Windows container. Merge SLAM into the game folder next to nba2k14.exe. Keep the matching CMG/INI names unchanged; never overwrite an existing file. SLAM must already be installed and loaded.").getBytes(StandardCharsets.UTF_8));
        return new CareerEditor.Output(newName.substring(0,newName.length()-4)+"_Restore.zip","application/zip",newName,zip(entries));
    }
}
