package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Name/ID evidence found inside the selected pack. No separate roster required. */
public final class FacePack {
    static final int MAX_ENTRIES=40000,MAX_METADATA=64;
    static final long MAX_SCAN_BYTES=64L*1024*1024*1024;
    private static final Pattern ID=Pattern.compile("(?i)(?:^|[^a-z0-9])png([0-9]{1,5})(?=$|[^a-z0-9])");
    private static final Pattern SD=Pattern.compile("(?i)(?:^|[ /_.-])(?:sd|standard[ _-]+definition)(?:$|[ /_.-])");
    private static final Pattern HD=Pattern.compile("(?i)(?:^|[ /_.-])(?:hd|high[ _-]+definition)(?:$|[ /_.-])");
    private static final Pattern TEXT_MAP=Pattern.compile("(?i)^\\s*(.{1,90}?)\\s*(?:=|:|->|,)\\s*(png[0-9]{1,5}\\.iff)\\s*$");
    private static final Pattern TEXT_MAP_REVERSE=Pattern.compile("(?i)^\\s*(png[0-9]{1,5}\\.iff)\\s*(?:=|:|->|,)\\s*(.{1,90}?)\\s*$");
    private FacePack(){}
    public static final class Asset {
        public final String path;public final int id;public final long size;final byte[] sha;
        Asset(String path,long size,byte[] sha){this.path=path;this.id=sourceId(basename(path));this.size=size;this.sha=sha==null?null:sha.clone();}
        public String basename(){return basename(path);}
        private static String basename(String path){return FacePack.basename(path);}
        public boolean usable(){return size>0&&size<=FaceSync.MAX_FACE_BYTES;}
        public boolean sd(){return SD.matcher(path).find()&&!HD.matcher(path).find();}
        public boolean numericOnly(){return FaceSync.fileId(basename())>=0;}
    }
    public static final class InventoryEntry {
        public final String path,status;public final long size,compressed,crc;
        InventoryEntry(String path,long size,long compressed,long crc,String status){this.path=path;this.size=size;this.compressed=compressed;this.crc=crc;this.status=status;}
    }
    public static final class Catalog {
        public final List<InventoryEntry> inventory=new ArrayList<>();
        public void record(String path,long size,long compressed,long crc,String status){inventory.add(new InventoryEntry(path,size,compressed,crc,status));}
        public String faceStatus(String path,long size){return size==0?"IFF_EMPTY":size>FaceSync.MAX_FACE_BYTES?"IFF_TOO_LARGE":size<0?"IFF_SIZE_UNKNOWN":sourceId(basename(path))<0?"IFF_USABLE_NO_ID":"IFF_USABLE";}

