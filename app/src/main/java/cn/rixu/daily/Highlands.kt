package cn.rixu.daily

import kotlin.math.*

internal fun GardenArt.meadow(){
    lawnGround(95);distanceHills();edgeTrees(11.6f,17)
    trail(.0f to 8f,-.54f to 3.3f,.24f to .45f,.18f to -4.77f,w=1.04f,tint=0xe5be7f)
    trail(-6.8f to 6.78f,-4.08f to 4.09f,-2.01f to 2.13f,.32f to 1.34f,4.48f to .57f,lift=.018f,w=.63f)
    trail(.51f to -.67f,3.03f to -2.88f,6.79f to -6.19f,lift=.017f,w=.71f)
    // A painted glasshouse with a central aisle and pale wood ribs.
    val hall=size
    val x=.18f
    for(side in -1..1 step 2){
        val a=x+side*2.59f
        box(a,1.42f,-6.93f,.15f,2.84f,3.54f,0xc7e2b5)
        for(i in 0..5){
            val z=-5.13f-.704f*i
            box(a,1.38f,z,.127f,2.77f,.126f,IVORY)
            val peak=V(x,4.51f,z);val edge=V(a,2.71f,z)
            tube(peak,edge,.073f,.073f,0xf8f3cf,6)
            if(i!=5){
                val offset=V(0f,0f,-.704f)
                plane(peak,edge,edge+offset,peak+offset,r.choice(0x88c6bc,0xa8dcc9,0x88bbb1),V(side*.52f,.87f,.11f),0x9bc4b4)
            }
        }
        for(i in 0..2){
            val xx=x+side*(1.12f+i*.583f)
            box(xx,1.571f,-5.214f,.568f,1.946f,.072f,r.choice(0x78bbaf,0x7db0a0,0x76aaa3))
            box(xx+side*.289f,1.63f,-5.086f,.057f,2.23f,.061f,IVORY)
            box(xx,1.634f,-5.034f,.578f,.057f,.056f,IVORY)
            box(xx,.476f,-5.17f,.584f,.943f,.151f,0xb77142)
            for(k in 0..2)flower(xx+rng(-.125f,.14f),-4.84f,.62f,1.8f,full=true)
        }
        box(x+side*1.693f,.632f,-4.882f,1.742f,.264f,.434f,0xe2935b)
    }
    triangle(V(x-2.6f,2.65f,-5.19f),V(x+2.6f,2.65f,-5.19f),V(x,4.491f,-5.19f),0xb8d8ad)
    box(x,2.656f,-5.075f,5.32f,.22f,.27f,IVORY)
    box(x,1.344f,-5.142f,1.74f,2.671f,.13f,0x438571)
    for(i in -3..3)box(x+.211f*i,1.223f,-5.043f,.198f,2.42f,.05f,0x55987d)
    for(side in -1..1 step 2)ball(x+side*.171f,1.15f,-4.952f,.081f,0xffd676)
    cover(hall,x,-6.93f,2.78f,2.2f,4.58f)
    tree(-6.44f,.18f,1.38f,blossom=true);tree(6.59f,3.07f,1.39f);tree(-4.71f,8.37f,.82f,blossom=true)
    for(side in -1..1 step 2){
        fence(side*8.46f,-8.5f,side*8.46f,8.24f)
        for(i in -1..1)shrub(side*9.28f,i*4.25f,1.28f,true)
    }
    // Drifts of wildflowers on either side of the path. A single stem + rosette for distant ones.
    val colors=intArrayOf(0xf5d546,0xfff5d7,0xf6a686,0xc19dd4,0xffbc5a)
    for(i in 0..595){
        val xx=rng(-9.5f,9.5f);val zz=rng(-7.66f,9.28f)
        val band=zz+sin(xx*.8f)*.81f
        if(abs(xx)<1.31f||abs(xx)<3.2f&&zz< -4.3f||abs(zz-1.3f+xx*.31f)<.74f||xx<0&&abs(zz+xx)<.76f)continue
        val c=colors[((band+12f)*.72f).toInt()%colors.size]
        if(i%8==0)tuft(xx,zz,1.46f)else{
            fx=7f
            val h=rng(.115f,.38f)
            triangle(V(xx-.031f,0f,zz),V(xx+.033f,.0f,zz),V(xx+.05f,h,zz),0x568547,V(0f,.71f,.71f))
            disk(xx+.05f,h,zz,.125f,.116f,if(i%7==0)0xfff6ce else c,7,center=0xffc44a)
            fx=0f
        }
    }
    for(i in 0..22)flower(-4.55f+rng(-.54f,.54f),2.43f+rng(-.29f,.38f),s=rng(1.51f,2.42f),col=colors[i%5],full=true)
    for(i in 0..1){
        val a=4.18f+1.06f*i;val z=.32f
        for(k in 0..4)box(a,.242f+k*.241f,z,.854f,.216f,.833f,if(k%2==0)WHEAT else 0xd6984d)
        for(s in -1..1 step 2)box(a+s*.244f,1.421f,z,.656f,.124f,1.051f,0x568878,roll=-.54f*s)
        box(a,.653f,z+.437f,.295f,.088f,.063f,0x58371e)
        box(a,.583f,z+.49f,.627f,.066f,.32f,WOOD)
    }
    table(-5.56f,-3.41f,1.72f,.89f,1.18f)
    for(i in -1..1)potted(-5.56f+i*.48f,.893f,-3.41f,.66f,if(i==0)JADE else OAK)
}
internal fun Geo.crystals(x:Float,y:Float,z:Float,s:Float,c:Int,light:Boolean=false){
    for(i in 0..5){
        val dx=sin(2.4f*i);val dz=cos(2.4f*i)
        val a=V(x+dx*.21f*s,y,z+dz*.21f*s)
        val b=if(i==0)V(x,y+1.36f*s,z) else a+V(dx*.26f,.47f+.12f*(i%4),dz*.27f)*s
        val tint=if(i==0)c else mixColor(c,0xffefd2,.083f*(i%5))
        val tip=b+(b-a)*.374f
        for(j in 0..5){
            fun edge(k:Int)=V(sin(k*PI/3),0f,cos(k*PI/3))*(if(i==0).232f*s else .148f*s)
            val r=edge(j);val t=edge(j+1)
            plane(a+r,a+t,b+t,b+r,if(j%2==0)tint else mixColor(tint,PURPLE,.24f),V(r.x,.13f,r.z).unit(),mixColor(tint,0xffffff,.29f))
            if(light)fx=2f
            triangle(b+r,b+t,tip,mixColor(tint,0xffffff,if(j%2==1).35f else .16f),V(t.x,.3f,t.z).unit())
            fx=0f
        }
    }
}
internal fun Geo.cart(x:Float,z:Float,y:Float=0f){
    for(j in -1..1 step 2)for(k in -1..1 step 2){
        val a=x+.56f*j;val b=z+.43f*k
        o(a,y+.334f,b,.11f,.283f,.29f,0x39343f,8)
        o(a+.11f*j,y+.334f,b,.066f,.141f,.139f,0xce824c,7)
    }
    box(x,y+.623f,z,1.45f,.342f,1.417f,0x533d3a)
    for(j in 0..2)box(x,y+.825f+.19f*j,z,1.6f+j*.108f,.176f,1.443f+j*.071f,if(j%2==0)OAK else WOOD)
    for(k in -1..1 step 2)box(x+k*.612f,y+1.002f,z+.774f,.072f,.615f,.13f,0x534550)
    crystals(x,y+1.257f,z,.58f,0xdaa764)
}
internal fun GardenArt.cavern(){
    floor(0f,-.036f,0f,47f,47f,0x786277)
    for(i in 0..230){
        val x=rng(-10f,10f);val z=rng(-10f,10f)
        disk(x,-.019f,z,rng(.25f,1.36f),rng(.13f,.64f),r.choice(0x836c78,0x8e706d,0x705d70),7)
    }
    for(i in 0..37){
        val a=i*TAU/38
        val x=sin(a)*14.64f;val z=cos(a)*14.64f
        val c=r.choice(0x555072,0x575378,0x485576,0x695071)
        val h=rng(4.44f,10.2f)
        cyl(x,-.44f,z,2.61f,h,c,6,rng(1.35f,2.86f))
        cyl(x,h-.51f,z,2.37f,2.3f,0x403f5f,6,.64f)
        if(i%2==0)crystals(x*.905f,0f,z*.905f,rng(.85f,2.07f),r.choice(0x8475d5,0x52b3c7,0xff964c),true)
    }
    for(side in -1..1 step 2){
        val x=side*1.801f
        box(x,1.89f,-5.684f,.428f,3.78f,.42f,OAK)
        for(k in 0..3)box(x,.26f+k*1.035f,-5.687f,.48f,.138f,.48f,0x555464)
        twig(x,2.45f,-5.674f,x*.52f,3.567f,-5.674f,.168f,WOOD,5)
        lantern(x,2.61f,-5.334f,1.37f)
    }
    box(0f,3.827f,-5.66f,4.637f,.408f,.67f,WOOD)
    box(0f,1.839f,-7.199f,4.643f,3.91f,.451f,0x2a2a49)
    for(j in 0..12){
        val z=-7f+j*.674f
        box(0f,.013f,z,1.836f,.042f,.196f,OAK)
        for(s in -1..1 step 2)box(s*.556f,.044f,z,.076f,.039f,.674f,0xa08973)
    }
    cart(0f,-4.984f,.041f)
    for((x,z) in listOf(-4.68f to 2.55f,-4.57f to -2.31f,5.61f to -.63f,-5f to -6.47f)){
        for(k in 0..8){
            val r=rng(.28f,.58f)
            o(x+.47f*sin(k*2.34f),r*.32f,z+.453f*cos(k*2.34f),r,r,r,if(x<0&&z>0)0xb5683f else 0x685672,7,4)
        }
        crystals(x,.492f,z,if(z>0).551f else 1.04f,if(x<0&&z>0)0xff9d46 else if(z< -1f)0x62c4d9 else 0xc17ace,true)
    }
    table(4.72f,2.25f,2.49f,1.088f,1.27f,OAK)
    box(4.37f,1.279f,2.25f,.71f,.4f,.611f,0x5a5663)
    box(4.37f,1.53f,2.25f,1.13f,.183f,.79f,0x827783)
    twig(4.68f,1.176f,2.62f,5.36f,1.883f,2.35f,.079f,WOOD)
    box(5.35f,1.907f,2.35f,.694f,.328f,.358f,0x8c8a9a,roll=-.719f)
    lantern(3.791f,1.12f,2.074f,1.37f)
}


