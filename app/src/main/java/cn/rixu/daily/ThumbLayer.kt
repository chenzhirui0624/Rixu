package cn.rixu.daily

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.opengl.GLES30 as G
import android.opengl.GLUtils

/** Geometry in the same root coordinates as the game and touch target.
 * Only immutable boxes and one packed pointer value cross the render boundary. */
internal class ThumbControl {
    class Bounds(val left:Float,val top:Float,val w:Int,val h:Int)
    @Volatile var window:Bounds?=null
    @Volatile var target:Bounds?=null
    companion object {
        const val SURFACE_FLOOR=396
        const val REST=0x7fc0000000000000L // NaN in x, distinct from a held centre.
    }
    @Volatile var supported=false
    @Volatile var shift=REST
        private set

    // Pick the path once at pointer-down. A change of render tier during a
    // gesture must never move the same indicator between two surfaces.
    fun canDraw(limited:Boolean,width:Int,height:Int):Boolean{
        if(!limited||!supported||width<=0||height<=0)return false
        val view=window?:return false
        val icon=target?:return false
        if(icon.w<=0||icon.h<=0)return false
        return minOf(view.w,view.h)/2>=maxOf(SURFACE_FLOOR,minOf(width,height))
    }
    fun move(x:Float,y:Float){
        shift=if(!x.isFinite()||!y.isFinite())REST
        else (x.toRawBits().toLong() shl 32) or (y.toRawBits().toLong() and 0xffffffffL)
    }
    fun stop(){shift=REST}
}

/** Draw the stick on the scene's surface using two pre-multiplied sprites.
 * Keep a single input path whether a driver accepts these textures or not. */
internal class ThumbLayer(context:Context){
    private val ids=IntArray(2)
    private val shader=program(
        """#version 300 es
        uniform vec4 rect;
        out vec2 uv;
        void main(){
            uv=vec2(float(gl_VertexID&1),float(gl_VertexID>>1));
            gl_Position=vec4(rect.xy+rect.zw*(uv-.5),0.,1.);
        }""",
        """#version 300 es
        precision mediump float;
        uniform sampler2D icon;
        in vec2 uv;
        out vec4 pixel;
        void main(){pixel=texture(icon,uv);}
        """)
    private val rect=G.glGetUniformLocation(shader,"rect")
    private val tex=G.glGetUniformLocation(shader,"icon")
    init{
        G.glGenTextures(2,ids,0)
        G.glActiveTexture(G.GL_TEXTURE0)
        for(k in 0..1){
            val side=if(k==0)256 else 128
            val bitmap=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
            try{
                val c=Canvas(bitmap)
                val scale=256/112f
                c.translate(side*.5f,side*.5f)
                c.scale(scale,scale)
                val p=Paint(Paint.ANTI_ALIAS_FLAG)
                val r=112f*.465f
                if(k==0){
                    p.color=0x4049362c
                    c.drawCircle(0f,0f,r,p)
                    p.color=0xc4fcf4df.toInt();p.style=Paint.Style.STROKE;p.strokeWidth=1.3f
                    c.drawCircle(0f,0f,r,p)
                    p.style=Paint.Style.FILL;p.color=0xbffcf4df.toInt()
                    repeat(4){c.drawCircle(0f,-r*.81f,2f,p);c.rotate(90f)}
                }else{
                    p.color=0x4a49362c
                    c.drawCircle(0f,3f,r*.449f,p)
                    p.color=0xe8fcf4df.toInt();c.drawCircle(0f,0f,r*.44f,p)
                    val d=requireNotNull(context.getDrawable(R.drawable.ic_paw)).mutate()
                    d.setTint(0xb049362c.toInt())
                    c.scale(.5f,.5f);d.setBounds(-21,-21,21,21);d.draw(c)
                }
                G.glBindTexture(G.GL_TEXTURE_2D,ids[k])
                G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR_MIPMAP_LINEAR)
                G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
                G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
                G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(G.GL_TEXTURE_2D,0,bitmap,0)
                G.glGenerateMipmap(G.GL_TEXTURE_2D)
            }finally{bitmap.recycle()}
        }
        G.glBindTexture(G.GL_TEXTURE_2D,0)
        check(G.glGetError()==G.GL_NO_ERROR)
    }
    fun draw(input:ThumbControl){
        val shift=input.shift
        if(shift==ThumbControl.REST)return
        val frame=input.window?:return
        val target=input.target?:return
        if(frame.w<=0||frame.h<=0||target.w<=0||target.h<=0)return
        val x=2f*(target.left+target.w*.5f-frame.left)/frame.w-1f
        val y=1f-2f*(target.top+target.h*.5f-frame.top)/frame.h
        val dx=2f*Float.fromBits((shift ushr 32).toInt())/frame.w
        val dy=-2f*Float.fromBits(shift.toInt())/frame.h
        val width=2f*target.w/frame.w;val height=-2f*target.h/frame.h
        G.glUseProgram(shader);G.glBindVertexArray(0)
        G.glDisable(G.GL_DEPTH_TEST);G.glEnable(G.GL_BLEND)
        G.glBlendFunc(G.GL_ONE,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glActiveTexture(G.GL_TEXTURE0)
        G.glUniform1i(tex,0)
        G.glUniform4f(rect,x,y,width,height)
        G.glBindTexture(G.GL_TEXTURE_2D,ids[0])
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
        G.glUniform4f(rect,x+dx,y+dy,width*.5f,height*.5f)
        G.glBindTexture(G.GL_TEXTURE_2D,ids[1])
        G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
        G.glBindTexture(G.GL_TEXTURE_2D,0)
        G.glBlendFunc(G.GL_SRC_ALPHA,G.GL_ONE_MINUS_SRC_ALPHA)
        G.glDisable(G.GL_BLEND);G.glEnable(G.GL_DEPTH_TEST)
    }
}
