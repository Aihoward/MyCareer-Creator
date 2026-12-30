import com.cpfilmz.careercreator.*;
import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

public class EditorSmoke{
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void reject(Runnable r){try{r.run();throw new AssertionError("Expected refusal");}catch(IllegalArgumentException expected){}}
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);int tested=0,accepted=0;
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"*.CMG")){
        for(Path path:files){
            byte[] original=Files.readAllBytes(path),saved=original.clone();
            CareerEditor.Session s;
            try{s=CareerEditor.open(original,path.getFileName().toString());}
            catch(IllegalArgumentException invalid){System.out.println("Unsupported/undrafted fixture refused: "+path.getFileName());continue;}
            tested++;
            check(Arrays.equals(original,s.edit(s.face,s.jersey)),"No-op differs");
            int newFace=(s.face+1)%65536,newJersey=s.jersey==77?35:77;
            byte[] out=s.edit(newFace,newJersey);
            CareerEditor.Session edited=CareerEditor.open(out,"Edited.CMG");
            check(edited.face==newFace&&edited.jersey==newJersey&&edited.slot==s.slot&&edited.progress==s.progress&&edited.team.equals(s.team)&&edited.player.equals(s.player),"Readback mismatch");
            check(Arrays.equals(saved,original)&&Arrays.equals(original,Files.readAllBytes(path)),"Original changed");
            check(s.jersey>99||Arrays.equals(original,edited.edit(s.face,s.jersey)),"Reversible edits failed"); // special codes remain preserve-only
            reject(()->s.edit(-1,s.jersey));reject(()->s.edit(s.face,101));reject(()->s.edit(65536,s.jersey));
            byte[] broken=original.clone();broken[0]^=1;reject(()->CareerEditor.open(broken,"Bad.CMG"));
            if(!InstallNames.isExportedCareerName(s.filename))continue;
            var maps=new EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile>(SlamAnimations.Kind.class);
            var donors=new EnumMap<SlamAnimations.Kind,String>(SlamAnimations.Kind.class);
            String g="G"+s.slot,d="G"+(s.slot==2?3:2);
            String sig="[Players]\n"+g+"=1,2,3 ; target\n"+d+"=11,12,13 ; donor\n9999=4,5,6\n";
            String go="[Players]\n"+g+"=TestSetA\n"+d+"=TestSetB\n9999=TestSetC\n";
            maps.put(SlamAnimations.Kind.SIGNATURE,s.importAnimation(sig.getBytes(),s.filename+".ini",SlamAnimations.Kind.SIGNATURE));
            maps.put(SlamAnimations.Kind.GOTO,s.importAnimation(go.getBytes(),s.filename+".ini",SlamAnimations.Kind.GOTO));
            donors.put(SlamAnimations.Kind.SIGNATURE,d);donors.put(SlamAnimations.Kind.GOTO,d);
            CareerEditor.Output zip=CareerEditor.export(s,"Edited.CMG",s.face,newJersey,maps,donors);
            int count=0;
            try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(zip.bytes))){
                ZipEntry e;while((e=z.getNextEntry())!=null){count++;byte[] b=z.readAllBytes();String text=new String(b,StandardCharsets.UTF_8);
                    if(e.getName().equals("Saves/Edited.CMG"))check(Arrays.equals(b,s.edit(s.face,newJersey)),"ZIP CMG differs");
                    if(e.getName().contains("SigExt"))check(text.contains(g+"=11,12,13 ; target")&&text.contains(d+"=11,12,13 ; donor")&&text.contains("9999=4,5,6"),"Signature entries changed incorrectly");
                    if(e.getName().contains("GotoShotExt"))check(text.contains(g+"=TestSetB")&&text.contains("9999=TestSetC"),"Go-to entries changed incorrectly");
                }
            }
            check(count==4,"Unexpected ZIP content");
            reject(()->s.importAnimation(sig.getBytes(),"Wrong.CMG.ini",SlamAnimations.Kind.SIGNATURE));
            var ambiguous=s.importAnimation(("[Players]\n"+g+"=1\n"+s.face+"=2\n").getBytes(),s.filename+".ini",SlamAnimations.Kind.SIGNATURE);
            check(s.animationKey(ambiguous)==null,"Ambiguous key permitted");
            try{CareerEditor.export(s,"Edited.CMG",newFace,newJersey,maps,donors);throw new AssertionError("Face+SLAM should refuse");}catch(IllegalArgumentException expected){}
            try{CareerEditor.export(s,s.filename,s.face,s.jersey,maps,donors);throw new AssertionError("Same filename allowed");}catch(IllegalArgumentException expected){}
            accepted++;
        }
        }
        check(tested>=4&&accepted>=4,"Not enough compatible fixtures");
        System.out.println("PASS: "+tested+" career fixtures: no-op, bounded bit editing, independent reparse, checksums, source preservation; "+accepted+" matching INI/ZIP cases, conflict and ambiguity refusals.");
    }
}
