package cn.rixu.daily

import kotlin.math.*

internal fun GardenArt.buildScene(){
    when(scene){
        0->yard();1->room();2->lake();3->farm();4->observatory();5->forest()
        6->square();7->bay();8->meadow();9->cavern();10->teahouse();11->winter()
    }
    for(site in sites[scene]){
        val x=site.x;val z=site.z
        // Visible picking spots also remain when the resource is regrowing.
        if(site.key=="mush"||site.key=="pine"||site.key=="starfish"||site.key=="shell"||site.key=="glass"){
            val frost=site.key=="pine"
            val c=if(frost)0xacc8d5 else if(site.key=="mush")0x839152 else 0xd8b582
            disk(x,.022f,z,.694f,.526f,c,12,center=if(frost)0xf6ffff else if(site.key=="mush")0xa2b265 else 0xffebbe)
            for(j in 0..4)o(x+.487f*cos(2.49f*j),.034f,z+.304f*sin(2.49f*j),.074f,.059f,.057f,if(frost)IVORY else 0xa19879,6,3)
        }
        if(site.target>=0&&site.key.startsWith("to")&&abs(x)>=.1f){
            val begin=size;sign(x,z)
            box(x,1.51f,z,.916f,.266f,.19f,0x54876b)
            val end=if(x<0)-1f else 1f
            triangle(V(x+.449f*end,1.745f,z+.102f),V(x+.73f*end,1.502f,z+.102f),V(x+.449f*end,1.297f,z+.102f),0x54876b,V(0f,.3f,1f))
            twig(x-.218f,1.51f,z+.107f,x+.218f,1.51f,z+.107f,.023f,IVORY)
            cover(begin,x,z,.59f,.19f,1.71f)
        }
        if(site.key.startsWith("stamp")){
            val begin=size
            cyl(x,.0f,z,.397f,.104f,BARK)
            cyl(x,.097f,z,.251f,.72f,0xb97244,10,.211f)
            cyl(x,.78f,z,.432f,.157f,0xf3b764)
            box(x,.964f,z,.49f,.069f,.34f,IVORY)
            cyl(x,1.04f,z,.142f,.068f,0xa34d38,9,.062f)
            ball(x,1.196f,z,.126f,0xab503e)
            twig(x-.26f,.886f,z-.17f,x-.26f,1.739f,z-.17f,.033f,BARK)
            box(x+.056f,1.475f,z-.17f,.625f,.409f,.066f,if(scene%2==0)0xb9533c else JADE)
            o(x+.056f,1.455f,z-.132f,.107f,.086f,.026f,0xf8df9b,7,4)
            for(k in -1..1)ball(x+.081f*k,1.56f-.032f*abs(k),z-.129f,.036f,0xffdc9e,6)
            cover(begin,x,z,.47f,.38f,1.74f)
        }
    }
    if(scene==0)for(i in 0..2){
        val x=-6.93f+1.76f*i
        cyl(x,.002f,7.16f,.667f,.498f,OAK,12,.597f)
        cyl(x,.5f,7.16f,.638f,.083f,WHEAT)
        for(k in 0..4)flower(x-.59f+.223f*k,6.57f,full=true)
    }
}
internal fun Geo.villagePick(s:Site){
    val x=s.x;val z=s.z
    when(s.key){
        "lily"->for(i in 0..4){
            val xx=x+.184f*(i-2);val h=.89f+cos(i*1.33f)*.23f
            twig(xx,.013f,z,xx+.123f,h,z,.037f,0x737e3d)
            twig(xx+.109f,h-.131f,z,xx+.159f,h+.271f,z,.057f,BARK)
        }
        "glass"->for(i in 0..5){
            val t=i*2.34f
            o(x+.381f*cos(t),.158f,z+.236f*sin(t),.154f,.11f,.123f,if(i%2==1)0x49b9a8 else 0x96cefa,5,3,yaw=t)
        }
        "honey"->{
            cyl(x,.04f,z+.595f,.26f,.475f,0xf6ad42,9)
            cyl(x,.47f,z+.595f,.312f,.092f,0xfde4a1,9)
        }
        "pine"->for(k in 0..2)for(i in 0..4){
            val xx=x+k*.36f-.4f
            cyl(xx,.01f+i*.076f,z+.145f*sin(k*2.39f),.182f-.019f*i,.102f,if(i%2==0)0xa25e37 else 0x874c2c,7,.136f-i*.026f)
        }
        "tea"->for(i in 0..3)o(x+i*.33f-.561f,1.09f,z,.133f,.264f,.079f,0xaac458,7,4,roll=sin(i*2.1f))
        "petal"->for(i in 0..5)o(x+.51f*cos(i*2f),.634f,z+.164f*sin(i*2f),.19f,.091f,.147f,0xff9fa7,8,4)
    }
}
internal fun Geo.villageDetails(p:Pet,scene:Int){
    val t=p.town
    if(scene in t.stamps){
        val s=sites[scene].last()
        fx=2f;ring(s.x,.94f,s.z,.406f,.027f,0xffd579);fx=0f
    }
    if(scene==0)t.decor.forEachIndexed{i,name->if(name.isNotEmpty())decor(name,-6.93f+i*1.76f,.583f,7.16f)}
    if(scene==6&&t.home>0){
        for(i in 0 until t.home){
            val x=4.17f+i*.704f
            cyl(x,2.686f,-2.266f,.046f,.882f,BARK,6)
            triangle(V(x,3.53f,-2.266f),V(x,3.06f,-2.266f),V(x+.566f,3.31f,-2.266f),intArrayOf(0xe96943,0xffc55d,0x629fa1)[i],V(0f,.61f,.82f))
        }
    }
    if(scene==6&&t.story>=5){
        garland(-6.28f,4.67f,-5.86f,-1.14f,4.21f,-5.34f,8)
        garland(1.14f,4.21f,-5.34f,7.81f,4.16f,-3.73f,10)
        if(t.story>=30||t.landmark>0){
            val c=when(t.landmark){2->0x9ce4da;3->0xff9581;else->0xffd97c}
            garland(-5.72f,4.65f,1.37f,5.71f,4.66f,1.36f,15,true)
            fx=2f
            for(i in 0..21){
                val a=i*2.398f
                val x=sin(a)*9.45f;val y=3.97f+(i*13%8);val z=cos(a)*9.36f
                cyl(x,y,z,.234f,.592f,c,8,.373f)
                ring(x,y,z,.226f,.027f,0xb75e31,8)
            }
            fx=0f
        }
    }
    if(scene==7&&t.story>=10){
        fx=2f;cyl(6.1f,5.692f,3.72f,.571f,1.097f,0xffde90,14);fx=0f
    }
    if(scene==8&&t.story>=15)garland(-2.62f,3.41f,-4.968f,2.98f,3.41f,-4.968f,10,true)
    if(scene==9&&t.story>=20){
        fx=2f
        for(k in -1..1 step 2)for(i in 0..11)box(k*.82f,.052f,-6.47f+i*.665f,.116f,.046f,.191f,0xffcb72)
        fx=0f
    }
    if(scene==10&&t.story>=25)garland(-3.16f,3.76f,-3.974f,3.16f,3.76f,-3.974f,11,true)
    if(scene==11&&t.story>=30)garland(-7.4f,3.39f,-4.045f,-3.13f,3.39f,-4.045f,7,true)
}
private fun Geo.decor(name:String,x:Float,y:Float,z:Float){
    when(name){
        "铜皮邮筒"->postbox(x,z,y,.86f)
        "风帆模型"->skiff(x,y+.059f,z,.31f,0xe87a41)
        "雏菊花篮"->{
            potted(x,y,z,1.21f,0xd7843f)
            for(i in 0..5)ball(x+.344f*sin(i.toFloat()),y+.96f,z+.341f*cos(i.toFloat()),.137f,IVORY)
        }
        "琥珀夜灯","晶簇盆景"->crystals(x,y,z,.828f,if(name=="琥珀夜灯")0xffb552 else 0x74d2d8,true)
        "青瓷茶具"->{cup(x-.297f,y,z,1.2f);cup(x+.297f,y,z,1.2f)}
        "雪人摆件"->snowman(x,y,z,.759f)
        "花田风车"->{
            cyl(x,y,z,.318f,1.142f,IVORY,12,.185f)
            cyl(x,y+1.141f,z,.302f,.36f,RED,8,.025f)
            for(k in 0..3){
                val a=k*PI/2+.913f
                box(x+.291f*cos(a),y+1.12f+.291f*sin(a),z+.26f,.558f,.129f,.064f,WOOD,roll=a)
            }
            ball(x,y+1.12f,z+.339f,.084f,OAK)
        }
        "枫叶地垫"->for(i in 0..7)o(x+.242f*cos(i*PI/4),y+.058f,z+.242f*sin(i*PI/4),.25f,.056f,.126f,0xc6603d,8,4,yaw=-i*PI/4)
        "纸灯笼"->{
            cyl(x,y,z,.36f,.29f,BARK)
            fx=2f;o(x,y+.738f,z,.481f,.55f,.481f,0xff945b,12,8);fx=0f
            cyl(x,y+1.211f,z,.27f,.09f,GOLD)
        }
        "贝壳风铃"->{
            twig(x,y,z,x,y+1.62f,z,.046f,WOOD)
            cyl(x,y+1.263f,z,.59f,.378f,JADE,9,.044f)
            for(i in -1..1){
                twig(x+i*.37f,y+1.283f,z+.166f,x+i*.37f,y+.57f,z+.166f,.014f,WHEAT)
                o(x+i*.37f,y+.441f,z+.166f,.152f,.204f,.084f,0xffc6a3,8)
            }
        }
        "小喷泉"->{
            cyl(x,y,z,.401f,.282f,0xbda78d,12,.611f)
            fx=1f;disk(x,y+.302f,z,.564f,.564f,AZURE);cyl(x,y+.309f,z,.123f,.721f,AZURE,7,.043f);fx=0f
            ball(x,y+1.062f,z,.144f,AZURE)
        }
    }
}

