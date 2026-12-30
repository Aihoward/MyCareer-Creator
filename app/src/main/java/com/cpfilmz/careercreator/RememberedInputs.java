package com.cpfilmz.careercreator;

import android.content.*;
import android.net.Uri;

/** Retains only user-selected Android document URIs and flags, not the save bytes. */
final class RememberedInputs {
    static final String ROSTER="roster",CAREER="career",SIG="sig",GOTO="goto";
    private static final String[] ROLES={ROSTER,CAREER,SIG,GOTO};
    private final ContentResolver resolver;
    private final SharedPreferences prefs;
    RememberedInputs(Context context){resolver=context.getContentResolver();prefs=context.getSharedPreferences("remembered_inputs",Context.MODE_PRIVATE);}
    boolean enabled(){return prefs.getBoolean("enabled",true);}
    private Uri raw(String key){String s=prefs.getString(key,null);return s==null?null:Uri.parse(s);}
    Uri get(String key){
        if(!enabled())return null;
        Uri u=raw(key);if(u==null)return null;
        try{for(UriPermission p:resolver.getPersistedUriPermissions())if(u.equals(p.getUri())&&p.isReadPermission())return u;}
        catch(Exception ignored){}
        clear(key);return null;
    }
    private void releaseUnused(Uri u){
        if(u==null)return;
        for(String role:ROLES)if(u.equals(raw(role)))return;
        try{resolver.releasePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
    }
    void clear(String key){
        Uri old=raw(key);prefs.edit().remove(key).apply();releaseUnused(old);
    }
    boolean remember(String key,Uri u){
        if(!enabled())return false;
        Uri old=raw(key);
        try{
            resolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            prefs.edit().putString(key,u.toString()).apply();
            if(!u.equals(old))releaseUnused(old);
            return true;
        }catch(Exception e){clear(key);return false;}
    }
    void setEnabled(boolean enabled){
        prefs.edit().putBoolean("enabled",enabled).apply();
        if(!enabled)clearAll();
    }
    void clearAll(){
        for(String role:ROLES)clear(role);
        prefs.edit().remove("auto_sig").remove("auto_goto").remove("slam").apply();
    }
    void clearAnimations(){clear(SIG);clear(GOTO);setAuto(SIG,false);setAuto(GOTO,false);}
    boolean auto(String role){return enabled()&&prefs.getBoolean("auto_"+role,false);}
    void setAuto(String role,boolean on){if(enabled())prefs.edit().putBoolean("auto_"+role,on).apply();}
    boolean slam(){return enabled()&&prefs.getBoolean("slam",false);}
    void setSlam(boolean on){if(enabled())prefs.edit().putBoolean("slam",on).apply();}
}
