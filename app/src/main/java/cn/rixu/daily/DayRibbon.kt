@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package cn.rixu.daily

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import kotlin.math.abs

internal fun Desk.selectDay(date:LocalDate){
    day=date.toString()
    userChangedDay=day!=dayNow()
}
@Composable internal fun WeekRibbon(date:LocalDate){
    val s=ui;val b=book
    val monday=date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val week=remember(monday,b.tasks,b.goals){
        (0L..6L).map{d->
            val day=monday.plusDays(d)
            val tasks=b.dayTasks(day)
            day to when{tasks.isEmpty()->0;tasks.all{it.done}->2;else->1}
        }
    }
    val today=LocalDate.now()
    val fontScale=LocalDensity.current.fontScale
    Row(Modifier.fillMaxWidth().testTag("dateStrip").pointerInput(date){
        var drag=0f
        detectHorizontalDragGestures(onDragStart={drag=0f},onDragEnd={
            if(abs(drag)>50.dp.toPx())s.selectDay(date.plusWeeks(if(drag<0)1L else -1L))
        }){change,x->drag+=x;change.consume()}
    }.padding(vertical=6.dp),horizontalArrangement=Arrangement.SpaceBetween){
        week.forEachIndexed{i,(day,amount)->
            val on=date==day
            val now=day==today
            val ink=when{on->pens.paper;now->pens.rust;else->pens.ink}
            val shape=RoundedCornerShape(18.dp)
            Box(Modifier.weight(1f).clearAndSetSemantics{
                contentDescription=day.dayCaption(today)+when(amount){2->"，全部完成";1->"，有安排";else->""}
                selected=on;role=Role.Button
                onClick{s.selectDay(day);true}
            }.clip(corner).clickable{s.selectDay(day)},Alignment.Center){
                Column(Modifier.widthIn(min=36.dp,max=if(fontScale>1.25f)52.dp else 42.dp)
                    .background(if(on)pens.olive else Color.Transparent,shape)
                    .padding(top=4.dp,bottom=5.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Txt("一二三四五六日"[i].toString(),size=12,color=if(on||now)ink else pens.soft,lines=1)
                    Txt(day.dayOfMonth.toString(),size=if(fontScale>1.3f)15 else 17,color=ink,bold=on||now,lines=1)
                    Gap(1)
                    val tint=when{on->pens.paper;now->pens.rust;else->pens.olive}
                    Box(Modifier.size(5.dp).then(when{
                        amount==2->Modifier.border(1.dp,tint,CircleShape)
                        amount==1||now->Modifier.background(tint,CircleShape)
                        else->Modifier
                    }))
                }
            }
        }
    }
}

@Composable internal fun DaySwitch(timeline:Boolean,day:String,count:String){
    val s=ui
    val density=LocalDensity.current
    val large=density.fontScale>1.15f || LocalWindowInfo.current.containerSize.width < with(density){340.dp.roundToPx()}
    Row(Modifier.fillMaxWidth().heightIn(min=51.dp),verticalAlignment=Alignment.CenterVertically){
        listOf(true,false).forEach{asTime->
            val selected=asTime==timeline
            Box(Modifier.heightIn(min=46.dp).clip(corner).semantics{this.selected=selected}
                .clickable(role=Role.Tab){if(!selected)s.config{it.copy(timeline=asTime)}}
                .padding(end=if(large)10.dp else 17.dp),Alignment.CenterStart){
                Txt(if(asTime)"时间线"else "清单",size=when{large->16;selected->21;else->16},
                    color=if(selected)pens.ink else pens.soft,serif=selected,bold=selected,lines=1)
            }
        }
        if(!large&&count!="0/0")Txt(count,size=13,color=pens.soft,lines=1)
        Spacer(Modifier.weight(1f))
        Box(Modifier.heightIn(min=44.dp).clip(corner).clickable(role=Role.Button,onClickLabel="一句话安排"){
            s.open("spoken",day=day,num=2)
        },Alignment.Center){
            Row(Modifier.background(pens.wash,RoundedCornerShape(20.dp)).padding(horizontal=11.dp,vertical=7.dp),
                verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_mic,17,pens.olive,if(large)"说日程"else null)
                if(!large){Space(4);Txt("说日程",size=14,bold=true,color=pens.olive)}
            }
        }
        Tool(R.drawable.ic_plus,"添加待办或速记",Modifier.offset(x=6.dp),size=23){s.open("edit",day=day)}
    }
}
@Composable internal fun OpenDay(day:String){
    val s=ui
    Column(Modifier.fillMaxWidth().background(pens.wash.copy(alpha=.72f),RoundedCornerShape(18.dp)).padding(15.dp,12.dp)){
        Row(Modifier.fillMaxWidth().clip(corner).clickable{s.open("spoken",day=day)}.padding(vertical=4.dp),
            verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Txt(if(day==dayNow())"今天想做点什么？"else "这天想做点什么？",size=20,serif=true)
                Gap(3)
                Txt("写下来，我帮你排进时间线",size=14,color=pens.soft)
            }
            Space(14)
            Box(Modifier.size(44.dp).background(pens.olive,CircleShape),Alignment.Center){Glyph(R.drawable.ic_feather,22,pens.paper,"一句话安排")}
        }
        Gap(5)
        Row(verticalAlignment=Alignment.CenterVertically){
            Inline("选日常流程",icon=R.drawable.ic_repeat){s.open("rituals",day=day)}
            Space(8)
            Inline("添加待办",icon=R.drawable.ic_plus){s.open("edit",day=day)}
        }
    }
}
@Composable private fun ArcLeft(part:Float,ink:Color,size:Int,content:@Composable ()->Unit){
    val pale=ink.copy(alpha=.16f)
    Box(Modifier.size(size.dp),Alignment.Center){
        Canvas(Modifier.fillMaxSize().padding(2.dp)){
            val line=Stroke(width=if(size<60)3.dp.toPx() else 4.dp.toPx(),cap=StrokeCap.Round)
            drawCircle(pale,style=line)
            drawArc(ink,-90f,360f*part.coerceIn(0f,1f),false,style=line)
        }
        content()
    }
}
@Composable internal fun TimerStrip(f:Focus){
    val s=ui
    val at=if(s.active&&f.until>now())liveClock()else now()
    val left=f.remaining(at)
    val on=left>0&&f.until>0L
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(pens.wash).clickable{s.open("focus")}
        .padding(horizontal=13.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
        ArcLeft(left.toFloat()/f.total,pens.olive,53){
            Tool(if(on)R.drawable.ic_player_pause else if(left>0)R.drawable.ic_player_play else R.drawable.ic_check,
                if(on)"暂停计时"else if(left>0)"继续计时"else "查看计时",size=21){
                if(left>0)s.update{it.changeTimer(f.id)}else s.open("focus")
            }
        }
        Space(12)
        Column(Modifier.weight(1f)){
            Txt(f.name,size=16,bold=true,lines=2)
            Txt(when{left<=0->"时间到了，点开确认";on->"计时中";else->"已暂停"},size=13,color=pens.olive)
        }
        Space(7)
        Txt(secText(left),size=18,color=pens.olive,bold=true)
        Glyph(R.drawable.ic_chevron_right,16)
    }
}
@Composable private fun GapMarker(start:Int,end:Int,day:String,now:Int){
    val s=ui
    val ongoing=now in start until end
    val from=if(ongoing)now else start
    if(end-from<15&&!ongoing)return
    val ink=if(ongoing)pens.rust else pens.soft
    Row(Modifier.fillMaxWidth().heightIn(min=39.dp).clip(corner).clickable{
        val rounded=if(ongoing)((from+4)/5)*5 else from
        val point=if(rounded<end)rounded else from
        s.open("edit",task=Task(day=day,minute=point,duration=(end-point).coerceIn(1,25)))
    },verticalAlignment=Alignment.CenterVertically){
        Txt(from.hm(),Modifier.width(53.dp),13,ink,bold=ongoing)
        Box(Modifier.size(8.dp).then(if(ongoing)Modifier.background(ink,CircleShape)else Modifier.border(1.dp,ink.copy(alpha=.58f),CircleShape)))
        Space(10)
        if(ongoing)Txt("现在  ",size=13,color=ink,bold=true)
        Txt("空出 "+durationText(end-from),Modifier.weight(1f),13,ink,lines=2)
        Glyph(R.drawable.ic_plus,15,ink,"在 "+from.hm()+" 添加待办");Space(13)
    }
}

