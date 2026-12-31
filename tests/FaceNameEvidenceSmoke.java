package com.cpfilmz.careercreator;

import java.nio.file.*;
import java.util.*;
import java.io.*;

public class FaceNameEvidenceSmoke {
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    static FaceSync.Player player(String n,int id){return new FaceSync.Player(n,id,true,"Roster Team");}
    static FacePack.Asset asset(FacePack.Catalog c,String path,int seed)throws Exception{
        byte[] bytes=("synthetic"+seed).getBytes("UTF-8");c.addAsset(path,bytes.length,FaceHistory.sha(bytes));return c.assets.get(c.assets.size()-1);
    }
    static AutoFaceSync.Match find(AutoFaceSync.Plan p,String n){for(AutoFaceSync.Match m:p.matches)if(m.player.name.equals(n))return m;return null;}
    static void invalid(byte[] b)throws Exception{try{FaceNameEvidence.read(b);throw new AssertionError("Invalid map allowed");}catch(IOException expected){}}
    public static void main(String[] args)throws Exception{
        List<FaceSync.Player> roster=Arrays.asList(player("Ryan Nembhard",20005),player("Andrew Nembhard",20),player("Chris Mañon",20029),player("LJ Cryer",20034),player("Braden Smith",32499),player("Caleb Love",20012),player("Custard Player",321),player("Missing Player",322),player("Conflicting Player",323),player("Different Player",324));
        FacePack.Catalog c=new FacePack.Catalog();
        // Actual IFF bytes are not distributed; these invented names/paths simulate the evidence.
        FacePack.Asset r=asset(c,"Former Team/SD/png4287.iff",1);
        c.record("Former Team/Previews/Ryan Nembhard/png4287.jpg",10,-1,-1,"OTHER_FILE");
        asset(c,"Unrelated Team/png4287.iff",2); // must not inherit Ryan's local preview
        asset(c,"Andrew Nembhard [png1199] HD.iff",3);
        asset(c,"Other Team/[Chris.MaNon] - png700 SD.iff",4);
        asset(c,"Cryer, LJ - png630.iff",5);
        FacePack.Asset known=asset(c,"Anonymous/png111.iff",6);
        asset(c,"Another folder/SD/png300.iff",6); // byte-identical renamed duplicate
        asset(c,"Braden Smith/png555.iff",7); // a different named version; confirmed bytes preferred
        FacePack.Asset community=asset(c,"Unknown/png999.iff",8);
        asset(c,"png321.iff",9); // same number only
        FacePack.Asset conflict=asset(c,"png800_Conflicting Player.iff",10);
        Map<String,String> local=Map.of(FaceNameEvidence.hex(known.sha),"Braden Smith");
        Map<String,String> shared=Map.of(FaceNameEvidence.hex(community.sha),"Caleb Love",FaceNameEvidence.hex(conflict.sha),"Different Player");
        FaceNameEvidence.apply(c,roster,local,shared);
        check(c.linkedNames.get(r.path).contains("ryan nembhard"),"Explicit ID in same named preview folder");
        check(c.linkedNames.getOrDefault("Unrelated Team/png4287.iff",Collections.emptySet()).isEmpty(),"Preview cannot name unrelated same ID");
        AutoFaceSync.Plan p=AutoFaceSync.plan(roster,c,Set.of(20),true,Map.of());
        check(find(p,"Ryan Nembhard")!=null&&find(p,"Ryan Nembhard").source==r,"Actual target and explicit preview ID aligned");
        check(find(p,"Andrew Nembhard")==null,"Existing face excluded from install");
        check(find(p,"Chris Mañon")!=null&&find(p,"LJ Cryer")!=null,"Decorations, accents and explicit last-first order");
        check(find(p,"Braden Smith")!=null&&find(p,"Braden Smith").kind==AutoFaceSync.Kind.REMEMBERED&&find(p,"Braden Smith").source.sd(),"Remembered exact bytes preferred; duplicated content handled");
        check(find(p,"Caleb Love")!=null&&find(p,"Caleb Love").kind==AutoFaceSync.Kind.COMMUNITY,"Imported exact SHA detected");
        check(p.selected(false,false).stream().noneMatch(m->m.kind==AutoFaceSync.Kind.COMMUNITY||m.kind==AutoFaceSync.Kind.ID_ONLY),"Review gates");
        check(p.selected(false,false,true).stream().anyMatch(m->m.player.name.equals("Caleb Love")),"Explicit imported opt-in");
        check(find(p,"Conflicting Player")==null&&find(p,"Different Player")==null,"Conflicting checksum and name blocked");
        check(find(p,"Missing Player")==null,"No invented missing face");
        AutoFaceSync.Plan coverage=AutoFaceSync.plan(roster,c,Collections.emptySet(),true,Map.of());
        List<FacePlayerLookup.Row> rows=FacePlayerLookup.rows(roster,Set.of(20),coverage,true,c);
        check(rows.stream().anyMatch(row->row.player.name.equals("Andrew Nembhard")&&row.fileStatus.equals("Face file present")&&row.match!=null),"Coverage detects pack for an already installed player");
        check(rows.stream().anyMatch(row->row.player.name.equals("Conflicting Player")&&row.packStatus.contains("Conflicting")),"Conflict visible in roster search");
        check(FaceNameEvidence.read(FaceNameEvidence.write(local)).equals(local),"Mapping round-trip checksum/name only");
        invalid("not a map".getBytes("UTF-8"));
        invalid((FaceNameEvidence.HEADER+"\n"+FaceNameEvidence.hex(known.sha)+"\tBraden Smith\n"+FaceNameEvidence.hex(known.sha)+"\tRyan Nembhard\n").getBytes("UTF-8"));
        // Private real roster: map the actual 15 report names to SYNTHETIC unique
        // files with arbitrary donor IDs. This is not a claim to have found or
        // redistributable real cyberfaces.
        if(args.length>0&&Files.exists(Paths.get(args[0],"Missing_Players.txt"))&&Files.exists(Paths.get(args[0],"QOL2K.ROS"))){
            List<FaceSync.Player> real=FaceSync.roster(CareerEngine.parse(Files.readAllBytes(Paths.get(args[0],"QOL2K.ROS")),false));
            List<String> lines=Files.readAllLines(Paths.get(args[0],"Missing_Players.txt"));FacePack.Catalog synthetic=new FacePack.Catalog();Set<String> wanted=new HashSet<>();int i=0;
            for(String line:lines)if(line.contains(" | png")){
                String name=line.split(" \\| ")[0];wanted.add(name);asset(synthetic,"Unrelated Team/SD/["+name+"] png"+(4200+i)+".iff",100+i);i++;
            }
            FaceNameEvidence.apply(synthetic,real,Map.of(),Map.of());
            AutoFaceSync.Plan test=AutoFaceSync.plan(real,synthetic,Collections.emptySet(),false,Map.of());
            Set<String> identified=new HashSet<>();for(AutoFaceSync.Match m:test.matches)if(m.kind==AutoFaceSync.Kind.NAME)identified.add(m.player.name);
            check(identified.containsAll(wanted),"Actual unresolved roster names detected when synthetic evidence provided: "+identified);
            System.out.println("PASS "+wanted.size()+" private report roster names matched with synthetic donor evidence only; no real face availability asserted.");
        }
        System.out.println("PASS roster/name/preview-ID matching, exact-file memory, duplicate safety, community opt-in, conflict refusal, installed coverage, map interchange.");
    }
}
