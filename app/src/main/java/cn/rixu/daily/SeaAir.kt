package cn.rixu.daily

import android.opengl.Matrix as M
import kotlin.math.*

/** The horizon is a small static group. Keep the open channel between the islands. */
internal fun GardenArt.offshore(){
    fun cloud(x:Float,y:Float,z:Float,w:Float){
        val sky=0xfffbeb
        o(x,y,z,2.94f*w,.409f*w,1.1f*w,0xf8f6ed,11,4)
        o(x-.914f*w,y+.341f*w,z-.04f,1.419f*w,.792f*w,1.31f*w,sky,10,5)
        o(x+.26f*w,y+.579f*w,z+.034f,1.121f*w,1.08f*w,1.13f*w,sky,10,5)
        o(x+1.31f*w,y+.357f*w,z+.171f,1.14f*w,.758f*w,.95f*w,sky,10,4)
        o(x+2.52f*w,y+.145f*w,z+.21f,.972f*w,.413f*w,.614f*w,sky,9,4)
    }
    cloud(-8.32f,3.82f,-24.61f,.96f)
    cloud(-1.95f,5.77f,-30.21f,.562f)
    cloud(6.343f,3.41f,-27.6f,1.151f)
    cloud(20.253f,6.847f,-19.79f,1.45f)
    cloud(-19.62f,7.81f,-18.61f,1.376f)
    // A pale outcrop with two pines helps the eye read distance without hiding the open sea.
    for(k in -1..1 step 2){
        val x=if(k==1)8.53f else -10.36f
        val z=if(k==1)-19.1f else -15.3f
        o(x,-.251f,z,3.19f,.568f,2.077f,0xf8d39c,12,5)
        o(x+.577f*k,.256f,z,1.819f,1.49f,1.24f,0x7baf86,9,5)
        o(x-.514f*k,-.076f,z+.1f,1.861f,1.21f,1.61f,0x89c299,10,5)
        for(i in 0..1){
            val a=x+(i*1.141f+.31f)*k
            val y=if(i==0)1.54f else .992f
            cyl(a,y-.68f,z,.081f,1.37f,0x815940,6)
            for(j in 0..2)cyl(a,y+.281f*j,z,.481f-.087f*j,.779f,if(j==0)0x417651 else 0x679e69,8,.035f)
        }
    }
}

/** Three small gulls with individually posed wings, no per-frame meshes. */
internal class Gulls(rig:RigParts){
    private val m=FloatArray(16)
    private val bird=rig.part{
        o(0f,0f,0f,.103f,.103f,.313f,0xfff8de,9,5)
        o(0f,.076f,.203f,.101f,.099f,.126f,0xfff9e5,8,4)
        twig(0f,.066f,.282f,0f,.057f,.408f,.046f,0xe2973f,6,.004f)
        triangle(V(0f,.006f,-.17f),V(-.128f,.051f,-.41f),V(.128f,.051f,-.41f),0xfff8eb,V(0f,1f,0f))
        for(i in -1..1 step 2)ball(i*.081f,.097f,.243f,.019f,0x45352a,5)
    }
    private val wing=rig.part{
        val a=V(.053f,.0f,.148f);val b=V(.062f,.0f,-.151f)
        val c=V(.356f,.177f,.108f);val d=V(.387f,.12f,-.063f)
        val e=V(.66f,.172f,.002f);val f=V(.62f,.131f,-.128f)
        plane(a,b,d,c,0xfffceb,V(0f,1f,0f));plane(c,d,f,e,0xe1e8dd,V(0f,1f,0f))
        triangle(e,f,V(.826f,.089f,-.169f),0x5b6674,V(0f,1f,0f))
    }
    private val basis=FloatArray(16)
    fun draw(s:Sunlight,t:Float){
        for(i in 0..2){
            val phase=t*.267f+.341f*i+.367f
            val flap=.47f+.53f*sin(t*1.19f+i*1.61f)
            val x=sin(phase)*(9.12f-.779f*i)
            val z=-14.69f+3.53f*cos(phase)+i*.231f
            val y=4.311f+.397f*cos(t*1.61f+i)+.246f*i
            M.setIdentityM(basis,0);M.translateM(basis,0,x,y,z)
            M.rotateM(basis,0,atan2(9.12f*cos(phase),-3.53f*sin(phase))*180f/PI,0f,1f,0f)
            M.rotateM(basis,0,17f*sin(phase),0f,0f,1f)
            s.draw(bird,basis)
            for(k in -1..1 step 2){
                System.arraycopy(basis,0,m,0,16)
                M.scaleM(m,0,k.toFloat(),1f,1f)
                M.rotateM(m,0,(31f*sin(t*6.18f+.921f*i)-6)*flap,0f,0f,1f)
                s.draw(wing,m)
            }
        }
    }
}
