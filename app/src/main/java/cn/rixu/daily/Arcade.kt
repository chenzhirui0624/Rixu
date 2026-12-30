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

internal val arcadeCopy=listOf(
    "旋转铜线，点亮整面灯墙" to "灯芯草、星尘",
    "迎着海风收信，避开礁石" to "海玻璃、贝壳、虾饵",
    "记下翅膀的花纹，轻轻放走" to "蝴蝶图鉴、花瓣、蜂蜜",
    "敲开成片的矿石，积攒爆破" to "赤铜、星石",
    "为客人配茶，倒到合适的水位" to "茶叶、蜂蜜茶",
    "控制角度与力度，瞄准圆心" to "羊毛、松果"
)
private val arcadeLimits=listOf(
    "转动次数有限，提示限两次","礁石会撞坏船身，护盾能抵挡一次","36 秒内完成目标，其中 4 只要有金圈",
    "颜色更多，目标分更高","65 秒内交付 5 杯，绿区更窄","5 次投掷，避开挡路的冰柱"
)
internal fun modeLabel(easy:Boolean)=if(easy)"慢游" else "挑战"
@Composable internal fun gameFont():android.graphics.Typeface?{
    val ctx=LocalContext.current;val system=book.config.systemFont
    return remember(ctx,system){if(system)null else runCatching{ctx.resources.getFont(R.font.ink)}.getOrNull()}
}
@Composable internal fun RoundCard(g:Outing,key:String){
    val p=book.pet;val id=gameSpots.values.indexOf(key)
    val name=gameSpots.keys.elementAt(id)
    val preferred=book.config.calmPlay
    var easy by remember(key){mutableStateOf(preferred)}
    val preview=remember(key,easy){p.newRun(key,easy)}
    val renderer=gameFont()
    val art=remember(renderer){PlayArt(renderer)}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Canvas(Modifier.size(96.dp).clip(RoundedCornerShape(19.dp))){
            val canvas=drawContext.canvas.nativeCanvas
            canvas.save();canvas.scale(size.width/360,size.height/360);art.paint(canvas,preview);canvas.restore()
        }
        Space(14)
        Column(Modifier.weight(1f)){
            Txt(arcadeCopy[id].first,size=16,bold=true)
            Gap(5);Hint("可获得"+arcadeCopy[id].second)
            Gap(5);Txt("完成 ${p.stat("完成"+name)} 次  ·  难度 ${preview.rank+1}",size=13,color=pens.rust)
        }
    }
    Gap(16)
    Choices(listOf("慢游","挑战"),if(easy)0 else 1){easy=it==0}
    Gap()
    Hint(preview.advice())
    if(!easy){Gap(3);Hint(arcadeLimits[id],color=pens.rust)}
    Gap(8)
    val high=p.town.best[preview.recordKey]?:0
    Hint(modeLabel(easy)+"最高分  "+if(high>0)high.toString()else "还没有记录")
    Gap(17)
    Primary("开始"+modeLabel(easy),icon=R.drawable.ic_player_play){g.playRun(key,easy)}
}
internal fun Outing.playRun(key:String,relaxed:Boolean){
    runKey=key;current=pad.pet.newRun(key,relaxed);round++
    pad.push("halt");pad.joystick(0f,0f);menu="round"
}
@Composable internal fun BoxScope.Arcade(g:Outing){
    val run=g.current?:return
    key(run){
        val active=ui.active
        var pause by remember{mutableStateOf(false)}
        val pulse=remember{mutableIntStateOf(0)}
        var stats by remember{mutableStateOf(run.goal())}
        var text by remember{mutableStateOf(run.hint)}
        var settled by remember{mutableStateOf(false)}
        var acknowledged by remember{mutableIntStateOf(run.ping)}
        val font=gameFont();val painter=remember(font){PlayArt(font)}
        val lastRecord=remember{bookScore(g,run.recordKey)}
        var action by remember{mutableStateOf("")}
        fun refresh(){
            pulse.intValue++
            if(acknowledged!=run.ping){g.sensor++;acknowledged=run.ping;g.effect(if(run is WireRun||run is CurlRun)Cue.LATCH else Cue.POP)}
            if(run.state!=0&&!settled){
                settled=true
                val snap=run
                g.pet{it.scoreRun(snap)}
            }
            stats=run.goal()
            text=run.hint
            action=when(run){
                is WireRun->if(run.easy)"帮我转一格"else"提示  ${2-run.assists}"
                is MineRun->if(run.armed)"取消爆破"else"爆破  ${run.blasts}"
                else->""
            }
        }
        fun close(){
            g.current=null;g.dismiss()
        }
        BackHandler{if(settled)close()else pause=!pause}
        val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
        DisposableEffect(owner,run){
            val observer=androidx.lifecycle.LifecycleEventObserver{_,event->
                if(event==androidx.lifecycle.Lifecycle.Event.ON_PAUSE&&run.state==0){
                    run.cancel();pause=true
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose{owner.lifecycle.removeObserver(observer)}
        }
        LaunchedEffect(active,pause,run){
            refresh()
            if(!active||pause){run.cancel();return@LaunchedEffect}
            var last=0L;var statusAt=0L
            while(run.state==0){
                if(!run.animated())delay(84)
                withFrameNanos{stamp->
                    if(last>0L)run.tick(((stamp-last)*.000000001f).coerceAtMost(.08f))
                    last=stamp
                    if(run.state!=0||statusAt==0L||stamp-statusAt>=120_000_000L||acknowledged!=run.ping){
                        statusAt=stamp;refresh()
                    }else if(run.animated())pulse.intValue++
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xcc202b27)).clickable(
            interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){},
            contentAlignment=Alignment.Center){
            val wide=maxWidth>maxHeight*1.12f
            val edge=(if(wide)minOf(maxHeight-36.dp,maxWidth*.51f) else minOf(maxWidth-36.dp,maxHeight-250.dp)).coerceIn(174.dp,452.dp)
            val board:@Composable ()->Unit={
                Canvas(Modifier.size(edge).clip(RoundedCornerShape(22.dp))
                    .semantics{contentDescription=run.name+"游戏区"}
                    .pointerInput(run,pause,active,settled){
                        if(!active||pause||settled)return@pointerInput
                        awaitEachGesture{
                            val first=awaitFirstDown(false)
                            val ratio=360f/size.width
                            first.consume()
                            run.down(first.position.x*ratio,first.position.y*ratio)
                            refresh()
                            if(run.state==0){
                                try{
                                    while(true){
                                        val item=awaitPointerEvent().changes.firstOrNull{it.id==first.id}?:break
                                        val x=item.position.x*ratio;val y=item.position.y*ratio;item.consume()
                                        if(!item.pressed){run.up(x,y);refresh();break}
                                        run.move(x,y);pulse.intValue++
                                    }
                                }finally{run.cancel();pulse.intValue++}
                            }
                        }
                    }){
                    pulse.intValue
                    val native=drawContext.canvas.nativeCanvas
                    native.save();native.scale(size.width/360f,size.height/360f);painter.paint(native,run);native.restore()
                }
            }
            val controls:@Composable ()->Unit={
                Column(Modifier.fillMaxWidth()){
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Txt(run.name,Modifier.weight(1f),21,serif=true)
                        Txt("${run.points} 分",size=15,color=pens.rust,bold=true)
                        Tool(R.drawable.ic_player_pause,"暂停游戏",Modifier.size(40.dp)){pause=true}
                    }
                    Txt(stats,size=14,color=pens.olive,bold=true)
                    Gap(11)
                    if(!wide)Box(Modifier.align(Alignment.CenterHorizontally)){board()}
                    Gap(10);Txt(text,Modifier.fillMaxWidth().heightIn(min=44.dp),14,color=pens.soft,lines=3)
                    if(run is WireRun||run is MineRun){
                        Gap(6)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            if(run is MineRun)Inline("找一组",Modifier.weight(1f)){
                                run.hintIndex=run.best();run.tell("试试金色边框的那一组");refresh()
                            }else Hint("棋盘 ${(run as WireRun).n} × ${run.n}",Modifier.weight(1f))
                            Inline(action,enabled=when(run){is MineRun->run.blasts>0;is WireRun->run.easy||run.assists<2;else->true}){
                                if(run is WireRun)run.assist()
                                if(run is MineRun)run.armed=!run.armed
                                refresh()
                            }
                        }
                    }
                }
            }
            val shape=RoundedCornerShape(26.dp)
            if(settled||pause){
                Column(Modifier.widthIn(max=406.dp).padding(18.dp).background(pens.paper,shape)
                    .verticalScroll(rememberScrollState()).padding(21.dp)){
                    val won=run.state==1
                    Txt(if(!settled)"暂停一下"else if(won)"${run.name}完成了" else "下次再试试",size=24,serif=true)
                    Gap(10)
                    Txt(modeLabel(run.easy)+"  ·  ${run.points} 分  ·  "+if(run.points>lastRecord&&settled)"个人新纪录" else "最高 $lastRecord 分",size=15,color=pens.rust,bold=true)
                    Gap(13)
                    if(settled){
                        if(run.points>0){
                            val money=(if(won)if(run.easy)4 else 8 else 1)+run.bonus
                            Txt("铜币 +$money"+run.prize.entries.joinToString(""){"  ·  ${it.key} ×${it.value}"},size=15)
                            if(run.notes.isNotEmpty()){Gap(8);Hint("记录了 "+run.notes.joinToString("、"))}
                        }
                        if(!won){Gap(8);Hint(run.advice())}
                        Gap(18)
                        Primary("再来一局"){g.playRun(g.runKey,run.easy)}
                        Gap(8);Buttons("切换难度","回到小镇",{g.menu=g.runKey;g.current=null},{close()})
                    }else{
                        Hint(run.advice());Gap(18)
                        Primary("继续玩"){pause=false};Gap(9)
                        Inline("离开本局",Modifier.align(Alignment.CenterHorizontally)){close()}
                    }
                }
            }else if(wide){
                Row(Modifier.widthIn(max=860.dp).padding(8.dp).background(pens.paper,shape).padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                    board();Space(17)
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState())){controls()}
                }
            }else{
                Column(Modifier.widthIn(max=488.dp).padding(6.dp).background(pens.paper,shape)
                    .verticalScroll(rememberScrollState()).padding(12.dp,10.dp,12.dp,14.dp)){controls()}
            }
        }
    }
}
private fun bookScore(g:Outing,key:String)=g.pad.pet.town.best[key]?:0

