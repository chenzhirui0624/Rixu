package cn.rixu.daily
import kotlin.math.*

internal fun GardenArt.lake(){
    distanceHills()
    floor(0f,-.927f,0f,52f,52f,0x5d8673)
    fx=1f;floor(0f,-.229f,-9.12f,53f,22.6f,0x449898);fx=0f
    // A shallow sandy rim blends into deeper water.
    val n=31
    fx=1f
    val colors=intArrayOf(0x8fd0ac,0x68c5bc,0x51b3bc,0x409dac,0x3586a3,0x347f99,0x4a92a4,0x5ec5b4)
    for(i in 0..7)for(j in 0 until n){
        val a=vertex((j-15)*.77f,-.211f,1.87f-i*1.86f,0f,1f,0f,mixColor(colors[i],0x7ed4ce,rng(0f,.191f)))
        if(i>0&&j>0)patch(a-n-1,a-n,a,a-1)
    }
    fx=0f
    box(0f,-.468f,11.1f,38f,.923f,20.72f,lawn)
    box(0f,-.416f,-17.15f,38f,.947f,12.11f,lawn)
    decks(0f,-2.54f,2.786f,11,.082f)
    for(j in 0..10){
        for(k in -1..1 step 2)cyl(1.036f*k,.083f,-2.54f+.428f*j,.025f,.006f,BARK,6)
    }
    trail(0f to 2.07f,.16f to 4.55f,-.15f to 8.66f)
    for(i in 0..31){
        val a=rng(-12f,12f);val y=rng(-.349f,.52f)
        val zz=if(i%3==0)-11.515f else .665f
        if(abs(a)<1.83f&&zz>0)continue
        o(a,-.08f,zz+y,rng(.48f,1.14f),rng(.312f,.629f),.85f,r.choice(0xd2b783,0xb6a588,0x88946a),8,5)
        if(i%3==1)shrub(a,zz+.206f,rng(.76f,1.07f))
    }
    for(side in -1..1 step 2)for(i in 0..11){
        val xx=side*rng(2.55f,8.8f);val z=rng(.051f,1.336f)
        for(k in 0..2){
            val x=xx+rng(-.31f,.29f);val y=rng(.5f,1.35f)
            twig(x,-.22f,z,x+.162f,y,z,.023f,MOSS)
            if(k==2)o(x+.163f,y,z,.065f,.238f,.066f,0x975033,7,4,roll=-.221f)
        }
    }
    for(j in 0..11){
        tree(-12f+j*2.04f,-12f-rng(.1f,3f),rng(1.01f,1.63f),j%2==1,far=true,blossom=j==7)
        tree((if(j%2==0)-1 else 1)*10.5f,rng(-.2f,8f),rng(.91f,1.34f),j%3==0,far=true)
    }
    for(j in 0..5)tree(j*4.47f-11.91f,10.24f,1.34f,j%2==1,far=true)
    tree(-5.25f,3.75f,1.3f,blossom=true)
    for(j in 0..68){
        val x=rng(-8.7f,8.43f);val z=rng(-10.66f,-.35f)
        if(abs(x)<2.1f)continue
        val radius=rng(.17f,.55f)
        disk(x,-.162f,z,radius,radius*.83f,r.choice(0x7ba969,0x609260,0x6da872),11,rng(0f,PI))
        if(j%4==0){
            for(i in 0..7){
                val a=i*TAU/8
                o(x+.103f*sin(a),-.069f,z+.103f*cos(a),.068f,.071f,.165f,0xf4bbb1,7,4,yaw=a,tilt=-.33f)
            }
            glow(x,.03f,z,.09f,0xffd573)
        }
    }
    for(i in 0..32){
        val x=rng(-10f,10f);val z=rng(-10.4f,-2f)
        if(i%2==1)ring(x,-.151f,z,rng(.26f,.6f),.019f,0x94cbc8,17,.48f)
        else disk(x,-.151f,z,rng(.087f,.37f),.026f,0xa3dbcf,8)
    }
    // A small wooden skiff and oars drawn up on the shore.
    for(k in 0..4){
        val col=if(k%2==0)OAK else WOOD
        o(3.9f,.18f+k*.069f,1.95f,1.19f+k*.074f,.125f,.361f+.049f*k,col,16)
    }
    o(3.9f,.562f,1.95f,1.31f,.045f,.44f,BARK,16)
    for(i in -1..1)box(3.89f+i*.71f,.613f,1.95f,.246f,.071f,.996f,WOOD)
    twig(3.046f,.646f,1.521f,4.65f,.705f,2.554f,.043f,WHEAT)
    o(4.65f,.699f,2.554f,.262f,.044f,.114f,WHEAT,9,yaw=-.566f)
    cyl(-2.12f,.01f,2.106f,.349f,.544f,0x766349,14,.406f)
    cyl(-2.12f,.544f,2.106f,.423f,.085f,0xc59564,14)
    cyl(-2.12f,.628f,2.106f,.367f,.014f,AZURE,14)
    sign(.74f,7.9f)
    for(j in 0..160){
        val x=rng(-8.52f,8.69f);val z=rng(2.52f,8.396f)
        if(abs(x)>1.22f)if(j%4==0)flower(x,z,s=rng(.7f,1.31f),full=true)else tuft(x,z,rng(.6f,1.4f))
    }
}
internal fun GardenArt.farm(){
    lawnGround(150);distanceHills();edgeTrees()
    trail(.0f to 9.47f,.0f to .34f,.0f to -7.57f,w=.652f)
    for(i in 0..2)trail(-4.75f to (plotZ(i*2)-2.03f),4.35f to (plotZ(i*2)-2.03f),w=.524f,lift=.015f+i*.002f)
    for(i in 0..5){
        val x=plotX(i);val z=plotZ(i)
        box(x,.097f,z,1.931f,.192f,1.979f,0x885439)
        for(j in -2..2){
            o(x+j*.363f,.192f,z,.216f,.136f,.96f,if(j%2==0)0xa36946 else 0xb37349,9,5)
        }
        for(side in -1..1 step 2){
            box(x+side*.953f,.14f,z,.092f,.274f,2.07f,WOOD)
            box(x,.14f,z+side*.997f,1.96f,.274f,.089f,WOOD)
        }
        for(k in 0..9){
            val a=rng(-.87f,.81f);val v=rng(-.81f,.75f)
            o(x+a,.296f,z+v,.043f,.032f,.061f,r.choice(0xd7986b,0x784832),6,3)
        }
        box(x+.728f,.394f,z+.79f,.069f,.616f,.073f,OAK)
        box(x+.728f,.685f,z+.79f,.359f,.243f,.088f,IVORY)
        for(k in 0..i)ball(x+.613f+k%3*.11f,.641f+(k/3)*.09f,z+.843f,.032f,OAK,6)
    }
    for(side in -1..1 step 2){
        val x=side.toFloat()
        fence(x*7.62f,-8f,x*7.62f,8.59f)
        fence(x*7.62f,8.59f,x*1.427f,8.59f)
        fence(2.18f*x,-7.674f,7.62f*x,-7.674f)
        for(i in 0..5){
            shrub(x*rng(8.14f,8.74f),i*2.1f-7.6f,rng(.682f,1.09f),i%2==0)
        }
    }
    gate(0f,11.7f);sign(-1.26f,8.39f)
    // Windmill, tapered structure. The rotor is a separate mesh.
    cyl(0f,0f,-8.412f,1.954f,4.408f,0xf4d29b,16,1.363f)
    for(k in 0..5)cyl(0f,k*.724f,-8.412f,1.992f-k*.097f,.073f,OAK,16)
    cyl(0f,4.29f,-8.412f,1.7f,1.618f,0xb44f35,16,.32f)
    cyl(0f,5.85f,-8.412f,.341f,.39f,OAK,9,.112f)
    ball(0f,6.321f,-8.412f,.15f,GOLD)
    box(0f,.998f,-6.614f,1.198f,2.044f,.32f,0x467568)
    box(0f,1.822f,-6.455f,1.35f,.153f,.274f,BARK)
    for(i in -2..2)box(i*.222f,.846f,-6.426f,.195f,1.609f,.039f,0x5c8264)
    ball(.421f,.935f,-6.386f,.077f,GOLD)
    // Keep a warm patch of trampled earth beneath the cutaway.
    disk(5.7f,.021f,1.82f,1.75f,1.06f,0xb9ae6d,20,center=0xd7b46d)
    val counter=size
    table(5.7f,1.8f,2.559f,1.12f,1.276f)
    for(j in -1..1 step 2)box(5.7f+j*1.054f,1.373f,1.483f,.126f,2.747f,.147f,BARK)
    for(k in -4..4){
        val x=5.7f+.329f*k
        val col=if(k%2==0)0xd96744 else 0xffdfa1
        box(x,2.698f,1.813f,.336f,.119f,1.764f,col)
        o(x,2.617f,2.66f,.172f,.184f,.079f,col,8)
    }
    for(k in 0..3)for(j in 0..2){
        val x=4.836f+k*.539f
        ball(x,1.283f,1.462f+j*.33f,.168f,if(k%2==0)0xd74a32 else 0xebb33e)
        ball(x+.07f,1.378f,1.583f+j*.33f,.082f,MOSS)
    }
    cover(counter,5.7f,1.81f,1.5f,.95f,2.81f)
    for(i in 0..176){
        val x=rng(3.5f,7.52f)*(if(i%2==0)1 else -1);val z=rng(-6.783f,7.884f)
        if(i%3==0)flower(x,z,s=rng(1f,1.63f),full=i%6==0)else tuft(x,z,rng(.82f,1.83f))
    }
    for(i in 0..2){
        val x=-6.07f;val z=3.61f+i*.78f
        cyl(x,.01f,z,.351f,.925f,OAK,11)
        for(k in 0..2)cyl(x,.161f+.318f*k,z,.36f,.054f,BARK,11)
        cyl(x,.942f,z,.283f,.024f,0x7cc5b3)
    }
}
internal fun GardenArt.forest(){
    lawnGround(320);distanceHills(true)
    trail(0f to 9f,-.62f to 4.3f,-.127f to 2.9f,.071f to 1f,-.74f to -2.62f,.46f to -6.89f,w=.855f,tint=0xb79069)
    trail(-.078f to 2.71f,-2.338f to 3.02f,-4.15f to 2.63f,w=.49f,tint=0xa68767)
    trail(.02f to .112f,2.28f to -.087f,4.12f to -3.579f,w=.573f,tint=0xb98e68)
    for(side in -1..1 step 2)for(i in 0..10){
        tree(side*rng(9.38f,10.85f),i*1.92f-9.134f,rng(1.17f,1.735f),i%3!=0,far=true)
        shrub(side*rng(8.91f,9.62f),i*1.964f-9.63f,rng(.923f,1.74f))
    }
    for(i in -4..4){
        tree(i*2.203f,-10.543f,rng(1.74f,2.26f),true,far=true)
        tree(i*2.473f,17.002f,rng(1.21f,2.13f),i%2==0,far=true)
    }
    obstacles[5].take(5).forEachIndexed{i,key->
        tree(key.x,key.z,rng(1.25f,1.72f),i==1||i==2)
        shrub(key.x+.158f,key.z-.137f,.49f,true)
    }
    for(i in 0..395){
        val x=rng(-7f,7f);val z=rng(-8f,8f)
        if(abs(x)>.86f)tuft(x,z,rng(.518f,1.756f))
        if(i%7==0)flower(x,z,s=rng(.85f,1.55f),col=0xada6d5)
    }
    gate(.4f,-7.54f,true);sign(1.5f,8.263f)
    for(i in 0..11){
        val z=-5.692f+i*1.007f
        val x=if(i%2==1)1.64f else -1.92f
        o(x,.171f,z,.34f,.319f,.287f,0x777667,8)
        if(i%3==2)lantern(x,.357f,z,1.361f)
    }
    for(j in 0..2){
        val x=2.719f+.436f*j
        tube(V(x,.3f,1.63f),V(x+.341f,.33f,2.976f),.233f,.235f,BARK,8)
        tube(V(x+.34f,.33f,2.979f),V(x+.352f,.33f,2.998f),.185f,.185f,WHEAT,8)
    }
}

