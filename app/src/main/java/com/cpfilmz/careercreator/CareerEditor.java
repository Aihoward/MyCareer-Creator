package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Isolated editor: exact bit boundaries only, immutable inputs, never overwrites a save. */
public final class CareerEditor {
    private static final int FACE=256, JERSEY=301, OVR=1461, OVR_COPY=1482;
    /** Field offsets relative to the validated 3644-bit player record; preview mappings. */
    public enum Field {
        CLOSE("Close shot",2844, true), MID("Mid-range",2852,true),
        HANDLE("Ball handling",2860,true), THREE("Three-point shot",2868,true),
        FREE_THROW("Free throw",2876,true), INSIDE("Standing layup / inside",2900,true),
        LAYUP("Driving layup",2908,true), DUNK("Dunk",2948,true),
        STANDING_DUNK("Standing dunk",2956,true), BLOCK("Block",3028,true),
        STEAL("Steal",3044,true), SPEED("Speed",3052,true),
        STAMINA("Stamina",3060,true), VERTICAL("Vertical",3076,true),
        OFF_REBOUND("Offensive rebound",3084,true), DEF_REBOUND("Defensive rebound",3092,true),
        QUICKNESS("Quickness",3140,true), STRENGTH("Strength",3156,true),
        SHOT_TENDENCY("Shot frequency",3180,false), INSIDE_TENDENCY("Inside shot",3188,false),
        CLOSE_TENDENCY("Close shot",3196,false), MID_TENDENCY("Mid-range shot",3204,false),
        THREE_TENDENCY("Three-point shot",3212,false), DRIVE_TENDENCY("Drive lane",3220,false);
        public final String label;public final int offset;public final boolean attribute;
        Field(String label,int offset,boolean attribute){this.label=label;this.offset=offset;this.attribute=attribute;}
        public int min(){return attribute?25:0;}
        public int max(){return attribute?99:100;}
        int decode(int raw){return attribute?raw/3+25:raw;}
        int encode(int value){return attribute?(value-25)*3:value;}
    }
    private static void require(boolean condition,String message){if(!condition)throw new IllegalArgumentException(message);}
    private static int read(byte[] b,int at,int width){
        int v=0;for(int i=0;i<width;i++)v=(v<<1)|((b[(at+i)>>>3]>>>(7-((at+i)&7)))&1);return v;
    }
    private static void write(byte[] b,int at,int width,int value){
        for(int i=0;i<width;i++){int p=at+i,mask=1<<(7-(p&7));b[p>>>3]=(byte)((b[p>>>3]&~mask)|(((value>>>(width-1-i))&1)!=0?mask:0));}
    }
    public static final class Session {
        private final byte[] source;
        private final CareerEngine.Save parsed;
        private final int row;
        public final String filename,player,team;
        public final int slot,face,jersey,progress,overall,overallCopy;
        Session(byte[] bytes,String filename){
            require(filename!=null&&filename.toLowerCase(Locale.ROOT).endsWith(".cmg"),"Choose an existing .CMG save.");
            source=bytes.clone();parsed=CareerEngine.parse(source,true);
            require(parsed.selector!=null&&!parsed.selector.unassigned(),"The controlled player and NBA team cannot be verified. Finish the draft first.");
            slot=parsed.selector.playerId;progress=parsed.selector.progressWord;
            CareerEngine.Player p=parsed.controlled();player=p.name;team=parsed.teams.get(parsed.selector.teamId).name;face=p.face;
            this.filename=filename;row=CareerEngine.locatePlayerTable(source)+slot*CareerEngine.PLAYER_STRIDE;
            require(read(source,row,32)==(0x01030000|slot)&&read(source,row+FACE,16)==face,"Player row could not be verified.");
            jersey=read(source,row+JERSEY,7);
            overall=read(source,row+OVR,7);overallCopy=read(source,row+OVR_COPY,7);
        }
        public String suggestedName(){
            String base=parsed.controlled().lastName.replaceAll("[^A-Za-z0-9_-]","");
            if(base.isEmpty())base="Career";
            return base.substring(0,Math.min(40,base.length()))+"_Edit.CMG";
        }
        public String jerseyLabel(){return jersey<=99?String.valueOf(jersey):"Stored code "+jersey+" (preserve)";}
        public String animationKey(SlamAnimations.MapFile map){
            String generic="G"+slot,numeric=String.valueOf(face);
            boolean g=map.entries().containsKey(generic),n=map.entries().containsKey(numeric);
            if(g&&n)return null; // No assumption about SLAM precedence.
            if(g)return generic;
            if(!n)return null;
            for(CareerEngine.Player p:parsed.players)if(p.id!=slot&&p.face==face&&!p.name.isEmpty())return null;
            return numeric;
        }
        public List<String> animationChoices(SlamAnimations.MapFile map){
            return new ArrayList<>(map.entries().keySet());
        }
        public String animationValue(SlamAnimations.MapFile map,String key){return map.entries().get(key);}
        public SlamAnimations.MapFile importAnimation(byte[] bytes,String actual,SlamAnimations.Kind kind){
            require(actual!=null&&actual.equalsIgnoreCase(filename+".ini"),"Select the matching "+filename+".ini from SLAM/"+kind.directory+"/rosters.");
            return SlamAnimations.parseCareerIni(bytes,filename,kind);
        }
        public int value(Field field){return field.decode(read(source,row+field.offset,8));}
        public boolean editable(Field field){int v=value(field);return v>=field.min()&&v<=field.max();}
        public boolean overallEditable(){return overall==overallCopy&&overall>=25&&overall<=99;}
        public byte[] edit(int newJersey){return edit(newJersey,null,Collections.emptyMap());}
        public byte[] edit(int newJersey,Integer newOverall,Map<Field,Integer> fields){
            require(newJersey==jersey||newJersey>=0&&newJersey<=99,"Jersey number must be 0–99 (or leave its existing code unchanged).");
            byte[] out=source.clone();
            boolean[] allowed=new boolean[CareerEngine.PLAYER_STRIDE];
            LinkedHashMap<Integer,int[]> expected=new LinkedHashMap<>();
            put(out,allowed,expected,JERSEY,7,newJersey);
            if(newOverall!=null&&newOverall!=overall){
                require(overallEditable(),"The stored overall values disagree. This save's overall is read-only.");
                require(newOverall>=25&&newOverall<=99,"Overall must be 25–99.");
                put(out,allowed,expected,OVR,7,newOverall);
                put(out,allowed,expected,OVR_COPY,7,newOverall);
            }
            for(Map.Entry<Field,Integer> edit:fields.entrySet()){
                Field field=edit.getKey();int v=edit.getValue();
                if(v==value(field))continue; // Preserve original fractional/reserved encodings if unchanged.
                require(editable(field)&&v>=field.min()&&v<=field.max(),field.label+" must be "+field.min()+"–"+field.max()+".");
                put(out,allowed,expected,field.offset,8,field.encode(v));
            }
            long crc=CareerEngine.crc32(out);for(int i=0;i<4;i++)out[i]=(byte)(crc>>>(24-i*8));
            for(int i=4;i<out.length;i++){
                int diff=(source[i]^out[i])&255;if(diff==0)continue;
                for(int j=0;j<8;j++)if((diff&(128>>>j))!=0){
                    int pos=i*8+j-row;require(pos>=0&&pos<allowed.length&&allowed[pos],"Unexpected change outside editor fields.");
                }
            }
            CareerEngine.Save check=CareerEngine.parse(out,true);
            require(check.selector!=null&&check.selector.offset==parsed.selector.offset&&check.selector.playerId==slot&&check.selector.teamId==parsed.selector.teamId&&check.selector.progressWord==progress,"Career identity or progress changed; refusing export.");
            require(check.players.size()==parsed.players.size()&&check.teams.size()==parsed.teams.size(),"Roster changed; refusing export.");
            for(int i=0;i<check.players.size();i++){
                CareerEngine.Player before=parsed.players.get(i),after=check.players.get(i);
                require(before.name.equals(after.name)&&after.face==before.face,"Unexpected player change.");
            }
            for(int i=0;i<check.teams.size();i++)require(parsed.teams.get(i).members.equals(check.teams.get(i).members),"Team membership changed.");
            for(Map.Entry<Integer,int[]> e:expected.entrySet())require(read(out,row+e.getKey(),e.getValue()[0])==e.getValue()[1],"Field write verification failed.");
            return out;
        }
        private void put(byte[] out,boolean[] allowed,Map<Integer,int[]> expected,int offset,int width,int value){
            for(int i=offset;i<offset+width;i++){
                require(!allowed[i],"Overlapping editor fields.");allowed[i]=true;
            }
            expected.put(offset,new int[]{width,value});write(out,row+offset,width,value);
        }
    }
    public static Session open(byte[] data,String filename){return new Session(data,filename);}
    public static final class Output{
        public final String filename,mime,careerName;public final byte[] bytes;
        /** Nonempty only for a direct CMG + matching sidecars export. */
        public final Map<SlamAnimations.Kind,byte[]> animationFiles;
        Output(String filename,String mime,String careerName,byte[] bytes){this(filename,mime,careerName,bytes,Collections.emptyMap());}
        Output(String filename,String mime,String careerName,byte[] bytes,Map<SlamAnimations.Kind,byte[]> animationFiles){
            this.filename=filename;this.mime=mime;this.careerName=careerName;this.bytes=bytes;
            this.animationFiles=Collections.unmodifiableMap(new LinkedHashMap<>(animationFiles));
        }
    }
    public static Output export(Session s,String name,int jersey,Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps,Map<SlamAnimations.Kind,String> donors)throws IOException{
        return export(s,name,jersey,null,Collections.emptyMap(),maps,donors);
    }
    public static Output export(Session s,String name,int jersey,Integer overall,Map<Field,Integer> fields,Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps,Map<SlamAnimations.Kind,String> donors)throws IOException{
        return export(s,name,jersey,overall,fields,maps,donors,false);
    }
    public static Output export(Session s,String name,int jersey,Integer overall,Map<Field,Integer> fields,Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps,Map<SlamAnimations.Kind,String> donors,boolean directSlam)throws IOException{
        require(InstallNames.isExportedCareerName(name)&&name.matches("[A-Za-z0-9_-]+\\.CMG"),"Use a simple new name ending in .CMG.");
        require(!name.equalsIgnoreCase(s.filename),"Choose a different name to preserve your original career.");
        byte[] cmg=s.edit(jersey,overall,fields);
        require(!directSlam||!maps.isEmpty(),"SLAM is enabled, but no matching career INIs were loaded.");
        require(maps.keySet().containsAll(donors.keySet()),"Animation selection does not match the loaded INIs.");
        if(maps.isEmpty())return new Output(name,"application/octet-stream",name,cmg);
        Map<SlamAnimations.Kind,byte[]> sidecars=new EnumMap<>(SlamAnimations.Kind.class);
        for(Map.Entry<SlamAnimations.Kind,SlamAnimations.MapFile> e:maps.entrySet()){
            SlamAnimations.MapFile map=e.getValue();require(map.kind==e.getKey()&&map.filename.equalsIgnoreCase(s.filename+".ini"),"Mismatched career INI.");
            require(map.count()>0,"Empty career INI: "+map.kind.directory+".");
            sidecars.put(e.getKey(),map.editorCopy(name,s.animationKey(map),donors.get(e.getKey())));
        }
        if(directSlam)return new Output(name,"application/octet-stream",name,cmg,sidecars);
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(raw)){
            entry(zip,"Saves/"+name,cmg);
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:sidecars.entrySet())
                entry(zip,"SLAM/"+e.getKey().directory+"/rosters/"+name+".ini",e.getValue());
            entry(zip,"READ_ME.txt",("CAREER EDITOR PREVIEW\nKeep the original save and INIs. Close NBA 2K14 before copying files.\nCopy the CMG from Saves into AppData/Roaming/2K Sports/NBA 2K14/Saves inside your Windows environment.\nCopy any SLAM files into their matching game-folder paths. Do not overwrite other careers.\nWhen first loading the exported copy, use the established one-time in-game Save As and copy matching SLAM INIs to that new name if needed.\nJersey, ratings and tendencies may not immediately reflect in cached menus. The game may recalculate overall. Cyberface IDs are preserved. Skill points are unchanged. Native-game persistence of advanced edits is not yet verified.\n").getBytes(StandardCharsets.UTF_8));
        }
        return new Output(name.substring(0,name.length()-4)+"_SLAM.zip","application/zip",name,raw.toByteArray());
    }
    private static void entry(ZipOutputStream zip,String name,byte[] bytes)throws IOException{zip.putNextEntry(new ZipEntry(name));zip.write(bytes);zip.closeEntry();}
}
