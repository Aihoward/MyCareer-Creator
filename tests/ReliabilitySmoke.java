import com.cpfilmz.careercreator.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

public final class ReliabilitySmoke {
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    static void refuse(Runnable r,String m){try{r.run();throw new AssertionError("Accepted: "+m);}catch(IllegalArgumentException expected){}}
    static byte[] entry(ZipFile z,String name)throws Exception{
        ZipEntry e=z.getEntry(name);check(e!=null,"missing fixture");try(var in=z.getInputStream(e)){return in.readAllBytes();}
    }
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(args[0]);
        Map<String,byte[]> original=new LinkedHashMap<>();
        for(String n:new String[]{"Porter_Jr.CMG","PorterPRE.CMG","PORTER2.CMG","MyCAREERtest.CMG","Victor_Wembanyama_MyCareer.CMG","QOL2K.ROS"})original.put(n,Files.readAllBytes(dir.resolve(n)));
        var generated=SaveHealth.inspect(original.get("Porter_Jr.CMG"));
        var pre=SaveHealth.inspect(original.get("PorterPRE.CMG"));
        var post=SaveHealth.inspect(original.get("PORTER2.CMG"));
        check(generated.status==SaveHealth.Status.PROGRESSED&&pre.status==SaveHealth.Status.PROGRESSED&&post.status==SaveHealth.Status.PROGRESSED,"valid careers");
        check(generated.summary.contains("Michael Porter Jr.")&&generated.summary.contains("Stored progress field: 1"),"generated identity and field");
        String before=SaveHealth.compare(generated,pre),after=SaveHealth.compare(pre,post);
        check(before.contains("1 → 1 (unchanged)")&&before.contains("Decoded names changed: 4 (other players: 3)")&&before.contains("Selected name: changed"),"actual shared-name rewrite");
        check(after.contains("1 → 2 (increased)")&&after.contains("Decoded names changed: 0 (other players: 0)"),"actual progressed save");
        check(SaveHealth.inspect(original.get("Victor_Wembanyama_MyCareer.CMG")).status==SaveHealth.Status.FRESH,"fresh career recognized");
        check(SaveHealth.compare(generated,SaveHealth.inspect(original.get("MyCAREERtest.CMG"))).contains("Different selected player"),"different career not treated as same");
        check(SaveHealth.inspect(original.get("QOL2K.ROS")).status==SaveHealth.Status.INVALID,"wrong file type");
        byte[] invalid=original.get("Porter_Jr.CMG").clone();invalid[invalid.length-1]^=1;
        check(SaveHealth.inspect(invalid).status==SaveHealth.Status.INVALID,"wrong checksum");
        check(SaveHealth.inspect(new byte[10]).status==SaveHealth.Status.INVALID,"truncated file");
        refuse(()->SaveHealth.compare(generated,SaveHealth.inspect(invalid)),"compare corrupt file");
        System.out.println("PASS diagnostics: real progression pair, name rewrite, different career, fresh, invalid type, CRC and size.");

        byte[] sig,go;
        try(ZipFile z=new ZipFile(dir.resolve("rosters.zip").toFile())){
            sig=entry(z,"RostersSig/QOL2K.ROS.ini");go=entry(z,"rostersGoto/QOL2K.ROS.ini");
        }
        String oldName=AnimationAliases.careerName("Edwards"),newName=AnimationAliases.careerName("Edwards2.cmg");
        check(oldName.equals("Edwards.CMG")&&newName.equals("Edwards2.cmg"),"simple filename normalization");
        check(AnimationAliases.careerName("Edwards (1)").equals("Edwards (1).CMG"),"numbered copy");
        for(String name:new String[]{"","../save","C:\\Save","Edwards.CMG.ini","NUL","Edwards/Save","Edwards\n2"})refuse(()->AnimationAliases.careerName(name),"unsafe name");
        refuse(()->AnimationAliases.validateNames(oldName,"EDWARDS.cmg"),"same name");
        check(AnimationAliases.decide(SlamAnimations.Kind.SIGNATURE,oldName,newName,sig,null)==AnimationAliases.Decision.COPY,"new sig");
        check(AnimationAliases.decide(SlamAnimations.Kind.GOTO,oldName,newName,go,null)==AnimationAliases.Decision.COPY,"new goto");
        check(AnimationAliases.decide(SlamAnimations.Kind.SIGNATURE,oldName,newName,sig,sig.clone())==AnimationAliases.Decision.ALREADY_MATCHES,"identical no-op");
        refuse(()->AnimationAliases.decide(SlamAnimations.Kind.SIGNATURE,oldName,newName,sig,go),"different existing destination");
        refuse(()->AnimationAliases.decide(SlamAnimations.Kind.GOTO,oldName,newName,sig,null),"incorrect source type");
        refuse(()->AnimationAliases.decide(SlamAnimations.Kind.SIGNATURE,oldName,newName,"bad".getBytes(StandardCharsets.UTF_8),null),"malformed source");
        refuse(()->AnimationAliases.decide(SlamAnimations.Kind.GOTO,oldName,newName,null,null),"empty source");
        System.out.println("PASS SLAM alias preflight: optional extension, exact byte preservation/no-op, collision, malformed data and filename rejection.");
        for(var e:original.entrySet())check(Arrays.equals(e.getValue(),Files.readAllBytes(dir.resolve(e.getKey()))),"source changed");
        System.out.println("PASS source files unchanged. Native Game behavior and Android SAF writes are not exercised.");
    }
}
