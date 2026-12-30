package com.cpfilmz.careercreator;

import java.util.*;
import java.util.zip.CRC32;

/** Dependency-free MSB-first NBA 2K14 PC save parser. Never edits imported data. */
public final class CareerEngine {
    public static final int PLAYER_STRIDE = 3644, TEAM_STRIDE = 5764;
    public static final int MAX_FILE_SIZE = 16 * 1024 * 1024;
    public static final int ROS_MAGIC = 0x501551AE, CMG_MAGIC = 0x95A68DCB;
    private static final Set<String> NBA_NAMES = new HashSet<>(Arrays.asList(
        "Hawks","Celtics","Nets","Hornets","Bobcats","Bulls","Cavaliers","Mavericks",
        "Nuggets","Pistons","Warriors","Rockets","Pacers","Clippers","Lakers","Grizzlies",
        "Heat","Bucks","Timberwolves","Pelicans","Knicks","Thunder","Magic","76ers",
        "Suns","Trail Blazers","Kings","Spurs","Raptors","Jazz","Wizards"));
    private static final byte[] SELECTOR_MARKER = new byte[]{0,3,(byte)0x8D,0x2D,(byte)0xF6,0x40,0,0,1,0};

    public static final class Player {
        public final int id, face;
        public final String name,lastName;
        public final List<Team> teams = new ArrayList<>();
        Player(int id,String name,String lastName,int face){this.id=id;this.name=name;this.lastName=lastName;this.face=face;}
        public List<Team> nbaTeams(){List<Team> a=new ArrayList<>();for(Team t:teams)if(t.id<30)a.add(t);return a;}
        public String teamLabel(){
            List<Team> a=nbaTeams(); if(a.isEmpty())return "No current NBA team";
            StringBuilder s=new StringBuilder(); for(Team t:a){if(s.length()>0)s.append(" / ");s.append(t.name);}return s.toString();
        }
        public String faceFile(){return "png"+face+".iff";}
    }
    public static final class Team {
        public final int id;
        public final String name,abbr;
        public final List<Integer> members;
        Team(int id,String name,String abbr,List<Integer> members){this.id=id;this.name=name;this.abbr=abbr;this.members=members;}
    }
    public static final class Selector {
        public final int offset,playerId,teamId,progressWord;
        Selector(int offset,int playerId,int teamId,int progressWord){this.offset=offset;this.playerId=playerId;this.teamId=teamId;this.progressWord=progressWord;}
        public boolean unassigned(){return teamId==255;}
        public boolean progressed(){return !unassigned()&&progressWord!=0;}
    }
    public static final class Save {
        private final byte[] data;
        public final boolean career;
        public final List<Player> players;
        public final List<Team> teams;
        public final Selector selector;
        public final long storedChecksum;
        Save(byte[] data,boolean career,List<Player> players,List<Team> teams,Selector selector){
            this.data=data;this.career=career;this.players=players;this.teams=teams;this.selector=selector;
            this.storedChecksum=u32(data,0)&0xffffffffL;
        }
        public int size(){return data.length;}
        public Player controlled(){return selector==null?null:players.get(selector.playerId);}
    }
    public static final class Compatibility {
        public final boolean compatible;
        public final String message;
        public final int matched,total;
        Compatibility(boolean compatible,String message,int matched,int total){this.compatible=compatible;this.message=message;this.matched=matched;this.total=total;}
    }
    public static final class Candidate {
        public final Player player;
        public final Team team;
        private final Save source;
        Candidate(Save source,Player player,Team team){this.source=source;this.player=player;this.team=team;}
        public boolean switchesTeam(){return source.selector.unassigned()? !source.controlled().nbaTeams().contains(team) : source.selector.teamId!=team.id;}
    }
    public static final class Output {
        public final byte[] bytes;
        public final String filename;
        public final long checksum;
        public final int changedBytes;
        Output(byte[] bytes,String filename,long checksum,int changedBytes){this.bytes=bytes;this.filename=filename;this.checksum=checksum;this.changedBytes=changedBytes;}
        public Output renamed(String name){require(name.matches("[A-Za-z0-9_-]+\\.CMG"),"Invalid save filename.");return new Output(bytes,name,checksum,changedBytes);}
    }
    public static int u16(byte[] a,int i){return ((a[i]&255)<<8)|(a[i+1]&255);}
    public static int u32(byte[] a,int i){return ((a[i]&255)<<24)|((a[i+1]&255)<<16)|((a[i+2]&255)<<8)|(a[i+3]&255);}
    private static void put16(byte[] a,int i,int n){a[i]=(byte)(n>>>8);a[i+1]=(byte)n;}
    private static void put32(byte[] a,int i,int n){a[i]=(byte)(n>>>24);a[i+1]=(byte)(n>>>16);a[i+2]=(byte)(n>>>8);a[i+3]=(byte)n;}
    public static long crc32(byte[] data){CRC32 c=new CRC32();c.update(data,4,data.length-4);return c.getValue();}
    private static String norm(String s){return s.trim().toLowerCase(Locale.ROOT);}
    private static String key(Player p){return norm(p.name)+"|"+p.face;}
    private static void require(boolean v,String message){if(!v)throw new IllegalArgumentException(message);}
    private static boolean bytesAt(byte[] a,int at,byte[] p){
        if(at<0||at+p.length>a.length)return false;
        for(int j=0;j<p.length;j++)if(a[at+j]!=p[j])return false;
        return true;
    }
    // Avoid storing eight shifted copies of multi-megabyte game files.
    private static int bitByte(byte[] a,int bit){
        int i=bit>>>3,s=bit&7;
        if(i<0||i>=a.length||s!=0&&i+1>=a.length)return -1;
        int x=a[i]&255;
        return s==0?x:((x<<s)|((a[i+1]&255)>>>(8-s)))&255;
    }
    private static byte[] at(byte[] a,int bit,int count){
        if(bit<0)return new byte[0];
        int available=(int)Math.min(count,((long)a.length*8-bit)/8);
        if(available<=0)return new byte[0];
        byte[] out=new byte[available];
        if((bit&7)==0){System.arraycopy(a,bit>>>3,out,0,available);return out;}
        for(int j=0;j<available;j++)out[j]=(byte)bitByte(a,bit+j*8);return out;
    }
    private static boolean header(byte[] a,int bit,int tag,int row){
        return bitByte(a,bit)==1&&bitByte(a,bit+8)==tag&&bitByte(a,bit+16)==(row>>>8)&&bitByte(a,bit+24)==(row&255);
    }
    static int locatePlayerTable(byte[] a){return findTable(a,3,PLAYER_STRIDE);}
    private static int findTable(byte[] a,int tag,int stride){
        int result=-1,limit=a.length*8-32;
        for(int p=0;p<=limit;p++){
            if(!header(a,p,tag,0))continue;
            boolean ok=true;for(int i=1;i<5;i++)if(!header(a,p+i*stride,tag,i)){ok=false;break;}
            if(ok){require(result==-1,"Ambiguous "+(tag==3?"player":"team")+" table.");result=p;}
        }
        require(result>=0,"Player/team table layout is unsupported.");return result;
    }
    private static String str(byte[] a,int pool,byte[] r,int off){
        if(off+4>r.length)return "";
        int tag=u16(r,off),idx=u16(r,off+2);
        int base=tag==0x130?pool:tag==0x12f?pool-0xfa04*8:-1;
        if(base<0)return "";
        StringBuilder out=new StringBuilder();
        int p=base+idx*16;
        for(int i=0;i<80;i++){
            int b1=bitByte(a,p+i*16),b2=bitByte(a,p+i*16+8);
            if(b1<0||b2<0)return "";
            int c=(b1<<8)|b2;
            if(c==0)return out.toString();
            if(c<32||c==0xfffe||c==0xffff||c>=0xd800&&c<=0xdfff)return "";
            out.append((char)c);
        }
        return "";
    }
    private static int findPool(byte[] a,int teamBase){
        byte[][] rows=new byte[30][];
        for(int i=0;i<30;i++)rows[i]=at(a,teamBase+i*TEAM_STRIDE,100);
        int first=-1,bestScore=24;
        for(int p=teamBase;p<=a.length*8-32;p++){
            if(!header(a,p,0x30,0))continue;
            int base=p+32,score=0;
            for(byte[] row:rows)if(NBA_NAMES.contains(str(a,base,row,84)))score++;
            if(score>bestScore){first=base;bestScore=score;}
            else if(score==bestScore&&score>=25)first=-2;
        }
        require(first>=0,"Could not uniquely locate the roster's name pool.");
        return first;
    }
    public static Save parse(byte[] input,boolean career){
        require(input!=null&&input.length>=16&&input.length<=MAX_FILE_SIZE,"File is empty or exceeds the supported 16 MB limit.");
        require(u32(input,4)==(career?CMG_MAGIC:ROS_MAGIC),"Wrong file format. Choose an NBA 2K14 PC "+(career?".CMG":".ROS")+" file.");
        require((u32(input,0)&0xffffffffL)==crc32(input),"File checksum is invalid. Use an unmodified or correctly saved file.");
        // Own the input data so other code cannot accidentally change the saved original.
        byte[] a=input.clone();
        int pb=findTable(a,3,PLAYER_STRIDE),tb=findTable(a,10,TEAM_STRIDE),pool=findPool(a,tb);
        List<Player> players=new ArrayList<>();List<Team> teams=new ArrayList<>();
        for(int id=0;id<5000;id++){
            int bit=pb+id*PLAYER_STRIDE;
            if(!header(a,bit,3,id))break;
            byte[] r=at(a,bit,455);require(r.length>=34,"Truncated player record.");
            String first=str(a,pool,r,8),last=str(a,pool,r,4);
            players.add(new Player(id,(first+" "+last).trim(),last,u16(r,32)));
        }
        require(players.size()>=1000,"Unsupported player table length.");
        for(int id=0;id<150;id++){
            int bit=tb+id*TEAM_STRIDE;if(!header(a,bit,10,id))break;
            byte[] r=at(a,bit,720);require(r.length>=96,"Truncated team record.");
            String name=(str(a,pool,r,92)+" "+str(a,pool,r,84)).trim(),abbr=str(a,pool,r,88);
            LinkedHashSet<Integer> memberIDs=new LinkedHashSet<>();
            for(int j=4;j<84;j+=4)if(u16(r,j)==0x103){int p=u16(r,j+2);if(p<players.size())memberIDs.add(p);}
            Team t=new Team(id,name,abbr,new ArrayList<>(memberIDs));teams.add(t);
            for(int p:memberIDs)players.get(p).teams.add(t);
        }
        require(teams.size()>=30,"Unsupported team table length.");
        Selector selector=null;int matches=0;
        if(career){
            for(int i=0;i+SELECTOR_MARKER.length+6<=a.length;i++){
                if(!bytesAt(a,i,SELECTOR_MARKER))continue;
                int off=i+SELECTOR_MARKER.length,p=u16(a,off),progress=u16(a,off+2),t=u16(a,off+4);
                if(p>=players.size()||players.get(p).name.isEmpty())continue;
                List<Team> ts=players.get(p).nbaTeams();
                // 255 represents the fresh career's unresolved team selector. Accept only
                // when the created player belongs to exactly one actual NBA team.
                boolean valid=t==255?ts.size()==1:t>=0&&t<30&&teams.get(t).members.contains(p);
                if(valid){selector=new Selector(off,p,t,progress);matches++;}
            }
            if(matches!=1)selector=null;
        }
        return new Save(a,career,Collections.unmodifiableList(players),Collections.unmodifiableList(teams),selector);
    }
    public static Compatibility compatibility(Save roster,Save career){
        if(roster==null||career==null||roster.career||!career.career)return new Compatibility(false,"Import a roster and a career template.",0,0);
        if(career.selector==null)return new Compatibility(false,"The controlled player and team could not be verified in this career.",0,0);
        int matched=0,total=0;
        Set<Integer> used=new HashSet<>();
        for(Team t:roster.teams.subList(0,30)){
            Team ct=null;
            for(Team x:career.teams.subList(0,30))if(norm(x.name).equals(norm(t.name))){
                if(ct!=null)return new Compatibility(false,"Ambiguous team names in career.",matched,total);ct=x;
            }
            if(ct==null||!used.add(ct.id))return new Compatibility(false,"The career uses a different league/team layout.",matched,total);
            Set<String> rosterKeys=new HashSet<>(),careerKeys=new HashSet<>();
            for(int i:t.members){Player p=roster.players.get(i);if(!p.name.isEmpty())rosterKeys.add(key(p));}
            for(int i:ct.members){Player p=career.players.get(i);if(!p.name.isEmpty())careerKeys.add(key(p));}
            int n=0;for(String k:rosterKeys)if(careerKeys.contains(k))n++;
            matched+=n;total+=rosterKeys.size();
            if(rosterKeys.isEmpty()||n<Math.max(1,rosterKeys.size()-3))
                return new Compatibility(false,"Roster and career differ on "+t.name+". Create a new career using your imported roster.",matched,total);
        }
        if(total<300||matched*100L<total*95L)return new Compatibility(false,"Less than 95% of league player entries match.",matched,total);
        return new Compatibility(true,"Matching league roster verified.",matched,total);
    }
    public static Candidate candidate(Save roster,Save career,Player picked){
        Compatibility x=compatibility(roster,career);require(x.compatible,x.message);
        require(picked!=null&&picked.id<roster.players.size()&&roster.players.get(picked.id)==picked,"Choose a roster player.");
        List<Team> rt=picked.nbaTeams();require(rt.size()==1,"Player must belong to exactly one current NBA team.");
        List<Player> matches=new ArrayList<>();
        for(Player p:career.players)if(key(p).equals(key(picked)))matches.add(p);
        require(matches.size()==1,"Name and cyberface do not identify a unique career player.");
        Player p=matches.get(0);List<Team> ct=p.nbaTeams();
        require(ct.size()==1&&norm(ct.get(0).name).equals(norm(rt.get(0).name)),"Career player does not belong to the same unique NBA team.");
        require(p.id!=career.selector.playerId||ct.get(0).id!=career.selector.teamId,"This career already controls the selected player and team.");
        return new Candidate(career,p,ct.get(0));
    }
    public static Output generate(Save career,Candidate target){
        require(career!=null&&career.selector!=null&&target!=null&&target.source==career,"No verified candidate.");
        require(target.team.members.contains(target.player.id),"Invalid target team.");
        byte[] out=career.data.clone();int off=career.selector.offset;
        // The upper word advances with career games. Do not clear it when switching players.
        put16(out,off,target.player.id);put16(out,off+4,target.team.id);
        long crc=crc32(out);put32(out,0,(int)crc);
        require(crc32(out)==(u32(out,0)&0xffffffffL)&&u16(out,off)==target.player.id&&u16(out,off+2)==career.selector.progressWord&&u16(out,off+4)==target.team.id,"Output verification failed.");
        int changes=0;
        for(int i=0;i<out.length;i++)if(out[i]!=career.data[i]){
            require(i<4||i>=off&&i<off+2||i>=off+4&&i<off+6,"Unexpected modification.");changes++;
        }
        String safe=java.text.Normalizer.normalize(target.player.lastName,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").replaceAll("[^a-zA-Z0-9_-]+","_").replaceAll("^[_-]+|[_-]+$","");
        if(safe.isEmpty())safe="Player_"+target.player.id;
        if(safe.length()>40)safe=safe.substring(0,40);
        if(safe.toUpperCase(Locale.ROOT).matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]"))safe+="Player";
        return new Output(out,safe+".CMG",crc,changes);
    }
}
