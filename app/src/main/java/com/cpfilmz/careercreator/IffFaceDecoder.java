package com.cpfilmz.careercreator;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Read-only decoder for validated PC and RED MC two-stream IFF layouts.
 * Unknown variants fail closed. No assets or per-player IDs are built in. */
public final class IffFaceDecoder {
    static final int MAX_RAW=32*1024*1024, MAX_VERTICES=65535;
    // Observed resource-role and material-semantic hashes shared by different
    // PC cyberfaces. These describe assets, never individual player identities.
    static final int BODY=0x1121a627, MASK=0x1f963ce5, HIGH_MODEL=0x47f01028,
        NORMAL=0x55fcc17e, HAIR=0x835dc651, HEAD=0xae2d486a;
    static final int COLOR_SEM=0x665648e9, HAIR_SEM=0x9cf76119;
    static int u16(byte[] a,int p){return (a[p]&255)|((a[p+1]&255)<<8);}
    static int i32(byte[] a,int p){return u16(a,p)|(u16(a,p+2)<<16);}
    static boolean range(byte[] a,int p,long n){return p>=0&&n>=0&&p+(long)n<=a.length;}
    static boolean tag(byte[] a,int p,String s){if(!range(a,p,s.length()))return false;for(int i=0;i<s.length();i++)if(a[p+i]!=(byte)s.charAt(i))return false;return true;}
    private static void check(boolean ok,String message)throws IOException{if(!ok)throw new IOException(message);}
    private static byte[] inflate(byte[] input,int p,int n,int expected)throws IOException{
        check(expected>0&&expected<=MAX_RAW&&range(input,p,n)&&n>16&&tag(input,p,"ZLIB")&&Integer.reverseBytes(i32(input,p+4))==expected&&Integer.reverseBytes(i32(input,p+8))==n,"Unsupported IFF compression layout.");
        byte[] out=new byte[expected];Inflater z=new Inflater();
        try{
            z.setInput(input,p+16,n-16);int at=0;
            while(at<out.length&&!z.finished()){
                int got=z.inflate(out,at,out.length-at);if(got==0)break;at+=got;
            }
            if(at==out.length&&!z.finished()){byte[] probe=new byte[1];check(z.inflate(probe)==0,"Unexpected extra IFF data.");}
            check(at==out.length&&z.finished()&&z.getRemaining()==0,"Invalid IFF compressed stream length.");
            return out;
        }catch(DataFormatException e){throw new IOException("Damaged IFF compressed data.",e);}finally{z.end();}
    }
    /** Front-table PC IFFs stream data chunks in priority/mip order rather
     * than their logical resource order. Each auxiliary record encodes a
     * length in bits 10..31 and a logical destination offset. The compressed
     * stream contains these chunks consecutively without alignment gaps.
     * Rebuild the declared logical address space; no guessed texture offsets. */
    static byte[] unpackFrontData(byte[] input,int resourcesAt,int resources,byte[] packed,int declared)throws IOException{
        check(resourcesAt>=100&&range(input,96,4)&&declared>0&&declared<=MAX_RAW&&packed.length<=declared,"Invalid IFF chunk directory.");
        int count=i32(input,96);
        check(count>0&&count<=4096&&100L+count*8L+resources*4L==resourcesAt,"Unsupported IFF chunk directory layout.");
        List<int[]> chunks=new ArrayList<>();int source=0;
        for(int i=0;i<count;i++){
            int at=100+i*8,encoded=i32(input,at),kind=encoded&1023,n=encoded>>>10,dest=i32(input,at+4);
            check((kind==0xbf||(kind>=0x80&&kind<=0x9f))&&n>0&&dest>=0&&dest%4==0&&dest+(long)n<=declared&&source+(long)n<=packed.length,"Invalid IFF chunk bounds.");
            chunks.add(new int[]{dest,n,source});source+=n;
        }
        check(source==packed.length,"IFF chunk sizes do not cover the compressed payload.");
        chunks.sort(Comparator.comparingInt(c->c[0]));
        int end=0;
        for(int[] c:chunks){check(c[0]>=end,"Overlapping IFF chunks.");end=c[0]+c[1];}
        byte[] logical=new byte[declared];
        for(int[] c:chunks)System.arraycopy(packed,c[2],logical,c[0],c[1]);
        return logical;
    }
    public static final class Texture{
        public final int width,height;public final String format;private final byte[] data;private final int start;final int semantic,resourceId;
        Texture(int width,int height,String format,byte[] data,int start,int semantic){this(width,height,format,data,start,semantic,0);}
        Texture(int width,int height,String format,byte[] data,int start,int semantic,int resourceId){this.width=width;this.height=height;this.format=format;this.data=data;this.start=start;this.semantic=semantic;this.resourceId=resourceId;}
        boolean isRole(int id,int sem){return resourceId==id&&semantic==sem;}
        public String label(){
            String role=isRole(HEAD,COLOR_SEM)?"Face color":isRole(HAIR,HAIR_SEM)?"Hair color":isRole(BODY,COLOR_SEM)?"Body color":isRole(NORMAL,0x218568e4)?"Normal map":isRole(MASK,0xb90ecf8f)?"Material mask":"";
            return (role.isEmpty()?"":role+" · ")+width+" × "+height+" "+format;
        }
        public int sampleStep(){int step=1;while(Math.max(width,height)/step>1024)step*=2;return step;}
        public int previewWidth(){return width/sampleStep();} public int previewHeight(){return height/sampleStep();}
        /** Opaque RGB preview: original IFF alpha may be a material mask. */
        public int[] pixels(){return pixels(false);}
        /** Raw alpha for alpha-tested hair; do not apply it to the skin material. */
        public int[] pixels(boolean preserveAlpha){
            int step=sampleStep(),w=previewWidth(),h=previewHeight();int[] out=new int[w*h];
            if(format.equals("BGRA8")){
                for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                    int p=start+((y*step)*width+x*step)*4;
                    out[y*w+x]=i32(data,p)| (preserveAlpha?0:0xff000000);
                }
                return out;
            }
            int block=format.equals("DXT1")?8:16;
            int[] colors=new int[4],alpha=new int[8];
            for(int y=0;y<height;y+=4)for(int x=0;x<width;x+=4){
                int p=start+((y/4)*((width+3)/4)+x/4)*block+(block==16?8:0);
                int c0=u16(data,p),c1=u16(data,p+2);colors[0]=rgb565(c0);colors[1]=rgb565(c1);
                colors[2]=mix(colors[0],colors[1],block==16||c0>c1?2:1,block==16||c0>c1?1:1);
                colors[3]=block==16||c0>c1?mix(colors[0],colors[1],1,2):0xff000000;
                int bits=i32(data,p+4);long abits=0;
                if(preserveAlpha&&block==16){
                    int ap=p-8;alpha[0]=data[ap]&255;alpha[1]=data[ap+1]&255;
                    if(alpha[0]>alpha[1])for(int j=1;j<=6;j++)alpha[j+1]=((7-j)*alpha[0]+j*alpha[1])/7;
                    else{for(int j=1;j<=4;j++)alpha[j+1]=((5-j)*alpha[0]+j*alpha[1])/5;alpha[6]=0;alpha[7]=255;}
                    for(int j=0;j<6;j++)abits|=(long)(data[ap+2+j]&255)<<(8*j);
                }
                for(int dy=0;dy<4&&y+dy<height;dy++)if((y+dy)%step==0)
                    for(int dx=0;dx<4&&x+dx<width;dx++)if((x+dx)%step==0)
                        {int k=dy*4+dx,ci=(bits>>>(2*k))&3,col=colors[ci];
                         if(preserveAlpha){int av=block==16?alpha[(int)((abits>>>(3*k))&7)]:c0<=c1&&ci==3?0:255;col=(col&0xffffff)|(av<<24);}
                         out[(y+dy)/step*w+(x+dx)/step]=col;}
            }
            return out;
        }
    }
    private static int rgb565(int v){int r=v>>11,g=(v>>5)&63,b=v&31;return 0xff000000|((r*255/31)<<16)|((g*255/63)<<8)|(b*255/31);}
    private static int mix(int a,int b,int wa,int wb){int c=0xff000000,sum=wa+wb;for(int i=0;i<24;i+=8)c|=((((a>>>i)&255)*wa+((b>>>i)&255)*wb)/sum)<<i;return c;}
    public static final class Part {
        public final int material,first,count;
        Part(int material,int first,int count){this.material=material;this.first=first;this.count=count;}
    }
    public static final class Mesh{
        public final float[] vertices; // xyz, normal xyz, uv; native source geometry, normalized uniformly for display
        public final short[] triangles;public final List<Part> parts;
        Mesh(float[] vertices,short[] triangles,List<Part> parts){this.vertices=vertices;this.triangles=triangles;this.parts=Collections.unmodifiableList(parts);}
        public int vertexCount(){return vertices.length/8;}
        public int triangleCount(){return triangles.length/3;}
    }
    public static final class Face{
        public final List<Texture> textures;public final Mesh mesh;public final Texture skin,hair;public final int preferredColor;
        Face(List<Texture> textures,Mesh mesh){
            this.textures=Collections.unmodifiableList(textures);this.mesh=mesh;
            Texture[] pair=mesh==null||mesh.parts.isEmpty()?new Texture[2]:materialTextures(textures);
            skin=pair[0];hair=pair[1];preferredColor=skin!=null?textures.indexOf(skin):suggestColor(textures);
        }
        public boolean materialPreview(){return skin!=null&&hair!=null&&mesh!=null&&!mesh.parts.isEmpty();}
    }
    /** Color-only fallback for unknown material layouts. Normal maps (e.g.
     * predominantly green or blue), gray masks and sparse-alpha hair are
     * excluded. This is a suggestion, not a material or identity claim. */
    private static int suggestColor(List<Texture> textures){
        for(int i=0;i<textures.size();i++)if(textures.get(i).isRole(HEAD,COLOR_SEM))return i;
        int best=-1;double bestScore=Double.NEGATIVE_INFINITY;
        for(int i=0;i<textures.size();i++){
            Texture t=textures.get(i);if(t.width<128||t.height<128)continue;
            int[] px=t.pixels(true);int n=0,opaque=0,warm=0,color=0;
            for(int j=0;j<px.length;j+=23){
                int c=px[j],a=c>>>24,r=(c>>>16)&255,g=(c>>>8)&255,b=c&255;n++;
                if(a<96)continue;opaque++;
                if(r>=g-3&&r>=b-3)warm++;
                if(r-Math.min(g,b)>=7)color++;
            }
            if(opaque<n*.22||warm<opaque*.65||color<opaque*.20)continue;
            // Heuristic only: typical head atlas is a colorful square layer,
            // usually smaller than the body atlas. Prefer an evident BC3 head family.
            boolean family=false;for(Texture x:textures)if(x!=t&&x.semantic!=0&&x.semantic==t.semantic&&x.format.equals("DXT1")&&x.width>=t.width&&x.height>=t.height)family=true;
            double score=3.0*color/opaque+1.0*warm/opaque+(t.width==t.height?1:0)+(t.format.equals("DXT5")?2:0)+(family&&t.format.equals("DXT5")?3:0)+(t.width>=256&&t.width<=1024?.5:0);
            if(score>bestScore){bestScore=score;best=i;}
        }
        return best;
    }
    /** The color resource family is shared by the body BC1 and head BC3 maps.
     * Distinguish sparse alpha hair from the opaque head color by inspecting data.
     * If multiple candidates exist, do not guess. */
    private static Texture[] materialTextures(List<Texture> textures){
        List<Texture> skin=new ArrayList<>(),hair=new ArrayList<>();
        for(Texture t:textures){
            if(t.isRole(HEAD,COLOR_SEM))skin.add(t);
            if(t.isRole(HAIR,HAIR_SEM))hair.add(t);
        }
        // Use explicit roles regardless of complexion, color or alpha distribution.
        // Duplicated/partial roles are ambiguous; never let a normal map substitute.
        if(!skin.isEmpty()||!hair.isEmpty())
            return new Texture[]{skin.size()==1?skin.get(0):null,hair.size()==1?hair.get(0):null};
        for(Texture t:textures){
            if(!t.format.equals("DXT5")||t.width<256||t.height<256)continue;
            boolean paired=false;for(Texture b:textures)if(t.semantic!=0&&b.semantic==t.semantic&&b.format.equals("DXT1")&&b.width>=t.width&&b.height>=t.height)paired=true;
            int[] pixels=t.pixels(true);int samples=0,transparent=0,visible=0,warm=0;
            for(int i=0;i<pixels.length;i+=17){int c=pixels[i],a=c>>>24,r=(c>>>16)&255,g=(c>>>8)&255,b=c&255;samples++;if(a<16)transparent++;if(a>=96){visible++;if(r>=g-5&&r>=b-5)warm++;}}
            if(visible<samples*.025||warm<visible*.7)continue;
            if(paired&&visible>=samples*.25)skin.add(t);
            else if(!paired&&transparent>=samples*.25&&visible<=samples*.60)hair.add(t);
        }
        return new Texture[]{skin.size()==1?skin.get(0):null,hair.size()==1?hair.get(0):null};
    }
    public static Face read(byte[] input)throws IOException{
        check(range(input,0,32)&&i32(input,0)==0xff3bef94,"Not a supported NBA 2K14 PC IFF.");
        int header=i32(input,4),streams=i32(input,16),resources=i32(input,24);
        check(streams==2&&resources>0&&resources<=256&&header>=32&&header<=input.length,"Unsupported IFF header layout.");
        int resourcesAt=header-resources*20,table=resourcesAt-streams*32;
        check(table>=32,"Invalid IFF directory.");
        // PC files may put the stream descriptors immediately after the base
        // header, followed by auxiliary records, then the resource directory.
        // RED MC puts the stream descriptors immediately before the resource
        // directory instead. Recognize the front table by its exact stream
        // role pairs and descriptor alignment fields, never by scanning for
        // incidental ZLIB signatures inside the file.
        boolean front=table>32&&i32(input,32)==0xbb05a9c1&&i32(input,36)==0xbb05a9c1&&i32(input,40)==0x80
                &&i32(input,64)==0x411536d5&&i32(input,68)==0x411536d5&&i32(input,72)==0x20;
        if(front)table=32;
        byte[][] raw=new byte[2][];int prev=header;
        for(int i=0;i<2;i++){
            int r=table+i*32,expected=i32(input,r+12),p=i32(input,r+20),n=i32(input,r+24);
            check(p>=prev&&range(input,p,n)&&n>16,"Invalid IFF stream bounds.");
            if(front){
                // In the observed front-table variant the second directory
                // length can include 16 bytes not present in its ZLIB payload.
                // Accept only that exact difference for that stream, with the
                // actual compressed header and full inflater checks below.
                check(tag(input,p,"ZLIB"),"Unsupported IFF compression layout.");
                int payload= Integer.reverseBytes(i32(input,p+4));
                check(expected==payload||(i==1&&(long)expected==(long)payload+16),"Invalid IFF declared stream length.");
                expected=payload;
            }
            raw[i]=inflate(input,p,n,expected);prev=p+n;
        }
        byte[] meta=raw[0],data=front?unpackFrontData(input,resourcesAt,resources,raw[1],i32(input,table+32+12)):raw[1];
        List<Texture> textures=new ArrayList<>();
        List<Resource> entries=new ArrayList<>();
        for(int j=0;j<resources;j++){
            int p=resourcesAt+j*20,id=i32(input,p),type=i32(input,p+4),m=i32(input,p+12),d=i32(input,p+16);
            if(m>=0&&m<meta.length&&d>=0&&d<data.length)entries.add(new Resource(id,type,m,d));
        }
        // Metadata and data are independently ordered; each pointer is relative
        // to its own resource. Bound each resource by the next distinct offset.
        for(Resource r:entries){
            r.me=meta.length;r.de=data.length;
            for(Resource x:entries)if(x!=r){
                if(x.m==r.m||x.d==r.d)r.ambiguous=true;
                if(x.m>r.m)r.me=Math.min(r.me,x.m);
                if(x.d>r.d)r.de=Math.min(r.de,x.d);
            }
            if(r.ambiguous||r.type!=0x5c369069||r.me-r.m<0x6c)continue;
            int m=r.m,d=r.d;
            String format=tag(meta,m+8,"DXT1")&&tag(meta,m+28,"DXT1")?"DXT1":
                tag(meta,m+8,"DXT5")&&tag(meta,m+28,"DXT5")?"DXT5":
                i32(meta,m+8)==21&&i32(meta,m+28)==21?"BGRA8":null;
            if(format==null)continue;
            int w=u16(meta,m+0x68),h=u16(meta,m+0x6a);
            if(w<4||h<4||w>4096||h>4096||(w&(w-1))!=0||(h&(h-1))!=0)continue;
            long len=format.equals("BGRA8")?(long)w*h*4:(long)((w+3)/4)*((h+3)/4)*(format.equals("DXT1")?8:16);
            if(range(data,d,len)&&d+len<=r.de&&textures.size()<16)textures.add(new Texture(w,h,format,data,d,i32(meta,m),r.id));
        }
        Mesh mesh=null;
        // Prefer the known high-detail head model, even if textures precede it.
        for(int pass=0;pass<2&&mesh==null;pass++)for(Resource r:entries){
            if(r.ambiguous||r.type!=0xe26c9b5d||(pass==0)!=(r.id==HIGH_MODEL))continue;
            mesh=mesh(meta,data,r.m,r.me,r.d,r.de);if(mesh!=null)break;
        }
        check(mesh!=null||!textures.isEmpty(),"This IFF variant has no supported preview resources.");
        return new Face(textures,mesh);
    }
    private static final class Resource{
        final int id,type,m,d;int me,de;boolean ambiguous;
        Resource(int id,int type,int m,int d){this.id=id;this.type=type;this.m=m;this.d=d;}
    }
    private static boolean signedUnit(byte[] a,int p){int x=u16(a,p);return x==32767||x==32769;}
    /** The model directory supplies a packed normal/tangent/UV stream, and the strip
     * index count/pointer. Match its vertex count to the contiguous packed position
     * stream. Validate indices, alignment, position markers and edge lengths.
     * This deliberately does not reinterpret unknown geometry layouts. */
    static Mesh mesh(byte[] m,byte[] d,int start,int end,int dataStart,int dataEnd){
        if(start<0||end<=start||end>m.length||dataStart<0||dataEnd<=dataStart||dataEnd>d.length)return null;
        Map<Integer,List<Integer>> positions=new HashMap<>();
        int p=(start+7)&~7;
        while(p+8<=end){
            if(!signedUnit(m,p+6)){p+=8;continue;}int s=p;
            while(p+8<=end&&signedUnit(m,p+6))p+=8;
            int n=(p-s)/8;if(n>=500&&n<=MAX_VERTICES)positions.computeIfAbsent(n,k->new ArrayList<>()).add(s);
        }
        if(positions.isEmpty())return null;
        // Search descriptor records only before the first substantial position array.
        int directoryEnd=end;for(List<Integer> runs:positions.values())for(int s:runs)directoryEnd=Math.min(directoryEnd,s);
        List<int[]> candidates=new ArrayList<>();
        for(int q=start;q+12<=directoryEnd;q+=4){
            int stride=i32(m,q),bytes=i32(m,q+4),ptr=i32(m,q+8);
            if((stride!=28&&stride!=36)||bytes<=0||bytes%stride!=0||(ptr&1)==0)continue;
            int n=bytes/stride,offset=ptr&~1;
            if(n>MAX_VERTICES||offset%16!=0||!positions.containsKey(n)||offset<0||dataStart+(long)offset+bytes>dataEnd)continue;
            int v=dataStart+offset;
            boolean good=true;for(int j=0;j<n;j+=Math.max(1,n/128)){int at=v+j*stride;if(u16(d,at+6)!=0||!signedUnit(d,at+14)){good=false;break;}}
            if(good)candidates.add(new int[]{n,v,stride});
        }
        candidates.sort((x,y)->Integer.compare(y[0],x[0]));
        for(int[] v:candidates){
            int n=v[0];if(positions.get(n).size()!=1)continue;int xyz=positions.get(n).get(0);
            for(int q=start;q+8<=directoryEnd;q+=4){
                int count=i32(m,q),ptr=i32(m,q+4),offset=ptr&~1;
                if(count<n||count>n*8||(ptr&1)==0||offset%16!=0||offset<0||dataStart+(long)offset+(long)count*2>dataEnd)continue;
                int index=dataStart+offset;
                if(index<v[1]+(long)v[2]*n&&index+(long)count*2>v[1])continue;
                int max=0;boolean valid=true;for(int j=0;j<count;j++){int i=u16(d,index+j*2);if(i>=n){valid=false;break;}max=Math.max(max,i);}
                if(!valid||max!=n-1)continue;
                Mesh mesh=assemble(m,d,xyz,v[1],v[2],n,index,count,start,directoryEnd);if(mesh!=null)return mesh;
            }
        }
        return null;
    }
    private static Mesh assemble(byte[] m,byte[] d,int pos,int v,int stride,int n,int index,int count,int directoryStart,int directoryEnd){
        float[] vertices=new float[n*8],min={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE},max={-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
        for(int j=0;j<n;j++){
            int a=pos+j*8,b=v+j*stride,k=j*8;
            if(u16(d,b+6)!=0||!signedUnit(d,b+14))return null;
            for(int i=0;i<3;i++){float f=(short)u16(m,a+i*2);vertices[k+i]=f;min[i]=Math.min(min[i],f);max[i]=Math.max(max[i],f);vertices[k+3+i]=(short)u16(d,b+i*2)/32767f;}
            vertices[k+6]=(short)u16(d,b+16)/32767f;vertices[k+7]=(short)u16(d,b+18)/32767f;
        }
        float span=Math.max(max[0]-min[0],Math.max(max[1]-min[1],max[2]-min[2]));
        if(span<100||max[0]-min[0]<span*.2f||max[1]-min[1]<span*.3f||max[2]-min[2]<span*.1f)return null;
        for(int j=0;j<n;j++)for(int k=0;k<3;k++)vertices[j*8+k]=(vertices[j*8+k]-(max[k]+min[k])*.5f)*2/span;
        List<int[]> groups=materialGroups(m,d,directoryStart,directoryEnd,index,count,n);
        boolean material=!groups.isEmpty();if(!material)groups=Collections.singletonList(new int[]{0,count,-1});
        short[] tris=new short[(count-2)*3];int at=0,discard=0;List<Part> parts=new ArrayList<>();
        for(int[] group:groups){int first=at;
        for(int j=group[0];j<group[0]+group[1]-2;j++){
            int a=u16(d,index+j*2),b=u16(d,index+(j+1)*2),c=u16(d,index+(j+2)*2);
            if(a==b||a==c||b==c)continue;
            if(distance(vertices,a,b)>.38f||distance(vertices,b,c)>.38f||distance(vertices,c,a)>.38f){discard++;continue;}
            if(((j-group[0])&1)==1){int t=a;a=b;b=t;}
            tris[at++]=(short)a;tris[at++]=(short)b;tris[at++]=(short)c;
        }
        if(material&&at>first)parts.add(new Part(group[2],first,at-first));
        }
        if(at/3<n/2||discard>at/30)return null;
        return new Mesh(vertices,Arrays.copyOf(tris,at),parts);
    }
    /** Parse contiguous 64-byte draw records. The declared index and vertex
     * ranges must cover the entire model and every index must be in its own
     * vertex range. Only the observed seven-material layout is recognized. */
    private static List<int[]> materialGroups(byte[] m,byte[] d,int start,int end,int index,int count,int nv){
        for(int p=start;p+32<=end;p+=4){
            if(i32(m,p)!=0||i32(m,p+12)!=0||i32(m,p+16)!=0||i32(m,p+28)!=0)continue;
            List<int[]> groups=new ArrayList<>();int next=0,vert=0,mask=0;
            for(int q=p;q+32<=end&&groups.size()<64;q+=64){
                int first=i32(m,q),len=i32(m,q+4),vn=i32(m,q+20),mat=i32(m,q+28);
                if(first!=next||len<3||len>count-next||i32(m,q+8)!=len-2||i32(m,q+12)!=0||i32(m,q+16)!=vert||vn<=0||vn>nv-vert||mat<0||mat>6)break;
                boolean valid=true;for(int i=first;i<first+len;i++){int v=u16(d,index+i*2);if(v<vert||v>=vert+vn){valid=false;break;}}
                if(!valid)break;
                groups.add(new int[]{first,len,mat});next+=len;vert+=vn;mask|=1<<mat;
                if(next==count&&vert==nv&&mask==127){
                    // Ensure the observed skin and hair slots contain substantial meshes.
                    long skin=0,hair=0;for(int[] g:groups){if(g[2]==1)skin+=g[1];if(g[2]==6)hair+=g[1];}
                    if(skin>=500&&hair>=500)return groups;break;
                }
            }
        }
        return Collections.emptyList();
    }
    private static float distance(float[] v,int a,int b){float x=v[a*8]-v[b*8],y=v[a*8+1]-v[b*8+1],z=v[a*8+2]-v[b*8+2];return (float)Math.sqrt(x*x+y*y+z*z);}
}
