package com.cpfilmz.careercreator;

import java.util.*;

/** Identity evidence and collision-safe planning, independent of Android. */
public final class AutoFaceSync {
    private AutoFaceSync(){}
    public enum Kind { NAME, ID_ONLY, MANUAL, PREVIEW_PATTERN, REMEMBERED, COMMUNITY }
    public static final class Match{
        public final FaceSync.Player player;public final FacePack.Asset source;public final Kind kind;private final String detail;
        Match(FaceSync.Player p,FacePack.Asset source,Kind kind){this(p,source,kind,"");}
        Match(FaceSync.Player p,FacePack.Asset source,Kind kind,String detail){this.player=p;this.source=source;this.kind=kind;this.detail=detail;}
        public String filename(){return "png"+player.face+".iff";}
        public String evidence(){return !detail.isEmpty()?detail:kind==Kind.REMEMBERED?"Previously confirmed exact SHA-256":kind==Kind.COMMUNITY?"Imported community identity (exact SHA-256; review required)":kind==Kind.NAME?"Pack name/map":kind==Kind.ID_ONLY?"Same ID only — verify numbering":"Manually confirmed";}
    }
    public static final class Plan{
        public final List<Match> matches;
        public final List<FaceSync.Player> eligible,unresolved;
        public final int present,ambiguous,idOnly,preview,community,remembered;
        public final Map<Integer,Suggestion> suggestions;
        public final long bytes;
        Plan(List<Match> matches,List<FaceSync.Player> eligible,List<FaceSync.Player> unresolved,int present,int ambiguous,Map<Integer,Suggestion> suggestions){
            this.matches=Collections.unmodifiableList(matches);this.eligible=Collections.unmodifiableList(eligible);this.unresolved=Collections.unmodifiableList(unresolved);
            this.present=present;this.ambiguous=ambiguous;this.suggestions=Collections.unmodifiableMap(suggestions);
            int ids=0,pv=0,co=0,re=0;long total=0;for(Match m:matches){if(m.kind==Kind.ID_ONLY)ids++;if(m.kind==Kind.PREVIEW_PATTERN)pv++;if(m.kind==Kind.COMMUNITY)co++;if(m.kind==Kind.REMEMBERED)re++;total+=m.source.size;}idOnly=ids;preview=pv;community=co;remembered=re;bytes=total;
        }
        public List<Match> selected(boolean sameIds){return selected(sameIds,false);}
        public List<Match> selected(boolean sameIds,boolean previewMatches){return selected(sameIds,previewMatches,false);}
        public List<Match> selected(boolean sameIds,boolean previewMatches,boolean communityMatches){List<Match> out=new ArrayList<>();for(Match m:matches)if((sameIds||m.kind!=Kind.ID_ONLY)&&(previewMatches||m.kind!=Kind.PREVIEW_PATTERN)&&(communityMatches||m.kind!=Kind.COMMUNITY))out.add(m);return out;}
        public String summary(){return (matches.size()-idOnly-preview-community-remembered)+" name/map or manual • "+remembered+" remembered exact faces • "+community+" community matches • "+preview+" inferred cross-roster matches • "+idOnly+" same-ID candidates\n"+present+" already installed • "+unresolved.size()+" unresolved • "+ambiguous+" ambiguous target slots skipped";}
    }
    private static Set<String> claims(FacePack.Catalog catalog,FacePack.Asset asset,Set<String> names){
        Set<String> out=FacePack.pathNames(asset,names);
        out.addAll(catalog.linkedNames.getOrDefault(asset.path,Collections.emptySet()));
        Set<String> declared=catalog.idNames.get(asset.id);if(declared!=null)out.addAll(declared);return out;
    }
    private static FacePack.Asset unique(List<FacePack.Asset> list){
        if(list.size()==1)return list.get(0);
        if(list.size()>1&&list.get(0).sha!=null){
            byte[] first=list.get(0).sha;boolean identical=true;for(FacePack.Asset a:list)if(!Arrays.equals(first,a.sha)){identical=false;break;}
            if(identical)return Collections.min(list,Comparator.comparing((FacePack.Asset a)->!a.sd()).thenComparing(a->a.path));
        }
        // SD/HD variants may have different IDs; only prefer SD when the underlying ID agrees.
        Set<Integer> ids=new HashSet<>();for(FacePack.Asset a:list)ids.add(a.id);
        if(ids.size()>1)return null;
        List<FacePack.Asset> sd=new ArrayList<>();for(FacePack.Asset a:list)if(a.sd())sd.add(a);
        return sd.size()==1?sd.get(0):null;
    }
    public static Plan plan(List<FaceSync.Player> target,FacePack.Catalog catalog,Set<Integer> installed,boolean includeOther,Map<Integer,String> manual){
        Map<String,Set<Integer>> nameIds=new HashMap<>();Map<Integer,Set<String>> idNames=new HashMap<>();
        for(FaceSync.Player p:target){String key=FaceSync.key(p.name);if(key.isEmpty())continue;nameIds.computeIfAbsent(key,k->new HashSet<>()).add(p.face);idNames.computeIfAbsent(p.face,k->new HashSet<>()).add(key);}
        Set<String> names=new HashSet<>(nameIds.keySet());names.addAll(catalog.nameIds.keySet());
        Map<String,List<FacePack.Asset>> byName=new HashMap<>();Map<Integer,List<FacePack.Asset>> byId=new HashMap<>();
        Map<String,FacePack.Asset> byPath=new HashMap<>();Map<String,Set<String>> evidence=new HashMap<>();
        for(FacePack.Asset a:catalog.assets){
            if(!a.usable())continue;
            Set<String> claim=claims(catalog,a,names);evidence.put(a.path,claim);byPath.put(a.path,a);
            if(claim.size()==1)byName.computeIfAbsent(claim.iterator().next(),k->new ArrayList<>()).add(a);
            if(claim.isEmpty()&&a.numericOnly())byId.computeIfAbsent(a.id,k->new ArrayList<>()).add(a);
        }
        Map<String,PreviewFaceMatcher.Link> previewLinks=PreviewFaceMatcher.infer(catalog,nameIds,idNames);
        // An inferred mapping cannot override explicit names/maps or reuse a source linked elsewhere.
        Map<Integer,Set<String>> previewOwners=new HashMap<>();
        for(PreviewFaceMatcher.Link h:previewLinks.values())previewOwners.computeIfAbsent(h.asset.id,k->new HashSet<>()).add(h.name);
        Map<String,Integer> manualCount=new HashMap<>();for(String p:manual.values())manualCount.put(p,manualCount.getOrDefault(p,0)+1);
        List<Match> out=new ArrayList<>();List<FaceSync.Player> eligible=new ArrayList<>(),unresolved=new ArrayList<>();
        int present=0,ambiguous=0;Set<String> handled=new HashSet<>();Set<String> reserved=new HashSet<>(manual.values());
        for(FaceSync.Player p:target){
            String k=FaceSync.key(p.name);if(k.isEmpty()||(!includeOther&&!p.active)||!handled.add(k+"|"+p.face))continue;
            if(installed.contains(p.face)){present++;continue;}
            if(!FaceSync.validId(p.face)||nameIds.get(k).size()!=1||idNames.get(p.face).size()!=1){ambiguous++;continue;}
            eligible.add(p);
            FacePack.Asset picked=null;Kind kind=Kind.NAME;String detail="";String chosen=manual.get(p.face);
            if(chosen!=null){
                FacePack.Asset a=byPath.get(chosen);Set<String> e=evidence.get(chosen);
                if(a!=null&&(a.id>0||(e!=null&&e.contains(k)))&&manualCount.get(chosen)==1&&(e.isEmpty()||(e.size()==1&&e.contains(k)))){picked=a;kind=Kind.MANUAL;}
            }else{
                Set<Integer> declared=catalog.nameIds.get(k);
                if(declared==null||declared.size()==1){
                    List<FacePack.Asset> named=new ArrayList<>(byName.getOrDefault(k,Collections.emptyList()));
                    // Conflicting map vs filename is not silently resolved.
                    named.removeIf(a->reserved.contains(a.path)||(declared!=null&&a.id>=0&&!declared.contains(a.id)));
                    List<FacePack.Asset> confirmed=new ArrayList<>();for(FacePack.Asset a:named)if(k.equals(catalog.localIdentity.get(a.path)))confirmed.add(a);
                    picked=unique(confirmed.isEmpty()?named:confirmed);
                    if(picked!=null){
                        if(catalog.localIdentity.containsKey(picked.path))kind=Kind.REMEMBERED;
                        else if(catalog.communityIdentity.containsKey(picked.path))kind=Kind.COMMUNITY;
                        else if(catalog.previewIdentity.contains(picked.path))detail="Exact full name + explicit png ID on a preview in the same pack folder";
                        else if(catalog.linkedNames.containsKey(picked.path))detail="Exact name evidence in pack path or identical source bytes";
                    }
                    if(picked==null&&declared==null&&byName.getOrDefault(k,Collections.emptyList()).isEmpty()){
                        PreviewFaceMatcher.Link h=previewLinks.get(k);
                        if(h!=null&&!reserved.contains(h.asset.path)&&previewOwners.get(h.asset.id).size()==1){
                            Set<String> claim=evidence.get(h.asset.path);
                            if(claim!=null&&(claim.isEmpty()||(claim.size()==1&&claim.contains(k)))){picked=h.asset;kind=Kind.PREVIEW_PATTERN;detail=h.evidence;}
                        }
                    }
                    if(picked==null&&byName.getOrDefault(k,Collections.emptyList()).isEmpty()&&declared==null){
                        List<FacePack.Asset> same=new ArrayList<>(byId.getOrDefault(p.face,Collections.emptyList()));same.removeIf(a->reserved.contains(a.path)||(previewOwners.containsKey(a.id)&&!previewOwners.get(a.id).contains(k)));
                        picked=unique(same);kind=Kind.ID_ONLY;
                    }
                }
            }
            if(picked==null)unresolved.add(p);else out.add(new Match(p,picked,kind,detail));
        }
        Map<Integer,Set<String>> explicitSourceOwners=new HashMap<>();
        for(Match m:out)if(m.kind!=Kind.PREVIEW_PATTERN&&m.source.id>=0)explicitSourceOwners.computeIfAbsent(m.source.id,x->new HashSet<>()).add(FaceSync.key(m.player.name));
        Iterator<Match> it=out.iterator();while(it.hasNext()){
            Match m=it.next();if(m.kind==Kind.PREVIEW_PATTERN&&explicitSourceOwners.containsKey(m.source.id)&&!explicitSourceOwners.get(m.source.id).equals(Collections.singleton(FaceSync.key(m.player.name)))){unresolved.add(m.player);it.remove();}
        }
        Comparator<FaceSync.Player> nameOrder=Comparator.comparing((FaceSync.Player p)->p.name,String.CASE_INSENSITIVE_ORDER);
        eligible.sort(nameOrder);unresolved.sort(nameOrder);out.sort(Comparator.comparing(m->m.player.name,String.CASE_INSENSITIVE_ORDER));
        return new Plan(out,eligible,unresolved,present,ambiguous,suggest(target,catalog,unresolved,evidence,reserved));
    }
    public static final class Suggestion{
        public final FacePack.Asset source;public final int offset,neighbors,teams;
        Suggestion(FacePack.Asset source,int offset,int neighbors,int teams){this.source=source;this.offset=offset;this.neighbors=neighbors;this.teams=teams;}
        public String explanation(){return "Possible team/number pattern: "+neighbors+" nearby matching team entries across "+teams+" teams. ID offset "+(offset>0?"+":"")+offset+". Not proof of identity.";}
    }
    private static String teamKey(String s){return FaceSync.key(s.replace('_',' '));}
    private static Map<Integer,Suggestion> suggest(List<FaceSync.Player> target,FacePack.Catalog catalog,List<FaceSync.Player> unknown,Map<String,Set<String>> evidence,Set<String> reserved){
        // Offset voting is only a review hint. Never silently convert an offset into an install.
        Map<String,List<FaceSync.Player>> teams=new HashMap<>();
        Map<Integer,Set<String>> targetNames=new HashMap<>();
        for(FaceSync.Player p:target)if(FaceSync.validId(p.face))targetNames.computeIfAbsent(p.face,k->new HashSet<>()).add(FaceSync.key(p.name));
        Set<Integer> used=new HashSet<>();
        for(FaceSync.Player p:target)if(p.active&&!p.team.isEmpty()&&FaceSync.validId(p.face)&&targetNames.get(p.face).size()==1&&used.add(p.face))
            teams.computeIfAbsent(teamKey(p.team),k->new ArrayList<>()).add(p);
        Map<String,Set<String>> aliases=new HashMap<>();
        for(String team:teams.keySet()){
            aliases.computeIfAbsent(team,k->new HashSet<>()).add(team);
            String last=team.endsWith("trail blazers")?"trail blazers":team.substring(team.lastIndexOf(' ')+1);
            aliases.computeIfAbsent(last,k->new HashSet<>()).add(team);
        }
        Map<Integer,Set<String>> sourceTeams=new HashMap<>();
        Map<Integer,List<FacePack.Asset>> assetsById=new HashMap<>();
        for(FacePack.Asset a:catalog.assets)if(a.id>0&&a.numericOnly()){
            Set<String> found=new HashSet<>();
            String[] parts=a.path.split("/");
            for(int i=0;i<parts.length-1;i++){Set<String> t=aliases.get(teamKey(parts[i]));if(t!=null&&t.size()==1)found.addAll(t);}
            if(!found.isEmpty())sourceTeams.computeIfAbsent(a.id,k->new HashSet<>()).addAll(found);
            assetsById.computeIfAbsent(a.id,k->new ArrayList<>()).add(a);
        }
        Map<Integer,String> uniqueTeam=new HashMap<>();
        for(Map.Entry<Integer,Set<String>> e:sourceTeams.entrySet())if(e.getValue().size()==1)uniqueTeam.put(e.getKey(),e.getValue().iterator().next());
        Map<Integer,Map<Integer,String>> votes=new HashMap<>();long operations=0;
        for(Map.Entry<Integer,String> e:uniqueTeam.entrySet()){
            for(FaceSync.Player p:teams.getOrDefault(e.getValue(),Collections.emptyList())){
                if(++operations>500000)return Collections.emptyMap(); // bound large custom packs
                int offset=p.face-e.getKey();if(offset==0)continue;
                votes.computeIfAbsent(offset,k->new HashMap<>()).put(p.face,e.getValue());
            }
        }
        Map<Integer,Suggestion> result=new HashMap<>();
        for(FaceSync.Player p:unknown){
            if(!p.active||p.team.isEmpty())continue;String team=teamKey(p.team);
            Suggestion best=null;int runner=0;
            // Iterate source IDs in the player's team only, not all potential offsets.
            for(Map.Entry<Integer,String> e:uniqueTeam.entrySet()){
                if(!e.getValue().equals(team))continue;
                int offset=p.face-e.getKey();if(offset==0)continue;
                Map<Integer,String> support=votes.get(offset);if(support==null||support.size()<8)continue;
                int nearby=0;Set<String> different=new HashSet<>();
                for(Map.Entry<Integer,String> v:support.entrySet())if(v.getKey()!=p.face&&Math.abs(v.getKey()-p.face)<=32){nearby++;different.add(v.getValue());}
                if(nearby<6||different.size()<3)continue;
                List<FacePack.Asset> options=new ArrayList<>();
                for(FacePack.Asset a:assetsById.getOrDefault(e.getKey(),Collections.emptyList())){
                    Set<String> claim=evidence.get(a.path);
                    if(!reserved.contains(a.path)&&claim!=null&&(claim.isEmpty()||(claim.size()==1&&claim.contains(FaceSync.key(p.name)))))options.add(a);
                }
                FacePack.Asset asset=unique(options);if(asset==null)continue;
                if(best==null||nearby>best.neighbors){if(best!=null)runner=Math.max(runner,best.neighbors);best=new Suggestion(asset,offset,nearby,different.size());}
                else runner=Math.max(runner,nearby);
            }
            if(best!=null&&best.neighbors>=runner+3)result.put(p.face,best);
        }
        return result;
    }
    public static long bytes(Collection<Match> matches){long total=0;for(Match m:matches)total+=m.source.size;return total;}
}
