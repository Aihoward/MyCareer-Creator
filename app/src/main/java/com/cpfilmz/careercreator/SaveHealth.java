package com.cpfilmz.careercreator;

import java.util.Locale;

/** Read-only structural diagnostics; never claims to verify native game behavior. */
public final class SaveHealth {
    private SaveHealth(){}
    public enum Status { INVALID, UNSUPPORTED, FRESH, PROGRESSED }
    public static final class Report {
        public final Status status;
        public final String summary;
        private final CareerEngine.Save parsed;
        private Report(Status status,String summary,CareerEngine.Save parsed){this.status=status;this.summary=summary;this.parsed=parsed;}
        public boolean canCompare(){return parsed!=null&&parsed.selector!=null;}
    }
    public static Report inspect(byte[] bytes){
        if(bytes==null||bytes.length<16||bytes.length>CareerEngine.MAX_FILE_SIZE)
            return new Report(Status.INVALID,"Not a supported-sized NBA 2K14 PC career file.",null);
        if(CareerEngine.u32(bytes,4)!=CareerEngine.CMG_MAGIC)
            return new Report(Status.INVALID,"Wrong format: choose a PC .CMG career.",null);
        long stored=CareerEngine.u32(bytes,0)&0xffffffffL,actual=CareerEngine.crc32(bytes);
        String info=String.format(Locale.ROOT,"Size: %,d bytes\nStored CRC: %08X\nCalculated CRC: %08X",bytes.length,stored,actual);
        if(stored!=actual)return new Report(Status.INVALID,"Invalid checksum. Do not use this file in-game.\n"+info,null);
        CareerEngine.Save save;
        try{save=CareerEngine.parse(bytes,true);}
        catch(IllegalArgumentException e){return new Report(Status.UNSUPPORTED,"Valid checksum, unsupported save layout.\n"+info+"\n"+e.getMessage(),null);}
        if(save.selector==null)return new Report(Status.UNSUPPORTED,"Valid checksum, but the controlled player/team could not be uniquely identified.\n"+info,save);
        CareerEngine.Player p=save.controlled();
        String team=save.selector.unassigned()?"Not yet assigned":save.teams.get(save.selector.teamId).name;
        boolean progressed=save.selector.progressed();
        String detail=(progressed?"Structurally valid progressed career":"Structurally valid fresh/unprogressed career")
            +"\nPlayer: "+p.name+"\nTeam: "+team+"\nCyberface: "+p.faceFile()+"\nSlot: "+p.id
            +"\nStored progress field: "+save.selector.progressWord+"\nPlayer slots: "+save.players.size()+" · Teams: "+save.teams.size()+"\n"+info
            +"\nThis checks data structure only; it cannot certify autosave, game stats, animations, portraits or starter status.";
        return new Report(progressed?Status.PROGRESSED:Status.FRESH,detail,save);
    }
    public static String compare(Report earlier,Report later){
        if(earlier==null||later==null||!earlier.canCompare()||!later.canCompare())
            throw new IllegalArgumentException("Both files must have a recognized career selector.");
        CareerEngine.Save a=earlier.parsed,b=later.parsed;
        if(a.size()!=b.size()||a.players.size()!=b.players.size()||a.teams.size()!=b.teams.size())
            return "Different table layouts or file sizes. Cannot compare career progression safely.";
        if(a.selector.playerId!=b.selector.playerId||a.selector.teamId!=b.selector.teamId||a.controlled().face!=b.controlled().face)
            return "Different selected player slot, team or cyberface. These may not be the same career.";
        // Compare league identity conservatively. If indexed face IDs or team memberships differ,
        // describe the data as different; the two saves may be different careers or league snapshots.
        int changedNames=0,otherNames=0,changedFaces=0,changedTeams=0;
        for(int i=0;i<a.players.size();i++){
            CareerEngine.Player p=a.players.get(i);CareerEngine.Player q=b.players.get(i);
            if(!p.name.equals(q.name)){changedNames++;if(i!=a.selector.playerId)otherNames++;}
            if(p.face!=q.face)changedFaces++;
        }
        for(int i=0;i<a.teams.size();i++){
            CareerEngine.Team x=a.teams.get(i);CareerEngine.Team y=b.teams.get(i);
            if(!x.name.equals(y.name)||!x.members.equals(y.members))changedTeams++;
        }
        String progress=a.selector.progressWord==b.selector.progressWord?"unchanged":
            b.selector.progressWord>a.selector.progressWord?"increased":"decreased";
        return "Selected slot, team and face match. This does not establish that the files are the same career."
            +"\nStored progress field: "+a.selector.progressWord+" → "+b.selector.progressWord+" ("+progress+")"
            +"\nSelected name: "+(a.controlled().name.equals(b.controlled().name)?"unchanged":"changed")
            +"\nDecoded names changed: "+changedNames+" (other players: "+otherNames+")"
            +"\nFace IDs changed: "+changedFaces+"\nTeam entries changed: "+changedTeams
            +"\nNormal league changes may cause differences. The progress field is not a win/loss record. Confirm actual progression in NBA 2K14.";
    }
}
