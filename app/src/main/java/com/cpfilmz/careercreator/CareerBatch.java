package com.cpfilmz.careercreator;

import java.io.IOException;
import java.util.*;

/** Pure batch planning; each generated save is verified and released before generating the next. */
public final class CareerBatch {
    public static final int LIMIT=20;
    public enum Mode { CMG, SLAM_ZIP, HYBRID }
    private CareerBatch(){}
    public static String customName(String input){
        if(input==null||input.trim().isEmpty())return null;
        String s=input.trim();
        if(s.toLowerCase(Locale.ROOT).endsWith(".cmg"))s=s.substring(0,s.length()-4);
        if(!s.matches("[A-Za-z0-9_-]{1,40}")||!InstallNames.isExportedCareerName(s+".CMG"))
            throw new IllegalArgumentException("Use 1–40 letters, numbers, underscores or hyphens (optional .CMG).");
        return s+".CMG";
    }
    public static final class Entry{
        public final CareerEngine.Player player;
        public final String custom;
        public Entry(CareerEngine.Player player,String input){
            if(player==null)throw new IllegalArgumentException("Select a player.");
            this.player=player;this.custom=customName(input);
        }
        public String label(){return custom==null?"Default surname":custom;}
    }
    public static void validateQueue(List<Entry> entries,CareerEngine.Save roster,CareerEngine.Save source){
        if(entries==null||entries.isEmpty()||entries.size()>LIMIT)throw new IllegalArgumentException("Queue 1–"+LIMIT+" players.");
        if(source==null||source.selector==null||!source.selector.progressed())throw new IllegalArgumentException("Import a progressed template first.");
        Set<Integer> ids=new HashSet<>();
        for(Entry e:entries){
            if(!ids.add(e.player.id))throw new IllegalArgumentException("A player is already in the queue.");
            CareerEngine.candidate(roster,source,e.player);
        }
    }
    public static CareerEngine.Output generateVerified(CareerEngine.Save source,CareerEngine.Candidate c,String custom)throws IOException{
        CareerEngine.Output out=CareerEngine.generate(source,c);
        if(custom!=null){String name=customName(custom);if(name!=null)out=out.renamed(name);}
        CareerEngine.Save check=CareerEngine.parse(out.bytes,true);
        if(check.selector==null||check.selector.playerId!=c.player.id||check.selector.teamId!=c.team.id
            ||check.selector.progressWord!=source.selector.progressWord||check.controlled().face!=c.player.face||!check.controlled().name.equals(c.player.name))
            throw new IOException("Re-parsed save did not match the selected player.");
        return out;
    }
    public static String uniqueOutputName(String preferred,Set<String> destination,Collection<Set<String>> sidecars){
        if(preferred==null||!preferred.matches("[A-Za-z0-9_-]+\\.CMG")||!InstallNames.isExportedCareerName(preferred))
            throw new IllegalArgumentException("Invalid preferred career name.");
        Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);used.addAll(destination);
        // Reserve the stem for both individual and packaged output formats.
        for(String f:destination){
            String low=f.toLowerCase(Locale.ROOT);
            if(low.endsWith("_slam.zip")||low.endsWith("_install.zip")){
                int last=f.lastIndexOf('_');
                used.add(f.substring(0,last)+".CMG");
            }
        }
        return InstallNames.unique(preferred,used,sidecars);
    }
    /** A retrofit may only use an untouched CMG produced from this exact template. */
    public static CareerEngine.Player verifyExisting(byte[] bytes,CareerEngine.Save roster,CareerEngine.Save source)throws IOException{
        if(roster==null||source==null||source.selector==null||!source.selector.progressed())
            throw new IOException("Import the matching roster and progressed template first.");
        CareerEngine.Save actual=CareerEngine.parse(bytes,true);
        if(actual.selector==null||actual.controlled()==null)throw new IOException("Selected CMG has no recognized controlled player.");
        CareerEngine.Player found=null;
        for(CareerEngine.Player p:roster.players){
            if(p.nbaTeams().size()!=1||p.face!=actual.controlled().face||!p.name.trim().equalsIgnoreCase(actual.controlled().name.trim()))continue;
            CareerEngine.Candidate c;
            try{c=CareerEngine.candidate(roster,source,p);}catch(IllegalArgumentException e){continue;}
            if(c.player.id!=actual.selector.playerId||c.team.id!=actual.selector.teamId)continue;
            if(found!=null)throw new IOException("Ambiguous player match.");
            found=p;
        }
        if(found==null)throw new IOException("CMG does not match a player in this template.");
        CareerEngine.Output expected=CareerEngine.generate(source,CareerEngine.candidate(roster,source,found));
        if(!Arrays.equals(expected.bytes,bytes))throw new IOException("CMG is not an untouched export from the current template. Use the Save As helper for game-written saves.");
        return found;
    }
    /** Exact plan shared by Android writing and offline multi-player regressions. */
    public static final class Plan{
        public final String careerName;
        public final SlamAnimations.Export output;
        public final Map<SlamAnimations.Kind,byte[]> sidecars;
        public final String summary;
        Plan(String careerName,SlamAnimations.Export output,Map<SlamAnimations.Kind,byte[]> sidecars,String summary){
            this.careerName=careerName;this.output=output;this.sidecars=sidecars;this.summary=summary;
        }
    }
    public static Plan plan(CareerEngine.Output out,CareerEngine.Save roster,CareerEngine.Save career,Mode mode,
                            SlamAnimations.MapFile sig,SlamAnimations.MapFile go,Set<String> destination,Collection<Set<String>> sidecars)throws IOException{
        String name=uniqueOutputName(out.filename,destination,sidecars);
        CareerEngine.Output named=out.renamed(name);
        SlamAnimations.Export packed=SlamAnimations.export(named,roster,career,mode==Mode.SLAM_ZIP,sig,go);
        SlamAnimations.AnimationPayload maps=mode==Mode.HYBRID?SlamAnimations.prepare(name,roster,career,sig,go):null;
        if(!storedName(name,mode).equals(packed.filename))throw new IOException("Unexpected export filename.");
        return new Plan(name,packed,maps==null?Collections.emptyMap():maps.files,maps==null?packed.summary:maps.summary);
    }
    /** Last completed item: holds no CMG bytes, only original selection and verified exact name. */
    public static final class Completed{
        public final Entry entry;
        public final String filename,summary;
        public Completed(Entry entry,String filename,String summary){this.entry=entry;this.filename=filename;this.summary=summary;}
    }
    public interface Writer {
        Completed write(Entry entry,CareerEngine.Output output)throws Exception;
    }
    public interface Progress {void before(Entry entry,int position,int total)throws IOException;}
    public static final class RunResult{
        public final List<Completed> completed;
        public final String failure;
        RunResult(List<Completed> completed,String failure){this.completed=Collections.unmodifiableList(completed);this.failure=failure;}
    }
    /** Stops on the first failure; records only successful, verified writes. */
    public static RunResult run(List<Entry> jobs,CareerEngine.Save roster,CareerEngine.Save source,Writer writer,Progress progress){
        List<Completed> completed=new ArrayList<>();
        try{
            validateQueue(jobs,roster,source);
            for(Entry entry:jobs){
                if(Thread.currentThread().isInterrupted())throw new IOException("Batch interrupted.");
                progress.before(entry,completed.size()+1,jobs.size());
                CareerEngine.Output output=generateVerified(source,CareerEngine.candidate(roster,source,entry.player),entry.custom);
                Completed result=writer.write(entry,output);
                if(result==null||result.entry!=entry)throw new IOException("Missing verified export result.");
                completed.add(result);
            }
            return new RunResult(completed,null);
        }catch(Exception e){return new RunResult(completed,e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
    }
    /** Verify all available existing destination bytes before writing any new aliases. */
    public static Map<SlamAnimations.Kind,byte[]> missingSidecars(Map<SlamAnimations.Kind,byte[]> wanted,Map<SlamAnimations.Kind,byte[]> existing)throws IOException{
        EnumMap<SlamAnimations.Kind,byte[]> missing=new EnumMap<>(SlamAnimations.Kind.class);
        for(Map.Entry<SlamAnimations.Kind,byte[]> e:wanted.entrySet()){
            byte[] old=existing.get(e.getKey());
            if(old==null)missing.put(e.getKey(),e.getValue());
            else if(!Arrays.equals(old,e.getValue()))throw new IOException("Different "+e.getKey().directory+" INI already exists. Refusing to overwrite.");
        }
        return missing;
    }
    public static String storedName(String careerName,Mode mode){
        if(mode==Mode.SLAM_ZIP)return careerName.substring(0,careerName.length()-4)+"_SLAM.zip";
        return careerName;
    }
}
