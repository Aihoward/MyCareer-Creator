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

/** Local OpenGL ES preview; no model/texture is uploaded or saved. */
final class FaceMeshView extends GLSurfaceView{
    private final Model renderer;
    private final ScaleGestureDetector pinch;
    private float lastX,lastY;
    FaceMeshView(Context c,IffFaceDecoder.Mesh mesh){
        super(c);setEGLContextClientVersion(2);setEGLConfigChooser(8,8,8,8,16,0);
        renderer=new Model(mesh);setRenderer(renderer);setRenderMode(RENDERMODE_WHEN_DIRTY);
        pinch=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector detector){renderer.zoom=Math.max(.65f,Math.min(3.5f,renderer.zoom*detector.getScaleFactor()));requestRender();return true;}
        });
        setContentDescription("Rotatable original IFF head mesh; drag to rotate, pinch to zoom");
    }
    void reset(){renderer.yaw=0;renderer.pitch=0;renderer.zoom=1;requestRender();}
    void changeTexture(Bitmap bitmap){queueEvent(()->renderer.setImage(bitmap));requestRender();}
    @Override public boolean onTouchEvent(MotionEvent event){
        pinch.onTouchEvent(event);
        float x=event.getX(),y=event.getY();
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&event.getPointerCount()==1&&!pinch.isInProgress()){
            renderer.yaw+=(x-lastX)*.5f;renderer.pitch=Math.max(-85,Math.min(85,renderer.pitch+(y-lastY)*.5f));requestRender();
        }
        lastX=x;lastY=y;return true;
    }
    private static final class Model implements GLSurfaceView.Renderer{
        final FloatBuffer verts;final ShortBuffer indices;final int count;
        final float[] proj=new float[16],model=new float[16],mvp=new float[16],view=new float[16],mv=new float[16];
        volatile float yaw,pitch,zoom=1;
        int program,tex;boolean textured;Bitmap image;
        Model(IffFaceDecoder.Mesh mesh){
            verts=ByteBuffer.allocateDirect(mesh.vertices.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();verts.put(mesh.vertices).position(0);
            indices=ByteBuffer.allocateDirect(mesh.triangles.length*2).order(ByteOrder.nativeOrder()).asShortBuffer();indices.put(mesh.triangles).position(0);count=mesh.triangles.length;
        }
        static int shader(int type,String source){int id=GLES20.glCreateShader(type);GLES20.glShaderSource(id,source);GLES20.glCompileShader(id);return id;}
        @Override public void onSurfaceCreated(GL10 g,EGLConfig config){
            GLES20.glClearColor(.075f,.08f,.10f,1);GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            int vs=shader(GLES20.GL_VERTEX_SHADER,"attribute vec3 aPos; attribute vec3 aNorm; attribute vec2 aUV; uniform mat4 uMVP; uniform mat4 uModel; varying vec2 uv; varying float light; void main(){ gl_Position=uMVP*vec4(aPos,1.0); vec3 n=normalize((uModel*vec4(aNorm,0.0)).xyz); light=0.5+0.5*abs(dot(n,normalize(vec3(0.35,0.65,1.0)))); uv=aUV; }");
            int fs=shader(GLES20.GL_FRAGMENT_SHADER,"precision mediump float; varying vec2 uv; varying float light; uniform sampler2D uTex; uniform float uTextured; void main(){vec3 base=mix(vec3(.82,.80,.77),texture2D(uTex,clamp(uv,0.0,1.0)).rgb,uTextured);gl_FragColor=vec4(base*light,1.0);}");
            program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program);GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);
            int[] ids=new int[1];GLES20.glGenTextures(1,ids,0);tex=ids[0];setImage(image);
        }
        void setImage(Bitmap bitmap){
            image=bitmap;textured=bitmap!=null;
            if(tex==0)return;
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,tex);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
            if(bitmap!=null)GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,bitmap,0);
            else{ByteBuffer pixel=ByteBuffer.allocateDirect(4);pixel.putInt(-1).position(0);GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,1,1,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,pixel);}
        }
        @Override public void onSurfaceChanged(GL10 g,int width,int height){
            GLES20.glViewport(0,0,width,height);float aspect=Math.max(.1f,(float)width/Math.max(1,height));
            Matrix.perspectiveM(proj,0,32,aspect,.1f,30f);
        }
        @Override public void onDrawFrame(GL10 g){
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT|GLES20.GL_DEPTH_BUFFER_BIT);GLES20.glUseProgram(program);
            Matrix.setIdentityM(model,0);Matrix.rotateM(model,0,pitch,1,0,0);Matrix.rotateM(model,0,yaw,0,1,0);Matrix.scaleM(model,0,zoom,zoom,zoom);
            Matrix.setLookAtM(view,0,0,0,4.5f,0,0,0,0,1,0);Matrix.multiplyMM(mv,0,view,0,model,0);Matrix.multiplyMM(mvp,0,proj,0,mv,0);
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program,"uMVP"),1,false,mvp,0);GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program,"uModel"),1,false,model,0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,tex);GLES20.glUniform1i(GLES20.glGetUniformLocation(program,"uTex"),0);GLES20.glUniform1f(GLES20.glGetUniformLocation(program,"uTextured"),textured?1:0);
            String[] names={"aPos","aNorm","aUV"};int[] offs={0,3,6},sizes={3,3,2},locs=new int[3];
            for(int i=0;i<3;i++){int h=GLES20.glGetAttribLocation(program,names[i]);locs[i]=h;if(h<0)continue;verts.position(offs[i]);GLES20.glEnableVertexAttribArray(h);GLES20.glVertexAttribPointer(h,sizes[i],GLES20.GL_FLOAT,false,32,verts);}
            indices.position(0);GLES20.glDrawElements(GLES20.GL_TRIANGLES,count,GLES20.GL_UNSIGNED_SHORT,indices);
            for(int h:locs)if(h>=0)GLES20.glDisableVertexAttribArray(h);
        }
    }
}
