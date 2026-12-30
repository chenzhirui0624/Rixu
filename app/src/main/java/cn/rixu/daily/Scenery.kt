package cn.rixu.daily

import kotlin.math.*
import kotlin.random.Random
internal const val OAK=0xab6440
internal const val BARK=0x78452f
internal const val WOOD=0xd49156
internal const val WHEAT=0xf2c279
internal const val GRASS=0x92ad6c
internal const val SOIL=0x9a5936
internal const val MOSS=0x668a4d
internal const val IVORY=0xf2e4c5
internal const val AZURE=0x62c2cc
internal const val PURPLE=0x50406a
internal const val STONE=0xb4a08c

internal class GardenArt(val scene:Int,buffers:GeometrySpace=GeometrySpace(48000)):Geo(48000,buffers){
    val r=Random(709+scene*37)
    fun rng(a:Float,b:Float)=a+(b-a)*r.nextFloat()
    fun dice(p:Float)=r.nextFloat()<p
    val night=scene==4||scene==5
    val lawn=when(scene){4->0x5c6c86;5->0x768756;else->GRASS}
    private val blooms=intArrayOf(0xf2d2b1,0xffefcc,0xffc55c,0xe57356,0xffbdb0,0xfffcdd,0xb59ac6)
    private val leaves=intArrayOf(0x849f57,0x718f54,0x608c57,0xa3b960,0x5a8149,0x7d9454)
    private val earth=intArrayOf(0xf1cf99,0xe2bd83,0xf4d6a3,0xe6c38a)
    fun glow(x:Float,y:Float,z:Float,w:Float,c:Int=GLOW){
        fx=2f;ball(x,y,z,w,c,7);fx=0f
    }
    fun lawnGround(detail:Int=220){
        floor(0f,-.05f,0f,96f,96f,if(night)0x58694c else 0x8aaa56)
        val n=25
        for(i in -n..n){
            for(j in -n..n){
                val x=i*1.12f;val z=j*1.12f
                val shade=(sin(x*.96f+sin(z))*.5f+sin(z*.6f+x*.16f)+sin(x*.61f+z*.76f))*.28f
                val c=mixColor(lawn,if(shade>0)0xd7d177 else 0x326751,abs(shade)*.52f+rng(0f,.045f))
                val k=vertex(x,0f,z,0f,1f,0f,c)
                if(i> -n&&j> -n)patch(k-2*n-2,k-2*n-1,k,k-1)
            }
        }
        for(i in 0 until detail){
            val x=rng(-10f,10f);val z=rng(-10f,10f);val rad=rng(.05f,.52f)
            disk(x,.004f,z,rad,rad*.63f,mixColor(lawn,if(i%3==0)0xefed9a else 0x647f3f,rng(.08f,.37f)),7,rng(0f,TAU))
        }
    }
    fun distanceHills(magic:Boolean=false){
        for(i in 0..18){
            val a=i*TAU/19f;val x=cos(a)*24;val z=sin(a)*24
            val tint=if(magic)r.choice(0x393965,0x4d5280,0x647295) else r.choice(0x82aa76,0x629879,0x809f77)
            o(x,-2f,z,rng(4.4f,9f),rng(5.7f,11.8f),6f,tint,9,5,firstBand=2)
        }
    }
    fun Random.choice(vararg colors:Int)=colors[nextInt(colors.size)]
    fun trail(vararg points:Pair<Float,Float>,w:Float=.9f,tint:Int=0xdbb37d,lift:Float=.014f){
        val list=mutableListOf<V>()
        val edge=mixColor(tint,lawn,.43f)
        for(k in 0 until points.lastIndex){
            val (x,z)=points[k];val (a,b)=points[k+1]
            val len=hypot(x-a,z-b);val segments=ceil(len*1.3f).toInt().coerceAtLeast(2)
            for(j in 0 until segments){
                val f=j.toFloat()/segments;val px=mix(x,a,f);val pz=mix(z,b,f)
                list+=V(px,lift,pz)
                disk(px,lift-.004f,pz,w*rng(.92f,1.16f),w*rng(.92f,1.15f),edge,9)
                for(q in 0..2){
                    val side=if(dice(.5f))w else -w
                    val u=px-(z-b)*side/len;val v=pz+(x-a)*side/len
                    val rad=rng(.04f,.25f)
                    disk(u,lift-.003f,v,rad,rad*.73f,if(dice(.5f))tint else edge,7)
                }
                for(q in 0..4){
                    val rad=rng(.02f,.08f)
                    disk(px+rng(-w,w),lift+.008f,pz+rng(-w,w),rad,rad*.68f,earth.random(r),6)
                }
            }
        }
        list+=V(points.last().first,lift,points.last().second)
        ribbon(list,w*.97f,tint)
    }
    fun tuft(x:Float,z:Float,size:Float=1f,y:Float=.01f){
        val prev=fx
        if(y<.07f)fx=7f
        val c=if(dice(.3f))0xc9d663 else leaves.random(r)
        for(k in 0..3){
            val a=rng(0f,TAU)
            val dx=sin(a)*size;val dz=cos(a)*size
            val side=V(dz*.036f,0f,-dx*.036f)
            val base=V(x+.047f*dx,y,z+.047f*dz)
            val top=V(x+dx*.15f,y+min(.36f,rng(.13f,.34f)*size),z+dz*.15f)
            triangle(base-side,base+side,top,c,V(dx*.15f,1f,dz*.15f))
        }
        fx=prev
    }
    fun flower(x:Float,z:Float,y:Float=.025f,s:Float=1f,col:Int=blooms.random(r),full:Boolean=false){
        val prev=fx
        if(y<.07f&&s<=1.65f)fx=7f
        val height=if(y<.07f&&s<=1.65f)min(.301f,.231f*s)else .231f*s
        twig(x,y,z,x,y+height,z,.014f*s,MOSS,4)
        if(full){
            for(i in 0..4){
                val a=i*TAU/5
                o(x+.066f*s*sin(a),y+height,z+.066f*s*cos(a),.047f*s,.042f*s,.074f*s,col,5,3,yaw=a)
            }
        }else disk(x,y+height,z,.095f*s,.095f*s,col,7)
        ball(x,y+height+.024f*s,z,.041f*s,if(full)GOLD else col,5)
        fx=prev
    }
    fun shrub(x:Float,z:Float,s:Float=1f,fruit:Boolean=false){
        val c=leaves.random(r)
        disk(x,.012f,z,.85f*s,.65f*s,mixColor(lawn,0x254a3a,.41f),10)
        for(i in 0..3){
            val a=i*TAU/3.57f
            o(x+.32f*s*sin(a),(.35f+.068f*i)*s,z+.27f*s*cos(a),.5f*s,.44f*s,.49f*s,
                mixColor(c,0xc8d681,rng(0f,.27f)),7,4,low=0x3c6b3b)
        }
        if(fruit)for(i in 0..8){
            val a=i*TAU/9
            ball(x+.71f*s*sin(a),rng(.54f,.79f)*s,z+.62f*s*cos(a),.07f*s,if(i%2==0)0xffae75 else 0xffe6bd,6)
        }
    }
    fun tree(x:Float,z:Float,s:Float=1f,pine:Boolean=false,apple:Boolean=false,far:Boolean=false,blossom:Boolean=false){
        val begin=size
        val wood=if(pine)0x764030 else 0x905235
        val crown=if(blossom)0xf7a595 else if(pine)0x3b8061 else leaves.random(r)
        if(!far)disk(x,.017f,z,s*1.06f,s*.93f,mixColor(lawn,0x305336,.33f),11)
        tube(V(x,-.04f,z),V(x+.064f*s,max(2.93f,2.5f*s),z-.1f*s),.247f*s,.113f*s,wood,8,true,0x593826)
        if(!far){
            for(i in 0..4){
                val a=i*TAU/5
                twig(x,.49f*s,z,x+.405f*s*sin(a),0f,z+.405f*s*cos(a),.116f*s,wood,6,.066f*s)
            }
        }
        if(pine){
            for(i in 0..2){
                val v=i.toFloat()
                val color=mixColor(crown,0xb8ce74,.12f*v)
                val y=if(far)max(2.32f,.94f*s)+v*.92f*s else max(.94f*s,2.32f+.242f*s)+s*v*.813f
                val rad=s*(1.32f-v*.177f)
                tube(V(x,y,z),V(x+.02f*s,y+2.15f*s,z),rad,.04f*s,color,10,true,mixColor(crown,0x194939,.4f))
                if(!far)tube(V(x,y-.242f*s,z),V(x,y+.037f*s,z),rad*.67f,rad,0x356647,10,true)
            }
        }else{
            val n=if(far)3 else 6
            val lift=max(0f,2.32f-s*1.53f)
            for(i in 0 until n){
                val a=i*TAU/n+.3f
                val dx=sin(a);val dz=cos(a)
                val px=x+.88f*dx*s;val pz=z+.88f*dz*s
                val v=rng(2.45f,3.04f)*s+lift
                if(!far)twig(x,1.43f*s,z,px,v,pz,.125f*s,wood,6,.074f*s)
                val c=mixColor(crown,if(blossom)0xffefd9 else 0xcdcc6a,rng(.02f,.32f))
                fx=if(far)0f else 3f
                o(px,v,pz,1.018f*s,.86f*s,1.06f*s,c,if(far)6 else 9,if(far)4 else 5,
                    low=mixColor(crown,if(blossom)0xb15c65 else 0x275c39,.62f))
                fx=0f
                if(apple)for(j in 0..2){
                    val s1=a+rng(-.42f,.42f)
                    val u=px+.906f*s*sin(s1);val k=pz+.906f*s*cos(s1);val ya=v+rng(-.43f,.42f)*s
                    ball(u,ya,k,.137f*s,if(j==2)0xf69638 else 0xe34330,7)
                    if(!far)o(u+.054f*s,ya+.123f*s,k,.04f*s,.102f*s,.046f*s,MOSS,6,roll=-.98f)
                }
            }
            o(x,s*3.61f+lift,z,1.39f*s,1.16f*s,1.33f*s,mixColor(crown,if(blossom)0xffe8cb else 0xe3df75,.37f),if(far)7 else 10,5)
            if(!far){
                for(i in 0..10){
                    val a=i*TAU/11
                    val rad=rng(.9f,1.56f)*s
                    o(x+sin(a)*rad,s*rng(3.07f,3.82f)+lift,z+cos(a)*rad,.43f*s,.4f*s,.44f*s,
                        mixColor(crown,if(blossom)0xffeee8 else 0xd3d374,rng(.14f,.46f)),6,4)
                }
            }
        }
        cover(begin,x,z,1.7f*s,1.7f*s,if(pine)max(5.1f*s,2.32f+4.03f*s)else 4.8f*s,true)
    }
    fun edgeTrees(radius:Float=11.7f,count:Int=22,backOnly:Boolean=false){
        for(i in 0 until count){
            val a=i*TAU/count;val rr=max(radius+rng(-.4f,.8f),10.16f/max(abs(cos(a)),abs(sin(a))))
            val x=cos(a)*rr;val z=sin(a)*rr
            if(backOnly&&z<1.5f)continue
            tree(x,z,rng(.85f,1.55f),i%3==0,far=true,blossom=!night&&i%7==0)
            if(i%2==0)shrub(x*.96f,z*.96f,rng(.8f,1.35f))
        }
    }
    fun fence(x:Float,z:Float,xx:Float,zz:Float,step:Float=1.42f,h:Float=.93f,color:Int=WOOD) {
        val n=(hypot(x-xx,z-zz)/step).roundToInt().coerceAtLeast(1)
        val a=atan2(z-zz,xx-x)
        val length=hypot(x-xx,z-zz)
        for(i in 0..n){
            val u=mix(x,xx,i.toFloat()/n);val v=mix(z,zz,i.toFloat()/n)
            box(u,h*.5f,v,.148f,h,.148f,color,a)
            box(u,h,v,.188f,.102f,.188f,mixColor(color,IVORY,.36f),a)
        }
        for(y in listOf(.33f,.76f)){
            box((x+xx)*.5f,h*y,(z+zz)*.5f,length,.105f,.08f,mixColor(color,BARK,.19f),a)
        }
    }
    fun lantern(x:Float,y:Float,z:Float,s:Float=1f){
        cyl(x,y,z,.175f*s,.063f*s,BARK,8)
        fx=2f;cyl(x,y+.062f*s,z,.115f*s,.306f*s,GLOW,8,.158f*s);fx=0f
        for(i in 0..3){
            val q=i*PI*.5f+.78f
            twig(x+.121f*sin(q)*s,y,z+.121f*cos(q)*s,x+.167f*sin(q)*s,y+.369f*s,z+.167f*cos(q)*s,.014f*s,BARK,5)
        }
        cyl(x,y+.36f*s,z,.206f*s,.146f*s,BARK,8,.072f*s)
        ball(x,y+.544f*s,z,.052f*s,GOLD)
    }
    fun sign(x:Float,z:Float,a:Float=0f){
        box(x,.7f,z,.134f,1.4f,.16f,BARK,a)
        for(i in 0..1)box(x,1.2f-.29f*i,z+.03f,1.02f,.26f,.19f,if(i==0)WOOD else 0xc3864c,a,(i*2-1)*.052f)
        for(i in 0..2)twig(x-.31f,1.24f-.08f*i,z+.14f,x+.258f-.086f*i,1.208f-.08f*i,z+.14f,.015f,BARK)
        ball(x,.83f,z+.14f,.044f,GOLD)
        tuft(x-.1f,z+.22f)
    }
    fun gate(x:Float,z:Float,magic:Boolean=false){
        val hue=if(magic)0x978a97 else OAK
        for(i in -1..1 step 2){
            val u=x+i*1.31f
            for(j in 0..4)box(u,.205f+j*.412f,z,if(j%2==0).39f else .456f,.402f,.553f,mixColor(hue,IVORY,rng(.04f,.3f)))
            box(u,2.013f,z,.567f,.17f,.69f,hue)
            if(!magic)lantern(u,2.12f,z)
            else {
                fx=2f;o(u,2.433f,z,.165f,.34f,.178f,0x8afaea,6,3);fx=0f
            }
            shrub(u+i*.32f,z+.20f,.64f,true)
        }
        if(magic){
            for(i in 0..14){
                val angle=(i+.5f)*PI/15
                val tx=cos(angle)*1.31f;val ty=sin(angle)*1.31f
                box(x+tx,2.07f+ty,z,.395f,.266f,.534f,mixColor(hue,0xffda92,rng(.03f,.25f)),0f,angle)
            }
            fx=2f
            var px=x-1.1f;var py=.05f
            for(i in 0..20){
                val angle=PI-i*PI/20
                val nx=x+cos(angle)*1.1f;val ny=2.04f+sin(angle)*1.1f
                twig(px,py,z,nx,ny,z,.032f,0x94ecff);px=nx;py=ny
            }
            twig(px,py,z,px,.05f,z,.032f,0xbcffdf)
            fx=0f
            disk(x,.041f,z,1.24f,.79f,0x7e737e)
            fx=2f;ring(x,.055f,z,1.05f,.041f,0x98ebfe,32,.62f);fx=0f
        }else{
            box(x,2.17f,z,3.27f,.172f,.33f,BARK)
            box(x,2.314f,z,3.51f,.116f,.442f,WOOD)
            for(i in -5..5){
                val q=r.nextFloat()
                o(x+i*.297f,2.31f+.13f*q,z+.012f,.37f,.2f+.11f*q,.355f,leaves.random(r),7)
                if(i%2==0)flower(x+i*.297f,z+.27f,2.324f,.86f,0xffefb6,true)
            }
        }
    }
}

