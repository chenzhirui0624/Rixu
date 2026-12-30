@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.io.File

import android.os.SystemClock
import kotlin.math.*
import kotlin.random.Random

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.graphics.Path as ArtPath

internal val shortPlaces=listOf("花溪小院","窗边木屋","睡莲湖","风车菜园","星灯学院","萤火林道","风铃广场","橘帆海湾","蜜糖花田","琥珀矿洞","云上茶屋","初雪驿站")
internal val worldPins=listOf(124f to 191f,42f to 199f,66f to 265f,177f to 267f,59f to 112f,152f to 107f,
    209f to 180f,306f to 223f,262f to 115f,171f to 35f,297f to 46f,52f to 39f)
private val roads=listOf(0 to 1,0 to 2,0 to 3,0 to 4,0 to 5,0 to 6,2 to 7,3 to 8,4 to 9,5 to 10,6 to 7,6 to 8,8 to 9,9 to 10,10 to 11)
internal class MapArt(type:android.graphics.Typeface?):Sketch(type){
    private fun land(x:Float,y:Float,w:Float,h:Float,col:Int){
        oval(x,y+3f,w+5f,h+5f,0x97d0c8)
        oval(x,y+2f,w+2f,h+1.6f,0xe0b575)
        oval(x,y,w+2f,h+1f,0xffdfa7)
        oval(x,y-1f,w,h,col)
    }
    fun miniTree(x:Float,y:Float,scale:Float,snow:Boolean=false){
        place(x,y,scale){
            rect(-1.7f,-5f,3.4f,9f,0x936849,1f)
            triangle(-9f,-3f,9f,-3f,0f,-21f,0x47765b)
            triangle(-7f,-9f,7f,-9f,0f,-24f,if(snow)0xfdf9e8 else 0x6b9460)
        }
    }
    fun marker(id:Int,x:Float,y:Float,scale:Float=1f){
        place(x,y,scale){
            oval(0f,10f,26f,5f,if(id==2||id==7)0x6caaa0 else 0x94a368)
            when(id){
                0,1,10->{
                    for(k in -1..1 step 2)miniTree(k*18f,7f,.84f)
                    val col=if(id==10)0x477c6e else if(id==1)0xad663e else 0xca6944
                    rect(-14f,-7f,28f,17f,0xf9dc9b,2f)
                    rect(7f,-18f,4.73f,9f,0x996042)
                    triangle(-19f,-5f,0f,-21f,19f,-5f,col)
                    rect(-4f,0f,8f,10f,0x637b58,2.1f)
                    for(k in -1..1 step 2)rect(k*9f-2f,-1f,4f,5f,0xae6b43,1f)
                    if(id==10){stroke(-21f,-6f,21f,-6f,3f,col);for(k in -1..1 step 2)dot(k*15f,-2f,3f,0xe97c45)}
                    if(id==0)blossom(-17f,8f,5f)
                }
                2,7->{
                    oval(0f,6f,25f,6.1f,0x499fa4)
                    stroke(-8f,9f,16f,9f,1.3f,0xc0e7da)
                    rect(-15f,1f,30f,6f,0x985233,3f)
                    stroke(0f,-21f,0f,1f,1.75f,0x72533b)
                    triangle(-2f,-18f,-2f,-1f,-15f,-1f,0xfff5d0)
                    triangle(2f,-21f,2f,-1f,15f,-1f,if(id==7)0xe17538 else 0xf9cd63)
                    if(id==7){
                        rect(17f,-14f,7f,20f,0xffe4c4,1.8f)
                        rect(17f,-8f,7f,5f,0xd65339)
                        triangle(14f,-13f,27f,-13f,20.5f,-20f,0xc55f39)
                    }else for(k in 0..2)oval(-19f+k*4.4f,7f+k,4.8f,2.33f,0x62904d)
                }
                3->{
                    for(k in 0..2){rect(-25f,-3f+k*5f,26f,4.6f,if(k%2==1)0xa3763d else 0xbd914e,2f)
                        for(j in 0..3)dot(-22f+j*6f,k*5f-2f,2.11f,if(k==1)0x518450 else 0xf6c257)}
                    rect(4f,-8f,15f,19f,0xffedc4,2f)
                    triangle(1f,-7f,22f,-7f,11f,-21f,0xbe6440)
                    place(10f,-6f,rot=26f){
                        for(i in 0..3){rect(-2f,-14f,4.1f,13f,0x935234,1f);c.rotate(90f)}
                        dot(0f,0f,3.1f,0xffdf8d)
                    }
                }
                4->{
                    for(k in -1..1){
                        val h=if(k==0)21f else 13f
                        rect(k*12f-6f,9f-h,12f,h,0xb195ad,1f)
                        triangle(k*12f-8f,10f-h,k*12f+8f,10f-h,k*12f, -2f-h,0x544773)
                        rect(k*12f-1.9f,12f-h,3.8f,5f,0xffe985,2f)
                    }
                    spark(12f,-18f,6f,0xffef9a)
                }
                5,11->{
                    if(id==11){
                        triangle(-21f,8f,0f,-22f,23f,8f,0x78a6b3)
                        triangle(-9f,-9f,0f,-22f,9f,-9f,0xffffff)
                    }
                    for(i in -2..2)if(i!=0||id==5)miniTree(i*8.96f,7f+abs(i)*1.6f,1.113f-.166f*abs(i),id==11)
                    if(id==5)for(k in -1..1)spark(k*15f,k*6f,4f,0xffea8a)
                }
                6->{
                    rect(-9f,-12f,18f,22f,0xfbd992,1.4f)
                    triangle(-12f,-12f,0f,-24f,12f,-12f,0x477b6c)
                    dot(0f,-5f,5f,0xb2713d);dot(0f,-5f,4f,0xfff3c8)
                    stroke(0f,-5f,1.84f,-7.3f,1.24f,0x583528)
                    for(k in -1..1 step 2){
                        rect(k*16f-6f,0f,12f,10f,0xc48756)
                        for(j in -1..1)rect(k*16f+j*5f-2f,-2f,5f,5f,if(j==0)0xffecd4 else 0xdb6c45,1f)
                    }
                }
                8->{
                    for(i in -2..2){
                        val h=if(i%2==0)6f else 0f
                        stroke(i*9f,8f,i*9f,-h,2.47f,0x587f47)
                        blossom(i*9f,-2f-h,7.2f,if(i%2==0)0xffe08c else 0xfff9dc)
                    }
                    butterfly(8,9f,-14f,.38f)
                }
                9->{
                    triangle(-23f,9f,-9f,-16f,7f,9f,0x736070)
                    triangle(-15f,9f,6f,-22f,24f,9f,0x9a7573)
                    rect(-8f,-5f,17f,14f,0x584553,5f)
                    triangle(9f,9f,14f,-6f,19f,9f,0x63b6c8)
                    spark(18f,-5f,5f,0xffdf9d)
                }
            }
        }
    }
    fun town(p:Pet,selection:Int,focus:Int){
        rect(0f,0f,360f,314f,0xbce1d6)
        for(i in 0..58){
            val x=i*89%356f;val y=i*163%309f
            stroke(x,y,x+7f,y,1.51f,0xf0f3d4)
            stroke(x-4,y+3.6f,x+2f,y+3.6f,1.3f,0xd4ecd7)
        }
        land(164f,143f,134f,102f,0xb8c884)
        land(123f,181f,109f,80f,0xc5d78a)
        land(92f,85f,69f,54f,0xacbe83)
        land(245f,110f,66f,64f,0xc4d997)
        for((i,v) in worldPins.withIndex()){
            val color=when(i){11->0xe3efea;9->0xb4a39e;8->0xd3d989;7,2->0xf3cc88;else->0xc1d68f}
            if(i!=0&&i !in 4..6)land(v.first,v.second+6f,if(i==2||i==7)43f else 46f,if(i==3)29f else 32f,color)
        }
        for((i,j) in roads){
            val a=worldPins[i];val b=worldPins[j]
            val count=(hypot(a.first-b.first,a.second-b.second)/7).toInt()
            for(k in 1 until count){
                val t=k.toFloat()/count
                dot(mix(a.first,b.first,t)+3.61f*sin(PI*t),mix(a.second,b.second,t)+4.61f*sin(PI*t),1.93f,0xfff1b4)
            }
        }
        for(i in 0..11){
            val (x,y)=worldPins[i]
            if(selection==i)dot(x,y-1f,26.1f,0xfff0b2,3.6f)
            marker(i,x,y)
            val now=i==p.scene
            val col=if(now)0x386957 else if(selection==i)0x934f35 else 0xfff4d5
            val w=if(i==2)54f else 65f
            rect(x-w/2,y+12f,w,20.8f,col,8.67f)
            label(shortPlaces[i],x,y+22.1f,if(now||selection==i)0xfff5d7 else 0x4f4930,12.6f,true)
            if(i in p.town.stamps){
                dot(x-w/2+2.5f,y+11f,4.62f,0xa14b34)
                dot(x-w/2+2.5f,y+11f,2.34f,0xffdf94)
            }
            if(now||i==focus){
                val q=x+22f;val t=y-14f
                dot(q,t,10.5f,0xfff6dc)
                dot(q,t,8.42f,if(i==focus)0xbf5e36 else 0x477455)
                if(i==focus)spark(q,t,6.17f,0xffe781)
                else{triangle(q,t-5f,q-4f,t+4f,q+4f,t+4f,0xffefce)}
            }
        }
    }


