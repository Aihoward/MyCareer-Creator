import com.cpfilmz.careercreator.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public final class BatchSlamSmoke {
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    static byte[] entry(ZipFile z,String name)throws IOException{
        ZipEntry e=z.getEntry(name);check(e!=null,"missing fixture");try(var in=z.getInputStream(e)){return in.readAllBytes();}
    }
    static CareerEngine.Player player(CareerEngine.Save roster,String n){
        return roster.players.stream().filter(p->p.name.equals(n)&&p.nbaTeams().size()==1).findFirst().orElseThrow();
    }
    static void write(Map<String,byte[]> dir,String name,byte[] bytes){
        check(dir.keySet().stream().noneMatch(s->s.equalsIgnoreCase(name)),"overwrite attempted");
        dir.put(name,bytes);
    }
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);byte[] rb=Files.readAllBytes(dir.resolve("QOL2K.ROS")),cb=Files.readAllBytes(dir.resolve("MyCAREERtest.CMG"));
        var roster=CareerEngine.parse(rb,false);var career=CareerEngine.parse(cb,true);
        var ed=player(roster,"Anthony Edwards");var wem=player(roster,"Victor Wembanyama");
        var jobs=List.of(new CareerBatch.Entry(ed,null),new CareerBatch.Entry(wem,null));
        SlamAnimations.MapFile sig,go;
        try(var z=new ZipFile(dir.resolve("rosters.zip").toFile())){
            sig=SlamAnimations.parse(entry(z,"RostersSig/QOL2K.ROS.ini"),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.SIGNATURE);
            go=SlamAnimations.parse(entry(z,"rostersGoto/QOL2K.ROS.ini"),"QOL2K.ROS.ini","QOL2K.ROS",SlamAnimations.Kind.GOTO);
        }
        // Fake directory storage, but the actual APK uses the same generation, batch runner and export plan.
        Map<String,byte[]> exports=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<SlamAnimations.Kind,Map<String,byte[]>> mods=new EnumMap<>(SlamAnimations.Kind.class);
        for(var k:SlamAnimations.Kind.values())mods.put(k,new TreeMap<>(String.CASE_INSENSITIVE_ORDER));
        var plain=CareerBatch.run(jobs,roster,career,(e,out)->{
            var p=CareerBatch.plan(out,roster,career,CareerBatch.Mode.CMG,null,null,exports.keySet(),List.of());
            check(p.sidecars.isEmpty(),"plain had INIs");
            write(exports,p.output.filename,p.output.bytes);return new CareerBatch.Completed(e,p.output.filename,p.summary);
        },(e,n,total)->{});
        check(plain.failure==null&&plain.completed.size()==2&&exports.size()==2,"both vanilla careers written");
        var savedEd=exports.get("Edwards.CMG").clone();var savedWem=exports.get("Wembanyama.CMG").clone();
        // Attach both existing exports with no new CMG and exact matching separate INIs.
        for(var done:plain.completed){
            String name=done.filename;var p=CareerBatch.verifyExisting(exports.get(name),roster,career);
            check(p==done.entry.player,"wrong verified player");
            var wanted=SlamAnimations.prepare(name,roster,career,sig,go).files;
            var missing=CareerBatch.missingSidecars(wanted,Map.of());
            check(missing.size()==2,"missing retrofit sidecars");
            for(var map:missing.entrySet())write(mods.get(map.getKey()),name+".ini",map.getValue());
            check(CareerBatch.missingSidecars(wanted,wanted).isEmpty(),"idempotent attachment");
            try{CareerBatch.missingSidecars(wanted,Map.of(SlamAnimations.Kind.SIGNATURE,new byte[]{1}));throw new AssertionError("existing conflict accepted");}
            catch(IOException expected){}
        }
        check(exports.size()==2&&Arrays.equals(savedEd,exports.get("Edwards.CMG"))&&Arrays.equals(savedWem,exports.get("Wembanyama.CMG")),"retrofit changed CMGs");
        byte[] changed=savedEd.clone();changed[changed.length-1]^=1;
        try{CareerBatch.verifyExisting(changed,roster,career);throw new AssertionError("corrupted CMG accepted");}
        catch(IllegalArgumentException|IOException expected){}
        try{CareerBatch.verifyExisting(Files.readAllBytes(dir.resolve("PORTER2.CMG")),roster,career);throw new AssertionError("native progressed CMG accepted");}
        catch(IllegalArgumentException|IOException expected){}
        System.out.println("PASS attach SLAM for both previously exported CMGs, 4 matching INIs, identical no-op, conflict/changed CMG rejection.");
        // Now export both as hybrid into the same destination. Existing plain careers + INIs
        // require a shared collision-free name per player; both sidecar trees get exact pairs.
        var hybrid=CareerBatch.run(jobs,roster,career,(e,out)->{
            var p=CareerBatch.plan(out,roster,career,CareerBatch.Mode.HYBRID,sig,go,exports.keySet(),List.of(mods.get(SlamAnimations.Kind.SIGNATURE).keySet(),mods.get(SlamAnimations.Kind.GOTO).keySet()));
            check(p.sidecars.size()==2&&p.output.filename.equals(p.careerName),"bad hybrid plan");
            for(var m:p.sidecars.entrySet())write(mods.get(m.getKey()),p.careerName+".ini",m.getValue());
            write(exports,p.output.filename,p.output.bytes);
            return new CareerBatch.Completed(e,p.output.filename,p.summary);
        },(e,n,total)->check(total==2,"batch total"));
        check(hybrid.failure==null&&hybrid.completed.size()==2,"both hybrid items completed");
        check(hybrid.completed.get(0).filename.equals("Edwards_2.CMG")&&hybrid.completed.get(1).filename.equals("Wembanyama_2.CMG"),"collision suffixes");
        for(var k:mods.keySet()){
            check(mods.get(k).size()==4,"four INIs per mod");
            for(var c:hybrid.completed)check(mods.get(k).containsKey(c.filename+".ini"),"matching hybrid INI");
        }
        check(exports.size()==4&&Arrays.equals(savedEd,exports.get("Edwards_2.CMG"))&&Arrays.equals(savedWem,exports.get("Wembanyama_2.CMG")),"hybrid bytes");
        var partial=CareerBatch.run(jobs,roster,career,(e,out)->{
            if(e.player==wem)throw new IOException("Test second-player write failure");
            return new CareerBatch.Completed(e,"Edwards.CMG","verified");
        },(e,n,total)->{});
        check(partial.completed.size()==1&&partial.completed.get(0).entry==jobs.get(0)&&partial.failure.contains("second-player"),"partial completion record");
        check(Arrays.equals(rb,Files.readAllBytes(dir.resolve("QOL2K.ROS")))&&Arrays.equals(cb,Files.readAllBytes(dir.resolve("MyCAREERtest.CMG"))),"source changed");
        System.out.println("PASS same APK batch runner and export plan: Edwards + Wembanyama, two CMGs, four exact-matching INIs, collisions handled, partial failure preserves first result.");
        System.out.println("Directory writes simulated; real Android provider remains device-specific.");
    }
}
