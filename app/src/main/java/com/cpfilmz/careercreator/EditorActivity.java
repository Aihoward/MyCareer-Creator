package com.cpfilmz.careercreator;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.DocumentsContract;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Separate screen so editing cannot disturb the validated creator and batch workflows. */
public final class EditorActivity extends Activity {
    private static final int BG=0xff151219,PANEL=0xff231d27,TEXT=0xfff8eef2,MUTED=0xffc5b6bf,RED=0xffb92349,BORDER=0xff674453;
    private static final int PICK_CMG=1,PICK_SIG=2,PICK_GO=3,PICK_FOLDER=4,PICK_GAME=5;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile> maps=new EnumMap<>(SlamAnimations.Kind.class);
    private final EnumMap<SlamAnimations.Kind,Spinner> choices=new EnumMap<>(SlamAnimations.Kind.class);
    private final EnumMap<SlamAnimations.Kind,List<String>> keys=new EnumMap<>(SlamAnimations.Kind.class);
    private LinearLayout body;
    private TextView status;
    private EditText jersey,name,overall;
    private final EnumMap<CareerEditor.Field,EditText> fields=new EnumMap<>(CareerEditor.Field.class);
    private CareerEditor.Session session;
    private CareerEditor.Output pending;
    private boolean busy,closed,useSlam,zipSlam;
    private Switch slamToggle,zipToggle;
    private Uri gameTree;
    private String scanSummary="No career scanned yet.";
    private SharedPreferences slamPrefs;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        slamPrefs=getSharedPreferences("career_editor_slam",MODE_PRIVATE);
        useSlam=slamPrefs.getBoolean("enabled",new RememberedInputs(this).slam());
        String saved=getSharedPreferences("install_folders",MODE_PRIVATE).getString("game",null);
        if(saved!=null){Uri candidate=Uri.parse(saved);if(persisted(candidate))gameTree=candidate;}
        render("");
    }
    private boolean persisted(Uri uri){
        if(uri==null)return false;
        for(UriPermission p:getContentResolver().getPersistedUriPermissions())
            if(uri.equals(p.getUri())&&p.isReadPermission()&&p.isWritePermission())return true;
        return false;
    }
    private void setBusy(boolean value){busy=value;if(slamToggle!=null)slamToggle.setEnabled(!value);if(zipToggle!=null)zipToggle.setEnabled(!value);}
    private String noMatchAdvice(){return "No matching career INIs loaded. Choose the game folder, find or import matching "+session.filename+".ini files, or turn SLAM off for vanilla. If the save was renamed in-game, use the Save As helper for the original name first.";}
    @Override protected void onDestroy(){closed=true;worker.shutdownNow();super.onDestroy();}
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable surface(int fill,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(12));d.setStroke(dp(1),stroke);return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    private void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(gap);p.addView(v,lp);}
    private TextView label(LinearLayout p,String message,int size,int c,boolean bold){TextView t=new TextView(this);t.setTextColor(c);t.setTextSize(size);t.setText(message);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);add(p,t,8);return t;}
    private Button button(LinearLayout p,String title,boolean primary,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(TEXT);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setMinHeight(dp(48));
        StateListDrawable bg=new StateListDrawable();bg.addState(new int[]{android.R.attr.state_pressed},surface(0xff73354c,RED));bg.addState(new int[]{android.R.attr.state_focused},surface(0xff73354c,RED));bg.addState(new int[]{},surface(primary?RED:PANEL,BORDER));b.setBackground(bg);
        b.setOnClickListener(v->{if(!busy)run.run();else Toast.makeText(this,"Please wait…",Toast.LENGTH_SHORT).show();});add(p,b,8);return b;
    }
    private LinearLayout panel(){LinearLayout p=column();p.setBackground(surface(PANEL,BORDER));p.setPadding(dp(14),dp(14),dp(14),dp(14));add(body,p,12);return p;}
    private EditText input(LinearLayout p,String title,String value,boolean numeric){
        label(p,title,14,TEXT,true);EditText field=new EditText(this);field.setSingleLine(true);field.setTextColor(TEXT);field.setText(value);field.setSelectAllOnFocus(true);field.setTextSize(17);field.setInputType(numeric?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);field.setBackground(surface(BG,BORDER));field.setPadding(dp(12),dp(10),dp(12),dp(10));add(p,field,10);return field;
    }
    private void render(String message){
        ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);body=column();body.setPadding(dp(16),dp(14),dp(16),dp(24));sc.addView(body);setContentView(sc);
        choices.clear();keys.clear();fields.clear();overall=null;slamToggle=null;zipToggle=null;
        button(body,"‹ Back to Career Creator",false,()->finish());
        label(body,"CAREER EDITOR",24,TEXT,true);label(body,"v2.2.1 RC2 • Edit an existing career",14,MUTED,false);
        LinearLayout importPanel=panel();
        button(importPanel,session==null?"Choose existing MyCareer (.CMG)":"Choose a different career",true,()->pickFile(PICK_CMG));
        label(importPanel,"Your source file is never overwritten. Close the game before transferring an edited copy.",14,MUTED,false);
        if(session!=null){
            label(importPanel,session.player+"  •  "+session.team,20,TEXT,true);
            label(importPanel,session.filename+"\nPlayer slot "+session.slot+"  •  Stored progress "+session.progress,13,MUTED,false);
            LinearLayout animation=panel();label(animation,"SLAM animations (optional)",19,TEXT,true);
            slamToggle=new Switch(this);slamToggle.setText("Use SLAM custom animations");slamToggle.setTextColor(TEXT);slamToggle.setChecked(useSlam);slamToggle.setTextSize(16);add(animation,slamToggle,6);
            slamToggle.setOnCheckedChangeListener((view,on)->{
                if(busy)return;
                useSlam=on;slamPrefs.edit().putBoolean("enabled",on).apply();
                renderPreservingEdits(on?"SLAM enabled.":"SLAM off — CMG only.");
                if(on&&gameTree!=null&&maps.size()<SlamAnimations.Kind.values().length)scanCurrent();
            });
            if(useSlam){
                label(animation,"Game folder: "+(gameTree==null?"not selected":DocumentsContract.getTreeDocumentId(gameTree)),14,TEXT,true);
                button(animation,gameTree==null?"Choose NBA 2K14 game folder":"Change NBA 2K14 game folder",false,()->chooseGameFolder());
                if(gameTree!=null)button(animation,"Find missing career INIs",false,()->scanCurrent());
                label(animation,scanSummary,13,MUTED,false);
                label(animation,maps.size()+" of 2 matching INIs loaded"+(maps.isEmpty()?" — required before SLAM export":""),14,TEXT,true);
                label(animation,"The exact source career filename must match. Existing assignments are carried over for every player; you may optionally change a selected player's assignment.",13,MUTED,false);
                mapPanel(animation,SlamAnimations.Kind.SIGNATURE,PICK_SIG,"SigExt");
                mapPanel(animation,SlamAnimations.Kind.GOTO,PICK_GO,"GotoShotExt");
                if(gameTree!=null){
                    zipToggle=new Switch(this);zipToggle.setText("Export matching SLAM ZIP instead");zipToggle.setTextColor(TEXT);zipToggle.setChecked(zipSlam);add(animation,zipToggle,4);
                    zipToggle.setOnCheckedChangeListener((view,on)->{if(!busy){zipSlam=on;renderPreservingEdits(on?"ZIP export selected.":"Direct SLAM installation selected.");}});
                    label(animation,zipSlam?"ZIP contains CMG and matching INIs for manual transfer.":"Direct install puts matching INIs into the game folder automatically; choose a destination for the CMG only.",13,MUTED,false);
                }else label(animation,"Without game-folder access, export a matching SLAM ZIP or select the game folder for direct installation.",13,MUTED,false);
            }else label(animation,"Off for vanilla NBA 2K14. No SLAM files will be installed or exported.",13,MUTED,false);
            LinearLayout edits=panel();label(edits,"Player customization",19,TEXT,true);
            label(edits,"Cyberface (read-only): png"+session.face+".iff",14,MUTED,false);
            jersey=input(edits,"Jersey number — "+session.jerseyLabel(),Integer.toString(session.jersey),true);
            label(edits,"Your selected player's cyberface is preserved. Jersey numbers 0–99 are supported; leave special stored codes unchanged.",13,MUTED,false);
            LinearLayout ratings=panel();label(ratings,"Overall & attributes",19,TEXT,true);
            label(ratings,"Preview mappings • 25–99. Choose the values you want to change. Your game may calculate overall again using its own formula.",13,MUTED,false);
            if(session.overallEditable()){
                overall=input(ratings,"Stored overall (experimental)",Integer.toString(session.overall),true);
            }else label(ratings,"Stored overall: "+session.overall+" / "+session.overallCopy+" — read-only because stored values disagree or are outside range.",13,MUTED,false);
            button(ratings,"Set supported attributes to 99",false,()->{
                for(CareerEditor.Field f:fields.keySet())if(f.attribute)fields.get(f).setText("99");
            });
            addFields(ratings,true);
            LinearLayout tendencies=panel();label(tendencies,"Shot & drive tendencies",19,TEXT,true);
            label(tendencies,"0–100 • Changes AI decisions, not shot success. Preview mappings; game behavior needs testing.",13,MUTED,false);
            addFields(tendencies,false);
            button(ratings,"Reset ratings to original",false,()->{
                if(overall!=null)overall.setText(Integer.toString(session.overall));
                for(CareerEditor.Field f:fields.keySet())if(f.attribute)fields.get(f).setText(Integer.toString(session.value(f)));
            });
            button(tendencies,"Reset tendencies to original",false,()->{
                for(CareerEditor.Field f:fields.keySet())if(!f.attribute)fields.get(f).setText(Integer.toString(session.value(f)));
            });

            LinearLayout export=panel();label(export,"Save edited copy",19,TEXT,true);
            name=input(export,"New filename",session.suggestedName(),false);
            label(export,"Export a new CMG; with SLAM enabled, matching INIs install directly or are included in a ZIP. Private Winlator Saves may require manual CMG transfer. Keep your original and use the matching INI helper if you rename the save in-game.",13,MUTED,false);
            button(export,"Preview changes & export",true,()->preview());
        }
        LinearLayout later=panel();label(later,"Not editable yet",17,TEXT,true);
        label(later,"Skill points, other unmapped attributes and tendencies, native animations, team and starting role. These fields remain locked until their save format is verified.",13,MUTED,false);
        status=label(body,message,14,TEXT,true);status.setTextIsSelectable(true);
    }
    private void addFields(LinearLayout parent,boolean attributes){
        LinearLayout row=null;int count=0;
        for(CareerEditor.Field f:CareerEditor.Field.values()){
            if(f.attribute!=attributes)continue;
            if(count%2==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);add(parent,row,2);}
            LinearLayout cell=column();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(count%2==0)lp.rightMargin=dp(8);row.addView(cell,lp);count++;
            if(session.editable(f))fields.put(f,input(cell,f.label,Integer.toString(session.value(f)),true));
            else label(cell,f.label+": "+session.value(f)+" (read-only)",13,MUTED,false);
        }
        if(count%2!=0&&row!=null)row.addView(new View(this),new LinearLayout.LayoutParams(0,0,1));
    }
    private void renderPreservingEdits(String message){
        if(session==null){render(message);return;}
        String j=jersey.getText().toString(),n=name.getText().toString();
        String o=overall==null?null:overall.getText().toString();
        EnumMap<CareerEditor.Field,String> drafts=new EnumMap<>(CareerEditor.Field.class);
        for(CareerEditor.Field f:fields.keySet())drafts.put(f,fields.get(f).getText().toString());
        EnumMap<SlamAnimations.Kind,String> selected=new EnumMap<>(SlamAnimations.Kind.class);
        for(SlamAnimations.Kind k:choices.keySet()){
            int index=choices.get(k).getSelectedItemPosition();
            if(index>=0&&index<keys.get(k).size())selected.put(k,keys.get(k).get(index));
        }
        render(message);jersey.setText(j);name.setText(n);
        if(overall!=null&&o!=null)overall.setText(o);
        for(CareerEditor.Field f:drafts.keySet())if(fields.containsKey(f))fields.get(f).setText(drafts.get(f));
        for(SlamAnimations.Kind k:selected.keySet())if(choices.containsKey(k)){
            int index=keys.get(k).indexOf(selected.get(k));if(index>=0)choices.get(k).setSelection(index);
        }
    }
    private void mapPanel(LinearLayout p,SlamAnimations.Kind kind,int request,String title){
        button(p,"Choose "+title+" career INI",false,()->pickFile(request));
        SlamAnimations.MapFile map=maps.get(kind);if(map==null)return;
        label(p,map.count()+" entries loaded",13,MUTED,false);
        String target=session.animationKey(map);
        if(target==null){label(p,"No unique existing assignment for this player. The map can be copied unchanged.",13,MUTED,false);}
        else {
            label(p,"Current "+title+": "+session.animationValue(map,target),13,TEXT,false);
            List<String> list=session.animationChoices(map),ids=new ArrayList<>(),display=new ArrayList<>();
            ids.add(null);display.add("Keep current "+title+" assignment");
            for(String id:list)if(!id.equals(target)){ids.add(id);display.add(id+"  •  "+session.animationValue(map,id));}
            Spinner spinner=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,display);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);spinner.setBackground(surface(BG,BORDER));spinner.setPadding(dp(8),dp(6),dp(8),dp(6));add(p,spinner,8);choices.put(kind,spinner);keys.put(kind,ids);
        }
        button(p,"Remove "+title+" INI",false,()->{maps.remove(kind);renderPreservingEdits("INI removed from this editing session.");});
    }
    private void chooseGameFolder(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        startActivityForResult(i,PICK_GAME);
    }
    private DirectInstaller.CareerMaps detect(CareerEditor.Session current,Uri folder){
        try{return new DirectInstaller(getContentResolver()).findCareerMaps(folder,current.filename);}
        catch(Exception e){return new DirectInstaller.CareerMaps(new EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile>(SlamAnimations.Kind.class),"SLAM scan unavailable: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
    }
    private void scanCurrent(){
        if(busy||session==null||gameTree==null||!useSlam)return;
        final Uri folder=gameTree;final CareerEditor.Session current=session;
        setBusy(true);scanSummary="Scanning exact career INIs…";status.setText(scanSummary);
        worker.execute(()->{
            DirectInstaller.CareerMaps result=detect(current,folder);
            runOnUiThread(()->{if(closed)return;setBusy(false);
                for(Map.Entry<SlamAnimations.Kind,SlamAnimations.MapFile> e:result.maps.entrySet())if(!maps.containsKey(e.getKey()))maps.put(e.getKey(),e.getValue());
                scanSummary=result.summary;renderPreservingEdits(maps.isEmpty()?noMatchAdvice():"Matching animation INIs ready.");
            });
        });
    }
    private void importGameFolder(Uri uri,int flags){
        setBusy(true);status.setText("Checking game folder…");
        final Uri old=gameTree;
        worker.execute(()->{
            try{
                int mask=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                if(mask!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))throw new IOException("Android did not grant read/write access.");
                new DirectInstaller(getContentResolver()).validateGame(uri);
                getContentResolver().takePersistableUriPermission(uri,mask);
                runOnUiThread(()->{if(closed)return;
                    gameTree=uri;zipSlam=false;getSharedPreferences("install_folders",MODE_PRIVATE).edit().putString("game",uri.toString()).apply();
                    if(!uri.equals(old)){
                        maps.clear();choices.clear();keys.clear();scanSummary="New folder selected.";
                        String saves=getSharedPreferences("install_folders",MODE_PRIVATE).getString("saves",null);
                        if(old!=null&&!old.toString().equals(saves))try{getContentResolver().releasePersistableUriPermission(old,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
                    }
                    setBusy(false);renderPreservingEdits("Game folder saved. Looking for matching INIs.");scanCurrent();
                });
            }catch(Exception e){runOnUiThread(()->showError(e));}
        });
    }
    private void pickFile(int request){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,request);}
    private String displayName(Uri uri)throws IOException{
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return c.getString(0);}
        throw new IOException("Could not read the selected filename.");
    }
    private byte[] read(Uri uri,int limit)throws IOException{
        try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("File is unavailable.");byte[] b=new byte[65536];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>limit)throw new IOException("File exceeds the supported size.");out.write(b,0,n);}return out.toByteArray();
        }
    }
    private void showError(Exception e){setBusy(false);if(closed)return;String m=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();status.setText(m);new AlertDialog.Builder(this).setTitle("Unable to continue").setMessage(m).setPositiveButton("OK",null).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null){pending=null;return;}
        final Uri uri=data.getData();
        if(request==PICK_GAME){importGameFolder(uri,data.getFlags());return;}
        setBusy(true);status.setText("Checking file…");
        if(request==PICK_FOLDER){
            final CareerEditor.Output output=pending;pending=null;
            if(output==null){setBusy(false);return;}
            final Uri game=gameTree;
            worker.execute(()->{try{DirectInstaller.Result r=new DirectInstaller(getContentResolver()).exportEdit(uri,game,output);runOnUiThread(()->{setBusy(false);if(!closed){status.setText(r.filename+"\n"+r.summary);new AlertDialog.Builder(this).setTitle("Edited copy exported").setMessage(r.filename+"\n\n"+r.summary).setPositiveButton("OK",null).show();}});}catch(Exception e){runOnUiThread(()->showError(e));}});return;
        }
        final CareerEditor.Session current=session;
        final Uri selectedGame=gameTree;
        final boolean automatic=!slamPrefs.contains("enabled");
        final boolean scanOnImport=selectedGame!=null&&(useSlam||automatic);
        worker.execute(()->{try{
            String filename=displayName(uri);
            if(request==PICK_CMG){
                CareerEditor.Session loaded=CareerEditor.open(read(uri,CareerEngine.MAX_FILE_SIZE),filename);
                DirectInstaller.CareerMaps detected=scanOnImport?detect(loaded,selectedGame):null;
                runOnUiThread(()->{setBusy(false);if(!closed){
                    session=loaded;maps.clear();zipSlam=false;
                    if(detected!=null){maps.putAll(detected.maps);scanSummary=detected.summary;}
                    else scanSummary=selectedGame==null?"Choose a game folder to detect exact matching career INIs.":"SLAM auto-detection skipped while disabled.";
                    if(automatic){
                        useSlam=!maps.isEmpty()||new RememberedInputs(this).slam();
                        // Once a matching set is detected, remember SLAM as enabled.
                        // Later unmatched Save As names must never silently become vanilla.
                        if(!maps.isEmpty())slamPrefs.edit().putBoolean("enabled",true).apply();
                    }
                    render(maps.isEmpty()?"Career validated. Edit only a new copy.":"Career validated — SLAM INIs detected automatically.");
                }});
            }else{
                if(current==null)throw new IOException("Import a career first.");
                SlamAnimations.Kind kind=request==PICK_SIG?SlamAnimations.Kind.SIGNATURE:SlamAnimations.Kind.GOTO;
                SlamAnimations.MapFile loaded=current.importAnimation(read(uri,SlamAnimations.MAX_INI_SIZE),filename,kind);
                if(loaded.count()==0)throw new IOException("The selected career INI has no player assignments.");
                runOnUiThread(()->{setBusy(false);if(!closed){maps.put(kind,loaded);renderPreservingEdits("Matching "+kind.directory+" INI loaded.");}});
            }
        }catch(Exception e){runOnUiThread(()->showError(e));}});
    }
    private void preview(){
        try{
            final int j=Integer.parseInt(jersey.getText().toString().trim());
            final Integer o=overall==null?null:Integer.valueOf(overall.getText().toString().trim());
            final EnumMap<CareerEditor.Field,Integer> edits=new EnumMap<>(CareerEditor.Field.class);
            if(o!=null&&(o<25||o>99))throw new IllegalArgumentException("Overall must be 25–99.");
            for(CareerEditor.Field f:fields.keySet()){
                int v;
                try{v=Integer.parseInt(fields.get(f).getText().toString().trim());}
                catch(NumberFormatException invalid){throw new IllegalArgumentException("Enter a number for "+f.label+".");}
                if(v<f.min()||v>f.max())throw new IllegalArgumentException(f.label+" must be "+f.min()+"–"+f.max()+".");
                if(v!=session.value(f))edits.put(f,v);
            }
            String raw=name.getText().toString().trim();final String n=raw.toUpperCase(Locale.ROOT).endsWith(".CMG")?raw.substring(0,raw.length()-4)+".CMG":raw+".CMG";
            if(useSlam&&maps.isEmpty())throw new IllegalArgumentException(noMatchAdvice());
            final EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile> mapCopy=new EnumMap<>(SlamAnimations.Kind.class);
            if(useSlam)mapCopy.putAll(maps);
            final boolean directSlam=useSlam&&gameTree!=null&&!zipSlam;
            final EnumMap<SlamAnimations.Kind,String> donors=new EnumMap<>(SlamAnimations.Kind.class);
            StringBuilder change=new StringBuilder(session.player+" • "+session.team+"\nCyberface: unchanged ("+session.face+")\nJersey code: "+session.jersey+" → "+j+"\nNew career: "+n);
            if(o!=null&&o!=session.overall)change.append("\nOverall: ").append(session.overall).append(" → ").append(o).append(" (may recalculate)");
            for(CareerEditor.Field f:edits.keySet())change.append("\n").append(f.attribute?"":"Tendency: ").append(f.label).append(": ").append(session.value(f)).append(" → ").append(edits.get(f));
            change.append("\nSLAM: ").append(!useSlam?"off (vanilla)":directSlam?"install INIs + export CMG":"matching ZIP");
            if(useSlam&&mapCopy.size()<SlamAnimations.Kind.values().length)
                change.append("\nOnly ").append(mapCopy.size()).append(" of 2 matching INIs loaded; missing extension assignments will not be created.");
            for(SlamAnimations.Kind k:mapCopy.keySet()){
                Spinner picker=choices.get(k);String donor=picker==null?null:keys.get(k).get(picker.getSelectedItemPosition());if(donor!=null)donors.put(k,donor);
                change.append("\n").append(k.directory).append(donor==null?": unchanged copy":": copy assignment "+donor);
            }
            change.append("\n\nOriginal file stays untouched. Close NBA 2K14 before installing or transferring files.");
            final CareerEditor.Session current=session;
            new AlertDialog.Builder(this).setTitle("Confirm new edited copy").setMessage(change.toString()).setNegativeButton("Cancel",null).setPositiveButton(directSlam?"Install + export":"Export new copy",(d,w)->{
                setBusy(true);status.setText("Verifying edited copy…");worker.execute(()->{try{
                    CareerEditor.Output out=CareerEditor.export(current,n,j,o,edits,mapCopy,donors,directSlam);
                    runOnUiThread(()->{setBusy(false);if(!closed){pending=out;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);startActivityForResult(i,PICK_FOLDER);}});
                }catch(Exception e){runOnUiThread(()->showError(e));}});
            }).show();
        }catch(Exception e){showError(e);}
    }
}
