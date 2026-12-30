import com.cpfilmz.careercreator.CareerEngine;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Offline research only. All modifications remain in memory; no CMG is exported.
 * Requires user-owned fixtures. Never print names from the custom MyPlayer.
 */
public final class IdentityLab {
    static final int TAG = 0x012f, UNITS = 0xfa00 / 2, SLOT = 64, GUARD = 80;
    static final Method TABLE = method("findTable",byte[].class,int.class,int.class);
    static final Method POOL = method("findPool",byte[].class,int.class);
    static Method method(String name,Class<?>... types) {
        try { Method m=CareerEngine.class.getDeclaredMethod(name,types);m.setAccessible(true);return m; }
        catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    static int call(Method m,Object... args) throws Exception { return (int)m.invoke(null,args); }
    static void check(boolean ok,String msg) { if(!ok)throw new IllegalArgumentException(msg); }
    static final class UnsupportedInput extends IllegalArgumentException {
        private static final long serialVersionUID=1L;
        UnsupportedInput(String msg){super(msg);}
    }
    static void supported(boolean ok,String msg){if(!ok)throw new UnsupportedInput(msg);}
    static int b8(byte[] a,int p) {
        int i=p>>>3,s=p&7;
        if(p<0||i>=a.length||(s!=0&&i+1>=a.length))return -1;
        return s==0?a[i]&255:(((a[i]&255)<<s)|((a[i+1]&255)>>>(8-s)))&255;
    }
    static int r16(byte[] a,int p) {return b8(a,p)*256+b8(a,p+8);}
    static void w16(byte[] a,int p,int v){
        check(p>=0&&p+16<=a.length*8,"write out of bounds");
        for(int k=0;k<16;k++){
            int bit=p+k,mask=1<<(7-(bit&7));
            a[bit>>>3]=(byte)((a[bit>>>3]&~mask)|(((v>>>(15-k))&1)!=0?mask:0));
        }
    }
    static void checksum(byte[] a){
        long crc=CareerEngine.crc32(a);
        w16(a,0,(int)(crc>>>16));w16(a,16,(int)crc);
    }
    static class Layout {
        final int pb,pool,alt,row;
        Layout(byte[] a,CareerEngine.Save s)throws Exception{
            supported(s.selector!=null&&s.selector.progressed(),"unsupported or unprogressed selector");
            pb=call(TABLE,a,3,CareerEngine.PLAYER_STRIDE);
            int tb=call(TABLE,a,10,CareerEngine.TEAM_STRIDE);
            pool=call(POOL,a,tb);alt=pool-0xfa04*8;
            supported(alt>=32&&pool+16<=a.length*8,"invalid pool bounds");
            supported(r16(a,alt-32)==TAG&&r16(a,alt-16)==0&&
                r16(a,pool-32)==0x130&&r16(a,pool-16)==0&&alt+UNITS*16==pool-32,
                "unsupported adjacent pool layout");
            row=pb+s.selector.playerId*CareerEngine.PLAYER_STRIDE;
            check(r16(a,row)==0x0103&&r16(a,row+16)==s.selector.playerId,"wrong player row");
        }
        String name(byte[] a,int ptr){
            int tag=r16(a,ptr),i=r16(a,ptr+16);
            check(tag==TAG||tag==0x130,"unknown name tag");
            int base=tag==TAG?alt:pool;
            check(tag!=TAG||i<UNITS,"invalid short-pool index");
            StringBuilder s=new StringBuilder();
            for(int x=0;x<80;x++){
                check(tag!=TAG||i+x<UNITS,"name crosses pool");
                int c=r16(a,base+(i+x)*16);
                if(c==0){check(s.length()>0,"empty name");return s.toString();}
                check(c>=32&&c<0xfffe&&!(c>=0xd800&&c<=0xdfff),"unsupported name character");
                s.append((char)c);
            }
            throw new IllegalArgumentException("unterminated name");
        }
    }
    static void writeName(byte[] a,int p,String s){
        check(!s.isEmpty()&&s.length()<SLOT,"name too long for isolated slot");
        for(int i=0;i<SLOT;i++){
            char c=i<s.length()?s.charAt(i):0;
            check(c==0||c>=32&&c<0xfffe&&!Character.isSurrogate(c),"invalid character");
            w16(a,p+i*16,c);
        }
    }
    // Search every possible alignment for candidate 012f:index references.
    // A match may be incidental. It conservatively excludes that index.
    static BitSet references(byte[] a) {
        BitSet refs=new BitSet(UNITS);
        for(int p=0;p<=a.length*8-32;p++){
            if(b8(a,p)==1&&b8(a,p+8)==0x2f){
                int ix=r16(a,p+16);
                if(ix>=0&&ix<UNITS)refs.set(ix);
            }
        }
        return refs;
    }
    static int reserve(byte[] a,Layout l){
        int last=-1;
        for(int i=0;i<UNITS;i++)if(r16(a,l.alt+i*16)!=0)last=i;
        supported(last>=0,"unrecognized empty pool");
        BitSet used=references(a);
        for(int i=last+1+GUARD;i+2*SLOT+GUARD<=UNITS;i++){
            int actualStart=i-GUARD,actualEnd=i+2*SLOT+GUARD;
            int ref=used.nextSetBit(actualStart);
            if(ref>=0&&ref<actualEnd){i=ref+GUARD;continue;}
            boolean zero=true;
            for(int j=actualStart;j<actualEnd;j++)if(r16(a,l.alt+j*16)!=0){zero=false;break;}
            if(zero)return i;
        }
        throw new UnsupportedInput("no verified unused pool region");
    }
    static void sameStructure(CareerEngine.Save a,CareerEngine.Save b,int allowNameChange){
        check(a.size()==b.size()&&a.players.size()==b.players.size()&&a.teams.size()==b.teams.size(),"table sizes changed");
        check(a.selector.offset==b.selector.offset&&a.selector.playerId==b.selector.playerId&&a.selector.teamId==b.selector.teamId&&a.selector.progressWord==b.selector.progressWord,"selector changed");
        for(int i=0;i<a.players.size();i++){
            var p=a.players.get(i);var q=b.players.get(i);
            check(p.id==q.id&&p.face==q.face,"player face or ID changed");
            if(i!=allowNameChange)check(p.name.equals(q.name)&&p.lastName.equals(q.lastName),"unrelated name changed at slot "+i);
        }
        for(int i=0;i<a.teams.size();i++){
            var p=a.teams.get(i);var q=b.teams.get(i);
            check(p.id==q.id&&p.name.equals(q.name)&&p.abbr.equals(q.abbr)&&p.members.equals(q.members),"team changed");
        }
    }
    static boolean inRange(int p,int start,int size){return p>=start&&p<start+size;}
    static void changedOnly(byte[] a,byte[] b,int row,int names){
        check(a.length==b.length,"length changed");
        for(int i=4;i<a.length;i++){
            int diff=(a[i]^b[i])&255;
            if(diff==0)continue;
            for(int k=0;k<8;k++)if((diff&(128>>>k))!=0){
                int p=i*8+k;
                check(inRange(p,row+32,64)||inRange(p,names,2*SLOT*16),"unexpected changed bit "+p);
            }
        }
    }
    static void isolate(byte[] a,String label,String rewrittenFirst,String rewrittenLast)throws Exception{
        var original=CareerEngine.parse(a,true);
        Layout l=new Layout(a,original);
        String first=l.name(a,l.row+64),last=l.name(a,l.row+32);
        check(original.controlled().name.equals(first+" "+last)&&original.controlled().lastName.equals(last),"name parser mismatch");
        int ix=reserve(a,l),p=l.alt+ix*16;
        byte[] b=a.clone();
        w16(b,l.row+32,TAG);w16(b,l.row+48,ix);
        w16(b,l.row+64,TAG);w16(b,l.row+80,ix+SLOT);
        writeName(b,p,last);writeName(b,p+SLOT*16,first);
        checksum(b);changedOnly(a,b,l.row,p);
        var isolated=CareerEngine.parse(b,true);
        sameStructure(original,isolated,-1);
        // Mock a fixed-slot overwrite; NOT a model of the game serializer.
        byte[] c=b.clone();
        writeName(c,p,rewrittenLast);writeName(c,p+SLOT*16,rewrittenFirst);checksum(c);
        changedOnly(a,c,l.row,p);
        var simulated=CareerEngine.parse(c,true);
        sameStructure(original,simulated,original.selector.playerId);
        check(simulated.controlled().name.equals(rewrittenFirst+" "+rewrittenLast),"simulation did not update selected name");
        System.out.printf("PASS isolation: %s (%d players, %d teams; simulated rewrite affects selected name only)%n",
            label,original.players.size(),original.teams.size());
    }
    static int changed(byte[] a,byte[] b){check(a.length==b.length,"different file sizes");int n=0;for(int i=0;i<a.length;i++)if(a[i]!=b[i])n++;return n;}
    static int namesChanged(CareerEngine.Save a,CareerEngine.Save b){
        check(a.players.size()==b.players.size(),"different player table size");
        int n=0;for(int i=0;i<a.players.size();i++)if(!a.players.get(i).name.equals(b.players.get(i).name))n++;
        return n;
    }
    static void audit(byte[] a,byte[] b,byte[] c)throws Exception {
        var x=CareerEngine.parse(a,true);var y=CareerEngine.parse(b,true);var z=CareerEngine.parse(c,true);
        check(x.selector!=null&&y.selector!=null&&z.selector!=null,"ambiguous selector");
        check(x.selector.playerId==y.selector.playerId&&x.selector.playerId==z.selector.playerId&&x.selector.teamId==y.selector.teamId&&x.selector.teamId==z.selector.teamId,"selected player or team changed");
        check(x.controlled().face==y.controlled().face&&x.controlled().face==z.controlled().face,"selected face changed");
        check(x.selector.progressWord==y.selector.progressWord&&z.selector.progressWord==y.selector.progressWord+1,"unexpected observed progress");
        Layout lx=new Layout(a,x),ly=new Layout(b,y);
        for(int off:new int[]{32,64}){
            check(r16(a,lx.row+off)==r16(b,ly.row+off)&&r16(a,lx.row+off+16)==r16(b,ly.row+off+16),"selected name pointers changed");
        }
        int shared=0;
        for(int i=0;i<x.players.size();i++){
            if(i==x.selector.playerId||x.players.get(i).name.equals(y.players.get(i).name))continue;
            int rx=lx.pb+i*CareerEngine.PLAYER_STRIDE,ry=ly.pb+i*CareerEngine.PLAYER_STRIDE;
            boolean alias=false;
            for(int off:new int[]{32,64}){
                int tag=r16(a,rx+off),ix=r16(a,rx+off+16);
                boolean same=tag==r16(b,ry+off)&&ix==r16(b,ry+off+16);
                if(same&&tag==r16(a,lx.row+off)&&ix==r16(a,lx.row+off+16))alias=true;
            }
            if(alias)shared++;
        }
        check(shared>0,"expected observed shared-name rewrite absent");
        System.out.printf("PASS fixture progression: %d -> %d -> %d, player/team/face retained%n",x.selector.progressWord,y.selector.progressWord,z.selector.progressWord);
        System.out.printf("Byte differences: generated/pre=%d, pre/post=%d, generated/post=%d%n",changed(a,b),changed(b,c),changed(a,c));
        System.out.printf("Name changes: generated/pre=%d, pre/post=%d; %d other changed players share unchanged selected-name pointers%n",namesChanged(x,y),namesChanged(y,z),shared);
    }
    static boolean contains(byte[] a,byte[] needle){
        for(int i=0;i<=a.length-needle.length;i++){
            if(a[i]!=needle[0])continue;
            int j=1;while(j<needle.length&&a[i+j]==needle[j])j++;if(j==needle.length)return true;
        }
        return false;
    }
    static void filenameAudit(byte[][] files,String[] stems){
        int matches=0;
        for(byte[] a:files){
            // Search the supplied filename stems, not every possible encoding.
            for(int shift=0;shift<8;shift++){
                byte[] v=a;
                if(shift!=0){v=new byte[a.length-1];for(int i=0;i<v.length;i++)v[i]=(byte)b8(a,i*8+shift);}
                for(String stem:stems)for(var cs:new java.nio.charset.Charset[]{StandardCharsets.US_ASCII,StandardCharsets.UTF_16BE,StandardCharsets.UTF_16LE})
                    if(contains(v,stem.getBytes(cs)))matches++;
            }
        }
        System.out.println("Exact filename-stem matches across encodings and bit alignments: "+matches+" (absence does not establish external registration)");
    }
    public static void main(String[] args)throws Exception{
        check(args.length>=3,"usage: generated.CMG pregame-saved-as.CMG postgame-autosaved.CMG [additional progressed.CMG...]");
        byte[][] data=new byte[3][];String[] names=new String[3];
        for(int i=0;i<3;i++){
            Path path=Path.of(args[i]);
            data[i]=Files.readAllBytes(path);
            names[i]=path.getFileName().toString().replaceFirst("(?i)\\.CMG$","");
        }
        audit(data[0],data[1],data[2]);filenameAudit(data,names);
        byte[] corrupt=data[0].clone();corrupt[corrupt.length-1]^=1;
        boolean rejected=false;
        try{CareerEngine.parse(corrupt,true);}catch(IllegalArgumentException expected){rejected=true;}
        check(rejected,"corrupt checksum accepted");System.out.println("PASS invalid CRC rejection");
        var nativePre=CareerEngine.parse(data[1],true);Layout nl=new Layout(data[1],nativePre);
        isolate(data[0],"generated with actual native rewrite text",nl.name(data[1],nl.row+64),nl.name(data[1],nl.row+32));
        // Negative safety gate: refuse a full candidate pool without writing.
        var original=CareerEngine.parse(data[0],true);Layout l=new Layout(data[0],original);
        byte[] full=data[0].clone();w16(full,l.alt+(UNITS-1)*16,1);
        rejected=false;try{reserve(full,l);}catch(UnsupportedInput expected){rejected=true;}
        check(rejected,"full pool accepted");System.out.println("PASS no-free-space rejection");
        for(int i=3;i<args.length;i++){
            try{isolate(Files.readAllBytes(Path.of(args[i])),"additional fixture "+(i-2),"LabFirst","LabLast");}
            catch(UnsupportedInput e){System.out.println("SAFE REJECT additional fixture "+(i-2)+": "+e.getMessage());}
        }
        System.out.println("All experiments were in memory. No native-game behavior has been validated by this lab.");
    }
}
