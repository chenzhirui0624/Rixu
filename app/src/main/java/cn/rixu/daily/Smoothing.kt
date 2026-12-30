package cn.rixu.daily

import android.opengl.GLES30 as G
import android.util.Log

// A single color target, no multisampled buffers or history from the previous frame.
// Keep text and controls outside of this pass. Read neighbours only in the 3D image.
private const val softOutline="""#version 300 es
precision highp float;
in vec2 uv;
uniform sampler2D imageMap;
uniform vec2 unitStep;
out vec4 frag;
float energy(vec3 c){return dot(c,vec3(.25,.63,.12));}
void main(){
    vec3 base=texture(imageMap,uv).rgb;
    if(unitStep.x==0.){frag=vec4(base,1.);return;}
    vec2 dx=vec2(unitStep.x,0.);
    vec2 dy=vec2(0.,unitStep.y);
    vec3 l=texture(imageMap,uv-dx).rgb;
    vec3 r=texture(imageMap,uv+dx).rgb;
    vec3 b=texture(imageMap,uv-dy).rgb;
    vec3 t=texture(imageMap,uv+dy).rgb;
    float a=energy(l), c=energy(r), d=energy(b), e=energy(t), y=energy(base);
    float low=min(min(a,c),min(d,e)), high=max(max(a,c),max(d,e));
    float spread=max(y,high)-min(y,low);
    float gate=smoothstep(.037+.06*high,.133+.09*high,spread);
    if(gate<.01){frag=vec4(base,1.);return;}
    // Follow a diagonal for a fraction of one pixel. Preserve fine isolated details
    // such as whiskers, snow and the tip of a fishing line.
    vec2 tangent=vec2(e-d,a-c);
    tangent/=max(max(abs(tangent.x),abs(tangent.y)),.027);
    vec2 delta=unitStep*tangent*.74;
    vec3 along=.5*(texture(imageMap,uv+delta).rgb+texture(imageMap,uv-delta).rgb);
    float corner=abs(tangent.x*tangent.y);
    float thin=clamp(abs(y-.25*(a+c+d+e))/max(.001,spread),0.,1.);
    vec3 smoothColor=mix(base,along,.64*corner);
    float weight=.31*clamp(thin*1.75,0.,1.)*(1.-.66*smoothstep(.62,1.,thin));
    smoothColor=mix(smoothColor,.25*(l+r+b+t),weight);
    frag=vec4(mix(base,smoothColor,gate),1.);
}
"""

internal class Smoothing {
    private val targets=IntArray(3)
    private var shader=0
    private var sampler=0
    private var offset=0
    private var w=0
    private var h=0
    private var usable=true
    var smoothing=false
        private set
    private val dropDepth=intArrayOf(G.GL_DEPTH_ATTACHMENT)
    private fun release(){
        if(targets[0]!=0)G.glDeleteFramebuffers(1,targets,0)
        if(targets[1]!=0)G.glDeleteTextures(1,targets,1)
        if(targets[2]!=0)G.glDeleteRenderbuffers(1,targets,2)
        w=0;h=0;targets.fill(0)
    }
    private fun allocate(width:Int,height:Int){
        if(shader==0){
            shader=program(skyVertex,softOutline)
            sampler=G.glGetUniformLocation(shader,"imageMap")
            offset=G.glGetUniformLocation(shader,"unitStep")
        }
        G.glGenTextures(1,targets,1)
        G.glBindTexture(G.GL_TEXTURE_2D,targets[1])
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
        G.glTexStorage2D(G.GL_TEXTURE_2D,1,G.GL_RGBA8,width,height)
        G.glBindTexture(G.GL_TEXTURE_2D,0)
        G.glGenRenderbuffers(1,targets,2)
        G.glBindRenderbuffer(G.GL_RENDERBUFFER,targets[2])
        G.glRenderbufferStorage(G.GL_RENDERBUFFER,if(minOf(width,height)<630)G.GL_DEPTH_COMPONENT16 else G.GL_DEPTH_COMPONENT24,width,height)
        G.glBindRenderbuffer(G.GL_RENDERBUFFER,0)
        G.glGenFramebuffers(1,targets,0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,targets[0])
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_COLOR_ATTACHMENT0,G.GL_TEXTURE_2D,targets[1],0)
        G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER,G.GL_DEPTH_ATTACHMENT,G.GL_RENDERBUFFER,targets[2])
        check(G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)==G.GL_FRAMEBUFFER_COMPLETE)
        w=width;h=height
    }
    // The window keeps its native buffer size for a whole session. At reduced
    // resolution a single bilinear lookup stretches a complete frame to it.
    // No Android layout pass, SurfaceView crop or black border during a switch.
    fun start(width:Int,height:Int,allow:Boolean,scale:Boolean):Boolean{
        smoothing=usable&&allow&&!scale&&width*height<=1_620_000&&minOf(width,height)>=440
        if(!usable)return false
        if(!smoothing&&!scale){
            // Keep the smallest off-screen target available when attempting
            // direct rendering again. At 320 × 685 this costs about 1.25 MiB
            // and avoids a new allocation if a 60 Hz probe fails.
            if(w*h>220_000)release()
            return false
        }
        if(w==width&&h==height){
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,targets[0])
            return true
        }
        if(w>0)release()
        return try{
            allocate(width,height);true
        }catch(e:RuntimeException){
            usable=false;smoothing=false
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,0)
            release()
            Log.w("RixuView","Smooth edges unavailable. Using direct rendering.",e)
            false
        }
    }
    fun present(windowW:Int,windowH:Int){
        G.glInvalidateFramebuffer(G.GL_FRAMEBUFFER,1,dropDepth,0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,0)
        G.glViewport(0,0,windowW,windowH)
        G.glDisable(G.GL_DEPTH_TEST)
        G.glUseProgram(shader)
        G.glActiveTexture(G.GL_TEXTURE0)
        G.glBindTexture(G.GL_TEXTURE_2D,targets[1])
        G.glUniform1i(sampler,0)
        if(smoothing)G.glUniform2f(offset,1f/w,1f/h)else G.glUniform2f(offset,0f,0f)
        G.glBindVertexArray(0);G.glDrawArrays(G.GL_TRIANGLES,0,3)
        G.glBindTexture(G.GL_TEXTURE_2D,0)
        G.glEnable(G.GL_DEPTH_TEST)
    }
}
