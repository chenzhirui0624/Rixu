package cn.rixu.daily

import kotlin.math.*

// Hand-built props share the same palette, units and axis as the walkable ground.
internal fun Geo.garland(x:Float,y:Float,z:Float,xx:Float,yy:Float,zz:Float,n:Int,bulbs:Boolean=false){
    fun at(i:Int):V{
        val f=i.toFloat()/n
        return V(mix(x,xx,f),mix(y,yy,f)-sin(PI*f)*.63f,mix(z,zz,f))
    }
    for(i in 0 until n){
        val a=at(i);val b=at(i+1);val q=(a+b)*.5f
        tube(a,b,.021f,.021f,0x916541,5,false)
        val color=intArrayOf(0xfdd782,0xe68855,0x7ac0af,0xffedbd,0xcd6745)[i%5]
        if(bulbs){
            cyl(q.x,q.y-.128f,q.z,.046f,.13f,BARK,6)
            fx=2f;o(q.x,q.y-.244f,q.z,.125f,.158f,.125f,if(i%2==0)0xffc575 else 0xffe4a7,7,4);fx=0f
        }else{
            val tip=q+V(.074f,-.61f,.11f)
            triangle(a*.86f+b*.14f,b*.86f+a*.14f,tip,color,V(0f,.52f,.84f))
        }
    }
}
internal fun Geo.postbox(x:Float,z:Float,y:Float=0f,s:Float=1f){
    cyl(x,y,z,.29f,.091f*s,0x633e36)
    cyl(x,y,z,.14f*s,.973f*s,0x8c4336,10)
    box(x,y+1.06f*s,z,.88f*s,.73f*s,.615f*s,0xc84c39)
    o(x,y+1.384f*s,z,.451f*s,.251f*s,.316f*s,0xde6243,11,6)
    box(x,y+1.263f*s,z+.312f*s,.628f*s,.119f*s,.06f*s,BROWN)
    box(x,y+1.332f*s,z+.33f*s,.632f*s,.047f*s,.136f*s,GOLD)
    box(x,y+.993f*s,z+.315f*s,.411f*s,.217f*s,.013f*s,IVORY)
    for(i in -1..1 step 2)box(x+i*.09f*s,y+1.03f*s,z+.328f*s,.216f*s,.019f*s,.01f*s,OAK,roll=i*.43f)
}
internal fun GardenArt.booth(x:Float,z:Float,color:Int,n:Int=3){
    val begin=size
    table(x,z,2.66f,1.06f,1.32f)
    box(x,.566f,z+.56f,2.42f,.943f,.16f,mixColor(color,BROWN,.26f))
    for(side in -1..1 step 2){
        box(x+side*1.15f,1.35f,z-.39f,.113f,2.69f,.13f,OAK)
        box(x+side*1.21f,1.245f,z+.47f,.095f,2.493f,.095f,OAK)
        lantern(x+side*1.19f,1.72f,z+.76f,.77f)
    }
    for(i in -4..4){
        val ink=if(i%2==0)color else 0xffefc8
        box(x+i*.333f,2.61f,z-.34f,.334f,.119f,1.21f,ink)
        plane(V(x+i*.333f-.168f,2.67f,z+.26f),V(x+i*.333f-.168f,2.41f,z+.99f),V(x+i*.333f+.168f,2.41f,z+.99f),V(x+i*.333f+.168f,2.67f,z+.26f),ink)
        o(x+i*.333f,2.364f,z+.964f,.169f,.221f,.056f,ink,8,4)
    }
    for(i in 0 until n){
        val q=x+(i-(n-1)*.5f)*.667f
        box(q,1.145f,z,.63f,.2f,.68f,0xe9a462)
        for(j in 0..4){
            val c=if(color==JADE)intArrayOf(0xd54e3b,0xe9aa3a,0x85a650)[i%3]else intArrayOf(0xe6a947,0xfadd9d,0xc67843)[i%3]
            ball(q+sin(j*1.57f)*.144f,if(j==4)1.502f else 1.302f,z+cos(j*1.57f)*.141f,.143f,c,7)
        }
    }
    cover(begin,x,z,1.56f,1.01f,2.86f)
}
internal fun GardenArt.facade(x:Float,z:Float,w:Float,h:Float,paint:Int,roof:Int){
    val begin=size
    box(x,h*.5f,z-1.54f,w,h,3.08f,paint)
    box(x,h*.95f,z-1.54f,w+.13f,.23f,3.23f,IVORY)
    box(x,.32f,z,w,.64f,.08f,mixColor(paint,BARK,.24f))
    box(x,1.12f,z+.041f,.98f,2.24f,.12f,0x466762)
    for(side in -1..1 step 2){
        val xx=x+w*.301f*side
        box(xx,1.82f,z+.036f,.86f,1.48f,.113f,BARK)
        box(xx,1.81f,z+.104f,.684f,1.28f,.06f,0xfbd189)
        box(xx,1.81f,z+.145f,.709f,.061f,.067f,IVORY)
        box(xx,1.81f,z+.146f,.07f,1.347f,.079f,IVORY)
        box(xx,1.031f,z+.15f,1.028f,.148f,.289f,WOOD)
        box(x+side*w*.246f,h+.55f,z-1.47f,w*.618f,.21f,3.72f,roof,roll=-side*atan(2.53f/w))
    }
    triangle(V(x-w*.52f,h-.05f,z+.014f),V(x+w*.52f,h-.05f,z+.014f),V(x,h+1.21f,z+.014f),paint)
    box(x+w*.321f,h+1.02f,z-1.79f,.539f,1.87f,.513f,BARK)
    box(x+w*.321f,h+1.973f,z-1.79f,.654f,.202f,.636f,IVORY)
    cover(begin,x,z-1.54f,w*.57f,1.84f,h+1.98f)
}
internal fun GardenArt.square(){
    distanceHills()
    floor(0f,-.044f,0f,52f,52f,0xcabb9d)
    for(i in -12..12)for(j in -9..9){
        val x=j*1.222f+(i and 1)*.611f
        val z=i*.87f
        val col=if(abs(x)<1.23f||abs(z-3.2f)<.8f)r.choice(0xe6c598,0xf1d8b3,0xe9c698)else r.choice(0xd2b990,0xdcae85,0xdfbc95,0xe7c197)
        floor(x,-.002f,z,1.195f,.837f,col)
    }
    for(i in -3..3){
        val w=i*4.67f
        val paint=r.choice(0xeac299,0xffe0ac,0xa1c4ac,0xe8a582)
        if(i!=0)facade(w,-8.71f+rng(-.75f,.41f),4.52f,rng(3f,4.74f),paint,r.choice(0x8e5a41,0xb55c39,0x498784))
        facade(w,16.62f,4.52f,rng(2.88f,4.3f),paint,0xb85d3d)
    }
    for(sign in -1..1 step 2)for(i in -2..2){
        tree(sign*9.79f,i*4.52f,rng(1.26f,1.74f),far=true)
        shrub(sign*9.6f,i*4.5f+.81f,1.67f)
    }
    // Clock tower and copper face.
    val clock=size
    box(0f,3.242f,-7.24f,3.66f,6.48f,3.44f,0xffcd8d)
    for(i in 0..2)box(0f,1.53f+i*2.36f,-7.24f,3.91f,.174f,3.62f,IVORY)
    for(s in -1..1 step 2){
        box(s*1.62f,3.21f,-5.454f,.184f,6.42f,.212f,0xffeac5)
        lantern(s*1.39f,2.32f,-5.044f,1.48f)
    }
    box(0f,1.54f,-5.421f,1.97f,3.08f,.292f,0x467b73)
    for(i in -4..4)box(i*.21f,1.43f,-5.226f,.192f,2.86f,.047f,0x498376)
    box(0f,2.13f,-5.177f,1.88f,.114f,.085f,0x366560)
    for(s in -1..1 step 2)ball(s*.154f,1.18f,-5.11f,.085f,GOLD)
    cyl(0f,6.48f,-7.24f,2.94f,2.88f,0x337674,4,.41f)
    cyl(0f,9.27f,-7.24f,.113f,.79f,GOLD,7,.01f)
    ball(0f,9.59f,-7.24f,.211f,GOLD)
    o(0f,4.99f,-5.381f,1.17f,1.17f,.145f,0xbd7139,21,10)
    o(0f,4.99f,-5.3f,1.019f,1.019f,.145f,0xffe5b1,21,10)
    for(i in 0..11)box(.853f*sin(i*PI/6),4.99f+.853f*cos(i*PI/6),-5.134f,.076f,.174f,.05f,BARK,roll=-i*PI/6)
    twig(0f,4.99f,-5.109f,-.471f,5.245f,-5.11f,.059f,0x5c493c)
    twig(0f,4.99f,-5.106f,.575f,5.42f,-5.104f,.041f,0x5c493c)
    ball(0f,4.99f,-5.061f,.1f,GOLD)
    // A shallow fountain with a scalloped lip, individual jets and a brass star.
    cover(clock,0f,-7.24f,2.37f,2.19f,9.78f)
    val fountain=size
    val x=.26f;val z=.31f
    for(i in 0..3)ring(x,.018f+i*.002f,z,2.14f+i*.26f,.044f,if(i%2==0)0xa88061 else 0xffdfa5,44)
    cyl(x,.025f,z,1.4f,.494f,0xa27e67,20,1.48f)
    ring(x,.535f,z,1.428f,.102f,0xffdfaa,22)
    fx=1f;disk(x,.56f,z,1.41f,1.41f,0x57bfba,32,center=0x339fac);fx=0f
    cyl(x,.53f,z,.34f,.86f,0xffcd85,12,.235f)
    cyl(x,1.31f,z,.28f,.237f,0xffddad,14,.815f)
    fx=1f;disk(x,1.558f,z,.79f,.79f,AZURE);fx=0f
    ball(x,1.7f,z,.206f,0xf7ad40)
    for(i in 0..7){
        val a=i*PI/4
        fx=1f
        twig(x+.71f*sin(a),1.55f,z+.71f*cos(a),x+.97f*sin(a),1.31f,z+.97f*cos(a),.032f,0xaaefdf,4)
        twig(x+.97f*sin(a),1.31f,z+.97f*cos(a),x+1.147f*sin(a),.54f,z+1.147f*cos(a),.034f,0x91e5e5,4)
        fx=0f
    }
    cover(fountain,x,z,1.47f,1.47f,2.13f)
    booth(4.9f,-2.2f,JADE);booth(-5.1f,1.65f,0xda704c)
    postbox(-4.14f,-4.88f)
    tree(5.7f,1.05f,1.03f,blossom=true);tree(-6.23f,-5.64f,1.27f)
    for(k in -1..1 step 2){
        fence(k*8.41f,-8.2f,k*8.41f,8.1f)
        for(i in -3..3)shrub(9.24f*k,i*2.66f,1.04f,true)
    }
}


