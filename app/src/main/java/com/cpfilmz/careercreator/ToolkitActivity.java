package com.cpfilmz.careercreator;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

/** Shared red/black toolkit with bounded input, SAF and background I/O. */
abstract class ToolkitActivity extends Activity {
    static final int BG=0xff151219,PANEL=0xff231d27,TEXT=0xfff8eef2,MUTED=0xffc5b6bf,RED=0xffb92349,BORDER=0xff674453;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    LinearLayout body; TextView status; boolean busy,closed; Uri gameTree;
    final DirectInstaller installer(){return new DirectInstaller(getContentResolver());}
    @Override public void onCreate(Bundle state){super.onCreate(state);String saved=getSharedPreferences("install_folders",MODE_PRIVATE).getString("game",null);if(saved!=null)for(UriPermission p:getContentResolver().getPersistedUriPermissions())if(saved.equals(p.getUri().toString())&&p.isReadPermission()&&p.isWritePermission())gameTree=p.getUri();}
    @Override protected void onDestroy(){closed=true;worker.shutdownNow();super.onDestroy();}
    @Override public void onBackPressed(){if(busy)Toast.makeText(this,"Wait for the current operation to finish.",Toast.LENGTH_SHORT).show();else super.onBackPressed();}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));d.setStroke(dp(1),BORDER);return d;}
    void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,-2);l.bottomMargin=dp(gap);p.addView(v,l);}
    TextView label(LinearLayout p,String msg,int size,boolean bold){TextView t=new TextView(this);t.setText(msg);t.setTextSize(size);t.setTextColor(bold?TEXT:MUTED);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);add(p,t,8);return t;}
    LinearLayout panel(){LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(14),dp(14),dp(14),dp(14));p.setBackground(bg(PANEL));add(body,p,12);return p;}
    Button button(LinearLayout p,String title,boolean primary,Runnable action){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setMinHeight(dp(48));b.setTextColor(TEXT);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(bg(primary?RED:PANEL));b.setOnClickListener(v->{if(!busy)action.run();else Toast.makeText(this,"Please wait…",Toast.LENGTH_SHORT).show();});add(p,b,8);return b;}
    void page(String title,String msg){ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(16),dp(14),dp(16),dp(24));scroll.addView(body);setContentView(scroll);button(body,"‹ Back to Career Creator",false,()->finish());label(body,title,24,true);status=label(body,msg,14,false);status.setTextIsSelectable(true);}
    void pick(int code,boolean tree,boolean write){Intent i=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);if(!tree){i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");}i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|(write?Intent.FLAG_GRANT_WRITE_URI_PERMISSION:0));try{startActivityForResult(i,code);}catch(Exception e){status.setText("Android document picker unavailable: "+e.getMessage());}}
    void rememberGame(Uri uri,Intent data){gameTree=uri;try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));getSharedPreferences("install_folders",MODE_PRIVATE).edit().putString("game",uri.toString()).apply();}catch(Exception ignored){}}
    String display(Uri uri)throws IOException{try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);}throw new IOException("Cannot read selected filename.");}
    byte[] read(Uri uri,int max)throws IOException{try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("File unavailable.");byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){if(n>max-out.size())throw new IOException("File exceeds the supported size limit.");out.write(b,0,n);}return out.toByteArray();}}
    interface Job<T>{T run()throws Exception;}
    interface Completion<T>{void done(T result);}
    <T> void work(String message,Job<T> job,Completion<T> complete){if(busy)return;busy=true;getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);status.setText(message);worker.submit(()->{try{T result=job.run();runOnUiThread(()->{if(!closed){busy=false;getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);complete.done(result); }});}catch(Exception e){runOnUiThread(()->{if(!closed){busy=false;getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);status.setText("Unable to complete: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}});}});}
}