        public final List<Asset> assets=new ArrayList<>();
        /** Explicit pack claims, including names not on the target roster, to prevent ID collisions. */
        final Map<Integer,Set<String>> idNames=new HashMap<>();
        final Map<String,Set<Integer>> nameIds=new HashMap<>();
        // Reconciled face-specific evidence, rebuilt for the chosen roster and
        // exact source checksums; never serialized as a static pack claim.
        final Map<String,Set<String>> linkedNames=new HashMap<>();
        final Map<String,String> localIdentity=new HashMap<>(),communityIdentity=new HashMap<>();
        final Set<String> previewIdentity=new HashSet<>();
        public int maps,nested,ignoredMetadata,oversize;
        private int metadataRead,rostersRead;
        private final Set<String> paths=new HashSet<>();
        public void register(String path)throws IOException{
            if(!paths.add(path.toLowerCase(Locale.ROOT)))throw new IOException("Duplicate archive/folder path: "+path+". Use one clean pack.");
        }
        public void claim(String name,int id){
            String k=FaceSync.key(name);if(k.isEmpty()||!FaceSync.validId(id))return;
            idNames.computeIfAbsent(id,x->new HashSet<>()).add(k);
            nameIds.computeIfAbsent(k,x->new HashSet<>()).add(id);
        }
        public void addAsset(String path,long size,byte[] sha){
            Asset a=new Asset(path,size,sha);if(a.usable())assets.add(a);else oversize++;
        }
        public int metaLimit(String path){
            String n=path.toLowerCase(Locale.ROOT);
            if(n.endsWith(".ros"))return CareerEngine.MAX_FILE_SIZE;
            if(n.endsWith(".csv")||n.endsWith(".txt")||n.endsWith(".ini"))return 1024*1024;
            return 0;
        }
        public boolean takeMetadata(String path){
            if(metadataRead>=MAX_METADATA||(path.toLowerCase(Locale.ROOT).endsWith(".ros")&&rostersRead>=4)){ignoredMetadata++;return false;}
            metadataRead++;if(path.toLowerCase(Locale.ROOT).endsWith(".ros"))rostersRead++;return true;
        }
        public void metadata(String path,byte[] b){
            try{
                int before=nameIds.size(),count=0;
                String lower=path.toLowerCase(Locale.ROOT);
                if(lower.endsWith(".ros")){
                    for(FaceSync.Player p:FaceSync.roster(CareerEngine.parse(b,false))){claim(p.name,p.face);count++;}
                }else{
                    String s=new String(b,StandardCharsets.UTF_8);if(s.startsWith("\uFEFF"))s=s.substring(1);
                    if(s.indexOf('\0')>=0)return;
                    String[] rows=s.split("\\r?\\n",-1);
                    if(lower.endsWith(".csv")&&rows.length>0){
                        List<String> header=csv(rows[0]);int n=-1,id=-1;
                        for(int i=0;i<header.size();i++){
                            String h=header.get(i).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
                            if(Arrays.asList("name","player","playername","fullname").contains(h))n=i;
                            if(Arrays.asList("faceid","cfid","cyberfaceid","packfaceid","donorfaceid","packid").contains(h))id=i;
                        }
                        if(n>=0&&id>=0)for(int i=1;i<rows.length;i++){
                            List<String> row=csv(rows[i]);if(row.size()<=Math.max(n,id))continue;
                            String f=row.get(id).trim();int cf;
                            try{cf=Integer.parseInt(f);}catch(NumberFormatException e){cf=FaceSync.fileId(f);}
                            if(validName(row.get(n))&&FaceSync.validId(cf)){claim(row.get(n),cf);count++;}
                        }
                    }else for(String row:rows){
                        Matcher m=TEXT_MAP.matcher(row),r=TEXT_MAP_REVERSE.matcher(row);
                        if(m.matches()&&validName(m.group(1))){claim(m.group(1),FaceSync.fileId(m.group(2)));count++;}
                        else if(r.matches()&&validName(r.group(2))){claim(r.group(2),FaceSync.fileId(r.group(1)));count++;}
                    }
                }
                if(count>0||nameIds.size()>before)maps++;
            }catch(RuntimeException invalid){ignoredMetadata++;}
        }
        public String summary(){return assets.size()+" usable .iff files • "+maps+" embedded name map(s)"+(oversize>0?" • "+oversize+" empty/oversized files ignored":"")+(nested>0?"\n"+nested+" nested archives skipped (extract inner archives separately).":"")+(ignoredMetadata>0?"\n"+ignoredMetadata+" metadata files unreadable or over safety limits.":"");}
    }
    static boolean validName(String s){String k=FaceSync.key(s);return k.length()>=2&&k.length()<=90&&k.matches("[\\p{L}0-9 ]+")&&k.indexOf(' ')>=0;}
    static List<String> csv(String s){
        List<String> out=new ArrayList<>();StringBuilder b=new StringBuilder();boolean quoted=false;
        for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='"'){if(quoted&&i+1<s.length()&&s.charAt(i+1)=='"'){b.append('"');i++;}else quoted=!quoted;}else if(c==','&&!quoted){out.add(b.toString());b.setLength(0);}else b.append(c);}
        out.add(b.toString());return out;
    }
    static String basename(String p){int i=p.lastIndexOf('/');return p.substring(i+1);}
    static boolean face(String path){return path.toLowerCase(Locale.ROOT).endsWith(".iff");}
    static boolean nested(String path){return path.toLowerCase(Locale.ROOT).matches(".*\\.(zip|rar|7z)$");}
    public static int sourceId(String name){
        Matcher m=ID.matcher(name);if(!m.find())return -1;int id=Integer.parseInt(m.group(1));return m.find()||!FaceSync.validId(id)?-1:id;
    }
    /** Exact name from a filename or a player-named subfolder; no fuzzy/count-based matching. */
    static Set<String> pathNames(Asset asset,Set<String> names){
        Set<String> found=new HashSet<>();String[] pieces=asset.path.split("/");
        for(int i=0;i<pieces.length;i++){
            String s=pieces[i];if(i==pieces.length-1)s=s.replaceFirst("(?i)\\.iff$","");
            s=ID.matcher(s).replaceAll(" ").replace('_',' ').replaceAll("(?i)(?:^|\\s)(?:sd|hd)(?:$|\\s)"," ").replaceAll("^[\\s.()-]+|[\\s.()-]+$","");
            String k=FaceSync.key(s);if(names.contains(k))found.add(k);
        }
        return found;
    }
    static String safePath(String raw)throws IOException{
        if(raw==null||raw.length()>1024)throw new IOException("Invalid pack path.");
        String p=raw.replace('\\','/');
        if(p.startsWith("/")||p.indexOf(':')>=0||p.indexOf('\0')>=0)throw new IOException("Unsafe archive path.");
        for(String part:p.split("/"))if(part.equals("..")||part.equals("."))throw new IOException("Unsafe archive path.");
        if(p.isEmpty())throw new IOException("Empty archive path.");return p;
    }
    interface Progress{void report(String message);}
    static class Budget{
        long total;int count;
        void check(int bytes)throws IOException{if(Thread.currentThread().isInterrupted())throw new IOException("Scan cancelled.");total+=bytes;if(total>MAX_SCAN_BYTES)throw new IOException("ZIP exceeds the 64 GiB decompressed scan limit.");}
        void entry()throws IOException{if(++count>MAX_ENTRIES)throw new IOException("ZIP exceeds "+MAX_ENTRIES+" entry limit.");}
    }
    static ZipInputStream open(InputStream raw)throws IOException{
        if(raw==null)throw new IOException("Cannot open ZIP.");
        PushbackInputStream in=new PushbackInputStream(new BufferedInputStream(raw,65536),4);
        byte[] sig=new byte[4];int n=0,k;while(n<4&&(k=in.read(sig,n,4-n))>0)n+=k;
        if(n!=4||sig[0]!='P'||sig[1]!='K'||!((sig[2]==3&&sig[3]==4)||(sig[2]==5&&sig[3]==6))){in.close();throw new IOException("Not a ZIP archive. RAR/7z must be extracted or repacked as ZIP.");}
        in.unread(sig);return new ZipInputStream(in);
    }
    static MessageDigest digest()throws IOException{try{return MessageDigest.getInstance("SHA-256");}catch(Exception e){throw new IOException(e);}}
    /** Scan sequentially without writing extracted files to storage. SHA covers face bytes and ZIP CRC is checked by ZipInputStream. */
    public static Catalog scanZip(InputStream raw,Progress progress)throws IOException{
        Catalog catalog=new Catalog();Budget budget=new Budget();byte[] buf=new byte[65536];
        try(ZipInputStream z=open(raw)){
            ZipEntry entry;while((entry=z.getNextEntry())!=null){
                budget.entry();String path=safePath(entry.getName());
                if(entry.isDirectory()){int n;long size=0;while((n=z.read(buf))!=-1){budget.check(n);size+=n;}z.closeEntry();catalog.record(path,size,entry.getCompressedSize(),entry.getCrc(),"DIRECTORY");continue;}
                catalog.register(path);
                boolean face=face(path);int cap=catalog.metaLimit(path);
                boolean meta=cap>0&&catalog.takeMetadata(path);
                ByteArrayOutputStream out=meta?new ByteArrayOutputStream():null;
                MessageDigest sha=face?digest():null;long size=0;int count;
                while((count=z.read(buf))!=-1){
                    budget.check(count);size+=count;
                    if(sha!=null&&size<=FaceSync.MAX_FACE_BYTES)sha.update(buf,0,count);
                    if(out!=null){if(size<=cap)out.write(buf,0,count);else{out=null;catalog.ignoredMetadata++;}}
                }
                z.closeEntry();
                String status="OTHER_FILE";
                if(face){catalog.addAsset(path,size,size<=FaceSync.MAX_FACE_BYTES?sha.digest():null);status=catalog.faceStatus(path,size);}
                else if(out!=null){int before=catalog.maps,ignored=catalog.ignoredMetadata;catalog.metadata(path,out.toByteArray());status=catalog.maps>before?"MAP_PARSED":catalog.ignoredMetadata>ignored?"METADATA_UNREADABLE":"NO_RECOGNIZED_MAP";}
                else if(cap>0)status=!meta?"METADATA_LIMIT":"METADATA_TOO_LARGE";
                else if(nested(path)){catalog.nested++;status="NESTED_ARCHIVE_NOT_OPENED";}
                catalog.record(path,size,entry.getCompressedSize(),entry.getCrc(),status);
                if(progress!=null&&budget.count%20==0)progress.report("Scanning ZIP: "+budget.count+" entries • "+String.format(Locale.ROOT,"%.1f GiB read",budget.total/1073741824.0));
            }
        }
        return catalog;
    }
    interface Receiver{void receive(Asset asset,InputStream input)throws IOException;}
    /** Second sequential pass, streaming only chosen entry bytes to the caller. No temp extraction. */
    public static void selected(InputStream raw,Collection<Asset> chosen,Receiver receiver,Progress progress)throws IOException{
        Map<String,Asset> remaining=new HashMap<>();for(Asset a:chosen){if(remaining.put(a.path,a)!=null)throw new IOException("Source selected twice.");}
        Budget budget=new Budget();byte[] buf=new byte[65536];Set<String> seen=new HashSet<>();
        try(ZipInputStream z=open(raw)){
            ZipEntry entry;while(!remaining.isEmpty()&&(entry=z.getNextEntry())!=null){
                budget.entry();String path=safePath(entry.getName());
                if(!seen.add(path.toLowerCase(Locale.ROOT)))throw new IOException("Duplicate ZIP path during install.");
                Asset a=remaining.get(path);
                if(a!=null&&!entry.isDirectory()){
                    // Allow only exactly the selected entry length; do not close the underlying ZIP.
                    InputStream bounded=new FilterInputStream(z){long count;@Override public int read(byte[] b,int off,int len)throws IOException{int n=super.read(b,off,len);if(n>=0){count+=n;budget.check(n);if(count>a.size)throw new IOException("Selected ZIP file changed size.");}return n;}@Override public int read()throws IOException{int n=super.read();if(n>=0){count++;budget.check(1);if(count>a.size)throw new IOException("Selected ZIP file changed size.");}return n;}@Override public void close(){}};
                    receiver.receive(a,bounded);
                    if(bounded.read()!=-1)throw new IOException("Selected entry was not fully read.");
                    remaining.remove(path);
                }else{int n;while((n=z.read(buf))!=-1)budget.check(n);}
                z.closeEntry();
                if(progress!=null&&budget.count%20==0)progress.report("Reading ZIP: "+remaining.size()+" selected files still pending");
            }
        }
        if(!remaining.isEmpty())throw new IOException("ZIP changed or selected files disappeared. Scan again.");
    }
}
