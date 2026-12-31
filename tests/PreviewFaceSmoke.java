package com.cpfilmz.careercreator;

import java.util.*;

public class PreviewFaceSmoke {
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static FacePack.Catalog fixture(List<FaceSync.Player> roster,Set<Integer> installed,int delta,boolean previews){
        FacePack.Catalog c=new FacePack.Catalog();
        for(int group=0;group<4;group++){
            String root="Pack/PC Version/Team "+group;
            for(int n=0;n<6;n++){
                int source=n<4?1000+group*20+n:2000+group*20+n;
                int target=n<4?source:source+delta;
                String name="Player Group "+group+" Number "+n;
                roster.add(new FaceSync.Player(name,target,true,"Some Other Team"));
                if(n<4)installed.add(target);
                c.addAsset(root+"/SD/png"+source+".iff",100,null);
                c.addAsset(root+"/HD/png"+source+".iff",200,null);
                c.addAsset("Pack/Mobile/Team "+group+"/png"+source+".iff",80,null);
                if(previews)c.record(root+"/Previews/"+name+"/"+name+"_preview.png",100,-1,-1,"OTHER_FILE");
            }
        }
        roster.add(new FaceSync.Player("Absent Player",5555,true));
        return c;
    }
    public static void main(String[] args){
        List<FaceSync.Player> roster=new ArrayList<>();Set<Integer> installed=new HashSet<>();
        FacePack.Catalog c=fixture(roster,installed,11700,true);
        AutoFaceSync.Plan p=AutoFaceSync.plan(roster,c,installed,true,Collections.emptyMap());
        check(p.preview==8&&p.unresolved.size()==1,p.summary());
        check(p.selected(false).isEmpty()&&p.selected(false,true).size()==8,"inference requires approval");
        for(AutoFaceSync.Match m:p.selected(false,true)){
            check(m.kind==AutoFaceSync.Kind.PREVIEW_PATTERN&&m.player.face-m.source.id==11700&&m.source.sd()&&m.source.path.contains("PC Version"),"automatic cross-roster conversion; prefer PC SD");
            check(m.filename().equals("png"+m.player.face+".iff"),"target filename");
        }
        installed.add(p.matches.get(0).player.face);
        check(AutoFaceSync.plan(roster,c,installed,true,Collections.emptyMap()).preview==7,"existing face excluded");
        c.claim("Different Named Player",p.matches.get(1).source.id);
        check(AutoFaceSync.plan(roster,c,installed,true,Collections.emptyMap()).preview==6,"conflicting claimed identity excluded");
        List<FaceSync.Player> r2=new ArrayList<>();Set<Integer> i2=new HashSet<>();
        FacePack.Catalog noPreviews=fixture(r2,i2,5000,false);
        check(AutoFaceSync.plan(r2,noPreviews,i2,true,Collections.emptyMap()).preview==0,"anonymous numbers cannot identify players");
        r2.clear();i2.clear();FacePack.Catalog incomplete=fixture(r2,i2,5000,true);
        incomplete.inventory.removeIf(e->e.path.contains("Team 0/Previews/Player Group 0 Number 5/"));
        check(AutoFaceSync.plan(r2,incomplete,i2,true,Collections.emptyMap()).preview==0,"too few independent complete groups");
        System.out.println("PASS PreviewFaceSmoke: complete named groups, learned cross-roster ID shift, explicit opt-in, PC SD preference, missing-only, conflict/anonymous/incomplete rejection and no team match requirement.");
    }
}
