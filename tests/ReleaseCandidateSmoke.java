import com.cpfilmz.careercreator.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import java.io.*;

public class ReleaseCandidateSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void reject(Runnable f,String msg){try{f.run();throw new AssertionError("Accepted "+msg);}catch(IllegalArgumentException ok){}}
    static byte[] read(Path p)throws IOException{return Files.readAllBytes(p);}
    static CareerEngine.Player player(CareerEngine.Save r,String name){
        return r.players.stream().filter(p->p.name.equals(name)&&p.nbaTeams().size()==1).findFirst().orElseThrow(()->new AssertionError(name));
    }
    static byte[] entry(ZipFile z,String name)throws IOException{
        ZipEntry e=z.getEntry(name);check(e!=null,"missing "+name);
        try(InputStream in=z.getInputStream(e)){return in.readAllBytes();}
    }
    static Map<String,byte[]> entries(byte[] archive)throws IOException{
        Map<String,byte[]> result=new LinkedHashMap<>();
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(archive))){
            ZipEntry e;while((e=z.getNextEntry())!=null){check(!result.containsKey(e.getName()),"duplicate ZIP entry");result.put(e.getName(),z.readAllBytes());z.closeEntry();}
        }
        return result;
    }
    static Map<String,String> rows(byte[] raw){
        Map<String,String> result=new LinkedHashMap<>();
        for(String line:new String(raw,StandardCharsets.UTF_8).split("\\r?\\n")){
            line=line.trim();if(line.isEmpty()||line.startsWith("[")||line.startsWith(";"))continue;
            String[] kv=line.split("=",2);result.put(kv[0],kv[1]);
        }
        return result;
    }
    public static void main(String[] args)throws Exception{
        Path files=Path.of(args[0]),deliver=Path.of(args[1]);
        byte[] rb=read(files.resolve("QOL2K.ROS")),cb=read(files.resolve("MyCAREERtest.CMG"));
        CareerEngine.Save roster=CareerEngine.parse(rb,false),career=CareerEngine.parse(cb,true);
        check(career.selector.playerId==1161&&career.selector.teamId==6&&career.selector.progressWord==1,"progressed template recognized");
        check(CareerEngine.compatibility(roster,career).compatible,"matching career");
        CareerEngine.Candidate flagg=CareerEngine.candidate(roster,career,player(roster,"Cooper Flagg"));
        check(!flagg.switchesTeam(),"same-team Flagg");
        CareerEngine.Output output=CareerEngine.generate(career,flagg);
        check(Arrays.equals(read(deliver.resolve("Cooper_Flagg_Progression_Diagnostic.CMG")),output.bytes),"Byte-identical to successful Flagg diagnostic");
        check(output.filename.equals("Flagg.CMG"),"Surname only Flagg filename");
        CareerEngine.Save parsed=CareerEngine.parse(output.bytes,true);
        check(parsed.selector.progressWord==1&&parsed.controlled().face==19936,"progress and identity preserved");
        CareerEngine.Candidate w=CareerEngine.candidate(roster,career,player(roster,"Victor Wembanyama"));
        check(w.switchesTeam(),"cross-team warning");CareerEngine.Output wOut=CareerEngine.generate(career,w);check(wOut.filename.equals("Wembanyama.CMG"),"Surname only Wembanyama filename");CareerEngine.Save cross=CareerEngine.parse(wOut.bytes,true);
        check(cross.selector.teamId==26&&cross.selector.progressWord==1&&cross.controlled().face==19600,"cross-team structural result only");
        CareerEngine.Save uninitialized=CareerEngine.parse(read(files.resolve("Victor_Wembanyama_MyCareer.CMG")),true);
        check(!uninitialized.selector.progressed(),"uninitialized source is not ready");
        SlamAnimations.Export plain=SlamAnimations.export(output,roster,career,false,null,null);
        check(plain.filename.equals(output.filename)&&Arrays.equals(plain.bytes,output.bytes),"vanilla mode changed bytes");
        SlamAnimations.Export plainInstaller=SlamAnimations.export(output,roster,career,false,null,null,true);
        Map<String,byte[]> standardZip=entries(plainInstaller.bytes);
        check(standardZip.size()==3&&standardZip.containsKey("INSTALL.bat")&&Arrays.equals(standardZip.get("Saves/Flagg.CMG"),output.bytes)&&plainInstaller.animationFiles.isEmpty(),"vanilla installer ZIP");
        check(new String(standardZip.get("INSTALL.bat"),StandardCharsets.US_ASCII).contains("%APPDATA%\\2K Sports\\NBA 2K14\\Saves"),"Windows install destination");
        byte[] sig,go;
        try(ZipFile z=new ZipFile(files.resolve("rosters.zip").toFile())){
            sig=entry(z,"RostersSig/QOL2K.ROS.ini");go=entry(z,"rostersGoto/QOL2K.ROS.ini");
        }
        SlamAnimations.MapFile sm=SlamAnimations.parse(sig,"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE);
        SlamAnimations.MapFile gm=SlamAnimations.parse(go,"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.GOTO);
        check(sm.count()==744&&gm.count()==89,"expected real fixture counts");
        SlamAnimations.Export pack=SlamAnimations.export(output,roster,career,true,sm,gm);
        Map<String,byte[]> z=entries(pack.bytes);String name=output.filename;
        check(z.size()==5&&Arrays.equals(z.get("Saves/"+name),output.bytes),"ZIP career bytes");
        check(rows(sig).equals(rows(z.get("SLAM/SigExt/rosters/"+name+".ini"))),"all 744 signatures preserved");
        check(rows(go).equals(rows(z.get("SLAM/GotoShotExt/rosters/"+name+".ini"))),"all 89 go-to shots preserved");
        check(Arrays.equals(pack.animationFiles.get(SlamAnimations.Kind.SIGNATURE),z.get("SLAM/SigExt/rosters/"+name+".ini")),"direct SigExt bytes match ZIP");
        check(Arrays.equals(pack.animationFiles.get(SlamAnimations.Kind.GOTO),z.get("SLAM/GotoShotExt/rosters/"+name+".ini")),"direct GotoShotExt bytes match ZIP");
        // Hybrid export: no Saves access, identical raw CMG, and independent sidecar payloads.
        String hybridName=InstallNames.unique(output.filename,Set.of(),List.of(Set.of("FLAGG.CMG.ini"),Set.of("Flagg_2.CMG.ini")));
        check(hybridName.equals("Flagg_3.CMG"),"hybrid collision avoidance across both animation directories");
        SlamAnimations.Export hybridSave=SlamAnimations.export(output.renamed(hybridName),roster,career,false,null,null);
        check(hybridSave.filename.equals(hybridName)&&Arrays.equals(hybridSave.bytes,output.bytes)&&hybridSave.animationFiles.isEmpty(),"hybrid standalone CMG");
        SlamAnimations.AnimationPayload hybrid=SlamAnimations.prepare(hybridName,roster,career,sm,gm);
        check(hybrid.files.size()==2&&rows(hybrid.files.get(SlamAnimations.Kind.SIGNATURE)).equals(rows(sig))&&rows(hybrid.files.get(SlamAnimations.Kind.GOTO)).equals(rows(go)),"hybrid preserves all 833 assignments");
        SlamAnimations.AnimationPayload changedName=SlamAnimations.prepare("Flagg (1).CMG",roster,career,sm,gm);
        check(new String(changedName.files.get(SlamAnimations.Kind.SIGNATURE),StandardCharsets.UTF_8).contains("Flagg (1).CMG")&&rows(changedName.files.get(SlamAnimations.Kind.SIGNATURE)).equals(rows(sig)),"Android chooser suffix used without altering assignments");
        check(SlamAnimations.prepare("Flagg.CMG",roster,career,sm,null).files.size()==1,"hybrid optional single INI");
        for(String invalid:new String[]{"../Flagg.CMG","Flagg.CMG (1)","Flagg.zip","NUL.CMG","Flagg/Bad.CMG","Flagg.CMG.ini"})
            reject(()->SlamAnimations.prepare(invalid,roster,career,sm,gm),"invalid hybrid filename "+invalid);
        reject(()->SlamAnimations.prepare("Flagg.CMG",roster,career,null,null),"no hybrid INIs");
        reject(()->SlamAnimations.prepare("Flagg.CMG",roster,career,gm,sm),"swapped hybrid INI kinds");
        System.out.println("PASS hybrid standalone CMG and standalone animation payloads, all assignments, actual chooser suffix, optional single INI and unsafe-name rejection");
        String instructions=new String(z.get("READ_ME.txt"),StandardCharsets.UTF_8);
        String vanillaInstructions=new String(standardZip.get("READ_ME.txt"),StandardCharsets.UTF_8);
        check(instructions.contains("BEFORE YOUR FIRST GAME")&&instructions.contains("reload that new save")&&instructions.contains("copy the matching career INI"),"hotfix SLAM instructions");
        check(vanillaInstructions.contains("BEFORE YOUR FIRST GAME")&&vanillaInstructions.contains("reload that new save")&&!vanillaInstructions.contains("copy the matching career INI"),"hotfix vanilla instructions");
        String batch=new String(z.get("INSTALL.bat"),StandardCharsets.US_ASCII);
        check(batch.contains("%APPDATA%")&&batch.contains("Flagg.CMG.ini")&&batch.contains("copy /-Y /B"),"installer is included with non-overwrite copying");
        check(InstallNames.unique("Flagg.CMG",Set.of(),List.of()).equals("Flagg.CMG"),"no collision");
        check(InstallNames.isSavesPath("C:\\users\\test\\AppData\\Roaming\\2K Sports\\NBA 2K14\\Saves"),"exact Windows path");
        check(InstallNames.isSavesPath("primary:Winlator/drive_c/users/x/AppData/Roaming/2K Sports/NBA 2K14/Saves"),"exact exposed container path");
        check(!InstallNames.isSavesPath("primary:Downloads/Saves")&&!InstallNames.isSavesPath("primary:2K Sports/NBA 2K14/Saves")&&!InstallNames.isSavesPath("opaque-id"),"wrong or unverifiable path rejected");
        check(InstallNames.unique("Flagg.CMG",Set.of("FLAGG.CMG"),List.of(Set.of("Flagg_2.CMG.ini"))).equals("Flagg_3.CMG"),"collision across folders");
        CareerEngine.Output renamed=output.renamed("Flagg_3.CMG");
        SlamAnimations.Export numbered=SlamAnimations.export(renamed,roster,career,true,sm,gm);
        check(entries(numbered.bytes).containsKey("Saves/Flagg_3.CMG")&&entries(numbered.bytes).containsKey("SLAM/SigExt/rosters/Flagg_3.CMG.ini"),"numbered matching file names");
        reject(()->output.renamed("../bad.CMG"),"unsafe filename");
        check(entries(SlamAnimations.export(output,roster,career,true,sm,null).bytes).size()==4,"optional SigExt alone");
        check(entries(SlamAnimations.export(output,roster,career,true,null,gm).bytes).size()==4,"optional GotoShotExt alone");
        reject(()->SlamAnimations.parse(go,"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE),"wrong INI type");
        reject(()->SlamAnimations.parse(sig,"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.GOTO),"wrong INI type");
        reject(()->SlamAnimations.parse(sig,"Other.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE),"wrong roster filename");
        reject(()->SlamAnimations.parse("[Players]\nG2=1,2\nG2=3,4".getBytes(),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE),"duplicate assignments");
        reject(()->SlamAnimations.parse("[other]\n1=2".getBytes(),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE),"wrong section");
        SlamAnimations.MapFile fake=SlamAnimations.parse("[Players]\nG1415=123,456 ; generic example\nG9999=1,2\n".getBytes(),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE);
        SlamAnimations.Export generic=SlamAnimations.export(output,roster,career,true,fake,null);
        Map<String,String> g=rows(entries(generic.bytes).get("SLAM/SigExt/rosters/"+name+".ini"));
        check(g.size()==1&&g.containsKey("G1415")&&generic.summary.contains("1 unresolved"),"generic matching and skip reporting");
        check(Arrays.equals(rb,read(files.resolve("QOL2K.ROS")))&&Arrays.equals(cb,read(files.resolve("MyCAREERtest.CMG"))),"originals read-only");
        System.out.println("PASS progressed template, exact Flagg diagnostic, experimental cross-team structure, uninitialized template guard");
        System.out.println("PASS standard CMG, 744 signature + 89 go-to assignments, optional imports, generic ID handling and invalid file rejection");
        System.out.println("PASS original inputs unchanged; ZIP paths, CRC, output bytes, surname names, case-insensitive collision avoidance, direct-install payloads, and installer verified");
    }
}
