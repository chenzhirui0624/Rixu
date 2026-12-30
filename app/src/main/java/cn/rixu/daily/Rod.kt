package cn.rixu.daily

import android.opengl.Matrix as M
import kotlin.math.*

internal fun poolX(area:Int)=if(area==11)4.84f else 0f
internal fun poolZ(area:Int)=when(area){11->-1.63f;7->-6.41f;else->-4.41f}
internal fun poolY(area:Int)=when(area){11->.096f;7->-.123f;else->-.17f}

/** GL thread only. Pose a jointed rod and connect the moving tip to the actual float.
 * The three spots share a small set of static unit-length meshes. */
internal class Rod{
    private val m=FloatArray(16)
    private val handle=Geo().apply{
        cyl(0f,-.124f,0f,.055f,1.12f,0xae6535,9,.032f)
        cyl(0f,-.143f,0f,.068f,.33f,0x633c31,8)
        for(i in 0..3)cyl(0f,.177f+.25f*i,0f,.057f-i*.0052f,.047f,0xf1bd65,7)
        o(.081f,.251f,0f,.057f,.104f,.118f,0x52433b,10)
        o(.129f,.251f,0f,.038f,.089f,.085f,GOLD)
    }.upload()
    private val shaft=Geo().apply{
        cyl(0f,-.026f,0f,.035f,1.027f,0xd8934a,7,.017f)
        for(i in 0..2)cyl(0f,.182f+.37f*i,0f,.036f-i*.004f,.041f,0x724334,7)
        ball(0f,.993f,0f,.032f,0xf0cf75,6)
    }.upload()
    private val thread=Geo().apply{fx=2f;cyl(0f,0f,0f,.0105f,1f,0xffedce,5)}.upload()
    private val bobber=Geo().apply{
        cyl(0f,-.026f,0f,.024f,.39f,0x604135,7)
        o(0f,.123f,0f,.086f,.154f,.086f,RED,9)
        cyl(0f,.106f,0f,.089f,.082f,IVORY,9)
        fx=2f;ball(0f,.339f,0f,.049f,0xff7447)
    }.upload()
    private val ring=Geo().apply{fx=5f;ring(0f,0f,0f,.61f,.031f,0xfcf8df,20);ring(0f,0f,0f,.84f,.018f,0xa2e8ee,20)}.upload()
    private var stage=-1
    private var start=0f
    private fun link(s:Sunlight,mesh:Mesh,x:Float,y:Float,z:Float,x2:Float,y2:Float,z2:Float){
        val a=x2-x;val b=y2-y;val c=z2-z
        val len=sqrt(a*a+b*b+c*c)
        if(len<.001f)return
        M.setIdentityM(m,0);M.translateM(m,0,x,y,z)
        M.rotateM(m,0,atan2(a,c)*180f/PI,0f,1f,0f)
        M.rotateM(m,0,acos((b/len).coerceIn(-1f,1f))*180f/PI,1f,0f,0f)
        M.scaleM(m,0,1f,len,1f);s.draw(mesh,m)
    }
    fun draw(s:Sunlight,pad:Controls,t:Float){
        val current=pad.fishStage
        if(stage!=current){stage=current;start=t}
        if(pad.play!="fish"||stage !in 1..3)return
        val pose=pad.pose;val area=pose.area
        val bx=poolX(area);val bz=poolZ(area);val surface=poolY(area)
        val heading=atan2(bx-pose.x,bz-pose.z)
        val x=pose.x+.298f*cos(heading)+.31f*sin(heading)
        val z=pose.z-.298f*sin(heading)+.31f*cos(heading)
        val y=floorAt(area,pose.x,pose.z)+.38f
        val length=hypot(bx-x,bz-z).coerceAtLeast(.8f)
        val a=(bx-x)/length;val b=(bz-z)/length
        val reach=min(1.91f,length*.83f)
        val weight=if(stage==3).42f*pad.tug else if(stage==2).265f else 0f
        val f=if(stage==1)((t-start)/.408f).coerceIn(0f,1f)else 1f
        val swing=sin(PI*.5f*f)
        val wave=if(stage==1).015f*sin(t*2.19f)else .048f*cos(t*14.6f)
        val mx=x+a*reach*.455f*swing;val mz=z+b*reach*.455f*swing
        val my=y+1.02f+.2f*(1f-swing)+wave
        val ex=x+a*reach*swing;val ez=z+b*reach*swing
        val ey=my+.684f+.37f*(1f-swing)-weight+wave
        link(s,handle,x,y,z,mx,my,mz);link(s,shaft,mx,my,mz,ex,ey,ez)
        val targetY=surface+if(pad.floatUp)-.201f+sin(t*17.6f)*.054f else -.058f+.023f*sin(t*3.81f)
        val px=mix(mx,bx,f);val pz=mix(mz,bz,f)
        val py=mix(ey-.51f,targetY,f)+sin(f*PI)*.573f
        link(s,thread,ex,ey,ez,px,py+.336f,pz)
        M.setIdentityM(m,0);M.translateM(m,0,px,py,pz);s.draw(bobber,m)
        if(pad.floatUp){
            val r=.47f+.48f*((t*2.21f)%1f)
            M.setIdentityM(m,0);M.translateM(m,0,bx,surface+.013f,bz);M.scaleM(m,0,r,1f,r)
            s.blend(true);s.draw(ring,m);s.blend(false)
        }
    }
}
