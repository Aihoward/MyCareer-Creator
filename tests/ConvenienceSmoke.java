import com.cpfilmz.careercreator.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;

public final class ConvenienceSmoke {
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    static void reject(Runnable r,String m){try{r.run();throw new AssertionError("Accepted "+m);}catch(IllegalArgumentException expected){}}
    static byte[] entry(ZipFile z,String name)throws IOException{
        ZipEntry e=z.getEntry(name);check(e!=null,"missing fixture");try(var in=z.getInputStream(e)){return in.readAllBytes();}
    }
    static Map<String,byte[]> entries(byte[] zip)throws IOException{
        Map<String,byte[]> m=new HashMap<>();try(var in=new ZipInputStream(new ByteArrayInputStream(zip))){
            ZipEntry e;while((e=in.getNextEntry())!=null){check(m.put(e.getName(),in.readAllBytes())==null,"duplicate ZIP path");}
        }return m;
    }
    static CareerEngine.Player player(CareerEngine.Save roster,String n){
        return roster.players.stream().filter(p->p.name.equals(n)&&p.nbaTeams().size()==1).findFirst().orElseThrow();
    }
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);Path rp=dir.resolve("QOL2K.ROS"),cp=dir.resolve("MyCAREERtest.CMG");
        byte[] rb=Files.readAllBytes(rp),cb=Files.readAllBytes(cp);
        var roster=CareerEngine.parse(rb,false);var career=CareerEngine.parse(cb,true);
        check(CareerBatch.customName(" ")==null,"default name");
        check(CareerBatch.customName("Flagg_2.cmg").equals("Flagg_2.CMG"),"normalized extension");
        check(CareerBatch.customName("Edwards2026").equals("Edwards2026.CMG"),"custom extension");
        for(String s:new String[]{"../x","x.CMG.ini","NUL","COM1","a b","a/b","", "a".repeat(41)}){
            if(s.isEmpty())continue;reject(()->CareerBatch.customName(s),"unsafe custom name");
        }
        check(CareerBatch.uniqueOutputName("Flagg.CMG",Set.of("FLAGG.CMG","Flagg_2_SLAM.zip","flagg_3_Install.ZIP"),List.of(Set.of("Flagg_4.CMG.ini"))).equals("Flagg_5.CMG"),"collision across modes and sidecars");
        var flagg=player(roster,"Cooper Flagg");var wemby=player(roster,"Victor Wembanyama");var edwards=player(roster,"Anthony Edwards");
        List<CareerBatch.Entry> queue=new ArrayList<>();
        queue.add(new CareerBatch.Entry(flagg,"Custom"));
        queue.add(new CareerBatch.Entry(wemby,"Custom"));
        queue.add(new CareerBatch.Entry(edwards,null));
        Set<Integer> seen=new HashSet<>();for(var e:queue)seen.add(e.player.id);
        for(var p:roster.players){
            if(queue.size()==CareerBatch.LIMIT)break;
            if(p.name.isEmpty()||p.nbaTeams().size()!=1||seen.contains(p.id))continue;
            try{CareerEngine.candidate(roster,career,p);queue.add(new CareerBatch.Entry(p,null));seen.add(p.id);}catch(IllegalArgumentException ignored){}
        }
        check(queue.size()==CareerBatch.LIMIT,"max queue fixture");
        CareerBatch.validateQueue(queue,roster,career);
        reject(()->CareerBatch.validateQueue(List.of(),roster,career),"empty queue");
        reject(()->CareerBatch.validateQueue(List.of(queue.get(0),queue.get(0)),roster,career),"duplicate queue player");
        var tooMany=new ArrayList<>(queue);tooMany.add(queue.get(0));
        reject(()->CareerBatch.validateQueue(tooMany,roster,career),"oversized queue");
        var fresh=CareerEngine.parse(Files.readAllBytes(dir.resolve("Victor_Wembanyama_MyCareer.CMG")),true);
        reject(()->CareerBatch.validateQueue(queue,roster,fresh),"unprogressed template");
        SlamAnimations.MapFile sig,go;
        try(var z=new ZipFile(dir.resolve("rosters.zip").toFile())){
            sig=SlamAnimations.parse(entry(z,"RostersSig/QOL2K.ROS.ini"),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE);
            go=SlamAnimations.parse(entry(z,"rostersGoto/QOL2K.ROS.ini"),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.GOTO);
        }
        Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);used.add("CUSTOM_SLAM.zip");
        int n=0;
        for(var e:queue){
            var candidate=CareerEngine.candidate(roster,career,e.player);
            var out=CareerBatch.generateVerified(career,candidate,e.custom);
            var baseline=CareerEngine.generate(career,candidate);
            check(Arrays.equals(out.bytes,baseline.bytes),"custom filename changed save data");
            String name=CareerBatch.uniqueOutputName(out.filename,used,List.of());
            var named=out.renamed(name);
            if(n<2){
                var packed=SlamAnimations.export(named,roster,career,true,sig,go);
                var files=entries(packed.bytes);
                check(packed.filename.equals(CareerBatch.storedName(name,CareerBatch.Mode.SLAM_ZIP)),"ZIP name");
                check(Arrays.equals(files.get("Saves/"+name),baseline.bytes),"ZIP career bytes");
                check(files.containsKey("SLAM/SigExt/rosters/"+name+".ini")&&files.containsKey("SLAM/GotoShotExt/rosters/"+name+".ini"),"sidecar paths match");
                check(used.add(packed.filename),"collision");
                check(name.equals(n==0?"Custom_2.CMG":"Custom_3.CMG"),"custom duplicate avoided");
            }else if(n==2){
                var p=SlamAnimations.prepare(name,roster,career,sig,go);
                check(p.files.size()==2&&used.add(CareerBatch.storedName(name,CareerBatch.Mode.HYBRID)),"hybrid map and name");
            }else{
                var plain=SlamAnimations.export(named,roster,career,false,null,null);
                check(plain.filename.equals(CareerBatch.storedName(name,CareerBatch.Mode.CMG))&&Arrays.equals(plain.bytes,baseline.bytes),"plain output");
                check(used.add(plain.filename),"collision");
            }
            n++;
        }
        check(n==CareerBatch.LIMIT,"all queue items generated");
        check(Arrays.equals(rb,Files.readAllBytes(rp))&&Arrays.equals(cb,Files.readAllBytes(cp)),"input changed");
        System.out.println("PASS 20-player batch (max queue): same verified engine bytes, standard/SLAM ZIP/hybrid outputs, collision-safe custom names, source files unchanged.");
        System.out.println("PASS malformed/reserved names, empty/duplicate/oversized queues and unprogressed template rejection.");
        System.out.println("Android persisted URI handling and SAF provider copy/rollback require real-device verification.");
    }
}
