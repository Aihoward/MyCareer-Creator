package com.cpfilmz.careercreator;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
public class FacePackSmoke{
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    interface Action{void run()throws Exception;}
    static void reject(Action a)throws Exception{try{a.run();throw new AssertionError("Expected rejection");}catch(IOException|IllegalArgumentException expected){}}
    static FaceSync.Player p(String n,int id){return new FaceSync.Player(n,id,true);}
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static byte[] zip(Map<String,byte[]> files)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(out)){for(Map.Entry<String,byte[]> e:files.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}}return out.toByteArray();}
    public static void main(String[] args)throws Exception{
        List<FaceSync.Player> roster=Arrays.asList(p("Luka Dončić",101),p("Braden Smith",102),p("Numeric Only",103),p("Existing Face",104),p("Conflict Player",105),p("Ambiguous Version",106),p("Missing Face",107),p("Other Name",108),p("Manual Player",109),p("Shared Player A",110),p("Shared Player B",110));
        LinkedHashMap<String,byte[]> files=new LinkedHashMap<>();
        files.put("West/SD/png201_Luka Doncic.iff",bytes("FACE_A"));files.put("West/HD/png201_Luka Doncic.iff",bytes("FACE_A_HD"));
        files.put("subfolder/png202.iff",bytes("FACE_B"));
        files.put("png103.iff",bytes("FACE_C"));files.put("png104.iff",bytes("EXISTING"));
        files.put("png105.iff",bytes("WRONG_ID"));
        files.put("a/png206_Ambiguous Version.iff",bytes("X"));files.put("b/png206_Ambiguous Version.iff",bytes("Y"));
        files.put("png999.iff",bytes("FACE_MANUAL"));files.put("global.iff",bytes("NOT_FACE"));
        files.put("maps/face_ids.csv",bytes("name,face_id\nBraden Smith,202\nOther Name,105\n"));
        files.put("nested.rar",bytes("opaque"));byte[] zip=zip(files);
        FacePack.Catalog pack=FacePack.scanZip(new ByteArrayInputStream(zip),null);
        check(pack.assets.size()==10&&pack.maps==1&&pack.nested==1,"ZIP scan: "+pack.summary());
        AutoFaceSync.Plan plan=AutoFaceSync.plan(roster,pack,Set.of(104),true,Map.of());
        check(plan.matches.size()==4&&plan.idOnly==1&&plan.selected(false).size()==3&&plan.present==1&&plan.ambiguous==2,"Plan: "+plan.summary());
        Map<Integer,AutoFaceSync.Match> byId=new HashMap<>();for(AutoFaceSync.Match m:plan.matches)byId.put(m.player.face,m);
        check(byId.get(101).source.sd()&&byId.get(101).source.id==201,"SD and mismatched name");
        check(byId.get(102).source.id==202&&byId.get(102).filename().equals("png102.iff"),"Map remap");
        check(byId.get(108).source.id==105&&!byId.containsKey(105),"Don't use source ID for wrong player");
        check(!byId.containsKey(104)&&!byId.containsKey(106),"Existing/duplicate excluded");
        AutoFaceSync.Plan manual=AutoFaceSync.plan(roster,pack,Set.of(104),true,Map.of(109,"png999.iff"));
        check(manual.matches.stream().anyMatch(m->m.player.face==109&&m.kind==AutoFaceSync.Kind.MANUAL),"Manual source");
        check(AutoFaceSync.plan(roster,pack,Set.of(104),true,Map.of(105,"png105.iff")).matches.stream().noneMatch(m->m.player.face==105),"Conflicting manual blocked");
        check(AutoFaceSync.plan(roster,pack,Set.of(104),true,Map.of(109,"global.iff")).matches.stream().noneMatch(m->m.player.face==109),"Non-face file blocked");
        List<FacePack.Asset> selected=new ArrayList<>();for(AutoFaceSync.Match m:manual.selected(false))selected.add(m.source);
        Set<String> streamed=new HashSet<>();
        FacePack.selected(new ByteArrayInputStream(zip),selected,(asset,stream)->{
            byte[] b=stream.readAllBytes();check(Arrays.equals(b,files.get(asset.path)),"Selected ZIP bytes");
            check(Arrays.equals(FacePack.digest().digest(b),asset.sha),"Digest matches scan");streamed.add(asset.path);
        },null);
        check(streamed.size()==selected.size()&&!streamed.contains("png104.iff")&&!streamed.contains("png103.iff"),"Only selected streams");
        reject(()->FacePack.scanZip(new ByteArrayInputStream(bytes("Rar!")),null));
        reject(()->FacePack.scanZip(new ByteArrayInputStream(zip(Map.of("../png1.iff",bytes("X")))),null));
        reject(()->FacePack.scanZip(new ByteArrayInputStream(zip(Map.of("PNG1.IFF",bytes("x"),"png1.iff",bytes("y")))),null));
        reject(()->FacePack.selected(new ByteArrayInputStream(zip(Map.of("png103.iff",bytes("Y")))),selected,(a,in)->in.readAllBytes(),null));
        // An anonymous ID offset is only a suggested review item, not an automatic match.
        FacePack.Catalog hints=new FacePack.Catalog();List<FaceSync.Player> teams=new ArrayList<>();String[] clubs={"Cleveland Cavaliers","Dallas Mavericks","Boston Celtics","Memphis Grizzlies"};
        for(int i=0;i<16;i++){String team=clubs[i%4];teams.add(new FaceSync.Player("Example Player "+i,2000+i,true,team));hints.addAsset(team+"/SD/png"+(1000+i)+".iff",100,null);}
        AutoFaceSync.Plan hinted=AutoFaceSync.plan(teams,hints,Collections.emptySet(),true,Map.of());
        check(hinted.matches.isEmpty()&&hinted.suggestions.size()==16,"Anonymous team offset never installs. "+hinted.suggestions.size());
        // Existing real roster structure remains supported with zero donor inputs.
        byte[] real=Files.readAllBytes(Path.of(args[0],"QOL2K.ROS"));List<FaceSync.Player> parsed=FaceSync.roster(CareerEngine.parse(real,false));
        FacePack.Catalog synthetic=new FacePack.Catalog();Set<Integer> ids=new HashSet<>();for(FaceSync.Player p:parsed)if(FaceSync.validId(p.face)&&ids.add(p.face))synthetic.addAsset("SD/png"+p.face+".iff",100,null);
        AutoFaceSync.Plan realPlan=AutoFaceSync.plan(parsed,synthetic,Collections.emptySet(),true,Map.of());check(realPlan.idOnly>100&&realPlan.selected(false).isEmpty(),"Real target numeric-only review");
        check(AutoFaceSync.plan(parsed,synthetic,ids,true,Map.of()).matches.isEmpty(),"No existing face overwrite");
        System.out.println("PASS FacePack: direct ZIP streaming, name/CSV remapping, SD preference, ID-only opt-in, manual conflict rejection, anonymous offset review only, selected bytes and SHA, bad paths/duplicates/non-ZIP/changed selection, real QOL2K target parser.");
    }
}
