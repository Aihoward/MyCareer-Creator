package com.cpfilmz.careercreator;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Separate screen so editing cannot disturb the validated creator and batch workflows. */
public final class EditorActivity extends Activity {
    private static final int BG=0xff151219,PANEL=0xff231d27,TEXT=0xfff8eef2,MUTED=0xffc5b6bf,RED=0xffb92349,BORDER=0xff674453;
    private static final int PICK_CMG=1,PICK_SIG=2,PICK_GO=3,PICK_FOLDER=4;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile> maps=new EnumMap<>(SlamAnimations.Kind.class);
    private final EnumMap<SlamAnimations.Kind,Spinner> choices=new EnumMap<>(SlamAnimations.Kind.class);
    private final EnumMap<SlamAnimations.Kind,List<String>> keys=new EnumMap<>(SlamAnimations.Kind.class);
    private LinearLayout body;
    private TextView status;
    private EditText face,jersey,name;
    private CareerEditor.Session session;
    private CareerEditor.Output pending;
    private boolean busy,closed;
    @Override public void onCreate(Bundle state){super.onCreate(state);render("");}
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
        choices.clear();keys.clear();
        button(body,"‹ Back to Career Creator",false,()->finish());
        label(body,"CAREER EDITOR",24,TEXT,true);label(body,"v1.2 preview • Edit an existing career",14,MUTED,false);
        LinearLayout importPanel=panel();
        button(importPanel,session==null?"Choose existing MyCareer (.CMG)":"Choose a different career",true,()->pickFile(PICK_CMG));
        label(importPanel,"Your source file is never overwritten. Close the game before transferring an edited copy.",14,MUTED,false);
        if(session!=null){
            label(importPanel,session.player+"  •  "+session.team,20,TEXT,true);
            label(importPanel,session.filename+"\nPlayer slot "+session.slot+"  •  Stored progress "+session.progress,13,MUTED,false);
            LinearLayout edits=panel();label(edits,"Player customization",19,TEXT,true);
            face=input(edits,"Cyberface ID — png"+session.face+".iff",Integer.toString(session.face),true);
            jersey=input(edits,"Jersey number — "+session.jerseyLabel(),Integer.toString(session.jersey),true);
            label(edits,"A cyberface ID refers to an asset already installed in your game. Jersey numbers 0–99 are supported; leave special stored codes unchanged. These binary edits have passed offline checks, not gameplay verification.",13,MUTED,false);
            LinearLayout animation=panel();label(animation,"SLAM animations (optional)",19,TEXT,true);
            label(animation,"Import the exact career-specific INIs, not the roster INIs. Choose an existing assignment to copy; all other players retain their entries. Leave the original cyberface if exporting SLAM maps.",13,MUTED,false);
            mapPanel(animation,SlamAnimations.Kind.SIGNATURE,PICK_SIG,"SigExt");
            mapPanel(animation,SlamAnimations.Kind.GOTO,PICK_GO,"GotoShotExt");
            LinearLayout export=panel();label(export,"Save edited copy",19,TEXT,true);
            name=input(export,"New filename",session.suggestedName(),false);
            label(export,"CMG only without SLAM; a ZIP with matching CMG and INIs when maps are imported. Private Winlator Saves may require manual transfer. Keep your original. Use the one-time in-game Save As and matching INI helper if needed.",13,MUTED,false);
            button(export,"Preview changes & export",true,()->preview());
        }
        LinearLayout later=panel();label(later,"Not editable yet",17,TEXT,true);
        label(later,"Attributes / overall, skill points, tendencies, native animations, team and starting role. These fields stay locked until their save format is verified.",13,MUTED,false);
        status=label(body,message,14,TEXT,true);status.setTextIsSelectable(true);
    }
    private void renderPreservingEdits(String message){
        String f=face.getText().toString(),j=jersey.getText().toString(),n=name.getText().toString();
        EnumMap<SlamAnimations.Kind,String> selected=new EnumMap<>(SlamAnimations.Kind.class);
        for(SlamAnimations.Kind k:choices.keySet()){
            int index=choices.get(k).getSelectedItemPosition();
            if(index>=0&&index<keys.get(k).size())selected.put(k,keys.get(k).get(index));
        }
        render(message);face.setText(f);jersey.setText(j);name.setText(n);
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
    private void showError(Exception e){busy=false;if(closed)return;String m=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();status.setText(m);new AlertDialog.Builder(this).setTitle("Unable to continue").setMessage(m).setPositiveButton("OK",null).show();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null){pending=null;return;}
        final Uri uri=data.getData();busy=true;status.setText("Checking file…");
        if(request==PICK_FOLDER){
            final CareerEditor.Output output=pending;pending=null;
            if(output==null){busy=false;return;}
            worker.execute(()->{try{DirectInstaller.Result r=new DirectInstaller(getContentResolver()).exportEdit(uri,output);runOnUiThread(()->{busy=false;if(!closed){status.setText(r.filename+"\n"+r.summary);new AlertDialog.Builder(this).setTitle("Edited copy exported").setMessage(r.filename+"\n\n"+r.summary).setPositiveButton("OK",null).show();}});}catch(Exception e){runOnUiThread(()->showError(e));}});return;
        }
        final CareerEditor.Session current=session;
        worker.execute(()->{try{
            String filename=displayName(uri);
            if(request==PICK_CMG){
                CareerEditor.Session loaded=CareerEditor.open(read(uri,CareerEngine.MAX_FILE_SIZE),filename);
                runOnUiThread(()->{busy=false;if(!closed){session=loaded;maps.clear();render("Career validated. Edit only a new copy.");}});
            }else{
                if(current==null)throw new IOException("Import a career first.");
                SlamAnimations.Kind kind=request==PICK_SIG?SlamAnimations.Kind.SIGNATURE:SlamAnimations.Kind.GOTO;
                SlamAnimations.MapFile loaded=current.importAnimation(read(uri,SlamAnimations.MAX_INI_SIZE),filename,kind);
                runOnUiThread(()->{busy=false;if(!closed){maps.put(kind,loaded);renderPreservingEdits("Matching "+kind.directory+" INI loaded.");}});
            }
        }catch(Exception e){runOnUiThread(()->showError(e));}});
    }
    private void preview(){
        try{
            final int f=Integer.parseInt(face.getText().toString().trim()),j=Integer.parseInt(jersey.getText().toString().trim());
            String raw=name.getText().toString().trim();final String n=raw.toUpperCase(Locale.ROOT).endsWith(".CMG")?raw.substring(0,raw.length()-4)+".CMG":raw+".CMG";
            final EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile> mapCopy=new EnumMap<>(maps);
            final EnumMap<SlamAnimations.Kind,String> donors=new EnumMap<>(SlamAnimations.Kind.class);
            StringBuilder change=new StringBuilder(session.player+" • "+session.team+"\nCyberface: "+session.face+" → "+f+"\nJersey code: "+session.jersey+" → "+j+"\nNew career: "+n);
            for(SlamAnimations.Kind k:mapCopy.keySet()){
                Spinner picker=choices.get(k);String donor=picker==null?null:keys.get(k).get(picker.getSelectedItemPosition());if(donor!=null)donors.put(k,donor);
                change.append("\n").append(k.directory).append(donor==null?": unchanged copy":": copy assignment "+donor);
            }
            change.append("\n\nOriginal file stays untouched. Native persistence of editor changes is not confirmed.");
            final CareerEditor.Session current=session;
            new AlertDialog.Builder(this).setTitle("Confirm new edited copy").setMessage(change.toString()).setNegativeButton("Cancel",null).setPositiveButton("Export new copy",(d,w)->{
                busy=true;status.setText("Verifying edited copy…");worker.execute(()->{try{
                    CareerEditor.Output out=CareerEditor.export(current,n,f,j,mapCopy,donors);
                    runOnUiThread(()->{busy=false;if(!closed){pending=out;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);startActivityForResult(i,PICK_FOLDER);}});
                }catch(Exception e){runOnUiThread(()->showError(e));}});
            }).show();
        }catch(Exception e){showError(e);}
    }
}
