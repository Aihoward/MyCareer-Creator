package com.cpfilmz.careercreator;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Roster-aware name reconciliation. Names are exact tokens after benign
 * filename decorations are removed; no visual recognition and no fuzzy installs.
 * Digest matches apply only to the exact byte sequence, not to numeric IDs. */
final class FaceNameEvidence {
    static final String HEADER="MYCAREER_CREATOR_FACE_IDENTITIES_V1";
    static final int MAX_MAP_BYTES=2*1024*1024,MAX_NAMES=10000;
    private static final Pattern SOURCE=Pattern.compile("(?i)(?:^|[^a-z0-9])png[0-9]{1,5}(?=$|[^a-z0-9])");
    private static final Pattern DECOR=Pattern.compile("(?i)(?:^|\\s)(?:cyberface|cyber face|face scan|facescan|cf|sd|hd|2k14|v[0-9]+(?:\\.[0-9]+)*)(?=$|\\s)");
    private FaceNameEvidence(){}
    static String hex(byte[] sha){
        if(sha==null||sha.length!=32)return "";char[] out=new char[64];String digits="0123456789abcdef";
        for(int i=0;i<32;i++){out[i*2]=digits.charAt((sha[i]>>>4)&15);out[i*2+1]=digits.charAt(sha[i]&15);}return new String(out);
    }
    static boolean validDigest(String s){return s!=null&&s.matches("[0-9a-f]{64}");}
    static boolean validName(String s){return s!=null&&!s.matches("(?s).*[\\p{Cntrl}].*")&&FacePack.validName(s);}
    static Map<String,String> clean(Map<String,?> raw){
        Map<String,String> out=new TreeMap<>();for(Map.Entry<String,?> e:raw.entrySet())if(validDigest(e.getKey())&&e.getValue() instanceof String&&validName((String)e.getValue())&&out.size()<MAX_NAMES)out.put(e.getKey(),(String)e.getValue());return out;
    }
    static Map<String,String> read(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length>MAX_MAP_BYTES)throw new IOException("Identity map exceeds size limit.");
        String text=new String(bytes,StandardCharsets.UTF_8);if(text.startsWith("\uFEFF"))text=text.substring(1);
        String[] lines=text.split("\\r?\\n",-1);
        if(lines.length==0||!HEADER.equals(lines[0]))throw new IOException("Not a MyCareer Creator identity map.");
        Map<String,String> map=new TreeMap<>();
        for(int i=1;i<lines.length;i++){
            if(lines[i].isEmpty())continue;String[] fields=lines[i].split("\\t",-1);
            if(fields.length!=2||!validDigest(fields[0])||!validName(fields[1]))throw new IOException("Invalid checksum/name on line "+(i+1));
            String old=map.putIfAbsent(fields[0],fields[1]);if(old!=null&&!FaceSync.key(old).equals(FaceSync.key(fields[1])))throw new IOException("Conflicting names for the same checksum.");
            if(map.size()>MAX_NAMES)throw new IOException("Too many identity entries.");
        }
        return map;
    }
    static byte[] write(Map<String,String> map)throws IOException{
        if(map.size()>MAX_NAMES)throw new IOException("Too many identity entries.");
        StringBuilder b=new StringBuilder(HEADER).append('\n');
        for(Map.Entry<String,String> e:new TreeMap<>(map).entrySet()){
            if(!validDigest(e.getKey())||!validName(e.getValue()))throw new IOException("Invalid identity map entry.");
            b.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        byte[] out=b.toString().getBytes(StandardCharsets.UTF_8);if(out.length>MAX_MAP_BYTES)throw new IOException("Identity map exceeds size limit.");return out;
    }
    private static String strip(String raw,boolean dotSeparator){
        String s=raw.replaceFirst("(?i)\\.(iff|jpg|jpeg|png|webp)$","");
        s=SOURCE.matcher(s).replaceAll(" ");
        s=s.replaceAll("[_\\[\\](){};,+|]"," ");
        if(dotSeparator)s=s.replace('.',' ');
        s=FaceSync.key(s);
        for(int i=0;i<4;i++)s=DECOR.matcher(s).replaceAll(" ").trim().replaceAll("\\s+"," ");
        return s.trim();
    }
    static Set<String> labels(String raw,Set<String> known){
        Set<String> out=new HashSet<>();
        for(boolean dots:new boolean[]{false,true}){
            String k=strip(raw,dots);if(k.indexOf(' ')>0&&known.contains(k))out.add(k);
        }
        // Last, First is explicit punctuation, not an arbitrary reordered guess.
        String part=raw.replaceFirst("(?i)\\.(iff|jpg|jpeg|png|webp)$","");
        if(part.indexOf(',')>0&&part.indexOf(',')==part.lastIndexOf(',')){
            String[] pair=part.split(",",2);String reversed=strip(pair[1]+" "+pair[0],false);
            if(reversed.indexOf(' ')>0&&known.contains(reversed))out.add(reversed);
        }
        return out;
    }
    private static Set<String> pathLabels(FacePack.Asset a,Set<String> known){
        Set<String> names=FacePack.pathNames(a,known);
        for(String part:a.path.split("/"))names.addAll(labels(part,known));
        return names;
    }
    private static String group(String path){
        String p=PreviewFaceMatcher.parent(path);String leaf=FacePack.basename(p).toLowerCase(Locale.ROOT);
        if(leaf.matches("sd|hd|standard[ _-]+definition|high[ _-]+definition"))p=PreviewFaceMatcher.parent(p);
        return p.toLowerCase(Locale.ROOT);
    }
    private static void claim(FacePack.Catalog c,String path,Collection<String> names){
        if(!names.isEmpty())c.linkedNames.computeIfAbsent(path,k->new HashSet<>()).addAll(names);
    }
    private static String grouped(String group,int id){return group+"\u0000"+id;}
    static void apply(FacePack.Catalog c,List<FaceSync.Player> roster,Map<String,String> local,Map<String,String> community){
        c.linkedNames.clear();c.localIdentity.clear();c.communityIdentity.clear();c.previewIdentity.clear();
        Set<String> known=new HashSet<>(c.nameIds.keySet());
        for(FaceSync.Player p:roster)known.add(FaceSync.key(p.name));
        for(String s:local.values())known.add(FaceSync.key(s));for(String s:community.values())known.add(FaceSync.key(s));
        for(PreviewFaceMatcher.PreviewImage p:PreviewFaceMatcher.previews(c))known.add(p.key);
        Map<String,List<FacePack.Asset>> byGroupId=new HashMap<>(),byHash=new HashMap<>();
        for(FacePack.Asset a:c.assets)if(a.usable()){
            claim(c,a.path,pathLabels(a,known));
            if(a.id>=0)byGroupId.computeIfAbsent(grouped(group(a.path),a.id),k->new ArrayList<>()).add(a);
            String h=hex(a.sha);if(!h.isEmpty()){
                byHash.computeIfAbsent(h,k->new ArrayList<>()).add(a);
                String l=local.get(h),m=community.get(h);
                if(l!=null){claim(c,a.path,Collections.singleton(FaceSync.key(l)));c.localIdentity.put(a.path,FaceSync.key(l));}
                if(m!=null){claim(c,a.path,Collections.singleton(FaceSync.key(m)));c.communityIdentity.put(a.path,FaceSync.key(m));}
            }
        }
        // An image name can identify a numbered face only when it supplies both
        // the exact full name and explicit png ID in the same local pack group.
        // Ordinary named previews lacking an ID remain handled by older inference.
        for(FacePack.InventoryEntry e:c.inventory){
            if(e.size<=0||!e.path.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpg|jpeg|webp)$"))continue;
            String[] parts=e.path.split("/");int preview=-1;for(int i=0;i<parts.length-1;i++)if(parts[i].equalsIgnoreCase("previews")){preview=i;break;}
            int from=preview<0?parts.length-1:preview+1;
            String root=preview<0?group(e.path):String.join("/",Arrays.copyOfRange(parts,0,preview)).toLowerCase(Locale.ROOT);
            Set<Integer> ids=new HashSet<>();Set<String> names=new HashSet<>();
            for(int i=from;i<parts.length;i++){
                int id=FacePack.sourceId(parts[i]);if(id>=0)ids.add(id);
                names.addAll(labels(parts[i],known));
            }
            if(ids.size()!=1||names.isEmpty())continue;
            for(FacePack.Asset a:byGroupId.getOrDefault(grouped(root,ids.iterator().next()),Collections.emptyList())){
                claim(c,a.path,names);c.previewIdentity.add(a.path);
            }
        }
        // Exact duplicate bytes inherit the complete set of claims, not just the
        // first name. Contradictory names block automatic installation.
        for(Map.Entry<String,List<FacePack.Asset>> entry:byHash.entrySet()){
            Set<String> names=new HashSet<>();boolean communityOnly=false;
            for(FacePack.Asset a:entry.getValue()){
                names.addAll(c.linkedNames.getOrDefault(a.path,Collections.emptySet()));
                names.addAll(c.idNames.getOrDefault(a.id,Collections.emptySet()));
                if(c.communityIdentity.containsKey(a.path))communityOnly=true;
            }
            for(FacePack.Asset a:entry.getValue()){
                claim(c,a.path,names);
                if(communityOnly&&!c.localIdentity.containsKey(a.path)&&names.size()==1)c.communityIdentity.put(a.path,names.iterator().next());
            }
        }
    }
}
