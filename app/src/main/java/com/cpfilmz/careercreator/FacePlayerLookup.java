package com.cpfilmz.careercreator;
import java.util.*;

/** Search every named roster slot by player identity, independent of pack path or NBA team. */
final class FacePlayerLookup {
    private FacePlayerLookup(){}
    static String key(FaceSync.Player p){return FaceSync.key(p.name)+"|"+p.face;}
    static final class Row {
        final FaceSync.Player player;final String fileStatus,packStatus,searchKey;final AutoFaceSync.Match match;final boolean inScope,ambiguous;
        final List<FacePack.Asset> candidates;
        Row(FaceSync.Player p,String file,String pack,AutoFaceSync.Match m,boolean scope,boolean ambiguous,List<FacePack.Asset> candidates){player=p;searchKey=FaceSync.key(p.name);fileStatus=file;packStatus=pack;match=m;inScope=scope;this.ambiguous=ambiguous;this.candidates=candidates;}
        String rosterTeam(){return player.team.isEmpty()?"No current NBA team":player.team;}
        String filename(){return FaceSync.validId(player.face)?"png"+player.face+".iff":"Invalid/unassigned face ID";}
        String title(){return player.name+"\n"+rosterTeam()+" • "+fileStatus+(inScope?"":" • Outside active NBA filter")+"\nPack: "+packStatus;}
        String details(){
            return "Your roster: "+rosterTeam()+"\nRoster scope: "+(player.active?"Active NBA team":"Non-active or unassigned roster slot")+"\nTarget face: "+filename()+"\nGame folder: "+fileStatus+"\nPack: "+packStatus
              +(ambiguous?"\nShared ID or duplicate player identity — automatic installation blocked.":"")
              +(match==null?"":"\nSource face: "+match.source.basename()+"\nPack path (not your team): "+match.source.path+"\nEvidence: "+match.evidence())
              +(candidates.isEmpty()?"":"\nNamed pack files: "+candidates.size()+" (inspect variants to verify)")
              +(fileStatus.equals("Face file present")?"\nFile presence does not verify the player's appearance.":"");
        }
    }
    static List<Row> rows(List<FaceSync.Player> roster,Set<Integer> installed,AutoFaceSync.Plan plan,boolean includeOther){
        return rows(roster,installed,plan,includeOther,null);
    }
    static List<Row> rows(List<FaceSync.Player> roster,Set<Integer> installed,AutoFaceSync.Plan plan,boolean includeOther,FacePack.Catalog catalog){
        Map<String,FaceSync.Player> unique=new LinkedHashMap<>();
        Map<String,Set<Integer>> nameIds=new HashMap<>();Map<Integer,Set<String>> idNames=new HashMap<>();
        for(FaceSync.Player p:roster){
            String name=FaceSync.key(p.name);if(name.isEmpty())continue;
            FaceSync.Player previous=unique.get(key(p));if(previous==null||(!previous.active&&p.active))unique.put(key(p),p);
            nameIds.computeIfAbsent(name,n->new HashSet<>()).add(p.face);idNames.computeIfAbsent(p.face,id->new HashSet<>()).add(name);
        }
        Map<String,AutoFaceSync.Match> matches=new HashMap<>();
        if(plan!=null)for(AutoFaceSync.Match m:plan.matches)matches.put(key(m.player),m);
        Map<String,List<FacePack.Asset>> candidates=new HashMap<>();Set<String> conflicts=new HashSet<>();
        if(catalog!=null)for(FacePack.Asset a:catalog.assets){
            Set<String> names=FacePack.pathNames(a,nameIds.keySet());
            names.addAll(catalog.linkedNames.getOrDefault(a.path,Collections.emptySet()));
            names.addAll(catalog.idNames.getOrDefault(a.id,Collections.emptySet()));
            if(names.size()>1)conflicts.addAll(names);
            for(String name:names)candidates.computeIfAbsent(name,k->new ArrayList<>()).add(a);
        }
        List<Row> out=new ArrayList<>();
        for(FaceSync.Player p:unique.values()){
            boolean valid=FaceSync.validId(p.face),inScope=includeOther||p.active,ambiguous=nameIds.get(FaceSync.key(p.name)).size()!=1||idNames.get(p.face).size()!=1;
            String file=!valid?"Invalid face ID":installed==null?"Game folder not checked":installed.contains(p.face)?"Face file present":"Face file missing";
            AutoFaceSync.Match match=matches.get(key(p));
            List<FacePack.Asset> named=candidates.getOrDefault(FaceSync.key(p.name),Collections.emptyList());
            String pack=!valid?"Invalid face ID":ambiguous?"Ambiguous roster identity":plan==null?"Pack not scanned":
                match!=null?(match.kind==AutoFaceSync.Kind.PREVIEW_PATTERN?"Inferred name/ID match — review":match.kind==AutoFaceSync.Kind.ID_ONLY?"Same ID only — identity unverified":match.kind==AutoFaceSync.Kind.COMMUNITY?"Community checksum match — review":match.kind==AutoFaceSync.Kind.REMEMBERED?"Remembered exact-file match":"Named face found in pack"):
                conflicts.contains(FaceSync.key(p.name))?"Conflicting name evidence — inspect only":!named.isEmpty()?"Named candidate(s) found — inspect before installing":!inScope?"Outside active NBA filter":"No usable match identified";
            if(!inScope&&match!=null)pack+=" • outside install scope";
            out.add(new Row(p,file,pack,match,inScope,ambiguous,named));
        }
        out.sort(Comparator.comparing((Row r)->r.player.name,String.CASE_INSENSITIVE_ORDER).thenComparingInt(r->r.player.face));return out;
    }
    static boolean nameMatches(Row r,String query){
        String q=FaceSync.key(query);return q.isEmpty()||r.searchKey.contains(q);
    }
}
