package com.cpfilmz.careercreator;

import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.io.*;
import java.util.zip.*;

public class ToolkitSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    interface Action{void run()throws Exception;}
    static void reject(Action r)throws Exception{try{r.run();throw new AssertionError("Expected refusal");}catch(IllegalArgumentException|IOException expected){}}
    static FaceSync.Player p(String name,int id){return new FaceSync.Player(name,id,true);}
    static FaceSync.Asset a(int id){return new FaceSync.Asset("pack/png"+id+".iff",id,1024);}
    public static void main(String[] args)throws Exception{
        List<FaceSync.Player> target=Arrays.asList(p("Luka Dončić",101),p("Already Present",102),p("Unknown Player",103),p("Shared A",104),p("Shared B",104),p("Duplicate Asset",105),p("Duplicate Donor",106),p("Wrong Name",107),p("Missing Asset",108),p("Invalid Size",109),new FaceSync.Player("Free Agent",110,false),p("Invalid ID",65535),p("Shared Donor",111));
        List<FaceSync.Player> donor=Arrays.asList(p("Luka Doncic",201),p("Already Present",202),p("Shared A",204),p("Shared B",214),p("Duplicate Asset",205),p("Duplicate Donor",206),p("Duplicate Donor",216),p("Different Name",107),p("Missing Asset",208),p("Invalid Size",209),p("Free Agent",210),p("Shared Donor",211),p("Other Donor",211),p("Invalid ID",212));
        List<FaceSync.Asset> assets=Arrays.asList(a(201),a(202),a(204),a(214),a(205),new FaceSync.Asset("other/png205.iff",205,2048),a(206),a(107),new FaceSync.Asset("png209.iff",209,0),a(210),a(211),a(212));
        FaceSync.Plan plan=FaceSync.plan(target,donor,assets,Set.of(102),false);
        check(plan.matches.size()==1&&plan.matches.get(0).filename().equals("png101.iff")&&plan.matches.get(0).source.face==201,"Name match and safe rename");
        check(plan.present==1&&plan.unmatched==2&&plan.ambiguous==5&&plan.missingAsset==3&&plan.bytes==1024,"Skip accounting: "+plan.summary());
        check(FaceSync.plan(target,donor,assets,Set.of(102),true).matches.size()==2,"Inactive inclusion");
        check(FaceSync.fileId("png0007.IFF")==7&&FaceSync.fileId("png123.iff.bak")==-1&&FaceSync.fileId("face123.iff")==-1,"Filename limits");
        reject(()->FaceSync.requireSpace(1024,FaceSync.RESERVE_BYTES));FaceSync.requireSpace(1024,FaceSync.RESERVE_BYTES+1024);FaceSync.requireSpace(1024,-1);
        Path dir=Path.of(args[0]);byte[] roster=Files.readAllBytes(dir.resolve("QOL2K.ROS"));List<FaceSync.Player> parsed=FaceSync.roster(CareerEngine.parse(roster,false));check(parsed.size()>100,"Real roster parse");
        List<FaceSync.Asset> synthetic=new ArrayList<>();Set<Integer> ids=new HashSet<>();for(FaceSync.Player p:parsed){if(FaceSync.validId(p.face)&&ids.add(p.face))synthetic.add(a(p.face));}
        FaceSync.Plan actual=FaceSync.plan(parsed,parsed,synthetic,Collections.emptySet(),true);
        check(actual.matches.size()>100,"Real roster with synthetic inventory");check(FaceSync.plan(parsed,parsed,synthetic,ids,true).matches.isEmpty(),"Existing files preserved");
        System.out.println("FaceSync: synthetic cross-roster matching, ambiguous identities, storage and existing-file guards passed; QOL2K roster parsed, synthetic inventory "+actual.matches.size()+" eligible.");
        int n=0;
        try(DirectoryStream<Path> saves=Files.newDirectoryStream(dir,"*.CMG")){for(Path f:saves){
            String name=f.getFileName().toString();if(!InstallNames.isExportedCareerName(name))continue;
            byte[] cmg=Files.readAllBytes(f);
            try{CareerEngine.parse(cmg,true);}catch(IllegalArgumentException invalid){continue;}
            EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile> maps=new EnumMap<>(SlamAnimations.Kind.class);
            byte[] sig="[Players]\r\n1=1,2,3\r\n".getBytes(StandardCharsets.UTF_8);
            byte[] go="[Players]\r\n1=TestSetA\r\n".getBytes(StandardCharsets.UTF_8);
            for(SlamAnimations.Kind k:SlamAnimations.Kind.values())maps.put(k,SlamAnimations.parseCareerIni(k==SlamAnimations.Kind.SIGNATURE?sig:go,name,k));
            CareerBackup.Backup capture=CareerBackup.capture(name,cmg,maps);
            CareerEditor.Output archive=CareerBackup.archive(capture);
            CareerBackup.Backup verified=CareerBackup.read(archive.bytes);
            CareerEditor.Output restored=CareerBackup.restore(verified,"Restored.CMG",true,true);
            check(Arrays.equals(restored.bytes,cmg)&&restored.animationFiles.size()==2,"Byte-exact restore");
            check(Arrays.equals(restored.animationFiles.get(SlamAnimations.Kind.SIGNATURE),sig)&&Arrays.equals(restored.animationFiles.get(SlamAnimations.Kind.GOTO),go),"Exact sidecar bytes");
            CareerEditor.Output vanilla=CareerBackup.restore(verified,"Restored.CMG",false,false);
            check(vanilla.animationFiles.isEmpty()&&Arrays.equals(vanilla.bytes,cmg),"Vanilla restore");
            CareerEditor.Output zipped=CareerBackup.restore(verified,"Restored.CMG",true,false);
            Set<String> names=new HashSet<>();try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(zipped.bytes))){ZipEntry e;while((e=z.getNextEntry())!=null)names.add(e.getName());}
            check(names.contains("Saves/Restored.CMG")&&names.contains("SLAM/SigExt/rosters/Restored.CMG.ini")&&names.contains("SLAM/GotoShotExt/rosters/Restored.CMG.ini"),"Restore ZIP paths");
            reject(()->CareerBackup.restore(verified,name,true,true));reject(()->CareerBackup.restore(verified,"../evil.CMG",true,true));
            if(n==0){
                ByteArrayOutputStream out=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(out);ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(archive.bytes))){ZipEntry e;while((e=in.getNextEntry())!=null){byte[] b=in.readAllBytes();if(e.getName().startsWith("Saves/"))b[0]^=1;z.putNextEntry(new ZipEntry(e.getName()));z.write(b);z.closeEntry();}}
                reject(()->CareerBackup.read(out.toByteArray()));reject(()->CareerBackup.read(new byte[]{1,2,3}));reject(()->CareerBackup.read(zipped.bytes));
            }
            check(Arrays.equals(cmg,Files.readAllBytes(f)),"Original fixture unchanged");n++;
        }}
        check(n>0,"No valid fixture");System.out.println("Backup: "+n+" valid real CMG fixtures, byte-exact backups/restores, optional synthetic SLAM maps, ZIP paths, name collision and tampered archive rejection passed.");
    }
}
