package com.cpfilmz.careercreator;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Pure, conservative cross-roster face matching. Never changes roster data. */
public final class FaceSync {
    public static final long MAX_FACE_BYTES=32L*1024*1024, RESERVE_BYTES=512L*1024*1024;
    private static final Pattern FILE=Pattern.compile("(?i)^png([0-9]{1,5})\\.iff$");
    private FaceSync(){}
    public static final class Player {
        public final String name,team;public final int face;public final boolean active;
        public Player(String name,int face,boolean active){this(name,face,active,"");}
        public Player(String name,int face,boolean active,String team){this.name=name;this.face=face;this.active=active;this.team=team;}
    }
    public static final class Asset{
        public final String path;public final int face;public final long size;
        public Asset(String path,int face,long size){this.path=path;this.face=face;this.size=size;}
    }
    public static final class Match{
        public final String name;public final int destinationFace;public final Asset source;
        Match(String name,int destinationFace,Asset source){this.name=name;this.destinationFace=destinationFace;this.source=source;}
        public String filename(){return "png"+destinationFace+".iff";}
    }
    public static final class Plan{
        public final List<Match> matches;public final int candidates,present,unmatched,ambiguous,missingAsset;public final long bytes;
        Plan(List<Match> matches,int candidates,int present,int unmatched,int ambiguous,int missingAsset,long bytes){
            this.matches=Collections.unmodifiableList(new ArrayList<>(matches));this.candidates=candidates;this.present=present;this.unmatched=unmatched;this.ambiguous=ambiguous;this.missingAsset=missingAsset;this.bytes=bytes;
        }
        public String summary(){return matches.size()+" missing faces ready to install ("+String.format(Locale.ROOT,"%.1f MiB",bytes/1048576.0)+")\n"+present+" already present • "+unmatched+" no donor name match • "+ambiguous+" ambiguous/unusable IDs • "+missingAsset+" missing, duplicate or invalid pack files";}
    }
    public static int fileId(String name){
        if(name==null)return -1;
        Matcher m=FILE.matcher(name);if(!m.matches())return -1;
        int id=Integer.parseInt(m.group(1));return id<=65535?id:-1;
    }
    public static boolean validId(int id){return id>0&&id<65535;}
    static String key(String name){
        if(name==null)return "";
        return Normalizer.normalize(name,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
          .replaceAll("\\p{M}","").replaceAll("[‘’'\\u0060.]", "").replaceAll("[\\p{Pd}\\s]+"," ").trim();
    }
    public static List<Player> roster(CareerEngine.Save save){
        if(save==null||save.career)throw new IllegalArgumentException("Choose a valid roster (.ROS), not a career.");
        List<Player> out=new ArrayList<>();
        for(CareerEngine.Player p:save.players)if(!key(p.name).isEmpty())out.add(new Player(p.name,p.face,p.nbaTeams().size()==1,p.teamLabel()));
        return out;
    }
    private static Map<String,Set<Integer>> byName(List<Player> players){
        Map<String,Set<Integer>> result=new HashMap<>();
        for(Player p:players){String k=key(p.name);if(!k.isEmpty())result.computeIfAbsent(k,x->new HashSet<>()).add(p.face);}
        return result;
    }
    private static Map<Integer,Set<String>> byFace(List<Player> players){
        Map<Integer,Set<String>> result=new HashMap<>();
        for(Player p:players){String k=key(p.name);if(!k.isEmpty())result.computeIfAbsent(p.face,x->new HashSet<>()).add(k);}
        return result;
    }
    /** All installed IDs are preserved, even if their files are corrupt; no automatic replacement. */
    public static Plan plan(List<Player> target,List<Player> donor,Collection<Asset> assets,Set<Integer> installed,boolean includeOther){
        Map<String,Set<Integer>> tNames=byName(target),dNames=byName(donor);
        Map<Integer,Set<String>> tFaces=byFace(target),dFaces=byFace(donor);
        Map<Integer,List<Asset>> files=new HashMap<>();for(Asset a:assets)files.computeIfAbsent(a.face,k->new ArrayList<>()).add(a);
        List<Match> matches=new ArrayList<>();
        Set<String> handled=new HashSet<>();int candidates=0,present=0,unmatched=0,ambiguous=0,missing=0;long bytes=0;
        for(Player p:target){
            String k=key(p.name);if(k.isEmpty()||(!includeOther&&!p.active)||!handled.add(k+"|"+p.face))continue;
            candidates++;
            if(installed.contains(p.face)){present++;continue;}
            if(!validId(p.face)||tNames.get(k).size()!=1||tFaces.get(p.face).size()!=1){ambiguous++;continue;}
            Set<Integer> ids=dNames.get(k);
            if(ids==null){unmatched++;continue;}
            if(ids.size()!=1){ambiguous++;continue;}
            int id=ids.iterator().next();
            if(!validId(id)||dFaces.get(id).size()!=1){ambiguous++;continue;}
            List<Asset> options=files.get(id);
            if(options==null||options.size()!=1||options.get(0).size<=0||options.get(0).size>MAX_FACE_BYTES){missing++;continue;}
            Asset source=options.get(0);
            matches.add(new Match(p.name,p.face,source));bytes+=source.size;
        }
        matches.sort(Comparator.comparing((Match m)->m.name,String.CASE_INSENSITIVE_ORDER).thenComparingInt(m->m.destinationFace));
        return new Plan(matches,candidates,present,unmatched,ambiguous,missing,bytes);
    }
    public static void requireSpace(long bytes,long available){
        if(available>=0&&(available<RESERVE_BYTES||bytes>available-RESERVE_BYTES))throw new IllegalArgumentException("Not enough free storage for this plan plus a 512 MiB reserve.");
    }
}
