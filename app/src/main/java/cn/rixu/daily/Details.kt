package cn.rixu.daily
import kotlin.math.*
import android.opengl.Matrix as M

internal class MovingDetails {
    private val m=FloatArray(16)
    private val steam=Geo().apply{o(0f,0f,0f,.244f,.184f,.231f,0xe5e1d7,8)}.upload()
    private val pollen=Geo().apply{
        val r=kotlin.random.Random(238)
        fx=2f
        repeat(67){
            val x=r.nextFloat()*17-8.5f;val z=r.nextFloat()*17-8.5f
            val y=r.nextFloat()*3f+.25f
            val a=r.nextFloat()*.024f+.011f
            triangle(V(x-a,y,z),V(x+a,y,z),V(x,y+a*1.59f,z),0xffec99,V(0f,1f,0f))
        }
    }.upload()
    private val point=Geo().apply{
        fx=2f;ring(0f,0f,0f,.24f,.027f,0xffebb5);disk(0f,.003f,0f,.069f,.069f,0xffe2a4)
    }.upload()
    private val marker=Geo().apply{
        fx=2f
        cyl(0f,-.067f,0f,0f,.138f,0xffd778,5,.078f)
        cyl(0f,.068f,0f,.078f,.125f,0xfffcd8,5,.0f)
    }.upload()
    private val heart=Geo().apply{
        fx=2f
        ball(-.066f,.053f,0f,.085f,0xff7963);ball(.066f,.053f,0f,.085f,0xff7963)
        triangle(V(-.139f,.018f,0f),V(.139f,.018f,0f),V(0f,-.133f,0f),0xff7963)
    }.upload()
    private val lure=Geo().apply{
        o(0f,.0f,0f,.21f,.21f,.21f,RED,12)
        o(-.074f,.176f,.0f,.14f,.258f,.045f,0xffebb5,11,roll=.76f)
        o(.074f,.146f,.0f,.14f,.258f,.045f,0xf5b953,11,roll=-.72f)
        ball(0f,.125f,.05f,.07f,GOLD)
    }.upload()
    private val wheel=Geo().apply{
        for(i in 0..3){
            val a=PI*i/2+.34f
            box(cos(a)*1.011f,sin(a)*1.011f,0f,2.1f,.12f,.139f,OAK,roll=a)
            box(cos(a)*1.463f,sin(a)*1.463f,-.012f,1.197f,.411f,.071f,0xffe7b5,roll=a)
            for(j in 0..4)box(cos(a)*(.924f+j*.268f),sin(a)*(.924f+j*.268f),.044f,.038f,.434f,.047f,0xd79557,roll=a)
        }
        ball(0f,0f,.087f,.239f,BARK,12);ball(0f,0f,.278f,.106f,GOLD,9)
    }.upload()
    private val potion=Geo().apply{fx=2f;ball(0f,0f,0f,.061f,0x96f5e0,8)}.upload()
    private val cursor=Geo().apply{fx=5f;ring(0f,.015f,0f,.36f,.032f,0xffffcd,20)}.upload()
    private val rod by lazy(LazyThreadSafetyMode.NONE){Rod()}
    private val exitPad=Geo().apply{
        disk(0f,.031f,0f,.648f,.493f,0x987548,21)
        disk(0f,.039f,0f,.593f,.447f,0xdeac71,21)
        for(k in -1..1 step 2)twig(0f,.069f,.173f,k*.274f,.069f,-.086f,.037f,IVORY,6)
    }.upload()
    private val propped by lazy(LazyThreadSafetyMode.NONE){Geo().apply{
        twig(1.321f,.08f,-.91f,1.328f,1.89f,-2.32f,.047f,OAK,7,.02f)
        twig(1.328f,1.89f,-2.32f,1.139f,2.28f,-3.81f,.026f,0xc18549,7,.013f)
        tube(V(1.318f,.576f,-1.295f),V(1.452f,.576f,-1.295f),.115f,.115f,GOLD,10)
    }.upload()}
    private val ripples=Geo().apply{
        fx=5f
        ring(0f,0f,0f,.72f,.019f,0xfff5dd)
        ring(0f,.004f,0f,.48f,.027f,0xb5fafa)
    }.upload()
    private fun at(x:Float,y:Float,z:Float,s:Float=1f){
        M.setIdentityM(m,0);M.translateM(m,0,x,y,z)
        if(s!=1f)M.scaleM(m,0,s,s,s)
    }
    fun background(sun:Sunlight,t:Float,area:Int,pad:Controls,heading:Float){
        when(area){
            0->if(!pad.minimal)for(i in 0..3){
                val a=(t*.24f+i*.25f)%1f
                at(-.071f+.73f*a,5.3f+a*1.73f,-5.64f+sin(a*3.5f)*.41f,.97f*max(0f,sin(a*PI)))
                sun.draw(steam,m)
            }
            2->{
                if(pad.play!="fish")sun.draw(propped)
                sun.blend(true)
                for(i in 0..2){
                    at(if(i==0)0f else if(i==1)2.37f else -3.31f,-.17f,-4.43f-.75f*i,.52f+.48f*sin(t*1.94f+i))
                    sun.draw(ripples,m)
                }
                sun.blend(false)
            }
            7,11->{
                val ice=area==11
                val xx=if(ice)4.84f else 0f
                val zz=if(ice)-1.63f else -6.41f
                val y=if(ice).096f else -.123f
                sun.blend(true)
                at(xx,y,zz,.66f+.36f*sin(t*2f))
                sun.draw(ripples,m)
                sun.blend(false)
            }
            3->{at(0f,3.15f,-6.344f);M.rotateM(m,0,t*29,0f,0f,1f);sun.draw(wheel,m)}
            4->for(i in 0..(if(pad.minimal)2 else 12)){
                val n=(t*.4f+i*.36f)%1f
                at(3.96f+cos(i*4f+t)*.37f,1.18f+n*1.46f,-1.7f+sin(i*2.4f+t)*.37f,(1.1f-n)*1.52f)
                sun.draw(potion,m)
            }
        }
        if(pad.play==""&&!pad.photograph&&pad.conversation<0){
            for(s in sites[area]){
                if(s.target>=0&&s.key.startsWith("to")&&abs(s.x)<.1f){at(s.x,0f,s.z);sun.draw(exitPad,m)}
                val dz=pad.pose.z-s.z;val dx=pad.pose.x-s.x
                val focus=pad.pointer==s.key
                if(!focus&&(dx*dx+dz*dz>43f||s.key.startsWith("plot")||s.key.startsWith("to")&&s.x==0f||s.key.startsWith("stamp")&&area in pad.pet.town.stamps||
                    s.key in collectables&&pad.pet.waitCollect(s.key)>0))continue
                val lift=if(s.key.startsWith("local"))1.28f else if(s.key.startsWith("stamp"))1.01f else when(s.key){"door"->1.19f;"apple"->1.9f;"portal","gate","path"->1.4f;else->.56f}
                at(s.x,s.h+lift+.069f*sin(t*2.95f+s.x),s.z+.125f,if(focus)1.53f else .93f)
                M.rotateM(m,0,t*47f,0f,1f,0f);sun.draw(marker,m)
                if(focus){at(s.x,floorAt(area,s.x,s.z)+.035f,s.z,3.3f);sun.draw(point,m)}
            }
        }
        if(!pad.reduced&&!pad.lean&&pad.mode!=1&&(area<6||area==8||area==10)){
            at(.44f*sin(t*.76f),.23f*sin(t*1.54f),.2f*cos(t*.46f));sun.draw(pollen,m)
        }
    }
    fun foreground(sun:Sunlight,t:Float,area:Int,pad:Controls,x:Float,y:Float,z:Float,heading:Float,gesture:String,remaining:Float,dest:V?){
        if(area==2||area==7||area==11)rod.draw(sun,pad,t)
        if(gesture=="love"||gesture=="food"||gesture=="jump"){
            val lift=2.2f-remaining
            at(x+.185f*sin(lift*4f),y+1.584f+lift*.51f,z,remaining.coerceIn(.01f,1f))
            M.rotateM(m,0,heading*180f/PI,0f,1f,0f)
            sun.draw(heart,m)
        }
        pad.lure?.let{target->
            at(target.x,.43f+.108f*sin(t*4.51f),target.z);M.rotateM(m,0,t*66,0f,1f,0f);sun.draw(lure,m)
            at(target.x,.069f,target.z,1.42f);sun.blend(true);sun.draw(cursor,m);sun.blend(false)
        }
        if(dest!=null){at(dest.x,.119f,dest.z,.95f+.33f*sin(t*8f));sun.draw(point,m)}
    }
}

