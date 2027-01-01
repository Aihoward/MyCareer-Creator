package com.cpfilmz.careercreator;

import java.io.*;
import java.util.*;

/** Text-only diagnostic export: names, IDs, relative pack paths and metadata; no game bytes. */
public final class FaceScanReport {
    private FaceScanReport(){}
    private static String cell(Object v){return v==null?"":v.toString().replace("\\","\\\\").replace("\t","\\t").replace("\r","\\r").replace("\n","\\n").replaceAll("[\\p{Cntrl}]","?");}
    private static void line(Writer w,Object... values)throws IOException{
        for(int i=0;i<values.length;i++){if(i>0)w.write('\t');w.write(cell(values[i]));}w.write('\n');
    }
    private static String number(long n){return n<0?"unknown":Long.toString(n);}
    private static String crc(long n){return n<0?"unknown":String.format(Locale.ROOT,"%08x",n);}
    private static String hex(byte[] data){if(data==null)return "";StringBuilder b=new StringBuilder();for(byte n:data)b.append(String.format(Locale.ROOT,"%02x",n&255));return b.toString();}
    private static String key(FaceSync.Player p){return FaceSync.key(p.name)+"|"+p.face;}
    public static void write(Writer w,String rosterName,String packName,boolean zip,FacePack.Catalog c,ZipDirectoryProbe.Result central,List<FaceSync.Player> players,Set<Integer> installed,AutoFaceSync.Plan plan,boolean all,boolean sameIds,boolean preview,long available)throws IOException{
        write(w,rosterName,packName,zip,c,central,players,installed,plan,all,sameIds,preview,false,available);
    }
    public static void write(Writer w,String rosterName,String packName,boolean zip,FacePack.Catalog c,ZipDirectoryProbe.Result central,List<FaceSync.Player> players,Set<Integer> installed,AutoFaceSync.Plan plan,boolean all,boolean sameIds,boolean preview,boolean community,long available)throws IOException{
        line(w,"MYCAREER CREATOR v2.2.1 RC1 — FACESCAN DIAGNOSTIC REPORT");
        line(w,"Read-only scan report. No face, roster or save content is included.");
        line(w,"roster",FacePack.basename(rosterName.replace('\\','/')));line(w,"pack",FacePack.basename(packName.replace('\\','/')));
        line(w,"source_type",zip?"ZIP":"FOLDER");line(w,"source_archive_bytes",central==null?"unknown":number(central.bytes));line(w,"include_other_players",all);line(w,"same_id_selection_enabled",sameIds);line(w,"inferred_selection_enabled",preview);line(w,"community_selection_enabled",community);line(w,"available_game_storage_bytes",number(available));
        line(w,"stream_entries",c.inventory.size());line(w,"usable_iff",c.assets.size());line(w,"embedded_maps",c.maps);line(w,"empty_or_oversized_iff",c.oversize);line(w,"nested_archives_not_opened",c.nested);line(w,"ignored_metadata",c.ignoredMetadata);
        line(w,"named_or_manual_matches",plan.matches.size()-plan.idOnly-plan.preview-plan.community-plan.remembered);line(w,"remembered_checksum_matches",plan.remembered);line(w,"community_checksum_matches",plan.community);line(w,"inferred_cross_roster_matches",plan.preview);line(w,"same_id_candidates",plan.idOnly);line(w,"already_installed",plan.present);line(w,"unresolved",plan.unresolved.size());line(w,"ambiguous_target_slots",plan.ambiguous);
        if(central!=null){line(w,"central_directory_status",central.complete?"COMPLETE":"UNAVAILABLE",central.note);line(w,"zip64",central.complete?central.zip64:"unknown");line(w,"central_entries",central.complete?central.entries.size():"unknown");line(w,"central_vs_stream_differences",number(central.differences(c)));}
        line(w,"Note: usable means nonempty and within file-size limits, not verified appearance or game compatibility.");
        line(w,"Note: different numeric IDs require independent identity evidence; no mapping is invented.");
        line(w,"");line(w,"[PACK_ENTRIES]");line(w,"relative_path","uncompressed_bytes","compressed_bytes","crc32","source_face_id","scan_status","sha256");
        Map<String,FacePack.Asset> assets=new HashMap<>();Map<Integer,Integer> sourceCount=new HashMap<>();Set<String> seen=new HashSet<>();
        for(FacePack.Asset a:c.assets){assets.put(a.path,a);if(a.id>=0)sourceCount.merge(a.id,1,Integer::sum);}
        for(FacePack.InventoryEntry e:c.inventory){seen.add(e.path);FacePack.Asset a=assets.get(e.path);line(w,e.path,number(e.size),number(e.compressed),crc(e.crc),FacePack.face(e.path)?number(FacePack.sourceId(FacePack.basename(e.path))):"",e.status,a==null?"":hex(a.sha));}
        if(central!=null&&central.complete){
            line(w,"");line(w,"[ZIP_CENTRAL_DIRECTORY]");line(w,"relative_path","uncompressed_bytes","compressed_bytes","crc32","source_face_id","method","flags","seen_in_stream");
            for(ZipDirectoryProbe.Entry e:central.entries)line(w,e.path,number(e.size),number(e.compressed),crc(e.crc),FacePack.face(e.path)?number(FacePack.sourceId(FacePack.basename(e.path))):"",e.method,e.flags,seen.contains(e.path));
        }
        line(w,"");line(w,"[ROSTER_PLAYERS]");line(w,"name","team","active","target_face_id","status","usable_same_id_files","matched_path","evidence","suggested_path_not_verified","suggestion_evidence");
        Map<String,AutoFaceSync.Match> matches=new HashMap<>();Set<String> eligible=new HashSet<>(),handled=new HashSet<>();
        for(AutoFaceSync.Match m:plan.matches)matches.put(key(m.player),m);
        for(FaceSync.Player p:plan.eligible)eligible.add(key(p));
        for(FaceSync.Player p:players){String k=key(p);AutoFaceSync.Match m=matches.get(k);AutoFaceSync.Suggestion suggestion=plan.suggestions.get(p.face);
            String status=FaceSync.key(p.name).isEmpty()?"EMPTY_NAME":!all&&!p.active?"OUTSIDE_SCOPE":!handled.add(k)?"DUPLICATE_ROSTER_ROW":installed.contains(p.face)?"INSTALLED_FILENAME":!FaceSync.validId(p.face)?"SKIPPED_INVALID_ID":m!=null?m.kind.toString():eligible.contains(k)?"UNRESOLVED":"SKIPPED_AMBIGUOUS_TARGET";
            line(w,p.name,p.team,p.active,p.face,status,sourceCount.getOrDefault(p.face,0),m==null?"":m.source.path,m==null?"":m.evidence(),suggestion==null?"":suggestion.source.path,suggestion==null?"":suggestion.explanation());
        }
        FacePackIndex.Result index=FacePackIndex.build(c,players,installed,plan,all);
        line(w,"");line(w,"[PACK_PLAYER_INDEX]");line(w,"source_id","names","status","usable_files","target_names_and_ids");
        for(FacePackIndex.Row r:index.rows){
            List<String> targetIds=new ArrayList<>();for(FaceSync.Player player:r.targets)targetIds.add(player.name+"="+player.face);
            line(w,number(r.id),r.nameLabel,r.status,r.usable,String.join(" / ",targetIds));
        }
        line(w,"");line(w,"[INSTALLED_FACE_IDS]");for(int id:new TreeSet<>(installed))line(w,id);
        line(w,"");line(w,"[EMBEDDED_MAP_CLAIMS]");line(w,"id","normalized_name");for(int id:new TreeSet<>(c.idNames.keySet()))for(String name:new TreeSet<>(c.idNames.get(id)))line(w,id,name);
        line(w,"");line(w,"END_OF_REPORT");w.flush();
    }
}
