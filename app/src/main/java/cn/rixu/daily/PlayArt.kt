package cn.rixu.daily

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import kotlin.math.*

/** A small resolution-independent illustration set. A board reuses its brushes and paths. */
internal open class Sketch(font:Typeface?=null) {
    protected lateinit var c:Canvas
    protected val path=Path()
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
        typeface=font;textAlign=Paint.Align.CENTER
    }
    fun attach(canvas:Canvas){c=canvas}
    fun brush(color:Int,width:Float=0f):Paint{
        pen.color=color or -0x1000000
        pen.style=if(width>0)Paint.Style.STROKE else Paint.Style.FILL
        pen.strokeWidth=width
        return pen
    }
    fun rect(x:Float,y:Float,w:Float,h:Float,color:Int,r:Float=0f,line:Float=0f)=c.drawRoundRect(x,y,x+w,y+h,r,r,brush(color,line))
    fun dot(x:Float,y:Float,r:Float,color:Int,line:Float=0f)=c.drawCircle(x,y,r,brush(color,line))
    fun oval(x:Float,y:Float,w:Float,h:Float,color:Int,line:Float=0f)=c.drawOval(x-w,y-h,x+w,y+h,brush(color,line))
    fun stroke(x:Float,y:Float,a:Float,b:Float,s:Float,color:Int)=c.drawLine(x,y,a,b,brush(color,s))
    fun triangle(x:Float,y:Float,a:Float,b:Float,u:Float,v:Float,color:Int){
        path.rewind();path.moveTo(x,y);path.lineTo(a,b);path.lineTo(u,v);path.close();c.drawPath(path,brush(color))
    }
    fun label(value:String,x:Float,y:Float,color:Int=0x553829,size:Float=14f,bold:Boolean=false){
        pen.textSize=size;pen.isFakeBoldText=bold
        c.drawText(value,x,y-(pen.ascent()+pen.descent())*.5f,brush(color));pen.isFakeBoldText=false
    }
    inline fun place(x:Float,y:Float,scale:Float=1f,rot:Float=0f,draw:()->Unit){
        c.save();c.translate(x,y);if(rot!=0f)c.rotate(rot)
        if(scale!=1f)c.scale(scale,scale)
        draw();c.restore()
    }
    fun blossom(x:Float,y:Float,r:Float,pale:Int=0xfff0d5){
        for(i in 0..4)dot(x+sin(1.257f*i)*r*.54f,y+cos(1.257f*i)*r*.54f,r*.43f,pale)
        dot(x,y,r*.36f,0xe9a545)
    }
    fun spark(x:Float,y:Float,s:Float,color:Int){
        triangle(x-s*.3f,y,x,y-s,x+s*.3f,y,color)
        triangle(x-s*.3f,y,x,y+s,x+s*.3f,y,color)
        triangle(x,y-s*.3f,x-s,y,x,y+s*.3f,color)
        triangle(x,y-s*.3f,x+s,y,x,y+s*.3f,color)
    }
    fun portrait(id:Int,x:Float,y:Float,s:Float=1f,smile:Boolean=false){
        val a=locals[id];val fur=a.fur;val white=0xffead0;val ink=0x493329
        place(x,y,s){
            for(k in -1..1 step 2){
                val q=k.toFloat()
                when(id){
                    2->{
                        place(q*20f,2f,rot=q*19f){oval(0f,0f,7.6f,19f,0xc9805a);oval(0f,0f,6.8f,18f,fur);oval(0f,2f,3.7f,13f,0xf7b0a0)}
                    }
                    4->{
                        triangle(q*6f,-11f,q*20f,-6f,q*21f,-25f,fur)
                        triangle(q*10f,-11f,q*17f,-10f,q*19f,-20f,0x8c463b)
                    }
                    3->Unit
                    else->{dot(q*16f,if(id==1)-7f else -14f,7.2f,fur);dot(q*16f,if(id==1)-7f else -14f,4.2f,if(id==5)0xe4b5a5 else 0x68402f)}
                }
            }
            oval(0f,.5f,21.2f,18.1f,fur)
            oval(0f,7f,19.6f,11.7f,if(id==3)0x867072 else white)
            for(k in -1..1 step 2){
                val q=k.toFloat()
                if(id==0)place(q*9f,1f,rot=-14f*q){oval(0f,0f,9.1f,5.8f,0x5b3a30)}
                if(smile){stroke(q*6f,1.6f,q*8f,-.6f,1.5f,0x322321);stroke(q*8f,-.6f,q*10f,1.6f,1.5f,0x322321)}
                else{oval(q*8f,.6f,2.16f,3.01f,0x2f2224);dot(q*8f-.52f,-.35f,.71f,0xffffff)}
                oval(13f*q,6f,3.24f,1.79f,0xf5b095)
                stroke(0f,8.1f,2.86f*q,7f,.94f,ink)
            }
            oval(0f,4.53f,if(id==3)4.1f else 2.89f,2.21f,if(id==2||id==3)0xc67162 else ink)
            stroke(0f,5f,0f,8f,1f,ink)
            when(id){
                0,1,3,5->{
                    val hat=when(id){0->0xb24938;1->0xfff4db;3->0xecaa3d;else->0x668ab2}
                    oval(0f,-15f,15f,8f,hat)
                    rect(-16f,-13f,32f,4.25f,if(id==1)0x386b77 else mixColor(hat,ink,.19f),3f)
                    if(id==5)dot(0f,-23f,4f,white)else dot(0f,-15f,if(id==3)4.76f else 2.46f,if(id==3)0xffefa8 else 0xfac263)
                }
                2->for(k in -2..2)blossom(k*6.52f,-17f+k*k*.951f,4.26f,if(k%2==0)0xfff5cc else 0xeea355)
            }
            place(0f,17.51f,rot=7f){
                rect(-13f,-2f,26f,5.61f,a.tint,3.1f)
                rect(4f,-2f,5.21f,10.59f,a.tint,2f)
            }
        }
    }
    fun butterfly(i:Int,x:Float,y:Float,s:Float,flap:Float=1f,angle:Float=0f){
        val color=wingColors[i]
        place(x,y,s,angle){
            c.scale(flap,1f)
            for(k in -1..1 step 2){
                val q=k.toFloat()
                place(q*9f,-6f,rot=q*38f){
                    oval(0f,0f,8.61f,13.52f,0x524537)
                    oval(0f,.48f,7.08f,11.98f,color)
                    dot(0f,-6.48f,2.33f,0xfff4cc)
                    if(i%2==0)dot(3.21f*q,-1.47f,1.34f,0xfff9ef)
                }
                place(q*8f,7.32f,rot=-q*29f){
                    oval(0f,0f,7.12f,9.65f,0x524537);oval(0f,-.65f,6.02f,8.05f,mixColor(color,0xfff1b4,.21f))
                    if(i%3!=0)dot(0f,2f,2.94f,0x695050)
                    if(i>=4)triangle(0f,5f,5.01f*q,15f,4.11f*q,3.15f,0x544134)
                }
                stroke(0f,-8f,q*3.63f,-14f,.87f,0x42322b)
            }
            oval(0f,0f,2.16f,11.67f,0x463630)
        }
    }
    companion object{
        val wingColors=intArrayOf(0xfbdd64,0xd05e43,0x5a9cc5,0xf9f6e4,0x5fb18e,0xe29439,0x4466ab,0xf796ad,0xc6b2e2,0xffc747,0x8e69ba,0x4889aa)
    }
}
internal class PlayArt(font:Typeface?):Sketch(font){
    private val wireColors=intArrayOf(0x9ad8d3,0xf3a452,0xe18981,0xb79ce5,0x97bb75)
    private val flowers=intArrayOf(0xffcf7f,0xffebe4,0xfaab94,0xf9f1c3)
    private val teaColors=intArrayOf(0x9bba77,0xb15f40,0xd59992)
    private val extras=intArrayOf(0xffebba,0xf4a82e,0xd25850)
    fun paint(canvas:Canvas,game:Play){
        attach(canvas)
        when(game){
            is WireRun->wire(game)
            is MineRun->mine(game)
            is SailRun->sail(game)
            is ButterflyRun->butterflies(game)
            is TeaRun->tea(game)
            is CurlRun->curl(game)
        }
    }
    private fun wire(g:WireRun){
        rect(0f,0f,360f,360f,0x394b47)
        val u=336f/g.n
        for(i in g.tiles.indices){
            val x=12f+(i%g.n+.5f)*u;val y=12f+(i/g.n+.5f)*u
            val on=g.lit[i];val col=if(on)0xffcf6f else 0xb7af95
            place(x,y,u/100){
                rect(-48f,-46f,96f,96f,0x273937,13f)
                rect(-48f,-48f,96f,95f,if(on)0x6d7256 else 0x4c605b,13f)
                rect(-45f,-45f,90f,89f,if(on)0x89805e else 0x576c64,10f,1.1f)
                for(k in 0..3){
                    if(g.tiles[i] and (1 shl k)!=0){
                        stroke(0f,0f,0f,-50f,12f,0x394a41)
                        stroke(0f,0f,0f,-50f,7.11f,col)
                        stroke(-1.41f,0f,-1.41f,-50f,1.68f,if(on)0xffefb1 else 0xded4b6)
                    }else dot(0f,-38f,1.6f,0x384c45)
                    c.rotate(90f)
                }
                if(i==g.root){
                    dot(0f,0f,24f,0xa4502f);dot(0f,0f,18.8f,0xe08c3f)
                    spark(0f,0f,14f,0xffefaa)
                }else{
                    dot(0f,0f,16.2f,0x594b37)
                    dot(0f,0f,13.8f,col)
                    if(on){dot(0f,0f,9.77f,0xffed9a);dot(-2f,-2f,4.56f,0xfff6dc)}
                    else dot(-3f,-4f,3f,0xe0dbbd)
                }
            }
        }
    }
    private fun mine(g:MineRun){
        rect(0f,0f,360f,360f,0x443c4d)
        for(i in g.gems.indices){
            val x=i%6*56f+40f;val y=i/6*56f+40f
            rect(x-26f,y-26f,52f,52f,0x51495d,9f)
        }
        val t=1f-((g.time-g.lastDrop)*4.68f).coerceIn(0f,1f)
        for(i in g.gems.indices){
            val x=i%6*56f+40f;val y=i/6*56f+40f-g.falls[i]*56f*t*t
            val type=g.gems[i];val col=wireColors[type]
            if(i==g.hintIndex)rect(x-25f,y-25f,50f,50f,0xffe4a1,9f,2.6f)
            place(x,y){
                val n=when(type){0->6;1->4;2->5;3->7;else->8}
                for(j in 0 until n){
                    val a=TAU*j/n;val b=TAU*(j+1)/n
                    val u=sin(a)*21.4f;val v=-cos(a)*22.1f
                    val s=sin(b)*21.4f;val q=-cos(b)*22.1f
                    val tone=(.31f+.29f*cos(a+.51f)).coerceIn(.0f,1f)
                    triangle(0f,1f,u,v,s,q,mixColor(mixColor(col,0x473248,.4f),0xfff3c3,tone*.83f))
                    triangle(0f,-1f,u*.69f,v*.71f-1f,s*.69f,q*.71f-1f,col)
                }
                spark(-6f,-7f,5.68f,0xfff4e6)
            }
        }
    }


