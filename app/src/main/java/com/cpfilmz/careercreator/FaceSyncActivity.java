package com.cpfilmz.careercreator;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.view.View;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** One target roster and one face pack. Exact ID-only candidates require explicit approval. */
public final class FaceSyncActivity extends ToolkitActivity {
    private List<FaceSync.Player> target;
    private String targetName="Not selected",packName="Not selected",gameName="Remembered game folder";
    private Uri pack;
    private boolean zip,all=false,sameIds=false,previewMatches=false;
    private DirectInstaller.FaceScan scan;
    private String lastInstallLog;
    private final Map<Integer,String> manual=new HashMap<>();
    @Override public void onCreate(Bundle b){
        super.onCreate(b);render("Find and install missing cyberfaces. Close the game first.");
        Uri remembered=new RememberedInputs(this).get(RememberedInputs.ROSTER);if(remembered!=null)loadRoster(remembered);
    }
    private AutoFaceSync.Plan plan(){return AutoFaceSync.plan(target,scan.catalog,scan.installed,all,manual);}
    private void invalidateScan(){scan=null;manual.clear();sameIds=false;previewMatches=false;}
    private void progress(String message){runOnUiThread(()->{if(!closed&&busy)status.setText(message);});}
    private void render(String message){
        page("FACESCAN AUTO SYNC",message);
        LinearLayout setup=panel();label(setup,"1. Select your sources",19,true);
        button(setup,"Choose roster (.ROS)",false,()->pick(1,false,false));label(setup,targetName,14,false);
        if(target!=null){
            button(setup,"Find player by name",true,()->lookupPlayer());
            label(setup,"Check any named player in your roster, their actual roster team, face ID and whether the file exists. No ZIP scan needed.",13,false);
        }
        if(lastInstallLog!=null)button(setup,"View last installation details",false,()->new AlertDialog.Builder(this).setTitle("Installation details").setMessage(lastInstallLog).setPositiveButton("Close",null).show());
        button(setup,"Inspect a single cyberface (.IFF)",true,()->pick(6,false,false));
        label(setup,"Open the real 3D head or its textures, recognize the player, then match by roster name. No donor roster or archive scan required for an individual IFF.",13,false);
        button(setup,"Choose face pack (.ZIP)",true,()->pick(2,false,false));
        button(setup,"Or choose extracted faces folder",false,()->pick(3,true,false));label(setup,packName,14,false);
        button(setup,"Choose NBA 2K14 game folder",false,()->pick(4,true,true));label(setup,gameTree==null?"Not selected":gameName,14,false);
        label(setup,"No second roster needed. The app compares names, previews and ID patterns inside the pack and remaps matching players to your roster. ZIP files are read directly, without extracting the entire archive.",14,false);
        Switch others=new Switch(this);others.setText("Active NBA players only");others.setTextColor(TEXT);others.setChecked(!all);add(setup,others,10);others.setOnCheckedChangeListener((v,on)->{if(busy){v.setChecked(!all);return;}all=!on;manual.clear();sameIds=false;previewMatches=false;render(on?"Active roster players only.":"All named slots included, including unassigned players.");});
        label(setup,"Only players assigned to exactly one current NBA team in your selected roster are installed by default. Turn off to include free agents, prospects and historic players.",13,false);
        button(setup,"Scan for missing faces",true,()->scan());
        if(scan!=null){
            AutoFaceSync.Plan p=plan();List<AutoFaceSync.Match> selected=p.selected(sameIds,previewMatches);
            LinearLayout report=panel();label(report,"2. Review matches",19,true);label(report,all?"Scope: all named roster slots":"Scope: active NBA players only",14,true);label(report,p.summary(),16,true);label(report,scan.catalog.summary(),14,false);
            label(report,scan.available<0?"Free space unavailable from Android. Check your storage before installing.":String.format(Locale.ROOT,"Free storage: %.2f GiB (512 MiB reserve)",scan.available/1073741824.0),14,false);
            button(report,"Browse pack player IDs",true,()->browsePack());
            label(report,"Search the complete pack by player name or source/target ID. Unidentified IDs stay visible. Select a supported match to install only that face.",13,false);
            button(report,"Export scan report (.txt)",false,()->exportReport());
            label(report,"Read-only report: filenames, IDs, skipped files, missing players and ZIP directory check. Save it in Downloads to share for troubleshooting.",13,false);
            boolean incomplete=scan.central!=null&&scan.central.differences(scan.catalog)>0;
            if(incomplete)label(report,"ZIP directory and scanned files differ. Export the report; installation is blocked for this scan.",14,true);
            else if(scan.central!=null&&!scan.central.complete)label(report,"ZIP directory check unavailable. The report includes the reason and all streamed entries.",13,false);
            if(p.preview>0){
                label(report,p.preview+" cross-roster matches found automatically",18,true);
                label(report,"The app found matching player names in preview folders and consistent ID relationships. SD PC faces are preferred. These are inferred matches, not visual identification.",14,false);
                button(report,"Review automatic ID conversions ("+p.preview+")",false,()->reviewPreview(p));
                Switch use=new Switch(this);use.setText("Include all "+p.preview+" inferred matches");use.setTextColor(TEXT);use.setChecked(previewMatches);add(report,use,8);
                use.setOnCheckedChangeListener((v,on)->{if(busy){v.setChecked(previewMatches);return;}previewMatches=on;render(on?"Automatic ID conversions selected. Review before installing.":"Inferred conversions excluded.");});
            }
            if(p.idOnly>0){
                Switch same=new Switch(this);same.setText("Include same-ID candidates ("+p.idOnly+")");same.setTextColor(TEXT);same.setChecked(sameIds);add(report,same,6);
                label(report,"Only turn this on if the pack uses your roster's numbering. Matching numbers alone do not prove a player's identity.",13,false);
                same.setOnCheckedChangeListener((v,on)->{
                    if(busy){v.setChecked(sameIds);return;}
                    if(!on){sameIds=false;render("Same-ID candidates excluded.");return;}
                    new AlertDialog.Builder(this).setTitle("Same ID, not verified name").setMessage("Enable only if the numbered faces in this pack use your roster's ID scheme. Otherwise use named/map matches or manually link known files.").setNegativeButton("Cancel",(d,w)->{sameIds=false;render("Same-ID candidates excluded.");}).setOnCancelListener(d->{sameIds=false;render("Same-ID candidates excluded.");}).setPositiveButton("Include",(d,w)->{sameIds=true;render("Same-ID candidates included. Review before installing.");}).show();
                });
            }
            if(!p.matches.isEmpty())button(report,"Review all "+p.matches.size()+" matches",false,()->review(p));
            if(!p.unresolved.isEmpty())button(report,"View "+p.unresolved.size()+" unresolved players",false,()->showUnresolved(p));
            if(!p.suggestions.isEmpty())button(report,"Advanced: "+p.suggestions.size()+" unverified team-only hints",false,()->reviewSuggestions(p));
            if(!p.eligible.isEmpty()&&!scan.catalog.assets.isEmpty())button(report,"Manually match a known face file",false,()->manualMatch(p));
            if(!manual.isEmpty())button(report,"Clear manual matches",false,()->{manual.clear();render("Manual assignments cleared.");});
            if(!selected.isEmpty()&&!incomplete){
                label(report,String.format(Locale.ROOT,"%d selected • %.1f MiB to install",selected.size(),AutoFaceSync.bytes(selected)/1048576.0),14,true);
                button(report,"Install "+selected.size()+" missing faces",true,()->confirm(selected));
            }else label(report,"No files ready to install. Review candidates or select a known missing player's file.",14,false);
        }
        label(body,"Missing means the expected face filename is absent. Cross-roster matches use names/maps or strongly supported named-preview ID patterns. Anonymous numbers alone do not identify people. Existing faces are never replaced. RAR/7z must be extracted or repacked as ZIP.",13,false);
    }
    private void exportReport(){
        if(scan==null)return;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE,"FaceScan_Report_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date())+".txt");
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{startActivityForResult(i,5);}catch(Exception e){status.setText("Report picker unavailable: "+e.getMessage());}
    }
    private void saveReport(Uri uri){
        if(scan==null||target==null){status.setText("Scan again before exporting a report.");return;}
        final DirectInstaller.FaceScan snapshot=scan;final AutoFaceSync.Plan p=plan();
        final List<FaceSync.Player> roster=new ArrayList<>(target);final String rn=targetName,pn=packName;final boolean isZip=zip,scope=all,ids=sameIds,preview=previewMatches;
        work("Exporting text report…",()->{
            String name=display(uri);if(!name.toLowerCase(Locale.ROOT).endsWith(".txt"))throw new IOException("Choose a .txt report filename.");
            try(OutputStream raw=getContentResolver().openOutputStream(uri,"wt")){
                if(raw==null)throw new IOException("Cannot open report destination.");
                try(Writer w=new BufferedWriter(new OutputStreamWriter(raw,StandardCharsets.UTF_8))){
                    FaceScanReport.write(w,rn,pn,isZip,snapshot.catalog,snapshot.central,roster,snapshot.installed,p,scope,ids,preview,snapshot.available);
                }
            }
            return name;
        },name->{render("Report saved: "+name+". Upload this TXT for troubleshooting. No game files changed.");status.setText("Report saved: "+name+". Upload this TXT for troubleshooting. No game files changed.");});
    }
    private void reviewPreview(AutoFaceSync.Plan p){
        StringBuilder s=new StringBuilder("The app has paired these files using named previews and a supported numbering relationship. No manual ID entry is needed. These are inferred, not individually verified.\n\n");
        for(AutoFaceSync.Match m:p.matches)if(m.kind==AutoFaceSync.Kind.PREVIEW_PATTERN)s.append(m.player.name).append(" — Your roster: ").append(rosterTeam(m.player)).append("\nPack ID: png").append(m.source.id).append(".iff → ").append(m.filename()).append(m.source.sd()?" (SD)":"").append("\n").append(m.source.path).append("\n").append(m.evidence()).append("\n\n");
        new AlertDialog.Builder(this).setTitle("Automatic ID conversions").setMessage(s.toString()).setNegativeButton("Close",null).setPositiveButton("Include all",(d,w)->{previewMatches=true;render("Automatic conversions selected. Review before installing.");}).show();
    }
    private void review(AutoFaceSync.Plan p){
        StringBuilder s=new StringBuilder();for(AutoFaceSync.Match m:p.matches)s.append(m.player.name).append(" — Your roster: ").append(rosterTeam(m.player)).append("\n").append(m.evidence()).append("\nPack path: ").append(m.source.path).append(" → ").append(m.filename()).append("\n\n");
        new AlertDialog.Builder(this).setTitle("Planned file copies").setMessage(s.toString()).setPositiveButton("Close",null).show();
    }
    private void showUnresolved(AutoFaceSync.Plan p){
        StringBuilder s=new StringBuilder("No unique usable file was identified for these players. They are not installed automatically.\n\n");
        for(FaceSync.Player player:p.unresolved)s.append(player.name).append(" — ").append(rosterTeam(player)).append(" • png").append(player.face).append(".iff\n");
        new AlertDialog.Builder(this).setTitle("Unresolved missing faces").setMessage(s.toString()).setPositiveButton("Close",null).show();
    }
    private void browsePack(){
        if(scan==null||target==null){status.setText("Scan a face pack first.");return;}
        DirectInstaller.FaceScan snapshot=scan;
        work("Indexing pack names and source IDs — no ZIP rescan…",()->{
            AutoFaceSync.Plan p=AutoFaceSync.plan(target,snapshot.catalog,snapshot.installed,all,manual);
            return FacePackIndex.build(snapshot.catalog,target,snapshot.installed,p,all);
        },index->showPackIndex(index,snapshot));
    }
    private void showPackIndex(FacePackIndex.Result index,DirectInstaller.FaceScan snapshot){
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(8),dp(16),dp(8));
        TextView summary=new TextView(this);summary.setText(index.summary());content.addView(summary);
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Player name or face ID");content.addView(search);
        TextView count=new TextView(this);count.setPadding(0,dp(6),0,dp(6));content.addView(count);
        ListView list=new ListView(this);content.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(320)));
        List<FacePackIndex.Row> filtered=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
        Runnable refresh=()->{
            String query=FaceSync.key(search.getText().toString()),num=FacePackIndex.numberQuery(search.getText().toString());
            filtered.clear();adapter.setNotifyOnChange(false);adapter.clear();
            for(FacePackIndex.Row r:index.rows)if(r.matches(query,num)){filtered.add(r);adapter.add(r.title());}
            adapter.notifyDataSetChanged();count.setText(filtered.isEmpty()?"No named/ID match in the indexed pack. Anonymous files may still exist.":filtered.size()+" pack index results • tap for IDs and evidence");
        };
        refresh.run();search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Browse pack player IDs").setView(content).setNegativeButton("Close",null).create();
        list.setOnItemClickListener((a,v,pos,id)->{
            FacePackIndex.Row row=filtered.get(pos);
            AlertDialog.Builder detail=new AlertDialog.Builder(this).setTitle(row.nameLabel).setMessage(row.detail(snapshot.installed,all)).setNegativeButton("Back to search",null);
            if(scan==snapshot&&row.installable.size()==1&&(snapshot.central==null||snapshot.central.differences(snapshot.catalog)<=0)){
                AutoFaceSync.Match m=row.installable.get(0);
                detail.setPositiveButton("Install this face",(d,w)->{dialog.dismiss();confirm(Collections.singletonList(m));});
            }
            List<FacePack.Asset> viewable=new ArrayList<>();for(FacePack.Asset asset:snapshot.catalog.assets)if(row.files.contains(asset.path))viewable.add(asset);
            if(scan==snapshot&&!viewable.isEmpty())detail.setNeutralButton("Inspect 3D face",(d,w)->{dialog.dismiss();selectPreview(snapshot,viewable);});
            detail.show();
        });
        dialog.show();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    private static final class Preview {
        final String name;final byte[] bytes;final IffFaceDecoder.Face face;final DirectInstaller.FaceScan snapshot;final FacePack.Asset asset;
        Preview(String name,byte[] bytes,DirectInstaller.FaceScan snapshot,FacePack.Asset asset)throws IOException{
            this.name=name;this.bytes=bytes;this.snapshot=snapshot;this.asset=asset;face=IffFaceDecoder.read(bytes);
        }
    }
    private void selectPreview(DirectInstaller.FaceScan snapshot,List<FacePack.Asset> assets){
        assets.sort(Comparator.comparing((FacePack.Asset a)->!a.sd()).thenComparing(a->a.path));
        if(assets.size()==1){inspectPackFace(snapshot,assets.get(0));return;}
        List<String> paths=new ArrayList<>();for(FacePack.Asset a:assets)paths.add((a.sd()?"SD • ":"")+a.path);
        choose("Choose an exact face file",paths,i->inspectPackFace(snapshot,assets.get(i)));
    }
    private void inspectPackFace(DirectInstaller.FaceScan snapshot,FacePack.Asset asset){
        work("Reading selected IFF from pack. Large ZIPs may take time…",()->{
            byte[] bytes=installer().inspectFace(snapshot,asset,this::progress);
            return new Preview(asset.basename(),bytes,snapshot,asset);
        },this::showPreview);
    }
    private void inspectStandalone(Uri uri){
        work("Decoding the original IFF geometry and textures…",()->{
            String name=display(uri);if(!FacePack.face(name))throw new IOException("Choose an .IFF cyberface file.");
            byte[] data=read(uri,(int)FaceSync.MAX_FACE_BYTES);
            return new Preview(name,data,null,new FacePack.Asset(name,data.length,FacePack.digest().digest(data)));
        },this::showPreview);
    }
    private Bitmap textureBitmap(IffFaceDecoder.Texture t){return Bitmap.createBitmap(t.pixels(),t.previewWidth(),t.previewHeight(),Bitmap.Config.ARGB_8888);}
    private void showPreview(Preview preview){
        status.setText("IFF decoded. Recognition is manual; the filename is not proof of identity.");
        IffFaceDecoder.Face face=preview.face;
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(12),dp(6),dp(12),dp(6));
        TextView info=new TextView(this);info.setText(face.mesh==null?"Texture-only: this IFF geometry variant is not supported.":"Original IFF: "+face.mesh.vertexCount()+" vertices, "+face.mesh.triangleCount()+" triangles. Drag to rotate; pinch to zoom.");content.addView(info);
        FrameLayout display=new FrameLayout(this);int screenDp=(int)(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density);content.addView(display,new LinearLayout.LayoutParams(-1,dp(Math.max(120,Math.min(290,screenDp-240)))));
        ImageView flat=new ImageView(this);flat.setScaleType(ImageView.ScaleType.FIT_CENTER);flat.setBackgroundColor(0xff14151a);
        FaceMeshView mesh=face.mesh==null?null:new FaceMeshView(this,face);
        if(mesh!=null)display.addView(mesh,new FrameLayout.LayoutParams(-1,-1));
        display.addView(flat,new FrameLayout.LayoutParams(-1,-1));flat.setVisibility(mesh==null?View.VISIBLE:View.GONE);
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(0);content.addView(controls);
        Spinner mode=new Spinner(this);List<String> modes=new ArrayList<>();if(mesh!=null){if(face.materialPreview())modes.add("3D color preview");if(!face.materialPreview()&&face.preferredColor>=0)modes.add("3D + texture (experimental)");modes.add("3D geometry");if(!face.textures.isEmpty()&&(face.materialPreview()||face.preferredColor<0))modes.add("3D + texture (experimental)");}if(!face.textures.isEmpty())modes.add("Flat texture");
        mode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,modes));controls.addView(mode,new LinearLayout.LayoutParams(0,-2,1));
        if(mesh!=null){Button reset=new Button(this);reset.setText("Reset view");reset.setAllCaps(false);reset.setOnClickListener(v->mesh.reset());controls.addView(reset);}
        Spinner textures=new Spinner(this);List<String> labels=new ArrayList<>();for(int i=0;i<face.textures.size();i++)labels.add("Texture "+(i+1)+" · "+face.textures.get(i).label()+(i==face.preferredColor?" • suggested color":""));
        textures.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));content.addView(textures);
        if(!labels.isEmpty())textures.setSelection(face.preferredColor>=0?face.preferredColor:0);else textures.setVisibility(View.GONE);
        TextView hint=new TextView(this);hint.setText(face.materialPreview()?"Color preview uses separate original skin and hair layers. Eye and mouth shading are approximations; only match a player you recognize.":face.mesh==null?"This IFF has readable textures, but its 3D geometry layout is not supported yet.":"This IFF does not have a recognized multi-material layout. Suggested color avoids most green/blue normal maps; single-layer rendering may still look wrong.");content.addView(hint);
        final int[] last={-1};final Bitmap[] bitmap={null};
        Runnable update=()->{
            String selected=(String)mode.getSelectedItem();if(selected==null)return;
            boolean isFlat=selected.equals("Flat texture"),isTextured=selected.startsWith("3D +"),isMaterial=selected.equals("3D color preview");
            textures.setVisibility((isFlat||isTextured)&&!face.textures.isEmpty()?View.VISIBLE:View.GONE);
            int t=textures.getSelectedItemPosition();
            if((isFlat||isTextured)&&t>=0&&t<face.textures.size()){
                if(last[0]!=t){bitmap[0]=textureBitmap(face.textures.get(t));last[0]=t;}
                if(isFlat)flat.setImageBitmap(bitmap[0]);
            }
            flat.setVisibility(isFlat?View.VISIBLE:View.GONE);
            if(mesh!=null){mesh.setVisibility(isFlat?View.INVISIBLE:View.VISIBLE);if(isMaterial)mesh.useMaterials();else mesh.changeTexture(isTextured?bitmap[0]:null);}
        };
        AdapterView.OnItemSelectedListener listener=new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){update.run();}public void onNothingSelected(AdapterView<?> p){}};
        mode.setOnItemSelectedListener(listener);textures.setOnItemSelectedListener(listener);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(preview.name+" • Cyberface inspector").setView(content).setNegativeButton("Close",null);
        if(target!=null&&gameTree!=null)builder.setPositiveButton("Match player by name",(d,w)->matchInspected(preview));
        else hint.append("\nChoose your roster and game folder before installing.");
        AlertDialog dialog=builder.create();dialog.setOnDismissListener(d->{if(mesh!=null)mesh.onPause();});dialog.show();update.run();
    }
    private void matchInspected(Preview preview){
        if(target==null||gameTree==null)return;
        if(preview.snapshot!=null&&(scan!=preview.snapshot||(scan.central!=null&&scan.central.differences(scan.catalog)>0))){status.setText("Pack scan changed or incomplete. Scan again before installing.");return;}
        final Uri destination=gameTree;final List<FaceSync.Player> roster=target;final boolean scope=all;
        work("Checking missing faces by roster name…",()->installer().inspectFaceIds(destination),installed->{
            FacePack.Catalog catalog=preview.snapshot==null?new FacePack.Catalog():preview.snapshot.catalog;
            if(preview.snapshot==null)catalog.assets.add(preview.asset);
            AutoFaceSync.Plan eligible=AutoFaceSync.plan(roster,catalog,installed,scope,Collections.emptyMap());
            List<String> names=new ArrayList<>();for(FaceSync.Player p:eligible.eligible)names.add(p.name+" — "+rosterTeam(p)+" • png"+p.face+".iff");
            if(names.isEmpty()){status.setText("No unambiguous missing players in this roster scope.");return;}
            choose("Identify the missing player by name",names,i->{
                FaceSync.Player player=eligible.eligible.get(i);
                AutoFaceSync.Match chosen=new AutoFaceSync.Match(player,preview.asset,AutoFaceSync.Kind.MANUAL);
                if(preview.snapshot!=null){
                    Map<Integer,String> proposed=new HashMap<>(manual);proposed.put(player.face,preview.asset.path);
                    AutoFaceSync.Plan validation=AutoFaceSync.plan(roster,catalog,installed,scope,proposed);
                    boolean valid=false;for(AutoFaceSync.Match m:validation.matches)if(m.kind==AutoFaceSync.Kind.MANUAL&&m.player.face==player.face&&m.source==preview.asset)valid=true;
                    if(!valid){status.setText("This file conflicts with an explicit pack identity or another manual link. Nothing installed.");return;}
                }
                new AlertDialog.Builder(this).setTitle("Confirm identified player").setMessage(preview.name+" → "+player.name+" ("+rosterTeam(player)+")\nInstall as "+chosen.filename()+"? Confirm only if you recognize this player. Close NBA 2K14 first. Existing faces and the roster will remain unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Install this face",(d,w)->work("Installing exactly the face you inspected…",()->{
                    DirectInstaller direct=installer();String report=direct.installInspectedFace(destination,chosen,preview.bytes);
                    DirectInstaller.FaceScan refreshed=null;if(preview.snapshot!=null)try{refreshed=direct.refreshFaces(preview.snapshot);}catch(IOException ignored){}
                    return new AbstractMap.SimpleImmutableEntry<>(report,refreshed);
                },result->{
                    lastInstallLog=result.getKey();invalidateScan();scan=result.getValue();render(lastInstallLog);
                })).show();
            });
        });
    }
    private String rosterTeam(FaceSync.Player p){return p.team.isEmpty()?"No current NBA team":p.team;}
    private void lookupPlayer(){
        if(target==null){status.setText("Choose a roster first.");return;}
        if(gameTree==null){showPlayerLookup(null,null);return;}
        final Uri game=gameTree;final DirectInstaller.FaceScan snapshot=scan;
        work("Checking existing face filenames — no archive scan…",()->installer().inspectFaceIds(game),ids->{
            AutoFaceSync.Plan p=snapshot==null?null:AutoFaceSync.plan(target,snapshot.catalog,ids,all,manual);
            status.setText("Game folder checked. Search by player name.");
            showPlayerLookup(ids,p);
        });
    }
    private void showPlayerLookup(Set<Integer> installed,AutoFaceSync.Plan p){
        List<FacePlayerLookup.Row> rows=FacePlayerLookup.rows(target,installed,p,all);
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(8),dp(16),dp(8));
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Enter player name");content.addView(search);
        TextView count=new TextView(this);count.setPadding(0,dp(6),0,dp(6));content.addView(count);
        ListView list=new ListView(this);content.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(330)));
        List<FacePlayerLookup.Row> filtered=new ArrayList<>();
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
        Runnable refresh=()->{
            filtered.clear();adapter.setNotifyOnChange(false);adapter.clear();
            String query=FaceSync.key(search.getText().toString());
            for(FacePlayerLookup.Row r:rows)if(query.isEmpty()||r.searchKey.contains(query)){filtered.add(r);adapter.add(r.title());}
            adapter.notifyDataSetChanged();count.setText(filtered.isEmpty()?"No matching player in the selected roster":filtered.size()+" named roster entries • tap to inspect");
        };
        refresh.run();search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Find player by name").setView(content).setNegativeButton("Close",null).create();
        list.setOnItemClickListener((a,v,pos,id)->{
            FacePlayerLookup.Row row=filtered.get(pos);
            AlertDialog.Builder detail=new AlertDialog.Builder(this).setTitle(row.player.name).setMessage(row.details()).setNegativeButton("Back to search",null);
            if(scan!=null&&row.match!=null&&row.match.kind!=AutoFaceSync.Kind.ID_ONLY&&(scan.central==null||scan.central.differences(scan.catalog)<=0))
                detail.setPositiveButton("Install this face",(d,w)->{dialog.dismiss();confirm(Collections.singletonList(row.match));});
            detail.show();
        });
        dialog.show();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    interface Chosen{void select(int i);}
    /** Searchable, lazy list views avoid thousands of rendered rows on handhelds. */
    private void choose(String title,List<String> options,Chosen chosen){
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(16),dp(6),dp(16),dp(8));
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Search name, ID or path");content.addView(search);
        ListView list=new ListView(this);content.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(320)));
        List<Integer> indices=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
        Runnable refresh=()->{String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);indices.clear();adapter.setNotifyOnChange(false);adapter.clear();for(int i=0;i<options.size();i++)if(options.get(i).toLowerCase(Locale.ROOT).contains(q)){indices.add(i);adapter.add(options.get(i));}adapter.notifyDataSetChanged();};
        refresh.run();search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(content).setNegativeButton("Cancel",null).create();
        list.setOnItemClickListener((a,v,pos,id)->{int selected=indices.get(pos);dialog.dismiss();chosen.select(selected);});dialog.show();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    private void reviewSuggestions(AutoFaceSync.Plan p){
        List<FaceSync.Player> players=new ArrayList<>();List<String> labels=new ArrayList<>();
        for(FaceSync.Player player:p.unresolved){AutoFaceSync.Suggestion h=p.suggestions.get(player.face);if(h!=null){players.add(player);labels.add(player.name+" → "+h.source.path+"\n"+h.explanation());}}
        choose("Possible matches — confirm only if known",labels,i->{FaceSync.Player player=players.get(i);AutoFaceSync.Suggestion h=p.suggestions.get(player.face);confirmManual(player,h.source,h.explanation()+"\n\n");});
    }
    private void confirmManual(FaceSync.Player player,FacePack.Asset a,String context){
        new AlertDialog.Builder(this).setTitle("Confirm player identity").setMessage(context+"You've identified "+a.path+" as "+player.name+"? It will be copied as png"+player.face+".iff. Only confirm if you know it is the correct face.").setNegativeButton("Cancel",null).setPositiveButton("Confirm",(d,w)->{
            String old=manual.put(player.face,a.path);AutoFaceSync.Plan proposed=plan();boolean valid=false;
            for(AutoFaceSync.Match m:proposed.matches)if(m.player.face==player.face&&m.kind==AutoFaceSync.Kind.MANUAL&&m.source==a)valid=true;
            if(!valid){if(old==null)manual.remove(player.face);else manual.put(player.face,old);render("Manual match rejected: conflicting pack identity or file already assigned.");}else render("Manual match added for "+player.name+".");
        }).show();
    }
    private void manualMatch(AutoFaceSync.Plan p){
        List<String> players=new ArrayList<>();for(FaceSync.Player player:p.eligible)players.add(player.name+" • png"+player.face+".iff");
        choose("Select missing player",players,i->{
            FaceSync.Player player=p.eligible.get(i);List<FacePack.Asset> assets=new ArrayList<>();List<String> paths=new ArrayList<>();
            for(FacePack.Asset a:scan.catalog.assets)if(a.id>0||FacePack.pathNames(a,Collections.singleton(FaceSync.key(player.name))).contains(FaceSync.key(player.name))){assets.add(a);paths.add(a.path);}
            if(paths.isEmpty()){status.setText("No usable face candidates for this player.");return;}
            choose("Select known file for "+player.name,paths,j->confirmManual(player,assets.get(j),""));
        });
    }
    private void loadRoster(Uri uri){
        lastInstallLog=null;invalidateScan();render("Selecting roster…");work("Reading roster…",()->{
            String name=display(uri);if(!name.toLowerCase(Locale.ROOT).endsWith(".ros"))throw new IllegalArgumentException("Select a .ROS roster.");
            return new AbstractMap.SimpleImmutableEntry<>(name,FaceSync.roster(CareerEngine.parse(read(uri,CareerEngine.MAX_FILE_SIZE),false)));
        },result->{target=result.getValue();targetName=result.getKey();render("Roster verified.");});
    }
    private void scan(){
        if(target==null||gameTree==null||pack==null){status.setText("Choose your roster, a face pack and the game folder first.");return;}
        invalidateScan();render("Preparing scan…");
        work(zip?"Scanning ZIP — large packs may take a few minutes.":"Scanning face folder…",()->installer().scanFaces(gameTree,pack,zip,this::progress),result->{scan=result;render("Scan complete. Review matches before installing.");});
    }
    private void confirm(List<AutoFaceSync.Match> selected){
        DirectInstaller.FaceScan source=scan;if(source==null)return;
        try{FaceSync.requireSpace(AutoFaceSync.bytes(selected),source.available);}catch(Exception e){status.setText(e.getMessage());return;}
        int ids=0,pv=0;for(AutoFaceSync.Match m:selected){if(m.kind==AutoFaceSync.Kind.ID_ONLY)ids++;if(m.kind==AutoFaceSync.Kind.PREVIEW_PATTERN)pv++;}
        new AlertDialog.Builder(this).setTitle("Install missing cyberfaces?").setMessage(selected.size()+" faces, "+String.format(Locale.ROOT,"%.1f MiB",AutoFaceSync.bytes(selected)/1048576.0)+". "+(ids>0?ids+" based on matching numeric IDs, not verified names. ":"")+(pv>0?pv+" inferred from named previews and ID patterns (not visually verified). Confirm only if you accept these matches. ":"")+"Close NBA 2K14 first. "+(source.available<0?"Free space could not be checked. ":"")+"No existing files will be overwritten.").setNegativeButton("Cancel",null).setPositiveButton("Install",(d,w)->work("Copying selected faces. Keep the app open…",()->{
            DirectInstaller direct=installer();String report=direct.installFaces(source,selected,this::progress);
            DirectInstaller.FaceScan refreshed=null;try{refreshed=direct.refreshFaces(source);}catch(IOException ignored){}
            return new AbstractMap.SimpleImmutableEntry<>(report,refreshed);
        },result->{lastInstallLog=result.getKey();invalidateScan();scan=result.getValue();render(lastInstallLog.split("\n",2)[0]+" Check any player by name above.");})).show();
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();if(code==5){saveReport(u);return;}if(code==6){inspectStandalone(u);return;}invalidateScan();
        if(code==1)loadRoster(u);
        else if(code==2){
            render("Checking ZIP…");work("Checking ZIP filename…",()->{String name=display(u);if(!name.toLowerCase(Locale.ROOT).endsWith(".zip"))throw new IllegalArgumentException("Choose a ZIP file; RAR/7z need extraction or repacking.");return name;},name->{pack=u;zip=true;packName=name;render("ZIP selected.");});
        }else if(code==3){pack=u;zip=false;packName=android.provider.DocumentsContract.getTreeDocumentId(u);render("Extracted pack folder selected.");}
        else if(code==4){lastInstallLog=null;render("Checking game folder…");work("Checking game folder…",()->installer().validateGame(u),s->{rememberGame(u,data);gameName=s;render("Game folder verified.");});}
    }
}
