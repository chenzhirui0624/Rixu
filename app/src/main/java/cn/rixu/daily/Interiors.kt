package cn.rixu.daily
import kotlin.math.*

internal fun Geo.potted(x:Float,y:Float,z:Float,s:Float,col:Int=0xb9613e){
    cyl(x,y,z,.22f*s,.457f*s,col,12,.336f*s)
    cyl(x,y+.389f*s,z,.37f*s,.115f*s,mixColor(col,IVORY,.165f),12)
    cyl(x,y+.503f*s,z,.301f*s,.014f*s,0x573728)
    for(i in 0..10){
        val a=i*TAU/10.8f
        val radius=.27f*s;val h=s*(.83f+.078f*(i%3))
        o(x+sin(a)*radius,y+h,z+cos(a)*radius,.133f*s,.4f*s,.09f*s,
            if(i%2==0)0x548154 else 0x8caa52,7,4,yaw=a,tilt=.79f)
    }
}
internal fun Geo.table(x:Float,z:Float,w:Float=2.34f,h:Float=1.15f,d:Float=1.24f,col:Int=WOOD){
    for(i in -1..1 step 2)for(j in -1..1 step 2){
        val u=x+w*.399f*i;val v=z+d*.338f*j
        cyl(u,.015f,v,.082f,h-.101f,col,8,.124f)
        cyl(u,.083f,v,.104f,.099f,BARK,8)
    }
    box(x,h-.21f,z,w*.923f,.23f,d*.862f,mixColor(col,BARK,.42f))
    box(x,h-.079f,z,w,.155f,d,col)
}
internal fun Geo.tome(x:Float,y:Float,z:Float,w:Float=.63f,h:Float=.12f,d:Float=.423f,col:Int=JADE,a:Float=0f){
    box(x,y+h*.5f,z,w,h*.84f,d,IVORY,a)
    for(i in 0..1)box(x,y+h*i,z,w+.037f,.024f,d+.03f,col,a)
    box(x-d*.5f*sin(a),y+h*.5f,z-d*.5f*cos(a),w,.105f,.033f,col,a)
}
internal fun GardenArt.books(x:Float,z:Float,y:Float,count:Int,width:Float,dark:Boolean=false){
    val color=if(dark)0x654039 else 0x8d5939
    for(i in 0..count){
        val h=y+i*.73f
        box(x,h,z,width,.121f,.746f,color)
        if(i==count)break
        var left=-width*.44f
        while(left<width*.41f){
            val w=rng(.085f,.23f)
            val len=rng(.42f,.573f)
            val col=r.choice(0x346559,0x955438,0x947944,0xc7754e,0x60536b,0x536078,0xb49b5c)
            box(x+left,h+len*.5f+.06f,z+.056f,w,len,.441f,col)
            box(x+left,h+len+.009f,z+.288f,w*.77f,.023f,.018f,0xe6b565)
            box(x+left,h+.154f,z+.288f,w*.71f,.026f,.018f,0xf1cea0)
            left+=w+.033f
        }
    }
    for(i in -1..1 step 2)box(x+(width*.5f-.063f)*i,y+count*.365f,z,.129f,count*.73f,.757f,OAK)
    box(x,y+count*.365f,z-.345f,width,count*.73f,.093f,BARK)
}
internal fun Geo.candle(x:Float,y:Float,z:Float,s:Float=1f){
    cyl(x,y,z,.076f*s,.43f*s,IVORY,9)
    cyl(x,y+.422f*s,z,.038f*s,.05f*s,OAK,6)
    fx=2f
    o(x,y+.559f*s,z,.066f*s,.13f*s,.066f*s,0xffba43,9)
    o(x,y+.538f*s,z+.034f*s,.05f*s,.084f*s,.051f*s,0xfffbb8,9)
    fx=0f
}
internal fun Geo.bottle(x:Float,y:Float,z:Float,s:Float,hue:Int){
    o(x,y+.19f*s,z,.17f*s,.191f*s,.165f*s,hue,11)
    cyl(x,y+.315f*s,z,.075f*s,.178f*s,hue,10)
    cyl(x,y+.473f*s,z,.099f*s,.053f*s,0xd4be89,10)
    cyl(x,y+.523f*s,z,.069f*s,.076f*s,0xa86339,9)
    fx=2f;o(x-.059f*s,y+.228f*s,z+.146f*s,.024f*s,.055f*s,.023f*s,0xffefbb,7);fx=0f
}
internal fun GardenArt.room(){
    distanceHills();edgeTrees()
    box(0f,-.34f,0f,10.68f,.61f,9.8f,BARK)
    for(j in -8..8){
        val z=j*.56f
        val tone=r.choice(0xd4915b,0xd6945c,0xe4ad75,0xe1a16b,0xcd8c52)
        box(0f,-.037f,z,10.32f,.107f,.556f,tone)
        for(k in 0..6){
            val x=rng(-5f,5f);val zz=z+rng(-.235f,.216f)
            disk(x,.021f,zz,rng(.16f,.8f),rng(.003f,.021f),mixColor(tone,0x895033,.33f),6)
        }
        box(if(j%2==1)-2.15f else 2.15f,.021f,z,.016f,.004f,.55f,BARK)
    }
    // A cutaway dollhouse. The window is open to the three-dimensional garden beyond.
    val back=size
    box(0f,.67f,-4.38f,10.21f,1.4f,.255f,0xe6bd8a)
    box(0f,4.71f,-4.38f,10.22f,.92f,.261f,0xf4cf9c)
    for(k in -1..1 step 2){
        val side=k.toFloat()
        box(side*3.469f,2.26f,-4.38f,3.183f,4.67f,.272f,0xf6d39f)
        box(side*1.94f,2.87f,-4.21f,.227f,3.49f,.265f,OAK)
        box(side*4.747f,2.558f,-4.147f,.34f,5.125f,.34f,BARK)
    }
    box(0f,1.33f,-4.06f,4.467f,.191f,.55f,WOOD)
    box(0f,4.326f,-4.13f,4.192f,.201f,.385f,BARK)
    for(i in -1..1)box(1.034f*i,2.862f,-4.352f,.085f,3.126f,.128f,WOOD)
    box(0f,2.99f,-4.352f,3.816f,.092f,.133f,WOOD)
    // Billowed cream linen pulled to the edges with narrow ribbon ties.
    for(k in -1..1 step 2){
        val s=k.toFloat()
        for(i in 0..4){
            val u=1.236f+i*.213f
            val top=V(s*u,4.365f,-3.96f-.066f*(i%2))
            val mid=V(s*(1.8f+i*.068f),2.24f,-3.91f)
            val low=V(s*(1.45f+i*.139f),1.057f-i*.026f,-3.836f)
            val col=if(i%2==0)0xffebc2 else 0xe4bc92
            tube(mid,top,.077f,.158f,col,8)
            tube(low,mid,.116f,.071f,col,9)
        }
        o(s*1.93f,2.235f,-3.907f,.277f,.083f,.145f,0xc77c50,10)
    }
    box(0f,2.29f,-4.66f,4.046f,4.13f,.047f,0xf6d795)
    cover(back,0f,-4.22f,5.2f,.54f,5.19f)
    for(k in -1..1 step 2){
        val side=k.toFloat()
        val wall=size
        box(side*4.97f,1.73f,-.74f,.229f,3.522f,7.52f,0xf1c78e)
        box(side*4.86f,3.49f,-.74f,.3f,.199f,7.53f,BARK)
        for(j in 0..14){
            box(side*4.827f,.565f,-4.1f+j*.49f,.194f,1.106f,.473f,if(j%2==0)0xa86a42 else 0xb9794b)
        }
        box(side*4.738f,1.12f,-.74f,.179f,.148f,7.52f,BARK)
        cover(wall,side*4.91f,-.74f,.29f,3.82f,3.67f)
    }
    for(i in -3..3){
        tree(i*2.02f,-8.09f,rng(.84f,1.61f),blossom=i== -1||i==3)
        shrub(i*1.34f,-5.95f,1.87f)
    }
    for(i in -10..10){
        val x=i*.53f
        o(x,2.024f+sin(i*1.6f)*.45f,-4.554f,.512f,.585f,.11f,r.choice(0x9fbf6d,0xb9cf6e,0x829d4b),8,4)
    }
    // Slanted sun patches on the timber, with narrow shadows between window panes.
    for(i in 0..2)for(j in 0..2){
        val x=-1.7f+i*1.15f+j*.22f;val z=-3.532f+j*.546f
        plane(V(x,.027f,z),V(x+.185f,.027f,z+.482f),V(x+1.185f,.027f,z+.482f),V(x+1.01f,.027f,z),0xf8ce87,V(0f,1f,0f))
    }
    potted(.058f,1.43f,-3.942f,.69f,0x93734a)
    // A patterned hand-woven oval rug, hemmed with alternating yarn.
    disk(0f,.031f,.34f,2.862f,2.376f,0x9f5938,58)
    disk(0f,.04f,.34f,2.77f,2.29f,0xe7bf82,58)
    ring(0f,.048f,.34f,2.58f,.062f,0xb26745,56,.825f)
    ring(0f,.049f,.34f,2.39f,.044f,0xb26945,56,.825f)
    ring(0f,.049f,.34f,1.11f,.035f,0xd39e72,40,.825f)
    for(i in 0..39){
        val a=i*TAU/40
        disk(2.458f*sin(a),.051f,.34f+2.037f*cos(a),.036f,.052f,0x995337,5,a)
    }
    for(i in 0..7){
        val a=i*TAU/8
        disk(.552f*sin(a),.052f,.34f+.49f*cos(a),.139f,.437f,0xc48a62,9,a)
    }
    disk(0f,.053f,.34f,.245f,.224f,0xf2d396,18)
    table(-2.018f,-3.17f,2.52f,1.15f,1.21f,OAK)
    tome(-2.04f,1.169f,-2.977f,.85f,.078f,.63f,0x6d865b,.134f)
    tome(-2.62f,1.169f,-3.372f,.66f,.118f,.486f,0xab533b,-.178f)
    cyl(-1.182f,1.145f,-3.433f,.264f,.064f,BARK)
    cyl(-1.182f,1.187f,-3.433f,.044f,.526f,GOLD)
    fx=2f;cyl(-1.182f,1.622f,-3.433f,.348f,.374f,0xffde99,12,.205f);fx=0f
    cyl(-1.182f,1.99f,-3.433f,.199f,.04f,OAK)
    books(3.36f,-3.689f,.159f,4,2.331f)
    potted(3.68f,3.16f,-3.74f,.82f)
    candle(2.64f,3.15f,-3.53f,1.37f)
    // Armchair and a low willow sleeping basket.
    val green=0x89905a
    box(-3.778f,.359f,-1.481f,1.71f,.552f,1.65f,0x6f7449)
    o(-3.782f,.681f,-1.473f,.941f,.281f,.852f,green,14)
    o(-4.394f,1.02f,-1.453f,.272f,.879f,.927f,green,14)
    for(k in -1..1 step 2)o(-3.784f,.827f,-1.481f+.704f*k,.862f,.395f,.213f,green,12)
    o(-4.028f,1.218f,-1.391f,.252f,.54f,.47f,0xe4b477,13,roll=.236f)
    cyl(-3.452f,.05f,.28f,.826f,.34f,0xc28a51,22,.945f)
    for(i in 0..3)cyl(-3.452f,.09f+.097f*i,.28f,.851f+.032f*i,.037f,0xa5663e,24)
    o(-3.452f,.431f,.28f,.827f,.178f,.802f,IVORY,22)
    potted(-4.21f,.03f,2.371f,1.79f,0xb45c3b)
    box(4.419f,.76f,1.385f,.836f,1.489f,1.887f,WOOD)
    box(4.41f,1.518f,1.385f,.963f,.111f,2.043f,BARK)
    bottle(4.256f,1.573f,1.919f,1.12f,0x56897c)
    bottle(4.519f,1.573f,1.332f,1.28f,0xb47652)
    disk(3.242f,.033f,1.459f,.702f,.552f,0xbb874d)
    cyl(3.217f,.036f,1.445f,.299f,.272f,0xca604d,18,.384f)
    cyl(3.217f,.31f,1.445f,.343f,.041f,IVORY,18)
    for(i in 0..12)ball(3.217f+rng(-.203f,.22f),.345f,1.445f+rng(-.19f,.212f),.054f,0x954d34,6)
    box(0f,.042f,3.96f,1.97f,.065f,.86f,0x7b8858)
    for(i in -1..1 step 2)twig(0f,.083f,4.19f,.327f*i,.081f,3.85f,.032f,WHEAT)
}
internal fun Geo.furniture(key:String){
    when(key){
        "格子靠垫"->{
            o(2.52f,.198f,-1.46f,.715f,.227f,.654f,0xc15f46,16)
            for(i in -2..2){
                val h=.418f-i*i*.021f
                twig(2.045f,h-.04f,-1.46f+i*.207f,2.52f,h+.006f,-1.46f+i*.207f,.023f,WHEAT)
                twig(2.52f,h+.006f,-1.46f+i*.207f,2.994f,h-.041f,-1.46f+i*.207f,.023f,WHEAT)
                twig(2.52f+i*.207f,h-.021f,-1.78f,2.52f+i*.207f,h+.012f,-1.46f,.02f,WHEAT)
                twig(2.52f+i*.207f,h+.012f,-1.46f,2.52f+i*.207f,h-.021f,-1.14f,.02f,WHEAT)
            }
        }
        "花窗台灯"->{
            cyl(4.06f,.0f,-1.713f,.379f,.104f,OAK)
            cyl(4.06f,.1f,-1.713f,.057f,2.14f,BARK)
            fx=2f;cyl(4.06f,1.826f,-1.713f,.53f,.635f,0xffca74,12,.31f);fx=0f
            for(i in 0..11){
                val a=i*TAU/12
                twig(4.06f+.53f*sin(a),1.829f,-1.713f+.53f*cos(a),4.06f+.31f*sin(a),2.466f,-1.713f+.31f*cos(a),.017f,OAK)
            }
        }
        "小鱼缸"->{
            table(-3.358f,3.02f,1.78f,.83f,.912f,OAK)
            box(-3.358f,1.287f,3.02f,1.52f,.844f,.72f,0x4faaa1)
            for(i in 0..1)box(-3.358f,.856f+i*.881f,3.02f,1.6f,.081f,.79f,BARK)
            for(i in 0..2){
                val x=-3.837f+i*.461f;val y=1.157f+(i%2)*.296f
                o(x,y,3.381f,.166f,.099f,.036f,0xff9854,9)
                triangle(V(x-.111f,y,3.411f),V(x-.208f,y+.092f,3.408f),V(x-.202f,y-.092f,3.414f),0xdd7046)
                ball(x+.075f,y+.01f,3.426f,.024f,BROWN,6)
            }
        }
        "落地绿植"->potted(3.952f,.035f,3.121f,1.74f,JADE)
        "木格花架"->{
            table(3.755f,-.35f,1.35f,.85f,.612f,BARK)
            potted(3.49f,.85f,-.35f,.87f,0xe2854c);potted(4.056f,.85f,-.35f,.558f,0x679a82)
        }
        "云朵毯"->for(i in 0..7)o(-.84f+.29f*i,.062f,-1.429f+.159f*sin(i*2.34f),.489f,.081f,.533f,IVORY,9)
        "流萤灯"->for(i in -1..1){
            val x=i*.77f
            twig(x,4.52f,-3.671f,x,3.38f+(i%2)*.286f,-3.671f,.017f,OAK)
            fx=2f;ball(x,3.275f+(i%2)*.286f,-3.671f,.155f,0xffdf6d);fx=0f
        }
        "星轨吊灯"->{
            twig(0f,5.53f,-.9f,0f,3.988f,-.9f,.037f,GOLD)
            cyl(0f,3.92f,-.9f,.223f,.097f,OAK)
            for(i in 0..7){
                val dx=cos(i*PI/4);val dz=sin(i*PI/4)
                twig(0f,3.941f,-.9f,dx,3.745f,dz-.9f,.032f,GOLD)
                candle(dx,3.745f,dz-.9f,.71f)
            }
        }
    }
}

