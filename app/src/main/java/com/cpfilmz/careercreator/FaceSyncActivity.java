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

/** One target roster, independently indexed face packs, one active install source. */
public final class FaceSyncActivity extends ToolkitActivity {
    private List<FaceSync.Player> target;
    private String targetName="Not selected",packName="Not selected",gameName="Remembered game folder";
    private Uri pack;
    private static final class PackSource {
        final Uri uri;final String name;final boolean zip;
        PackSource(Uri uri,String name,boolean zip){this.uri=uri;this.name=name;this.zip=zip;}
    }
    private final LinkedHashMap<Uri,PackSource> sources=new LinkedHashMap<>();
    private final LinkedHashMap<Uri,DirectInstaller.FaceScan> indexed=new LinkedHashMap<>();
    private final Map<Uri,String> scanErrors=new LinkedHashMap<>();
    private FaceLibrary.Stats libraryStats;
    private boolean libraryComplete;

    private boolean zip,all=false,sameIds=false,previewMatches=false,communityMatches=false,deepHash=true;
    private DirectInstaller.FaceScan scan;
    private String lastInstallLog;
    private final Map<Integer,String> manual=new HashMap<>();
    private final LinkedHashMap<Integer,Queued> queue=new LinkedHashMap<>();
    private FaceHistory.Entry exportBackup;
    private boolean hideInstalled=true;
    private FaceHistory history(){return new FaceHistory(new File(getFilesDir(),"face_history"));}
    private FacePackMemory packCache(Uri uri)throws IOException{
        String key=FaceNameEvidence.hex(FacePack.digest().digest(uri.toString().getBytes(StandardCharsets.UTF_8)));
        File file=new File(getFilesDir(),"facescan/pack-"+key+".bin"),legacy=new File(getFilesDir(),"facescan/zip_index.bin");
        // Preserve an existing RC1 index when its stored source URI matches.
        if(!file.exists()&&legacy.isFile()&&legacy.length()<=64L*1024*1024){
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(legacy)))){
                if(in.readInt()==FacePackMemory.MAGIC&&in.readUTF().equals(uri.toString()))java.nio.file.Files.copy(legacy.toPath(),file.toPath());
            }catch(IOException ignored){}
        }
        return new FacePackMemory(file);
    }
    private static final class Queued{
        final AutoFaceSync.Match match;final File file;final byte[] sha;
        Queued(AutoFaceSync.Match match,File file,byte[] sha){this.match=match;this.file=file;this.sha=sha;}
    }
    private void clearQueue(){for(Queued q:queue.values())q.file.delete();queue.clear();}
    @Override protected void onDestroy(){if(!busy)clearQueue();super.onDestroy();}
    private String digestKey(byte[] sha){return FaceNameEvidence.hex(sha);}
    private Map<String,String> localNames(){return FaceNameEvidence.clean(getSharedPreferences("face_identifications",MODE_PRIVATE).getAll());}
    private Map<String,String> communityNames(){return FaceNameEvidence.clean(getSharedPreferences("face_community_identities",MODE_PRIVATE).getAll());}
    private void recheckNames(DirectInstaller.FaceScan snapshot){FaceNameEvidence.apply(snapshot.catalog,target,localNames(),communityNames());}
    private FaceLibrary.Stats reconcileLibrary(Collection<DirectInstaller.FaceScan> snapshots){
        List<FacePack.Catalog> catalogs=new ArrayList<>();
        for(DirectInstaller.FaceScan snapshot:snapshots){recheckNames(snapshot);catalogs.add(snapshot.catalog);}
        return FaceLibrary.reconcile(catalogs);
    }
    private Collection<DirectInstaller.FaceScan> snapshots(){
        if(!indexed.isEmpty())return new ArrayList<>(indexed.values());
        return scan==null?Collections.emptyList():Collections.singletonList(scan);
    }
    private void refreshIdentityEvidence(){
        Collection<DirectInstaller.FaceScan> files=snapshots();
        if(files.isEmpty()){render("Identity mappings updated. Scan a pack to find exact matches.");return;}
        work("Reconciling saved names with the packs…",()->reconcileLibrary(files),stats->{libraryStats=stats;manual.clear();sameIds=false;previewMatches=false;communityMatches=false;render("Names reconciled across indexed packs.");});
    }
    private String rememberedName(Preview p){return getSharedPreferences("face_identifications",MODE_PRIVATE).getString(digestKey(p.sha),null);}
    private void rememberName(Preview p,String name){getSharedPreferences("face_identifications",MODE_PRIVATE).edit().putString(digestKey(p.sha),name).apply();}
    private void setActive(PackSource source){
        pack=source.uri;zip=source.zip;packName=source.name;
    }
    private void restorePack(){
        android.content.SharedPreferences prefs=getSharedPreferences("face_pack",MODE_PRIVATE);
        Set<String> granted=new HashSet<>();
        for(android.content.UriPermission permission:getContentResolver().getPersistedUriPermissions())if(permission.isReadPermission())granted.add(permission.getUri().toString());
        String saved=prefs.getString("uri",null);
        try{
            org.json.JSONArray list=new org.json.JSONArray(prefs.getString("library","[]"));
            for(int i=0;i<list.length()&&sources.size()<FaceLibrary.MAX_PACKS;i++){
                org.json.JSONObject item=list.getJSONObject(i);String uri=item.getString("uri");
                if(granted.contains(uri)){Uri u=Uri.parse(uri);sources.put(u,new PackSource(u,item.getString("name"),item.getBoolean("zip")));}
            }
        }catch(org.json.JSONException ignored){}
        // Migrate the previous single-source preference without forgetting it.
        if(sources.isEmpty()&&saved!=null&&granted.contains(saved)){Uri u=Uri.parse(saved);sources.put(u,new PackSource(u,prefs.getString("name","Remembered face pack"),prefs.getBoolean("zip",false)));}
        if(!sources.isEmpty()){PackSource active=saved==null?null:sources.get(Uri.parse(saved));setActive(active==null?sources.values().iterator().next():active);}
        deepHash=prefs.getBoolean("deep",true);
    }
    private void persistPacks(){
        org.json.JSONArray list=new org.json.JSONArray();
        try{for(PackSource source:sources.values()){
            org.json.JSONObject item=new org.json.JSONObject();item.put("uri",source.uri.toString());item.put("name",source.name);item.put("zip",source.zip);list.put(item);
        }}catch(org.json.JSONException e){return;}
        android.content.SharedPreferences.Editor edit=getSharedPreferences("face_pack",MODE_PRIVATE).edit().putString("library",list.toString()).putBoolean("deep",deepHash);
        if(pack==null)edit.remove("uri").remove("name").remove("zip");else edit.putString("uri",pack.toString()).putBoolean("zip",zip).putString("name",packName);
        edit.apply();
    }
    private void addPack(Uri u,String name,boolean isZip,boolean replace){
        if(!replace&&!sources.containsKey(u)&&sources.size()>=FaceLibrary.MAX_PACKS){render("Pack limit: "+FaceLibrary.MAX_PACKS+". Remove one before adding another.");return;}
        try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        if(replace)sources.clear();
        PackSource source=new PackSource(u,name,isZip);sources.put(u,source);setActive(source);clearScans();persistPacks();render("Selected "+sources.size()+" pack(s). Scan to compare names.");
    }
    private void managePacks(){
        List<PackSource> list=new ArrayList<>(sources.values());List<String> labels=new ArrayList<>();
        for(PackSource p:list)labels.add(p.name+" • "+(p.zip?"ZIP":"folder")+(p.uri.equals(pack)?" • Active":"")+(indexed.containsKey(p.uri)?" • Indexed":""));
        choose("Manage selected packs",labels,i->{
            PackSource chosen=list.get(i);new AlertDialog.Builder(this).setTitle(chosen.name)
                .setMessage("Change the active review/install source or remove this pack from the list. Removing a pack never deletes its files.")
                .setNegativeButton("Cancel",null)
                .setNeutralButton("Remove from list",(d,w)->{sources.remove(chosen.uri);clearScans();if(sources.isEmpty()){pack=null;packName="Not selected";zip=false;}else if(chosen.uri.equals(pack))setActive(sources.values().iterator().next());persistPacks();render("Pack removed from list; original files unchanged. Scan again.");})
                .setPositiveButton("Review this pack",(d,w)->activate(chosen,()->render("Active pack: "+packName))).show();
        });
    }
    private void activate(PackSource source,Runnable ready){
        DirectInstaller.FaceScan saved=indexed.get(source.uri);
        invalidateScan();setActive(source);persistPacks();
        if(saved==null){render("This pack is not indexed. Scan again.");return;}
        render("Refreshing target face inventory…");
        work("Checking installed files for "+source.name+"…",()->{
            FaceLibrary.Stats stats=reconcileLibrary(indexed.values());
            return new AbstractMap.SimpleImmutableEntry<>(gameTree==null?saved:installer().refreshFaces(saved),stats);
        },value->{scan=value.getKey();libraryStats=value.getValue();indexed.put(source.uri,scan);ready.run();});
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);restorePack();render("Find and install missing cyberfaces. Close the game first.");
        Uri remembered=new RememberedInputs(this).get(RememberedInputs.ROSTER);if(remembered!=null)loadRoster(remembered);
    }
    private AutoFaceSync.Plan plan(){return AutoFaceSync.plan(target,scan.catalog,scan.installed,all,manual);}
    private void invalidateScan(){scan=null;manual.clear();sameIds=false;previewMatches=false;communityMatches=false;}
    private void clearScans(){invalidateScan();indexed.clear();scanErrors.clear();libraryStats=null;libraryComplete=false;}
    private void progress(String message){runOnUiThread(()->{if(!closed&&busy)status.setText(message);});}
    private void render(String message){
        page("FACESCAN AUTO SYNC",message);
        LinearLayout setup=panel();label(setup,"1. Select your sources",19,true);
        button(setup,"Choose roster (.ROS)",false,()->pick(1,false,false));label(setup,targetName,14,false);
        if(target!=null){
            button(setup,"Find player by name / pack availability",true,()->lookupPlayer());
            label(setup,"Search every roster name, including players with installed faces. Scan a pack to see matching source files and evidence.",13,false);
        }
        if(lastInstallLog!=null)button(setup,"View last installation details",false,()->new AlertDialog.Builder(this).setTitle("Installation details").setMessage(lastInstallLog).setPositiveButton("Close",null).show());
        if(gameTree!=null)button(setup,"Face installation history / undo",false,()->showHistory());
        if(!queue.isEmpty()){
            label(setup,queue.size()+" inspected faces queued",16,true);
            button(setup,"Review queued faces",true,()->reviewQueue());
        }
        button(setup,"Inspect a single cyberface (.IFF)",true,()->pick(6,false,false));
        label(setup,"Open the real 3D head or its textures, recognize the player, then match by roster name. No donor roster or archive scan required for an individual IFF.",13,false);
        button(setup,"Choose face pack (.ZIP)",true,()->pick(2,false,false));
        button(setup,"Or choose extracted faces folder",false,()->pick(3,true,false));
        label(setup,sources.size()+" / "+FaceLibrary.MAX_PACKS+" selected packs"+(pack==null?"":" • Active: "+packName),14,true);
        if(!sources.isEmpty()){
            button(setup,"Add another ZIP pack",false,()->pick(11,false,false));
            button(setup,"Add another extracted folder",false,()->pick(12,true,false));
            button(setup,"Manage / switch packs",false,()->managePacks());
            for(PackSource p:sources.values())label(setup,(p.uri.equals(pack)?"Active • ":"")+p.name+(indexed.containsKey(p.uri)?" • Indexed":scanErrors.containsKey(p.uri)?" • Scan failed":" • Not scanned"),13,false);
        }
        button(setup,"Choose NBA 2K14 game folder",false,()->pick(4,true,true));label(setup,gameTree==null?"Not selected":gameName,14,false);
        label(setup,"Scan settings",18,true);
        Switch hash=new Switch(this);hash.setText("Deep file scan (SHA-256)");hash.setTextColor(TEXT);hash.setChecked(deepHash);add(setup,hash,8);
        hash.setOnCheckedChangeListener((v,on)->{if(busy){v.setChecked(deepHash);return;}deepHash=on;persistPacks();});
        label(setup,"ZIP packs always index exact checksums. Deep scan also reads extracted IFF files without copying them to remember identities and detect identical files. Turn off for a faster folder name-only scan.",13,false);
        label(setup,"Names, named previews, maps and confirmed checksums identify players; anonymous IFF numbers alone do not.",13,false);
        Map<String,String> local=localNames(),shared=communityNames();
        label(setup,local.size()+" locally confirmed identities • "+shared.size()+" imported community identities",13,true);
        button(setup,"Import community identity map (.txt)",false,()->pick(9,false,false));
        if(!local.isEmpty())button(setup,"Export my confirmed identities (.txt)",false,()->pickText(10,"Face_Identities.txt"));
        if(!shared.isEmpty())button(setup,"Clear imported identities",false,()->new AlertDialog.Builder(this).setTitle("Clear imported mappings?").setMessage("Locally confirmed identities and game files remain unchanged.").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{getSharedPreferences("face_community_identities",MODE_PRIVATE).edit().clear().apply();refreshIdentityEvidence();}).show());
        Switch others=new Switch(this);others.setText("Active NBA players only");others.setTextColor(TEXT);others.setChecked(!all);add(setup,others,10);others.setOnCheckedChangeListener((v,on)->{if(on==!all)return;if(busy||!queue.isEmpty()){v.setChecked(!all);if(!queue.isEmpty())status.setText("Finish or clear the queue before changing roster scope.");return;}all=!on;manual.clear();sameIds=false;previewMatches=false;communityMatches=false;render(on?"Active roster players only.":"All named slots included, including unassigned players.");});
        label(setup,"Only players assigned to exactly one current NBA team in your selected roster are installed by default. Turn off to include free agents, prospects and historic players.",13,false);
        button(setup,sources.size()>1?"Scan roster + all "+sources.size()+" packs":"Scan roster + face pack",true,()->scan(false));
        if(sources.values().stream().anyMatch(p->p.zip))button(setup,"Force full ZIP rescan",false,()->scan(true));
        if(libraryStats!=null){
            LinearLayout library=panel();label(library,"Face pack coverage",19,true);
            label(library,indexed.size()+" / "+sources.size()+" packs indexed"+(libraryComplete?"":" • Incomplete scan"),15,true);
            label(library,libraryStats.summary(),14,false);
            for(Map.Entry<Uri,String> e:scanErrors.entrySet()){PackSource failed=sources.get(e.getKey());label(library,(failed==null?"Pack":failed.name)+": "+e.getValue(),13,false);}
            if(!indexed.isEmpty()){
                button(library,"Search all indexed packs",true,()->lookupPlayer());
                button(library,"Export all-pack coverage (.txt)",false,()->pickText(13,"FacePack_Coverage.txt"));
            }
            label(library,"Exact duplicate files are counted, not deleted. Review and install from one pack at a time; same IDs in different packs never share mappings.",13,false);
        }
        if(scan!=null){
            if(gameTree==null){
                LinearLayout coverage=panel();label(coverage,"2. Roster / pack availability",19,true);label(coverage,scan.catalog.summary(),14,false);
                label(coverage,"Game folder not selected. Filename presence and install eligibility are unknown. Search names or browse the pack without changing files.",14,false);
                button(coverage,"Search roster / pack matches",true,()->lookupPlayer());button(coverage,"Browse pack player IDs / 3D faces",false,()->browsePack());return;
            }
            AutoFaceSync.Plan p=plan();List<AutoFaceSync.Match> selected=p.selected(sameIds,previewMatches,communityMatches);
            LinearLayout report=panel();label(report,"2. Review active pack",19,true);label(report,packName,14,true);label(report,all?"Scope: all named roster slots":"Scope: active NBA players only",14,true);label(report,p.summary(),16,true);label(report,scan.catalog.summary(),14,false);
            label(report,scan.available<0?"Free space unavailable from Android. Check your storage before installing.":String.format(Locale.ROOT,"Free storage: %.2f GiB (512 MiB reserve)",scan.available/1073741824.0),14,false);
            long hashed=scan.catalog.assets.stream().filter(a->a.sha!=null).count();
            label(report,hashed+" / "+scan.catalog.assets.size()+" usable files checksum-indexed",13,false);
            button(report,"Search roster / pack matches",true,()->lookupPlayer());
            button(report,"Browse pack player IDs / 3D faces",true,()->browsePack());
            label(report,"Search the complete pack by player name or source/target ID. Unidentified IDs stay visible. Select a supported match to install only that face.",13,false);
            button(report,"Export active pack report (.txt)",false,()->exportReport());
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
            if(p.community>0){
                label(report,p.community+" imported checksum match(es)",17,true);
                button(report,"Review community matches",false,()->{
                    StringBuilder b=new StringBuilder("Community names are supplied by other users, not visually verified by the app.\n\n");
                    for(AutoFaceSync.Match m:p.matches)if(m.kind==AutoFaceSync.Kind.COMMUNITY)b.append(m.player.name).append(" — ").append(m.source.path).append(" → ").append(m.filename()).append("\n");
                    new AlertDialog.Builder(this).setTitle("Review community identities").setMessage(b.toString()).setNegativeButton("Close",null).setPositiveButton("Include reviewed matches",(d,w)->{communityMatches=true;render("Community matches selected. Review before installing.");}).show();
                });
                Switch community=new Switch(this);community.setText("Include community matches");community.setTextColor(TEXT);community.setChecked(communityMatches);add(report,community,6);
                community.setOnCheckedChangeListener((v,on)->{if(!busy){communityMatches=on;render(on?"Community matches selected. Review before installing.":"Community matches excluded.");}});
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
            if(!p.unresolved.isEmpty()){
                button(report,"View "+p.unresolved.size()+" unresolved players",false,()->showUnresolved(p));
                button(report,"Export active-pack unresolved list (.txt)",false,()->pickText(7,"Missing_Players.txt"));
            }
            if(!p.suggestions.isEmpty())button(report,"Advanced: "+p.suggestions.size()+" unverified team-only hints",false,()->reviewSuggestions(p));
            if(!p.eligible.isEmpty()&&!scan.catalog.assets.isEmpty())button(report,"Manually match a known face file",false,()->manualMatch(p));
            if(!manual.isEmpty())button(report,"Clear manual matches",false,()->{manual.clear();render("Manual assignments cleared.");});
            if(!selected.isEmpty()&&!incomplete){
                label(report,String.format(Locale.ROOT,"%d selected • %.1f MiB to install",selected.size(),AutoFaceSync.bytes(selected)/1048576.0),14,true);
                button(report,"Install "+selected.size()+" missing faces",true,()->confirm(selected));
            }else label(report,"No files ready to install. Review candidates or select a known missing player's file.",14,false);
        }
        label(body,"Missing means the expected face filename is absent. Cross-roster matches use names/maps or strongly supported named-preview ID patterns. Anonymous numbers alone do not identify people. Automatic and queued installs never replace existing faces. Use the inspector's explicit Replace / test option for a reversible single-face experiment. IFF swaps do not change roster appearance, skin tone, accessories or body proportions. RAR/7z must be extracted or repacked as ZIP.",13,false);
    }
    private void pickText(int code,String filename){
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("text/plain");i.putExtra(Intent.EXTRA_TITLE,filename);i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try{startActivityForResult(i,code);}catch(Exception e){status.setText("Export picker unavailable: "+e.getMessage());}
    }
    private void importIdentities(Uri uri){
        work("Reading checksum identity map…",()->FaceNameEvidence.read(read(uri,FaceNameEvidence.MAX_MAP_BYTES)),incoming->{
            Map<String,String> old=communityNames(),local=localNames();
            for(Map.Entry<String,String> e:incoming.entrySet()){
                String prior=old.get(e.getKey()),confirmed=local.get(e.getKey());
                if((prior!=null&&!FaceSync.key(prior).equals(FaceSync.key(e.getValue())))||(confirmed!=null&&!FaceSync.key(confirmed).equals(FaceSync.key(e.getValue())))){
                    status.setText("Conflicting checksum identity: "+e.getValue()+". Import refused; existing names retained.");return;
                }
            }
            if((long)old.size()+incoming.size()>FaceNameEvidence.MAX_NAMES){Set<String> keys=new HashSet<>(old.keySet());keys.addAll(incoming.keySet());if(keys.size()>FaceNameEvidence.MAX_NAMES){status.setText("Identity map limit exceeded.");return;}}
            new AlertDialog.Builder(this).setTitle("Import "+incoming.size()+" community identities?")
                .setMessage("Names and exact SHA-256 checksums only. These are community claims, not verified player recognition. A matching file will require review before installation. No game or roster changes.")
                .setNegativeButton("Cancel",null).setPositiveButton("Import",(d,w)->{
                    android.content.SharedPreferences.Editor edit=getSharedPreferences("face_community_identities",MODE_PRIVATE).edit();
                    for(Map.Entry<String,String> e:incoming.entrySet())edit.putString(e.getKey(),e.getValue());edit.apply();refreshIdentityEvidence();
                }).show();
        });
    }
    private void exportIdentities(Uri uri){
        Map<String,String> names=localNames();
        work("Exporting confirmed file identities…",()->{
            byte[] data=FaceNameEvidence.write(names);
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Cannot open export destination.");out.write(data);out.flush();}
            if(!Arrays.equals(data,read(uri,FaceNameEvidence.MAX_MAP_BYTES)))throw new IOException("Export did not verify.");
            return display(uri);
        },name->render("Exported "+names.size()+" confirmed identities to "+name+". No face files included."));
    }
    private void saveLibraryReport(Uri uri){
        if(target==null||indexed.isEmpty())return;
        List<PackSource> searched=new ArrayList<>();List<DirectInstaller.FaceScan> files=new ArrayList<>();
        for(PackSource p:sources.values())if(indexed.containsKey(p.uri)){searched.add(p);files.add(indexed.get(p.uri));}
        final Uri game=gameTree;
        work("Exporting all-pack coverage…",()->{
            FaceLibrary.Stats stats=reconcileLibrary(files);
            List<FacePack.Catalog> catalogs=new ArrayList<>();for(DirectInstaller.FaceScan f:files)catalogs.add(f.catalog);
            List<FaceLibrary.Player> rows=FaceLibrary.lookup(target,game==null?null:installer().inspectFaceIds(game),all,catalogs);
            try(OutputStream raw=getContentResolver().openOutputStream(uri,"wt")){
                if(raw==null)throw new IOException("Cannot open report destination.");
                try(Writer out=new BufferedWriter(new OutputStreamWriter(raw,StandardCharsets.UTF_8))){
                    out.write("MyCareer Creator v2.2 — all-pack coverage\n"+searched.size()+" of "+sources.size()+" packs indexed. "+(libraryComplete?"Complete selected-source scan.":"Incomplete selected-source scan.")+"\n"+stats.summary()+"\n");
                    out.write("No usable match does not prove that an anonymous face is absent. No game files changed.\n\n");
                    for(FaceLibrary.Player row:rows){
                        if(!all&&!row.base.inScope)continue;
                        out.write(row.title()+" | "+row.base.filename()+"\n");
                        for(Map.Entry<Integer,FacePlayerLookup.Row> result:row.results.entrySet()){
                            FacePlayerLookup.Row r=result.getValue();out.write("  "+FacePack.basename(searched.get(result.getKey()).name)+" | "+r.packStatus+(r.match==null?"":" | "+r.match.source.path)+"\n");
                        }
                    }
                }
            }
            return stats;
        },stats->{libraryStats=stats;render("All-pack coverage report saved. No game files changed.");});
    }
    private void saveMissing(Uri uri){
        if(scan==null)return;
        List<FaceSync.Player> players=new ArrayList<>(plan().unresolved);String roster=targetName;
        work("Exporting unresolved names…",()->{
            try(OutputStream raw=getContentResolver().openOutputStream(uri,"wt")){
                if(raw==null)throw new IOException("Unable to open output.");
                try(Writer out=new BufferedWriter(new OutputStreamWriter(raw,StandardCharsets.UTF_8))){
                    out.write("Unresolved missing faces — "+roster+"\nNo usable match identified in the selected pack; this does not prove a face is absent.\n\n");
                    for(FaceSync.Player p:players)out.write(p.name+" | "+rosterTeam(p)+" | png"+p.face+".iff\n");
                }
            }return display(uri);
        },name->render("Missing player list saved: "+name));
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
        final List<FaceSync.Player> roster=new ArrayList<>(target);final String rn=targetName,pn=packName;final boolean isZip=zip,scope=all,ids=sameIds,preview=previewMatches,community=communityMatches;
        work("Exporting text report…",()->{
            String name=display(uri);if(!name.toLowerCase(Locale.ROOT).endsWith(".txt"))throw new IOException("Choose a .txt report filename.");
            try(OutputStream raw=getContentResolver().openOutputStream(uri,"wt")){
                if(raw==null)throw new IOException("Cannot open report destination.");
                try(Writer w=new BufferedWriter(new OutputStreamWriter(raw,StandardCharsets.UTF_8))){
                    FaceScanReport.write(w,rn,pn,isZip,snapshot.catalog,snapshot.central,roster,snapshot.installed,p,scope,ids,preview,community,snapshot.available);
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
        Switch filter=new Switch(this);filter.setText("Hide known installed players");filter.setChecked(hideInstalled);content.addView(filter);
        ListView list=new ListView(this);content.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(260)));
        List<FacePackIndex.Row> filtered=new ArrayList<>();ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());list.setAdapter(adapter);
        Runnable refresh=()->{
            String query=FaceSync.key(search.getText().toString()),num=FacePackIndex.numberQuery(search.getText().toString());
            filtered.clear();adapter.setNotifyOnChange(false);adapter.clear();
            for(FacePackIndex.Row r:index.rows)if(r.matches(query,num)&&(!hideInstalled||r.targets.isEmpty()||r.targets.stream().anyMatch(p->!snapshot.installed.contains(p.face)))){filtered.add(r);adapter.add(r.title());}
            adapter.notifyDataSetChanged();count.setText(filtered.isEmpty()?"No named/ID match in the indexed pack. Anonymous files may still exist.":filtered.size()+" pack index results • tap for IDs and evidence");
        };
        refresh.run();filter.setOnCheckedChangeListener((v,on)->{hideInstalled=on;refresh.run();});search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Browse pack player IDs").setView(content).setNegativeButton("Close",null).create();
        list.setOnItemClickListener((a,v,pos,id)->{
            FacePackIndex.Row row=filtered.get(pos);
            AlertDialog.Builder detail=new AlertDialog.Builder(this).setTitle(row.nameLabel).setMessage(row.detail(gameTree==null?null:snapshot.installed,all)).setNegativeButton("Back to search",null);
            if(gameTree!=null&&scan==snapshot&&row.installable.size()==1&&(snapshot.central==null||snapshot.central.differences(snapshot.catalog)<=0)){
                AutoFaceSync.Match m=row.installable.get(0);
                detail.setPositiveButton("Install this face",(d,w)->{dialog.dismiss();confirm(Collections.singletonList(m));});
            }
            List<FacePack.Asset> viewable=new ArrayList<>();for(FacePack.Asset asset:snapshot.catalog.assets)if(row.files.contains(asset.path))viewable.add(asset);
            if(scan==snapshot&&!viewable.isEmpty())detail.setNeutralButton("Inspect 3D face",(d,w)->{dialog.dismiss();List<FacePack.Asset> sequence=new ArrayList<>();
                Map<String,FacePack.Asset> byPath=new HashMap<>();for(FacePack.Asset a2:snapshot.catalog.assets)byPath.put(a2.path,a2);
                for(FacePackIndex.Row r:filtered){List<FacePack.Asset> choices=new ArrayList<>();for(String path:r.files){FacePack.Asset a2=byPath.get(path);if(a2!=null)choices.add(a2);}
                    choices.sort(Comparator.comparing((FacePack.Asset a2)->!a2.sd()).thenComparing(a2->a2.path));sequence.addAll(choices);}
                selectPreview(snapshot,viewable,sequence);});
            detail.show();
        });
        dialog.show();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    private static final class Preview {
        final String name;final byte[] bytes,sha;final IffFaceDecoder.Face face;final DirectInstaller.FaceScan snapshot;final FacePack.Asset asset;
        final List<FacePack.Asset> sequence;final int position;
        Preview(String name,byte[] bytes,DirectInstaller.FaceScan snapshot,FacePack.Asset asset,List<FacePack.Asset> sequence)throws IOException{
            this.name=name;this.bytes=bytes;this.sha=FaceHistory.sha(bytes);this.snapshot=snapshot;this.asset=asset;this.sequence=sequence;position=sequence.indexOf(asset);face=IffFaceDecoder.read(bytes);
        }
    }
    private void selectPreview(DirectInstaller.FaceScan snapshot,List<FacePack.Asset> assets,List<FacePack.Asset> sequence){
        assets.sort(Comparator.comparing((FacePack.Asset a)->!a.sd()).thenComparing(a->a.path));
        if(assets.size()==1){inspectPackFace(snapshot,assets.get(0),sequence);return;}
        List<String> paths=new ArrayList<>();for(FacePack.Asset a:assets)paths.add((a.sd()?"SD • ":"")+a.path);
        choose("Choose an exact face file",paths,i->inspectPackFace(snapshot,assets.get(i),sequence));
    }
    private void inspectPackFace(DirectInstaller.FaceScan snapshot,FacePack.Asset asset,List<FacePack.Asset> sequence){
        work("Reading selected IFF from pack. Large ZIPs may take time…",()->{
            try{
                byte[] bytes=installer().inspectFace(snapshot,asset,this::progress);
                return new AbstractMap.SimpleImmutableEntry<Preview,String>(new Preview(asset.basename(),bytes,snapshot,asset,sequence),null);
            }catch(IOException e){return new AbstractMap.SimpleImmutableEntry<Preview,String>(null,e.getMessage());}
        },result->{
            if(result.getKey()!=null){showPreview(result.getKey());return;}
            int position=sequence.indexOf(asset);
            AlertDialog.Builder error=new AlertDialog.Builder(this).setTitle("Cannot inspect "+asset.basename()).setMessage(result.getValue()+"\nNo game files changed.").setNegativeButton("Close",null);
            if(position>0)error.setNeutralButton("Previous",(d,w)->inspectPackFace(snapshot,sequence.get(position-1),sequence));
            if(position>=0&&position+1<sequence.size())error.setPositiveButton("Skip / next",(d,w)->inspectPackFace(snapshot,sequence.get(position+1),sequence));
            error.show();
        });
    }
    private void inspectStandalone(Uri uri){
        work("Decoding the original IFF geometry and textures…",()->{
            String name=display(uri);if(!FacePack.face(name))throw new IOException("Choose an .IFF cyberface file.");
            byte[] data=read(uri,(int)FaceSync.MAX_FACE_BYTES);
            return new Preview(name,data,null,new FacePack.Asset(name,data.length,FacePack.digest().digest(data)),Collections.emptyList());
        },this::showPreview);
    }
    private Bitmap textureBitmap(IffFaceDecoder.Texture t){return Bitmap.createBitmap(t.pixels(),t.previewWidth(),t.previewHeight(),Bitmap.Config.ARGB_8888);}
    private void showPreview(Preview preview){
        status.setText("IFF decoded. Recognition is manual; the filename is not proof of identity.");
        IffFaceDecoder.Face face=preview.face;
        LinearLayout content=new LinearLayout(this);content.setOrientation(1);content.setPadding(dp(12),dp(6),dp(12),dp(6));
        TextView info=new TextView(this);info.setText(face.mesh==null?"Texture-only: this IFF geometry variant is not supported.":"Original IFF: "+face.mesh.vertexCount()+" vertices, "+face.mesh.triangleCount()+" triangles. Drag to rotate; pinch to zoom.");content.addView(info);
        String known=rememberedName(preview);
        String shared=communityNames().get(digestKey(preview.sha));
        if(known==null&&shared!=null){TextView suggestion=new TextView(this);suggestion.setText("Community checksum suggestion: "+shared+" • verify visually");content.addView(suggestion);}
        if(known!=null){TextView identified=new TextView(this);identified.setText("Previously identified: "+known+" (exact file checksum)");content.addView(identified);}
        FrameLayout display=new FrameLayout(this);int screenDp=(int)(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density);content.addView(display,new LinearLayout.LayoutParams(-1,dp(Math.max(120,Math.min(290,screenDp-330)))));
        ImageView flat=new ImageView(this);flat.setScaleType(ImageView.ScaleType.FIT_CENTER);flat.setBackgroundColor(0xff14151a);
        FaceMeshView mesh=face.mesh==null?null:new FaceMeshView(this,face);
        if(mesh!=null)display.addView(mesh,new FrameLayout.LayoutParams(-1,-1));
        display.addView(flat,new FrameLayout.LayoutParams(-1,-1));flat.setVisibility(mesh==null?View.VISIBLE:View.GONE);
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(0);content.addView(controls);
        Spinner mode=new Spinner(this);List<String> modes=new ArrayList<>();if(mesh!=null){if(face.materialPreview())modes.add("3D color preview");modes.add("3D geometry");if(!face.textures.isEmpty())modes.add("3D + texture (experimental)");}if(!face.textures.isEmpty())modes.add("Flat texture");
        mode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,modes));controls.addView(mode,new LinearLayout.LayoutParams(0,-2,1));
        if(mesh!=null){Button reset=new Button(this);reset.setText("Reset view");reset.setAllCaps(false);reset.setOnClickListener(v->mesh.reset());controls.addView(reset);}
        Spinner textures=new Spinner(this);List<String> labels=new ArrayList<>();for(int i=0;i<face.textures.size();i++)labels.add("Texture "+(i+1)+" · "+face.textures.get(i).label()+(i==face.preferredColor?" • suggested color":""));
        textures.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));content.addView(textures);
        if(!labels.isEmpty())textures.setSelection(face.preferredColor>=0?face.preferredColor:0);else textures.setVisibility(View.GONE);
        if(mesh!=null&&face.materialPreview()){
            Switch accessory=new Switch(this);accessory.setText("Show forehead accessory overlay");accessory.setChecked(false);accessory.setOnCheckedChangeListener((v,on)->mesh.showAccessory(on));content.addView(accessory);
        }
        TextView hint=new TextView(this);hint.setText(face.materialPreview()?"Original skin and hair. Forehead accessory hidden by default; eyes and mouth are approximated. Confirm only a player you recognize.":face.mesh==null?"This IFF has readable textures, but its 3D geometry layout is not supported yet.":"Full color is not supported for this layout yet. Geometry is shown rather than applying a potentially incorrect texture. You can inspect individual textures manually.");content.addView(hint);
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
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(preview.name+" • Cyberface inspector").setView(scroll).setNegativeButton("Close",null);
        if(target!=null&&gameTree!=null){builder.setPositiveButton("Match by name",(d,w)->matchInspected(preview,false));builder.setNeutralButton("Replace / test",(d,w)->matchInspected(preview,true));}
        else hint.append("\nChoose your roster and game folder before installing.");
        AlertDialog dialog=builder.create();
        if(preview.position>=0&&preview.sequence.size()>1){
            LinearLayout navigation=new LinearLayout(this);navigation.setGravity(android.view.Gravity.CENTER);content.addView(navigation,1);
            Button prev=new Button(this);prev.setText("‹ Previous");prev.setEnabled(preview.position>0);navigation.addView(prev,new LinearLayout.LayoutParams(0,-2,1));
            TextView position=new TextView(this);position.setText((preview.position+1)+" / "+preview.sequence.size());navigation.addView(position);
            Button next=new Button(this);next.setText("Next ›");next.setEnabled(preview.position+1<preview.sequence.size());navigation.addView(next,new LinearLayout.LayoutParams(0,-2,1));
            prev.setOnClickListener(v->{dialog.dismiss();inspectPackFace(preview.snapshot,preview.sequence.get(preview.position-1),preview.sequence);});
            next.setOnClickListener(v->{dialog.dismiss();inspectPackFace(preview.snapshot,preview.sequence.get(preview.position+1),preview.sequence);});
        }
        if(known!=null){Button forget=new Button(this);forget.setText("Forget saved identification");content.addView(forget);forget.setOnClickListener(v->{getSharedPreferences("face_identifications",MODE_PRIVATE).edit().remove(digestKey(preview.sha)).apply();dialog.dismiss();refreshIdentityEvidence();});}
        dialog.setOnDismissListener(d->{if(mesh!=null)mesh.onPause();});dialog.show();update.run();
    }
    private void matchInspected(Preview preview,boolean experiment){
        if(target==null||gameTree==null)return;
        if(preview.snapshot!=null&&(scan!=preview.snapshot||(scan.central!=null&&scan.central.differences(scan.catalog)>0))){status.setText("Pack scan changed or incomplete. Scan again before installing.");return;}
        final Uri destination=gameTree;final List<FaceSync.Player> roster=target;final boolean scope=all;
        work("Checking target face slots…",()->installer().inspectFaceIds(destination),installed->{
            FacePack.Catalog catalog=preview.snapshot==null?new FacePack.Catalog():preview.snapshot.catalog;
            if(preview.snapshot==null)catalog.assets.add(preview.asset);
            AutoFaceSync.Plan eligible=AutoFaceSync.plan(roster,catalog,experiment?Collections.emptySet():installed,scope,Collections.emptyMap());
            List<FaceSync.Player> players=new ArrayList<>(eligible.eligible);String known=rememberedName(preview);
            if(!experiment&&known!=null)players.sort(Comparator.comparing((FaceSync.Player p)->!FaceSync.key(p.name).equals(FaceSync.key(known))));
            List<String> names=new ArrayList<>();for(FaceSync.Player p:players)names.add(p.name+" — "+rosterTeam(p)+" • png"+p.face+".iff"+(installed.contains(p.face)?" • Existing face":" • Missing")+(known!=null&&FaceSync.key(p.name).equals(FaceSync.key(known))?" • Remembered":""));
            if(names.isEmpty()){status.setText("No unambiguous target players in this roster scope.");return;}
            choose(experiment?"Choose target for replacement / test":"Identify the missing player by name",names,i->{
                FaceSync.Player player=players.get(i);boolean replacing=installed.contains(player.face);
                if(!experiment&&known!=null&&!FaceSync.key(player.name).equals(FaceSync.key(known))){status.setText("This exact file has a different saved identification. Forget it in the inspector before correcting it.");return;}
                AutoFaceSync.Match chosen=new AutoFaceSync.Match(player,preview.asset,AutoFaceSync.Kind.MANUAL);
                if(!experiment&&preview.snapshot!=null){
                    Map<Integer,String> proposed=new HashMap<>(manual);proposed.put(player.face,preview.asset.path);
                    AutoFaceSync.Plan validation=AutoFaceSync.plan(roster,catalog,installed,scope,proposed);
                    boolean valid=false;for(AutoFaceSync.Match m:validation.matches)if(m.kind==AutoFaceSync.Kind.MANUAL&&m.player.face==player.face&&m.source==preview.asset)valid=true;
                    if(!valid){status.setText("This file conflicts with an explicit pack identity or another manual link. Nothing installed.");return;}
                }
                String warning="Close NBA 2K14 first. The roster stays unchanged. A different player's IFF may mismatch body size, skin tone, tattoos or accessories.";
                AlertDialog.Builder confirm=new AlertDialog.Builder(this).setTitle(experiment?(replacing?"Replace existing cyberface?":"Temporary face test?"):"Confirm identified player")
                    .setMessage(preview.name+" → "+player.name+" ("+rosterTeam(player)+")\nTarget: "+chosen.filename()+"\n\n"+(experiment?(replacing?"A verified copy of the original is saved in app-private history. ":"The new file can be removed using history. ")+"This experiment will NOT be remembered as a real identity. ":"Confirm only if you recognize this player. Existing faces will not be overwritten. ")+warning)
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton(experiment?(replacing?"Back up + replace":"Install test face"):"Install now",(d,w)->installPreview(preview,chosen,replacing,experiment));
                if(!experiment)confirm.setNeutralButton("Add to queue",(d,w)->queuePreview(preview,chosen));
                confirm.show();
            });
        });
    }
    private void installPreview(Preview preview,AutoFaceSync.Match chosen,boolean replacing,boolean experiment){
        Uri destination=gameTree;DirectInstaller.FaceScan snapshot=scan;
        work("Installing exactly the inspected face…",()->{
            DirectInstaller direct=installer();String report=direct.installInspectedFace(destination,chosen,preview.bytes,history(),replacing);
            DirectInstaller.FaceScan refreshed=null;if(snapshot!=null)try{refreshed=direct.refreshFaces(snapshot);}catch(IOException ignored){}
            return new AbstractMap.SimpleImmutableEntry<>(report,refreshed);
        },result->{
            if(!experiment)rememberName(preview,chosen.player.name);
            lastInstallLog=result.getKey();invalidateScan();scan=result.getValue();if(scan!=null&&pack!=null)indexed.put(pack,scan);render(lastInstallLog);if(!experiment)refreshIdentityEvidence();
        });
    }
    private void queuePreview(Preview preview,AutoFaceSync.Match chosen){
        if(queue.containsKey(chosen.player.face)){status.setText("That target is already queued. Remove it before choosing another file.");return;}
        long size=preview.bytes.length;for(Queued q:queue.values()){size+=q.match.source.size;if(Arrays.equals(q.sha,preview.sha)){status.setText("The same face is already queued.");return;}}
        if(queue.size()>=20||size>256L*1024*1024){status.setText("Queue limit: 20 faces or 256 MiB. Install the current queue first.");return;}
        work("Staging exact inspected bytes…",()->{
            File dir=new File(getCacheDir(),"face_queue");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create queue folder.");
            if(dir.getUsableSpace()<preview.bytes.length+8L*1024*1024)throw new IOException("Not enough temporary storage for the queue.");
            File f=File.createTempFile("face-",".iff",dir);
            try(FileOutputStream out=new FileOutputStream(f)){out.write(preview.bytes);out.getFD().sync();}
            catch(IOException e){f.delete();throw e;}
            return new Queued(chosen,f,preview.sha);
        },q->{
            queue.put(chosen.player.face,q);rememberName(preview,chosen.player.name);
            render(chosen.player.name+" queued. "+queue.size()+" ready for review.");
            if(preview.position>=0&&preview.position+1<preview.sequence.size()&&scan==preview.snapshot)inspectPackFace(preview.snapshot,preview.sequence.get(preview.position+1),preview.sequence);
        });
    }
    private void reviewQueue(){
        List<Queued> jobs=new ArrayList<>(queue.values());if(jobs.isEmpty())return;
        List<String> rows=new ArrayList<>();for(Queued q:jobs)rows.add(q.match.player.name+" • "+q.match.source.basename()+" → "+q.match.filename());
        String note=String.join("\n",rows)+"\n\nMissing-only. Close the game first. Each copy is checked against the exact inspected bytes, with its own undo receipt.";
        new AlertDialog.Builder(this).setTitle("Install "+jobs.size()+" queued faces?").setMessage(note).setNegativeButton("Close",null)
            .setNeutralButton("Edit queue",(d,w)->{List<String> options=new ArrayList<>();options.add("Clear entire queue");options.addAll(rows);choose("Remove from queue",options,i->{if(i==0)clearQueue();else{Queued q=jobs.get(i-1);queue.remove(q.match.player.face);q.file.delete();}render("Queue updated.");});})
            .setPositiveButton("Install queue",(d,w)->installQueue(jobs)).show();
    }
    private void installQueue(List<Queued> jobs){
        Uri destination=gameTree;DirectInstaller.FaceScan snapshot=scan;
        work("Installing inspected face queue…",()->{
            DirectInstaller direct=installer();List<Integer> done=new ArrayList<>();StringBuilder report=new StringBuilder();
            for(Queued q:jobs){
                try{
                    if(q.file.length()!=q.match.source.size||q.file.length()>FaceSync.MAX_FACE_BYTES)throw new IOException("Staged face is missing or changed size.");
                    byte[] bytes=java.nio.file.Files.readAllBytes(q.file.toPath());
                    if(!Arrays.equals(FaceHistory.sha(bytes),q.sha))throw new IOException("Staged face changed.");
                    direct.installInspectedFace(destination,q.match,bytes,history(),false);
                    done.add(q.match.player.face);report.append(q.match.player.name).append(" — verified\n");progress("Installed "+done.size()+" / "+jobs.size()+" faces");
                }catch(Exception e){report.append("Stopped: ").append(e.getMessage());break;}
            }
            return new AbstractMap.SimpleImmutableEntry<>(done,report.toString());
        },result->{
            for(int id:result.getKey()){Queued q=queue.remove(id);if(q!=null)q.file.delete();}
            lastInstallLog=result.getValue();scan=null;render(result.getKey().size()+" verified installation(s). "+queue.size()+" still queued.");
            refreshSnapshot(snapshot);
        });
    }
    private void refreshSnapshot(DirectInstaller.FaceScan snapshot){
        if(snapshot==null)return;
        work("Refreshing installed face list…",()->installer().refreshFaces(snapshot),value->{scan=value;if(pack!=null)indexed.put(pack,value);render("Face inventory refreshed. See history to undo changes.");});
    }
    private void showHistory(){
        if(gameTree==null)return;Uri folder=gameTree;
        work("Loading installation history…",()->history().entries(folder.toString()),entries->{
            if(entries.isEmpty()){status.setText("No reversible installations recorded for this game folder yet.");return;}
            List<String> labels=new ArrayList<>();for(FaceHistory.Entry e:entries)labels.add(e.label());
            choose("Undo / restore a face",labels,i->{
                FaceHistory.Entry entry=entries.get(i);AlertDialog.Builder confirm=new AlertDialog.Builder(this).setTitle(entry.label()).setMessage("Close NBA 2K14 first. Undo verifies the currently installed face checksum and will refuse to overwrite or remove a file changed outside the app. Backups are stored inside app data; export an original before uninstalling.").setNegativeButton("Cancel",null).setPositiveButton("Undo change",(d,w)->{
                    DirectInstaller.FaceScan snapshot=scan;
                    work("Verifying and undoing face installation…",()->{history().undo(folder.toString(),entry,installer().faceAccess(folder));return true;},ok->{scan=null;render("Undo verified for "+entry.name+".");refreshSnapshot(snapshot);});
                });
                if(entry.replaced)confirm.setNeutralButton("Export original",(d,w)->{
                    exportBackup=entry;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/octet-stream");intent.putExtra(Intent.EXTRA_TITLE,"png"+entry.id+".iff");intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);startActivityForResult(intent,8);
                });
                confirm.show();
            });
        });
    }
    private void saveOriginal(Uri uri){
        FaceHistory.Entry entry=exportBackup;exportBackup=null;if(entry==null)return;
        work("Exporting verified original backup…",()->{
            byte[] bytes=history().backup(entry);
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Backup destination unavailable.");out.write(bytes);out.flush();}
            if(!Arrays.equals(bytes,read(uri,(int)FaceSync.MAX_FACE_BYTES)))throw new IOException("Exported backup did not verify.");
            return display(uri);
        },name->render("Original backup exported: "+name));
    }
    private String rosterTeam(FaceSync.Player p){return p.team.isEmpty()?"No current NBA team":p.team;}
    private void lookupPlayer(){
        if(target==null){status.setText("Choose a roster first.");return;}
        if(sources.size()>1&&!indexed.isEmpty()){lookupLibrary();return;}
        final Uri game=gameTree;final DirectInstaller.FaceScan snapshot=scan;
        work("Comparing every roster name with the pack index…",()->{
            Set<Integer> ids=game==null?null:installer().inspectFaceIds(game);
            AutoFaceSync.Plan coverage=snapshot==null?null:AutoFaceSync.plan(target,snapshot.catalog,Collections.emptySet(),true,manual);
            return FacePlayerLookup.rows(target,ids,coverage,all,snapshot==null?null:snapshot.catalog);
        },rows->{status.setText("Search any player name, regardless of installed state.");showPlayerLookup(rows);});
    }
    private void lookupLibrary(){
        final List<PackSource> searched=new ArrayList<>();final List<DirectInstaller.FaceScan> snapshots=new ArrayList<>();
        for(PackSource p:sources.values()){DirectInstaller.FaceScan found=indexed.get(p.uri);if(found!=null){searched.add(p);snapshots.add(found);}}
        final Uri game=gameTree;
        work("Searching player names across "+searched.size()+" independent pack indexes…",()->{
            FaceLibrary.Stats stats=reconcileLibrary(snapshots);
            List<FacePack.Catalog> catalogs=new ArrayList<>();for(DirectInstaller.FaceScan snapshot:snapshots)catalogs.add(snapshot.catalog);
            Set<Integer> installed=game==null?null:installer().inspectFaceIds(game);
            return new AbstractMap.SimpleImmutableEntry<>(stats,FaceLibrary.lookup(target,installed,all,catalogs));
        },result->{
            libraryStats=result.getKey();
            List<FaceLibrary.Player> rows=result.getValue();
            List<String> labels=new ArrayList<>();for(FaceLibrary.Player row:rows)labels.add(row.title());
            choose("Search "+searched.size()+" indexed packs"+(libraryComplete?"":" (partial scan)"),labels,i->{
                FaceLibrary.Player player=rows.get(i);List<String> names=new ArrayList<>();
                for(int j=0;j<searched.size();j++){FacePlayerLookup.Row row=player.results.get(j);names.add(searched.get(j).name+"\n"+(row==null?"No usable match identified":row.packStatus));}
                choose(player.base.player.name+" • pack results",names,j->{
                    FacePlayerLookup.Row row=player.results.get(j);if(row==null)return;
                    activate(searched.get(j),()->{render("Reviewing "+packName);showPlayerDetail(row,()->{});});
                });
            });
        });
    }
    private void showPlayerLookup(List<FacePlayerLookup.Row> rows){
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
            showPlayerDetail(row,dialog::dismiss);
        });
        dialog.show();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    private void showPlayerDetail(FacePlayerLookup.Row row,Runnable dismissSearch){
        AlertDialog.Builder detail=new AlertDialog.Builder(this).setTitle(row.player.name).setMessage(row.details()).setNegativeButton("Back to search",null);
        DirectInstaller.FaceScan snapshot=scan;
        if(gameTree!=null&&snapshot!=null&&row.match!=null&&row.inScope&&!row.ambiguous&&row.fileStatus.equals("Face file missing")&&!snapshot.installed.contains(row.player.face)&&row.match.kind!=AutoFaceSync.Kind.ID_ONLY&&(snapshot.central==null||snapshot.central.differences(snapshot.catalog)<=0))
            detail.setPositiveButton("Install this face",(d,w)->{dismissSearch.run();confirm(Collections.singletonList(row.match));});
        if(snapshot!=null){
            List<FacePack.Asset> candidates=new ArrayList<>(row.candidates);
            if(row.match!=null&&!candidates.contains(row.match.source))candidates.add(row.match.source);
            if(!candidates.isEmpty())detail.setNeutralButton("Inspect pack face",(d,w)->{dismissSearch.run();selectPreview(snapshot,candidates,new ArrayList<>(candidates));});
        }
        detail.show();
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
        clearQueue();lastInstallLog=null;clearScans();render("Selecting roster…");work("Reading roster…",()->{
            String name=display(uri);if(!name.toLowerCase(Locale.ROOT).endsWith(".ros"))throw new IllegalArgumentException("Select a .ROS roster.");
            return new AbstractMap.SimpleImmutableEntry<>(name,FaceSync.roster(CareerEngine.parse(read(uri,CareerEngine.MAX_FILE_SIZE),false)));
        },result->{target=result.getValue();targetName=result.getKey();new RememberedInputs(this).remember(RememberedInputs.ROSTER,uri);render("Roster verified.");});
    }
    private void scan(boolean force){
        if(target==null||sources.isEmpty()){status.setText("Choose your roster and at least one face pack first. Game folder is optional for availability checks.");return;}
        clearScans();render("Preparing scan…");
        final List<PackSource> list=new ArrayList<>(sources.values());final boolean hash=deepHash;final Uri game=gameTree;
        work("Scanning selected packs — large packs may take a few minutes.",()->{
            LinkedHashMap<Uri,DirectInstaller.FaceScan> done=new LinkedHashMap<>();Map<Uri,String> errors=new LinkedHashMap<>();int entries=0;
            for(int i=0;i<list.size();i++){
                if(Thread.currentThread().isInterrupted())throw new IOException("Scan cancelled.");
                PackSource p=list.get(i);String prefix="Pack "+(i+1)+"/"+list.size()+" • "+p.name+"\n";progress(prefix+"Preparing…");
                try{
                    DirectInstaller.FaceScan result=installer().scanFaces(game,p.uri,p.zip,msg->progress(prefix+msg),p.zip?packCache(p.uri):null,force,hash&&!p.zip);
                    if(result.central!=null&&result.central.differences(result.catalog)>0)throw new IOException("ZIP directory differs from scanned entries.");
                    if(entries+result.catalog.inventory.size()>FaceLibrary.MAX_INDEX_ENTRIES)throw new IOException("Combined index exceeds 80,000 entries. Select fewer packs.");
                    entries+=result.catalog.inventory.size();done.put(p.uri,result);
                }catch(Exception e){errors.put(p.uri,e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
            }
            progress("Reconciling exact player names and duplicate checksums…");
            return new ScanBatch(done,errors,reconcileLibrary(done.values()));
        },batch->{
            indexed.putAll(batch.done);scanErrors.putAll(batch.errors);libraryStats=batch.stats;libraryComplete=batch.errors.isEmpty();
            if(!indexed.isEmpty()){if(!indexed.containsKey(pack))setActive(sources.get(indexed.keySet().iterator().next()));scan=indexed.get(pack);persistPacks();}
            render(indexed.size()+" of "+list.size()+" packs indexed. "+(libraryComplete?"Search players or review the active pack.":"Some packs could not be scanned; search coverage is incomplete."));
        });
    }
    private static final class ScanBatch{
        final Map<Uri,DirectInstaller.FaceScan> done;final Map<Uri,String> errors;final FaceLibrary.Stats stats;
        ScanBatch(Map<Uri,DirectInstaller.FaceScan> done,Map<Uri,String> errors,FaceLibrary.Stats stats){this.done=done;this.errors=errors;this.stats=stats;}
    }
    private void confirm(List<AutoFaceSync.Match> selected){
        DirectInstaller.FaceScan source=scan;if(source==null||gameTree==null){status.setText("Choose the game folder and scan again before installing.");return;}
        try{
            FaceSync.requireSpace(AutoFaceSync.bytes(selected),source.available);
            if(source.central!=null&&source.central.differences(source.catalog)>0)throw new IOException("ZIP index incomplete. Scan again.");
            AutoFaceSync.Plan current=plan();
            for(AutoFaceSync.Match requested:selected){
                boolean valid=false;for(AutoFaceSync.Match supported:current.matches)if(supported.player.face==requested.player.face&&supported.source==requested.source&&supported.kind==requested.kind){valid=true;break;}
                if(!valid)throw new IOException("Match changed or is no longer eligible. Review the active pack again.");
            }
        }catch(Exception e){status.setText(e.getMessage());return;}
        int ids=0,pv=0,co=0;for(AutoFaceSync.Match m:selected){if(m.kind==AutoFaceSync.Kind.ID_ONLY)ids++;if(m.kind==AutoFaceSync.Kind.PREVIEW_PATTERN)pv++;if(m.kind==AutoFaceSync.Kind.COMMUNITY)co++;}
        new AlertDialog.Builder(this).setTitle("Install missing cyberfaces?").setMessage(selected.size()+" faces, "+String.format(Locale.ROOT,"%.1f MiB",AutoFaceSync.bytes(selected)/1048576.0)+". "+(ids>0?ids+" based on matching numeric IDs, not verified names. ":"")+(pv>0?pv+" inferred from named previews and ID patterns (not visually verified). Confirm only if you accept these matches. ":"")+(co>0?co+" imported community checksum match(es) — confirm these names yourself. ":"")+"Close NBA 2K14 first. "+(source.available<0?"Free space could not be checked. ":"")+"No existing files will be overwritten. Face/body compatibility depends on the selected IFF and roster; the roster is not edited.").setNegativeButton("Cancel",null).setPositiveButton("Install",(d,w)->work("Copying selected faces. Keep the app open…",()->{
            DirectInstaller direct=installer();String report=direct.installFaces(source,selected,this::progress,history());
            DirectInstaller.FaceScan refreshed=null;try{refreshed=direct.refreshFaces(source);}catch(IOException ignored){}
            return new AbstractMap.SimpleImmutableEntry<>(report,refreshed);
        },result->{lastInstallLog=result.getKey();invalidateScan();scan=result.getValue();if(scan!=null&&pack!=null)indexed.put(pack,scan);render(lastInstallLog.split("\n",2)[0]+" Check any player by name above.");})).show();
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();if(code==5){saveReport(u);return;}if(code==6){inspectStandalone(u);return;}if(code==7){saveMissing(u);return;}if(code==8){saveOriginal(u);return;}if(code==9){importIdentities(u);return;}if(code==10){exportIdentities(u);return;}if(code==13){saveLibraryReport(u);return;}
        if(code==1)loadRoster(u);
        else if(code==2||code==11){
            work("Checking ZIP filename…",()->{String name=display(u);if(!name.toLowerCase(Locale.ROOT).endsWith(".zip"))throw new IllegalArgumentException("Choose a ZIP file; RAR/7z need extraction or repacking.");return name;},name->addPack(u,name,true,code==2));
        }else if(code==3||code==12){addPack(u,android.provider.DocumentsContract.getTreeDocumentId(u),false,code==3);}
        else if(code==4){lastInstallLog=null;clearQueue();clearScans();render("Checking game folder…");work("Checking game folder…",()->installer().validateGame(u),s->{rememberGame(u,data);gameName=s;render("Game folder verified.");});}

    }
}
