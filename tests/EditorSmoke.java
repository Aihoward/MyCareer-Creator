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
            check(Arrays.equals(original,s.edit(s.jersey)),"No-op differs");
            int newJersey=s.jersey==77?35:77;
            EnumMap<CareerEditor.Field,Integer> changes=new EnumMap<>(CareerEditor.Field.class);
            for(CareerEditor.Field f:CareerEditor.Field.values())if(s.editable(f))changes.put(f,s.value(f)==f.max()?f.min():f.max());
            check(changes.size()>=12,"Insufficient recognized editor fields");
            Integer overall=s.overallEditable()?(s.overall==99?85:99):null;
            byte[] out=s.edit(newJersey,overall,changes);
            CareerEditor.Session edited=CareerEditor.open(out,"Edited.CMG");
            check(edited.face==s.face&&edited.jersey==newJersey&&edited.slot==s.slot&&edited.progress==s.progress&&edited.team.equals(s.team)&&edited.player.equals(s.player),"Readback mismatch");
            for(CareerEditor.Field f:changes.keySet())check(edited.value(f)==changes.get(f),"Field reparse mismatch: "+f);
            if(overall!=null)check(edited.overall==overall&&edited.overallCopy==overall,"Overall pair readback failed");
            else check(edited.overall==s.overall&&edited.overallCopy==s.overallCopy,"Locked overall changed");
            check(Arrays.equals(saved,original)&&Arrays.equals(original,Files.readAllBytes(path)),"Original changed");
            check(s.jersey>99||Arrays.equals(original,CareerEditor.open(s.edit(newJersey),"JerseyOnly.CMG").edit(s.jersey)),"Reversible jersey failed");
            var unchanged=new EnumMap<CareerEditor.Field,Integer>(CareerEditor.Field.class);
            for(CareerEditor.Field f:CareerEditor.Field.values())if(s.editable(f))unchanged.put(f,s.value(f));
            check(Arrays.equals(original,s.edit(s.jersey,s.overall,unchanged)),"Unchanged fields lost original encoding");
            reject(()->s.edit(s.jersey,null,Map.of(CareerEditor.Field.THREE,100)));
            reject(()->s.edit(s.jersey,null,Map.of(CareerEditor.Field.SHOT_TENDENCY,101)));
            reject(()->s.edit(s.jersey,100,Map.of()));
            if(!s.overallEditable())reject(()->s.edit(s.jersey,s.overall==99?98:99,Map.of()));
            reject(()->s.edit(-1));reject(()->s.edit(s.jersey==101?102:101));reject(()->s.edit(65536));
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
            CareerEditor.Output zip=CareerEditor.export(s,"Edited.CMG",newJersey,overall,changes,maps,donors);
            int count=0;
            try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(zip.bytes))){
                ZipEntry e;while((e=z.getNextEntry())!=null){count++;byte[] b=z.readAllBytes();String text=new String(b,StandardCharsets.UTF_8);
                    if(e.getName().equals("Saves/Edited.CMG"))check(Arrays.equals(b,out),"ZIP CMG differs");
                    if(e.getName().contains("SigExt"))check(text.contains(g+"=11,12,13 ; target")&&text.contains(d+"=11,12,13 ; donor")&&text.contains("9999=4,5,6"),"Signature entries changed incorrectly");
                    if(e.getName().contains("GotoShotExt"))check(text.contains(g+"=TestSetB")&&text.contains("9999=TestSetC"),"Go-to entries changed incorrectly");
                }
            }
            check(count==4,"Unexpected ZIP content");
            CareerEditor.Output hybrid=CareerEditor.export(s,"Edited.CMG",newJersey,overall,changes,maps,donors,true);
            check(hybrid.filename.equals("Edited.CMG")&&hybrid.careerName.equals("Edited.CMG")&&Arrays.equals(hybrid.bytes,out),"Hybrid CMG does not match the edited save");
            check(hybrid.animationFiles.size()==2,"Hybrid must carry both sidecars");
            for(var entry:hybrid.animationFiles.entrySet()){
                String pathName="SLAM/"+entry.getKey().directory+"/rosters/Edited.CMG.ini";
                boolean found=false;
                try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(zip.bytes))){
                    ZipEntry e;while((e=z.getNextEntry())!=null)if(e.getName().equals(pathName)){
                        check(Arrays.equals(z.readAllBytes(),entry.getValue()),"ZIP/direct sidecars differ");found=true;
                    }
                }
                check(found,"Matching sidecar path not found");
            }
            CareerEditor.Output kept=CareerEditor.export(s,"Edited.CMG",newJersey,overall,changes,maps,Map.of(),true);
            check(Arrays.equals(kept.animationFiles.get(SlamAnimations.Kind.SIGNATURE),sig.getBytes())&&Arrays.equals(kept.animationFiles.get(SlamAnimations.Kind.GOTO),go.getBytes()),"Unchanged maps must be exact original bytes");
            CareerEditor.Output vanilla=CareerEditor.export(s,"Edited.CMG",newJersey,overall,changes,Map.of(),Map.of(),false);
            check(vanilla.animationFiles.isEmpty()&&Arrays.equals(vanilla.bytes,out)&&vanilla.filename.equals("Edited.CMG"),"Vanilla changed the CMG or includes animations");
            try{CareerEditor.export(s,"Edited.CMG",newJersey,overall,changes,Map.of(),Map.of(),true);throw new AssertionError("Direct SLAM without matching maps allowed");}catch(IllegalArgumentException expected){}

            reject(()->s.importAnimation(sig.getBytes(),"Wrong.CMG.ini",SlamAnimations.Kind.SIGNATURE));
            var ambiguous=s.importAnimation(("[Players]\n"+g+"=1\n"+s.face+"=2\n").getBytes(),s.filename+".ini",SlamAnimations.Kind.SIGNATURE);
            check(s.animationKey(ambiguous)==null,"Ambiguous key permitted");
            try{CareerEditor.export(s,s.filename,s.jersey,maps,donors);throw new AssertionError("Same filename allowed");}catch(IllegalArgumentException expected){}
            accepted++;
        }
        }
        check(tested>=4&&accepted>=4,"Not enough compatible fixtures");
        System.out.println("PASS: "+tested+" career fixtures: no-op, combined jersey/attributes/tendencies and guarded overall, preserved cyberface, independent reparse, checksums, source preservation; "+accepted+" matching INI/ZIP/direct install payload and vanilla cases, conflict and ambiguity refusals.");
    }
}
