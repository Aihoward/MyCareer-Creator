package com.cpfilmz.careercreator;

import java.util.*;

/** Conservative cross-roster inference from complete named preview groups and independent ID relationships.
 * These are reviewable hypotheses, not image recognition or explicit identity maps.
 */
final class PreviewFaceMatcher {
    private PreviewFaceMatcher(){}
    static final class Link {
        final FacePack.Asset asset;final String name,evidence;final int offset;
        Link(FacePack.Asset a,String n,int o,String e){asset=a;name=n;offset=o;evidence=e;}
    }
    private static final class Group {
        final String path;final Set<String> names=new HashSet<>();
        final Map<Integer,List<FacePack.Asset>> files=new HashMap<>();
        final Map<String,Integer> direct=new HashMap<>(),remaining=new HashMap<>();
        final Set<Integer> leftover=new HashSet<>();
        Group(String path){this.path=path;}
    }
    private static final class Vote {
        final Map<String,Set<String>> groups=new HashMap<>();
        final Set<String> names=new HashSet<>();
        void add(String group,String name){groups.computeIfAbsent(group,k->new HashSet<>()).add(name);names.add(name);}
    }
    static String parent(String p){int i=p.lastIndexOf('/');return i<0?"":p.substring(0,i);}
    private static String lower(String s){return s.toLowerCase(Locale.ROOT);}
    private static boolean qualityFolder(String s){return lower(s).matches("sd|hd|standard[ _-]+definition|high[ _-]+definition");}
    private static FacePack.Asset preferred(List<FacePack.Asset> files){
        if(files.size()==1)return files.get(0);
        FacePack.Asset sd=null;for(FacePack.Asset a:files)if(a.sd()){if(sd!=null)return null;sd=a;}
        return sd;
    }
    static final class PreviewImage {
        final String group,name,key,path;
        PreviewImage(String g,String n,String p){group=g;name=n;key=FaceSync.key(n);path=p;}
    }
    static List<PreviewImage> previews(FacePack.Catalog catalog){
        List<PreviewImage> result=new ArrayList<>();
        // Only an actual image inside a player-named preview folder counts.
        for(FacePack.InventoryEntry e:catalog.inventory){
            if(e.size<=0||!lower(e.path).matches(".*\\.(png|jpg|jpeg|webp)$"))continue;
            String[] parts=e.path.split("/");
            for(int i=0;i+2<parts.length;i++){
                if(!parts[i].equalsIgnoreCase("Previews")||i==0||i+2!=parts.length-1)continue;
                String raw=parts[i+1];if(!FacePack.validName(raw))continue;
                String name=FaceSync.key(raw),image=FaceSync.key(parts[i+2].replaceFirst("(?i)\\.[^.]+$","").replace('_',' '));
                if(!image.equals(name)&&!image.startsWith(name+" "))continue;
                String root=String.join("/",Arrays.copyOfRange(parts,0,i));
                result.add(new PreviewImage(root,raw,e.path));
            }
        }
        return result;
    }
    static Map<String,Link> infer(FacePack.Catalog catalog,Map<String,Set<Integer>> rosterIds,Map<Integer,Set<String>> rosterNames){
        Map<String,Group> groups=new HashMap<>();
        for(PreviewImage preview:previews(catalog)){
            groups.computeIfAbsent(preview.group,Group::new).names.add(preview.key);
        }
        if(groups.isEmpty())return Collections.emptyMap();
        Map<String,Integer> nameOccurrences=new HashMap<>();
        for(Group g:groups.values())for(String n:g.names)nameOccurrences.merge(n,1,Integer::sum);
        Map<Integer,Set<String>> sourceGroups=new HashMap<>();
        for(FacePack.Asset a:catalog.assets){
            if(!a.usable()||!a.numericOnly()||!FaceSync.validId(a.id))continue;
            String dir=parent(a.path);if(qualityFolder(FacePack.basename(dir)))dir=parent(dir);
            Group g=groups.get(dir);if(g==null)continue;
            g.files.computeIfAbsent(a.id,k->new ArrayList<>()).add(a);
            sourceGroups.computeIfAbsent(a.id,k->new HashSet<>()).add(g.path);
        }
        Map<String,List<Group>> collections=new HashMap<>();
        for(Group g:groups.values()){
            if(g.names.size()!=g.files.size()||g.names.size()<4)continue;
            for(String n:g.names){
                Set<Integer> target=rosterIds.get(n);
                if(target==null||target.size()!=1||nameOccurrences.get(n)!=1)continue;
                int id=target.iterator().next();
                if(!FaceSync.validId(id)||rosterNames.getOrDefault(id,Collections.emptySet()).size()!=1)continue;
                (g.files.containsKey(id)?g.direct:g.remaining).put(n,id);
            }
            // Require many same-name/same-ID anchors within every group. Never infer a random
            // permutation of two anonymous lists, or rely on a team's current roster assignment.
            if(g.direct.size()<Math.max(3,(g.names.size()+1)/2))continue;
            g.leftover.addAll(g.files.keySet());g.leftover.removeAll(g.direct.values());
            collections.computeIfAbsent(parent(g.path),k->new ArrayList<>()).add(g);
        }
        Map<String,Link> result=new HashMap<>();
        for(List<Group> family:collections.values()){
            Map<Integer,Vote> votes=new HashMap<>();long ops=0;boolean limit=false;
            outer:for(Group g:family)for(Map.Entry<String,Integer> e:g.remaining.entrySet())for(int id:g.leftover){
                if(++ops>250000){limit=true;break outer;}
                int offset=e.getValue()-id;if(offset!=0)votes.computeIfAbsent(offset,k->new Vote()).add(g.path,e.getKey());
            }
            if(limit)continue;
            int offset=0,best=0,runner=0;Vote winner=null;
            for(Map.Entry<Integer,Vote> e:votes.entrySet()){
                int count=e.getValue().names.size();
                if(count>best){runner=best;best=count;offset=e.getKey();winner=e.getValue();}else runner=Math.max(runner,count);
            }
            boolean strong=winner!=null&&best>=8&&winner.groups.size()>=4&&best>=runner+4&&best>=runner*2;
            for(Group g:family){
                for(Map.Entry<String,Integer> e:g.direct.entrySet())add(result,g,e.getKey(),e.getValue(),0,sourceGroups,
                    "Named preview + identical ID in a complete folder ("+g.direct.size()+" same-ID/name anchors). Inferred; review before installation.");
                if(strong){
                    int local=winner.groups.getOrDefault(g.path,Collections.emptySet()).size();
                    if(best-local>=6&&winner.groups.size()-(local>0?1:0)>=3){
                        for(Map.Entry<String,Integer> e:g.remaining.entrySet()){
                            int id=e.getValue()-offset;
                            if(!g.leftover.contains(id))continue;
                            add(result,g,e.getKey(),id,offset,sourceGroups,
                                "Named preview + ID shift "+(offset>0?"+":"")+offset+" supported by "+best+" player names across "+winner.groups.size()+" complete folders ("+g.direct.size()+" local same-ID anchors). Inferred; review before installation.");
                        }
                    }
                }
                // One-to-one elimination only: a large complete group with every other name
                // and ID linked, no reused IDs, and exactly one remaining pair. Never order-match
                // multiple unknown IDs or assume an anonymous face belongs to a roster player.
                Set<String> missingNames=new HashSet<>(g.names);Set<Integer> unusedIds=new HashSet<>(g.files.keySet());
                int mapped=0;boolean duplicate=false;
                for(String n:g.names){
                    Link l=result.get(n);
                    if(l==null||!g.files.getOrDefault(l.asset.id,Collections.emptyList()).contains(l.asset))continue;
                    if(!unusedIds.remove(l.asset.id))duplicate=true;
                    missingNames.remove(n);mapped++;
                }
                if(!duplicate&&mapped>=5&&missingNames.size()==1&&unusedIds.size()==1){
                    String name=missingNames.iterator().next();int id=unusedIds.iterator().next();
                    Set<String> claimed=catalog.idNames.getOrDefault(id,Collections.emptySet());
                    if(nameOccurrences.getOrDefault(name,0)==1&&(claimed.isEmpty()||claimed.equals(Collections.singleton(name)))&&!result.containsKey(name))
                        add(result,g,name,id,0,sourceGroups,"Named preview + one remaining file in a complete folder; "+mapped+" other named IDs linked. Inferred by elimination; review before installation.");
                }
            }
        }
        return result;
    }
    private static void add(Map<String,Link> result,Group g,String n,int id,int offset,Map<Integer,Set<String>> sourceGroups,String evidence){
        if(sourceGroups.getOrDefault(id,Collections.emptySet()).size()!=1)return;
        List<FacePack.Asset> files=g.files.get(id);if(files==null)return;
        FacePack.Asset a=preferred(files);if(a!=null)result.put(n,new Link(a,n,offset,evidence));
    }
}
