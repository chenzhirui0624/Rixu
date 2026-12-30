package cn.rixu.daily
import kotlin.math.*
internal fun GardenArt.observatory(){
    val brass=0xc29452
    val slate=0x514e65
    val ivory=0xa39386
    val midnight=0x242e54
    // An open loggia looking across a valley at a copper observatory.
    for(i in 0..17){
        val a=i*TAU/18
        val x=21f*sin(a);val z=21f*cos(a)
        o(x,-7.1f,z,6.2f,rng(3f,7f),5.44f,r.choice(0x363855,0x282d4c,0x243761),9,5)
    }
    box(0f,-.847f,.81f,13.33f,1.596f,13.446f,slate)
    for(i in -6..6)for(j in -5..7){
        val hue=r.choice(0x856c66,0x766262,0x866d67,0x7a676a,0x796265)
        box(i*.999f,-.036f,j*.998f,.984f,.091f,.984f,hue)
        if(i%3==0&&j%3==0)box(i*.999f+.486f,.021f,j*.998f+.488f,.19f,.018f,.19f,brass,PI/4)
    }
    for(i in -2..2){
        val x=i*2.718f
        box(x,.48f,-5.452f,2.782f,.973f,.52f,slate)
        box(x,.968f,-5.432f,2.751f,.136f,.712f,ivory)
        for(j in -2..2)cyl(x+.484f*j,.055f,-5.122f,.094f,.841f,ivory,7,.062f)
    }
    for(k in -1..1 step 2){
        val x=6.067f*k
        for(i in 0..9){
            val z=-4.834f+i*1.262f
            cyl(x,.04f,z,.167f,1.146f,slate,8,.175f)
            box(x,1.13f,z,.469f,.151f,1.282f,ivory)
            if(i%2==0)lantern(x,1.196f,z,1.153f)
        }
        books(k*4.435f,-4.959f,.131f,5,2.634f,true)
    }
    for(i in 0..3){
        val x=-5.988f+i*3.992f
        cyl(x,.023f,-5.144f,.342f,4.926f,ivory,10,.269f)
        for(h in listOf(.091f,.258f,1.02f,4.629f,4.842f)){
            cyl(x,h,-5.144f,.428f,.143f,if(h>4f)brass else slate,10)
        }
        if(i in 1..2)lantern(x,1.171f,-4.81f,1.647f)
    }
    for(i in -1..1){
        val x=i*3.992f
        for(j in 0..17){
            val a=(j+.5f)*PI/18
            val tx=2.001f*cos(a);val ty=2.104f*sin(a)
            box(x+tx,4.905f+ty,-5.151f,.61f,.382f,.558f,mixColor(ivory,brass,rng(.0f,.62f)),roll=a)
            box(x+tx*.879f,4.905f+ty*.879f,-4.914f,.078f,.337f,.182f,brass,roll=a)
        }
        for(j in -2..2){
            val y=rng(3.14f,5.603f)
            twig(x+.463f*j,6.834f,-4.695f,x+.463f*j,y,-4.695f,.012f,brass)
            candle(x+.463f*j,y,-4.695f,rng(.793f,1.108f))
        }
    }
    for(i in -3..3){
        val x=i*4.12f;val z=rng(-17.36f,-13.115f)
        val h=when(i){0->3.52f;1->5.171f;else->rng(.321f,4.721f)}
        val radius=if(i==0)2.875f else rng(.94f,1.754f)
        cyl(x,-4.81f,z,radius,h+4.81f,0x565069,18)
        cyl(x,h-.266f,z,radius*1.093f,.356f,0x957755,18)
        cyl(x,h-.917f,z,radius*1.016f,.141f,0x817375,18)
        if(i==0){
            o(x,h,z,2.93f,2.661f,2.929f,0x466184,20,12)
            for(j in 0..11){
                val a=j*TAU/12
                var prev=V(x,.0f,z)
                for(k in 0..7){
                    val b=PI*k/14
                    val point=V(x+sin(a)*2.976f*cos(b),h+2.696f*sin(b),z+cos(a)*2.976f*cos(b))
                    if(k>0)tube(prev,point,.064f,.064f,brass,6,false)
                    prev=point
                }
            }
            glow(x,h+2.837f,z,.235f,GOLD)
        }else{
            cyl(x,h+.036f,z,radius*1.177f,radius*2.721f,midnight,16,.078f)
            glow(x,h+radius*2.721f+.1f,z,.113f,0xfbd486)
        }
        for(j in 0..11){
            val a=j*TAU/12
            fx=2f
            box(x+sin(a)*radius,h-1.583f,z+cos(a)*radius,.245f,1.127f,.066f,0xffc36d,a)
            fx=0f
        }
    }
    fx=2f
    ball(-4.12f,8.385f,-16f,1.373f,0xffedd6,22)
    for(i in 0..91)ball(rng(-19f,19f),rng(2.56f,13.2f),-21f,rng(.022f,.076f),0xffeca1,5)
    fx=0f
    // Inlaid star chart with seven radial notches.
    disk(0f,.021f,0f,2.69f,2.69f,0x4d4c65,60,center=0x705760)
    for(rad in listOf(2.614f,2.491f,2.16f,1.46f,.674f,.412f)){
        ring(0f,.027f,0f,rad,.042f,0xe0b264,56)
    }
    for(i in 0..15){
        val a=i*TAU/16
        val dx=sin(a);val dz=cos(a)
        val len=if(i%2==0)1.962f else 1.256f
        fx=if(i%2==0)2f else 0f
        triangle(V(dx*.31f-cos(a)*.215f,.036f,dz*.31f+sin(a)*.215f),
            V(dx*len,.036f,dz*len),V(dx*.31f+cos(a)*.014f,.036f,dz*.31f-sin(a)*.014f),0xe8b866,V(0f,1f,0f))
        disk(dx*2.315f,.039f,dz*2.315f,.093f,.092f,GLOW,9)
        fx=0f
    }
    fx=2f;disk(0f,.045f,0f,.332f,.332f,0xffda81,28);fx=0f
    // A hammered cauldron with luminous mint liquid.
    val cx=3.96f;val cz=-1.7f
    cyl(cx,.026f,cz,1.031f,.229f,slate,20,.944f)
    for(i in 0..9){
        val a=i*TAU/10
        box(cx+sin(a)*.831f,.283f,cz+cos(a)*.831f,.43f,.227f,.206f,ivory,a)
        glow(cx+sin(a)*.546f,.446f,cz+cos(a)*.546f,.183f,0xff9235)
    }
    o(cx,.867f,cz,.764f,.609f,.749f,0x323342,18)
    cyl(cx,1.141f,cz,.749f,.166f,brass,18)
    fx=2f;disk(cx,1.319f,cz,.661f,.661f,0x54e6d1,24,center=0xbbffd4);fx=0f
    for(i in -1..1 step 2)ball(cx+i*.712f,1.08f,cz,.164f,brass,11)
    twig(cx+.237f,1.399f,cz,cx+.766f,2.2f,cz,.075f,OAK)
    val u=-3.5f;val v=-2.4f
    for(i in 0..2){
        val a=i*TAU/3
        twig(u,.0f+1.496f,v,u+.587f*sin(a),.03f,v+.587f*cos(a),.071f,OAK)
    }
    val back=V(u+.481f,1.254f,v+.536f);val front=V(u-.744f,2.163f,v-.793f)
    tube(back,front,.163f,.278f,brass,17)
    val dir=(front-back).unit()
    tube(front,front+dir*.166f,.33f,.33f,0xa57136,15)
    tube(back-dir*.176f,back,.105f,.114f,midnight,12)
    ball(u,1.454f,v,.214f,slate,11)
    table(-3.6f,2.3f,1.72f,1.06f,1.15f,OAK)
    for(k in -1..1 step 2){
        box(-3.6f+k*.339f,1.19f,2.32f,.695f,.164f,.801f,IVORY,roll=k*.174f)
        for(j in 0..4)box(-3.6f+k*.343f,1.278f,2.026f+j*.137f,.52f,.021f,.027f,BARK,roll=k*.174f)
    }
    candle(-3.85f,1.087f,1.824f,1.142f)
    table(4.4f,2.4f,2.088f,1.09f,1.358f,OAK)
    for(i in 0..4)bottle(3.682f+i*.339f,1.097f,2.433f+.246f*sin(i*2.06f),rng(.75f,1.438f),r.choice(0x9d545b,0x6d4788,0x387875,0x456687))
    candle(5.001f,1.092f,1.921f,1.26f)
    disk(0f,.029f,6.563f,1.611f,.714f,0x6b4056,31)
    ring(0f,.036f,6.563f,1.525f,.058f,brass,35,.43f)
}
internal fun Geo.extras(p:Pet,scene:Int){
    val at=now()
    if(scene==1)for(f in p.active)furniture(f)
    villageDetails(p,scene)
    if(scene==3){
        for(i in 0..5){
            val crop=p.plots[i];val phase=crop.phase(at)
            if(phase==0)continue
            val xx=plotX(i);val zz=plotZ(i)
            for(k in 0..3){
                val x=xx+if(k%2==0)-.393f else .393f
                val z=zz+if(k<2)-.392f else .392f
                if(phase>=2)disk(x,.341f,z,.387f,.359f,0x76432e,10)
                if(phase==1){o(x,.342f,z,.115f,.091f,.118f,0xdcb46d,8);continue}
                val h=when(phase){2->.282f;3->.55f;else->.83f}
                twig(x,.339f,z,x,h+.313f,z,.028f,MOSS,6)
                for(n in 0..phase){
                    val a=n*TAU/5
                    o(x+sin(a)*h*.236f,.32f+h*.554f,z+cos(a)*h*.236f,h*.142f,h*.296f,h*.084f,if(n%2==1)0x50713b else 0x799c51,7,5,yaw=a,tilt=1.066f)
                }
                if(phase==4){
                    val color=crop.seed().color
                    if(crop.kind=="月芽")fx=2f
                    if(crop.kind=="萝卜")o(x,.545f,z,.211f,.306f,.216f,color,9)
                    else{
                        ball(x,h+.291f,z,.179f,color,10)
                        ball(x+.148f,h+.181f,z+.092f,.148f,color,9)
                    }
                    fx=0f
                }
            }
        }
    }
    for(site in sites[scene]){
        val x=site.x;val z=site.z
        if(site.key !in collectables||p.waitCollect(site.key,at)>0)continue
        when(site.key){
            "mush"->for(i in -1..1){
                val h=if(i==0).234f else .16f;val a=x+i*.358f
                cyl(a,0f,z,.111f,h,IVORY)
                o(a,h,z,.24f,.19f,.237f,RED,9)
                for(k in 0..3)ball(a+.149f*sin(k*1.66f),h+.139f,z+.148f*cos(k*1.66f),.041f,IVORY)
            }
            "cache"->{
                box(x,.315f,z,1.101f,.617f,.75f,OAK)
                tube(V(x-.559f,.604f,z),V(x+.556f,.604f,z),.373f,.373f,WOOD,14)
                for(i in -1..1 step 2)box(x+i*.428f,.42f,z,.117f,.825f,.792f,GOLD)
                box(x,.59f,z+.391f,.202f,.201f,.043f,GOLD)
            }
            "twig"->for(i in 0..4)twig(x-.45f,.121f,z+i*.05f,x+.373f,.121f,z+i*.1f,.068f,WOOD,8)
            "hollow"->{
                cyl(x,.0f,z,.39f,.432f,BARK,11)
                cyl(x,.43f,z,.342f,.052f,WHEAT,11)
                cyl(x,.49f,z,.215f,.013f,0x553025,9)
            }
            "shell","starfish"->for(i in 0..5)o(x+.24f*cos(i*TAU/6),.126f,z+.24f*sin(i*TAU/6),.184f,.098f,.095f,0xffcab5,8,yaw=-i*TAU/6)
            "apple"->for(i in 0..2){
                val a=.21f+i*.651f
                ball(x+.72f*sin(a),.194f,z+.72f*cos(a),.191f,RED,10)
            }
            else->villagePick(site)
        }
        if(site.key!="apple"&&site.key!="scope"){ 
            val low=when(site.key){"starfish","reed","glass","shell","lily","mush","pine","twig","spark"->true;else->false}
            fx=if(low)8f else 2f
            for(i in 0..6){
                val a=i*2.87f
                ball(x+.403f*sin(a),if(low).123f+.044f*i else .41f+.164f*i,z+.403f*cos(a),.039f,GLOW,6)
            }
            fx=0f
        }
    }
}

