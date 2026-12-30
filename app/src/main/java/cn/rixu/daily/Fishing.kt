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
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.*
import kotlin.random.Random

internal class FishingRound(val roll:Int=Random.nextInt(100),val waiting:Int=Random.nextInt(1400,3950),
    val region:Int=0,val rod:Int=0,val companion:Boolean=false,val easy:Boolean=false){
    var stage by mutableIntStateOf(0)
    var tension by mutableFloatStateOf(.45f)
    var progress by mutableFloatStateOf(.14f)
    var reeling by mutableStateOf(false)
    var bite by mutableFloatStateOf(0f)
    var size by mutableIntStateOf(0)
    var reason by mutableStateOf("")
    var bait by mutableStateOf(false)
    val speciesIndex:Int get(){
        val rare=(if(bait)8 else 0)+(if(rod>=3)5 else 0)
        return region.coerceIn(0,2)*5+when{roll<37-rare->0;roll<64-rare->1;roll<83-rare->2;roll<94-rare->3;else->4}
    }
    val greenStart get()=.25f-(if(rod>=2).049f else 0f)-(if(easy).061f else 0f)
    val greenEnd get()=.799f+(if(rod>=2).046f else 0f)+(if(easy).034f else 0f)
    val reelSpeed get()=.249f*(1f+rod*.12f+if(companion).12f else 0f)
    var remaining=waiting.toFloat()
    var biteLeft=if(easy)5200f else 2500f
    private var tick=0f
    private var zero=0f
    private var high=0f
    fun cast(){if(stage==0)stage=1}
    fun hook(){when(stage){1->{stage=5;reason="提竿早了，等浮漂沉下去。"};2->stage=3}}
    fun update(dt:Float){
        if(stage!=3)return
        tick+=dt
        val force=if(easy)if(reeling).267f else -.17f else if(reeling).444f else -.308f
        tension=(tension+dt*(force+.108f*sin(tick*5f+roll))).coerceIn(0f,1f)
        val good=tension in greenStart..greenEnd
        progress=(progress+dt*(if(good) reelSpeed else -.107f)).coerceIn(0f,1f)
        high=if(tension>.88f)high+dt else 0f
        zero=if(tension<.12f)zero+dt else 0f
        when{
            progress>=1f->{size=Random.nextInt(14,37)+(speciesIndex%5)*6+region*9;stage=4}
            zero>(if(easy)1.68f else .79f)->{reason="线松了，下次多收一点。";stage=5}
            high>(if(easy)1.68f else .79f)->{reason="鱼线太紧，记得松开手。";stage=5}
            tick>21f->{reason="鱼游远了，下次换个节奏试试。";stage=5}
        }
    }
}
@Composable internal fun BoxScope.Fishing(g:Outing){
    var session by remember{mutableIntStateOf(0)}
    val p=book.pet
    val region=when(p.scene){7->1;11->2;else->0}
    val easy=book.config.calmPlay
    val state=remember(session){FishingRound(region=region,rod=p.skill("鱼竿"),companion=p.town.buddy==1,easy=easy)}
    val s=ui
    DisposableEffect(Unit){
        g.pad.play="fish";g.pad.push("angling")
        onDispose{g.pad.play="";g.pad.floatUp=false;g.pad.fishStage=-1;g.pad.push("reset")}
    }
    SideEffect{g.pad.fishStage=state.stage}
    LaunchedEffect(state,state.stage,s.active){
        if(!s.active){state.reeling=false;return@LaunchedEffect}
        when(state.stage){
            1->{
                var at=SystemClock.elapsedRealtime()
                while(state.stage==1&&state.remaining>0f){
                    delay(45)
                    val next=SystemClock.elapsedRealtime()
                    state.remaining-=(next-at).toFloat();at=next
                }
                if(state.stage==1){g.pad.floatUp=true;g.sensor++;g.effect(Cue.POP);state.stage=2}
            }
            2->{
                var at=SystemClock.elapsedRealtime()
                while(state.stage==2&&state.biteLeft>0f){
                    delay(35)
                    val next=SystemClock.elapsedRealtime()
                    state.biteLeft-=(next-at).toFloat();at=next
                    state.bite=state.biteLeft/(if(state.easy)5200f else 2500f)
                }
                if(state.stage==2){state.reason="晚了一点，鱼已经游远了。";state.stage=5}
            }
            3->{
                var last=SystemClock.elapsedRealtime()
                while(state.stage==3){
                    delay(28)
                    val current=SystemClock.elapsedRealtime()
                    state.update(((current-last)*.001f).coerceAtMost(.11f));last=current
                    g.pad.tug=state.tension
                    if(state.stage==4){
                        g.pet{it.recordFish(state.speciesIndex,state.size)}
                        g.sensor++;g.effect(Cue.SPLASH);g.pad.floatUp=false;g.pad.push("jump",.94f)
                    }
                }
            }
            5->g.pad.floatUp=false
        }
    }
    Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(15.dp).shadow(5.dp,RoundedCornerShape(23.dp))
        .background(pens.paper.copy(.98f),RoundedCornerShape(23.dp)).padding(19.dp,11.dp,19.dp,18.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Glyph(R.drawable.ic_fish_hook,21)
            Space()
            Txt(when(state.stage){0->listOf("睡莲湖垂钓","橘帆海钓","雪原冰钓")[region];1->"浮漂在轻轻晃";2->"咬钩了，快提竿！";3->"把力度留在绿区";4->"钓到了！";else->"鱼溜走了"},
                Modifier.weight(1f),20,if(state.stage==2)pens.rust else pens.ink,serif=true)
            key(state.stage,session){Tool(R.drawable.ic_x,"收起鱼竿"){g.dismiss()}}
        }
        when(state.stage){
            0->{
                Hint("等浮漂下沉再提竿。按住收线，松手放线，保持在绿区就能钓起来。")
                Gap(7);Hint(modeLabel(state.easy)+"  ·  鱼竿 Lv.${state.rod}"+if(state.companion)"  ·  泡芙帮你收线"else"")
                if(p.count("虾饵")>0)Flag("用虾饵（剩 ${p.count("虾饵")} 份）",state.bait,"每次抛竿消耗一份，增加遇到稀有鱼的机会。"){state.bait=it}
                else Inline("去杂货铺买虾饵"){g.show("shop")}
                Gap(8);Primary("抛竿",icon=R.drawable.ic_fish_hook){
                    if(state.stage==0){
                        if(state.bait)g.pet{if(it.count("虾饵")>0)it.inc("虾饵",-1)else it}
                        state.cast();g.effect(Cue.SPLASH)
                    }
                }
            }
            1,2->{
                if(state.stage==2)LinearProgressIndicator(progress={state.bite.coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth(),color=pens.rust)
                else Hint("看到咬钩提示再点。")
                Gap(13);Primary("提竿",hot=state.stage==2){state.hook()}
            }
            3->{
                val p=pens
                Hint("按住向右收，松手向左放。")
                Gap(9)
                Canvas(Modifier.fillMaxWidth().height(27.dp)){
                    val y=size.height*.5f
                    drawLine(p.rule,Offset(0f,y),Offset(size.width,y),strokeWidth=11.dp.toPx())
                    drawLine(Color(0xff859451),Offset(size.width*state.greenStart,y),Offset(size.width*state.greenEnd,y),strokeWidth=11.dp.toPx())
                    val center=Offset(size.width*state.tension,y)
                    drawCircle(p.ink,9.dp.toPx(),center)
                    drawCircle(p.paper,6.dp.toPx(),center)
                }
                Gap(6);LinearProgressIndicator(progress={state.progress},modifier=Modifier.fillMaxWidth().height(5.dp))
                Gap(15)
                Box(Modifier.fillMaxWidth().height(59.dp).clip(corner).background(if(state.reeling)pens.rust else pens.olive)
                    .pointerInput(state){
                        detectTapGestures(onPress={
                            state.reeling=true
                            try{tryAwaitRelease()}finally{state.reeling=false}
                        })
                    }.semantics{contentDescription="按住收线，松开放线"},Alignment.Center){
                    Txt(if(state.reeling)"正在收线，松手放线"else"按住收线",color=pens.paper,bold=true)
                }
            }
            4->{
                Row(verticalAlignment=Alignment.CenterVertically){
                    Glyph(R.drawable.ic_fish,39,Color(fishHues[state.speciesIndex] or -0x1000000));Space(13)
                    Column{
                        Txt(species[state.speciesIndex]+" · ${state.size} 厘米",bold=true)
                        Hint("已收进口袋，另获得 2 枚铜币。")
                    }
                }
                Gap(16);Buttons("再钓一条","看看鱼册",{session++},{g.show("boat")})
            }
            5->{Hint(state.reason);Gap(14);Primary("再抛一次"){session++}}
        }
    }
}

