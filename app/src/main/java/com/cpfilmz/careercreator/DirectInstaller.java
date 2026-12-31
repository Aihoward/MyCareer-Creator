package com.cpfilmz.careercreator;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;

/** SAF-only installation. Never accesses other apps' private storage. Existing
 * files are protected except explicit backed-up cyberface replacements. */
public final class DirectInstaller {
    private static final String[] PROJ={
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_FLAGS,
        DocumentsContract.Document.COLUMN_SIZE
    };
    private final ContentResolver resolver;
    public DirectInstaller(ContentResolver resolver){this.resolver=resolver;}
    private static final class Node {
        final Uri uri,tree;final String id,name,mime;final int flags;final long size;
        Node(Uri tree,String id,String name,String mime,int flags,long size){
            this.tree=tree;this.id=id;this.name=name;this.mime=mime;this.flags=flags;this.size=size;
            uri=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        }
        boolean directory(){return DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);}
        boolean canCreate(){return directory()&&(flags&DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE)!=0;}
    }
    private Node root(Uri tree)throws IOException{
        if(tree==null)throw new IOException("Required folder is not configured.");
        String id=DocumentsContract.getTreeDocumentId(tree);
        Uri document=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        try(Cursor c=resolver.query(document,PROJ,null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException("Folder is unavailable. Select it again.");
            Node n=new Node(tree,c.getString(0),c.getString(1),c.getString(2),c.getInt(3),c.isNull(4)?-1:c.getLong(4));
            if(!n.directory())throw new IOException("Select a folder.");
            return n;
        }
    }
    private List<Node> children(Node n)throws IOException{
        ArrayList<Node> out=new ArrayList<>();
        Uri q=DocumentsContract.buildChildDocumentsUriUsingTree(n.tree,n.id);
        try(Cursor c=resolver.query(q,PROJ,null,null,null)){
            if(c==null)throw new IOException("Cannot list "+n.name+". Check storage access.");
            while(c.moveToNext())out.add(new Node(n.tree,c.getString(0),c.getString(1),c.getString(2),c.getInt(3),c.isNull(4)?-1:c.getLong(4)));
        }
        return out;
    }
    private Node child(Node parent,String name,boolean directory)throws IOException{
        Node found=null;
        for(Node n:children(parent))if(n.name.equalsIgnoreCase(name)){
            if(found!=null||n.directory()!=directory)throw new IOException("Ambiguous or wrong type: "+name);
            found=n;
        }
        if(found==null)throw new IOException("Missing "+name+" inside "+parent.name+".");
        return found;
    }
    /** Absence is distinct from an inaccessible, duplicate, or wrong-type path. */
    private Node optionalChild(Node parent,String name,boolean directory)throws IOException{
        Node found=null;
        for(Node n:children(parent))if(n.name.equalsIgnoreCase(name)){
            if(found!=null||n.directory()!=directory)throw new IOException("Ambiguous or wrong type: "+name);
            found=n;
        }
        return found;
    }
    private byte[] readIni(Node file)throws IOException{
        try(InputStream in=resolver.openInputStream(file.uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Could not open "+file.name);
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1){
                if(out.size()+n>SlamAnimations.MAX_INI_SIZE)throw new IOException("Animation INI exceeds 1 MB.");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    private Set<String> names(Node n)throws IOException{
        Set<String> names=new LinkedHashSet<>();for(Node c:children(n))names.add(c.name);return names;
    }
    public static final class FaceScan{
        public final FacePack.Catalog catalog;public final long available;
        public final Set<Integer> installed;public final ZipDirectoryProbe.Result central;
        private final Map<String,Node> source;private final Uri gameTree,zip;
        FaceScan(FacePack.Catalog catalog,long available,Set<Integer> installed,Map<String,Node> source,Uri gameTree,Uri zip,ZipDirectoryProbe.Result central){
            this.central=central;this.catalog=catalog;this.available=available;this.installed=Collections.unmodifiableSet(new HashSet<>(installed));this.source=source;this.gameTree=gameTree;this.zip=zip;
        }
    }
    /** Scan only the selected extracted pack; never enumerate unrelated storage. */
    private void indexPack(Node folder,String path,int depth,int[] visited,Set<String> seen,FacePack.Catalog catalog,Map<String,Node> source,FacePack.Progress progress,boolean deep,long[] bytesRead)throws IOException{
        if(depth>12)throw new IOException("Pack directory nesting is too deep. Select a smaller extracted folder.");
        if(!seen.add(folder.id))throw new IOException("Duplicate or circular folder in face pack.");
        for(Node n:children(folder)){
            if(Thread.currentThread().isInterrupted())throw new IOException("Scan cancelled.");
            if(++visited[0]>FacePack.MAX_ENTRIES)throw new IOException("Pack exceeds the 40,000-entry scan limit. Select a smaller extracted folder.");
            String name=FacePack.safePath(path+n.name);catalog.register(name);
            if(n.directory()){catalog.record(name+"/",0,-1,-1,"DIRECTORY");indexPack(n,name+"/",depth+1,visited,seen,catalog,source,progress,deep,bytesRead);}
            else if(FacePack.face(name)){
                long size=n.size;byte[] sha=null;
                if(size<0||(deep&&size>0&&size<=FaceSync.MAX_FACE_BYTES))try(InputStream in=resolver.openInputStream(n.uri)){
                    if(in==null)throw new IOException("Pack file unavailable.");
                    MessageDigest digest=deep?FacePack.digest():null;
                    byte[] buf=new byte[65536];int count;size=0;
                    while((count=in.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new IOException("Scan cancelled.");
                        size+=count;bytesRead[0]+=count;if(bytesRead[0]>FacePack.MAX_SCAN_BYTES)throw new IOException("Pack exceeds 64 GiB scan budget.");
                        if(size>FaceSync.MAX_FACE_BYTES)break;if(digest!=null)digest.update(buf,0,count);
                    }
                    if(size<=FaceSync.MAX_FACE_BYTES&&digest!=null)sha=digest.digest();
                    if(n.size>=0&&size!=n.size)throw new IOException("Pack file changed while scanning: "+name);
                }
                catalog.addAsset(name,size,sha);source.put(name,n);catalog.record(name,size,-1,-1,catalog.faceStatus(name,size));
            }else if(FacePack.nested(name)){catalog.nested++;catalog.record(name,n.size,-1,-1,"NESTED_ARCHIVE_NOT_OPENED");}
            else{
                int limit=catalog.metaLimit(name);String status=limit>0?"METADATA_LIMIT":"OTHER_FILE";
                if(limit>0&&catalog.takeMetadata(name)){
                    if(n.size>limit){catalog.ignoredMetadata++;catalog.record(name,n.size,-1,-1,"METADATA_TOO_LARGE");continue;}
                    try(InputStream in=resolver.openInputStream(n.uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        if(in==null)throw new IOException("Metadata unavailable.");
                        byte[] buf=new byte[16384];int count;while((count=in.read(buf))!=-1){if(count>limit-out.size())throw new IOException("Metadata exceeds limit.");out.write(buf,0,count);}
                        int before=catalog.maps,ignored=catalog.ignoredMetadata;catalog.metadata(name,out.toByteArray());status=catalog.maps>before?"MAP_PARSED":catalog.ignoredMetadata>ignored?"METADATA_UNREADABLE":"NO_RECOGNIZED_MAP";
                    }catch(Exception e){catalog.ignoredMetadata++;status="METADATA_UNREADABLE_OR_TOO_LARGE";}
                }
                catalog.record(name,n.size,-1,-1,status);
            }
            if(progress!=null&&visited[0]%40==0)progress.report("Scanning folder: "+visited[0]+" entries"+(deep?" • "+String.format(Locale.ROOT,"%.1f GiB hashed",bytesRead[0]/1073741824.0):""));
        }
    }
    private Set<Integer> installedFaces(Node game)throws IOException{
        Set<Integer> ids=new HashSet<>();
        for(Node n:children(game)){int id=FaceSync.fileId(n.name);if(!n.directory()&&id>=0)ids.add(id);}
        return ids;
    }
    /** Name lookup checks only the game directory, never reads or extracts the source archive. */
    public Set<Integer> inspectFaceIds(Uri gameTree)throws IOException{
        validateGame(gameTree);return installedFaces(root(gameTree));
    }
    /** Retain the catalog and checked source digests while refreshing target filenames. */
    public FaceScan refreshFaces(FaceScan snapshot)throws IOException{
        Set<Integer> ids=inspectFaceIds(snapshot.gameTree);
        return new FaceScan(snapshot.catalog,availableBytes(snapshot.gameTree),ids,snapshot.source,snapshot.gameTree,snapshot.zip,snapshot.central);
    }
    /** Best effort only: many SAF providers do not expose a reliable free-space value. */
    private long availableBytes(Uri tree){
        try{
            String id=DocumentsContract.getTreeDocumentId(tree);
            Uri roots=DocumentsContract.buildRootsUri(tree.getAuthority());
            String[] projection={DocumentsContract.Root.COLUMN_DOCUMENT_ID,DocumentsContract.Root.COLUMN_AVAILABLE_BYTES};
            try(Cursor c=resolver.query(roots,projection,null,null,null)){
                if(c!=null)while(c.moveToNext()){
                    String base=c.getString(0);
                    if(base!=null&&(id.equals(base)||id.startsWith(base.endsWith(":")||base.endsWith("/")?base:base+"/"))&&!c.isNull(1)){long n=c.getLong(1);return n>=0?n:-1;}
                }
            }
        }catch(Exception ignored){}
        return -1;
    }
    public FaceScan scanFaces(Uri gameTree,Uri pack,boolean zip,FacePack.Progress progress,FacePackMemory cache,boolean force,boolean deep)throws IOException{
        Node game=null;
        if(gameTree!=null){validateGame(gameTree);if(gameTree.equals(pack))throw new IOException("Choose a separate face pack, not the target game folder.");game=root(gameTree);}
        Map<String,Node> source=new HashMap<>();FacePack.Catalog catalog;ZipDirectoryProbe.Result central=null;
        if(zip){
            if(progress!=null)progress.report("Checking ZIP directory and saved index…");
            long length=-1;
            try(Cursor c=resolver.query(pack,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))length=c.getLong(0);}catch(Exception ignored){}
            try{
                android.os.ParcelFileDescriptor fd=resolver.openFileDescriptor(pack,"r");
                if(fd==null)throw new IOException("ZIP descriptor unavailable.");
                try(android.os.ParcelFileDescriptor.AutoCloseInputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(fd)){
                    central=ZipDirectoryProbe.probe(in.getChannel());
                    if(!central.complete&&central.bytes<0)central=ZipDirectoryProbe.Result.unavailable(length,central.note);
                }
            }catch(Exception e){central=ZipDirectoryProbe.Result.unavailable(length,"Provider does not expose a seekable ZIP descriptor.");}
            catalog=!force&&cache!=null?cache.load(pack.toString(),central):null;
            if(catalog==null){
                catalog=FacePack.scanZip(resolver.openInputStream(pack),progress);
                if(cache!=null)try{cache.save(pack.toString(),catalog,central);}catch(IOException ignored){}
            }else if(progress!=null)progress.report("Verified saved ZIP index — no full decompression needed.");
        }
        else{catalog=new FacePack.Catalog();indexPack(root(pack),"",0,new int[]{0},new HashSet<>(),catalog,source,progress,deep,new long[]{0});}
        return new FaceScan(catalog,gameTree==null?-1:availableBytes(gameTree),game==null?Collections.emptySet():installedFaces(game),source,gameTree,zip?pack:null,central);
    }
    private byte[] hash(InputStream input,long limit)throws Exception{
        try(InputStream in=input){
            if(in==null)throw new IOException("Could not open file for verification.");
            MessageDigest sha=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];long count=0;int n;
            while((n=in.read(b))!=-1){count+=n;if(count>limit)throw new IOException("Source size changed.");sha.update(b,0,n);}
            if(count!=limit)throw new IOException("Source size changed or short copy.");
            return sha.digest();
        }
    }
    /** Read only one selected asset, verified against the ZIP scan (or folder size).
     * The inspected byte array is also the exact byte array used for manual installation. */
    public byte[] inspectFace(FaceScan scan,FacePack.Asset asset,FacePack.Progress progress)throws IOException{
        if(!scan.catalog.assets.contains(asset)||!asset.usable())throw new IOException("Select a usable face from this scan.");
        final byte[][] result={null};
        if(scan.zip!=null){
            FacePack.selected(resolver.openInputStream(scan.zip),Collections.singleton(asset),(a,in)->{
                result[0]=readExactFace(in,a);
                if(a.sha==null||!Arrays.equals(a.sha,FacePack.digest().digest(result[0])))throw new IOException("ZIP face changed since scan.");
            },progress);
        }else{
            Node node=scan.source.get(asset.path);if(node==null)throw new IOException("Face not found in the folder. Scan again.");
            try(InputStream in=resolver.openInputStream(node.uri)){result[0]=readExactFace(in,asset);}
            if(asset.sha!=null&&!Arrays.equals(asset.sha,FacePack.digest().digest(result[0])))throw new IOException("Folder face changed since deep scan.");
        }
        if(result[0]==null)throw new IOException("Face not found.");
        return result[0];
    }
    private static byte[] readExactFace(InputStream in,FacePack.Asset a)throws IOException{
        if(in==null||!a.usable())throw new IOException("Face unavailable or too large.");
        byte[] bytes=new byte[(int)a.size];int p=0;
        while(p<bytes.length){int n=in.read(bytes,p,bytes.length-p);if(n<=0)throw new IOException("Face length changed.");p+=n;}
        if(in.read()!=-1)throw new IOException("Face length changed.");
        return bytes;
    }
    /** Exact numeric slot lookup. Refuse duplicate IDs, folders and aliases. */
    private Node faceNode(Node game,int id)throws IOException{
        Node result=null;String name="png"+id+".iff";
        for(Node n:children(game))if(FaceSync.fileId(n.name)==id){
            if(result!=null||n.directory()||!n.name.equalsIgnoreCase(name))throw new IOException("Ambiguous or noncanonical face slot: "+name);
            result=n;
        }
        return result;
    }
    private byte[] faceBytes(Node n)throws IOException{
        if(n==null)return null;
        try(InputStream in=resolver.openInputStream(n.uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Face unavailable: "+n.name);
            byte[] buf=new byte[65536];int count;
            while((count=in.read(buf))!=-1){if(count>FaceSync.MAX_FACE_BYTES-out.size())throw new IOException("Face exceeds backup size limit.");out.write(buf,0,count);}
            return out.toByteArray();
        }
    }
    private void overwriteExact(Node n,byte[] bytes)throws IOException{
        try(OutputStream out=resolver.openOutputStream(n.uri,"wt")){
            if(out==null)throw new IOException("Cannot write "+n.name);out.write(bytes);out.flush();
        }
        if(!Arrays.equals(bytes,faceBytes(n)))throw new IOException("Write verification failed for "+n.name);
    }
    FaceHistory.Access faceAccess(Uri tree)throws IOException{
        validateGame(tree);Node game=root(tree);
        return new FaceHistory.Access(){
            public byte[] read(int id)throws IOException{return faceBytes(faceNode(game,id));}
            public void write(int id,byte[] old,byte[] data)throws IOException{
                Node n=faceNode(game,id);if(!Arrays.equals(old,faceBytes(n)))throw new IOException("Face changed since confirmation.");
                if(old==null){
                    List<Uri> created=new ArrayList<>();
                    try{writeNew(game,"png"+id+".iff","application/octet-stream",data,created);}
                    catch(Exception e){throw rollback(created,"png"+id+".iff",e);}
                }else{
                    if((n.flags&DocumentsContract.Document.FLAG_SUPPORTS_WRITE)==0)throw new IOException("Provider does not allow replacing this file.");
                    try{overwriteExact(n,data);}
                    catch(Exception e){
                        try{overwriteExact(n,old);}catch(Exception recovery){throw new IOException("Write failed and immediate rollback failed. Export the original recovery backup before playing.",recovery);}
                        throw new IOException("Replacement failed; original bytes restored.",e);
                    }
                }
            }
            public void remove(int id,byte[] expected)throws IOException{
                Node n=faceNode(game,id);if(n==null||!Arrays.equals(expected,faceBytes(n)))throw new IOException("Face changed since confirmation.");
                if((n.flags&DocumentsContract.Document.FLAG_SUPPORTS_DELETE)==0||!DocumentsContract.deleteDocument(resolver,n.uri))throw new IOException("Provider refused to remove "+n.name);
            }
        };
    }
    /** Install exact inspected bytes; replacement requires explicit selection and a verified backup. */
    public String installInspectedFace(Uri tree,AutoFaceSync.Match match,byte[] bytes,FaceHistory history,boolean replace)throws IOException{
        if(match==null||match.kind!=AutoFaceSync.Kind.MANUAL||!FaceSync.validId(match.player.face)||bytes==null||bytes.length!=match.source.size||!match.source.usable())throw new IOException("Invalid inspected face selection.");
        validateGame(tree);FaceSync.requireSpace(bytes.length,availableBytes(tree));
        byte[] expected=FacePack.digest().digest(bytes);
        if(match.source.sha!=null&&!Arrays.equals(expected,match.source.sha))throw new IOException("Inspected face differs from scan.");
        history.apply(tree.toString(),match.player.name,match.player.face,bytes,replace,faceAccess(tree));
        return "Installed and SHA-256 verified "+match.filename()+" for "+match.player.name+". "+(replace?"Original face backed up.":"New face can be removed via undo.")+" Roster unchanged.";
    }
    /** Preserve completed verified files; roll back only a failed new item. */
    public String installFaces(FaceScan scan,List<AutoFaceSync.Match> matches,FacePack.Progress progress,FaceHistory history)throws IOException{
        if(scan.central!=null&&scan.central.differences(scan.catalog)>0)throw new IOException("ZIP scan and central directory differ. Do not install from this scan.");
        validateGame(scan.gameTree);Node game=root(scan.gameTree);
        FaceSync.requireSpace(AutoFaceSync.bytes(matches),availableBytes(scan.gameTree));
        int[] done={0};long[] bytes={0};StringBuilder log=new StringBuilder();
        Set<Integer> existing=installedFaces(game);Set<Integer> planned=new HashSet<>();
        Map<String,AutoFaceSync.Match> paths=new HashMap<>();
        for(AutoFaceSync.Match m:matches){
            if(!FaceSync.validId(m.player.face)||existing.contains(m.player.face)||!planned.add(m.player.face))throw new IOException("Target changed or conflicts with another selected face. Scan again.");
            if(paths.put(m.source.path,m)!=null||!scan.catalog.assets.contains(m.source))throw new IOException("Invalid or duplicate pack selection.");
        }
        class Writer{
            void write(AutoFaceSync.Match m,InputStream input,byte[] expected)throws IOException{
                try{
                    FaceSync.requireSpace(m.source.size,availableBytes(scan.gameTree));
                    byte[] inspected=readExactFace(input,m.source);
                    if(expected==null||!Arrays.equals(expected,FaceHistory.sha(inspected)))throw new IOException("Source changed since scan.");
                    history.apply(scan.gameTree.toString(),m.player.name,m.player.face,inspected,false,faceAccess(scan.gameTree));
                    done[0]++;bytes[0]+=m.source.size;
                    log.append(m.player.name).append(" — Your roster: ").append(m.player.team.isEmpty()?"No current NBA team":m.player.team).append("\nPack path: ").append(m.source.path).append(" → ").append(m.filename()).append(" (").append(m.evidence()).append(")\n");
                    if(progress!=null)progress.report("Installed and verified "+done[0]+" / "+matches.size()+" faces");
                }catch(Exception e){throw new IOException(e.getMessage(),e);}
            }
        }
        Writer writer=new Writer();
        try{
            if(scan.zip!=null){
                List<FacePack.Asset> selected=new ArrayList<>();for(AutoFaceSync.Match m:matches)selected.add(m.source);
                FacePack.selected(resolver.openInputStream(scan.zip),selected,(asset,input)->{
                    if(asset.sha==null)throw new IOException("Missing scan digest. Rescan ZIP.");
                    writer.write(paths.get(asset.path),input,asset.sha);
                },progress);
            }else for(AutoFaceSync.Match m:matches){
                if(Thread.currentThread().isInterrupted())throw new IOException("Installation cancelled.");
                Node source=scan.source.get(m.source.path);if(source==null)throw new IOException("Pack file missing; scan again.");
                byte[] expected=m.source.sha!=null?m.source.sha:hash(resolver.openInputStream(source.uri),m.source.size);
                try(InputStream in=resolver.openInputStream(source.uri)){writer.write(m,in,expected);}
            }
        }catch(Exception e){
            String reason=e.getMessage()==null?"Unknown read/write failure":e.getMessage();
            return "Stopped: "+done[0]+" verified face(s) installed; remaining files untouched.\n"+reason+"\n\n"+log;
        }
        return "Installed and SHA-256 verified "+done[0]+" face(s), "+String.format(Locale.ROOT,"%.1f MiB",bytes[0]/1048576.0)+". Original roster and existing faces unchanged.\n\n"+log;
    }
    public String validateSaves(Uri tree)throws IOException{
        Node n=root(tree);
        if(!InstallNames.isSavesPath(DocumentsContract.getTreeDocumentId(tree)))
            throw new IOException("Choose the exact AppData/Roaming/2K Sports/NBA 2K14/Saves path. If Android hides it, leave Saves unconfigured and export the CMG separately.");
        if(!n.name.equalsIgnoreCase("Saves")||!n.canCreate())throw new IOException("Select the writable NBA 2K14 Saves folder itself.");
        // The template already exists in the Saves directory; reject empty/unrelated folders.
        boolean gameSave=false;
        for(Node c:children(n))if(!c.directory()&&(c.name.toUpperCase(Locale.ROOT).endsWith(".CMG")||c.name.toUpperCase(Locale.ROOT).endsWith(".ROS")))gameSave=true;
        if(!gameSave)throw new IOException("This folder does not contain an NBA 2K14 CMG or ROS. Check the location.");
        return DocumentsContract.getTreeDocumentId(tree);
    }
    public String validateGame(Uri tree)throws IOException{
        Node n=root(tree);child(n,"nba2k14.exe",false);return DocumentsContract.getTreeDocumentId(tree);
    }
    private Node modDirectory(Node game,SlamAnimations.Kind kind)throws IOException{
        Node dir=child(child(child(game,"SLAM",true),kind.directory,true),"rosters",true);
        if(!dir.canCreate())throw new IOException("The "+kind.directory+" rosters folder is not writable.");
        return dir;
    }
    public SlamAnimations.MapFile findMap(Uri gameTree,String rosterFilename,SlamAnimations.Kind kind)throws IOException{
        validateGame(gameTree);
        Node dir=child(child(child(root(gameTree),"SLAM",true),kind.directory,true),"rosters",true);
        Node file=child(dir,rosterFilename+".ini",false);
        try(InputStream in=resolver.openInputStream(file.uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(in==null)throw new IOException("Could not open "+file.name);
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1){
                if(out.size()+n>SlamAnimations.MAX_INI_SIZE)throw new IOException("Animation INI exceeds 1 MB.");
                out.write(buf,0,n);
            }
            return SlamAnimations.parse(out.toByteArray(),file.name,rosterFilename,kind);
        }
    }
    public static final class Result{
        public final String filename,summary;
        Result(String filename,String summary){this.filename=filename;this.summary=summary;}
    }
    private void writeNew(Node folder,String name,String mime,byte[] bytes,List<Uri> created)throws IOException{
        List<Node> before=children(folder);Set<String> ids=new HashSet<>();
        for(Node n:before){ids.add(n.id);if(n.name.equalsIgnoreCase(name))throw new IOException("File already exists: "+name);}
        Uri uri=DocumentsContract.createDocument(resolver,folder.uri,mime,name);
        if(uri==null)throw new IOException("Could not create "+name+".");
        String createdId=DocumentsContract.getDocumentId(uri);
        if(ids.contains(createdId))throw new IOException("The provider returned an existing document; refusing to write.");
        created.add(uri);
        String actual;
        try(Cursor c=resolver.query(uri,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException("Cannot confirm new filename.");
            actual=c.getString(0);
        }
        if(!name.equals(actual))throw new IOException("Provider changed filename to "+actual+". No mismatch will be installed.");
        try(OutputStream os=resolver.openOutputStream(uri,"w")){
            if(os==null)throw new IOException("Could not open "+name);
            os.write(bytes);os.flush();
        }
        try(InputStream in=resolver.openInputStream(uri)){
            if(in==null)throw new IOException("Cannot verify "+name);
            byte[] buf=new byte[65536];int n,at=0;
            while((n=in.read(buf))!=-1){
                if(at+n>bytes.length)throw new IOException("Length mismatch: "+name);
                for(int i=0;i<n;i++)if(buf[i]!=bytes[at+i])throw new IOException("Byte mismatch: "+name);
                at+=n;
            }
            if(at!=bytes.length)throw new IOException("Short write: "+name);
        }
    }
    public static final class CareerMaps{
        public final Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps;
        public final String summary;
        CareerMaps(Map<SlamAnimations.Kind,SlamAnimations.MapFile> maps,String summary){
            this.maps=Collections.unmodifiableMap(new EnumMap<>(maps));this.summary=summary;
        }
    }
    /** Detection is based on exact matching career filenames in the selected game folder. */
    public CareerMaps findCareerMaps(Uri gameTree,String careerName)throws IOException{
        if(!InstallNames.isExportedCareerName(careerName))throw new IOException("The selected career filename is not supported for exact-name SLAM detection.");
        validateGame(gameTree);
        Node slam=optionalChild(root(gameTree),"SLAM",true);
        EnumMap<SlamAnimations.Kind,SlamAnimations.MapFile> found=new EnumMap<>(SlamAnimations.Kind.class);
        StringBuilder summary=new StringBuilder();
        for(SlamAnimations.Kind kind:SlamAnimations.Kind.values()){
            if(summary.length()>0)summary.append("\n");
            summary.append(kind.directory).append(": ");
            try{
                Node plugin=slam==null?null:optionalChild(slam,kind.directory,true);
                Node dir=plugin==null?null:optionalChild(plugin,"rosters",true);
                Node original=dir==null?null:optionalChild(dir,careerName+".ini",false);
                if(original==null){summary.append("no matching INI");continue;}
                SlamAnimations.MapFile map=SlamAnimations.parseCareerIni(readIni(original),careerName,kind);
                if(map.count()==0){summary.append("matching file is empty");continue;}
                found.put(kind,map);summary.append("matched ").append(original.name).append(" (").append(map.count()).append(" entries)");
            }catch(Exception e){summary.append("cannot read match: ").append(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
        }
        return new CareerMaps(found,summary.toString());
    }
    public Result exportEdit(Uri destination,CareerEditor.Output output)throws IOException{return exportEdit(destination,null,output);}
    /** One transaction: install new exact-name sidecars, then write the edited CMG. */
    public Result exportEdit(Uri destination,Uri gameTree,CareerEditor.Output output)throws IOException{
        Node dir=root(destination);if(!dir.canCreate())throw new IOException("Choose a writable export folder.");
        if(optionalChild(dir,output.filename,false)!=null)throw new IOException("File already exists: "+output.filename+". Choose a different new career name.");
        EnumMap<SlamAnimations.Kind,Node> mods=new EnumMap<>(SlamAnimations.Kind.class);
        if(!output.animationFiles.isEmpty()){
            if(!output.filename.equals(output.careerName)||!InstallNames.isExportedCareerName(output.careerName))
                throw new IOException("Invalid matching animation filename.");
            validateGame(gameTree);Node game=root(gameTree);
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:output.animationFiles.entrySet()){
                SlamAnimations.parseCareerIni(e.getValue(),output.careerName,e.getKey());
                Node mod=modDirectory(game,e.getKey());
                if(optionalChild(mod,output.careerName+".ini",false)!=null)throw new IOException("An animation INI already exists for "+output.careerName+". Choose another new name.");
                mods.put(e.getKey(),mod);
            }
        }
        List<Uri> created=new ArrayList<>();
        StringBuilder summary=new StringBuilder();
        try{
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:output.animationFiles.entrySet()){
                writeNew(mods.get(e.getKey()),output.careerName+".ini","application/octet-stream",e.getValue(),created);
                summary.append(e.getKey().directory).append(": installed ").append(output.careerName).append(".ini\n");
            }
            writeNew(dir,output.filename,output.mime,output.bytes,created);
            summary.append("New copy written and verified. Your original remains unchanged.");
            return new Result(output.filename,summary.toString());
        }catch(Exception e){throw rollback(created,output.filename,e);}
    }
    private EnumMap<SlamAnimations.Kind,Node> animationDirs(Uri gameTree,SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        validateGame(gameTree);Node game=root(gameTree);
        EnumMap<SlamAnimations.Kind,Node> mods=new EnumMap<>(SlamAnimations.Kind.class);
        if(sig!=null)mods.put(SlamAnimations.Kind.SIGNATURE,modDirectory(game,SlamAnimations.Kind.SIGNATURE));
        if(go!=null)mods.put(SlamAnimations.Kind.GOTO,modDirectory(game,SlamAnimations.Kind.GOTO));
        if(mods.isEmpty())throw new IOException("No animation INI selected.");
        return mods;
    }
    /** Hybrid mode must not open or require access to the Windows Saves directory. */
    public String chooseAnimationName(Uri gameTree,String preferred,SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        List<Set<String>> used=new ArrayList<>();
        for(Node n:animationDirs(gameTree,sig,go).values())used.add(names(n));
        return InstallNames.unique(preferred,Collections.emptySet(),used);
    }
    private EnumMap<SlamAnimations.Kind,Node> checkAnimationDirs(Uri gameTree,String filename,SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        if(!InstallNames.isExportedCareerName(filename))throw new IOException("Choose a simple .CMG filename, such as Flagg.CMG or Flagg_2.CMG.");
        EnumMap<SlamAnimations.Kind,Node> mods=animationDirs(gameTree,sig,go);
        for(Node dir:mods.values())for(String name:names(dir))
            if(name.equalsIgnoreCase(filename+".ini"))throw new IOException("An animation file already exists for "+filename+". Export with a different filename.");
        return mods;
    }
    public void checkAnimationName(Uri gameTree,String filename,SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        checkAnimationDirs(gameTree,filename,sig,go);
    }
    public Result installAnimations(Uri gameTree,String filename,CareerEngine.Save roster,CareerEngine.Save career,
                                    SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        EnumMap<SlamAnimations.Kind,Node> mods=checkAnimationDirs(gameTree,filename,sig,go);
        SlamAnimations.AnimationPayload payload=SlamAnimations.prepare(filename,roster,career,sig,go);
        List<Uri> created=new ArrayList<>();
        try{
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:payload.files.entrySet())
                writeNew(mods.get(e.getKey()),filename+".ini","application/octet-stream",e.getValue(),created);
            return new Result(filename,payload.summary);
        }catch(Exception e){throw rollback(created,filename,e);}
    }
    /**
     * Copy matching career-specific INIs after the game's one-time Save As.
     * Preflight both extensions before writing. Never opens Windows Saves or edits the originals.
     */
    public Result aliasAnimations(Uri gameTree,String source,String destination)throws IOException{
        AnimationAliases.validateNames(source,destination);
        validateGame(gameTree);
        Node slam=child(root(gameTree),"SLAM",true);
        Map<SlamAnimations.Kind,Node> dirs=new EnumMap<>(SlamAnimations.Kind.class);
        Map<SlamAnimations.Kind,byte[]> copies=new EnumMap<>(SlamAnimations.Kind.class);
        StringBuilder summary=new StringBuilder();
        int found=0;
        for(SlamAnimations.Kind kind:SlamAnimations.Kind.values()){
            Node plugin=optionalChild(slam,kind.directory,true);
            Node dir=plugin==null?null:optionalChild(plugin,"rosters",true);
            Node original=dir==null?null:optionalChild(dir,source+".ini",false);
            if(summary.length()>0)summary.append("\n");
            summary.append(kind.directory).append(": ");
            if(original==null){summary.append("no matching source INI; skipped");continue;}
            found++;
            byte[] bytes=readIni(original);
            Node existing=optionalChild(dir,destination+".ini",false);
            AnimationAliases.Decision decision=AnimationAliases.decide(kind,source,destination,bytes,existing==null?null:readIni(existing));
            if(decision==AnimationAliases.Decision.ALREADY_MATCHES){summary.append("identical destination already exists");continue;}
            if(!dir.canCreate())throw new IOException("The "+kind.directory+" rosters folder is not writable.");
            dirs.put(kind,dir);copies.put(kind,bytes);summary.append("copied and verified");
        }
        if(found==0)throw new IOException("No matching career INI was found for "+source+". Check the original filename and game folder.");
        List<Uri> created=new ArrayList<>();
        try{
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:copies.entrySet())
                writeNew(dirs.get(e.getKey()),destination+".ini","application/octet-stream",e.getValue(),created);
            return new Result(destination,summary.toString());
        }catch(Exception e){throw rollback(created,destination,e);}
    }
    private IOException rollback(List<Uri> created,String filename,Exception e){
        int left=0;
        for(int i=created.size()-1;i>=0;i--)try{
            if(!DocumentsContract.deleteDocument(resolver,created.get(i)))left++;
        }catch(Exception ignored){left++;}
        String reason=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
        return new IOException(reason+(left>0?"\n"+left+" newly created file(s) may remain under "+filename+"; check before retrying.":"\nNo new installed files remain."),e);
    }
    /** One batch item, fully preflighted and verified. Each item rolls back only its own new files. */
    public Result exportBatchItem(Uri destination,Uri gameTree,CareerEngine.Output out,CareerEngine.Save roster,
                                  CareerEngine.Save career,CareerBatch.Mode mode,SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        Node folder=root(destination);
        if(!folder.canCreate())throw new IOException("Choose a writable export folder.");
        EnumMap<SlamAnimations.Kind,Node> mods=new EnumMap<>(SlamAnimations.Kind.class);
        if(mode==CareerBatch.Mode.HYBRID)mods=animationDirs(gameTree,sig,go);
        List<Set<String>> taken=new ArrayList<>();
        for(Node dir:mods.values())taken.add(names(dir));
        CareerBatch.Plan plan=CareerBatch.plan(out,roster,career,mode,sig,go,names(folder),taken);
        List<Uri> created=new ArrayList<>();
        try{
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:plan.sidecars.entrySet())
                writeNew(mods.get(e.getKey()),plan.careerName+".ini","application/octet-stream",e.getValue(),created);
            writeNew(folder,plan.output.filename,plan.output.mime,plan.output.bytes,created);
            return new Result(plan.output.filename,plan.summary);
        }catch(Exception e){throw rollback(created,plan.output.filename,e);}
    }
    /** Attach only after the caller verified the selected CMG against the exact source template. */
    public Result attachVerifiedAnimations(Uri gameTree,String name,CareerEngine.Save roster,CareerEngine.Save career,
                                           SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        if(!InstallNames.isExportedCareerName(name))throw new IOException("Invalid exported CMG filename.");
        EnumMap<SlamAnimations.Kind,Node> mods=animationDirs(gameTree,sig,go);
        SlamAnimations.AnimationPayload payload=SlamAnimations.prepare(name,roster,career,sig,go);
        Map<SlamAnimations.Kind,byte[]> existing=new EnumMap<>(SlamAnimations.Kind.class);
        for(SlamAnimations.Kind kind:payload.files.keySet()){
            Node old=optionalChild(mods.get(kind),name+".ini",false);
            if(old!=null)existing.put(kind,readIni(old));
        }
        Map<SlamAnimations.Kind,byte[]> missing=CareerBatch.missingSidecars(payload.files,existing);
        StringBuilder summary=new StringBuilder();
        for(SlamAnimations.Kind kind:payload.files.keySet())
            summary.append(kind.directory).append(missing.containsKey(kind)?": copied and verified\n":": identical INI already exists\n");
        List<Uri> created=new ArrayList<>();
        try{
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:missing.entrySet())
                writeNew(mods.get(e.getKey()),name+".ini","application/octet-stream",e.getValue(),created);
            return new Result(name,summary.toString().trim());
        }catch(Exception e){throw rollback(created,name,e);}
    }
    public Result install(Uri savesTree,Uri gameTree,CareerEngine.Output output,CareerEngine.Save roster,
                          CareerEngine.Save career,boolean slam,SlamAnimations.MapFile sig,SlamAnimations.MapFile go)throws IOException{
        validateSaves(savesTree);
        Node saves=root(savesTree);
        EnumMap<SlamAnimations.Kind,Node> mods=new EnumMap<>(SlamAnimations.Kind.class);
        if(slam)mods=animationDirs(gameTree,sig,go);
        List<Set<String>> used=new ArrayList<>();
        for(Node n:mods.values())used.add(names(n));
        String filename=InstallNames.unique(output.filename,names(saves),used);
        CareerEngine.Output named=output.renamed(filename);
        SlamAnimations.Export packed=SlamAnimations.export(named,roster,career,slam,sig,go);
        List<Uri> created=new ArrayList<>();
        try{
            // Write and verify animation files first; make the career visible last.
            for(Map.Entry<SlamAnimations.Kind,byte[]> e:packed.animationFiles.entrySet())
                writeNew(mods.get(e.getKey()),filename+".ini","application/octet-stream",e.getValue(),created);
            writeNew(saves,filename,"application/octet-stream",named.bytes,created);
            return new Result(filename,packed.summary);
        }catch(Exception e){throw rollback(created,filename,e);}
    }
}
