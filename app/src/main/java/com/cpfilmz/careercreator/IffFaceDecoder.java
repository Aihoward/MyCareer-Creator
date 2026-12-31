package com.cpfilmz.careercreator;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Read-only decoder for the validated PC/RED MC two-stream IFF layout.
 * Unknown variants fail closed. No assets or per-player IDs are built in. */
public final class IffFaceDecoder {
    static final int MAX_RAW=32*1024*1024, MAX_VERTICES=65535;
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
    public static final class Texture{
        public final int width,height;public final String format;private final byte[] data;private final int start;
        Texture(int width,int height,String format,byte[] data,int start){this.width=width;this.height=height;this.format=format;this.data=data;this.start=start;}
        public String label(){return width+" × "+height+" "+format;}
        public int sampleStep(){int step=1;while(Math.max(width,height)/step>1024)step*=2;return step;}
        public int previewWidth(){return width/sampleStep();} public int previewHeight(){return height/sampleStep();}
        /** Opaque RGB preview: original IFF alpha may be a material mask. */
        public int[] pixels(){
            int step=sampleStep(),w=previewWidth(),h=previewHeight();int[] out=new int[w*h];int block=format.equals("DXT1")?8:16;
            int[] colors=new int[4];
            for(int y=0;y<height;y+=4)for(int x=0;x<width;x+=4){
                int p=start+((y/4)*((width+3)/4)+x/4)*block+(block==16?8:0);
                int c0=u16(data,p),c1=u16(data,p+2);colors[0]=rgb565(c0);colors[1]=rgb565(c1);
                colors[2]=mix(colors[0],colors[1],block==16||c0>c1?2:1,block==16||c0>c1?1:1);
                colors[3]=block==16||c0>c1?mix(colors[0],colors[1],1,2):0xff000000;
                int bits=i32(data,p+4);
                for(int dy=0;dy<4&&y+dy<height;dy++)if((y+dy)%step==0)
                    for(int dx=0;dx<4&&x+dx<width;dx++)if((x+dx)%step==0)
                        out[(y+dy)/step*w+(x+dx)/step]=colors[(bits>>>(2*(dy*4+dx)))&3];
            }
            return out;
        }
    }
    private static int rgb565(int v){int r=v>>11,g=(v>>5)&63,b=v&31;return 0xff000000|((r*255/31)<<16)|((g*255/63)<<8)|(b*255/31);}
    private static int mix(int a,int b,int wa,int wb){int c=0xff000000,sum=wa+wb;for(int i=0;i<24;i+=8)c|=((((a>>>i)&255)*wa+((b>>>i)&255)*wb)/sum)<<i;return c;}
    public static final class Mesh{
        public final float[] vertices; // xyz, normal xyz, uv; native source geometry, normalized uniformly for display
        public final short[] triangles;
        Mesh(float[] vertices,short[] triangles){this.vertices=vertices;this.triangles=triangles;}
        public int vertexCount(){return vertices.length/8;}
        public int triangleCount(){return triangles.length/3;}
    }
    public static final class Face{
        public final List<Texture> textures;public final Mesh mesh;
        Face(List<Texture> textures,Mesh mesh){this.textures=Collections.unmodifiableList(textures);this.mesh=mesh;}
    }
    public static Face read(byte[] input)throws IOException{
        check(range(input,0,32)&&i32(input,0)==0xff3bef94,"Not a supported NBA 2K14 PC IFF.");
        int header=i32(input,4),streams=i32(input,16),resources=i32(input,24);
        check(streams==2&&resources>0&&resources<=256&&header>=32&&header<=input.length,"Unsupported IFF header layout.");
        int table=header-streams*32-resources*20;check(table>=32,"Invalid IFF directory.");
        byte[][] raw=new byte[2][];int prev=header;
        for(int i=0;i<2;i++){
            int r=table+i*32,expected=i32(input,r+12),p=i32(input,r+20),n=i32(input,r+24);
            check(p>=prev&&range(input,p,n),"Invalid IFF stream bounds.");
            raw[i]=inflate(input,p,n,expected);prev=p+n;
        }
        byte[] meta=raw[0],data=raw[1];List<Texture> textures=new ArrayList<>();int modelStart=-1,modelEnd=meta.length,geometryDataEnd=data.length;
        int resourcesAt=table+64;
        for(int j=0;j<resources;j++){
            int p=resourcesAt+j*20,type=i32(input,p+4),m=i32(input,p+12),d=i32(input,p+16);
            if(type==0xe26c9b5d&&m>=0&&m<meta.length&&d>=0&&d<data.length){
                if(modelStart<0&&d==0)modelStart=m;
                else{if(m>modelStart)modelEnd=Math.min(modelEnd,m);if(d>0)geometryDataEnd=Math.min(geometryDataEnd,d);}
            }
            if(type!=0x5c369069)continue;
            if(d>0)geometryDataEnd=Math.min(geometryDataEnd,d);
            if(!range(meta,m,0x6c))continue;
            String format=tag(meta,m+8,"DXT1")&&tag(meta,m+28,"DXT1")?"DXT1":tag(meta,m+8,"DXT5")&&tag(meta,m+28,"DXT5")?"DXT5":null;
            if(format==null)continue;
            int w=u16(meta,m+0x68),h=u16(meta,m+0x6a);
            if(w<4||h<4||w>4096||h>4096||(w&(w-1))!=0||(h&(h-1))!=0)continue;
            long len=(long)((w+3)/4)*((h+3)/4)*(format.equals("DXT1")?8:16);
            if(range(data,d,len)&&textures.size()<16)textures.add(new Texture(w,h,format,data,d));
        }
        Mesh mesh=modelStart<0?null:mesh(meta,data,modelStart,modelEnd,geometryDataEnd);
        check(mesh!=null||!textures.isEmpty(),"This IFF variant has no supported preview resources.");
        return new Face(textures,mesh);
    }
    private static boolean signedUnit(byte[] a,int p){int x=u16(a,p);return x==32767||x==32769;}
    /** The model directory supplies a packed normal/tangent/UV stream, and the strip
     * index count/pointer. Match its vertex count to the contiguous packed position
     * stream. Validate indices, alignment, position markers and edge lengths.
     * This deliberately does not reinterpret unknown geometry layouts. */
    static Mesh mesh(byte[] m,byte[] d,int start,int end,int dataEnd){
        if(start<0||end<=start||end>m.length||dataEnd<0||dataEnd>d.length)return null;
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
            int n=bytes/stride,v=ptr&~1;if(n>MAX_VERTICES||v%16!=0||!positions.containsKey(n)||v<0||v+(long)bytes>dataEnd)continue;
            boolean good=true;for(int j=0;j<n;j+=Math.max(1,n/128)){int at=v+j*stride;if(u16(d,at+6)!=0||!signedUnit(d,at+14)){good=false;break;}}
            if(good)candidates.add(new int[]{n,v,stride});
        }
        candidates.sort((x,y)->Integer.compare(y[0],x[0]));
        for(int[] v:candidates){
            int n=v[0];if(positions.get(n).size()!=1)continue;int xyz=positions.get(n).get(0);
            for(int q=start;q+8<=directoryEnd;q+=4){
                int count=i32(m,q),ptr=i32(m,q+4),index=ptr&~1;
                if(count<n||count>n*8||(ptr&1)==0||index%16!=0||index<0||index+(long)count*2>dataEnd)continue;
                if(index<v[1]+(long)v[2]*n&&index+(long)count*2>v[1])continue;
                int max=0;boolean valid=true;for(int j=0;j<count;j++){int i=u16(d,index+j*2);if(i>=n){valid=false;break;}max=Math.max(max,i);}
                if(!valid||max!=n-1)continue;
                Mesh mesh=assemble(m,d,xyz,v[1],v[2],n,index,count);if(mesh!=null)return mesh;
            }
        }
        return null;
    }
    private static Mesh assemble(byte[] m,byte[] d,int pos,int v,int stride,int n,int index,int count){
        float[] vertices=new float[n*8],min={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE},max={-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
        for(int j=0;j<n;j++){
            int a=pos+j*8,b=v+j*stride,k=j*8;
            if(u16(d,b+6)!=0||!signedUnit(d,b+14))return null;
            for(int i=0;i<3;i++){float f=(short)u16(m,a+i*2);vertices[k+i]=f;min[i]=Math.min(min[i],f);max[i]=Math.max(max[i],f);vertices[k+3+i]=(short)u16(d,b+8+i*2)/32767f;}
            vertices[k+6]=(short)u16(d,b+16)/32767f;vertices[k+7]=(short)u16(d,b+18)/32767f;
        }
        float span=Math.max(max[0]-min[0],Math.max(max[1]-min[1],max[2]-min[2]));
        if(span<100||max[0]-min[0]<span*.2f||max[1]-min[1]<span*.3f||max[2]-min[2]<span*.1f)return null;
        for(int j=0;j<n;j++)for(int k=0;k<3;k++)vertices[j*8+k]=(vertices[j*8+k]-(max[k]+min[k])*.5f)*2/span;
        short[] tris=new short[(count-2)*3];int at=0,discard=0;
        for(int j=0;j<count-2;j++){
            int a=u16(d,index+j*2),b=u16(d,index+(j+1)*2),c=u16(d,index+(j+2)*2);
            if(a==b||a==c||b==c)continue;
            if(distance(vertices,a,b)>.38f||distance(vertices,b,c)>.38f||distance(vertices,c,a)>.38f){discard++;continue;}
            if((j&1)==1){int t=a;a=b;b=t;}
            tris[at++]=(short)a;tris[at++]=(short)b;tris[at++]=(short)c;
        }
        if(at/3<n/2||discard>at/30)return null;
        return new Mesh(vertices,Arrays.copyOf(tris,at));
    }
    private static float distance(float[] v,int a,int b){float x=v[a*8]-v[b*8],y=v[a*8+1]-v[b*8+1],z=v[a*8+2]-v[b*8+2];return (float)Math.sqrt(x*x+y*y+z*z);}
}
