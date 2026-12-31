package com.cpfilmz.careercreator;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** No private faces shipped; synthetic BC1/BC3 fixtures and optional private test. */
public class IffFaceSmoke {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static void put(byte[] a,int p,int v){for(int j=0;j<4;j++)a[p+j]=(byte)(v>>>(j*8));}
    static void shortAt(byte[] a,int p,int v){a[p]=(byte)v;a[p+1]=(byte)(v>>>8);}
    static void ascii(byte[] a,int p,String s){for(int i=0;i<s.length();i++)a[p+i]=(byte)s.charAt(i);}
    static byte[] compressed(byte[] bytes)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(new byte[16]);try(DeflaterOutputStream z=new DeflaterOutputStream(out)){z.write(bytes);}
        byte[] r=out.toByteArray();ascii(r,0,"ZLIB");put(r,4,Integer.reverseBytes(bytes.length));put(r,8,Integer.reverseBytes(r.length));return r;
    }
    static byte[] fixture()throws IOException{
        byte[] meta=new byte[256],data=new byte[24];
        for(int m:new int[]{0,128}){String f=m==0?"DXT1":"DXT5";ascii(meta,m+8,f);ascii(meta,m+28,f);shortAt(meta,m+0x68,4);shortAt(meta,m+0x6a,4);}
        shortAt(data,0,0xf800);shortAt(data,2,0x07e0);put(data,4,0);shortAt(data,16,0x001f);shortAt(data,18,0xffff);put(data,20,0);
        byte[] a=compressed(meta),b=compressed(data);int header=136;
        byte[] file=new byte[header+a.length+b.length];put(file,0,0xff3bef94);put(file,4,header);put(file,16,2);put(file,24,2);
        put(file,32+12,meta.length);put(file,32+20,header);put(file,32+24,a.length);
        put(file,64+12,data.length);put(file,64+20,header+a.length);put(file,64+24,b.length);
        put(file,96+4,0x5c369069);put(file,116+4,0x5c369069);put(file,116+12,128);put(file,116+16,8);
        System.arraycopy(a,0,file,header,a.length);System.arraycopy(b,0,file,header+a.length,b.length);return file;
    }
    public static void main(String[] args)throws Exception{
        byte[] f=fixture();IffFaceDecoder.Face decoded=IffFaceDecoder.read(f);
        check(decoded.mesh==null&&decoded.textures.size()==2,"Two texture resources");
        for(int x:decoded.textures.get(0).pixels())check(x==0xffff0000,"BC1 red");
        for(int x:decoded.textures.get(1).pixels())check(x==0xff0000ff,"BC3 blue");
        byte[] block=new byte[16];block[0]=(byte)255;block[1]=0;long selectors=0;
        for(int j=0;j<16;j++)selectors|=(long)(j%8)<<(j*3);
        for(int j=0;j<6;j++)block[2+j]=(byte)(selectors>>>(j*8));
        shortAt(block,8,0xf800);
        IffFaceDecoder.Texture alpha=new IffFaceDecoder.Texture(4,4,"DXT5",block,0,0);
        int[] rgba=alpha.pixels(true);int[] expectedEight={255,0,218,182,145,109,72,36};
        for(int j=0;j<16;j++)check((rgba[j]>>>24)==expectedEight[j%8],"BC3 8-alpha interpolation");
        block[0]=0;block[1]=(byte)255;rgba=alpha.pixels(true);int[] expectedSix={0,255,51,102,153,204,0,255};
        for(int j=0;j<16;j++)check((rgba[j]>>>24)==expectedSix[j%8],"BC3 6-alpha interpolation");
        byte[] bgra={12,34,56,78, (byte)201,(byte)155,99,0};
        IffFaceDecoder.Texture raw=new IffFaceDecoder.Texture(2,1,"BGRA8",bgra,0,0);
        check(Arrays.equals(raw.pixels(true),new int[]{0x4e38220c,0x00639bc9}),"BGRA channels and raw alpha");
        check(Arrays.equals(raw.pixels(false),new int[]{0xff38220c,0xff639bc9}),"BGRA opaque skin preview");
        for(int x:alpha.pixels())check((x>>>24)==255,"Opaque flat preview");
        byte[] green=new byte[128*128/2],warm=new byte[128*128/2],gray=new byte[128*128/2];
        for(int j=0;j<green.length;j+=8){shortAt(green,j,0x07e0);shortAt(warm,j,0xcbcb);shortAt(gray,j,0xffff);}
        IffFaceDecoder.Texture normal=new IffFaceDecoder.Texture(128,128,"DXT1",green,0,0);
        IffFaceDecoder.Texture color=new IffFaceDecoder.Texture(128,128,"DXT1",warm,0,0);
        IffFaceDecoder.Texture mask=new IffFaceDecoder.Texture(128,128,"DXT1",gray,0,0);
        check(new IffFaceDecoder.Face(Arrays.asList(normal,color,mask),null).preferredColor==1,"Color suggestion excludes green normal and gray mask");
        check(new IffFaceDecoder.Face(Arrays.asList(normal,mask),null).preferredColor==-1,"No color guess from normal/mask only");
        try{IffFaceDecoder.read(Arrays.copyOf(f,f.length-2));throw new AssertionError("Truncation accepted");}catch(IOException expected){}
        byte[] bomb=f.clone();put(bomb,44,64*1024*1024);try{IffFaceDecoder.read(bomb);throw new AssertionError("Inflation bomb accepted");}catch(IOException expected){}
        byte[] corrupt=f.clone();corrupt[corrupt.length-2]^=1;try{IffFaceDecoder.read(corrupt);throw new AssertionError("Corrupt zlib accepted");}catch(IOException expected){}
        System.out.println("PASS synthetic BC1/BC3/BGRA8 texture decode and malformed IFF rejection");
        if(args.length>0){
            String[] names={"png20651.iff","png19000.iff","png8858.iff"};
            int[] verts={38954,3155,2980},tris={39881,4732,4599};
            for(int i=0;i<names.length;i++){
                Path privateFixture=Paths.get(args[0],names[i]);if(!Files.exists(privateFixture))continue;
                IffFaceDecoder.Face sample=IffFaceDecoder.read(Files.readAllBytes(privateFixture));
                check(sample.textures.size()==5,"Private sample texture inventory");
                check(sample.mesh!=null&&sample.mesh.vertexCount()==verts[i]&&sample.mesh.triangleCount()==tris[i],"Private sample geometry");
                for(IffFaceDecoder.Texture t:sample.textures)check(t.pixels().length==t.previewWidth()*t.previewHeight(),"Texture preview");
                for(short index:sample.mesh.triangles)check((index&65535)<sample.mesh.vertexCount(),"Triangle index valid");
                check(sample.materialPreview()&&sample.skin.isRole(IffFaceDecoder.HEAD,IffFaceDecoder.COLOR_SEM)&&sample.hair.isRole(IffFaceDecoder.HAIR,IffFaceDecoder.HAIR_SEM)&&sample.textures.get(sample.preferredColor)==sample.skin,"Original head color and hair textures selected by role");
                check(sample.skin.format.equals(i==1?"BGRA8":"DXT5")&&sample.hair.format.equals(sample.skin.format),"Expected color formats");
                check(sample.mesh.parts.size()==13,"13 validated draw records");
                int coverage=0;for(IffFaceDecoder.Part part:sample.mesh.parts){check(part.first==coverage&&part.count%3==0&&part.material>=0&&part.material<=6,"Partition bounds");coverage+=part.count;}
                check(coverage==sample.mesh.triangles.length,"All triangles partitioned");
                int transparent=0,opaque=0;for(int px:sample.hair.pixels(true)){if((px>>>24)<16)transparent++;if((px>>>24)>128)opaque++;}
                check(transparent>0&&opaque>0,"Hair's original alpha cutout recovered");
                System.out.println("PASS private "+names[i]+": "+sample.skin.format+", "+verts[i]+" vertices, "+tris[i]+" triangles, 13 parts, original skin/hair with alpha");
            }
        }
    }
}
