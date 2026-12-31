package com.cpfilmz.careercreator;
import java.util.*;
public class FacePackIndexSmoke {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static FacePackIndex.Row id(FacePackIndex.Result result,int id){for(FacePackIndex.Row r:result.rows)if(r.id==id)return r;throw new AssertionError("Missing source "+id);}
    public static void main(String[] args){
        List<FaceSync.Player> roster=new ArrayList<>();Set<Integer> installed=new HashSet<>();
        FacePack.Catalog c=PreviewFaceSmoke.fixture(roster,installed,11700,true);
        roster.add(new FaceSync.Player("New Named Player",8500,true,"Target Team"));
        c.addAsset("Old Team/png8000_New Named Player.iff",100,null);
        c.addAsset("Other/png9000.iff",100,null);
        c.record("Other/Previews/Unlinked Player/Unlinked Player_preview.png",100,-1,-1,"OTHER_FILE");
        c.record("Other/png9999.iff",0,-1,-1,"IFF_EMPTY");
        c.claim("Conflicting Name",8000);
        AutoFaceSync.Plan plan=AutoFaceSync.plan(roster,c,installed,false,Collections.emptyMap());
        FacePackIndex.Result index=FacePackIndex.build(c,roster,installed,plan,false);
        check(index.ids==27&&index.namedIds==24&&index.unidentifiedIds==3,index.summary());
        FacePackIndex.Row inferred=id(index,2004);
        check(inferred.inferred.size()==1&&inferred.installable.size()==1&&inferred.usable==3,"inferred identity and all quality variants");
        check(inferred.installable.get(0).filename().equals("png13704.iff")&&inferred.installable.get(0).source.sd(),"one-step target ID conversion");
        check(inferred.matches("player group 0 number 4","")&&inferred.matches("","2004")&&inferred.matches("","13704"),"name and source/target ID search");
        check(id(index,9000).names.isEmpty()&&id(index,9000).installable.isEmpty(),"anonymous ID visible, not assigned");
        check(id(index,9999).usable==0,"unusable IFF inventory visible");
        check(id(index,8000).names.size()==2&&id(index,8000).installable.isEmpty(),"conflicting identity blocked");
        check(index.rows.stream().anyMatch(r->r.nameLabel.equals("Unlinked Player")&&r.id<0&&r.installable.isEmpty()),"unlinked preview discoverable");
        installed.add(13704);plan=AutoFaceSync.plan(roster,c,installed,false,Collections.emptyMap());index=FacePackIndex.build(c,roster,installed,plan,false);
        check(id(index,2004).installable.isEmpty(),"installed target protected");
        check(FacePackIndex.numberQuery("png02004.iff").equals("2004"),"ID lookup normalization");
        FacePack.Catalog complete=new FacePack.Catalog();List<FaceSync.Player> completeRoster=new ArrayList<>();Set<Integer> anchors=new HashSet<>();
        for(int i=0;i<6;i++){
            String name="Elimination Example "+i;int donor=900+i,target=i==5?4000:donor;
            completeRoster.add(new FaceSync.Player(name,target,true));if(i<5)anchors.add(target);
            complete.addAsset("Pack/Group/SD/png"+donor+".iff",100,null);
            complete.record("Pack/Group/Previews/"+name+"/"+name+"_preview.png",100,-1,-1,"OTHER_FILE");
        }
        AutoFaceSync.Plan elimination=AutoFaceSync.plan(completeRoster,complete,anchors,true,Collections.emptyMap());
        check(elimination.preview==1&&elimination.matches.get(0).source.id==905&&elimination.matches.get(0).player.face==4000&&elimination.matches.get(0).evidence().contains("elimination"),"one uniquely remaining named preview");
        completeRoster.set(4,new FaceSync.Player("Elimination Example 4",4001,true));
        check(AutoFaceSync.plan(completeRoster,complete,anchors,true,Collections.emptyMap()).preview==0,"never guess two unknown pairs");
        System.out.println("PASS FacePackIndexSmoke: per-ID inventory, named/inferred/anonymous/conflict distinctions, preview-only search, source and target ID queries, one-player SD conversion, and no overwrite.");
    }
}
