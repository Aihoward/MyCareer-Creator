package com.cpfilmz.careercreator;

import java.util.*;

/** Plans exact-name, byte-identical aliases. Never rewrites an existing assignment file. */
public final class AnimationAliases {
    private AnimationAliases(){}
    public static String careerName(String input){
        if(input==null)throw new IllegalArgumentException("Enter a career filename.");
        String n=input.trim();
        if(!n.toLowerCase(Locale.ROOT).endsWith(".cmg"))n+=".CMG";
        if(!InstallNames.isExportedCareerName(n))throw new IllegalArgumentException("Use the exact simple career name, e.g. Edwards2.CMG.");
        return n;
    }
    public static void validateNames(String source,String destination){
        if(!InstallNames.isExportedCareerName(source)||!InstallNames.isExportedCareerName(destination))
            throw new IllegalArgumentException("Invalid career filename.");
        if(source.equalsIgnoreCase(destination))throw new IllegalArgumentException("The source and new Save As names must be different.");
    }
    public enum Decision { COPY, ALREADY_MATCHES }
    public static Decision decide(SlamAnimations.Kind kind,String source,String destination,byte[] original,byte[] existing){
        validateNames(source,destination);
        if(kind==null)throw new IllegalArgumentException("Unknown SLAM extension.");
        SlamAnimations.parseCareerIni(original,source,kind);
        if(existing==null)return Decision.COPY;
        if(!Arrays.equals(original,existing))
            throw new IllegalArgumentException(kind.directory+": an INI already exists for "+destination+" with different contents. Nothing will be overwritten.");
        return Decision.ALREADY_MATCHES;
    }
}