@Composable internal fun Desk.suggestGap(t:Task,day:LocalDate):()->Unit={
    val b=r.books.value
    if(b!=null){
        val candidate=b.inGap(t,day)
        if(candidate==null||candidate.due!=""&&candidate.day>candidate.due){
            notify(if(candidate==null)"到 22:00 前没有合适空档，可以手动选时间"else "这天已过截止日，请核对")
            open("move",t.id,task=candidate?:t.copy(day=day.toString(),minute=-1))
        }else{
            confirm("放进这个空档？",t.title+"\n"+day.dayCaption()+"  "+candidate.slotText()+
                if(candidate.alert>=0)"\n仍按原设定提醒"else "","放到 "+candidate.minute.hm()){
                work("调整时间"){
                    r.commit{old->
                        need(old.task(t.id)==t&&old.others(candidate).clashes(candidate).isEmpty(),"安排有变化，请再选一次时间")
                        old.putTask(candidate)
                    }
                    notify("已安排在 "+candidate.minute.hm()){
                        update{old->
                            val saved=old.task(candidate.id)
                            if(saved?.copy(modified=t.modified)==candidate.copy(modified=t.modified))old.putTask(t)else old
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun RibbonTask(t:Task,minute:Int,following:Boolean,overlap:Boolean){
    val s=ui
    val timed=t.minute>=0
    val running=timed&&minute in t.minute until t.arcEnd()&&!t.done
    val live=book.activeFocus()
    val focus=live?.target==t.id
    var expanded by rememberSaveable(t.id){mutableStateOf(t.steps.isNotEmpty()&&running)}
    val accent=when{t.done->pens.soft;running||overlap->pens.rust;else->pens.olive}
    val rule=pens.rule
    val large=LocalDensity.current.fontScale>1.28f
    Row(Modifier.fillMaxWidth().padding(vertical=3.dp).height(IntrinsicSize.Min),verticalAlignment=Alignment.Top){
        if(timed){
            Column(Modifier.width(if(large)58.dp else 52.dp).clip(corner).clickable{ s.open("move",t.id) }
                .padding(top=10.dp,bottom=7.dp)){
                Txt(t.minute.hm(),size=if(large)13 else 15,color=if(running)pens.rust else if(t.done)pens.soft else pens.ink,bold=!t.done,lines=1)
                Txt(t.arcEnd().hm(),size=12,color=pens.soft,lines=1)
            }
            Canvas(Modifier.width(10.dp).fillMaxHeight()){
                val x=size.width/2f
                val top=19.dp.toPx()
                drawLine(rule,Offset(x,top),Offset(x,size.height+6.dp.toPx()),1.dp.toPx())
                drawCircle(accent,if(running)5.dp.toPx()else 3.6.dp.toPx(),Offset(x,top))
            }
            Space(8)
        }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
            .background(when{running->pens.blush;focus->pens.wash;else->pens.white})
            .then(if(following&&!running)Modifier.border(1.dp,pens.olive.copy(.24f),RoundedCornerShape(16.dp))else Modifier)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Row(Modifier.weight(1f).clickable(role=Role.Button){s.open("task",t.id)}
                    .padding(start=10.dp,top=11.dp,bottom=11.dp),verticalAlignment=Alignment.CenterVertically){
                    if(!large||!timed){TaskStamp(t,34);Space(9)}
                    Column(Modifier.weight(1f)){
                        if(running||following||focus){
                            Txt(when{focus->if(live?.until==0L)"已暂停"else if(live?.remaining()==0)"时间到"else "正在计时";running->"现在 · 还剩 "+durationText(t.arcEnd()-minute);else->"接下来"},
                                size=13,color=accent,bold=true)
                        }
                        Row(verticalAlignment=Alignment.CenterVertically){
                            if(t.priority>=2||t.pin){Glyph(if(t.pin)R.drawable.ic_pin else R.drawable.ic_flag,13,accent);Space(4)}
                            Txt(t.title,size=16,color=if(t.done)pens.soft else pens.ink,bold=!t.done,lines=3,through=t.done)
                        }
                        val meta=listOf(durationText(t.duration),if(t.alert>=0&&!t.done)"提醒"else "",if(overlap&&!t.done)"时间重叠"else "").joinInfo()
                        Txt(meta,size=13,color=if(overlap&&!t.done)pens.rust else pens.soft)
                        if(t.due!=""&&!t.done)Txt("截止 "+t.due.asDay().label()+" "+t.dueMin.hm(),size=13,
                            color=if(t.deadline()<=now()+3600000)pens.rust else pens.soft)
                    }
                }
                if(!timed&&t.steps.isEmpty()&&!t.done&&!large)Tool(R.drawable.ic_clock,"给"+t.title+"找空档",Modifier.size(38.dp),size=18,
                    click=s.suggestGap(t,t.day.asDay()))
                MarkCircle(t.done,t.title,click=s.toggleTask(t))
            }
            if(t.steps.isNotEmpty()||running||following||focus){
                Rule(Modifier.padding(horizontal=12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
                    if(t.steps.isNotEmpty()){
                        Inline(t.progressLabel(),Modifier.weight(1f),icon=if(expanded)R.drawable.ic_chevron_up else R.drawable.ic_chevron_down){
                            expanded=!expanded
                        }
                    }else if(running){
                        Space(10)
                        ArcLeft((t.arcEnd()-minute).toFloat()/t.duration,accent,26){}
                        Space(6)
                    }
                    if(t.steps.isEmpty())Spacer(Modifier.weight(1f))
                    if(!t.done){
                        val step=t.steps.firstOrNull{!it.done}
                        Inline(if(focus)"回到计时"else if(t.steps.isEmpty())"开始专注"else "逐步做",
                            icon=if(focus)R.drawable.ic_focus_2 else R.drawable.ic_player_play,
                            click=s.runItem(t,step))
                    }
                }
                if(expanded&&t.steps.isNotEmpty()){
                    Rule(Modifier.padding(horizontal=13.dp))
                    StepsList(t)
                    Gap(5)
                }
            }
        }
    }
}

private fun periodOf(minute:Int)=when{minute<0->0;minute<720->1;minute<1080->2;else->3}
private fun LazyListScope.periodTitle(index:Int,count:Int,date:String,min:Int,completed:Int){
    item("band$index"){
        val s=ui
        val label=listOf("随时","上午","下午","晚上")[index]
        val icon=listOf(R.drawable.ic_clock,R.drawable.ic_sunrise,R.drawable.ic_sun,R.drawable.ic_moon)[index]
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Glyph(icon,18,pens.olive);Space(6)
            Txt(label,size=15,bold=true)
            Space(7);Txt(if(completed>0)"$completed/$count"else "$count",size=13,color=pens.soft)
            Spacer(Modifier.weight(1f))
            Tool(R.drawable.ic_plus,"添加到"+label,Modifier.size(41.dp),size=18){
                s.open("edit",task=Task(day=date,minute=min))
            }
        }
    }
}
internal fun LazyListScope.dayBands(tasks:List<Task>,date:String,minute:Int,showAll:Boolean,toggle:()->Unit){
    if(tasks.isEmpty())return
    val ordered=tasks.sortedWith(compareBy<Task>{it.minute}.thenBy{it.done}.thenByDescending{it.priority})
    val any=ordered.filter{it.minute<0}
    val timed=ordered.filter{it.minute>=0}
    val before=if(minute>=0)timed.takeWhile{it.arcEnd()<=minute}else emptyList()
    val fold=before.size>=2&&timed.size>=3&&!showAll
    val late=if(fold)timed.drop(before.size)else timed
    val amount=if(!showAll&&any.size>3&&timed.isNotEmpty())2 else if(!showAll)6 else Int.MAX_VALUE
    val shown=any.take(amount)
    if(any.isNotEmpty()){
        periodTitle(0,any.size,date,-1,any.count{it.done})
        items(shown,key={"band-"+it.id}){t->RibbonTask(t,minute,false,false)}
    }
    if(fold)item("later"){
        Inline("较早的 "+before.size+" 件 · "+before.count{!it.done}+" 件未完",icon=R.drawable.ic_history,click=toggle)
    }
    val next=if(minute>=0)timed.firstOrNull{it.minute>minute&&!it.done}else null
    val active=timed.any{it.minute<=minute&&it.arcEnd()>minute&&!it.done}
    val visible=late.take(if(showAll)Int.MAX_VALUE else maxOf(3,7-shown.size))
    var past=if(fold)before.maxOf{it.arcEnd()}else -1
    var group=-1
    for(t in visible){
        val idx=periodOf(t.minute)
        val prev=past
        if(prev<t.minute&&(prev>=0||minute in 0 until t.minute)&&(prev>=0||t===next)&&
            (minute<0||t.minute>minute||showAll)){
            val from=if(prev<0)minute else prev
            if(t.minute-from>=15||minute in from until t.minute)item("open-"+t.id){GapMarker(from,t.minute,date,minute)}
        }
        if(group!=idx){
            group=idx
            val same=late.filter{periodOf(it.minute)==idx}
            periodTitle(group,same.size,date,listOf(-1,540,840,1140)[idx],same.count{it.done})
        }
        item("band-"+t.id){
            RibbonTask(t,minute,t.id==next?.id&&!active,t.minute<prev)
        }
        past=maxOf(prev,t.arcEnd())
    }
    val hidden=ordered.size-shown.size-visible.size
    if(showAll||hidden>0)item("all"){
        Inline(if(showAll)"收起时间线"else "展开全部 ${ordered.size} 件",icon=if(showAll)R.drawable.ic_chevron_up else R.drawable.ic_chevron_down,click=toggle)
    }
}
@Composable internal fun DayLinks(day:String,empty:Boolean,review:Boolean){
    val s=ui
    val unplanned=book.unplanned().size
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        if(!empty)Inline("日常流程",icon=R.drawable.ic_repeat){s.open("rituals",day=day)}
        if(review)Inline("回顾",icon=R.drawable.ic_moon){s.open("closeDay",day=day)}
        if(!empty||unplanned>0)Inline("待安排"+if(unplanned>0)"  $unplanned"else "",icon=R.drawable.ic_layout_list){s.open("pending",day=day)}
    }
}

@Composable internal fun InboxGap(t:Task,forDay:LocalDate){
    val day=maxOf(forDay,LocalDate.now())
    val s=ui
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Inline(day.label()+"找空档",icon=R.drawable.ic_clock,click=s.suggestGap(t,day))
        Space(10)
        Inline(day.plusDays(1).label()+"找空档",color=pens.soft,click=s.suggestGap(t,day.plusDays(1)))
    }
}
internal fun Desk.toSpeech(){
    val text=board.agent.query
    if(text.length>1200){notify("日程一次最多整理 1200 字，请分次填写");return}
    open("spoken",day=dayNow(),text=text)
}
