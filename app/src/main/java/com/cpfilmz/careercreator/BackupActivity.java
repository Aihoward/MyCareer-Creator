package com.cpfilmz.careercreator;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.util.*;

public final class BackupActivity extends ToolkitActivity {
    private CareerBackup.Backup backup;
    private boolean restore,includeSlam=true,zipSlam=false;
    private EditText newName;
    private String info="Close the game before taking a backup or restoring a copy.";
    private String sourceName;private byte[] source;
    private CareerEditor.Output pending;
    @Override public void onCreate(Bundle state){super.onCreate(state);render(info);}
    private void render(String message){
        page("BACKUP & RESTORE",message);
        LinearLayout choose=panel();
        button(choose,"Choose career to back up (.CMG)",true,()->pick(1,false,false));button(choose,"Open Creator backup (.ZIP)",false,()->pick(2,false,false));
        button(choose,"Choose NBA 2K14 game folder (optional)",false,()->pick(3,true,true));
        label(choose,gameTree==null?"No game folder selected. SLAM detection and direct restore require it.":"Game folder configured.",14,false);
        if(backup==null)return;
        LinearLayout p=panel();label(p,restore?"Restore a safe copy":"Back up current career",19,true);label(p,backup.name+" • "+backup.animationCount()+" matching SLAM INI(s)",15,true);
        if(!restore){
            label(p,info,14,false);
            if(gameTree!=null)button(p,"Recheck matching SLAM INIs",false,()->capture(sourceName,source));
        }
        if(backup.animationCount()>0){Switch s=new Switch(this);s.setText("Include matching SLAM animations");s.setTextColor(TEXT);s.setChecked(includeSlam);add(p,s,8);s.setOnCheckedChangeListener((v,on)->{if(!busy)includeSlam=on;else v.setChecked(includeSlam);});}
        if(restore){
            label(p,"New filename (original remains untouched)",14,true);newName=new EditText(this);newName.setSingleLine(true);newName.setTextColor(TEXT);newName.setText(backup.name.substring(0,backup.name.length()-4).replaceAll("[^A-Za-z0-9_-]","_")+"_Restored.CMG");add(p,newName,8);
            if(backup.animationCount()>0&&gameTree!=null){Switch z=new Switch(this);z.setText("Export SLAM ZIP instead of direct installation");z.setTextColor(TEXT);z.setChecked(zipSlam);add(p,z,8);z.setOnCheckedChangeListener((v,on)->{if(!busy)zipSlam=on;else v.setChecked(zipSlam);});}
            button(p,"Export restored career",true,()->prepare());
            label(p,"Restore uses the exact saved CMG bytes under a new name. No reset or regeneration. Transfer the new CMG to your Windows Saves folder.",14,false);
        }else{
            button(p,"Export verified backup ZIP",true,()->prepare());label(p,"Keep the backup outside the game folder, ideally on another drive. It preserves the exact save and any included matching INIs.",14,false);
        }
    }
    private static final class Captured{
        final CareerBackup.Backup backup;final Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps;final String info;
        Captured(CareerBackup.Backup b,Map<SlamAnimations.Kind,SlamAnimations.MapFile> m,String i){backup=b;maps=m;info=i;}
    }
    private Captured inspect(String name,byte[] bytes)throws Exception{
        Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps=Collections.emptyMap();String msg="No game folder configured; CMG only. If using SLAM, choose your game folder before backing up.";
        if(gameTree!=null){try{DirectInstaller.CareerMaps m=installer().findCareerMaps(gameTree,name);maps=m.maps;msg=m.summary;}catch(Exception e){msg="SLAM scan unavailable: "+e.getMessage()+". CMG-only backup is possible.";}}
        return new Captured(CareerBackup.capture(name,bytes,maps),maps,msg);
    }
    private void captured(Captured result){backup=result.backup;info=result.info;restore=false;includeSlam=backup.animationCount()>0;render("Career verified. Review included files.");}
    private void capture(String name,byte[] bytes){if(bytes==null)return;work("Checking current career and matching INIs…",()->inspect(name,bytes),this::captured);}
    private void prepare(){
        if(backup==null)return;
        final boolean use=includeSlam;
        final String name=restore?newName.getText().toString().trim():null;
        if(restore&&!InstallNames.isExportedCareerName(name)){status.setText("Enter a simple new filename ending in .CMG.");return;}
        final boolean direct=gameTree!=null&&!zipSlam;
        if(backup.animationCount()<2&&use){new AlertDialog.Builder(this).setTitle("Incomplete or no SLAM backup").setMessage("Only "+backup.animationCount()+" matching INI(s) are available. Vanilla needs none. A missing SLAM INI cannot be recovered from this backup. Continue with available files?").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->prepareOutput(name,use,direct)).show();}
        else prepareOutput(name,use,direct);
    }
    private void prepareOutput(String name,boolean use,boolean direct){work("Preparing verified output…",()->restore?CareerBackup.restore(backup,name,use,direct):CareerBackup.archive(use?backup:CareerBackup.capture(sourceName,source,Collections.emptyMap())),o->{pending=o;status.setText("Choose a destination for "+o.filename);pick(4,true,true);});}
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();
        if(code==1){work("Reading career…",()->{String name=display(u);byte[] bytes=read(u,CareerEngine.MAX_FILE_SIZE);Captured c=inspect(name,bytes);return new AbstractMap.SimpleImmutableEntry<>(bytes,c);},r->{source=r.getKey();sourceName=r.getValue().backup.name;captured(r.getValue());});}
        else if(code==2){work("Verifying backup hashes and save data…",()->CareerBackup.read(read(u,CareerBackup.MAX_ARCHIVE)),b->{backup=b;restore=true;includeSlam=b.animationCount()>0;zipSlam=false;source=null;sourceName=null;render("Backup checksums verified. Choose a new filename.");});}
        else if(code==3){work("Checking game folder…",()->installer().validateGame(u),s->{rememberGame(u,data);render("Game folder selected.");if(!restore&&source!=null)capture(sourceName,source);});}
        else if(code==4&&pending!=null){CareerEditor.Output out=pending;pending=null;work("Writing and verifying "+out.filename+"…",()->installer().exportEdit(u,gameTree,out),r->{status.setText("Exported "+r.filename+"\n"+r.summary);});}
    }
}
