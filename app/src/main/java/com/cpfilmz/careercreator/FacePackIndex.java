package com.cpfilmz.careercreator;

import java.util.*;

/** Full pack-ID inventory with explicit versus inferred name evidence. Read-only; no ID guessing. */
final class FacePackIndex {
    private FacePackIndex(){}
    static final class Row {
        final String key;final int id;
        final Set<String> names=new TreeSet<>(),explicit=new TreeSet<>(),inferred=new TreeSet<>();
        final Set<String> files=new TreeSet<>(),previewPaths=new TreeSet<>();
        final List<FaceSync.Player> targets=new ArrayList<>();
        final List<AutoFaceSync.Match> installable=new ArrayList<>();
        String searchKey="",nameLabel="",status="";int usable;
        Row(String key,int id){this.key=key;this.id=id;}
        String sourceLabel(){return id>=0?"png"+id+".iff":key.startsWith("preview:")?"Source ID unresolved":"Unnumbered file";}
        String title(){return nameLabel+"\n"+sourceLabel()+" • "+status;}
        String detail(Set<Integer> installed,boolean includeOther){
            StringBuilder s=new StringBuilder("Pack source: ").append(sourceLabel()).append("\nIdentity: ").append(status).append("\nUsable face files: ").append(usable);
            if(!explicit.isEmpty())s.append("\nExplicit name/map: ").append(String.join(", ",explicit));
            if(!inferred.isEmpty())s.append("\nInferred name: ").append(String.join(", ",inferred));
            if(!targets.isEmpty()){
                s.append("\n\nSelected roster:");
                for(FaceSync.Player p:targets)s.append("\n").append(p.name).append(" — ").append(p.team.isEmpty()?"No current NBA team":p.team).append("\nTarget: ").append(FaceSync.validId(p.face)?"png"+p.face+".iff":"Invalid ID").append(" • ").append(installed==null?"Game folder not checked":installed.contains(p.face)?"Face file present":"Face file missing").append(!includeOther&&!p.active?" • Outside active filter":"");
            }else s.append("\n\nNo named counterpart found in the selected roster.");
            if(names.isEmpty())s.append("\nA numeric filename alone cannot identify a player.");
            if(names.size()>1)s.append("\nConflicting names: installation from this index is blocked.");
            if(!previewPaths.isEmpty()){s.append("\n\nNamed previews:");int i=0;for(String p:previewPaths){if(i++>=8){s.append("\nMore in the scan report.");break;}s.append("\n").append(p);}}
            if(!files.isEmpty()){s.append("\n\nPack files:");int i=0;for(String f:files){if(i++>=30){s.append("\nMore in the scan report.");break;}s.append("\n").append(f);}}
            if(installable.size()==1){AutoFaceSync.Match m=installable.get(0);s.append("\n\nConversion: ").append(m.source.basename()).append(" → ").append(m.filename()).append("\n").append(m.evidence());}
            return s.toString();
        }
        boolean matches(String nameQuery,String exactNumber){
            if(!exactNumber.isEmpty()){
                if(id>=0&&Integer.toString(id).equals(exactNumber))return true;
                for(FaceSync.Player p:targets)if(Integer.toString(p.face).equals(exactNumber))return true;
                return false;
            }
            return nameQuery.isEmpty()||searchKey.contains(nameQuery);
        }
    }
    static String numberQuery(String s){String q=s.trim().toLowerCase(Locale.ROOT).replaceFirst("^png","").replaceFirst("\\.iff$","");if(!q.matches("[0-9]{1,5}"))return "";return Integer.toString(Integer.parseInt(q));}
    static final class Result {
        final List<Row> rows;final int ids,namedIds,unidentifiedIds,unlinkedPreviews;
        Result(List<Row> rows,int ids,int named,int unknown,int previews){this.rows=rows;this.ids=ids;namedIds=named;unidentifiedIds=unknown;unlinkedPreviews=previews;}
        String summary(){return ids+" source IDs • "+namedIds+" linked to one name • "+unidentifiedIds+" unidentified/conflicting • "+unlinkedPreviews+" named previews without a unique ID";}
    }
    private static String assetKey(FacePack.Asset a){return a.id>=0?"id:"+a.id:"file:"+a.path;}
    static Result build(FacePack.Catalog catalog,List<FaceSync.Player> roster,Set<Integer> installed,AutoFaceSync.Plan plan,boolean all){
        Map<String,Set<Integer>> rosterIds=new HashMap<>();Map<Integer,Set<String>> rosterNames=new HashMap<>();
        Map<String,Map<Integer,FaceSync.Player>> players=new HashMap<>();Map<String,String> display=new HashMap<>();
        for(FaceSync.Player p:roster){
            String n=FaceSync.key(p.name);if(n.isEmpty())continue;display.put(n,p.name);
            rosterIds.computeIfAbsent(n,k->new HashSet<>()).add(p.face);rosterNames.computeIfAbsent(p.face,k->new HashSet<>()).add(n);
            Map<Integer,FaceSync.Player> byId=players.computeIfAbsent(n,k->new HashMap<>());
            FaceSync.Player old=byId.get(p.face);if(old==null||(!old.active&&p.active))byId.put(p.face,p);
        }
        Map<String,List<String>> previews=new HashMap<>();
        for(PreviewFaceMatcher.PreviewImage p:PreviewFaceMatcher.previews(catalog)){
            display.putIfAbsent(p.key,p.name);previews.computeIfAbsent(p.key,k->new ArrayList<>()).add(p.path);
        }
        Set<String> known=new HashSet<>(rosterIds.keySet());known.addAll(catalog.nameIds.keySet());known.addAll(previews.keySet());
        Map<String,Row> rows=new LinkedHashMap<>();
        for(FacePack.InventoryEntry e:catalog.inventory)if(FacePack.face(e.path)&&!e.status.equals("DIRECTORY")){
            int id=FacePack.sourceId(FacePack.basename(e.path));String key=id>=0?"id:"+id:"file:"+e.path;
            Row r=rows.computeIfAbsent(key,k->new Row(k,id));r.files.add(e.path);
        }
        for(FacePack.Asset a:catalog.assets)if(a.usable()){
            Row r=rows.computeIfAbsent(assetKey(a),k->new Row(k,a.id));r.usable++;r.files.add(a.path);
            r.explicit.addAll(FacePack.pathNames(a,known));r.explicit.addAll(catalog.linkedNames.getOrDefault(a.path,Collections.emptySet()));
        }
        for(Row r:rows.values())if(r.id>=0)r.explicit.addAll(catalog.idNames.getOrDefault(r.id,Collections.emptySet()));
        for(PreviewFaceMatcher.Link link:PreviewFaceMatcher.infer(catalog,rosterIds,rosterNames).values()){
            Row r=rows.get(assetKey(link.asset));if(r!=null)r.inferred.add(link.name);
        }
        Map<String,Set<Integer>> linkedIds=new HashMap<>();
        for(Row r:rows.values()){
            r.names.addAll(r.explicit);r.names.addAll(r.inferred);
            if(r.names.size()==1&&r.id>=0&&r.usable>0)linkedIds.computeIfAbsent(r.names.iterator().next(),k->new HashSet<>()).add(r.id);
        }
        int unlinked=0;
        for(Map.Entry<String,List<String>> e:previews.entrySet()){
            if(linkedIds.getOrDefault(e.getKey(),Collections.emptySet()).size()==1)continue;
            Row r=new Row("preview:"+e.getKey(),-1);r.names.add(e.getKey());r.previewPaths.addAll(e.getValue());rows.put(r.key,r);unlinked++;
        }
        if(plan!=null)for(AutoFaceSync.Match m:plan.matches){
            Row r=rows.get(assetKey(m.source));String name=FaceSync.key(m.player.name);
            // Existing planner is the install authority; never create a match from bare numbers.
            if(r!=null&&r.names.size()==1&&r.names.contains(name)&&m.kind!=AutoFaceSync.Kind.ID_ONLY&& (all||m.player.active)&&!installed.contains(m.player.face))r.installable.add(m);
        }
        int count=0,named=0,unknown=0;
        for(Row r:rows.values()){
            if(r.id>=0){count++;if(r.names.size()==1)named++;else unknown++;}
            List<String> pretty=new ArrayList<>();
            for(String name:r.names){pretty.add(display.getOrDefault(name,name));r.targets.addAll(players.getOrDefault(name,Collections.emptyMap()).values());r.previewPaths.addAll(previews.getOrDefault(name,Collections.emptyList()));}
            r.nameLabel=pretty.isEmpty()?"Unidentified player":String.join(" / ",pretty);
            r.status=r.key.startsWith("preview:")?"Preview found, ID not linked":r.names.size()>1?"Conflicting names":r.usable==0?"No usable file":r.names.isEmpty()?"No name evidence":!r.explicit.isEmpty()?"Name/map evidence":"Inferred name link";
            if(r.installable.size()==1)r.status+=" • "+r.installable.get(0).filename();
            r.searchKey=FaceSync.key(r.nameLabel);
        }
        List<Row> output=new ArrayList<>(rows.values());output.sort(Comparator.comparing((Row r)->r.names.isEmpty()).thenComparing(r->r.nameLabel,String.CASE_INSENSITIVE_ORDER).thenComparingInt(r->r.id));
        return new Result(output,count,named,unknown,unlinked);
    }
}
