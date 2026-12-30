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
    private static final int PICK_ROSTER=101,PICK_CAREER=102,SAVE_CAREER=103,PAGE=24;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private CareerEngine.Save roster,career;
    private CareerEngine.Player picked;
    private CareerEngine.Candidate target;
    private CareerEngine.Compatibility compatibility;
    private CareerEngine.Output pending;
    private Uri rosterUri,careerUri,exportedUri;
    private TextView rosStatus,cmgStatus,compatStatus,selectedName,selectedInfo,validation,resultStatus,listCount;
    private Button rosButton,cmgButton,generate,previous,next,shareButton;
    private EditText search;
    private Spinner teamFilter;
    private LinearLayout resultRows, details;
    private ProgressBar busyBar;
    private ScrollView scroller;
    private boolean busy=false, destroyed=false, suppressFilter=false;
    private int page=0;
    private final List<String> filterLabels=new ArrayList<>();
    private final List<Integer> filterIds=new ArrayList<>();

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        buildUI();
        refreshAll();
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
        TextView version=label("v1.0.0",12,TEXT,true);version.setPadding(dp(10),dp(6),dp(10),dp(6));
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

        LinearLayout inputs=panel();
        add(inputs,label("Import files",19,TEXT,true),4);
        add(inputs,label("Choose your roster and a fresh career made from that same roster.",13,MUTED,false),12);
        rosButton=action("Choose roster (.ROS)",false);rosButton.setOnClickListener(v->openFile(PICK_ROSTER));add(inputs,rosButton,4);
        rosStatus=label("No roster imported",13,MUTED,false);add(inputs,rosStatus,12);
        cmgButton=action("Choose career template (.CMG)",false);cmgButton.setOnClickListener(v->openFile(PICK_CAREER));add(inputs,cmgButton,4);
        cmgStatus=label("No template imported",13,MUTED,false);add(inputs,cmgStatus,8);
        compatStatus=label("",13,MUTED,false);add(inputs,compatStatus,0);add(body,inputs,12);

        LinearLayout choose=panel();
        add(choose,label("Pick your player",19,TEXT,true),10);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(TEXT);search.setHintTextColor(MUTED);
        search.setHint("Search name or face ID");search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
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

        details=panel();add(details,label("Create save",19,TEXT,true),8);
        selectedName=label("Select a player",22,TEXT,true);add(details,selectedName,3);
        selectedInfo=label("Their roster team, face ID and player slot will appear here.",14,MUTED,false);add(details,selectedInfo,10);
        validation=label("",13,MUTED,false);add(details,validation,10);
        generate=action("Generate MyCareer save",true);generate.setOnClickListener(v->confirmGenerate());add(details,generate,8);
        resultStatus=label("",13,MUTED,false);add(details,resultStatus,8);
        shareButton=action("Share generated save",false);shareButton.setVisibility(View.GONE);shareButton.setOnClickListener(v->share());
        add(details,shareButton,0);add(body,details,12);
        add(body,label("Use a new, disposable template. The app redirects the controlled player and team; it does not reset career progress, draft history, or install cyberface mods. Unofficial community utility. No game files included.",12,MUTED,false),0);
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
        add(steps,label("NBA 2K14 PC (including inside a compatible Android Windows container), your own .ROS roster, and a disposable .CMG career made from that exact roster. Cyberface mods must already be installed in the game.",14,TEXT,false),16);
        guideStep(steps,"1. Load your roster in the game","Open NBA 2K14. Use the game's Load menu to load your custom roster. Make sure the player and team you want are present.");
        guideStep(steps,"2. Create a fresh MyCareer","Start a new MyCareer while that roster is active. Create any player, finish or skip the Rookie Showcase as the game allows, advance until you are drafted onto an NBA team, and save the career. Do not use your main career.");
        guideStep(steps,"3. Find and copy the two save files","In Windows, open %APPDATA%\\2K Sports\\NBA 2K14\\Saves. For Winlator, use the container's Windows file manager and open the same path inside that container. Copy your .ROS and new .CMG to a folder Android can access, such as Downloads or a mapped shared drive. The container's drive letters and storage locations may vary.");
        guideStep(steps,"4. Import the files here","Tap Choose roster (.ROS), then Choose career template (.CMG). Select the files you just copied. The app verifies their checksums and checks that the two league rosters match.");
        guideStep(steps,"5. Pick your real NBA player","Search by player name, face ID, or team. You can filter by team. Select a player with a unique matching NBA team and confirm the name, team and cyberface file.");
        guideStep(steps,"6. Generate and export","Tap Generate MyCareer save, then Create copy. Use the Android save picker to choose a new file in Downloads or a shared folder. The original roster and template are never overwritten.");
        guideStep(steps,"7. Play your new career","Copy the exported .CMG back into the NBA 2K14 Saves folder in your Windows environment. Load it in MyCareer, check the player and team, play a game, save and reload.");
        add(steps,label("If anything goes wrong",17,AMBER,true),5);
        add(steps,label("If the app rejects a roster, create a new career with that same roster loaded. If the wrong face appears, check that the game's installed cyberface .iff matches the ID shown here. If export into the container fails, save to Downloads first and copy it from inside the container. This app does not reset draft history, attributes, contracts or career progress; unsupported rosters/players may be rejected.",14,MUTED,false),12);
        scroll.addView(steps);
        new AlertDialog.Builder(this).setTitle("How to use MyCareer Creator").setView(scroll).setPositiveButton("Got it",null).show();
    }
    private void hideKeyboard(){View v=getCurrentFocus();if(v!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);}
    private void setBusy(boolean value){
        busy=value;busyBar.setVisibility(value?View.VISIBLE:View.GONE);
        rosButton.setEnabled(!value);cmgButton.setEnabled(!value);generate.setEnabled(!value&&target!=null);
    }
    private void openFile(int code){
        if(busy)return;hideKeyboard();
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(intent,code);}catch(ActivityNotFoundException e){toast("No compatible Android file picker is available.");}
    }
    private String displayName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return c.getString(0);
        }catch(Exception ignored){}
        return "Selected file";
    }
    private byte[] read(Uri uri)throws IOException{
        try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Could not open the selected file.");
            byte[] buf=new byte[64*1024];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>CareerEngine.MAX_FILE_SIZE)throw new IOException("The selected file exceeds 16 MB.");out.write(buf,0,n);}
            return out.toByteArray();
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null){
            if(code==SAVE_CAREER){pending=null;resultStatus.setText("Export canceled. No save was written.");setBusy(false);}
            return;
        }
        Uri uri=data.getData();
        if(code==PICK_ROSTER||code==PICK_CAREER){importFile(uri,code==PICK_CAREER);return;}
        if(code==SAVE_CAREER){writeOutput(uri);}
    }
    private void importFile(Uri uri,boolean isCareer){
        setBusy(true);TextView status=isCareer?cmgStatus:rosStatus;
        status.setTextColor(MUTED);status.setText("Reading and verifying selected file…");
        worker.execute(()->{
            String filename=displayName(uri);
            try{
                CareerEngine.Save save=CareerEngine.parse(read(uri),isCareer);
                runOnUiThread(()->{
                    if(destroyed)return;
                    if(isCareer){career=save;careerUri=uri;}
                    else{roster=save;rosterUri=uri;picked=null;page=0;populateTeams();}
                    String who=isCareer&&save.controlled()!=null?"\nTemplate player: "+save.controlled().name+
                        (save.selector.unassigned()?" (fresh career)": " · "+save.teams.get(save.selector.teamId).name):"";
                    status.setText(filename+"\nChecksum valid · "+save.players.size()+" player slots"+who);
                    status.setTextColor(SUCCESS);resultStatus.setText("");shareButton.setVisibility(View.GONE);exportedUri=null;
                    setBusy(false);refreshAll();
                });
            }catch(Exception e){runOnUiThread(()->{
                if(destroyed)return;
                if(isCareer){career=null;careerUri=null;}else{roster=null;rosterUri=null;picked=null;populateTeams();}
                status.setText("Import rejected: "+message(e));status.setTextColor(ERROR);setBusy(false);refreshAll();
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
        renderPlayers();refreshSelected();
    }
    private List<CareerEngine.Player> filteredPlayers(){
        List<CareerEngine.Player> rows=new ArrayList<>();
        if(roster==null)return rows;
        int pos=teamFilter.getSelectedItemPosition(),id=pos>=0&&pos<filterIds.size()?filterIds.get(pos):-1;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(CareerEngine.Player p:roster.players){
            List<CareerEngine.Team> teams=p.nbaTeams();if(p.name.isEmpty()||teams.size()!=1)continue;
            if(id>=0&&teams.get(0).id!=id)continue;
            if(!q.isEmpty()&&!p.name.toLowerCase(Locale.ROOT).contains(q)&&!Integer.toString(p.face).contains(q)&&!p.teamLabel().toLowerCase(Locale.ROOT).contains(q))continue;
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
            LinearLayout main=vertical();main.addView(label(p.name,16,TEXT,true));main.addView(label(p.teamLabel()+"  ·  Face "+p.face,12,MUTED,false));
            row.addView(main,new LinearLayout.LayoutParams(0,-2,1));row.addView(label(p==picked?"✓":"›",20,p==picked?ACCENT:MUTED,true));
            row.setContentDescription(p.name+", "+p.teamLabel()+", cyberface "+p.face);
            row.setOnClickListener(v->{if(busy)return;hideKeyboard();picked=p;resultStatus.setText("");shareButton.setVisibility(View.GONE);exportedUri=null;renderPlayers();refreshSelected();scroller.post(()->scroller.smoothScrollTo(0,details.getTop()));});
            add(resultRows,row,5);
        }
    }
    private void refreshSelected(){
        target=null;
        if(picked==null){selectedName.setText("Select a player");selectedInfo.setText("Their roster team, face ID and player slot will appear here.");validation.setText("Choose an eligible NBA player.");validation.setTextColor(MUTED);}
        else{
            selectedName.setText(picked.name);selectedInfo.setText(picked.teamLabel()+"\nCyberface: "+picked.faceFile()+"  ·  Slot "+picked.id);
            try{target=CareerEngine.candidate(roster,career,picked);validation.setText("Ready. Name, cyberface and team match the career.");validation.setTextColor(SUCCESS);}
            catch(IllegalArgumentException e){validation.setText(message(e));validation.setTextColor(AMBER);}
        }
        generate.setEnabled(target!=null&&!busy);generate.setAlpha(target!=null&&!busy?1f:.45f);
    }
    private void confirmGenerate(){
        if(busy||target==null)return;
        new AlertDialog.Builder(this).setTitle("Create "+target.player.name+" career?")
            .setMessage("Team: "+target.team.name+"\nCyberface: "+target.player.faceFile()+
                "\n\nA new copy will be exported. The original files are never edited. This app changes the control selector, not existing career progress. Use a fresh template and test the exported save in-game.")
            .setNegativeButton("Cancel",null).setPositiveButton("Create copy",(d,w)->generateCopy()).show();
    }
    private void generateCopy(){
        if(busy||target==null)return;
        setBusy(true);CareerEngine.Save source=career;CareerEngine.Candidate candidate=target;
        resultStatus.setTextColor(MUTED);resultStatus.setText("Creating and checking save…");shareButton.setVisibility(View.GONE);
        worker.execute(()->{
            try{
                CareerEngine.Output out=CareerEngine.generate(source,candidate);
                // Independently re-parse the finished bytes; prevent valid CRC but wrong player/team.
                CareerEngine.Save check=CareerEngine.parse(out.bytes,true);
                if(check.selector==null||check.selector.playerId!=candidate.player.id||check.selector.teamId!=candidate.team.id
                    ||check.controlled().face!=candidate.player.face||!check.controlled().name.equals(candidate.player.name))
                    throw new IOException("Re-parsed save did not match the selected player.");
                runOnUiThread(()->{
                    if(destroyed)return;pending=out;
                    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/octet-stream");i.putExtra(Intent.EXTRA_TITLE,out.filename);
                    i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    resultStatus.setText("Save verified. Choose an export folder.");
                    try{startActivityForResult(i,SAVE_CAREER);}catch(ActivityNotFoundException e){pending=null;setBusy(false);resultStatus.setText("No Android save picker is available.");}
                });
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;setBusy(false);resultStatus.setTextColor(ERROR);resultStatus.setText("Generation failed: "+message(e));});}
        });
    }
    private void writeOutput(Uri uri){
        final CareerEngine.Output out=pending;pending=null;
        if(out==null){setBusy(false);toast("The pending save was lost. Generate it again.");return;}
        if(uri.equals(rosterUri)||uri.equals(careerUri)){setBusy(false);resultStatus.setTextColor(ERROR);resultStatus.setText("Export refused: select a new filename, not an imported file.");return;}
        worker.execute(()->{
            try{
                try(OutputStream os=getContentResolver().openOutputStream(uri,"w")){
                    if(os==null)throw new IOException("The export provider did not open the file.");os.write(out.bytes);os.flush();
                }
                // Verify the provider returned the same bytes (when its URI grants read permission).
                boolean verified=false;
                try{byte[] saved=read(uri);verified=Arrays.equals(saved,out.bytes);if(!verified)throw new IOException("Export bytes did not match the generated save.");}
                catch(SecurityException denied){/* a write-only provider may not allow readback */}
                final boolean savedVerified=verified;String name=displayName(uri);
                runOnUiThread(()->{if(destroyed)return;setBusy(false);exportedUri=uri;
                    resultStatus.setTextColor(SUCCESS);resultStatus.setText((savedVerified?"Export verified: ":"Export written: ")+name+
                        "\n"+out.changedBytes+" bytes changed · CRC32 "+String.format(Locale.ROOT,"%08X",out.checksum)+"\nTest the file in NBA 2K14.");
                    // The SAF URI can be shared without giving other apps broad storage access.
                    shareButton.setVisibility(View.VISIBLE);});
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;setBusy(false);resultStatus.setTextColor(ERROR);resultStatus.setText("Export could not be verified: "+message(e)+". Check the destination before using it.");});}
        });
    }
    private void share(){
        if(exportedUri==null)return;
        Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/octet-stream");i.putExtra(Intent.EXTRA_STREAM,exportedUri);
        i.setClipData(ClipData.newRawUri("Career save",exportedUri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivity(Intent.createChooser(i,"Share career save"));}catch(ActivityNotFoundException e){toast("No sharing app available.");}
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
}