internal fun Geo.cup(x:Float,y:Float,z:Float,s:Float=1f,c:Int=0x78ab9d){
    cyl(x,y,z,.265f*s,.043f*s,IVORY,12,.318f*s)
    cyl(x,y+.052f*s,z,.134f*s,.23f*s,c,13,.224f*s)
    ring(x,y+.283f*s,z,.218f*s,.021f*s,0xe2bb6d)
    disk(x,y+.267f*s,z,.214f*s,.212f*s,0xba672e)
    o(x-.041f*s,y+.269f*s,z-.064f*s,.045f*s,.008f*s,.088f*s,0xb4ae59,7,3,yaw=.361f)
}
private fun GardenArt.summits(snow:Boolean=false){
    for(i in 0..23){
        val a=i*TAU/24;val x=cos(a)*rng(20f,29f);val z=sin(a)*rng(22f,28f)
        val h=rng(3.11f,10.74f)
        val ink=if(snow)r.choice(0x7792b2,0x91acc2,0x87a7b7)else r.choice(0x7a9c94,0x76a39a,0x587f7d,0x66928a)
        cyl(x,-12f,z,8.37f,12f+h,ink,7,1.62f)
        cyl(x,h-.05f,z,1.634f,1.89f,if(snow)0xfff5df else 0x8aaf86,7,.156f)
        if(!snow)for(j in 0..5){
            val dx=rng(-4.13f,4.38f)
            o(x*.697f+dx,rng(-3.52f,-2.04f),z*.746f+rng(-3.29f,3.78f),rng(2.48f,4.99f),rng(1.17f,2.62f),3.71f,0xffefdd,8,4)
        }
    }
}
private fun GardenArt.maple(x:Float,z:Float,s:Float){
    val begin=size
    cyl(x,0f,z,.215f*s,max(2.6f,2.19f*s),0x70523d,8,.158f*s)
    for(i in 0..12){
        val a=i*2.399f;val f=(i%4)*.295f
        val qx=x+sin(a)*(1f-f)*1.56f*s;val qz=z+cos(a)*(1f-f)*1.53f*s;val h=(2.136f+f*1.94f)*s+max(0f,2.33f-1.51f*s)
        twig(x,max(2.31f,1.53f*s),z,qx,h,qz,.082f*s,0x875235)
        fx=3f;o(qx,h,qz,1.01f*s,.612f*s,1.09f*s,r.choice(0xe38b4c,0xf3b24e,0xd86242,0xd88c34),8,4);fx=0f
    }
    for(i in 0..16)disk(x+rng(-1.64f,1.75f),.044f,z+rng(-1.79f,1.61f),.069f,.113f,r.choice(0xb66130,0xfbc95e),5,rng(-1.4f,1.86f))
    cover(begin,x,z,2.31f*s,2.23f*s,4.3f*s+.7f,true)
}
internal fun GardenArt.teahouse(){
    summits()
    floor(0f,-6f,0f,80f,80f,0xf9ebe1)
    box(.0f,-1.46f,0f,16.93f,2.87f,17.19f,0xa26642)
    for(i in -15..15){
        box(0f,-.072f,i*.554f,16.92f,.144f,.534f,r.choice(0xdca975,0xd39865,0xe6b57b,0xd89d68))
        repeat(3){
            val x=rng(-7f,7f)
            disk(x,.006f,i*.554f+rng(-.14f,.14f),rng(.11f,.5f),.019f,0xb9784c,6)
        }
    }
    for(k in -1..1 step 2){
        fence(-8.38f,k*8.49f,8.38f,k*8.49f,1.29f,.94f,BARK)
        fence(k*8.38f,-8.49f,k*8.38f,8.49f,1.29f,.94f,BARK)
        for(j in -3..3)lantern(k*8.38f,.954f,j*2.58f,.974f)
    }
    val hall=size
    val tea=0x39645a
    box(0f,1.86f,-6.64f,5.96f,3.71f,3.31f,0xffdb9c)
    for(k in -3..3){
        val x=k*.936f
        if(abs(k)>1){
            box(x,1.934f,-4.949f,.936f,2.512f,.09f,0xffcc85)
            for(i in 0..5)box(x,.72f+i*.5f,-4.866f,.94f,.048f,.064f,OAK)
        }else box(x,1.78f,-4.946f,.938f,3.48f,.15f,tea)
        box(x+.44f,1.838f,-4.83f,.093f,3.69f,.114f,BARK)
        for(i in -1..1)box(x+i*.263f,1.964f,-4.814f,.04f,2.514f,.055f,if(abs(k)>1)OAK else 0x65937e)
    }
    box(0f,3.313f,-4.813f,6.95f,.211f,.239f,BARK)
    for(k in -1..1 step 2){
        for(i in 0..25){
            val x=(i-12.5f)*.292f;val lift=(abs(x)*.268f).pow(5)*.39f
            val a=V(x,4.818f+lift*.36f,-6.36f);val b=V(x,3.824f+lift,-6.36f+2.33f*k)
            tube(a,b,.176f,.162f,if(i%2==0)0x406b64 else 0x365a58,7)
        }
        ball(k*3.75f,5.095f,-6.36f,.242f,0xedb158)
    }
    twig(-3.86f,4.966f,-6.36f,3.86f,4.966f,-6.36f,.165f,0x395358,8)
    table(0f,-4.476f,3.65f,1.21f,1.01f,0xba663d)
    for(i in -2..2)cup(.548f*i,1.222f,-4.42f,.94f)
    for(k in -1..1 step 2){
        box(k*2.87f,1.767f,-4.32f,.212f,3.551f,.21f,0x9a442e)
        lantern(k*2.48f,2.26f,-4.099f,1.47f)
    }
    cover(hall,0f,-6.44f,3.99f,2.33f,5.16f)
    // Tea hedges and a low preparation bench.
    for(i in -2..2)shrub(4.48f+.434f*i,-1.38f,.919f)
    table(-4.57f,1.92f,2.44f,1.026f,1.16f)
    cyl(-4.94f,1.016f,1.88f,.512f,.416f,0x495a5c,14,.436f)
    cyl(-4.94f,1.451f,1.88f,.491f,.103f,0xcf8750)
    ball(-4.94f,1.579f,1.88f,.083f,BARK)
    cup(-4.04f,1.04f,2.05f)
    table(4.96f,3.13f,2.34f,.55f,.762f,BARK)
    box(4.96f,.958f,2.812f,2.33f,.405f,.128f,WOOD)
    for(k in -1..1 step 2)box(4.96f+k*1.053f,.75f,2.8f,.126f,.78f,.107f,BARK)
    maple(-6.21f,-.45f,1.19f);maple(6.63f,6.39f,1.26f);maple(-4.25f,7.43f,.93f)
}
internal fun Geo.snowman(x:Float,y:Float,z:Float,s:Float=1f){
    o(x,y+.458f*s,z,.552f*s,.557f*s,.527f*s,0xe8f4fa,11,6)
    cyl(x,y+.842f*s,z,.398f*s,.141f*s,RED)
    ball(x,y+1.238f*s,z,.407f*s,0xfff5db,12)
    for(k in -1..1 step 2){
        ball(x+k*.169f*s,y+1.332f*s,z+.347f*s,.05f*s,BROWN)
        twig(x+k*.412f*s,y+.56f*s,z,x+k*.923f*s,y+.962f*s,z-.169f*s,.037f*s,BARK)
    }
    tube(V(x,y+1.204f*s,z+.345f*s),V(x+.07f*s,y+1.174f*s,z+.772f*s),.097f*s,.013f*s,0xe68633)
    cyl(x,y+1.53f*s,z,.354f*s,.224f*s,0x467792,12,.226f*s)
}
private fun GardenArt.frostTree(x:Float,z:Float,h:Float){
    val begin=size
    cyl(x,0f,z,.196f,max(2.64f,h*.69f),OAK,7)
    for(i in 0..3){
        val r=h*(.324f-i*.042f)
        val y=max(2.32f,h*.241f)+i*h*.158f
        cyl(x,y,z,r,h*.371f,if(i%2==1)0x557d72 else 0x486e6b,9,.087f)
        cyl(x,y+.136f,z,r*.924f,h*.375f,0xecf4f1,9,.017f)
    }
    cover(begin,x,z,.33f*h,.33f*h,max(2.32f,h*.241f)+.91f*h,true)
}
internal fun GardenArt.winter(){
    summits(true)
    floor(0f,-.035f,0f,55f,55f,0xdbe6ef)
    for(i in 0..170){
        val x=rng(-10f,10f);val z=rng(-9f,9f)
        disk(x,-.022f,z,rng(.16f,1.06f),rng(.16f,.74f),r.choice(0xc5d9e6,0xe5edf2,0xeef2e8),9)
    }
    for(k in -1..1 step 2)for(i in -4..4){
        frostTree(k*rng(9.38f,12.12f),i*2.74f,rng(3.6f,6.44f))
        frostTree(i*2.72f,k*rng(9.75f,12.41f),rng(4.8f,7.43f))
        o(k*9.58f,.16f,i*2.11f,1.36f,.73f,1.57f,0xf6f4eb,8,4)
    }
    facade(-5.25f,-4.51f,3.81f,3.26f,0xc47b4c,0xfff9ed)
    for(i in -4..4)box(-5.25f+i*.41f,3.121f,-4.245f,.374f,.15f,.422f,0xfff1df)
    lantern(-4.34f,2.334f,-4.12f,1.17f)
    frostTree(-6.01f,.12f,4.47f);frostTree(6.63f,3f,4.91f);frostTree(5.85f,-5.91f,5.02f);frostTree(-3.48f,5.94f,3.98f)
    disk(2.89f,-.009f,-3.32f,5.64f,3.89f,0xa1ccd7,36,center=0x83c1d5)
    for(i in 0..39){
        val x=rng(-1.12f,6.61f);val z=rng(-5.24f,-1.41f)
        disk(x,.001f,z,rng(.078f,.638f),.018f,0xceebe9,6,rng(-.33f,.34f))
    }
    for(i in 0..3)disk(.38f,.006f+i*.006f,-4.38f,1.47f-i*.39f,1.47f-i*.39f,intArrayOf(0x5a85a4,0xe1f2f6,0xd75a46,0xfcf2db)[i],29)
    for(i in 0..3)ring(4.84f,.055f,-1.63f,1.31f-i*.078f,.087f,if(i==3)0x90c6d1 else 0xeef6fa,22)
    fx=1f;disk(4.84f,.048f,-1.63f,1.06f,1.06f,0x396b82,22,center=0x254c67);fx=0f
    for(i in 0..11){
        val a=i*PI/6
        o(.53f+.76f*sin(a),.179f,1.15f+.76f*cos(a),.253f,.195f,.248f,if(i%2==0)0x79767a else 0x8e817c,7,4)
        if(i%2==0)twig(.53f+.59f*sin(a),.147f,1.15f+.59f*cos(a),.53f,.887f,1.15f,.11f,BARK,7)
    }
    fx=2f;cyl(.53f,.171f,1.15f,.482f,.852f,0xf88d36,7,.016f);fx=0f
    snowman(3.12f,.0f,6.688f,1.33f);snowman(4.224f,.0f,6.865f,.781f)
}