    private fun sail(g:SailRun){
        rect(0f,0f,360f,360f,0x56b1b4)
        for(i in 0..70){
            val y=(g.wake*.72f+67*i)%391f-16f
            val x=(i*133)%368f
            oval(x,y,(4+i%15).toFloat(),if(i%2==0)1.4f else 1f,if(i%2==0)0x90d1c8 else 0x49a9ae)
        }
        for(k in 0..1)for(i in 0..15){
            val y=(g.wake+i*28f)%448f-44f
            val x=360f*k+(2*k-1)*4f*cos(i*1.36f)
            dot(x,y,24f,0x9bd7c5);dot(x,y,19.4f,0xffdda1)
            if(i%2==0)dot(x,y,12.6f,0x79aa70)
        }
        for(p in g.pieces)if(p.live){
            place(p.x,p.y,rot=6f*sin(g.time*3.22f+p.x)){
                oval(0f,7f,24f,12f,0x36878e)
                when(p.kind){
                    0->{
                        rect(-18f,-12f,36f,25f,0xc67e42,4f)
                        rect(-18f,-14f,36f,24f,0xffefbf,4f)
                        triangle(-17f,-13f,17f,-13f,0f,2f,0xdda25b)
                        triangle(-17f,-14f,17f,-14f,0f,-1f,0xfff2d3)
                        dot(0f,0f,4.07f,0xce6447)
                        spark(14f,-16f,6.24f,0xffeda2)
                    }
                    1->{
                        oval(0f,7f,22.65f,12f,0xc8f6e2)
                        oval(0f,7f,20.04f,10.8f,0x555454)
                        triangle(-18f,6f,-6f,-20f,16f,6f,0x686866)
                        triangle(-18f,6f,-6f,-20f,-3f,6f,0xa89b7a)
                        triangle(-3f,6f,9f,-7f,18f,7f,0x8c8573)
                        stroke(-11f,-6f,-7f,-14f,1.76f,0xe4d2a2)
                    }
                    2->{
                        dot(0f,0f,13f,0xffead4,9f)
                        for(i in 0..3){stroke(0f,-17f,0f,-9f,6f,0xce5538);c.rotate(90f)}
                    }
                }
            }
        }
        if(g.moored){
            rect(103f,142f,154f,42f,0x266669,21f)
            label("拖动海面启航",180f,164f,0xfff7d9,17f,true)
            for(k in -1..1 step 2){
                val x=180f+k*75f
                stroke(x,276f,x-k*31f,276f,4f,0xfff5da)
                stroke(x,276f,x-k*10f,264f,4f,0xfff5da)
                stroke(x,276f,x-k*10f,288f,4f,0xfff5da)
            }
        }
        place(g.x,g.y,rot=(g.aim-g.x).coerceIn(-18f,18f)){
            for(k in -1..1 step 2)for(i in 0..2){
                val t=(i*.33f+g.time*1.71f)%1f
                oval(k*(14f+t*10),16f+t*36f,3f,10f*(1-t),0xb4e6d5)
            }
            if(g.shields>0||g.time<g.immune)dot(0f,0f,37f,0xffe68a,2.3f)
            oval(0f,5f,18.72f,31.1f,0x367f84)
            oval(0f,2f,16.1f,30f,0x8f4d31)
            oval(0f,0f,16f,29f,0xffdb8f)
            oval(0f,0f,12.5f,25.1f,0xbb7843)
            stroke(0f,-22f,0f,22f,3f,0x754530)
            triangle(-2f,-29f,-22f,11f,-2f,14f,0xffefc1)
            triangle(1f,-34f,24f,12f,1f,16f,0xed723f)
            triangle(2f,-12f,16f,-3f,2f,-4f,0xffc15e)
            dot(0f,-30f,2.34f,0xffdc69)
        }
    }
    private fun butterflies(g:ButterflyRun){
        rect(0f,0f,360f,360f,0xa3bf7f)
        oval(179f,177f,164f,154f,0xb6cb85)
        for(i in 0..54){
            val x=(i*109)%362f;val y=(i*53)%360f
            val a=sin(i*2.31f)*2.74f
            stroke(x,y,x+a+1f,y-7f,1.54f,0x90b474)
            stroke(x,y,x+a-4f,y-5f,1.5f,0x84a76b)
        }
        for(i in 0..87){
            val a=i*2.394f
            val x=180f+sin(a)*(166f+i%108f);val y=180f+cos(a)*(157f+i%77f)
            blossom(x,y,9f+i%8,flowers[i%4])
        }
        for(b in g.bugs){
            if(b.sleep>0f)continue
            oval(b.x+2.82f,b.y+12.1f,14.1f,5.43f,0x8ba967)
            if(b.species==g.wanted){
                dot(b.x,b.y,29f,0xffec98,3.02f)
                spark(b.x+22f,b.y-22f,9f,0xfff7cd)
            }
            butterfly(b.species,b.x,b.y,1.13f,.838f+.176f*sin(g.time*9.6f+b.a),18.93f*cos(g.time*2.2f+b.a))
        }
        val t=g.time-g.lastTap
        if(t<.35f){
            dot(g.trailX,g.trailY,19f+t*36f,0xfff9d3,2.6f)
            for(k in 0..6)spark(g.trailX+(23f+t*47f)*cos(k*.9f),g.trailY+(23f+t*47f)*sin(k*.9f),4f,0xffdb79)
        }
    }
    private fun tea(g:TeaRun){
        rect(0f,0f,360f,360f,0xeed8af)
        for(i in 0..16)stroke(i*23f,0f,i*23f,360f,1f,0xe1c79b)
        rect(12f,12f,336f,163f,0x577164,18f)
        rect(17f,17f,326f,153f,0xffefd3,14f,1.1f)
        portrait(g.guest,67f,79f,1.61f,g.pouring)
        rect(121f,26f,209f,41f,0xfff3da,14f)
        triangle(123f,43f,108f,57f,126f,55f,0xfff3da)
        label(g.title,225f,46f,0x5d3e28,15.2f,true)
        val glass=174f;val y=151f
        rect(glass-33f,y-72f,66f,75f,0xffedc2,11f)
        rect(glass-28f,y-67f,56f,65f,0xe8d5b3,7f)
        if(g.amount>0){
            val h=65*g.amount/100
            rect(glass-28f,y-h-2f,56f,h,teaColors[g.base],5f)
            oval(glass,y-h-1f,27.8f,3.31f,0xfffcce)
        }
        val line=y-2-g.target*.65f
        rect(218f,y-67f,23f,65f,0xffefc9,6f)
        rect(218f,line-g.tolerance*.65f,23f,g.tolerance*1.3f,0x92c759,3f)
        stroke(glass-32f,line,239f,line,1.65f,0x46814c)
        val top=y-2-g.amount*.65f
        triangle(237f,top,247f,top-5f,247f,top+5f,0xf0a350)
        label(if(g.pouring)"${g.amount.roundToInt()}%" else "绿区",287f,106f,0xffefc6,14f,true)
        label("${g.target-g.tolerance}–${g.target+g.tolerance}%",287f,133f,0xfff4d7,12f)
        label("第 ${g.served+1} 位",67f,141f,0xffedcc,13f)
        for(j in 0..1)for(i in 0..2){
            val x=14f+i*112f;val v=186f+58f*j
            val selected=if(j==0)i==g.chosen else i==g.topping
            rect(x,v,108f,50f,if(selected)0x527667 else 0xffefd5,13f)
            dot(x+23f,v+25f,10f,if(j==0)teaColors[i]else extras[i])
            dot(x+23f,v+25f,10.4f,0xb38464,1.2f)
            label(if(j==0)teaBases[i]else teaToppings[i],x+65f,v+25f,if(selected)0xfff4dd else 0x664a31,16f,true)
        }
        rect(14f,304f,332f,45f,if(g.pouring)0x416858 else 0xa25236,14f)
        label(if(g.pouring)"到绿区时松手" else "按住倒茶",180f,326f,0xffefd6,16f,true)
    }
    private fun curl(g:CurlRun){
        rect(0f,0f,360f,360f,0xb1d4dd)
        for(i in 0..22)stroke(i*53%315f,(i*37)%360f,i*53%315f+39f,(i*37)%360f-10f,1f,0xc7e2e7)
        for(k in 0..1){
            rect(k*351f,0f,9f,360f,0x61879b)
            for(j in 0..12)rect(k*351f,33f*j,9f,18f,0xfff7df)
        }
        stroke(0f,g.sy,360f,g.sy,1.76f,0x7bacba)
        stroke(g.cx,0f,g.cx,179f,1.4f,0x86b7c5)
        dot(g.cx,g.cy,76f,0x5286ac)
        dot(g.cx,g.cy,56f,0xf5f4dd)
        dot(g.cx,g.cy,36f,0xd66d51)
        dot(g.cx,g.cy,16f,0xffefd2)
        dot(g.cx,g.cy,4f,0xaf5036)
        if(!g.easy){
            dot(g.obstacleX,g.obstacleY+4f,19f,0x43698a)
            dot(g.obstacleX,g.obstacleY,19f,0x7eb2cd)
            dot(g.obstacleX,g.obstacleY,11f,0xe6f5f6,3f)
        }
        if(g.dragging){
            val len=hypot(g.dx,g.dy)
            val d=25f*len*len/(2*g.drag)
            for(i in 1..if(g.easy)18 else 8){
                val ratio=i/18f*d/len.coerceAtLeast(1f)
                dot(g.x+g.dx*ratio,g.y+g.dy*ratio,if(i==18)11.71f else 2.37f,0x3a6463,if(i==18)1.77f else 0f)
            }
            stroke(g.x,g.y,g.x-g.dx,g.y-g.dy,5.3f,0x598684)
            dot(g.x-g.dx,g.y-g.dy,11.4f,0x3d6d6b)
        }
        dot(g.x,g.y+4f,16.77f,0x597f93)
        dot(g.x,g.y,16.25f,0x635c5b)
        dot(g.x,g.y,12.77f,0xf09e42)
        rect(g.x-8f,g.y-4f,16f,6.38f,0xffecac,3f)
        if(!g.dragging&&!g.gliding&&g.arrived<0){
            val y=308f+4f*sin(g.time*3f)
            stroke(180f,281f,180f,y,2.53f,0x447180)
            stroke(172f,y-8f,180f,y,2.47f,0x447180)
            stroke(188f,y-8f,180f,y,2.47f,0x447180)
        }
        if(g.dragging)label("力度  ${(hypot(g.dx,g.dy)/83f*100).roundToInt()}%",64f,324f,0x355363,14.2f,true)
    }
}