private fun GardenArt.palm(x:Float,z:Float,h:Float,spread:Float=1f){
    val begin=size
    val dir=if(x<0)1f else -1f
    var p=V(x,-.06f,z)
    for(k in 1..11){
        val t=k/11f;val q=V(x+dir*.68f*t*t*spread,h*t,z-.31f*t)
        tube(p,q,.213f-.077f*t,.188f-.077f*t,if(k%2==0)0xbd894d else 0xa37049,8)
        p=q
    }
    for(i in 0..10){
        val a=i*2.399f;val len=rng(1.7f,2.8f)*spread
        val left=V(-cos(a),0f,sin(a))
        val out=V(sin(a)*len,0f,cos(a)*len)
        val ink=r.choice(0x3f9261,0x69aa52,0x45885b,0x78b451)
        val lift=if(i<6).71f else 1.67f
        var u=p
        for(j in 1..6){
            val f=j/6f
            val w=p+out*f+V(0f,sin(f*2.89f)*lift-f*.94f,0f)
            val wide=.445f*sin(f*2.94f)*spread
            for(side in -1..1 step 2){
                val leaf=w+left*(side*wide)+V(0f,-.182f,0f)
                val start=u+left*(side*.4f*sin((f-1f/6)*2.94f)*spread)+V(0f,-.17f,0f)
                plane(u,w,leaf+out*.065f,start,if(side==1)ink else mixColor(ink,MOSS,.37f),V(.18f*side,1f,.23f))
            }
            u=w
        }
    }
    for(i in 0..3)ball(p.x+.216f*sin(i*1.57f),p.y-.21f,p.z+.217f*cos(i*1.57f),.207f,0x8c5b30)
    for(k in 0..8)tuft(x+rng(-.37f,.38f),z+rng(-.41f,.47f),rng(1.2f,1.86f))
    cover(begin,x,z,2.42f*spread,2.24f*spread,h+1.23f)
}
internal fun Geo.skiff(x:Float,y:Float,z:Float,s:Float,color:Int){
    fun at(a:Float,b:Float,c:Float)=V(x+a*s,y+b*s,z+c*s)
    for(k in -1..1 step 2){
        val side=k.toFloat()
        val norm=V(side,.05f,0f)
        for(i in 0..6){
            fun point(j:Int,h:Float):V{
                val f=j/7f
                return at(side*(.23f+.56f*sin(PI*f))*(.72f+h*.52f),h+.134f*abs(f-.5f)*2,-1.97f+f*3.75f)
            }
            plane(point(i,-.16f),point(i,.44f),point(i+1,.44f),point(i+1,-.16f),0x486e73,norm)
            plane(point(i,.37f),point(i,.54f),point(i+1,.54f),point(i+1,.37f),IVORY,norm)
            tube(point(i,.579f),point(i+1,.579f),.036f*s,.036f*s,BARK,6)
        }
    }
    o(x,y+.307f*s,z,.74f*s,.238f*s,1.88f*s,WOOD,14,5)
    cyl(x,y+.395f*s,z,.059f*s,4.174f*s,BARK,7,.032f*s)
    // Sail panels have a bowed belly and independent orange and cream stripes.
    for(side in -1..1 step 2){
        val tall=if(side>0)3.117f else 2.257f
        for(j in 0..6)for(i in 0..3){
            fun pt(row:Int,col:Int):V{
                val u=col/4f;val v=row/7f
                return at(.08f+.416f*sin(PI*u)*sin(PI*v),.996f+tall*v+.173f*u*(1-v),side*(.054f+(1-v)*u*1.49f))
            }
            val ink=if(side==1)if(j==1||j==5)0xffe1a1 else color else if(j==1)color else 0xfff3d0
            plane(pt(j,i),pt(j+1,i),pt(j+1,i+1),pt(j,i+1),ink,V(.72f,.77f,.27f))
        }
        tube(at(0f,4.18f,0f),at(.0f,.675f,1.716f*side),.014f*s,.014f*s,0xcdad7e,4)
    }
    triangle(at(0f,4.55f,0f),at(0f,4.2f,0f),at(.736f,4.29f,.047f),RED,V(0f,.46f,1f))
}
internal fun GardenArt.bay(){
    floor(0f,-1.03f,0f,80f,80f,0x7cced0)
    // Continuous shallow shelf under the jetty, then deep turquoise water.
    val band=intArrayOf(0xadedd8,0x80ddcc,0x5bcfcb,0x39bac5,0x28a5bd,0x2c96b5,0x358baf,0x4a9cbb,0x78bdd1,0x97cfdf)
    fx=1f
    for(j in band.indices)for(i in -28..28){
        val x=i*1.07f;val z=.46f-j*(2f+j*.225f)
        val k=vertex(x,-.166f,z,0f,1f,0f,mixColor(band[j],0xfaffef,rng(0f,.058f)))
        if(j>0&&i> -28)patch(k-58,k-57,k,k-1)
    }
    fx=0f
    for(i in -32..31){
        fun edge(k:Int):V{
            val x=k*.87f
            return V(x,-.006f,.103f*sin(x*1.68f)+.184f*cos(x*.39f)+.01f)
        }
        val a=edge(i);val b=edge(i+1)
        val d=V(0f,-.278f,-.71f)
        plane(a,b,b+d,a+d,0xf2cf93,V(0f,1f,0f),0xcdac73)
        plane(a,V(a.x,-.006f,23f),V(b.x,-.006f,23f),b,0xf9dfa2,V(0f,1f,0f),0xf9d99d)
        val base=a+d*.532f;val end=b+d*.532f
        val w=V(0f,.027f,-.218f)
        fx=1f;plane(base,end,end+w,base+w,0xfff6da,V(0f,1f,0f));fx=0f
    }
    for(i in 0..257){
        val x=rng(-12f,12f);val z=rng(.4f,10.5f)
        val size=rng(.03f,.27f)
        disk(x,.003f,z,size,size*.62f,r.choice(0xeec88f,0xf1cf94,0xffe7b7,0xfbe5ba),7,rng(-.71f,.71f))
    }
    for(i in 0..11){
        val a=i*TAU/12
        val x=cos(a)*rng(21f,28f);val z=sin(a)*rng(20f,28f)
        if(z< -8f&&x in -9f..11f)continue
        o(x,-1.94f,z,rng(4f,6.86f),rng(4.21f,7.74f),rng(4.2f,6.53f),r.choice(0x68a783,0x6bb9a0,0x69a597),8,4)
        o(x,-.58f,z,5.8f,1.32f,6.1f,0xe1c38f,11,4)
    }
    decks(0f,-4.77f,3.23f,15,.095f)
    for(sign in -1..1 step 2){
        val x=sign*1.558f
        for(i in 0..3){
            val z=-4.74f+i*1.99f
            cyl(x,-.3f,z,.128f,1.18f,0xa96d48,9)
            cyl(x,.833f,z,.139f,.163f,IVORY,9)
            if(i<3&&!(sign<0&&i==1)){
                twig(x,.67f,z,x,.464f,z+.995f,.038f,0xffd79e)
                twig(x,.464f,z+.995f,x,.67f,z+1.99f,.038f,0xffd79e)
            }
        }
        for(i in 0..18){
            val xx=sign*rng(9.71f,12f);val z=rng(-.87f,9.83f)
            o(xx,.081f,z,rng(.56f,1.28f),rng(.43f,1.14f),rng(.61f,1.23f),r.choice(0x93897c,0xac9579,0x9f8677),7,4)
            if(i%3==0)shrub(xx,z+.46f,1.11f)
        }
        o(sign*7.38f,0f,1.24f,.68f,.63f,.68f,0xb6997c,7)
        palm(sign*9.42f,6.59f,4.67f)
        for(i in 0..2)palm(sign*(i*3.89f+.51f),11f+rng(-1f,1f),rng(3.11f,4.64f))
    }
    palm(-6.42f,3.48f,4.38f);palm(3.31f,6.69f,4.27f,.735f);palm(-3.24f,7.65f,4.42f,.853f)
    skiff(-10f,-.177f,-10.3f,.91f,0xe88a4c);skiff(6.17f,-.17f,-12.61f,.846f,0x5cb5a4)
    offshore()
    // Whitewashed lighthouse, an iron gallery and the brass cap above its lens.
    val tower=size
    val x=6.1f;val z=3.72f
    cyl(x,0f,z,1.18f,.409f,0x98745e,20)
    for(i in 0..5)cyl(x,.402f+i*.86f,z,1.09f-i*.07f,.862f,if(i==2||i==4)0xd95e43 else 0xfff4d7,18,1.02f-i*.07f)
    box(x,1.01f,z+.996f,.722f,1.431f,.221f,0x41666c)
    box(x,3.44f,z+.874f,.423f,.68f,.124f,0x376a71)
    cyl(x,5.47f,z,1.014f,.195f,0x444e51,17)
    cyl(x,5.63f,z,.54f,1.19f,0xafdbd3)
    for(i in 0..11)cyl(x+.93f*sin(i*TAU/12),5.624f,z+.93f*cos(i*TAU/12),.032f,.54f,0x3b5356,5)
    ring(x,6.151f,z,.93f,.041f,0x3c595c)
    cyl(x,6.81f,z,.764f,.793f,0xc84835,16,.077f)
    ball(x,7.622f,z,.108f,GOLD)
    cover(tower,x,z,1.16f,1.16f,7.77f)
    for(i in 0..2){
        val qx=-4.86f+i*.68f;val qz=1.27f+i*.16f
        disk(qx,.016f,qz,.69f,.396f,0xd5bf8a,12)
        fx=1f;disk(qx,.034f,qz,.553f,.32f,0x85ddc8,12);fx=0f
    }
}

