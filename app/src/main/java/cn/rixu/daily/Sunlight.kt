package cn.rixu.daily

import android.opengl.GLES30 as G
import android.opengl.Matrix as M
import android.util.Log
import kotlin.math.*

private const val terrainVertex="""#version 300 es
precision highp float;
layout(location=0) in vec3 aPos;
layout(location=1) in vec4 aNormal;
#ifdef JOINTS
uniform mat4 joint[JOINTS];
uniform int posing;
uniform float eyeClose;
layout(location=3) in vec4 boneIndex;
layout(location=4) in vec4 strength;
layout(location=5) in vec2 fold;
#endif
layout(location=2) in vec4 aColor;
uniform mat4 uModel,uVP,uLight;
uniform vec3 focus;
uniform vec2 companion;
uniform float t;
out vec3 P,N,lightPos,localP;
out vec4 paint;
void main(){
    mat4 bone=uModel;
    vec3 position=aPos;
#ifdef JOINTS
    if(posing>0){
        if(posing==2){
            ivec4 k=ivec4(boneIndex+.5);
            bone=joint[k.x];
            if(strength.y>0.){
                bone=bone*strength.x+joint[k.y]*strength.y;
                if(strength.z>0.)bone+=joint[k.z]*strength.z;
                if(strength.w>0.)bone+=joint[k.w]*strength.w;
            }
            position.yz+=fold*eyeClose;
        }else{
            bone=joint[int(aNormal.w*127.+.5)];
        }
        if(bone[3][3]==0.){gl_Position=vec4(0.,0.,2.,1.);return;}
    }
#endif
    vec3 p=(bone*vec4(position,1.)).xyz;
    if(aColor.a>2.5 && aColor.a<3.5)p.x+=.024*sin(1.6*t+p.x*.9+p.z*.67)*min(2.,max(0.,p.y-1.65));
    if(aColor.a>.5 && aColor.a<1.5)p.y+=.017*sin(t*2.4+p.x*3.85+p.z*4.3)+.01*sin(p.x*5.1-p.z*1.2-t);
    // Flexible ground cover parts under the cat and the travelling friend.
    // Use the existing vertex pass. Rigid scenery and potted plants never bend.
    if(aColor.a>6.5){
        vec2 a=p.xz-focus.xz;
        vec2 b=p.xz-companion;
        vec2 nearFoot=dot(a,a)<dot(b,b)?a:b;
        float weight=1.-smoothstep(.46,1.39,dot(nearFoot,nearFoot));
        float h=max(0.,p.y-(aColor.a>7.5?-.04:.018));
        p.xz+=nearFoot*(h*.81*weight);
        p.x+=.086*h*sin(1.43*t+p.z*.73+p.x*.53)*(1.-weight);
        p.y-=h*weight;
    }else if(aColor.a>5.5){p.y=mod(floor(aPos.y*2.)*.5-t*.82+aPos.z*.49,6.)+fract(aPos.y*2.)*.5;p.x+=.34*sin(t+p.z*.53);}
    N=normalize(mat3(bone)*aNormal.xyz);
    lightPos=(uLight*vec4(p+.026*N,1.)).xyz*.5+.5;
    paint=vec4(aColor.rgb/255.,aColor.a>7.5?2.:(aColor.a>6.5?0.:aColor.a));P=p;localP=aPos;
    gl_Position=uVP*vec4(p,1.);
}
"""
private const val terrainPixel="""#version 300 es
precision highp float;
precision highp sampler2DShadow;
in vec3 P,N,lightPos,localP;
in vec4 paint;
out vec4 frag;
uniform vec3 eye,focus,sun,fog,key,lampA,lampB;
uniform float t,dusk,masking;
uniform int shadows;
uniform sampler2DShadow shadowTex;
float visibility(){
    if(shadows==0||min(lightPos.x,lightPos.y)<.002||max(lightPos.x,lightPos.y)>.998||lightPos.z>=.999||lightPos.z<=.0)return 1.;
    vec3 p=lightPos-vec3(0.,0.,.0012);
    if(shadows==1)return texture(shadowTex,p);
    vec2 off=vec2(.00081,.00068);
    float shade=texture(shadowTex,p+vec3(off,0.));
    shade+=texture(shadowTex,p+vec3(-off,0.));
    return .5*shade;
}
void main(){
    float alpha=1.;
    vec3 v=eye-P;
    float dist=length(v);
    vec3 dir=v/dist;
    vec3 norm=normalize(N);
    if(masking<0. && fract(dot(floor(gl_FragCoord.xy),vec2(.3125,.4375)))>-masking)discard;
    if(masking>.5 && P.y>.17){
        vec3 e=eye-focus;
        float f=dot(v,e)/dot(e,e);
        if (f<.33 || (f<.54 && P.y>1.41)) discard;
        if(f<.902){
            float separation=length(v-f*e);
            float threshold=1.03+.45*(1.-f);
            if(separation<threshold+.18){
                float hole=smoothstep(threshold-.13,threshold+.15,separation);
                if(hole<.02||fract(gl_FragCoord.x*.5+gl_FragCoord.y*.25)>.86*hole+.14)discard;
            }
        }
    }
    if(paint.a>3.5&&paint.a<4.5){
        float r=length(localP.xz*vec2(1.83,1.11));
        frag=vec4(.19,.105,.08,.38*(1.-smoothstep(.20,1.,r)));return;
    }
    float vis=visibility();
    float facing=max(0.,dot(norm,sun));
    float hemi=.5+.5*norm.y;
    vec3 sky=mix(vec3(.64,.51,.44),vec3(.89,.92,.98),hemi);
    sky=mix(sky,sky*vec3(.68,.75,.97),dusk);
    vec3 light=sky*.82+key*(.369*facing+.073)*(.17+.83*vis);
    light+=.048*max(0.,dot(norm,normalize(vec3(.5,.25,.91))));
    // Two short-range pools of light. No extra lights, depth passes or texture
    // reads on sunny days. A cool ambient floor preserves readable paths at night.
    if(dusk>.02 && (paint.a<.5 || (paint.a>2.5 && paint.a<3.5))){
        vec3 a=P-lampA;
        vec3 b=P-lampB;
        vec2 g=max(vec2(0.),vec2(1.)-vec2(dot(a,a),dot(b,b))*.052);
        g*=g;
        float glow=min(1.23,g.x+g.y);
        float dark=dusk*dusk;
        light*=mix(vec3(1.),vec3(.754,.807,.962),dark);
        light+=vec3(.61,.344,.128)*glow*dusk;
    }
    vec3 col=paint.rgb*light;
    float rim=1.-max(0.,dot(norm,dir));
    col+=vec3(.06,.037,.011)*vis*(rim*rim*rim)*hemi;
    if(paint.a>.5&&paint.a<1.5){
        float waves=shadows==0?sin(P.z*18.+P.x*1.7+t*2.):sin(P.z*23.+P.x*2.+t*2.2+sin(P.x*6.+t*.54)+sin(P.x*4.21-P.z*4.+t*1.56));
        float ripples=shadows==0?waves:waves*.5+.5*sin(P.z*10.2-P.x*2.+t*2.);
        float shine=shadows==0?.31*smoothstep(.94,1.,ripples):smoothstep(.8,.96,ripples+sin(P.x*8.73+t)*.14);
        col=mix(paint.rgb*(1.-.37*dusk),fog,.39*pow(1.-abs(dir.y),2.));
        col+=(.025*ripples+.24*shine)*vec3(.95,1.,1.)*(1.-.82*smoothstep(14.,34.,dist));
        col*=.84+.16*vis;
    }else if(paint.a>1.5&&paint.a<2.5){
        col=paint.rgb*.997+.012;
    }else if(paint.a>5.5){
        col=paint.rgb;
    }else if(paint.a>4.5){
        col=paint.rgb;
        alpha=P.y>3.? .107*(1.-smoothstep(1.3,9.,localP.z)):.47+.43*sin(2.83*t+P.x+P.z);
    }
    float haze=smoothstep(13.,41.+dusk*14.,dist)*(paint.a>.5&&paint.a<1.5?.62:1.);
    col=mix(col,fog,.89*haze);
    col=col*(1.042-.079*col);
    float value=dot(col,vec3(.23,.62,.15));
    col=mix(col,vec3(value),.035);
    col=mix(col,col*vec3(1.015,.98,.941)+vec3(.012,.006,.002),.55);
    col=mix(col,vec3(.74,.805,.914),clamp((dist-8.)*.009,0.,.12));
    frag=vec4(col,alpha);
}
"""
private const val sunVertex="""#version 300 es
precision highp float;
layout(location=0) in vec3 aPos;
uniform mat4 m;
void main(){gl_Position=m*vec4(aPos,1.);}
"""
private const val sunPixel="""#version 300 es
precision mediump float;
void main(){}
"""
internal const val skyVertex="""#version 300 es
precision highp float;
out vec2 uv;
void main(){
    uv=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
    gl_Position=vec4(uv*2.-1.,.9999,1.);
}
"""
private const val skyPixel="""#version 300 es
precision highp float;
in vec2 uv;
uniform vec3 highCol,lowCol;
uniform float night,t,heading;
uniform vec2 altitude;
out vec4 frag;
void main(){
    float h=altitude.x*(uv.y*2.-1.)-altitude.y;
    vec3 rgb=mix(lowCol,highCol,smoothstep(-.103,.234,h));
    if(night>.5){
    vec2 st=(uv+vec2(heading*.36,0.))*vec2(51.,90.);
    vec2 tile=floor(st);
    float seed=fract(sin(dot(tile,vec2(14.45,83.13)))*4758.266);
    float r=length(fract(st)-.5);
    if(seed>.925 && r<.12)
        rgb+=vec3(.9,.85,.6)*(1.-smoothstep(.02,.11,r))*(.7+.3*cos(t+seed*60.));
    }
    frag=vec4(rgb,1.);
}
"""
internal fun program(v:String,f:String):Int{
    fun shader(type:Int,src:String):Int{
        val id=G.glCreateShader(type);G.glShaderSource(id,src);G.glCompileShader(id)
        val ok=IntArray(1);G.glGetShaderiv(id,G.GL_COMPILE_STATUS,ok,0)
        check(ok[0]==1){G.glGetShaderInfoLog(id)}
        return id
    }
    val id=G.glCreateProgram()
    val vertex=shader(G.GL_VERTEX_SHADER,v)
    val frag=shader(G.GL_FRAGMENT_SHADER,f)
    G.glAttachShader(id,vertex);G.glAttachShader(id,frag);G.glLinkProgram(id)
    val ok=IntArray(1);G.glGetProgramiv(id,G.GL_LINK_STATUS,ok,0)
    check(ok[0]==1){G.glGetProgramInfoLog(id)}
    G.glDeleteShader(vertex);G.glDeleteShader(frag)
    return id
}
private fun tint(location:Int,rgb:Int){G.glUniform3f(location,(rgb shr 16 and 255)/255f,(rgb shr 8 and 255)/255f,(rgb and 255)/255f)}
internal class Sunlight(private val mapSize:Int=1024){
    private val main=try{
        program(terrainVertex.replace("#version 300 es","#version 300 es\n#define JOINTS $JOINT_LIMIT"),terrainPixel)
    }catch(e:IllegalStateException){
        Log.w("RixuView","Per-part character rendering",e)
        program(terrainVertex,terrainPixel)
    }
    private val sky=program(skyVertex,skyPixel)
    private val depth=program(sunVertex,sunPixel)
    private val depthMatrix=G.glGetUniformLocation(depth,"m")
    private fun id(key:String)=G.glGetUniformLocation(main,key)
    private val matrices=id("joint[0]")
    private val posing=id("posing")
    private val eyeClose=id("eyeClose")
    val paletteSupported=matrices>=0&&posing>=0
    var packed=true
    private val joints=FloatArray(JOINT_LIMIT*16)
    private var batching:RigParts?=null
    private val vp=id("uVP");private val model=id("uModel");private val light=id("uLight")
    private val eye=id("eye");private val focus=id("focus");private val sun=id("sun")
    private val time=id("t");private val shadows=id("shadows");private val sampler=id("shadowTex")
    private val mask=id("masking");private val dusk=id("dusk");private val key=id("key");private val fog=id("fog")
    private val companion=id("companion")
    private val lampA=id("lampA")
    private val lampB=id("lampB")
    private val lamps=floatArrayOf(
        -3.43f,1.5f,-2.48f, .03f,1.5f,-2.48f,
        -1.4f,1.6f,-1f, 2.44f,1.3f,-2.65f,
        0f,.85f,1.64f, -5.25f,1.2f,3.75f,
        0f,1.48f,-5.83f, 5.42f,1.65f,1.95f,
        0f,.25f,0f, -1.88f,1.67f,-4.58f,
        -1.92f,.66f,2.36f, 1.64f,.66f,-.66f,
        .26f,1.6f,.31f, 0f,2f,-5.11f,
        5.9f,1.97f,3.72f, -2.74f,1.05f,-2.63f,
        .18f,2.22f,-4.72f, 4.48f,1.18f,.38f,
        -.81f,1.82f,-4.93f, 3.79f,1.42f,2.07f,
        -2.48f,2.26f,-4.1f, 2.48f,2.26f,-4.1f,
        .53f,.65f,1.15f, -4.34f,2.34f,-4.12f
    )
    private val hi=G.glGetUniformLocation(sky,"highCol");private val lo=G.glGetUniformLocation(sky,"lowCol")
    private val night=G.glGetUniformLocation(sky,"night");private val clock=G.glGetUniformLocation(sky,"t")
    private val heading=G.glGetUniformLocation(sky,"heading")
    private val altitude=G.glGetUniformLocation(sky,"altitude")
    private val lightVP=FloatArray(16)
    private val target=IntArray(2)
    private var valid=false
    private val vector=V(-.52f,1f,.47f).unit()
    private val identity=FloatArray(16).apply{M.setIdentityM(this,0)}
    init{
        G.glDisable(G.GL_CULL_FACE)
        G.glEnable(G.GL_DEPTH_TEST)
        G.glDepthFunc(G.GL_LEQUAL)
        G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glGenTextures(1,target,0)
        G.glBindTexture(G.GL_TEXTURE_2D,target[0])
        G.glTexImage2D(G.GL_TEXTURE_2D,0,G.GL_DEPTH_COMPONENT16,mapSize,mapSize,0,G.GL_DEPTH_COMPONENT,G.GL_UNSIGNED_SHORT,null)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_COMPARE_MODE,G.GL_COMPARE_REF_TO_TEXTURE)
        G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_COMPARE_FUNC,G.GL_LEQUAL)
        G.glGenFramebuffers(1,target,1)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,target[1])
        G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_DEPTH_ATTACHMENT,G.GL_TEXTURE_2D,target[0],0)
        G.glDrawBuffers(1,intArrayOf(G.GL_NONE),0);G.glReadBuffer(G.GL_NONE)
        valid=G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER)==G.GL_FRAMEBUFFER_COMPLETE
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,0)
    }
    fun bake(mesh:Mesh,room:Boolean){
        if(!valid)return
        val edge=if(room)8f else 14f
        val proj=FloatArray(16);val view=FloatArray(16)
        M.orthoM(proj,0,-edge,edge,-edge,edge,.1f,62f)
        M.setLookAtM(view,0,vector.x*30,vector.y*30,vector.z*30,0f,0f,0f,0f,1f,0f)
        M.multiplyMM(lightVP,0,proj,0,view,0)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER,target[1]);G.glViewport(0,0,mapSize,mapSize)
        G.glClear(G.GL_DEPTH_BUFFER_BIT)
        G.glUseProgram(depth);G.glUniformMatrix4fv(depthMatrix,1,false,lightVP,0)
        G.glEnable(G.GL_POLYGON_OFFSET_FILL);G.glPolygonOffset(1.2f,1.7f)
        mesh.draw()
        G.glDisable(G.GL_POLYGON_OFFSET_FILL);G.glBindFramebuffer(G.GL_FRAMEBUFFER,0)
    }
    fun begin(width:Int,height:Int,scene:Int,angle:Float,t:Float,matrix:FloatArray,x:Float,y:Float,z:Float,tx:Float,ty:Float,tz:Float,quality:Int,lightMode:Int=0,still:Boolean=false,pitch:Float=.55f,otherX:Float=40f,otherZ:Float=40f){
        lastRig=null
        val p=places[scene]
        val native=scene==4||scene==9
        val level=when{native->1f;lightMode==3->.91f;lightMode==2->.41f;lightMode==1->0f;scene==5->.56f;else->0f}
        val skyColor=if(native||lightMode==0)p.sky else when(lightMode){3->0x192c50;2->0x768dbd;else->0x83cddc}
        val horizon=if(native||lightMode==0)p.fog else when(lightMode){3->0x606793;2->0xffbb8e;else->0xffefcf}
        val lightColor=if(native||lightMode==0)p.light else when(lightMode){3->0xadafdc;2->0xffc08c;else->0xfff1db}
        G.glViewport(0,0,width,height)
        G.glClearColor(.96f,.89f,.78f,1f)
        G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        G.glDisable(G.GL_DEPTH_TEST)
        G.glUseProgram(sky)
        G.glUniform1f(night,level);G.glUniform1f(clock,t);G.glUniform1f(heading,angle)
        G.glUniform2f(altitude,.333f*height/min(width,height)*cos(pitch),sin(pitch))
        tint(hi,skyColor);tint(lo,if(scene==7&&level==0f)0xc9e8e9 else horizon)
        G.glBindVertexArray(0);G.glDrawArrays(G.GL_TRIANGLES,0,3)
        G.glEnable(G.GL_DEPTH_TEST)
        G.glUseProgram(main)
        G.glUniformMatrix4fv(vp,1,false,matrix,0);G.glUniformMatrix4fv(light,1,false,lightVP,0)
        G.glUniform3f(eye,x,y,z);G.glUniform3f(focus,tx,ty,tz)
        G.glUniform2f(companion,otherX,otherZ)
        G.glUniform3f(sun,vector.x,vector.y,vector.z)
        G.glUniform1f(time,if(still)0f else t);G.glUniform1f(dusk,level)
        tint(key,lightColor);tint(fog,horizon)
        if(level>.02f){
            G.glUniform3fv(lampA,1,lamps,scene*6)
            G.glUniform3fv(lampB,1,lamps,scene*6+3)
        }
        G.glActiveTexture(G.GL_TEXTURE0);G.glBindTexture(G.GL_TEXTURE_2D,target[0])
        G.glUniform1i(sampler,0);G.glUniform1i(shadows,if(valid)quality else 0)
        G.glUniform1f(mask,1f)
    }
    fun world(mesh:Mesh,x:Float,z:Float,ex:Float,ey:Float,ez:Float,dt:Float,bx:Float,bz:Float){
        G.glUniformMatrix4fv(model,1,false,identity,0)
        mesh.view(mask,x,z,ex,ey,ez,dt,bx,bz)
    }
    private var lastRig:RigParts?=null
    fun fur(draw:FurDraw,skeleton:CatSkeleton,neck:Int,hat:Int){
        lastRig=null
        if(paletteSupported){
            G.glUniformMatrix4fv(matrices,CatSkeleton.COUNT,false,skeleton.bones,0)
            G.glUniform1f(eyeClose,skeleton.blink)
            G.glUniform1i(posing,2)
        }else G.glUniformMatrix4fv(model,1,false,identity,0)
        draw.draw(skeleton,neck,hat)
        if(paletteSupported)G.glUniform1i(posing,0)
    }
    fun draw(mesh:Mesh,m:FloatArray=identity){
        lastRig=null
        G.glUniformMatrix4fv(model,1,false,m,0);mesh.draw()
    }
    /** Opaque parts of an actor share one draw. Zero transforms hide optional
     * slots, for example the open eyes during a blink. The translucent ground
     * shadow and separately equipped clothing retain their own passes. */
    fun pose(rig:RigParts){
        if(!paletteSupported||!packed)return
        batching=rig
        for(k in 0 until rig.slots)joints[k*16+15]=0f
    }
    fun draw(piece:RigPiece,m:FloatArray=identity,copy:Int=0){
        if(BuildConfig.DEBUG)check(copy in 0 until piece.copies)
        if(batching===piece.rig){
            System.arraycopy(m,0,joints,(piece.slot+copy)*16,16)
        }else{
            G.glUniformMatrix4fv(model,1,false,m,0)
            piece.rig.draw(piece.first+piece.count*copy,piece.count,lastRig!==piece.rig)
            lastRig=piece.rig
        }
    }
    fun renderPose(){
        val rig=batching?:return
        batching=null
        G.glUniformMatrix4fv(matrices,rig.slots,false,joints,0)
        G.glUniform1i(posing,1)
        rig.render()
        G.glUniform1i(posing,0)
        lastRig=rig
    }
    fun actors(){lastRig=null;G.glUniform1f(mask,0f)}
    fun fadeActor(amount:Float){G.glUniform1f(mask,-amount.coerceIn(.002f,1f))}
    fun blend(on:Boolean){
        if(on){G.glEnable(G.GL_BLEND);G.glDepthMask(false)}
        else{G.glDisable(G.GL_BLEND);G.glDepthMask(true)}
    }
}

