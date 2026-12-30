package com.cpfilmz.careercreator;
import java.util.*;
public final class InstallNames {
    private static boolean contains(Set<String> names,String name){
        for(String n:names)if(n.equalsIgnoreCase(name))return true;return false;
    }
    public static boolean isSavesPath(String exposedPath){
        if(exposedPath==null)return false;
        String path=exposedPath.replace('\\','/').toLowerCase(Locale.ROOT);
        while(path.endsWith("/"))path=path.substring(0,path.length()-1);
        if(path.contains("/../")||path.contains("/./"))return false;
        String suffix="appdata/roaming/2k sports/nba 2k14/saves";
        return path.equals(suffix)||path.endsWith("/"+suffix)||path.endsWith(":"+suffix);
    }
    /** Accept the chooser's filename, including Android's normal numbered-copy suffix. */
    public static boolean isExportedCareerName(String name){
        if(name==null||name.length()>100||!name.matches("[A-Za-z0-9_-]+(?: \\([0-9]+\\))?\\.[Cc][Mm][Gg]"))return false;
        String stem=name.substring(0,name.length()-4).toUpperCase(Locale.ROOT);
        return !stem.matches("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]");
    }
    /** A single common filename, avoiding case-insensitive collisions in EVERY destination. */
    public static String unique(String preferred,Set<String> saves,Collection<Set<String>> animations){
        if(!preferred.matches("[A-Za-z0-9_-]+\\.CMG"))throw new IllegalArgumentException("Invalid career name.");
        String stem=preferred.substring(0,preferred.length()-4);
        for(int i=1;i<=9999;i++){
            String name=stem+(i==1?"":"_"+i)+".CMG";
            if(contains(saves,name))continue;
            boolean taken=false;
            for(Set<String> dir:animations)if(contains(dir,name+".ini")){taken=true;break;}
            if(!taken)return name;
        }
        throw new IllegalArgumentException("Too many existing copies of "+preferred+".");
    }
}
