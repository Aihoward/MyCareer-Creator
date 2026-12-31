package com.cpfilmz.careercreator;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.util.*;

/** Only missing, unambiguous face IDs are copied from user-supplied packs. */
public final class FaceSyncActivity extends ToolkitActivity {
    private List<FaceSync.Player> target,donor;
    private String targetName="Not selected",donorName="Not selected";
    private Uri packTree;
    private String packName="Not selected",gameName="Remembered game folder";
    private boolean all=true;
    private DirectInstaller.FaceScan scan;
    @Override public void onCreate(Bundle b){super.onCreate(b);render("Find missing files, then copy verified matches. Close the game first.");Uri remembered=new RememberedInputs(this).get(RememberedInputs.ROSTER);if(remembered!=null)loadRoster(remembered,true);}
    private void render(String message){
        page("FACESCAN AUTO SYNC",message);
        LinearLayout setup=panel();label(setup,"1. Select your sources",19,true);
        button(setup,"Choose target roster (.ROS)",false,()->pick(1,false,false));label(setup,targetName,14,false);
        button(setup,"Choose donor roster (.ROS)",false,()->pick(2,false,false));label(setup,donorName,14,false);
        button(setup,"Choose extracted donor faces folder",false,()->pick(3,true,false));label(setup,packName,14,false);
        button(setup,"Choose NBA 2K14 game folder",false,()->pick(4,true,true));label(setup,gameTree==null?"Not selected":gameName,14,false);
        label(setup,"The donor roster supplies player names and face IDs. Select the matching extracted pack, not ZIP/RAR files. Existing faces and both rosters are preserved.",14,false);
        Switch others=new Switch(this);others.setText("Include other named players (free agents, historic teams)");others.setTextColor(TEXT);others.setChecked(all);add(setup,others,10);others.setOnCheckedChangeListener((v,on)->{if(busy){v.setChecked(all);return;}all=on;scan=null;render("Scope changed. Scan again.");});
        button(setup,"Scan for missing faces",true,()->scan());
        if(scan!=null){
            LinearLayout report=panel();label(report,"2. Review matches",19,true);label(report,scan.plan.summary(),15,true);
            label(report,scan.available<0?"Free space unavailable from Android. Check your storage before installing.":String.format(Locale.ROOT,"Free storage: %.2f GiB (512 MiB reserve)",scan.available/1073741824.0),14,false);
            label(report,"Only unique name-to-ID matches with one usable local pack file are eligible. Unmatched or ambiguous players are skipped.",14,false);
            if(!scan.plan.matches.isEmpty()){
                button(report,"Review all "+scan.plan.matches.size()+" matches",false,()->{StringBuilder s=new StringBuilder();for(FaceSync.Match m:scan.plan.matches)s.append(m.name).append("\n").append(m.source.path).append(" → ").append(m.filename()).append("\n\n");new AlertDialog.Builder(this).setTitle("Planned file copies").setMessage(s.toString()).setPositiveButton("Close",null).show();});
                button(report,"Install "+scan.plan.matches.size()+" missing faces",true,()->confirm());
            }
        }
        label(body,"Missing means no matching face filename exists in the game folder. This cannot detect a wrong-looking or damaged existing face.",13,false);
    }
    private void loadRoster(Uri uri,boolean isTarget){scan=null;render("Selecting roster…");work("Reading "+(isTarget?"target":"donor")+" roster…",()->{
        String name=display(uri);if(!name.toLowerCase(Locale.ROOT).endsWith(".ros"))throw new IllegalArgumentException("Select a .ROS roster.");
        return new AbstractMap.SimpleImmutableEntry<>(name,FaceSync.roster(CareerEngine.parse(read(uri,CareerEngine.MAX_FILE_SIZE),false)));
    },result->{if(isTarget){target=result.getValue();targetName=result.getKey();}else{donor=result.getValue();donorName=result.getKey();}render("Roster verified.");});}
    private void scan(){
        if(target==null||donor==null||gameTree==null||packTree==null){status.setText("Choose both rosters, the donor pack folder and the game folder first.");return;}
        scan=null;render("Preparing a scan…");work("Scanning face files and matching roster names…",()->installer().scanFaces(gameTree,packTree,target,donor,all),result->{scan=result;render("Scan complete. Review before writing any files.");});
    }
    private void confirm(){
        DirectInstaller.FaceScan plan=scan;if(plan==null)return;
        try{FaceSync.requireSpace(plan.plan.bytes,plan.available);}catch(Exception e){status.setText(e.getMessage());return;}
        new AlertDialog.Builder(this).setTitle("Install missing cyberfaces?").setMessage(plan.plan.summary()+"\n\nOnly your supplied files will be copied. Close NBA 2K14 first. "+(plan.available<0?"Free space could not be checked. ":"")+"No existing files will be overwritten.").setNegativeButton("Cancel",null).setPositiveButton("Install",(d,w)->work("Copying and verifying faces. Keep the app open…",()->installer().installFaces(plan),result->{scan=null;render(result);})).show();
    }
    @Override protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();scan=null;if(code==1||code==2){loadRoster(u,code==1);}else if(code==3){packTree=u;packName=android.provider.DocumentsContract.getTreeDocumentId(u);render("Donor folder selected.");}else if(code==4){work("Checking game folder…",()->installer().validateGame(u),s->{rememberGame(u,data);gameName=s;render("Game folder verified.");});}}
}
