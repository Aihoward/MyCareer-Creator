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
        System.out.println("PASS synthetic BC1/BC3 texture decode and malformed IFF rejection");
        if(args.length>0){
            Path privateFixture=Paths.get(args[0],"png20651.iff");
            if(Files.exists(privateFixture)){
                IffFaceDecoder.Face sample=IffFaceDecoder.read(Files.readAllBytes(privateFixture));
                check(sample.textures.size()==5,"Private sample texture inventory");
                check(sample.mesh!=null&&sample.mesh.vertexCount()==38954&&sample.mesh.triangleCount()==39881,"Private sample geometry");
                for(IffFaceDecoder.Texture t:sample.textures)check(t.pixels().length==t.previewWidth()*t.previewHeight(),"Texture preview");
                for(short i:sample.mesh.triangles)check((i&65535)<sample.mesh.vertexCount(),"Triangle index valid");
                check(sample.materialPreview()&&sample.skin==sample.textures.get(4)&&sample.hair==sample.textures.get(3)&&sample.preferredColor==4,"Original head color and hair texture selected");
                check(sample.mesh.parts.size()==13,"13 validated draw records");
                int coverage=0;for(IffFaceDecoder.Part part:sample.mesh.parts){check(part.first==coverage&&part.count%3==0&&part.material>=0&&part.material<=6,"Partition bounds");coverage+=part.count;}
                check(coverage==sample.mesh.triangles.length,"All triangles partitioned");
                int transparent=0,opaque=0;for(int px:sample.hair.pixels(true)){if((px>>>24)<16)transparent++;if((px>>>24)>128)opaque++;}
                check(transparent>0&&opaque>0,"Hair's original alpha cutout recovered");
                System.out.println("PASS original skin/hair separation, 13 submeshes and BC3 alpha");

                System.out.println("PASS private IFF: 5 textures, 38,954 vertices, 39,881 triangles (unchanged original)");
            }
        }
    }
}
