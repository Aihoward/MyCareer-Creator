import com.cpfilmz.careercreator.*;
import java.nio.file.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Offline broad regression; no saves or INIs written. Run with user-owned fixtures. */
public final class BatchRegression {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static String key(CareerEngine.Player p){return p.name.trim().toLowerCase(Locale.ROOT)+"|"+p.face;}
    static byte[] entry(ZipFile z,String name)throws Exception{
        ZipEntry e=z.getEntry(name);check(e!=null,"missing input entry");
        try(var in=z.getInputStream(e)){return in.readAllBytes();}
    }
    static Map<String,String> rows(byte[] bytes){
        Map<String,String> m=new LinkedHashMap<>();
        for(String raw:new String(bytes,StandardCharsets.UTF_8).split("\\r?\\n")){
            String s=raw.trim();
            if(s.isEmpty()||s.startsWith(";")||s.startsWith("["))continue;
            String[] pair=s.split("=",2);
            check(pair.length==2&&m.put(pair[0],pair[1])==null,"invalid or duplicate output INI row");
        }
        return m;
    }
    static long verifyCrc(byte[] bytes){
        CRC32 c=new CRC32();c.update(bytes,4,bytes.length-4);
        long value=c.getValue();
        check(value==Integer.toUnsignedLong(ByteBuffer.wrap(bytes).getInt()),"invalid output CRC");
        return value;
    }
    static void verifyOutput(byte[] template,CareerEngine.Save career,CareerEngine.Candidate candidate,CareerEngine.Output out){
        byte[] expected=template.clone();
        int off=career.selector.offset;
        ByteBuffer buf=ByteBuffer.wrap(expected);
        buf.putShort(off,(short)candidate.player.id);
        buf.putShort(off+4,(short)candidate.team.id);
        CRC32 c=new CRC32();c.update(expected,4,expected.length-4);
        buf.putInt(0,(int)c.getValue());
        check(Arrays.equals(expected,out.bytes),"unexpected output change");
        check(verifyCrc(out.bytes)==out.checksum,"checksum metadata mismatch");
        check(InstallNames.isExportedCareerName(out.filename),"invalid filename");
        int changes=0;
        for(int i=0;i<template.length;i++)if(template[i]!=out.bytes[i])changes++;
        check(changes==out.changedBytes,"change count mismatch");
    }
    static void compareParsed(CareerEngine.Save source,CareerEngine.Save parsed,CareerEngine.Candidate c){
        check(parsed.selector!=null&&parsed.selector.playerId==c.player.id&&parsed.selector.teamId==c.team.id
            &&parsed.selector.progressWord==source.selector.progressWord,"parsed selector mismatch");
        check(parsed.controlled().name.equals(c.player.name)&&parsed.controlled().face==c.player.face,"parsed selected identity mismatch");
        check(parsed.players.size()==source.players.size()&&parsed.teams.size()==source.teams.size(),"table size changed");
        for(int i=0;i<source.players.size();i++){
            var a=source.players.get(i);var b=parsed.players.get(i);
            check(a.id==b.id&&a.face==b.face&&a.name.equals(b.name)&&a.lastName.equals(b.lastName),"player identity changed");
        }
        for(int i=0;i<source.teams.size();i++){
            var a=source.teams.get(i);var b=parsed.teams.get(i);
            check(a.id==b.id&&a.name.equals(b.name)&&a.abbr.equals(b.abbr)&&a.members.equals(b.members),"team changed");
        }
    }
    public static void main(String[] args)throws Exception{
        check(args.length==2||args.length==3,"usage: roster.ROS progressed.CMG [QOL roster INI ZIP]");
        Path rp=Path.of(args[0]),cp=Path.of(args[1]);
        byte[] rb=Files.readAllBytes(rp),cb=Files.readAllBytes(cp);
        var roster=CareerEngine.parse(rb,false);var career=CareerEngine.parse(cb,true);
        check(career.selector!=null&&career.selector.progressed(),"template must be progressed");
        check(CareerEngine.compatibility(roster,career).compatible,"incompatible roster/template");
        SlamAnimations.MapFile sm=null,gm=null;
        Map<String,String> signatures=null,gotos=null;
        if(args.length==3){
            try(var z=new ZipFile(args[2])){
                var sb=entry(z,"RostersSig/QOL2K.ROS.ini");var gb=entry(z,"rostersGoto/QOL2K.ROS.ini");
                String rn=rp.getFileName().toString();
                sm=SlamAnimations.parse(sb,rn+".ini",rn,SlamAnimations.Kind.SIGNATURE);
                gm=SlamAnimations.parse(gb,rn+".ini",rn,SlamAnimations.Kind.GOTO);
                signatures=rows(sb);gotos=rows(gb);
            }
        }
        Map<String,List<CareerEngine.Player>> index=new HashMap<>();
        for(var p:career.players)index.computeIfAbsent(key(p),k->new ArrayList<>()).add(p);
        int active=0,eligible=0,crossTeam=0,sidecar=0,rejected=0;
        Map<String,Integer> rejectionReasons=new TreeMap<>();
        Set<Integer> teams=new TreeSet<>();
        Set<String> reserved=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        // Test every single-team active roster player. Eligibility is independently checked
        // against the actual career before requesting an output from the production engine.
        for(var p:roster.players){
            if(p.name.isEmpty()||p.nbaTeams().size()!=1)continue;
            active++;
            var matches=index.getOrDefault(key(p),Collections.emptyList());
            String reject=null;
            if(matches.size()!=1)reject="missing or ambiguous name/face";
            else{
                var q=matches.get(0);
                if(q.nbaTeams().size()!=1||!q.nbaTeams().get(0).name.trim().equalsIgnoreCase(p.nbaTeams().get(0).name.trim()))reject="different or ambiguous team";
                else if(q.id==career.selector.playerId&&q.nbaTeams().get(0).id==career.selector.teamId)reject="already controlled";
            }
            if(reject!=null){
                boolean refused=false;
                try{CareerEngine.candidate(roster,career,p);}catch(IllegalArgumentException expected){refused=true;}
                check(refused,"ineligible career accepted");
                rejected++;rejectionReasons.merge(reject,1,Integer::sum);continue;
            }
            var c=CareerEngine.candidate(roster,career,p);
            check(c.player==matches.get(0),"candidate mismatch");
            var out=CareerEngine.generate(career,c);
            verifyOutput(cb,career,c,out);
            var standard=SlamAnimations.export(out,roster,career,false,null,null);
            check(standard.filename.equals(out.filename)&&Arrays.equals(standard.bytes,out.bytes)&&standard.animationFiles.isEmpty(),"standard export mismatch");
            String unique=InstallNames.unique(out.filename,reserved,List.of());
            check(reserved.add(unique),"filename collision");
            if(sm!=null){
                var payload=SlamAnimations.prepare(unique,roster,career,sm,gm);
                check(payload.files.size()==2,"missing sidecar");
                var sig=payload.files.get(SlamAnimations.Kind.SIGNATURE);
                var go=payload.files.get(SlamAnimations.Kind.GOTO);
                check(rows(sig).equals(signatures)&&rows(go).equals(gotos),"assignment content changed");
                check(new String(sig,StandardCharsets.UTF_8).contains("for "+unique+"\r\n")
                    &&new String(go,StandardCharsets.UTF_8).contains("for "+unique+"\r\n"),"wrong sidecar career name");
                sidecar++;
            }
            // Full parser scan once per destination team, rather than hundreds of redundant scans.
            if(teams.add(c.team.id))compareParsed(career,CareerEngine.parse(out.bytes,true),c);
            eligible++;
            if(c.switchesTeam())crossTeam++;
            if(eligible%100==0)System.out.println("Checked "+eligible+" eligible outputs...");
        }
        check(active==eligible+rejected&&eligible>0,"incomplete coverage");
        check(Arrays.equals(rb,Files.readAllBytes(rp))&&Arrays.equals(cb,Files.readAllBytes(cp)),"input files changed");
        System.out.printf("PASS: %d single-team roster entries; %d eligible outputs; %d cross-team; %d safe refusals.%n",active,eligible,crossTeam,rejected);
        System.out.println("Refusal reasons: "+rejectionReasons);
        System.out.printf("PASS: %d destination teams fully re-parsed; %d collision-free names; %d optional SLAM payloads.%n",teams.size(),reserved.size(),sidecar);
        System.out.println("PASS inputs unchanged; no files generated. Does not verify gameplay, native autosave, or lineup behavior.");
    }
}
