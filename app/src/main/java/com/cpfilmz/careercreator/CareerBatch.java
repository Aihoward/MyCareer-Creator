package com.cpfilmz.careercreator;

import java.io.IOException;
import java.util.*;

/** Pure batch planning; each generated save is verified and released before generating the next. */
public final class CareerBatch {
    public static final int LIMIT=20;
    public enum Mode { CMG, SLAM_ZIP, HYBRID }
    private CareerBatch(){}
    public static String customName(String input){
        if(input==null||input.trim().isEmpty())return null;
        String s=input.trim();
        if(s.toLowerCase(Locale.ROOT).endsWith(".cmg"))s=s.substring(0,s.length()-4);
        if(!s.matches("[A-Za-z0-9_-]{1,40}")||!InstallNames.isExportedCareerName(s+".CMG"))
            throw new IllegalArgumentException("Use 1–40 letters, numbers, underscores or hyphens (optional .CMG).");
        return s+".CMG";
    }
    public static final class Entry{
        public final CareerEngine.Player player;
        public final String custom;
        public Entry(CareerEngine.Player player,String input){
            if(player==null)throw new IllegalArgumentException("Select a player.");
            this.player=player;this.custom=customName(input);
        }
        public String label(){return custom==null?"Default surname":custom;}
    }
    public static void validateQueue(List<Entry> entries,CareerEngine.Save roster,CareerEngine.Save source){
        if(entries==null||entries.isEmpty()||entries.size()>LIMIT)throw new IllegalArgumentException("Queue 1–"+LIMIT+" players.");
        if(source==null||source.selector==null||!source.selector.progressed())throw new IllegalArgumentException("Import a progressed template first.");
        Set<Integer> ids=new HashSet<>();
        for(Entry e:entries){
            if(!ids.add(e.player.id))throw new IllegalArgumentException("A player is already in the queue.");
            CareerEngine.candidate(roster,source,e.player);
        }
    }
    public static CareerEngine.Output generateVerified(CareerEngine.Save source,CareerEngine.Candidate c,String custom)throws IOException{
        CareerEngine.Output out=CareerEngine.generate(source,c);
        if(custom!=null){String name=customName(custom);if(name!=null)out=out.renamed(name);}
        CareerEngine.Save check=CareerEngine.parse(out.bytes,true);
        if(check.selector==null||check.selector.playerId!=c.player.id||check.selector.teamId!=c.team.id
            ||check.selector.progressWord!=source.selector.progressWord||check.controlled().face!=c.player.face||!check.controlled().name.equals(c.player.name))
            throw new IOException("Re-parsed save did not match the selected player.");
        return out;
    }
    public static String uniqueOutputName(String preferred,Set<String> destination,Collection<Set<String>> sidecars){
        if(preferred==null||!preferred.matches("[A-Za-z0-9_-]+\\.CMG")||!InstallNames.isExportedCareerName(preferred))
            throw new IllegalArgumentException("Invalid preferred career name.");
        Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);used.addAll(destination);
        // Reserve the stem for both individual and packaged output formats.
        for(String f:destination){
            String low=f.toLowerCase(Locale.ROOT);
            if(low.endsWith("_slam.zip")||low.endsWith("_install.zip")){
                int last=f.lastIndexOf('_');
                used.add(f.substring(0,last)+".CMG");
            }
        }
        return InstallNames.unique(preferred,used,sidecars);
    }
    public static String storedName(String careerName,Mode mode){
        if(mode==Mode.SLAM_ZIP)return careerName.substring(0,careerName.length()-4)+"_SLAM.zip";
        return careerName;
    }
}
