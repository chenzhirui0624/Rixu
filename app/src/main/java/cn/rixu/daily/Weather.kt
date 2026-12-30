package cn.rixu.daily

import kotlin.math.*
import android.opengl.Matrix as M

/** One small animated batch per location. Static art stays in the terrain VBO. */
internal class Weather(private val area:Int,private val rig:RigParts){
    constructor(area:Int,source:Geo):this(area,RigParts(source))
    private val m=FloatArray(16)
    private val part=rig.part{
        when(area){
            6->{
                fx=1f
                for(k in 0..19){
                    val a=k*2.399f
                    o(.184f*sin(a),.087f*(k%6),.182f*cos(a),.036f,.077f,.035f,0x99e3e7,6,3)
                }
            }
            7->skiff(0f,0f,0f,1.012f,0xef7638)
            8->{
                for(k in -1..1 step 2){
                    o(.082f*k,.039f,0f,.104f,.026f,.119f,0xfba349,8,4,roll=.439f*k)
                    o(.077f*k,.034f,-.121f,.081f,.018f,.078f,0xfadb75,8,4,roll=.384f*k)
                }
                o(0f,.024f,0f,.023f,.027f,.145f,0x584239,6,4)
            }
            9->{
                fx=2f
                for(i in 0..31){
                    val a=i*2.399f
                    val x=5.71f*sin(a);val z=5.34f*cos(a)
                    val y=.28f+i*.07f
                    val c=if(i%2==0)0xffde79 else 0x7ee0ef
                    triangle(V(x-.054f,y,z),V(x+.05f,y,z),V(x,y+.157f,z),c)
                    triangle(V(x-.054f,y,z),V(x+.05f,y,z),V(x,y-.131f,z),c)
                }
            }
            10->{
                for(j in 0..4)o(j*.55f-1.1f,.0f,0f,.059f,.038f,.049f,0xffedcc,7,4)
            }
            11->{
                val random=kotlin.random.Random(96)
                fx=6f
                repeat(245){
                    val x=random.nextFloat()*18-9f;val z=random.nextFloat()*19-10f
                    val y=random.nextInt(12)*.5f
                    val r=random.nextFloat()*.032f+.021f
                    triangle(V(x-r,y,z),V(x+r,y,z),V(x,y+r*2.11f,z),0xfffefa,V(0f,.3f,.91f))
                }
            }
        }
    }
    private val small=rig.part{
        when(area){
            7->{
                o(0f,.117f,0f,.194f,.114f,.16f,0xea5946,8)
                for(s in -1..1 step 2){
                    for(k in 0..2)twig(s*.117f,.09f,k*.105f-.12f,s*.297f,.02f,k*.154f-.148f,.024f,RED,4)
                    o(s*.259f,.198f,.187f,.095f,.106f,.055f,RED,7,4)
                    ball(s*.071f,.231f,.106f,.045f,0x2f292a,6)
                }
            }
            11->{
                fx=2f
                for(i in 0..4)cyl(.174f*sin(i*2.51f),0f,.16f*cos(i*2.51f),.214f,.811f-.104f*i,if(i%2==1)0xfdae45 else 0xffde61,6,.014f)
            }
        }
    }
    private val gulls=if(area==7)Gulls(rig)else null
    private val light=if(area==7)rig.part{
        fx=5f
        tube(V(0f,0f,0f),V(0f,-1.237f,9.12f),.139f,1.08f,0xffdc8d,7,false)
    }else null
    init{rig.detach()}
    fun attach(mesh:Mesh){rig.attach(mesh)}
    private fun at(x:Float,y:Float,z:Float){
        M.setIdentityM(m,0);M.translateM(m,0,x,y,z)
    }
    fun draw(sun:Sunlight,time:Float,pad:Controls){
        if(area!=7&&(pad.reduced||pad.minimal))return
        val t=if(pad.reduced||pad.minimal)0f else time
        when(area){
            6->{at(.26f,1.799f+.174f*sin(t*3.56f),.31f);sun.draw(part,m)}
            7->{
                at(-2.76f,-.203f+.056f*sin(t*2.37f),-2.63f)
                M.rotateM(m,0,3.21f*sin(t*2.07f),0f,0f,1f)
                sun.draw(part,m)
                if(!pad.reduced&&!pad.minimal){
                    if(!pad.lean&&(if(pad.photograph)pad.lensLight else pad.lightMode)!=3)gulls?.draw(sun,t)
                    at(-2.97f+1.16f*sin(t*1.3f),.043f,.42f+.181f*cos(t*3.64f))
                    sun.draw(small,m)
                    if(pad.pet.town.story>=10&&!pad.low&&(if(pad.photograph)pad.lensLight else pad.lightMode)>=2){
                        at(6.1f,6.271f,3.72f)
                        M.rotateM(m,0,183f+47f*sin(t*.644f),0f,1f,0f)
                        sun.blend(true);sun.draw(light!!,m);sun.blend(false)
                    }
                }
            }
            8->for(i in 0 until if(pad.low)3 else 7){
                val a=t*.68f+i*2.374f
                at((1.89f+1.29f*(i%3))*sin(a),.61f+.81f*abs(sin(a*1.68f)),1.31f+3.07f*cos(a))
                M.rotateM(m,0,90+a*180f/PI,0f,1f,0f)
                M.rotateM(m,0,17f*sin(a*4.91f),1f,0f,0f)
                val flap=.71f+.31f*sin(t*18f+i)
                M.scaleM(m,0,flap,2.91f-2*flap,1f);sun.draw(part,m)
            }
            9->{
                at(0f,.319f*sin(t*1.06f),0f);M.rotateM(m,0,t*4.69f,0f,1f,0f);sun.draw(part,m)
            }
            10->for(i in 0..3){
                val f=(t*.73f+i*.25f)%1f
                at(.052f*sin(4.1f*f),1.486f+f*.72f,-4.41f+.073f*sin(6.32f*f))
                M.scaleM(m,0,1f,1f-f,1f-f);sun.draw(part,m)
            }
            11->{
                sun.draw(part)
                at(.53f,.37f,1.15f);M.scaleM(m,0,1f,.97f+.218f*sin(t*12.442f),1f)
                M.rotateM(m,0,t*71f,0f,1f,0f);sun.draw(small,m)
            }
        }
    }
}

