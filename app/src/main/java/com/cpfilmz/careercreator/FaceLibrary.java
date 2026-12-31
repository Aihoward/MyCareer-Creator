package com.cpfilmz.careercreator;

import java.util.*;

/** Independent pack namespaces. The only evidence shared between packs is
 * exact SHA-256 equality, never source ID, path, team or entry order. */
final class FaceLibrary {
    static final int MAX_PACKS=5, MAX_INDEX_ENTRIES=80000;
    private FaceLibrary(){}
    static final class Copy {
        final FacePack.Catalog catalog;final FacePack.Asset asset;
        Copy(FacePack.Catalog c,FacePack.Asset a){catalog=c;asset=a;}
    }
    static final class Stats {
        int files,hashed,duplicates,conflicts,unidentified;
        long duplicateBytes;
        String summary(){
            return files+" usable IFF files • "+hashed+" checksum-indexed\n"+
                duplicates+" byte-identical extra copies ("+String.format(Locale.ROOT,"%.1f MiB",duplicateBytes/1048576.0)+") • "+conflicts+" conflicting checksum groups\n"+
                unidentified+" files without explicit name/checksum evidence. No files deleted.";
        }
    }
    static Stats reconcile(Collection<FacePack.Catalog> catalogs){
        Stats stats=new Stats();Map<String,List<Copy>> hashes=new HashMap<>();
        for(FacePack.Catalog c:catalogs)for(FacePack.Asset a:c.assets){
            stats.files++;String h=FaceNameEvidence.hex(a.sha);
            if(!h.isEmpty()){stats.hashed++;hashes.computeIfAbsent(h,k->new ArrayList<>()).add(new Copy(c,a));}
        }
        for(List<Copy> copies:hashes.values()){
            Set<String> claims=new HashSet<>();boolean community=false;
            for(Copy x:copies){
                claims.addAll(x.catalog.linkedNames.getOrDefault(x.asset.path,Collections.emptySet()));
                claims.addAll(x.catalog.idNames.getOrDefault(x.asset.id,Collections.emptySet()));
                community|=x.catalog.communityIdentity.containsKey(x.asset.path);
            }
            if(copies.size()>1){
                stats.duplicates+=copies.size()-1;
                for(int i=1;i<copies.size();i++)stats.duplicateBytes+=copies.get(i).asset.size;
            }
            if(claims.size()>1)stats.conflicts++;
            for(Copy x:copies){
                if(!claims.isEmpty())x.catalog.linkedNames.computeIfAbsent(x.asset.path,k->new HashSet<>()).addAll(claims);
                if(community&&claims.size()==1&&!x.catalog.localIdentity.containsKey(x.asset.path))
                    x.catalog.communityIdentity.put(x.asset.path,claims.iterator().next());
            }
        }
        for(FacePack.Catalog c:catalogs)for(FacePack.Asset a:c.assets)
            if(c.linkedNames.getOrDefault(a.path,Collections.emptySet()).isEmpty()&&c.idNames.getOrDefault(a.id,Collections.emptySet()).isEmpty())stats.unidentified++;
        return stats;
    }
    static final class Player {
        final FacePlayerLookup.Row base;
        final Map<Integer,FacePlayerLookup.Row> results=new LinkedHashMap<>();
        Player(FacePlayerLookup.Row row){base=row;}
        int matches(){int n=0;for(FacePlayerLookup.Row row:results.values())if(row.match!=null&&row.match.kind!=AutoFaceSync.Kind.ID_ONLY)n++;return n;}
        int candidates(){int n=0;for(FacePlayerLookup.Row row:results.values())if(row.match!=null||!row.candidates.isEmpty())n++;return n;}
        String title(){
            int matches=matches(),candidates=candidates();
            return base.player.name+" • "+base.rosterTeam()+"\n"+base.fileStatus+" • "+
                (matches>0?matches+" pack(s) with name/identity match":candidates>0?candidates+" pack(s) with unverified candidates":"No usable match identified");
        }
    }
    static List<Player> lookup(List<FaceSync.Player> roster,Set<Integer> installed,boolean all,List<FacePack.Catalog> catalogs){
        Map<String,Player> rows=new LinkedHashMap<>();
        for(FacePlayerLookup.Row base:FacePlayerLookup.rows(roster,installed,null,all))rows.put(FacePlayerLookup.key(base.player),new Player(base));
        for(int i=0;i<catalogs.size();i++){
            FacePack.Catalog c=catalogs.get(i);
            AutoFaceSync.Plan coverage=AutoFaceSync.plan(roster,c,Collections.emptySet(),true,Collections.emptyMap());
            for(FacePlayerLookup.Row row:FacePlayerLookup.rows(roster,installed,coverage,all,c)){
                Player p=rows.get(FacePlayerLookup.key(row.player));if(p!=null)p.results.put(i,row);
            }
        }
        return new ArrayList<>(rows.values());
    }
}
