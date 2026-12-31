package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;

/** Copies user-supplied SLAM player assignments; does not install or bundle the mod. */
public final class SlamAnimations {
    public static final int MAX_INI_SIZE=1024*1024;
    public static final int MAX_EXPORT_SIZE=32*1024*1024;
    public enum Kind {
        SIGNATURE("SigExt"), GOTO("GotoShotExt");
        public final String directory;
        Kind(String directory){this.directory=directory;}
    }
    public static final class MapFile {
        public final Kind kind;
        public final String filename;
        private final LinkedHashMap<String,String> assignments;
        private final Charset encoding;
        private final byte[] sourceBytes;
        MapFile(Kind kind,String filename,LinkedHashMap<String,String> entries,Charset encoding,byte[] bytes){
            this.kind=kind;this.filename=filename;this.assignments=entries;this.encoding=encoding;this.sourceBytes=bytes.clone();
        }
        public int count(){return assignments.size();}
        // Editor only offers existing assignments. No invented IDs or unknown field order.
        Map<String,String> entries(){return Collections.unmodifiableMap(assignments);}
        byte[] editorCopy(String name,String target,String donor){
            require(InstallNames.isExportedCareerName(name),"Invalid edited career name.");
            // A plain rename carries the original assignments and formatting byte-for-byte.
            if(donor==null)return sourceBytes.clone();
            LinkedHashMap<String,String> copy=new LinkedHashMap<>(assignments);
            if(donor!=null){
                require(target!=null&&copy.containsKey(target)&&copy.containsKey(donor),"Select an existing, unambiguous animation assignment.");
                // Preserve the destination player's comment, not the donor's name.
                String original=copy.get(target),value=copy.get(donor).split(";",2)[0].trim();
                int comment=original.indexOf(';');
                copy.put(target,value+(comment<0?"":" "+original.substring(comment)));
            }
            StringBuilder out=new StringBuilder("; Career editor copy for "+name+"\r\n[Players]\r\n");
            for(Map.Entry<String,String> entry:copy.entrySet())out.append(entry.getKey()).append('=').append(entry.getValue()).append("\r\n");
            byte[] bytes=out.toString().getBytes(encoding);
            MapFile verified=parseCareerIni(bytes,name,kind);
            require(verified.assignments.equals(copy),"Animation copy failed verification.");
            return bytes;
        }
    }
    public static final class Export {
        public final byte[] bytes;
        public final String filename,mime,summary;
        public final Map<Kind,byte[]> animationFiles;
        Export(byte[] bytes,String name,String mime,String summary,Map<Kind,byte[]> animationFiles){
            this.bytes=bytes;this.filename=name;this.mime=mime;this.summary=summary;this.animationFiles=Collections.unmodifiableMap(new LinkedHashMap<>(animationFiles));
        }
    }
    private static void require(boolean ok,String message){if(!ok)throw new IllegalArgumentException(message);}
    public static MapFile parse(byte[] bytes,String filename,String rosterFilename,Kind kind){
        require(kind!=null&&rosterFilename!=null&&rosterFilename.toLowerCase(Locale.ROOT).endsWith(".ros"),
            "Import a named .ROS roster first.");
        require(filename!=null&&filename.equalsIgnoreCase(rosterFilename+".ini"),
            "Choose the INI matching "+rosterFilename+".ini from SLAM/"+kind.directory+"/rosters/.");
        return parseAssignments(bytes,filename,kind);
    }
    /** Same validation as roster INIs; only for an existing matching career-specific INI. */
    static MapFile parseCareerIni(byte[] bytes,String careerName,Kind kind){
        require(kind!=null&&InstallNames.isExportedCareerName(careerName),"Invalid career INI name.");
        return parseAssignments(bytes,careerName+".ini",kind);
    }
    private static MapFile parseAssignments(byte[] bytes,String filename,Kind kind){
        require(bytes!=null&&bytes.length>0&&bytes.length<=MAX_INI_SIZE,"INI is empty or exceeds 1 MB.");
        String text;Charset encoding=StandardCharsets.UTF_8;
        try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString();}
        catch(CharacterCodingException e){
            // Older Windows INIs may store accented names as ANSI.
            encoding=Charset.forName("windows-1252");text=new String(bytes,encoding);
        }
        if(text.startsWith("\uFEFF"))text=text.substring(1);
        require(text.indexOf('\0')<0,"Unsupported binary or UTF-16 INI. Save it as UTF-8 or Windows text.");
        boolean players=false;
        LinkedHashMap<String,String> entries=new LinkedHashMap<>();
        int line=0;
        for(String raw:text.split("\\r?\\n",-1)){
            line++;
            String s=raw.trim();
            if(s.isEmpty()||s.startsWith(";")||s.startsWith("#"))continue;
            if(s.equalsIgnoreCase("[Players]")){require(!players,"Duplicate [Players] section.");players=true;continue;}
            require(players&&!s.startsWith("["),"Expected a SLAM [Players] INI (line "+line+").");
            int eq=s.indexOf('=');
            require(eq>0,"Invalid INI entry at line "+line+".");
            String key=s.substring(0,eq).trim().toUpperCase(Locale.ROOT);
            String value=s.substring(eq+1).trim();
            require(key.matches("G?[0-9]{1,5}"),"Invalid player key at line "+line+".");
            boolean generic=key.startsWith("G");
            int id=Integer.parseInt(generic?key.substring(1):key);
            require(id<=65535,"Player key is out of range.");
            key=(generic?"G":"")+id;
            String actual=value.split(";",2)[0].trim();
            require(!actual.isEmpty()&&value.length()<=512&&!value.matches(".*[\\p{Cntrl}&&[^\\t]].*"),"Invalid value at line "+line+".");
            if(kind==Kind.SIGNATURE){
                require(actual.matches("[0-9]+(\\s*,\\s*[0-9]+){0,8}"),"Expected numeric SigExt animation IDs at line "+line+". Check that you selected SigExt, not GotoShotExt.");
                for(String part:actual.split(",")){
                    try{require(Long.parseLong(part.trim())<=65535,"Animation ID out of range.");}
                    catch(NumberFormatException e){throw new IllegalArgumentException("Animation ID out of range at line "+line+".");}
                }
            }else{
                // GotoShotExt stores named sets (including optional '; name' comments).
                require(!actual.matches("[0-9]+(\\s*,\\s*[0-9]+)+"),"This appears to be a SigExt file, not GotoShotExt.");
            }
            require(!entries.containsKey(key),"Duplicate player key "+key+".");
            entries.put(key,value);
            require(entries.size()<=10000,"Too many animation entries.");
        }
        require(players,"This is not a supported SLAM [Players] INI.");
        return new MapFile(kind,filename,entries,encoding,bytes);
    }
    private static boolean same(CareerEngine.Player a,CareerEngine.Player b){
        return !a.name.isEmpty()&&a.face==b.face&&a.name.trim().equalsIgnoreCase(b.name.trim());
    }
    private static String remapGeneric(String key,CareerEngine.Save roster,CareerEngine.Save career){
        int id=Integer.parseInt(key.substring(1));
        if(id>=roster.players.size())return null;
        CareerEngine.Player from=roster.players.get(id);
        if(id<career.players.size()&&same(from,career.players.get(id)))return "G"+id;
        CareerEngine.Player match=null;
        for(CareerEngine.Player p:career.players)if(same(from,p)){if(match!=null)return null;match=p;}
        return match==null?null:"G"+match.id;
    }
    private static final class Transferred {
        final byte[] bytes;final int copied,skipped;
        Transferred(byte[] bytes,int copied,int skipped){this.bytes=bytes;this.copied=copied;this.skipped=skipped;}
    }
    private static Transferred transfer(MapFile source,CareerEngine.Save roster,CareerEngine.Save career,String filename){
        LinkedHashMap<String,String> out=new LinkedHashMap<>();int skipped=0;
        for(Map.Entry<String,String> e:source.assignments.entrySet()){
            String key=e.getKey().startsWith("G")?remapGeneric(e.getKey(),roster,career):e.getKey();
            if(key==null||out.containsKey(key)){skipped++;continue;}
            out.put(key,e.getValue());
        }
        StringBuilder s=new StringBuilder("; "+source.kind.directory+" assignments copied for "+filename+"\r\n[Players]\r\n");
        for(Map.Entry<String,String> e:out.entrySet())s.append(e.getKey()).append('=').append(e.getValue()).append("\r\n");
        return new Transferred(s.toString().getBytes(source.encoding),out.size(),skipped);
    }
    public static final class AnimationPayload {
        public final Map<Kind,byte[]> files;
        public final String summary;
        AnimationPayload(Map<Kind,byte[]> files,String summary){this.files=Collections.unmodifiableMap(files);this.summary=summary;}
    }
    /** Use the actual exported CMG name, not just the suggested name. */
    public static AnimationPayload prepare(String filename,CareerEngine.Save roster,CareerEngine.Save career,MapFile sig,MapFile go){
        require(InstallNames.isExportedCareerName(filename),"Use a valid .CMG filename (surname, optional numbered copy).");
        require(sig!=null||go!=null,"Import at least one matching SLAM animation INI, or turn off SLAM.");
        require(sig==null||sig.kind==Kind.SIGNATURE,"Invalid SigExt import.");
        require(go==null||go.kind==Kind.GOTO,"Invalid GotoShotExt import.");
        Map<Kind,byte[]> files=new LinkedHashMap<>();
        StringBuilder report=new StringBuilder();
        for(MapFile source:new MapFile[]{sig,go}){
            if(source==null)continue;
            Transferred t=transfer(source,roster,career,filename);
            files.put(source.kind,t.bytes);
            if(report.length()>0)report.append("\n");
            report.append(source.kind.directory).append(": ").append(t.copied).append(" assignments");
            if(t.skipped>0)report.append(" (").append(t.skipped).append(" unresolved/duplicate generic slots skipped)");
        }
        return new AnimationPayload(files,report.toString());
    }
    private static void put(ZipOutputStream zip,String name,byte[] data)throws IOException{
        zip.putNextEntry(new ZipEntry(name));zip.write(data);zip.closeEntry();
    }
    public static Export export(CareerEngine.Output save,CareerEngine.Save roster,CareerEngine.Save career,boolean enabled,MapFile sig,MapFile go)throws IOException{
        return export(save,roster,career,enabled,sig,go,false);
    }
    public static Export export(CareerEngine.Output save,CareerEngine.Save roster,CareerEngine.Save career,boolean enabled,MapFile sig,MapFile go,boolean installerZip)throws IOException{
        if(!enabled&&!installerZip)return new Export(save.bytes,save.filename,"application/octet-stream","Standard career (.CMG)",Collections.emptyMap());
        if(enabled)require(sig!=null||go!=null,"Import at least one matching SLAM animation INI, or turn off SLAM.");
        else{sig=null;go=null;}
        require(sig==null||sig.kind==Kind.SIGNATURE,"Invalid SigExt import.");
        require(go==null||go.kind==Kind.GOTO,"Invalid GotoShotExt import.");
        require(save.filename.matches("[A-Za-z0-9_-]+\\.CMG"),"Invalid generated filename.");
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        AnimationPayload payload=enabled?prepare(save.filename,roster,career,sig,go):new AnimationPayload(Collections.emptyMap(),"");
        String report=payload.summary;
        Map<Kind,byte[]> animationFiles=payload.files;
        try(ZipOutputStream zip=new ZipOutputStream(buffer)){
            put(zip,"Saves/"+save.filename,save.bytes);
            for(Map.Entry<Kind,byte[]> entry:animationFiles.entrySet())
                put(zip,"SLAM/"+entry.getKey().directory+"/rosters/"+save.filename+".ini",entry.getValue());
            String readme="MyCareer Creator - installation package\r\n\r\n"
                +"Close NBA 2K14. Extract the ZIP. Open INSTALL.bat inside the Windows container or Windows PC; it copies the save and included INIs without replacing existing files. If it cannot find the game directory, enter its path. For manual installation, copy the CMG from Saves into the game's Saves folder. "
                +"Merge the included SLAM folder into the folder containing nba2k14.exe. Back up any same-name files.\r\n"
                +"Do not rename the CMG independently of the included INIs. Launch NBA 2K14, load the career, and check the animations. "
                +"BEFORE YOUR FIRST GAME: In NBA 2K14, use Save As once to create a new unused career filename. Exit MyCareer and reload that new save. This one-time workaround made autosave retain progression in tested careers. After a game, let autosave finish, reload, and confirm the next opponent, record and stats. Keep original files backed up.\r\n"
                +(enabled?"If animations are missing after Save As, close the game and use Career tools > Copy SLAM INIs to Save As name, or manually copy the matching career INI(s) in each installed SLAM rosters folder to the exact new career filename plus .ini. Keep the originals and do not overwrite unrelated INIs.\r\n":"")
                +(enabled?"SLAM and compatible animation mods must already be installed. Only the INIs you supplied are included, not the game or mods.\r\n":"Standard career: no SLAM or animation mods required.\r\n")+"\r\n"
                +report+"\r\n";
            put(zip,"READ_ME.txt",readme.getBytes(StandardCharsets.UTF_8));
            put(zip,"INSTALL.bat",WindowsInstaller.script(save.filename,animationFiles.keySet()).getBytes(StandardCharsets.US_ASCII));
        }
        require(buffer.size()<=MAX_EXPORT_SIZE,"Generated ZIP exceeds 32 MB.");
        return new Export(buffer.toByteArray(),save.filename.substring(0,save.filename.length()-4)+(enabled?"_SLAM.zip":"_Install.zip"),"application/zip",enabled?report:"Standard career + Windows installer",animationFiles);
    }
}
