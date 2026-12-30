package cn.rixu.daily

import kotlin.math.*

internal fun GardenArt.cottage(){
    offset(-1.7f,.01f,-4.84f)
    box(0f,.174f,0f,5.87f,.35f,4.52f,0x977764)
    box(0f,1.482f,0f,5.66f,2.71f,4.32f,0xffddaa)
    for(i in -1..1 step 2){
        val d=i.toFloat();val col=if(i==1)0xa14c30 else 0x9d432e
        val z=d*2.17f
        triangle(V(-2.83f,2.81f,z),V(2.83f,2.81f,z),V(0f,4.75f,z),0xf3cd94,V(0f,.0f,d))
        box(0f,2.754f,z,5.97f,.21f,.25f,OAK)
        for(j in -2..2){
            val h=1.86f-abs(j)*.63f
            box(j*.94f,2.79f+h*.5f,z,.115f,h,.16f,BARK)
        }
        box(d*2.73f,1.43f,2.16f,.189f,2.8f,.193f,BARK)
        box(d*2.8f,2.67f,0f,.22f,.17f,4.93f,BARK)
        box(d*1.62f,3.764f,0f,4.08f,.26f,5.28f,col,roll=-d*.611f)
        for(j in 0..7){
            val x=d*(.258f+j*.431f);val y=5.033f-abs(x)*.7f
            box(x,y,0f,.636f,.11f,5.34f,if(i<0)0xc15a38 else 0xd27245,roll=-d*.611f)
            for(k in 0..10){
                val t=if(k%3==1)0xd66d3c else if(k%3==2)0xc45b38 else 0xe98448
                val base=-2.41f+k*.482f
                box(x+.017f*d,y+.076f,base,.607f,.098f,.459f,mixColor(t,0xffb769,rng(0f,.18f)),roll=-d*.611f)
            }
        }
        box(d*1.65f,3.77f,2.688f,4.245f,.271f,.179f,0x97472d,roll=-d*.611f)
        box(d*1.65f,3.884f,2.766f,4.245f,.092f,.098f,0xf1b16a,roll=-d*.611f)
        val u=d*1.73f;val v=2.237f
        box(u,1.517f,v,1.246f,1.407f,.163f,0x744231)
        fx=2f;box(u,1.523f,v+.067f,.987f,1.137f,.106f,0xffda83);fx=0f
        for(side in -1..1 step 2)box(u+.75f*side,1.5f,v,.298f,1.31f,.117f,0x748963)
        for(j in -1..1){
            box(u+j*.499f,1.533f,v+.16f,.057f,1.218f,.098f,0xffebbc)
            box(u,1.523f+j*.564f,v+.16f,1.041f,.058f,.089f,0xffebbc)
        }
        box(u,.879f,v+.192f,1.467f,.202f,.303f,WOOD)
        for(j in -4..4){
            val a=u+j*.143f
            o(a,1.032f,2.59f,.144f,.132f,.143f,r.choice(MOSS,0x678840,0x7b9a40),7)
            flower(a,2.665f,1.01f,rng(.65f,1.05f),r.choice(RED,0xf3a196,IVORY),true)
        }
        for(j in 0..6)box(d*2.867f,.469f+.313f*j,0f,.089f,.03f,4.27f,0xd6a66a)
        box(d*.658f,1.26f,2.27f,.17f,2.26f,.22f,BARK)
    }
    twig(0f,5.07f,-2.77f,0f,5.069f,2.82f,.15f,0xf28347,12)
    box(1.63f,4.169f,-.8f,.654f,1.95f,.747f,0xc47754)
    for(i in 0..4)box(1.63f,4.107f+i*.217f,-.8f,.694f,.035f,.769f,0xdf9b73)
    box(1.63f,5.13f,-.8f,.857f,.256f,.918f,0x834a32)
    box(1.63f,5.27f,-.8f,.598f,.069f,.637f,0x553a32)
    box(0f,1.195f,2.201f,1.29f,2.102f,.133f,BARK)
    for(i in -3..3)box(i*.154f,1.223f,2.323f,.151f,1.981f,.163f,if(i%2==0)0x438576 else 0x598e79)
    tube(V(0f,1.738f,2.388f),V(0f,1.738f,2.452f),.324f,.311f,0xf4bd68,18)
    fx=2f;tube(V(0f,1.738f,2.45f),V(0f,1.738f,2.463f),.242f,.244f,0xffefaf,19);fx=0f
    box(0f,1.732f,2.495f,.042f,.495f,.061f,BARK)
    box(0f,1.732f,2.495f,.508f,.044f,.061f,BARK)
    ball(.394f,.978f,2.47f,.078f,GOLD,10)
    box(0f,2.426f,2.421f,1.962f,.156f,.806f,0xbb5239)
    box(0f,2.348f,2.828f,1.993f,.11f,.123f,WOOD)
    box(0f,.138f,2.5f,1.612f,.245f,.694f,0xac8466)
    box(0f,.069f,2.936f,2.022f,.136f,.48f,0xc49b75)
    lantern(-.819f,1.497f,2.46f,1.01f)
    tube(V(0f,3.595f,2.22f),V(0f,3.595f,2.3f),.463f,.463f,OAK,18)
    fx=2f;tube(V(0f,3.595f,2.3f),V(0f,3.595f,2.34f),.335f,.335f,0xffd57a,19);fx=0f
    box(0f,3.595f,2.361f,.057f,.704f,.069f,CREAM)
    box(0f,3.595f,2.361f,.704f,.057f,.069f,CREAM)
    for(i in 0 until 44){
        val x=rng(-2.96f,2.96f)
        val y=2.76f-rng(.0f,.325f)*(abs(x)*.27f+.25f)
        o(x,y,2.436f,.222f,.19f,.206f,r.choice(0x668640,0x769446,0x95a847),7)
        if(i%3==0)ball(x,y-.152f,2.533f,.105f,0xffc197,6)
    }
    offset()
}
internal fun GardenArt.decks(x:Float,z:Float,w:Float,rows:Int,y:Float=.038f){
    for(i in 0 until rows)box(x,y-.08f,z+i*.428f,w+rng(-.052f,.046f),.16f,.413f,r.choice(0xb36f43,0xc58b53,0xe1a765,0xd59658))
    for(i in 0..1)for(side in -1..1 step 2){
        val a=x+w*(if(w>3.2f).482f else .46f)*side;val b=if(i==0)z else z+.428f*(rows-1)
        cyl(a,-.474f,b,.111f,1.02f,OAK,9)
        cyl(a,.379f,b,.134f,.113f,0xffcb85,10)
        cyl(a,.544f,b,.095f,.015f,0xe4ae62,10)
    }
}
internal fun GardenArt.yard(){
    lawnGround();distanceHills()
    trail(-1.7f to -2.05f,-1.7f to -.74f,-.51f to .25f,.19f to 1.8f,0f to 3.2f,-.26f to 5.09f,.24f to 8.9f,w=.917f)
    trail(-.12f to 1.3f,1.62f to -.32f,4.25f to -2.18f,4.45f to -5.16f,lift=.016f)
    trail(.08f to 2.48f,2.04f to 2.27f,4.76f to 3.15f,5.95f to 3.45f,w=.81f,lift=.018f)
    trail(-.37f to .68f,-3.66f to .872f,-6.49f to -.29f,w=.74f,lift=.021f)
    val building=size
    cottage();cover(building,-1.7f,-4.84f,3.56f,2.54f,5.48f)
    edgeTrees()
    tree(-4.8f,3.52f,1.02f,apple=true)
    tree(-7.4f,-4.7f,1.31f,blossom=true)
    tree(1.21f,-7.6f,1.31f)
    tree(7.8f,-3.15f,1.09f,blossom=true)
    tree(5.73f,7.96f,.77f)
    for((x,z) in listOf(-4.91f to -2.49f,-3.95f to -2.16f,.34f to -2.097f,.94f to -1.962f,
        -4.45f to 4.68f,-5.83f to 4.16f,5.99f to -1.81f,6.52f to -1.62f,4.5f to 5.85f)){
        shrub(x,z,rng(.61f,.78f),true)
    }
    fence(-8.9f,-8.97f,-8.9f,8.86f)
    fence(-8.9f,8.86f,-1.15f,8.86f)
    fence(1.65f,8.86f,8.94f,8.86f)
    fence(8.94f,8.86f,8.94f,-8.94f)
    fence(1.89f,-5.36f,3.2f,-5.36f);fence(5.79f,-5.36f,8.77f,-5.36f)
    gate(4.45f,-5.29f);gate(-6.45f,-.9f,true);gate(.3f,10.32f)
    sign(1.6f,-2.3f)
    for(i in 0..4){
        box(2.09f+i*1.12f,.055f,-7f,.73f,.128f,2.88f,0x936042)
        for(j in 0..4)tuft(2.09f+i*1.12f,-6f-.43f*j,1.45f,.09f)
    }
    for(i in 0..75){
        val a=i*TAU/76f
        val x=7.55f+sin(a)*2.43f;val z=4f+cos(a)*3.16f
        o(x,.015f,z,rng(.166f,.452f),rng(.104f,.345f),rng(.26f,.51f),r.choice(0xbaa888,0x9d9a7a,0xd5bb94),7,4)
        if(i%3==0)tuft(x,z,1.66f)
    }
    fx=1f;disk(7.55f,.035f,4f,2.55f,3.21f,0x61c6b5,47,center=0x349eb4);fx=0f
    decks(5.8f,2.59f,2.97f,5,.12f)
    for(i in 0..6)disk(7.52f+rng(-.9f,.9f),.084f,4.93f+rng(-.76f,.96f),.27f,.177f,MOSS)
    for(i in 0..360){
        val x=rng(-8.65f,8.55f);val z=rng(-8.07f,8.64f)
        if(!walkable(0,x,z)||x in -1.45f..1.43f||x<0f&&z in -1f..1.15f||x>0f&&(abs(z+x*.84f-1.3f)<.97f||abs(z-2.8f)<1f))continue
        if(i%3!=0)tuft(x,z,rng(.6f,1.34f))
        else flower(x,z,s=rng(.78f,1.33f),full=abs(x)<4.8f)
    }
    for(i in 0..27){
        val x=rng(-3.82f,1.66f);val z=rng(-1.68f,3.5f)
        if(abs(x)<1.3f||x in -2.51f..-.9f&&z< -.51f||z in -.3f..1.66f)continue
        flower(x,z,s=rng(.78f,1.25f),full=true)
    }
    // Wound ball of wool in the sun.
    ball(1.8f,.238f,.05f,.228f,RED,12)
    ring(1.8f,.25f,.05f,.235f,.031f,0xffa06a)
    for(i in 0..4)twig(1.6f+i*.19f,.036f,.24f+.105f*sin(i.toFloat()),1.79f+i*.19f,.036f,.24f+.105f*sin(i+1f),.021f,RED)
}

