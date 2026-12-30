package com.cpfilmz.careercreator;

import java.util.*;
/** Generates an opt-in Windows batch helper for players with inaccessible Android folders. */
public final class WindowsInstaller {
    public static String script(String filename,Set<SlamAnimations.Kind> kinds){
        if(!filename.matches("[A-Za-z0-9_-]+\\.CMG"))throw new IllegalArgumentException("Invalid filename.");
        StringBuilder s=new StringBuilder("@echo off\r\nsetlocal DisableDelayedExpansion\r\n"
            +"cd /d \"%~dp0\"\r\n"
            +"echo MyCareer Creator - close NBA 2K14 before installation.\r\n"
            +"set \"DEST=%APPDATA%\\2K Sports\\NBA 2K14\\Saves\"\r\n"
            +"if not exist \"%DEST%\\.\" goto nosaves\r\n"
            +"if not exist \"Saves\\"+filename+"\" goto missing\r\n"
            +"if exist \"%DEST%\\"+filename+"\" goto exists\r\n");
        if(!kinds.isEmpty()){
            s.append("set \"GAME=%~dp0..\"\r\nif exist \"%GAME%\\nba2k14.exe\" goto gamefound\r\n"
                +"set \"GAME=\"\r\nset /p GAME=Enter the full NBA 2K14 game folder path (without quotes): \r\n"
                +"if not defined GAME goto nogame\r\nif not exist \"%GAME%\\nba2k14.exe\" goto nogame\r\n:gamefound\r\n");
            for(SlamAnimations.Kind k:kinds){
                String path="SLAM\\"+k.directory+"\\rosters\\"+filename+".ini";
                s.append("if not exist \"").append(path).append("\" goto missing\r\n");
                s.append("if not exist \"%GAME%\\SLAM\\").append(k.directory).append("\\rosters\\.\" goto nogame\r\n");
                s.append("if exist \"%GAME%\\").append(path).append("\" goto exists\r\n");
            }
            for(SlamAnimations.Kind k:kinds){
                String path="SLAM\\"+k.directory+"\\rosters\\"+filename+".ini";
                s.append("copy /-Y /B \"").append(path).append("\" \"%GAME%\\").append(path).append("\" >nul\r\nif errorlevel 1 goto failed\r\n");
            }
        }
        s.append("copy /-Y /B \"Saves\\").append(filename).append("\" \"%DEST%\\").append(filename).append("\" >nul\r\n"
            +"if errorlevel 1 goto failed\r\necho Installed "+filename+". Load it in NBA 2K14.\r\ngoto end\r\n"
            +":exists\r\necho An existing save or animation file has the same name. No files were copied. Back up the existing files or use a different name.\r\ngoto end\r\n"
            +":nosaves\r\necho Could not find NBA 2K14 Saves in APPDATA. Run this inside your game Windows container.\r\ngoto end\r\n"
            +":nogame\r\necho Game folder or installed SLAM rosters folder was not found. No files were copied.\r\ngoto end\r\n"
            +":missing\r\necho Extract all files from the ZIP before running the installer.\r\ngoto end\r\n"
            +":failed\r\necho Copy failed. Check target folders for partial new files before retrying. No existing files were deliberately overwritten.\r\n"
            +":end\r\npause\r\nendlocal\r\n");
        return s.toString();
    }
}
