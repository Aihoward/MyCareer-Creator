package com.cpfilmz.careercreator;
import java.util.*;
public class FacePlayerLookupSmoke {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static FacePlayerLookup.Row find(List<FacePlayerLookup.Row> rows,String name){
        for(FacePlayerLookup.Row r:rows)if(r.player.name.equals(name))return r;throw new AssertionError("Not found: "+name);
    }
    public static void main(String[] args){
        List<FaceSync.Player> roster=Arrays.asList(
            new FaceSync.Player("Jalen Test",301,true,"Oklahoma City Thunder"),
            new FaceSync.Player("Bruce Prospect",302,false,"No current NBA team"),
            new FaceSync.Player("Luka Dončić",303,true,"Los Angeles Lakers"),
            new FaceSync.Player("Shared Player A",304,true,"Boston Celtics"),
            new FaceSync.Player("Shared Player B",304,false,"No current NBA team"),
            new FaceSync.Player("Luka Dončić",303,false,"No current NBA team"));
        FacePack.Catalog pack=new FacePack.Catalog();
        pack.addAsset("Former Team/SD/png701_Jalen Test.iff",100,null);
        pack.addAsset("Another Team/SD/png702_Bruce Prospect.iff",100,null);
        Set<Integer> present=Collections.singleton(303);
        AutoFaceSync.Plan active=AutoFaceSync.plan(roster,pack,present,false,Collections.emptyMap());
        check(active.matches.size()==1&&active.matches.get(0).player.name.equals("Jalen Test"),"default-scope planning ignores non-NBA slot");
        check(AutoFaceSync.plan(roster,pack,present,true,Collections.emptyMap()).matches.size()==2,"opt-in includes non-NBA slots");
        List<FacePlayerLookup.Row> rows=FacePlayerLookup.rows(roster,present,active,false);
        check(rows.size()==5,"deduplicate exact name/ID rows");
        FacePlayerLookup.Row j=find(rows,"Jalen Test");
        check(j.details().contains("Your roster: Oklahoma City Thunder")&&j.details().contains("Pack path (not your team): Former Team"),"actual target team distinct from donor folder");
        FacePlayerLookup.Row prospect=find(rows,"Bruce Prospect");
        check(!prospect.inScope&&prospect.packStatus.equals("Outside active NBA filter"),"search still includes filtered prospect");
        FacePlayerLookup.Row luka=find(rows,"Luka Dončić");
        check(luka.player.active&&FacePlayerLookup.nameMatches(luka,"doncic")&&luka.fileStatus.equals("Face file present"),"accent-insensitive name, current assignment, present file");
        check(find(rows,"Shared Player A").ambiguous,"shared ID warning");
        check(!FacePlayerLookup.nameMatches(j,"Thunder"),"search by name rather than team");
        check(find(FacePlayerLookup.rows(roster,null,null,false),"Jalen Test").fileStatus.equals("Game folder not checked"),"no scan or game folder needed for roster lookup");
        System.out.println("PASS FacePlayerLookupSmoke: active-only plan, all-name lookup, target vs donor team, normalized search, installed status, duplicate and ambiguity guards.");
    }
}
