package com.cpfilmz.careercreator;

import java.util.*;

public final class FaceLibrarySmoke {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static FacePack.Asset asset(FacePack.Catalog c,String path,String payload)throws Exception{
        byte[] b=payload.getBytes("UTF-8");c.addAsset(path,b.length,FaceHistory.sha(b));return c.assets.get(c.assets.size()-1);
    }
    static FaceSync.Player player(String n,int id){return new FaceSync.Player(n,id,true,"Roster Team");}
    static AutoFaceSync.Match find(FacePack.Catalog c,List<FaceSync.Player> roster,String name){
        return AutoFaceSync.plan(roster,c,Collections.emptySet(),true,Collections.emptyMap()).matches.stream().filter(m->m.player.name.equals(name)).findFirst().orElse(null);
    }
    public static void main(String[] args)throws Exception{
        List<FaceSync.Player> roster=Arrays.asList(player("Ryan Nembhard",20005),player("Braden Smith",32499),player("Chris Mañon",20029),player("Missing Player",999),player("Community Player",998),player("Conflict One",997),player("Conflict Two",996));
        FacePack.Catalog a=new FacePack.Catalog(),b=new FacePack.Catalog(),c=new FacePack.Catalog();
        a.claim("Ryan Nembhard",42);b.claim("Braden Smith",42); // same source ID + path, different bytes
        FacePack.Asset ra=asset(a,"SD/png42.iff","ryan"),br=asset(b,"SD/png42.iff","braden");
        FacePack.Asset duplicate=asset(c,"SD/png71.iff","ryan");
        FacePack.Asset chris=asset(b,"SD/Chris Mañon png234.iff","chris");
        FacePack.Asset local=asset(a,"SD/png89.iff","community");
        FacePack.Asset shared=asset(c,"SD/png90.iff","community");
        asset(a,"Conflict One/png12.iff","contradictory");
        asset(b,"Conflict Two/png56.iff","contradictory");
        asset(c,"SD/png432.iff","unknown");
        Map<String,String> comm=Collections.singletonMap(FaceNameEvidence.hex(local.sha),"Community Player");
        List<FacePack.Catalog> catalogs=Arrays.asList(a,b,c);
        for(FacePack.Catalog pack:catalogs)FaceNameEvidence.apply(pack,roster,Collections.emptyMap(),comm);
        FaceLibrary.Stats stats=FaceLibrary.reconcile(catalogs);
        check(stats.files==9&&stats.hashed==9&&stats.duplicates==3&&stats.conflicts==1&&stats.unidentified==1,"Duplicate and conflict statistics");
        check(find(a,roster,"Ryan Nembhard").source==ra&&find(b,roster,"Braden Smith").source==br,"Independent numeric ID scope");
        check(find(a,roster,"Braden Smith")==null&&find(b,roster,"Ryan Nembhard")==null,"Never share numeric IDs between packs");
        check(find(c,roster,"Ryan Nembhard").source==duplicate,"Exact bytes inherit explicit name");
        check(find(b,roster,"Chris Mañon").source==chris,"Named second-pack file");
        check(find(c,roster,"Community Player").source==shared&&find(c,roster,"Community Player").kind==AutoFaceSync.Kind.COMMUNITY,"Community opt-in retained");
        check(find(a,roster,"Conflict One")==null&&find(b,roster,"Conflict Two")==null,"Conflicting claims for exact same bytes blocked in both packs");
        List<FaceLibrary.Player> rows=FaceLibrary.lookup(roster,Collections.singleton(20005),true,catalogs);
        FaceLibrary.Player r=rows.stream().filter(x->x.base.player.name.equals("Ryan Nembhard")).findFirst().get();
        check(r.matches()==2&&r.base.fileStatus.equals("Face file present"),"Search installed players across all packs");
        FaceLibrary.Player m=rows.stream().filter(x->x.base.player.name.equals("Missing Player")).findFirst().get();
        check(m.matches()==0&&m.candidates()==0&&m.title().contains("No usable match"),"Missing player not fabricated");
        check(AutoFaceSync.plan(roster,a,Collections.singleton(20005),true,Collections.emptyMap()).matches.stream().noneMatch(x->x.player.face==20005),"Existing face protected");
        System.out.println("PASS multi-pack independent IDs/paths, aggregate lookup, exact duplicates, conflicts, review gating and missing-only safety.");
    }
}
