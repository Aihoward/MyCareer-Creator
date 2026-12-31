package com.cpfilmz.careercreator;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import java.nio.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Read-only original geometry. Material mode uses validated draw ranges and
 * separate embedded color/hair textures. Shared game shaders/maps are not loaded. */
final class FaceMeshView extends GLSurfaceView{
    private final Model renderer;
    private final ScaleGestureDetector pinch;
    private float lastX,lastY;
    FaceMeshView(Context c,IffFaceDecoder.Face face){
        super(c);setEGLContextClientVersion(2);setEGLConfigChooser(8,8,8,8,16,0);
        renderer=new Model(face);setRenderer(renderer);setRenderMode(RENDERMODE_WHEN_DIRTY);
        pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){renderer.zoom=Math.max(.65f,Math.min(3.5f,renderer.zoom*detector.getScaleFactor()));requestRender();return true;}
        });
        setContentDescription("Rotatable original IFF head mesh; drag to rotate, pinch to zoom");
    }
    void reset(){renderer.yaw=0;renderer.pitch=0;renderer.zoom=1;requestRender();}
    void changeTexture(Bitmap bitmap){queueEvent(()->renderer.setImage(bitmap));requestRender();}
    void showAccessory(boolean on){queueEvent(()->renderer.accessory=on);requestRender();}
    void useMaterials(){queueEvent(()->renderer.mode=renderer.face.materialPreview()?2:0);requestRender();}
    @Override public boolean onTouchEvent(MotionEvent event){
        if(getParent()!=null){int action=event.getActionMasked();getParent().requestDisallowInterceptTouchEvent(action!=MotionEvent.ACTION_UP&&action!=MotionEvent.ACTION_CANCEL);}
        pinch.onTouchEvent(event);
        float x=event.getX(),y=event.getY();
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&event.getPointerCount()==1&&!pinch.isInProgress()){
            renderer.yaw+=(x-lastX)*.5f;renderer.pitch=Math.max(-85,Math.min(85,renderer.pitch+(y-lastY)*.5f));requestRender();
        }
        lastX=x;lastY=y;return true;
    }
    // These shaders are kept as constants for independent ES 2.0 compilation tests.
    static final String VERTEX="attribute vec3 aPos; attribute vec3 aNorm; attribute vec2 aUV; uniform mat4 uMVP; uniform mat4 uModel; varying vec2 uv; varying vec3 nrm; void main(){ gl_Position=uMVP*vec4(aPos,1.0); nrm=(uModel*vec4(aNorm,0.0)).xyz; uv=aUV; }";
    static final String FRAGMENT="precision mediump float; varying vec2 uv; varying vec3 nrm; uniform sampler2D uTex; uniform int uMaterial; uniform vec3 uHairColor; void main(){vec3 n=normalize(nrm); float light=.76+.24*max(dot(n,normalize(vec3(.25,.45,1.0))),0.0); vec4 texel=texture2D(uTex,clamp(uv,0.0,1.0)); vec3 base=vec3(.82,.80,.77); if(uMaterial==1 || uMaterial==7) base=texel.rgb; else if(uMaterial==6){if(texel.a<.30)discard; base=texel.rgb; light=.78+.22*abs(dot(n,normalize(vec3(.25,.45,1.0))));} else if(uMaterial==0)base=uHairColor; else if(uMaterial==2)base=vec3(.29,.16,.13); else if(uMaterial==3){float r=length(uv-vec2(.5,.5)); vec3 sclera=vec3(.87,.85,.80); vec3 iris=mix(vec3(.20,.15,.10),vec3(.06,.05,.04),smoothstep(.09,.14,r)); base=mix(iris,sclera,smoothstep(.135,.155,r)); base=mix(vec3(.025),base,smoothstep(.045,.065,r));} gl_FragColor=vec4(base*light,1.0);}";
    private static final class Model implements GLSurfaceView.Renderer{
        final IffFaceDecoder.Face face;final FloatBuffer verts;final ShortBuffer indices;final int count;
        final float[] proj=new float[16],model=new float[16],mvp=new float[16],view=new float[16],mv=new float[16];
        final float[] hairColor={.15f,.12f,.10f};
        volatile float yaw,pitch,zoom=1;
        int program,tex,skinTex,hairTex,mode;Bitmap image;boolean accessory;
        Model(IffFaceDecoder.Face face){
            this.face=face;IffFaceDecoder.Mesh mesh=face.mesh;
            verts=ByteBuffer.allocateDirect(mesh.vertices.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();verts.put(mesh.vertices).position(0);
            indices=ByteBuffer.allocateDirect(mesh.triangles.length*2).order(ByteOrder.nativeOrder()).asShortBuffer();indices.put(mesh.triangles).position(0);count=mesh.triangles.length;
            mode=face.materialPreview()?2:0;
        }
        static int shader(int type,String source){int id=GLES20.glCreateShader(type);GLES20.glShaderSource(id,source);GLES20.glCompileShader(id);int[] status=new int[1];GLES20.glGetShaderiv(id,GLES20.GL_COMPILE_STATUS,status,0);if(status[0]==0)android.util.Log.e("FaceMeshView",GLES20.glGetShaderInfoLog(id));return id;}
        @Override public void onSurfaceCreated(GL10 g,EGLConfig config){
            GLES20.glClearColor(.075f,.08f,.10f,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            int vs=shader(GLES20.GL_VERTEX_SHADER,VERTEX),fs=shader(GLES20.GL_FRAGMENT_SHADER,FRAGMENT);
            program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program);GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);
            int[] ids=new int[3];GLES20.glGenTextures(3,ids,0);tex=ids[0];skinTex=ids[1];hairTex=ids[2];uploadSingle();
            if(face.materialPreview()){uploadLayer(skinTex,face.skin,false);uploadLayer(hairTex,face.hair,true);}
        }
        void setImage(Bitmap bitmap){mode=bitmap==null?0:1;if(image==bitmap)return;image=bitmap;if(tex!=0)uploadSingle();}
        void bindTexture(int id){
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,id);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
        }
        void uploadSingle(){
            bindTexture(tex);
            if(image!=null)GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,image,0);
            else{ByteBuffer pixel=ByteBuffer.allocateDirect(4);pixel.putInt(-1).position(0);GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,1,1,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixel);}
        }
        void uploadLayer(int id,IffFaceDecoder.Texture t,boolean alpha){
            int[] pixels=t.pixels(alpha);ByteBuffer rgba=ByteBuffer.allocateDirect(pixels.length*4);
            long r=0,g=0,b=0,n=0;
            for(int p:pixels){int a=p>>>24,pr=(p>>>16)&255,pg=(p>>>8)&255,pb=p&255;
                rgba.put((byte)pr).put((byte)pg).put((byte)pb).put((byte)a);if(alpha&&a>=128){r+=pr;g+=pg;b+=pb;n++;}}
            if(alpha&&n>0){hairColor[0]=r/(n*255f);hairColor[1]=g/(n*255f);hairColor[2]=b/(n*255f);}
            rgba.position(0);bindTexture(id);GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,t.previewWidth(),t.previewHeight(),0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,rgba);
        }
        @Override public void onSurfaceChanged(GL10 g,int width,int height){
            GLES20.glViewport(0,0,width,height);float aspect=Math.max(.1f,(float)width/Math.max(1,height));
            Matrix.perspectiveM(proj,0,32,aspect,.1f,30f);
        }
        private void draw(int material,int texture,int first,int count){
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"uMaterial"),material);
            indices.position(first);GLES20.glDrawElements(GLES20.GL_TRIANGLES,count,GLES20.GL_UNSIGNED_SHORT,indices);
        }
        @Override public void onDrawFrame(GL10 g){
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);GLES20.glUseProgram(program);
            Matrix.setIdentityM(model,0);Matrix.rotateM(model,0,pitch,1,0,0);Matrix.rotateM(model,0,yaw,0,1,0);Matrix.scaleM(model,0,zoom,zoom,zoom);
            Matrix.setLookAtM(view,0,0,0,4.5f,0,0,0,0,1,0);Matrix.multiplyMM(mv,0,view,0,model,0);Matrix.multiplyMM(mvp,0,proj,0,mv,0);
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program,"uMVP"),1,false,mvp,0);GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program,"uModel"),1,false,model,0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"uTex"),0);GLES20.glUniform3fv(GLES20.glGetUniformLocation(program,"uHairColor"),1,hairColor,0);
            String[] names={"aPos","aNorm","aUV"};int[] offs={0,3,6},sizes={3,3,2},locs=new int[3];
            for(int i=0;i<3;i++){int h=GLES20.glGetAttribLocation(program,names[i]);locs[i]=h;if(h<0)continue;verts.position(offs[i]);GLES20.glEnableVertexAttribArray(h);GLES20.glVertexAttribPointer(h,sizes[i],GLES20.GL_FLOAT,false,32,verts);}
            if(mode==2&&face.materialPreview()){
                // Slot 0 is an untextured forehead/accessory overlay in the
                // observed meshes (a band across the face). Hide by default;
                // it can still be inspected via the accessory toggle.
                // The cornea and eyelash maps are shared game resources, not present
                // in this IFF. Skip their transparent overlays; neutral eye/mouth
                // shading is a preview approximation, not recovered identity data.
                for(IffFaceDecoder.Part p:face.mesh.parts)if(p.material!=4&&p.material!=5&&(p.material!=0||accessory))draw(p.material,p.material==6?hairTex:p.material==1?skinTex:tex,p.first,p.count);
            }else draw(mode==1?7:8,tex,0,count);
            for(int h:locs)if(h>=0)GLES20.glDisableVertexAttribArray(h);
        }
    }
}
