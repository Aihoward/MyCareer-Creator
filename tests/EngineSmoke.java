import com.cpfilmz.careercreator.CareerEngine;
import java.nio.file.*;
import java.util.*;
public final class EngineSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static CareerEngine.Save parse(Path root,String name,boolean career)throws Exception{return CareerEngine.parse(Files.readAllBytes(root.resolve(name)),career);}
    public static void main(String[] args)throws Exception{
        Path root=Paths.get(args[0]);
        long start=System.nanoTime();
        CareerEngine.Save roster=parse(root,"QOL2K.ROS",false);
        CareerEngine.Save template=parse(root,"MyCAREERtest.CMG",true);
        CareerEngine.Save kyrie=parse(root,"IRVING.CMG",true);
        CareerEngine.Save durant=parse(root,"DURANT.CMG",true);
        check(roster.players.size()==1665,"player slots");
        check(template.selector!=null&&template.selector.playerId==1161&&template.selector.teamId==255,"fresh selector");
        check(kyrie.selector!=null&&kyrie.selector.playerId==54&&kyrie.selector.teamId==4,"Kyrie sample");
        check(durant.selector!=null&&durant.selector.playerId==344&&durant.selector.teamId==25,"Durant sample");
        CareerEngine.Compatibility comp=CareerEngine.compatibility(roster,template);
        check(comp.compatible,"Modern roster must match");
        check(comp.matched==520&&comp.total==521,"Expected roster membership "+comp.matched+"/"+comp.total);
        check(!CareerEngine.compatibility(roster,kyrie).compatible,"Reject old Kyrie career with modern roster");
        check(!CareerEngine.compatibility(roster,durant).compatible,"Reject old Durant career with modern roster");
        int count=0;
        for(String name:new String[]{"Anthony Edwards","Cooper Flagg","Victor Wembanyama","Kyrie Irving","Kevin Durant"}){
            CareerEngine.Player p=roster.players.stream().filter(x->x.name.equals(name)&&x.nbaTeams().size()==1).findFirst().orElseThrow(()->new AssertionError(name));
            CareerEngine.Candidate candidate=CareerEngine.candidate(roster,template,p);
            CareerEngine.Output out=CareerEngine.generate(template,candidate);
            CareerEngine.Save check=CareerEngine.parse(out.bytes,true);
            check(check.selector.playerId==candidate.player.id&&check.selector.teamId==candidate.team.id&&check.controlled().face==candidate.player.face,name+" round-trip");
            if(name.equals("Anthony Edwards")){byte[] confirmed=Files.readAllBytes(Paths.get(args[1]));check(Arrays.equals(out.bytes,confirmed),"Byte identical to in-game-confirmed Edwards test");}
            check(out.changedBytes<=10,"Minimal patch");
            System.out.println("PASS "+name+" | "+candidate.team.name+" | face "+candidate.player.face+" | "+out.changedBytes+" changed bytes");
            count++;
        }
        int eligible=0, rejected=0;
        for(CareerEngine.Player p:roster.players){
            if(p.nbaTeams().size()!=1||p.name.isEmpty())continue;
            try{CareerEngine.candidate(roster,template,p);eligible++;}catch(IllegalArgumentException e){rejected++;}
        }
        System.out.println("Verified unique matching candidates: "+eligible+"; ambiguous/nonmatching: "+rejected);
        byte[] invalid=Files.readAllBytes(root.resolve("MyCAREERtest.CMG"));invalid[200]^=1;
        try{CareerEngine.parse(invalid,true);throw new AssertionError("Invalid checksum accepted");}catch(IllegalArgumentException expected){}
        try{CareerEngine.parse(Files.readAllBytes(root.resolve("QOL2K.ROS")),true);throw new AssertionError("Wrong file type accepted");}catch(IllegalArgumentException expected){}
        System.out.println("PASS checksum and format rejection; "+count+" generated save round-trips; "+(System.nanoTime()-start)/1e6+" ms");
    }
}