    fun local(g:Outing,p:Pet,i:Int,selected:Int){
        val at=g.pad.pose
        val sea=i==2||i==7
        val sand=if(i==7)0xf7d79d else if(i==11)0xe6efe8 else if(i==9)0xb3a5b6 else 0xd7ddac
        rect(0f,0f,360f,314f,0xb4cfba)
        rect(36f,13f,288f,288f,sand,38f)
        if(sea){
            val h=if(i==2)174f else 164f
            rect(0f,0f,360f,h,0x8dcdc9,7f)
            rect(158f,h-(if(i==2)59f else 83f),44f,if(i==2)70f else 94f,0xdbac72,6f)
        }
        fun x(a:Float)=180f+a*15.77f
        fun z(b:Float)=157f+b*15.77f
        for(s in obstacles[i]){
            val color=if(i==9)0x918597 else 0xadc390
            if(s.round)oval(x(s.x),z(s.z),s.halfX*11f,s.halfZ*11f,color)
            else rect(x(s.x)-s.halfX*12f,z(s.z)-s.halfZ*12f,s.halfX*24f,s.halfZ*24f,color,5.47f)
        }
        val target=sites[i][selected]
        val sx=if(i==at.area)at.x else places[i].spawnX
        val sz=if(i==at.area)at.z else places[i].spawnZ
        var q=x(sx);var v=z(sz)
        val route=target.routeFrom(i,sx,sz)
        for(pt in route){
            stroke(q,v,x(pt.x),z(pt.z),4.26f,0xfff7d5)
            stroke(q,v,x(pt.x),z(pt.z),2f,0xbb7643)
            q=x(pt.x);v=z(pt.z)
        }
        for((j,site) in sites[i].withIndex()){
            val a=x(site.x);val b=z(site.z)
            val local=site.key.startsWith("local")
            val color=when{j==selected->0xa14d32;local->0x735184;site.key.startsWith("stamp")->0xc17830;site.target>=0->0x467a86;else->0x476750}
            dot(a,b,if(selected==j)14f else 10.54f,0xfff1d5)
            dot(a,b,if(selected==j)11.42f else 9f,color)
            label((j+1).toString(),a,b,0xfff9da,11f,true)
        }
        if(i==at.area){
            place(x(at.x),z(at.z),rot=-at.yaw*180f/PI){
                dot(0f,0f,9.22f,0xfffcdb);dot(0f,0f,6.83f,0x2e5a86)
                triangle(-4.4f,6f,4.4f,6f,0f,13f,0x2e5a86)
            }
        }
        label("北",335f,24f,0x3d5e55,12f,true)
    }
}
@Composable internal fun TownMap(g:Outing){
    val p=book.pet;val i=g.viewed.coerceIn(0,places.lastIndex)
    val here=p.scene==i
    val next=p.following(g.date)?.line?.next(p)?.spot?.let{p.spot(it)}
    var local by remember{mutableStateOf(false)}
    var picked by remember(i){mutableIntStateOf(if(next?.first==i)sites[i].indexOf(next.second).coerceAtLeast(0)else 0)}
    val font=gameFont();val art=remember(font){MapArt(font)}
    val site=sites[i][picked]
    Choices(listOf("花溪全图","地点详情"),if(local)1 else 0){local=it==1}
    Gap(11)
    Canvas(Modifier.fillMaxWidth().aspectRatio(360f/314f).clip(RoundedCornerShape(21.dp)).semantics{contentDescription=if(local)"${places[i].name}互动点和路线" else "花溪十二处旅行地图"}.pointerInput(local,i){
        detectTapGestures{tap->
            val x=tap.x*360f/size.width;val y=tap.y*314f/size.height
            if(!local){
                val hit=worldPins.indices.minByOrNull{j->hypot(x-worldPins[j].first,y-8f-worldPins[j].second)}?:0
                if(hypot(x-worldPins[hit].first,y-8f-worldPins[hit].second)<44f)g.viewed=hit
            }else{
                picked=sites[i].indices.minByOrNull{j->hypot(x-180f-sites[i][j].x*15.77f,y-157f-sites[i][j].z*15.77f)}?:0
            }
        }
    }){
        val c=drawContext.canvas.nativeCanvas
        c.save();c.scale(size.width/360,size.height/314)
        art.attach(c)
        if(local)art.local(g,p,i,picked)else art.town(p,i,next?.first?:-1)
        c.restore()
    }
    Gap(9)
    if(!local)Hint("绿色为当前位置，星标为任务地点，小圆章表示已盖章。")
    else Hint(if(here)"蓝点是你，点编号预览路线。也可以在下方选地点。"else"路线从抵达点出发，点编号查看目的地。")
    Gap(11)
    Row(verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Txt(places[i].name+if(here)"  ·  在这里"else"",size=19,serif=true)
            Hint(if(local)site.label else places[i].sub)
        }
        Space(6)
        Inline(if(local)"出发"else if(here)"看路线" else "前往"){
            when{local->g.travel(i,site);here->local=true;else->g.changeArea(i)}
        }
    }
    Gap(8)
    if(!local){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
            Primary("查看 ${sites[i].size} 个互动点",Modifier.weight(1f),outline=true){local=true}
            if(i>=6)Primary("找"+locals[i-6].name,Modifier.weight(1f)){g.walkTo("local"+(i-6))}
        }
        if(next!=null&&i!=next.first)Line("查看任务地点",places[next.first].name+" · "+next.second.label,R.drawable.ic_flag){g.viewed=next.first;local=true}
        Label("旅行清单","去过 ${p.visited.size} / 12 处")
        places.forEachIndexed{j,d->Line(d.name,d.sub,areaIcons[j],when{j==p.scene->"在这里";j !in p.visited->"未去过";j in p.town.stamps->"已盖章";else->""}){if(j==p.scene){g.viewed=j;local=true}else g.changeArea(j)}}
    }else{
        FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            for((j,item) in sites[i].withIndex()){
                Pick("${j+1}  "+item.label,picked==j){picked=j}
            }
        }
        Gap();Primary("带我去 · "+site.label){g.travel(i,site)}
        Gap(8);Hint("拖动画面转向，双指缩放。动一下摇杆即可取消自动走路。")
    }
}

