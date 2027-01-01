package com.cpfilmz.careercreator;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int BG=0xff100f13, PANEL=0xff1c1a20, BORDER=0xff39343d, TEXT=0xfffaf7f9,
        MUTED=0xffbcb4be, ACCENT=0xffff6b78, ACCENT_INK=0xffffffff, AMBER=0xffffce87, ERROR=0xffffaaa2,
        PRIMARY=0xffc9213d, SECONDARY=0xff29262e, SUCCESS=0xfff4d5d8;
    private static final String AUTOSAVE_SETUP = "ONE-TIME SETUP BEFORE YOUR FIRST GAME: In NBA 2K14, load the generated career, save it under a NEW unused name using the in-game Save As option, exit MyCareer and reload that new save. This workaround made autosave retain progression in the tested careers. You should not need a new file after every game. Keep the original until you confirm the next opponent, record and stats survive autosave and reload.";
    private static final String SLAM_SAVE_AS = "If using SLAM: make sure SLAM is loaded. After Save As, if animations are missing, close NBA 2K14 and use Copy SLAM INIs to Save As name in Career diagnostics & SLAM. It copies matching existing INIs to the exact new CMG name without overwriting. If the game folder is not exposed, see How to use for manual copying.";
    private static String firstGameSetup(boolean slam){return AUTOSAVE_SETUP+(slam?"\n\n"+SLAM_SAVE_AS:"");}
    private static final int PICK_ROSTER=101,PICK_CAREER=102,SAVE_CAREER=103,PICK_SIG=104,PICK_GOTO=105,PICK_SAVE_TREE=106,PICK_GAME_TREE=107,PICK_HEALTH=108,PICK_EARLIER_HEALTH=109,PICK_BATCH_FOLDER=110,PICK_ATTACH_BATCH=111,PAGE=24;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private CareerEngine.Save roster,career;
    private CareerEngine.Player picked;
    private CareerEngine.Candidate target;
    private CareerEngine.Compatibility compatibility;
    private CareerEngine.Output pending;
    private SlamAnimations.Export pendingExport;
    private boolean pendingHybrid;
    private SlamAnimations.MapFile sigMap,gotoMap;
    private Uri sigUri,gotoUri;
    private String rosterFilename,exportedMime="application/octet-stream";
    private Uri rosterUri,careerUri,exportedUri,savesTree,gameTree;
    private SaveHealth.Report healthReport;
    private String inspectedName,lastExportedCareer;
    private Button inspectButton,compareButton,aliasButton;
    private TextView healthStatus,aliasStatus;
    private RememberedInputs memory;
    private Switch rememberSwitch;
    private Button forgetInputs,queueButton,batchButton,clearBatch,attachBatchButton,jumpBatchButton;
    private EditText customName;
    private TextView rememberedStatus,batchStatus;
    private LinearLayout batchRows,batchPanel;
    private final List<CareerBatch.Entry> queue=new ArrayList<>();
    private CareerBatch.Mode pendingBatchMode;
    private boolean restoring=false;
    private TextView rosStatus,cmgStatus,compatStatus,selectedName,selectedInfo,validation,resultStatus,listCount;
    private Button rosButton,cmgButton,generate,previous,next,shareButton,sigButton,gotoButton,findAnimationsButton;
    private Switch slamSwitch;
    private Button savesFolderButton,gameFolderButton,forgetFolders,exportInstead,installerZipButton;
    private TextView savesFolderStatus,gameFolderStatus;
    private LinearLayout slamInputs;
    private TextView sigStatus,gotoStatus;
    private EditText search;
    private Spinner teamFilter;
    private LinearLayout resultRows, details;
    private ProgressBar busyBar;
    private ScrollView scroller;
    private boolean busy=false, suppressFilter=false;
    private volatile boolean destroyed=false;
    private int page=0;
    private final List<String> filterLabels=new ArrayList<>();
    private final List<Integer> filterIds=new ArrayList<>();

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        memory=new RememberedInputs(this);buildUI();
        restoreFolders();refreshAll();renderBatch();restoreInputs();
    }
    @Override protected void onResume(){
        super.onResume();
        if(memory==null||busy)return;
        String saved=getSharedPreferences("install_folders",MODE_PRIVATE).getString("game",null);
        Uri selected=saved==null?null:Uri.parse(saved);
        if(!persisted(selected))selected=null;
        if(!Objects.equals(selected,gameTree)){
            gameTree=selected;
            if(sigUri==null){sigMap=null;memory.setAuto(RememberedInputs.SIG,false);sigStatus.setText("Find matching INIs for the selected game folder.");sigStatus.setTextColor(MUTED);}
            if(gotoUri==null){gotoMap=null;memory.setAuto(RememberedInputs.GOTO,false);gotoStatus.setText("Find matching INIs for the selected game folder.");gotoStatus.setTextColor(MUTED);}
            refreshFolderControls();refreshSelected();refreshAnimationControls();
        }
    }
    @Override protected void onDestroy(){destroyed=true;worker.shutdownNow();super.onDestroy();}
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int fill,int stroke,int radius){
        GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(1),stroke);return g;
    }
    private StateListDrawable focusBg(int fill,int stroke){
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},rounded(fill,ACCENT,12));
        d.addState(new int[]{android.R.attr.state_pressed},rounded(0xff512337,ACCENT,12));
        d.addState(new int[]{},rounded(fill,stroke,12));return d;
    }
    private TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setLineSpacing(dp(2),1f);return t;
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout horizontal(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void add(LinearLayout parent,View v,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(bottom);parent.addView(v,p);
    }
    private Button action(String text,boolean primary){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);b.setMinHeight(dp(48));
        b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setTextColor(primary?ACCENT_INK:TEXT);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setBackground(focusBg(primary?PRIMARY:SECONDARY,primary?ACCENT:BORDER));
        b.setFocusable(true);return b;
    }
    private LinearLayout panel(){
        LinearLayout l=vertical();l.setPadding(dp(16),dp(16),dp(16),dp(16));l.setBackground(rounded(PANEL,BORDER,16));return l;
    }
    private void buildUI(){
        LinearLayout root=vertical();root.setBackgroundColor(BG);
        // Original typographic compatibility mark, not the official game logo.
        LinearLayout top=vertical();top.setPadding(dp(20),dp(15),dp(20),dp(17));
        GradientDrawable banner=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xff471326,0xff25131f,0xff16141a});banner.setCornerRadius(dp(18));
        banner.setStroke(dp(1),0xff633042);
        top.setBackground(banner);
        LinearLayout identity=horizontal();
        TextView gameMark=label("NBA 2K14",26,TEXT,true);
        gameMark.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        gameMark.setLetterSpacing(.06f);
        gameMark.setPadding(0,0,dp(6),0);
        identity.addView(gameMark,new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label("v2.2.1 RC1",12,TEXT,true);version.setPadding(dp(10),dp(6),dp(10),dp(6));
        version.setBackground(rounded(0xff54243a,0xff87455b,8));identity.addView(version);
        add(top,identity,5);
        View stripe=new View(this);stripe.setBackgroundColor(ACCENT);
        LinearLayout.LayoutParams stripeParams=new LinearLayout.LayoutParams(dp(46),dp(3));stripeParams.bottomMargin=dp(9);
        top.addView(stripe,stripeParams);
        TextView title=label("MyCareer Creator",25,TEXT,true);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        add(top,title,3);
        top.addView(label("PC roster & career saves  •  Offline",13,MUTED,false));
        LinearLayout.LayoutParams topParams=new LinearLayout.LayoutParams(-1,-2);
        topParams.bottomMargin=dp(12);
        busyBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);busyBar.setIndeterminate(true);busyBar.setVisibility(View.GONE);
        root.addView(busyBar,new LinearLayout.LayoutParams(-1,dp(3)));
        scroller=new ScrollView(this);scroller.setFillViewport(true);scroller.setClipToPadding(false);
        LinearLayout body=vertical();body.setPadding(dp(16),dp(6),dp(16),dp(22));scroller.addView(body);body.addView(top,topParams);
        root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout guide=panel();
        LinearLayout guideLine=horizontal();
        LinearLayout guideText=vertical();
        add(guideText,label("New here?",17,TEXT,true),2);
        guideText.addView(label("Start with the step-by-step setup guide.",13,MUTED,false));
        guideLine.addView(guideText,new LinearLayout.LayoutParams(0,-2,1));
        Button guideOpen=action("How to use",false);
        LinearLayout.LayoutParams guideButtonParams=new LinearLayout.LayoutParams(-2,-2);
        guideButtonParams.leftMargin=dp(8);guideLine.addView(guideOpen,guideButtonParams);
        guideOpen.setOnClickListener(v->showGuide());
        add(guide,guideLine,0);add(body,guide,12);

        LinearLayout toolkit=panel();
        add(toolkit,label("Career toolkit",19,TEXT,true),6);
        Button editorButton=action("Open Career Editor",true);editorButton.setOnClickListener(v->{if(!busy)startActivity(new Intent(this,EditorActivity.class));});add(toolkit,editorButton,8);
        Button faceButton=action("FaceScan Auto Sync",true);faceButton.setOnClickListener(v->{if(!busy)startActivity(new Intent(this,FaceSyncActivity.class));});add(toolkit,faceButton,8);
        Button backupButton=action("Backup & Restore",true);backupButton.setOnClickListener(v->{if(!busy)startActivity(new Intent(this,BackupActivity.class));});add(toolkit,backupButton,8);
        add(body,toolkit,12);

        LinearLayout inputs=panel();
        add(inputs,label("Import files",19,TEXT,true),4);
        add(inputs,label("Choose your roster and a disposable career made from the same roster that has completed one NBA game.",13,MUTED,false),12);
        rosButton=action("Choose roster (.ROS)",false);rosButton.setOnClickListener(v->openFile(PICK_ROSTER));add(inputs,rosButton,4);
        rosStatus=label("No roster imported",13,MUTED,false);add(inputs,rosStatus,12);
        cmgButton=action("Choose career template (.CMG)",false);cmgButton.setOnClickListener(v->openFile(PICK_CAREER));add(inputs,cmgButton,4);
        cmgStatus=label("No template imported",13,MUTED,false);add(inputs,cmgStatus,8);
        compatStatus=label("",13,MUTED,false);add(inputs,compatStatus,8);
        rememberSwitch=new Switch(this);rememberSwitch.setText("Remember imported files");rememberSwitch.setTextColor(TEXT);rememberSwitch.setChecked(memory.enabled());add(inputs,rememberSwitch,4);
        rememberedStatus=label("Keeps Android file access for your next launch. Files stay where you selected them.",12,MUTED,false);add(inputs,rememberedStatus,6);
        forgetInputs=action("Forget remembered files",false);forgetInputs.setOnClickListener(v->{memory.clearAll();rememberedStatus.setText("Forgot saved file links. Current imports remain available this session.");});add(inputs,forgetInputs,0);
        rememberSwitch.setOnCheckedChangeListener((v,on)->{
            if(busy||restoring)return;
            memory.setEnabled(on);
            if(on){
                if(rosterUri!=null)memory.remember(RememberedInputs.ROSTER,rosterUri);
                if(careerUri!=null)memory.remember(RememberedInputs.CAREER,careerUri);
                if(sigUri!=null)memory.remember(RememberedInputs.SIG,sigUri);else if(sigMap!=null)memory.setAuto(RememberedInputs.SIG,true);
                if(gotoUri!=null)memory.remember(RememberedInputs.GOTO,gotoUri);else if(gotoMap!=null)memory.setAuto(RememberedInputs.GOTO,true);
                memory.setSlam(slamEnabled());
                rememberedStatus.setText("Remembering supported file links. Re-select any file Android won't retain.");
            }else rememberedStatus.setText("File links removed. Current imports remain available this session.");
        });
        add(body,inputs,12);

        LinearLayout animations=panel();
        add(animations,label("Animation compatibility",19,TEXT,true),6);
        slamSwitch=new Switch(this);slamSwitch.setText("Use SLAM custom animations");slamSwitch.setTextColor(TEXT);
        slamSwitch.setTextSize(15);slamSwitch.setChecked(memory.slam());add(animations,slamSwitch,6);
        add(animations,label("Optional. Leave off for standard or vanilla NBA 2K14. With SLAM, import the matching roster INIs.",13,MUTED,false),6);
        slamInputs=vertical();
        findAnimationsButton=action("Find matching INIs in game folder",false);findAnimationsButton.setOnClickListener(v->findAnimations());add(slamInputs,findAnimationsButton,8);
        sigButton=action("Choose SigExt roster INI",false);sigButton.setOnClickListener(v->openFile(PICK_SIG));add(slamInputs,sigButton,4);
        sigStatus=label("Not imported",13,MUTED,false);add(slamInputs,sigStatus,10);
        gotoButton=action("Choose GotoShotExt roster INI",false);gotoButton.setOnClickListener(v->openFile(PICK_GOTO));add(slamInputs,gotoButton,4);
        gotoStatus=label("Not imported",13,MUTED,false);add(slamInputs,gotoStatus,6);
        add(slamInputs,label("Import one or both files. With a game folder selected, INIs can be installed automatically. SLAM must already be installed in the game.",13,MUTED,false),0);
        slamInputs.setVisibility(slamSwitch.isChecked()?View.VISIBLE:View.GONE);add(animations,slamInputs,0);add(body,animations,12);
        slamSwitch.setOnCheckedChangeListener((v,on)->{slamInputs.setVisibility(on?View.VISIBLE:View.GONE);if(!restoring)memory.setSlam(on);clearExport();refreshSelected();refreshAnimationControls();});

        LinearLayout install=panel();
        add(install,label("Direct install",19,TEXT,true),4);
        add(install,label("Winlator / Android: select your NBA 2K14 game folder once. With SLAM enabled, the app installs animation INIs there and exports only the CMG. Transfer that one file inside your Windows container. Keep NBA 2K14 closed.",13,MUTED,false),10);
        gameFolderButton=action("Choose NBA 2K14 game folder",false);gameFolderButton.setOnClickListener(v->openFolder(PICK_GAME_TREE));add(install,gameFolderButton,4);
        gameFolderStatus=label("Optional for SLAM, FaceScan Sync and backups",13,MUTED,false);add(install,gameFolderStatus,8);
        savesFolderButton=action("Choose accessible Saves folder (optional)",false);savesFolderButton.setOnClickListener(v->openFolder(PICK_SAVE_TREE));add(install,savesFolderButton,4);
        savesFolderStatus=label("Not configured — skip if hidden",13,MUTED,false);add(install,savesFolderStatus,9);
        forgetFolders=action("Forget saved folders",false);forgetFolders.setOnClickListener(v->{forgetFolders();refreshSelected();});add(install,forgetFolders,4);
        add(install,label("Full direct install is available only if Android exposes AppData/Roaming/2K Sports/NBA 2K14/Saves. Otherwise leave Saves unconfigured. A ZIP fallback is also available.",13,MUTED,false),0);
        add(body,install,12);

        LinearLayout tools=panel();
        add(tools,label("Career diagnostics & SLAM",19,TEXT,true),6);
        add(tools,label("Check any career without changing your imported template or creating another save.",13,MUTED,false),8);
        inspectButton=action("Inspect career (.CMG)",false);inspectButton.setOnClickListener(v->openFile(PICK_HEALTH));add(tools,inspectButton,4);
        healthStatus=label("Checks the file structure, checksum, player, team and stored progress.",13,MUTED,false);add(tools,healthStatus,7);
        compareButton=action("Compare with earlier career save",false);compareButton.setOnClickListener(v->openFile(PICK_EARLIER_HEALTH));add(tools,compareButton,12);
        add(tools,label("SLAM Save As helper",16,TEXT,true),4);
        add(tools,label("Close the game. Copy the original career's animation INIs to its new in-game filename. No roster or template import is needed.",13,MUTED,false),6);
        aliasButton=action("Copy SLAM INIs to Save As name",false);aliasButton.setOnClickListener(v->showAliasDialog());add(tools,aliasButton,4);
        aliasStatus=label("Select the game folder above to enable this tool.",13,MUTED,false);add(tools,aliasStatus,0);
        add(body,tools,12);

        LinearLayout choose=panel();
        add(choose,label("Pick your player",19,TEXT,true),10);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(TEXT);search.setHintTextColor(MUTED);
        search.setHint("Search name, team, face ID or slot");search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);search.setSelectAllOnFocus(false);
        search.setPadding(dp(12),dp(12),dp(12),dp(12));search.setBackground(focusBg(BG,BORDER));add(choose,search,9);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int count){page=0;renderPlayers();}
            public void afterTextChanged(Editable e){}
        });
        search.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){hideKeyboard();return true;}return false;});
        teamFilter=new Spinner(this,Spinner.MODE_DROPDOWN);teamFilter.setBackground(focusBg(SECONDARY,BORDER));
        teamFilter.setPadding(dp(8),0,dp(8),0);teamFilter.setMinimumHeight(dp(45));add(choose,teamFilter,9);
        teamFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){if(!suppressFilter){page=0;renderPlayers();}}public void onNothingSelected(AdapterView<?> p){}
        });
        listCount=label("Import a roster to browse players.",13,MUTED,false);add(choose,listCount,4);
        resultRows=vertical();add(choose,resultRows,6);
        LinearLayout pager=horizontal();
        previous=action("‹ Previous",false);next=action("Next ›",false);previous.setOnClickListener(v->{page--;renderPlayers();});next.setOnClickListener(v->{page++;renderPlayers();});
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);left.rightMargin=dp(6);pager.addView(previous,left);pager.addView(next,new LinearLayout.LayoutParams(0,-2,1));add(choose,pager,0);
        add(body,choose,12);

        details=panel();add(details,label("Create single save",19,TEXT,true),4);add(details,label("This section exports only the selected player. For multiple players, add each to the batch.",13,MUTED,false),8);
        selectedName=label("Select a player",22,TEXT,true);add(details,selectedName,3);
        selectedInfo=label("Their roster team, face ID and player slot will appear here.",14,MUTED,false);add(details,selectedInfo,10);
        validation=label("",13,MUTED,false);add(details,validation,10);
        add(details,label("Custom filename (optional)",14,TEXT,true),4);
        customName=new EditText(this);customName.setSingleLine(true);customName.setTextColor(TEXT);customName.setHintTextColor(MUTED);customName.setHint("Default: player surname");
        customName.setPadding(dp(12),dp(8),dp(12),dp(8));customName.setBackground(focusBg(BG,BORDER));add(details,customName,8);
        add(details,label("Letters, numbers, underscores or hyphens. .CMG is added automatically.",12,MUTED,false),8);
        generate=action("Generate MyCareer save",true);generate.setOnClickListener(v->confirmGenerate(directReady(),false,hybridReady()));add(details,generate,8);
        queueButton=action("Add player to batch",false);queueButton.setOnClickListener(v->addToBatch());add(details,queueButton,4);
        jumpBatchButton=action("Open batch queue",false);jumpBatchButton.setOnClickListener(v->scroller.smoothScrollTo(0,batchPanel.getTop()));add(details,jumpBatchButton,8);
        exportInstead=action("Export instead",false);exportInstead.setOnClickListener(v->confirmGenerate(false));add(details,exportInstead,8);
        installerZipButton=action("Export Windows installer ZIP",false);installerZipButton.setOnClickListener(v->confirmGenerate(false,true));add(details,installerZipButton,8);
        resultStatus=label("",13,MUTED,false);add(details,resultStatus,8);
        shareButton=action("Share generated save",false);shareButton.setVisibility(View.GONE);shareButton.setOnClickListener(v->share());
        add(details,shareButton,0);add(body,details,12);
        batchPanel=panel();add(batchPanel,label("Batch creation",19,TEXT,true),4);
        add(batchPanel,label("Select players and tap Add player to batch. One shared template, up to "+CareerBatch.LIMIT+" careers. Tap a queued player to open Create single save. The batch exports only the players listed here.",13,MUTED,false),8);
        batchRows=vertical();add(batchPanel,batchRows,8);
        batchButton=action("Export queued careers",true);batchButton.setOnClickListener(v->chooseBatchMode());add(batchPanel,batchButton,6);
        clearBatch=action("Clear queue",false);clearBatch.setOnClickListener(v->{queue.clear();renderBatch();renderPlayers();});add(batchPanel,clearBatch,6);
        add(batchPanel,label("Already exported without SLAM?",15,TEXT,true),4);
        add(batchPanel,label("After enabling SLAM, choose the untouched CMGs from your earlier batch. Install matching INIs for every selected file without regenerating careers.",13,MUTED,false),6);
        attachBatchButton=action("Add SLAM to existing CMGs",false);attachBatchButton.setOnClickListener(v->chooseAttachFiles());add(batchPanel,attachBatchButton,8);
        batchStatus=label("",13,MUTED,false);add(batchPanel,batchStatus,0);add(body,batchPanel,12);
        add(body,label("Use a disposable template. Career progress and normal coach decisions are preserved; your player can work toward the starting lineup. Cross-team conversion is experimental and the original created MyPlayer may remain. Unofficial utility. No game files or mods included.",12,MUTED,false),0);
        LinearLayout jump=horizontal();
        final View[] sections={inputs,choose,batchPanel,tools};String[] navNames={"Files","Players","Batch","Tools"};
        for(int i=0;i<navNames.length;i++){
            final View section=sections[i];Button b=action(navNames[i],false);b.setTextSize(12);b.setPadding(dp(4),dp(8),dp(4),dp(8));
            b.setOnClickListener(v->{hideKeyboard();scroller.smoothScrollTo(0,section.getTop());});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);if(i<navNames.length-1)lp.rightMargin=dp(4);jump.addView(b,lp);
        }
        LinearLayout.LayoutParams jp=new LinearLayout.LayoutParams(-1,-2);jp.bottomMargin=dp(12);body.addView(jump,1,jp);
        setContentView(root);
    }
    private void guideStep(LinearLayout box,String heading,String description){
        add(box,label(heading,17,TEXT,true),4);
        add(box,label(description,14,MUTED,false),17);
    }
    private void showGuide(){
        hideKeyboard();
        ScrollView scroll=new ScrollView(this);
        LinearLayout steps=vertical();steps.setPadding(dp(22),dp(4),dp(22),dp(4));
        add(steps,label("What you need",18,ACCENT,true),6);
        add(steps,label("NBA 2K14 PC (including a compatible Android Windows container), your own .ROS roster (vanilla or custom), and a disposable .CMG career made from that roster. SLAM is optional. Any cyberface or animation mods you use must already be installed in the game.",14,TEXT,false),16);
        guideStep(steps,"1. Load your roster in the game","Open NBA 2K14. Use the game's Load menu to load your custom roster. Make sure the player and team you want are present.");
        guideStep(steps,"2. Create a fresh MyCareer","Start a new MyCareer while that roster is active. Create any player, finish or skip the Rookie Showcase as the game allows, advance until drafted, then complete one regular NBA game. Save under a new filename, exit, and reload to confirm the next game and stats are retained. Do not use your main career. This initializes career progression before conversion.");
        guideStep(steps,"3. Find and copy the two save files","In Windows, open %APPDATA%\\2K Sports\\NBA 2K14\\Saves. For Winlator, use the container's Windows file manager and open the same path inside that container. Copy your .ROS and new .CMG to a folder Android can access, such as Downloads or a mapped shared drive. The container's drive letters and storage locations may vary.");
        guideStep(steps,"4. Import the files here","Tap Choose roster (.ROS), then Choose career template (.CMG). Select the files you just copied. The app verifies their checksums and checks that the two league rosters match.");
        guideStep(steps,"5. Optional: SLAM animations","Leave SLAM off if you play vanilla or do not have these animation mods. If you use SLAM, save your roster with its assigned animations first. In the game folder next to nba2k14.exe, look in SLAM/SigExt/rosters/ and SLAM/GotoShotExt/rosters/. For a roster named MyRoster.ROS, each file is named MyRoster.ROS.ini. They have different contents. Turn on SLAM and choose your game folder in Direct install, then tap Find matching INIs. Alternatively select the corresponding INI from each folder (one or both). The app cannot invent missing custom assignments. Do not rename an unrelated INI to match.");
        guideStep(steps,"6. Pick your real NBA player","Search by player name, face ID, or team. You can filter by team. Select a player with a unique matching NBA team and confirm the name, team and cyberface file.");
        guideStep(steps,"7. Winlator: install animations + export CMG","Choose the game directory containing nba2k14.exe in Direct install. If Android hides the private Windows Saves folder, skip that optional setting. With SLAM enabled and matching INIs imported, tap Install animations + export CMG. Save the CMG to Downloads or a shared drive. The app installs the matching INIs into SLAM/SigExt/rosters and SLAM/GotoShotExt/rosters. It uses the actual exported filename, including any numbered copy. Only the CMG needs to be transferred manually. Keep its filename unchanged.");
        guideStep(steps,"8. Other installation options","If Android can access the exact NBA 2K14 Saves folder, configure it for full direct install. Standard mode needs no SLAM and exports one CMG. If the game folder is not accessible, SLAM mode can export a ZIP containing the save, animation INIs and INSTALL.bat. Extract it and run INSTALL.bat inside the same Windows PC/container, or copy the files manually. Close the game first and never overwrite your original career.");
        guideStep(steps,"9. Play your new career","For manual CMG transfer, open the Windows file manager in the correct container and move the exported CMG into %APPDATA%\\2K Sports\\NBA 2K14\\Saves. Do not rename it independently of its matching animation INIs. If you used the ZIP fallback manually, also merge its SLAM folder into the game directory. Launch the game. "+AUTOSAVE_SETUP+" Coaches determine your role; you may start on the bench.");
        guideStep(steps,"10. SLAM after saving under a new name (optional)","If your animations do not carry over, close the game. With your game folder selected, open Career diagnostics & SLAM and tap Copy SLAM INIs to Save As name. Enter the original generated CMG filename and the new exact in-game filename. Existing different assignments are never overwritten. If the game folder is inaccessible, manually duplicate the generated career-specific INIs under the new in-game save name. For example, copy Edwards.CMG.ini to Edwards2.CMG.ini in SLAM/SigExt/rosters and SLAM/GotoShotExt/rosters, for any installed mod with a matching INI. Keep the originals and never overwrite another career's assignments. Reopen the game and load the new save. SLAM must be loaded at game launch.");
        guideStep(steps,"11. Remember files and custom names","The app can retain Android document permissions for imported files, including matching animation INIs, and reopen them on launch. If a file moves or permissions are revoked, choose it again. Turn remembering off or forget saved links at any time. Enter a custom filename before generating, or leave blank for the normal surname.");
        guideStep(steps,"12. Batch creation","Select a player and tap Add player to batch; repeat for up to "+CareerBatch.LIMIT+" players. Choose Export queued careers and select a writable shared folder. Vanilla exports individual CMGs. With SLAM, choose paired INI installation into the game folder plus CMGs in the export folder, or individual installer ZIPs. Tap any queued player to reopen the single save. If you forgot SLAM, enable it, import the matching INIs, and tap Add SLAM to existing CMGs to attach them without regenerating. Keep the game closed; files are written without overwriting and each career still needs the one-time Save As setup.");
        guideStep(steps,"13. Inspect a career (optional)","Career diagnostics & SLAM can check any CMG without changing your template. Select the latest save, then optionally compare an earlier save. Look at the stored progress field and identity differences. A valid checksum or increased progress field does not guarantee the game saved the correct stats or animations.");
        guideStep(steps,"14. Edit an existing career (preview)","Open Career Editor in the Career toolkit. Choose a CMG. Use the optional SLAM toggle; with a remembered game folder the editor looks for exact-name career INIs, and installs new matching names when exporting the new CMG. Turn SLAM off for vanilla. If no matching files are found, import them manually or use the Save As helper to restore the original career's INIs. You can export a matching ZIP instead. Edit jersey, supported attributes, shot tendencies or stored overall (cyberface remains read-only). Never overwrite the original. Transfer only the new CMG into game Saves after direct SLAM install. Skill points and unmapped attributes stay locked.");
        guideStep(steps,"15. FaceScan Auto Sync","Close the game. Select your roster, a ZIP face pack (or extracted folder), and the game folder. Add up to five packs using Add another ZIP pack / Add another extracted folder. Scan all selected packs, then Search all indexed packs to find a player across sources; switch to the desired pack for review and installation. Choose face pack replaces the current list; Manage / switch packs removes entries without deleting any files. No second roster is required. Active NBA players only is enabled by default for installation. Scan roster + face pack compares full names, filenames, named folders, name maps, explicit preview IDs and exact SHA-256 identities. Deep file scan is always visible under Scan settings and defaults to on for folders; ZIPs always include digests. Duplicate counts use only exact SHA-256 and never delete anything. Export all-pack coverage for the combined results; the active-pack report is source-specific. Search any player, even one whose face already exists, to find the matching pack source. Game folder is optional for read-only availability; select it and scan again before installation. Import/export checksum-name maps to share with the community. Imported names require review; tests are never remembered. Anonymous files without evidence remain unknown. After scanning, Browse pack player IDs lists all numbered face sources, including unidentified IDs and previews without an ID link. Search by name or source/target ID and install a single supported match. Scan and review named files, embedded maps, automatic cross-roster ID conversions (when named previews and strong ID relationships are available), and same-ID candidates. Include inferred conversions only after review. Export scan report (.txt) after any scan, even with zero matches, to diagnose missing faces without changing game files. Enable same-ID candidates only if the pack uses your roster numbering. For unidentified files, tap Inspect a single cyberface (.IFF), or Inspect 3D face on a pack ID. Drag to rotate, pinch to zoom, select the color preview or inspect individual textures. Variant support and colors may be incomplete; match by name only when you recognize the player. Inspect in full color, browse with Previous/Next, hide known installed players, and confirm actual identities by name. Confirmed exact-file checksums are remembered locally. Queue up to 20 inspected missing faces and install in a batch. Export the missing players list for unresolved names. Reuse a saved ZIP index after directory validation, or force a rescan. The optional Replace / test button permits a deliberate single-file test or replacement; originals are backed up and Face installation history allows guarded undo. Export originals before clearing app data. Tests are not remembered as identities. Actual face/body/tattoo compatibility depends on the roster and IFF; the roster is never changed. ZIPs are streamed, not extracted; RAR/7z and nested archives must be extracted or repacked separately.");
        guideStep(steps,"16. Backup & Restore","Choose an existing CMG. If using SLAM, configure the game folder so matching INIs can be included. Export the verified backup ZIP to safe storage. To recover, open that ZIP, enter a new unused CMG filename, and export the restored copy with optional matched SLAM files. Keep the backup and transfer the new CMG into your Windows Saves folder. The backup does not change your career progress.");
        add(steps,label("If anything goes wrong",17,AMBER,true),5);
        add(steps,label("If the app rejects a roster, create a new career with that same roster loaded. If the wrong face appears, check that the game's installed cyberface .iff matches the ID shown here. If export into the container fails, save to Downloads first and copy it from inside the container. This version preserves existing draft and career progress. Same-team and cross-team progression and direct SLAM installation passed QOL2K playtests. Vanilla player conversion passed; extended vanilla progression and other device configurations still need testing. The created MyPlayer may remain on the roster; NBA 2K14 can rewrite stored names, including names shared with other players, and initially show the old portrait. This remains unresolved in this preview; the autosave workaround is still needed. If animation assignments are missing, verify the matching INIs are in the correct SLAM folders before loading.",14,MUTED,false),12);
        scroll.addView(steps);
        new AlertDialog.Builder(this).setTitle("How to use MyCareer Creator").setView(scroll).setPositiveButton("Got it",null).show();
    }
    private void hideKeyboard(){View v=getCurrentFocus();if(v!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);}
    private void setBusy(boolean value){
        busy=value;busyBar.setVisibility(value?View.VISIBLE:View.GONE);
        rosButton.setEnabled(!value);cmgButton.setEnabled(!value);generate.setEnabled(!value&&ready());exportInstead.setEnabled(!value&&ready());installerZipButton.setEnabled(!value&&ready());refreshAnimationControls();refreshFolderControls();refreshToolControls();refreshBatchControls();
        rememberSwitch.setEnabled(!value);forgetInputs.setEnabled(!value);customName.setEnabled(!value);search.setEnabled(!value&&roster!=null);teamFilter.setEnabled(!value&&roster!=null);
    }
    private void openFile(int code){
        if(busy)return;hideKeyboard();
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(code==PICK_ROSTER||code==PICK_CAREER||code==PICK_SIG||code==PICK_GOTO)intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,code);}catch(ActivityNotFoundException e){toast("No compatible Android file picker is available.");}
    }
    private void openFolder(int code){
        if(busy)return;hideKeyboard();
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try{startActivityForResult(i,code);}catch(ActivityNotFoundException e){toast("Folder picker unavailable. Use Export instead.");}
    }
    private boolean persisted(Uri uri){
        if(uri==null)return false;
        for(UriPermission p:getContentResolver().getPersistedUriPermissions())
            if(uri.equals(p.getUri())&&p.isReadPermission()&&p.isWritePermission())return true;
        return false;
    }
    private void restoreFolders(){
        android.content.SharedPreferences p=getSharedPreferences("install_folders",MODE_PRIVATE);
        String s=p.getString("saves",null),g=p.getString("game",null);
        savesTree=s==null?null:Uri.parse(s);gameTree=g==null?null:Uri.parse(g);
        if(!persisted(savesTree))savesTree=null;if(!persisted(gameTree))gameTree=null;
        refreshFolderControls();
    }
    private void releaseFolder(Uri uri){
        if(uri==null||uri.equals(savesTree)||uri.equals(gameTree))return;
        try{getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
    }
    private void forgetFolders(){
        Uri s=savesTree,g=gameTree;savesTree=null;gameTree=null;
        getSharedPreferences("install_folders",MODE_PRIVATE).edit().clear().apply();
        if(sigUri==null){sigMap=null;memory.setAuto(RememberedInputs.SIG,false);sigStatus.setText("Not imported");sigStatus.setTextColor(MUTED);}
        if(gotoUri==null){gotoMap=null;memory.setAuto(RememberedInputs.GOTO,false);gotoStatus.setText("Not imported");gotoStatus.setTextColor(MUTED);}
        releaseFolder(s);releaseFolder(g);refreshFolderControls();
    }
    private void refreshFolderControls(){
        if(savesFolderButton==null)return;
        savesFolderButton.setEnabled(!busy);gameFolderButton.setEnabled(!busy);
        forgetFolders.setEnabled(!busy&&(savesTree!=null||gameTree!=null));
        savesFolderStatus.setText(savesTree==null?"Not configured — skip if hidden":"Selected: "+DocumentsContract.getTreeDocumentId(savesTree));
        gameFolderStatus.setText(gameTree==null?"Optional for SLAM, FaceScan Sync and backups":"Selected: "+DocumentsContract.getTreeDocumentId(gameTree));
        savesFolderStatus.setTextColor(savesTree==null?MUTED:SUCCESS);
        gameFolderStatus.setTextColor(gameTree==null?MUTED:SUCCESS);
        refreshToolControls();
    }
    private boolean directReady(){return savesTree!=null&&(!slamEnabled()||gameTree!=null);}
    private boolean hybridReady(){return !directReady()&&slamEnabled()&&gameTree!=null;}
    private void importFolder(Uri uri,int flags,boolean saves){
        if(busy)return;setBusy(true);
        TextView status=saves?savesFolderStatus:gameFolderStatus;status.setText("Checking folder…");
        worker.execute(()->{
            boolean granted=false;
            try{
                int mask=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                if(mask!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))throw new IOException("Android did not grant read/write access.");
                DirectInstaller installer=new DirectInstaller(getContentResolver());
                if(saves)installer.validateSaves(uri);else installer.validateGame(uri);
                getContentResolver().takePersistableUriPermission(uri,mask);granted=true;
                runOnUiThread(()->{if(destroyed)return;
                    Uri old=saves?savesTree:gameTree;
                    if(saves)savesTree=uri;else{
                        gameTree=uri;
                        if(old!=null&&!old.equals(uri)){
                            if(sigUri==null){sigMap=null;memory.setAuto(RememberedInputs.SIG,false);sigStatus.setText("Find matching INIs for the new game folder.");sigStatus.setTextColor(MUTED);}
                            if(gotoUri==null){gotoMap=null;memory.setAuto(RememberedInputs.GOTO,false);gotoStatus.setText("Find matching INIs for the new game folder.");gotoStatus.setTextColor(MUTED);}
                        }
                    }
                    getSharedPreferences("install_folders",MODE_PRIVATE).edit().putString(saves?"saves":"game",uri.toString()).apply();
                    releaseFolder(old);setBusy(false);refreshSelected();refreshFolderControls();
                });
            }catch(Exception e){boolean release=granted;runOnUiThread(()->{if(destroyed)return;if(release)releaseFolder(uri);setBusy(false);refreshSelected();status.setTextColor(ERROR);status.setText("Folder not configured: "+message(e)+" If Saves is hidden, leave it unconfigured and export only the CMG.");});}
        });
    }
    private String displayName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return c.getString(0);
        }catch(Exception ignored){}
        return "Selected file";
    }
    private byte[] read(Uri uri)throws IOException{return read(uri,CareerEngine.MAX_FILE_SIZE);}
    private byte[] read(Uri uri,int max)throws IOException{
        try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Could not open the selected file.");
            byte[] buf=new byte[64*1024];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>max)throw new IOException("The selected file exceeds the "+(max/1024/1024)+" MB size limit.");out.write(buf,0,n);}
            return out.toByteArray();
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==PICK_ATTACH_BATCH){handleAttachSelection(result,data);return;}
        if(result!=RESULT_OK||data==null||data.getData()==null){
            if(code==SAVE_CAREER){pending=null;pendingExport=null;pendingHybrid=false;resultStatus.setText("Export canceled. No save was written.");setBusy(false);}
            if(code==PICK_BATCH_FOLDER){pendingBatchMode=null;batchStatus.setText("Batch export canceled; queue retained.");setBusy(false);}
            return;
        }
        Uri uri=data.getData();
        if(code==PICK_BATCH_FOLDER){startBatch(uri);return;}
        if(code==PICK_SAVE_TREE||code==PICK_GAME_TREE){importFolder(uri,data.getFlags(),code==PICK_SAVE_TREE);return;}
        if(code==PICK_ROSTER||code==PICK_CAREER){importFile(uri,code==PICK_CAREER);return;}
        if(code==PICK_SIG||code==PICK_GOTO){importAnimation(uri,code==PICK_SIG);return;}
        if(code==PICK_HEALTH||code==PICK_EARLIER_HEALTH){inspectSave(uri,code==PICK_EARLIER_HEALTH);return;}
        if(code==SAVE_CAREER){writeOutput(uri);}
    }
    private void refreshToolControls(){
        if(inspectButton==null)return;
        inspectButton.setEnabled(!busy);
        compareButton.setEnabled(!busy&&healthReport!=null&&healthReport.canCompare());
        aliasButton.setEnabled(!busy&&gameTree!=null);
    }
    private void inspectSave(Uri uri,boolean earlier){
        if(busy||(earlier&&(healthReport==null||!healthReport.canCompare())))return;
        final SaveHealth.Report latest=healthReport;final String latestName=inspectedName;
        setBusy(true);healthStatus.setTextColor(MUTED);healthStatus.setText("Checking save without editing it…");
        worker.execute(()->{
            try{
                String name=displayName(uri);SaveHealth.Report report=SaveHealth.inspect(read(uri));
                String comparison=earlier&&report.canCompare()?SaveHealth.compare(report,latest):null;
                runOnUiThread(()->{if(destroyed)return;
                    if(!earlier){healthReport=report;inspectedName=name;}
                    String text=earlier?(comparison!=null?"Earlier: "+name+"\nLatest: "+latestName+"\n\n"+comparison:"Earlier file could not be compared.\n"+report.summary+"\n\nLatest selection retained: "+latestName):name+"\n\n"+report.summary;
                    healthStatus.setText(text);
                    healthStatus.setTextColor(report.status==SaveHealth.Status.INVALID?ERROR:report.status==SaveHealth.Status.UNSUPPORTED?AMBER:comparison!=null?MUTED:SUCCESS);
                    setBusy(false);
                });
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;
                if(!earlier){healthReport=null;inspectedName=null;}
                healthStatus.setTextColor(ERROR);healthStatus.setText("Inspection failed: "+message(e)+(earlier?"\nLatest selection retained.":""));setBusy(false);});}
        });
    }
    private void showAliasDialog(){
        if(busy||gameTree==null)return;
        hideKeyboard();
        LinearLayout form=vertical();form.setPadding(dp(20),dp(6),dp(20),dp(6));
        add(form,label("Copy exact matching INIs. Keep NBA 2K14 closed. Existing different files will not be overwritten.",14,MUTED,false),10);
        add(form,label("Original generated career name",14,TEXT,true),4);
        EditText from=new EditText(this);from.setSingleLine(true);from.setHint("Edwards.CMG");if(lastExportedCareer!=null)from.setText(lastExportedCareer);add(form,from,10);
        add(form,label("New name from in-game Save As",14,TEXT,true),4);
        EditText to=new EditText(this);to.setSingleLine(true);to.setHint("Edwards2.CMG");add(form,to,6);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Copy SLAM animations").setView(form).setNegativeButton("Cancel",null).setPositiveButton("Copy INIs",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(click->{
            try{
                String source=AnimationAliases.careerName(from.getText().toString()),dest=AnimationAliases.careerName(to.getText().toString());
                AnimationAliases.validateNames(source,dest);dialog.dismiss();installAlias(source,dest);
            }catch(IllegalArgumentException e){to.setError(message(e));}
        }));
        dialog.show();
    }
    private void installAlias(String source,String dest){
        if(busy||gameTree==null)return;
        final Uri game=gameTree;setBusy(true);aliasStatus.setTextColor(MUTED);aliasStatus.setText("Checking source and destination INIs…");
        worker.execute(()->{
            try{
                DirectInstaller.Result result=new DirectInstaller(getContentResolver()).aliasAnimations(game,source,dest);
                runOnUiThread(()->{if(destroyed)return;aliasStatus.setTextColor(SUCCESS);aliasStatus.setText(result.filename+"\n"+result.summary+"\nReopen NBA 2K14 and load the new save.");setBusy(false);});
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;aliasStatus.setTextColor(ERROR);aliasStatus.setText("Copy refused or failed: "+message(e));setBusy(false);});}
        });
    }
    private void restoreInputs(){
        if(!memory.enabled())return;
        final Uri r=memory.get(RememberedInputs.ROSTER),c=memory.get(RememberedInputs.CAREER);
        final Uri si=memory.get(RememberedInputs.SIG),gi=memory.get(RememberedInputs.GOTO);
        final boolean autoSig=memory.auto(RememberedInputs.SIG),autoGo=memory.auto(RememberedInputs.GOTO);
        if(r==null&&c==null){if(si!=null||gi!=null||autoSig||autoGo)memory.clearAnimations();return;}
        restoring=true;setBusy(true);rememberedStatus.setText("Reopening and checking remembered files…");
        final Uri game=gameTree;
        worker.execute(()->{
            CareerEngine.Save rs=null,cs=null;SlamAnimations.MapFile sm=null,gm=null;
            String rn=null,cn=null,rosterError=null,careerError=null,sigError=null,goError=null;
            if(r!=null)try{rn=displayName(r);rs=CareerEngine.parse(read(r),false);}catch(Exception e){rosterError=message(e);}
            if(c!=null)try{cn=displayName(c);cs=CareerEngine.parse(read(c),true);}catch(Exception e){careerError=message(e);}
            if(rs!=null){
                DirectInstaller installer=new DirectInstaller(getContentResolver());
                if(si!=null||autoSig)try{sm=si!=null?SlamAnimations.parse(read(si,SlamAnimations.MAX_INI_SIZE),displayName(si),rn,SlamAnimations.Kind.SIGNATURE):installer.findMap(game,rn,SlamAnimations.Kind.SIGNATURE);}catch(Exception e){sigError=message(e);}
                if(gi!=null||autoGo)try{gm=gi!=null?SlamAnimations.parse(read(gi,SlamAnimations.MAX_INI_SIZE),displayName(gi),rn,SlamAnimations.Kind.GOTO):installer.findMap(game,rn,SlamAnimations.Kind.GOTO);}catch(Exception e){goError=message(e);}
            }
            final CareerEngine.Save fr=rs,fc=cs;final SlamAnimations.MapFile fs=sm,fg=gm;
            final String rname=rn,cname=cn,re=rosterError,ce=careerError,se=sigError,ge=goError;
            runOnUiThread(()->{
                if(destroyed)return;
                if(fr!=null){roster=fr;rosterUri=r;rosterFilename=rname;rosStatus.setText(rname+"\nChecksum valid · "+fr.players.size()+" player slots");rosStatus.setTextColor(SUCCESS);populateTeams();}
                else if(r!=null){memory.clear(RememberedInputs.ROSTER);rosStatus.setText("Remembered roster unavailable: "+re);rosStatus.setTextColor(AMBER);}
                if(fc!=null){career=fc;careerUri=c;cmgStatus.setText(cname+"\nChecksum valid · "+fc.players.size()+" player slots"+(fc.controlled()==null?"":"\nTemplate player: "+fc.controlled().name));cmgStatus.setTextColor(SUCCESS);}
                else if(c!=null){memory.clear(RememberedInputs.CAREER);cmgStatus.setText("Remembered template unavailable: "+ce);cmgStatus.setTextColor(AMBER);}
                if(fr==null)memory.clearAnimations();
                else{
                    if(fs!=null){sigMap=fs;sigUri=si;sigStatus.setText(fs.filename+"\n"+fs.count()+" player assignments");sigStatus.setTextColor(SUCCESS);}
                    else if(si!=null||autoSig){memory.clear(RememberedInputs.SIG);memory.setAuto(RememberedInputs.SIG,false);sigStatus.setText("Re-select SigExt: "+se);sigStatus.setTextColor(AMBER);}
                    if(fg!=null){gotoMap=fg;gotoUri=gi;gotoStatus.setText(fg.filename+"\n"+fg.count()+" player assignments");gotoStatus.setTextColor(SUCCESS);}
                    else if(gi!=null||autoGo){memory.clear(RememberedInputs.GOTO);memory.setAuto(RememberedInputs.GOTO,false);gotoStatus.setText("Re-select GotoShotExt: "+ge);gotoStatus.setTextColor(AMBER);}
                }
                rememberedStatus.setText("Restored available file links. Missing, changed or incompatible files must be re-selected.");
                restoring=false;setBusy(false);refreshAll();
            });
        });
    }
    private void resetQueue(){queue.clear();if(batchStatus!=null)batchStatus.setText("");renderBatch();}
    private void importFile(Uri uri,boolean isCareer){
        setBusy(true);TextView status=isCareer?cmgStatus:rosStatus;
        status.setTextColor(MUTED);status.setText("Reading and verifying selected file…");
        worker.execute(()->{
            String filename=displayName(uri);
            try{
                CareerEngine.Save save=CareerEngine.parse(read(uri),isCareer);
                runOnUiThread(()->{
                    if(destroyed)return;
                    resetQueue();
                    if(isCareer){career=save;careerUri=uri;}
                    else{roster=save;rosterUri=uri;rosterFilename=filename;clearAnimationImports();picked=null;page=0;populateTeams();}
                    boolean saved=memory.remember(isCareer?RememberedInputs.CAREER:RememberedInputs.ROSTER,uri);
                    if(memory.enabled())rememberedStatus.setText(saved?"File link remembered for your next launch.":"Imported for this session; Android did not retain this file link.");
                    String who=isCareer&&save.controlled()!=null?"\nTemplate player: "+save.controlled().name+
                        (save.selector.unassigned()?" (fresh career)": " · "+save.teams.get(save.selector.teamId).name):"";
                    status.setText(filename+"\nChecksum valid · "+save.players.size()+" player slots"+who);
                    status.setTextColor(SUCCESS);resultStatus.setText("");shareButton.setVisibility(View.GONE);exportedUri=null;
                    setBusy(false);refreshAll();
                });
            }catch(Exception e){runOnUiThread(()->{
                if(destroyed)return;
                resetQueue();memory.clear(isCareer?RememberedInputs.CAREER:RememberedInputs.ROSTER);
                if(isCareer){career=null;careerUri=null;}else{roster=null;rosterUri=null;rosterFilename=null;clearAnimationImports();picked=null;populateTeams();}
                status.setText("Import rejected: "+message(e));status.setTextColor(ERROR);setBusy(false);refreshAll();
            });}
        });
    }
    private void clearExport(){
        resultStatus.setText("");shareButton.setVisibility(View.GONE);exportedUri=null;
    }
    private void clearAnimationImports(){
        memory.clearAnimations();sigMap=null;gotoMap=null;sigUri=null;gotoUri=null;
        sigStatus.setText("Not imported");sigStatus.setTextColor(MUTED);
        gotoStatus.setText("Not imported");gotoStatus.setTextColor(MUTED);
    }
    private boolean slamEnabled(){return slamSwitch!=null&&slamSwitch.isChecked();}
    private boolean ready(){
        return target!=null&&career!=null&&career.selector!=null&&career.selector.progressed()
            &&(!slamEnabled()||sigMap!=null||gotoMap!=null);
    }
    private void refreshAnimationControls(){
        slamSwitch.setEnabled(!busy);
        sigButton.setEnabled(!busy&&roster!=null);gotoButton.setEnabled(!busy&&roster!=null);findAnimationsButton.setEnabled(!busy&&roster!=null&&gameTree!=null);
    }
    private void findAnimations(){
        if(busy||roster==null||gameTree==null)return;
        clearExport();setBusy(true);
        final Uri game=gameTree;final String expected=rosterFilename;
        sigStatus.setText("Looking in SigExt…");gotoStatus.setText("Looking in GotoShotExt…");
        worker.execute(()->{
            DirectInstaller installer=new DirectInstaller(getContentResolver());
            SlamAnimations.MapFile sig=null,go=null;String se="",ge="";
            try{sig=installer.findMap(game,expected,SlamAnimations.Kind.SIGNATURE);}catch(Exception e){se=message(e);}
            try{go=installer.findMap(game,expected,SlamAnimations.Kind.GOTO);}catch(Exception e){ge=message(e);}
            final SlamAnimations.MapFile foundSig=sig,foundGo=go;final String sigError=se,goError=ge;
            runOnUiThread(()->{if(destroyed)return;
                if(foundSig!=null){sigMap=foundSig;sigUri=null;memory.clear(RememberedInputs.SIG);memory.setAuto(RememberedInputs.SIG,true);}
                if(foundGo!=null){gotoMap=foundGo;gotoUri=null;memory.clear(RememberedInputs.GOTO);memory.setAuto(RememberedInputs.GOTO,true);}
                sigStatus.setText(sigMap!=null?sigMap.filename+"\n"+sigMap.count()+" player assignments":sigError);
                sigStatus.setTextColor(sigMap!=null?SUCCESS:AMBER);
                gotoStatus.setText(gotoMap!=null?gotoMap.filename+"\n"+gotoMap.count()+" player assignments":goError);
                gotoStatus.setTextColor(gotoMap!=null?SUCCESS:AMBER);
                setBusy(false);refreshSelected();
            });
        });
    }
    private void importAnimation(Uri uri,boolean sig){
        if(roster==null||busy)return;
        TextView status=sig?sigStatus:gotoStatus;
        SlamAnimations.Kind kind=sig?SlamAnimations.Kind.SIGNATURE:SlamAnimations.Kind.GOTO;
        String expectedRoster=rosterFilename;
        clearExport();setBusy(true);status.setTextColor(MUTED);status.setText("Checking animation file…");
        worker.execute(()->{
            try{
                SlamAnimations.MapFile map=SlamAnimations.parse(read(uri,SlamAnimations.MAX_INI_SIZE),displayName(uri),expectedRoster,kind);
                runOnUiThread(()->{if(destroyed)return;
                    if(sig){sigMap=map;sigUri=uri;}else{gotoMap=map;gotoUri=uri;}
                    String role=sig?RememberedInputs.SIG:RememberedInputs.GOTO;memory.setAuto(role,false);memory.remember(role,uri);
                    status.setText(map.filename+"\n"+map.count()+" player assignments");status.setTextColor(SUCCESS);
                    setBusy(false);refreshSelected();
                });
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;
                if(sig){sigMap=null;sigUri=null;}else{gotoMap=null;gotoUri=null;}
                String role=sig?RememberedInputs.SIG:RememberedInputs.GOTO;memory.clear(role);memory.setAuto(role,false);
                status.setText("Import rejected: "+message(e));status.setTextColor(ERROR);
                setBusy(false);refreshSelected();
            });}
        });
    }
    private String message(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
    private void populateTeams(){
        suppressFilter=true;filterLabels.clear();filterIds.clear();filterLabels.add("All current NBA teams");filterIds.add(-1);
        if(roster!=null){List<CareerEngine.Team> teams=new ArrayList<>(roster.teams.subList(0,30));teams.sort(Comparator.comparing(t->t.name));
            for(CareerEngine.Team t:teams){filterLabels.add(t.name);filterIds.add(t.id);}
        }
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new ArrayList<>(filterLabels));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        teamFilter.setAdapter(adapter);teamFilter.setSelection(0);suppressFilter=false;
    }
    private void refreshAll(){
        compatibility=CareerEngine.compatibility(roster,career);
        compatStatus.setText(compatibility.message+(compatibility.compatible?" "+compatibility.matched+"/"+compatibility.total+" matched.":""));
        compatStatus.setTextColor(compatibility.compatible?SUCCESS:(roster!=null&&career!=null?AMBER:MUTED));
        search.setEnabled(roster!=null&&!busy);teamFilter.setEnabled(roster!=null&&!busy);
        renderPlayers();refreshSelected();refreshAnimationControls();
    }
    private List<CareerEngine.Player> filteredPlayers(){
        List<CareerEngine.Player> rows=new ArrayList<>();
        if(roster==null)return rows;
        int pos=teamFilter.getSelectedItemPosition(),id=pos>=0&&pos<filterIds.size()?filterIds.get(pos):-1;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(CareerEngine.Player p:roster.players){
            List<CareerEngine.Team> teams=p.nbaTeams();if(p.name.isEmpty()||teams.size()!=1)continue;
            if(id>=0&&teams.get(0).id!=id)continue;
            if(!q.isEmpty()&&!p.name.toLowerCase(Locale.ROOT).contains(q)&&!Integer.toString(p.face).contains(q)&&!p.teamLabel().toLowerCase(Locale.ROOT).contains(q)&&!Integer.toString(p.id).equals(q))continue;
            rows.add(p);
        }
        rows.sort(Comparator.comparing(p->p.name.toLowerCase(Locale.ROOT)));return rows;
    }
    private void renderPlayers(){
        resultRows.removeAllViews();List<CareerEngine.Player> list=filteredPlayers();
        int pages=Math.max(1,(list.size()+PAGE-1)/PAGE);page=Math.max(0,Math.min(page,pages-1));
        previous.setEnabled(page>0);next.setEnabled(page+1<pages);
        previous.setAlpha(page>0?1f:.45f);next.setAlpha(page+1<pages?1f:.45f);
        if(roster==null){listCount.setText("Import a roster to browse players.");return;}
        listCount.setText(list.size()+" active NBA player slots"+(list.isEmpty()?"":"  ·  Page "+(page+1)+"/"+pages));
        if(list.isEmpty()){add(resultRows,label("No matching players.",14,MUTED,false),8);return;}
        for(int i=page*PAGE;i<Math.min((page+1)*PAGE,list.size());i++){
            CareerEngine.Player p=list.get(i);
            LinearLayout row=horizontal();row.setPadding(dp(12),dp(10),dp(12),dp(10));row.setBackground(focusBg(p==picked?0xff462231:BG,p==picked?ACCENT:BORDER));row.setFocusable(true);row.setClickable(true);
            LinearLayout main=vertical();main.addView(label(p.name,16,TEXT,true));main.addView(label(p.teamLabel()+"  ·  Face "+p.face+"  ·  Slot "+p.id+(inQueue(p)?"  ·  Queued":""),12,MUTED,false));
            row.addView(main,new LinearLayout.LayoutParams(0,-2,1));row.addView(label(p==picked?"✓":"›",20,p==picked?ACCENT:MUTED,true));
            row.setContentDescription(p.name+", "+p.teamLabel()+", cyberface "+p.face);
            row.setOnClickListener(v->{if(busy)return;hideKeyboard();if(picked!=p)customName.setText("");picked=p;resultStatus.setText("");shareButton.setVisibility(View.GONE);exportedUri=null;renderPlayers();refreshSelected();scroller.post(()->scroller.smoothScrollTo(0,details.getTop()));});
            add(resultRows,row,5);
        }
    }
    private void refreshSelected(){
        target=null;
        if(picked==null){selectedName.setText("Select a player");selectedInfo.setText("Their roster team, face ID and player slot will appear here.");validation.setText("Choose an eligible NBA player.");validation.setTextColor(MUTED);}
        else{
            selectedName.setText(picked.name);selectedInfo.setText(picked.teamLabel()+"\nCyberface: "+picked.faceFile()+"  ·  Slot "+picked.id);
            try{target=CareerEngine.candidate(roster,career,picked);
                if(!career.selector.progressed()){validation.setText("Complete one NBA game in the original template, save and reload, then import that career.");validation.setTextColor(AMBER);}
                else if(slamEnabled()&&sigMap==null&&gotoMap==null){validation.setText("Import a matching SLAM INI or turn SLAM off.");validation.setTextColor(AMBER);}
                else if(target.switchesTeam()){validation.setText("Cross-team switching passed the owner’s QOL2K test. Other rosters may differ; use a disposable copy.");validation.setTextColor(AMBER);}
                else {validation.setText("Ready. Player and team match; existing career progression will be preserved.");validation.setTextColor(SUCCESS);}
            }
            catch(IllegalArgumentException e){validation.setText(message(e));validation.setTextColor(AMBER);}
        }
        generate.setEnabled(ready()&&!busy);generate.setAlpha(ready()&&!busy?1f:.45f);
        generate.setText(directReady()?"Install selected player only":hybridReady()?"Export selected player + SLAM":(slamEnabled()?"Export selected player as SLAM ZIP":"Export selected player only"));
        exportInstead.setText(slamEnabled()?"Export ZIP instead":"Export CMG instead");
        exportInstead.setVisibility(directReady()||hybridReady()?View.VISIBLE:View.GONE);exportInstead.setEnabled(ready()&&!busy);
        installerZipButton.setVisibility(slamEnabled()?View.GONE:View.VISIBLE);installerZipButton.setEnabled(ready()&&!busy);refreshBatchControls();
    }
    private boolean inQueue(CareerEngine.Player player){
        if(player==null)return false;for(CareerBatch.Entry e:queue)if(e.player.id==player.id)return true;return false;
    }
    private void refreshBatchControls(){
        if(batchButton==null)return;
        queueButton.setEnabled(!busy&&ready()&&!inQueue(picked)&&queue.size()<CareerBatch.LIMIT);
        queueButton.setText(inQueue(picked)?"Player already queued":"Add player to batch");
        batchButton.setEnabled(!busy&&!queue.isEmpty()&&career!=null&&career.selector!=null&&career.selector.progressed()&&(!slamEnabled()||sigMap!=null||gotoMap!=null));
        batchButton.setText("Export BATCH ("+queue.size()+")"+(slamEnabled()?" + SLAM":""));
        jumpBatchButton.setText("Open batch queue ("+queue.size()+")");jumpBatchButton.setEnabled(!busy);
        attachBatchButton.setEnabled(!busy&&canAttach());
        clearBatch.setEnabled(!busy&&!queue.isEmpty());
        if(batchRows!=null)for(int i=0;i<batchRows.getChildCount();i++){
            View child=batchRows.getChildAt(i);
            if(child instanceof LinearLayout){LinearLayout row=(LinearLayout)child;for(int j=0;j<row.getChildCount();j++)if(row.getChildAt(j) instanceof Button)row.getChildAt(j).setEnabled(!busy);}
        }
    }
    private void renderBatch(){
        if(batchRows==null)return;batchRows.removeAllViews();
        if(queue.isEmpty())add(batchRows,label("No players queued.",13,MUTED,false),4);
        for(CareerBatch.Entry e:queue){
            LinearLayout row=horizontal();LinearLayout info=vertical();
            add(info,label(e.player.name,15,TEXT,true),2);info.addView(label(e.label()+" · "+e.player.teamLabel(),12,MUTED,false));
            row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            row.setBackground(focusBg(BG,BORDER));row.setPadding(dp(8),dp(4),dp(4),dp(4));
            row.setClickable(true);row.setFocusable(true);row.setOnClickListener(v->openQueued(e));
            info.setClickable(true);info.setOnClickListener(v->openQueued(e));info.setContentDescription("Open "+e.player.name+" in Create single save");
            Button remove=action("Remove",false);remove.setEnabled(!busy);remove.setOnClickListener(v->{if(busy)return;queue.remove(e);renderBatch();renderPlayers();});row.addView(remove);
            add(batchRows,row,4);
        }
        refreshBatchControls();
    }
    private void openQueued(CareerBatch.Entry entry){
        if(busy||!queue.contains(entry))return;
        hideKeyboard();picked=entry.player;customName.setText(entry.custom==null?"":entry.custom);clearExport();
        renderPlayers();refreshSelected();scroller.post(()->scroller.smoothScrollTo(0,details.getTop()));
    }
    private boolean canAttach(){
        return slamEnabled()&&gameTree!=null&&roster!=null&&career!=null&&career.selector!=null&&career.selector.progressed()
            &&compatibility!=null&&compatibility.compatible&&(sigMap!=null||gotoMap!=null);
    }
    private void chooseAttachFiles(){
        if(busy||!canAttach())return;
        new AlertDialog.Builder(this).setTitle("Add SLAM to existing careers")
            .setMessage("Select up to "+CareerBatch.LIMIT+" untouched .CMG exports from the currently imported template. Close NBA 2K14. The app will verify each career and install only its missing matching INIs into the chosen game folder, leaving the CMGs unchanged. Game-written or different-template saves are refused; use the Save As helper for those.")
            .setNegativeButton("Cancel",null).setPositiveButton("Select CMGs",(d,w)->{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                setBusy(true);try{startActivityForResult(i,PICK_ATTACH_BATCH);}catch(ActivityNotFoundException e){setBusy(false);batchStatus.setText("No Android file picker available.");}
            }).show();
    }
    private void handleAttachSelection(int result,Intent data){
        if(result!=RESULT_OK||data==null){setBusy(false);batchStatus.setText("SLAM attachment canceled.");return;}
        Set<Uri> unique=new LinkedHashSet<>();
        if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++){
            Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null)unique.add(u);
        }
        if(data.getData()!=null)unique.add(data.getData());
        if(unique.isEmpty()||unique.size()>CareerBatch.LIMIT||!canAttach()){
            setBusy(false);batchStatus.setTextColor(ERROR);batchStatus.setText("Choose 1–"+CareerBatch.LIMIT+" CMGs with a matching template, SLAM INI and game folder.");return;
        }
        final List<Uri> files=new ArrayList<>(unique);final CareerEngine.Save ros=roster,src=career;final Uri game=gameTree;
        final SlamAnimations.MapFile sig=sigMap,go=gotoMap;setBusy(true);
        batchStatus.setTextColor(MUTED);batchStatus.setText("Verifying selected CMGs…");
        worker.execute(()->{
            int done=0;String error=null;StringBuilder log=new StringBuilder();String last=null;
            try{
                // Validate the whole selection before any INI write; no two files may share a destination.
                List<String> names=new ArrayList<>();List<String> players=new ArrayList<>();Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                for(Uri u:files){
                    if(Thread.currentThread().isInterrupted()||destroyed)throw new InterruptedIOException("Attachment interrupted.");
                    String name=displayName(u);if(!InstallNames.isExportedCareerName(name)||!used.add(name))throw new IOException("Invalid or duplicate CMG filename: "+name);
                    CareerEngine.Player p=CareerBatch.verifyExisting(read(u),ros,src);names.add(name);players.add(p.name);
                }
                DirectInstaller installer=new DirectInstaller(getContentResolver());
                for(int i=0;i<names.size();i++){
                    if(Thread.currentThread().isInterrupted()||destroyed)throw new InterruptedIOException("Attachment interrupted.");
                    String name=names.get(i);DirectInstaller.Result r=installer.attachVerifiedAnimations(game,name,ros,src,sig,go);
                    done++;last=name;log.append(players.get(i)).append(" → ").append(name).append("\n").append(r.summary).append("\n");
                }
            }catch(Exception e){error=message(e);}
            final int count=done;final String fail=error,lastName=last;
            runOnUiThread(()->{if(destroyed)return;
                if(lastName!=null)lastExportedCareer=lastName;setBusy(false);batchStatus.setTextColor(fail==null?SUCCESS:AMBER);
                batchStatus.setText("SLAM attached/verified for "+count+" of "+files.size()+" existing careers.\n"+log+
                    (fail==null?"Game-folder INIs verified; CMGs left unchanged.":"Stopped: "+fail+"\nCompleted INIs remain; no career files changed."));
            });
        });
    }
    private void addToBatch(){
        if(busy||!ready()||inQueue(picked)||queue.size()>=CareerBatch.LIMIT)return;
        try{
            queue.add(new CareerBatch.Entry(picked,customName.getText().toString()));renderBatch();renderPlayers();
            batchStatus.setTextColor(MUTED);batchStatus.setText("Queued "+picked.name+". Select another player or export the queue.");
        }catch(IllegalArgumentException e){customName.setError(message(e));}
    }
    private void chooseBatchMode(){
        if(busy||queue.isEmpty())return;
        try{CareerBatch.validateQueue(queue,roster,career);}catch(IllegalArgumentException e){batchStatus.setTextColor(ERROR);batchStatus.setText(message(e));return;}
        if(slamEnabled()){
            if(gameTree!=null)showBatchOutputDialog();
            else confirmBatch(CareerBatch.Mode.SLAM_ZIP);
        }else confirmBatch(CareerBatch.Mode.CMG);
    }
    /** Real, focusable buttons with distinct visual treatments; no unstyled list items. */
    private void showBatchOutputDialog(){
        hideKeyboard();
        ScrollView scroll=new ScrollView(this);
        LinearLayout box=vertical();box.setPadding(dp(20),dp(8),dp(20),dp(8));
        add(box,label("Choose how to export all "+queue.size()+" queued careers.",14,TEXT,false),12);
        Button direct=action("Install SLAM + export all CMGs",true);
        direct.setMinHeight(dp(60));direct.setContentDescription("Install matching SLAM INIs for every queued player and export all CMGs");
        add(box,direct,6);
        add(box,label("Recommended for Winlator. INIs install in your selected game folder; only the CMGs go into the folder you choose next.",13,MUTED,false),18);
        Button zip=action("Export matching SLAM ZIPs",false);
        zip.setMinHeight(dp(60));zip.setBackground(focusBg(SECONDARY,ACCENT));zip.setContentDescription("Export one ZIP with CMG and matching SLAM INIs per queued player");
        add(box,zip,6);
        add(box,label("One installer ZIP per player, containing the CMG and matching INIs for manual installation.",13,MUTED,false),8);
        scroll.addView(box);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Batch export method").setView(scroll).setNegativeButton("Cancel",null).create();
        direct.setOnClickListener(v->{dialog.dismiss();confirmBatch(CareerBatch.Mode.HYBRID);});
        zip.setOnClickListener(v->{dialog.dismiss();confirmBatch(CareerBatch.Mode.SLAM_ZIP);});
        dialog.show();
        direct.requestFocus();
    }
    private void confirmBatch(CareerBatch.Mode mode){
        String format=mode==CareerBatch.Mode.HYBRID?"Install matching animation INIs in your selected game folder and export individual CMGs.":mode==CareerBatch.Mode.SLAM_ZIP?"Export one matching installer ZIP (CMG + optional SLAM INIs) per player.":"Export individual standard CMGs.";
        long mib=(career.size()*(long)queue.size()+1048575)/1048576;
        StringBuilder names=new StringBuilder();
        for(CareerBatch.Entry e:queue)names.append("\n• ").append(e.player.name);
        new AlertDialog.Builder(this).setTitle("Create all "+queue.size()+" queued careers?")
            .setMessage("Players:"+names+"\n\n"+format+(mode==CareerBatch.Mode.HYBRID?"\nThe export folder contains CMGs only. INIs go into SLAM/SigExt/rosters and/or SLAM/GotoShotExt/rosters in the selected game folder.":"")+"\nChoose a writable shared output folder. Allow about "+mib+" MiB or more. Existing files are not overwritten. Close NBA 2K14 first. The one-time in-game Save As setup still applies individually.")
            .setNegativeButton("Cancel",null).setPositiveButton("Choose folder",(d,w)->{
                pendingBatchMode=mode;
                // Lock inputs/queue while the folder picker is open.
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                setBusy(true);try{startActivityForResult(i,PICK_BATCH_FOLDER);}catch(ActivityNotFoundException e){pendingBatchMode=null;setBusy(false);batchStatus.setText("No Android folder picker is available.");}
            }).show();
    }
    private void startBatch(Uri folder){
        final CareerBatch.Mode mode=pendingBatchMode;pendingBatchMode=null;
        if(mode==null||queue.isEmpty()||career==null){setBusy(false);batchStatus.setText("Batch selection expired. Choose the queue again.");return;}
        final List<CareerBatch.Entry> jobs=new ArrayList<>(queue);
        final CareerEngine.Save src=career,ros=roster;final Uri game=gameTree;
        final SlamAnimations.MapFile sig=sigMap,go=gotoMap;
        setBusy(true);batchStatus.setTextColor(MUTED);batchStatus.setText("Preparing batch…");
        worker.execute(()->{
            DirectInstaller installer=new DirectInstaller(getContentResolver());
            CareerBatch.RunResult report=CareerBatch.run(jobs,ros,src,(entry,out)->{
                DirectInstaller.Result result=installer.exportBatchItem(folder,game,out,ros,src,mode,sig,go);
                return new CareerBatch.Completed(entry,result.filename,result.summary);
            },(entry,n,total)->{
                if(destroyed)throw new InterruptedIOException("Batch interrupted.");
                runOnUiThread(()->{if(!destroyed)batchStatus.setText("Creating "+n+"/"+total+": "+entry.player.name);});
            });
            runOnUiThread(()->{if(destroyed)return;
                StringBuilder log=new StringBuilder();boolean selectedDone=false;
                for(CareerBatch.Completed c:report.completed){
                    if(mode==CareerBatch.Mode.HYBRID)lastExportedCareer=c.filename;
                    queue.remove(c.entry);if(c.entry.player==picked)selectedDone=true;
                    log.append(c.entry.player.name).append(" → ").append(c.filename).append("\n").append(c.summary).append("\n");
                }
                if(selectedDone){picked=null;customName.setText("");clearExport();}
                setBusy(false);renderBatch();renderPlayers();refreshSelected();
                batchStatus.setTextColor(report.failure==null?SUCCESS:AMBER);
                batchStatus.setText("Created "+report.completed.size()+" of "+jobs.size()+" queued careers.\n"+log+
                    (report.failure==null?"All files written and verified.\n"+(mode==CareerBatch.Mode.HYBRID?"INIs installed in the selected game folder, not the export folder.\n":"")+firstGameSetup(mode!=CareerBatch.Mode.CMG):"Stopped after first error: "+report.failure+"\nUnfinished players remain in the queue; tap a player to open their single save."));
            });
        });
    }
    private void confirmGenerate(boolean install){confirmGenerate(install,false);}
    private void confirmGenerate(boolean install,boolean installerZip){confirmGenerate(install,installerZip,false);}
    private void confirmGenerate(boolean install,boolean installerZip,boolean hybrid){
        if(busy||!ready())return;
        final String name;try{name=CareerBatch.customName(customName.getText().toString());}catch(IllegalArgumentException e){customName.setError(message(e));return;}
        new AlertDialog.Builder(this).setTitle("Create "+target.player.name+" career?")
            .setMessage("Team: "+target.team.name+"\nCyberface: "+target.player.faceFile()+
                "\nFilename: "+(name==null?"Default surname":name)+"\n\n"+(install?"Install directly into the configured game folders. Close NBA 2K14 first." :(hybrid?"Export one CMG, then install matching SLAM INIs directly into the game folder. Close NBA 2K14 first.":slamEnabled()?"Export: career + matching SLAM INIs in a ZIP.":(installerZip?"Export: career + Windows installer ZIP.":"Export: standard .CMG.")))+
                "\nOriginal files are never edited. Career progress and coach decisions are preserved. The original created player may remain."+
                (target.switchesTeam()?"\n\nCross-team progression passed with QOL2K/Wembanyama; other roster combinations are not guaranteed.":"")+
                "\n\n"+firstGameSetup(slamEnabled()))
            .setNegativeButton("Cancel",null).setPositiveButton(install||hybrid?"Continue":"Create copy",(d,w)->generateCopy(install,installerZip,hybrid,name)).show();
    }
    private void generateCopy(boolean install,boolean installerZip,boolean hybrid,String name){
        if(busy||!ready())return;
        setBusy(true);CareerEngine.Save source=career, sourceRoster=roster;CareerEngine.Candidate candidate=target;
        final boolean withSlam=slamEnabled();final SlamAnimations.MapFile sig=sigMap,go=gotoMap;
        final Uri saveDestination=savesTree,gameDestination=gameTree;
        resultStatus.setTextColor(MUTED);resultStatus.setText("Creating and checking save…");shareButton.setVisibility(View.GONE);
        worker.execute(()->{
            try{
                CareerEngine.Output out=CareerBatch.generateVerified(source,candidate,name);
                if(install){
                    DirectInstaller.Result installed=new DirectInstaller(getContentResolver()).install(saveDestination,gameDestination,out,sourceRoster,source,withSlam,sig,go);
                    runOnUiThread(()->{if(destroyed)return;setBusy(false);resultStatus.setTextColor(SUCCESS);
                        if(withSlam)lastExportedCareer=installed.filename;
                        resultStatus.setText("Installed and verified: "+installed.filename+"\n"+installed.summary+"\n\n"+firstGameSetup(withSlam));});
                    return;
                }
                final CareerEngine.Output chosen=hybrid?out.renamed(new DirectInstaller(getContentResolver()).chooseAnimationName(gameDestination,out.filename,sig,go)):out;
                SlamAnimations.Export packed=SlamAnimations.export(chosen,sourceRoster,source,withSlam&&!hybrid,sig,go,installerZip);
                runOnUiThread(()->{
                    if(destroyed)return;pending=chosen;pendingExport=packed;pendingHybrid=hybrid;
                    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(packed.mime);i.putExtra(Intent.EXTRA_TITLE,packed.filename);
                    i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    resultStatus.setText(hybrid?"Choose Downloads or a shared folder for "+packed.filename+". SLAM INIs will install after export.":"Save verified. "+packed.summary+"\nChoose an export folder.");
                    try{startActivityForResult(i,SAVE_CAREER);}catch(ActivityNotFoundException e){pending=null;pendingExport=null;pendingHybrid=false;setBusy(false);resultStatus.setText("No Android save picker is available.");}
                });
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;setBusy(false);resultStatus.setTextColor(ERROR);resultStatus.setText((install||hybrid?"Direct install failed: ":"Generation failed: ")+message(e)+(install||hybrid?"\nCheck your game folder, or use the export fallback.":""));});}
        });
    }
    private void writeOutput(Uri uri){
        final CareerEngine.Output out=pending;final SlamAnimations.Export packed=pendingExport;final boolean hybrid=pendingHybrid;pending=null;pendingExport=null;pendingHybrid=false;
        final Uri gameDestination=gameTree;final CareerEngine.Save source=career,sourceRoster=roster;final SlamAnimations.MapFile sig=sigMap,go=gotoMap;
        if(out==null||packed==null){setBusy(false);toast("The pending save was lost. Generate it again.");return;}
        if(uri.equals(rosterUri)||uri.equals(careerUri)||uri.equals(sigUri)||uri.equals(gotoUri)){setBusy(false);resultStatus.setTextColor(ERROR);resultStatus.setText("Export refused: select a new filename, not an imported file.");return;}
        worker.execute(()->{
            boolean cmgWritten=false;
            try{
                String name=displayName(uri);
                DirectInstaller installer=new DirectInstaller(getContentResolver());
                if(hybrid)installer.checkAnimationName(gameDestination,name,sig,go);
                try(OutputStream os=getContentResolver().openOutputStream(uri,"w")){
                    if(os==null)throw new IOException("The export provider did not open the file.");os.write(packed.bytes);os.flush();
                }
                // Verify the provider returned the same bytes (when its URI grants read permission).
                boolean verified=false;
                try{byte[] saved=read(uri,SlamAnimations.MAX_EXPORT_SIZE);verified=Arrays.equals(saved,packed.bytes);if(!verified)throw new IOException("Export bytes did not match the generated save.");}
                catch(SecurityException denied){/* a write-only provider may not allow readback */}
                cmgWritten=true;
                final boolean savedVerified=verified;
                final DirectInstaller.Result installed=hybrid?installer.installAnimations(gameDestination,name,sourceRoster,source,sig,go):null;
                runOnUiThread(()->{if(destroyed)return;setBusy(false);exportedUri=uri;exportedMime=packed.mime;
                    if(hybrid)lastExportedCareer=name;else if(!packed.animationFiles.isEmpty())lastExportedCareer=out.filename;
                    resultStatus.setTextColor(SUCCESS);resultStatus.setText((savedVerified?"Export verified: ":"Export written: ")+name+
                        "\n"+(hybrid?"SLAM animation INIs installed and verified.\n"+installed.summary+"\nCopy only "+name+" into %APPDATA%\\2K Sports\\NBA 2K14\\Saves inside your Windows container. Keep the filename.":packed.summary+(packed.mime.equals("application/zip")?"\nExtract the ZIP and follow its READ_ME.txt.":"\nTransfer the CMG to your Windows Saves folder."))+"\n\n"+firstGameSetup(hybrid||!packed.animationFiles.isEmpty()));
                    // The SAF URI can be shared without giving other apps broad storage access.
                    shareButton.setVisibility(View.VISIBLE);});
            }catch(Exception e){
                final boolean written=cmgWritten;
                runOnUiThread(()->{if(destroyed)return;setBusy(false);resultStatus.setTextColor(ERROR);
                    if(hybrid&&written){
                        exportedUri=uri;exportedMime=packed.mime;shareButton.setVisibility(View.VISIBLE);
                        resultStatus.setText("CMG exported, but SLAM installation failed: "+message(e)+"\nDo not expect custom animations. Check folder permissions or use Export ZIP instead.");
                    }else resultStatus.setText("Export failed: "+message(e)+"\nCheck the destination; an empty or incomplete file may remain.");
                });
            }
        });
    }
    private void share(){
        if(exportedUri==null)return;
        Intent i=new Intent(Intent.ACTION_SEND);i.setType(exportedMime);i.putExtra(Intent.EXTRA_STREAM,exportedUri);
        i.setClipData(ClipData.newRawUri("Career save",exportedUri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivity(Intent.createChooser(i,"Share career save"));}catch(ActivityNotFoundException e){toast("No sharing app available.");}
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
}
