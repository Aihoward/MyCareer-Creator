package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Isolated editor: exact bit boundaries only, immutable inputs, never overwrites a save. */
public final class CareerEditor {
    private static final int FACE=256, JERSEY=301;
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
        public final int slot,face,jersey,progress;
        Session(byte[] bytes,String filename){
            require(filename!=null&&filename.toLowerCase(Locale.ROOT).endsWith(".cmg"),"Choose an existing .CMG save.");
            source=bytes.clone();parsed=CareerEngine.parse(source,true);
            require(parsed.selector!=null&&!parsed.selector.unassigned(),"The controlled player and NBA team cannot be verified. Finish the draft first.");
            slot=parsed.selector.playerId;progress=parsed.selector.progressWord;
            CareerEngine.Player p=parsed.controlled();player=p.name;team=parsed.teams.get(parsed.selector.teamId).name;face=p.face;
            this.filename=filename;row=CareerEngine.locatePlayerTable(source)+slot*CareerEngine.PLAYER_STRIDE;
            require(read(source,row,32)==(0x01030000|slot)&&read(source,row+FACE,16)==face,"Player row could not be verified.");
            jersey=read(source,row+JERSEY,7);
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
        public byte[] edit(int newFace,int newJersey){
            require(newFace>=0&&newFace<=65535,"Cyberface ID must be 0–65535.");
            require(newJersey==jersey||newJersey>=0&&newJersey<=99,"Jersey number must be 0–99 (or leave its existing code unchanged).");
            byte[] out=source.clone();
            write(out,row+FACE,16,newFace);write(out,row+JERSEY,7,newJersey);
            long crc=CareerEngine.crc32(out);for(int i=0;i<4;i++)out[i]=(byte)(crc>>>(24-i*8));
            for(int i=4;i<out.length;i++){
                int diff=(source[i]^out[i])&255;if(diff==0)continue;
                for(int j=0;j<8;j++)if((diff&(128>>>j))!=0){
                    int pos=i*8+j-row;require(pos>=FACE&&pos<FACE+16||pos>=JERSEY&&pos<JERSEY+7,"Unexpected change outside editor fields.");
                }
            }
            CareerEngine.Save check=CareerEngine.parse(out,true);
            require(check.selector!=null&&check.selector.offset==parsed.selector.offset&&check.selector.playerId==slot&&check.selector.teamId==parsed.selector.teamId&&check.selector.progressWord==progress,"Career identity or progress changed; refusing export.");
            require(check.players.size()==parsed.players.size()&&check.teams.size()==parsed.teams.size(),"Roster changed; refusing export.");
            for(int i=0;i<check.players.size();i++){
                CareerEngine.Player before=parsed.players.get(i),after=check.players.get(i);
                require(before.name.equals(after.name)&&after.face==(slot==i?newFace:before.face),"Unexpected player change.");
            }
            for(int i=0;i<check.teams.size();i++)require(parsed.teams.get(i).members.equals(check.teams.get(i).members),"Team membership changed.");
            require(read(out,row+JERSEY,7)==newJersey,"Jersey write verification failed.");
            return out;
        }
    }
    public static Session open(byte[] data,String filename){return new Session(data,filename);}
    public static final class Output{
        public final String filename,mime,careerName;public final byte[] bytes;
        Output(String filename,String mime,String careerName,byte[] bytes){this.filename=filename;this.mime=mime;this.careerName=careerName;this.bytes=bytes;}
    }
    public static Output export(Session s,String name,int face,int jersey,Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps,Map<SlamAnimations.Kind,String> donors)throws IOException{
        require(InstallNames.isExportedCareerName(name)&&name.matches("[A-Za-z0-9_-]+\\.CMG"),"Use a simple new name ending in .CMG.");
        require(!name.equalsIgnoreCase(s.filename),"Choose a different name to preserve your original career.");
        require(face==s.face||maps.isEmpty(),"Changing the cyberface can change SLAM key matching. Remove the animation maps or keep the original face.");
        byte[] cmg=s.edit(face,jersey);
        if(maps.isEmpty())return new Output(name,"application/octet-stream",name,cmg);
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(raw)){
            entry(zip,"Saves/"+name,cmg);
            for(Map.Entry<SlamAnimations.Kind,SlamAnimations.MapFile> e:maps.entrySet()){
                SlamAnimations.MapFile map=e.getValue();require(map.kind==e.getKey()&&map.filename.equalsIgnoreCase(s.filename+".ini"),"Mismatched career INI.");
                entry(zip,"SLAM/"+e.getKey().directory+"/rosters/"+name+".ini",map.editorCopy(name,s.animationKey(map),donors.get(e.getKey())));
            }
            entry(zip,"READ_ME.txt",("CAREER EDITOR PREVIEW\nKeep the original save and INIs. Close NBA 2K14 before copying files.\nCopy the CMG from Saves into AppData/Roaming/2K Sports/NBA 2K14/Saves inside your Windows environment.\nCopy any SLAM files into their matching game-folder paths. Do not overwrite other careers.\nWhen first loading the exported copy, use the established one-time in-game Save As and copy matching SLAM INIs to that new name if needed.\nJersey/cyberface changes may not immediately reflect in cached menus. Native-game persistence of edits is not yet verified.\n").getBytes(StandardCharsets.UTF_8));
        }
        return new Output(name.substring(0,name.length()-4)+"_SLAM.zip","application/zip",name,raw.toByteArray());
    }
    private static void entry(ZipOutputStream zip,String name,byte[] bytes)throws IOException{zip.putNextEntry(new ZipEntry(name));zip.write(bytes);zip.closeEntry();}
}
