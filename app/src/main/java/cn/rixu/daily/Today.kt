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

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable private fun Masthead(day:LocalDate){
    val b=book;val s=ui;val c=LocalContext.current
    val today=day.toString()==dayNow()
    val olive=pens.olive
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val fontScale=LocalDensity.current.fontScale
        val short=maxWidth<335.dp||fontScale>1.15f
        val small=maxWidth<305.dp||fontScale>1.38f
        Column(Modifier.align(Alignment.TopStart).padding(top=8.dp,start=4.dp,bottom=15.dp)){
            Box{
                Text("日序",fontSize=32.sp,fontFamily=inkFont,color=pens.ink,letterSpacing=(-1).sp,lineHeight=39.sp)
                Canvas(Modifier.align(Alignment.BottomCenter).offset(y=3.dp).size(66.dp,13.dp)){
                    val w=size.width;val h=size.height
                    val line=Path().apply{moveTo(1f,h);cubicTo(w*.24f,-.07f*h,w*.69f,1.05f*h,w,.17f*h)}
                    drawPath(line,olive.copy(alpha=.8f),style=Stroke(1.35.dp.toPx(),cap=StrokeCap.Round))
                }
            }
            Gap(if(short)9 else 12)
            Column(Modifier.clip(corner).clickable{
                c.datePicker(day.toString()){s.day=it;s.userChangedDay=it!=dayNow()}
            }){
                val dateSize=when{small->23;short->28;else->32}
                Text(day.cn(),color=pens.ink,fontFamily=leaf,fontSize=dateSize.sp,lineHeight=(dateSize*1.32f).sp,letterSpacing=(-.7f).sp)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Txt(day.weekName(),size=16,serif=true)
                    if(!today){Space(7);Txt(day.year.toString(),size=14,color=pens.soft)}
                }
            }
        }
        if(b.config.cat){
            val cw=if(small).31f else if(short).414f else .50f
            Column(Modifier.align(Alignment.BottomEnd).padding(end=1.dp,bottom=4.dp).fillMaxWidth(cw)
                .heightIn(max=if(small)88.dp else 114.dp).clip(corner)
                .clickable(role=Role.Button,onClickLabel="进入 3D 家园"){s.open("world")},horizontalAlignment=Alignment.CenterHorizontally){
                Image(painterResource(R.drawable.cat),b.pet.name+"，进入家园",Modifier.fillMaxWidth().weight(1f,false),
                    contentScale=ContentScale.Fit,alignment=Alignment.BottomCenter)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Glyph(R.drawable.ic_paw,13,pens.olive);Space(4)
                    Txt(if(small)"家园" else b.pet.name.take(5)+"的家园",size=12,color=pens.olive,lines=1)
                }
            }
        }
        Row(Modifier.align(Alignment.TopEnd).offset(x=9.dp),verticalAlignment=Alignment.CenterVertically){
            if(!today)Inline("今天",color=pens.rust){s.day=dayNow();s.userChangedDay=false}
            Tool(R.drawable.ic_settings,"设置",color=pens.ink,size=23){s.open("settings")}
        }
    }
    Rule()
}
@Composable fun Desk.toggleTask(t:Task):()->Unit={
    val prev=t
    update{b->b.task(t.id)?.let{b.putTask(it.marked(!t.done))}?:b}
    notify(if(t.done)"已移回清单" else "已完成「"+t.title.take(18)+"」"){
        update{b->b.task(prev.id)?.let{b.putTask(it.copy(done=prev.done,finished=prev.finished,steps=if(it.steps.map{p->p.id}==prev.steps.map{p->p.id})prev.steps else it.steps))}?:b}
    }
}
@Composable fun TaskLine(t:Task,showDate:Boolean=false,focus:Boolean=false,subtitle:String=""){
    val s=ui
    val expired=t.deadline()<now()&&!t.done
    val color=if(t.done)pens.soft else pens.ink
    val minutes=t.minute.hm()
    val detail=listOf(if(showDate)t.day.takeIf{it!=""}?.asDay()?.label()?:"待安排" else "",
        if(expired)"已过截止时间" else if(t.due!="")"截止 "+t.due.asDay().label()+" "+t.dueMin.hm() else "",
        subtitle).joinInfo()
    Column{
        Row(Modifier.fillMaxWidth().heightIn(min=46.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.width(39.dp).heightIn(min=46.dp).clickable(role=Role.Checkbox,onClick=s.toggleTask(t))
                .semantics{stateDescription=if(t.done)"已完成" else "未完成"},Alignment.CenterStart){
                Glyph(if(t.done)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,27,pens.olive,
                    (if(t.done)"取消完成 " else "完成 ")+t.title)
            }
            Column(Modifier.weight(1f).heightIn(min=46.dp).clickable{s.open("task",t.id)}.padding(vertical=9.dp),verticalArrangement=Arrangement.Center){
                Row(verticalAlignment=Alignment.CenterVertically){
                    if(t.pin&&!t.done){Glyph(R.drawable.ic_pin,16,pens.rust);Space(4)}
                    if(t.priority>=2&&!t.done){Glyph(R.drawable.ic_flag,16,pens.rust);Space(4)}
                    Txt(t.title,size=17,color=color,bold=!t.done,through=t.done)
                }
                if(detail!="")Txt(detail,size=13,color=if(expired)pens.rust else pens.soft)
            }
            if(minutes!=""){
                Box(Modifier.heightIn(min=46.dp).clickable{s.open("move",t.id)}.padding(start=11.dp,end=3.dp),Alignment.Center){
                    Txt(minutes,size=16,color=if((focus||expired)&&!t.done)pens.rust else pens.soft,serif=!t.done)
                }
            }else Tool(R.drawable.ic_clock,"安排时间",Modifier.size(41.dp),color=pens.soft,size=18){s.open("move",t.id)}
        }
        Rule()
    }
}
@Composable private fun StudyLine(icon:Int,title:String,desc:String,click:()->Unit,action:(@Composable ()->Unit)?=null){
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).clickable(onClick=click).padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
            Space(6);Glyph(icon,34);Space(16)
            Box(Modifier.width(1.dp).height(34.dp).background(pens.rule))
            Space(16)
            Column{Txt(title,size=17,bold=true);Txt(desc,size=14,color=pens.soft,lines=2)}
        }
        if(action!=null)action() else Tool(R.drawable.ic_chevron_right,"打开"+title,click=click)
    }
    Rule()
}
@Composable fun Today(){
    val s=ui;val b=book
    val date=s.day.asDay()
    val day=s.day
    val today=day==dayNow()
    val tasks=remember(day,b.tasks,b.goals){b.dayTasks(date)}
    val due=remember(day,b.tasks,b.goals){b.pendingDue(day)}
    val undone=remember(day,b.tasks,b.goals){b.dayTasks(date.minusDays(1)).filterNot{it.done}}
    var more by rememberSaveable(day,s.homeJump){mutableStateOf(false)}
    val focus=tasks.firstOrNull{!it.done}
    val near=tasks.drop(3).count{!it.done&&it.deadline()<=now()+3600000}
    val eng=b.config.study(date,0);val exam=b.config.study(date,1);val essay=b.config.study(date,2)
    val entry=b.dayEntry(day)
    val audio=s.audio
    val reviews=b.words.count{it.due<=day}
    val clipCount=remember(b.phraseHistory,b.sheets,day){
        b.phraseHistory.count{it.dueOn(day)&&(!it.id.startsWith("own")||b.personal(it.id)?.kind==SENTENCE)}
    }
    val resources=b.resources.filter{it.review!=""&&it.review<=day}
    val countdown=b.goals.filter{!it.paused&&!it.achieved&&it.countdown>0&&it.target>=day}
        .filter{it.countdown==1||ChronoUnit.DAYS.between(date,it.target.asDay())<=7}.sortedBy{it.target}
    val prefix=if(today)"今日" else "当日"
    val focusSession=b.activeFocus()
    val timeline=b.config.timeline
    val minute=if(timeline&&today&&s.active)liveClock(60000).local().toLocalTime().toSecondOfDay()/60 else -1
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp,3.dp,20.dp,19.dp)){
        item("top"){Masthead(date)}
        if(timeline)item("week"){WeekRibbon(date)}
        if(today&&focusSession!=null)item("timer"){
            if(timeline)TimerStrip(focusSession)else{
            val tick=liveClock()
            Line(focusSession.name.ifBlank{"专注中"},icon=R.drawable.ic_focus_2,value=if(focusSession.remaining(tick)>0)secText(focusSession.remaining(tick))else "时间到"){s.open("focus")}
            }
        }
        item("switch"){DaySwitch(timeline,day,"${tasks.count{it.done}}/${tasks.size}")}
        if(timeline){
            if(tasks.isEmpty())item("open"){OpenDay(day)}
            dayBands(tasks,day,minute,more){more=!more}
        }else{
        if(tasks.isEmpty())item{
            Row(Modifier.fillMaxWidth().heightIn(min=53.dp).clickable{s.open("edit",day=day)},verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_square_rounded,26,pens.soft.copy(alpha=.65f));Space(12)
                Txt("添加待办",Modifier.weight(1f),16,pens.soft);Glyph(R.drawable.ic_arrow_up_right,17,pens.soft)
            }
            Rule()
        }
        items(if(more)tasks else tasks.take(3),key={"home-"+it.id}){t->TaskLine(t,focus=t==focus)}
        if(tasks.size>3)item{
            Inline(if(more)"收起" else "查看全部 ${tasks.size} 项"+if(near>0)" · 另有 $near 项快到期" else "",icon=if(more)R.drawable.ic_chevron_up else R.drawable.ic_chevron_down){more=!more}
        }
        }
        item("dayLinks"){DayLinks(day,timeline&&tasks.isEmpty(),tasks.isNotEmpty()&&date<=LocalDate.now())}
        if(today&&due.isNotEmpty())item{Line("另有 ${due.size} 项到期",due.first().title,R.drawable.ic_alert_triangle,accent=true){s.open("pending","due",day)}}
        if(today&&undone.isNotEmpty())item{Line("昨日未完",icon=R.drawable.ic_history,value="${undone.size} 项"){s.open("pending","previous",day)}}
        if(eng||exam||essay||reviews>0||clipCount>0&&today||resources.isNotEmpty())item{
            Gap(14);Headline(prefix+"学习"){
                Tool(R.drawable.ic_adjustments_horizontal,"设置练习日",Modifier.offset(x=6.dp),color=pens.soft,size=19){s.open("schedule")}
            }
            if(eng){
                val l=s.course.next(b);val p=b.progress(l)
                val playing=audio.current?.id==l.id&&!audio.paused
                val desc=if(p.changed==0L)l.topic+" · "+l.title else l.topic+" · 继续第 ${p.line.coerceAtMost(2)+1} 句"
                StudyLine(R.drawable.ic_headphones,"职场英语",desc,{s.open("lesson",l.id)}){
                    Tool(if(playing)R.drawable.ic_player_pause else R.drawable.ic_player_play,if(playing)"暂停" else "播放对话",
                        Modifier.padding(horizontal=6.dp).size(35.dp).border(1.5.dp,pens.olive,CircleShape),size=19){
                        if(audio.current?.id==l.id)audio.pause()else audio.play(l,p.line,Listen.ALL)
                    }
                }
            }
            if(exam)StudyLine(R.drawable.ic_book,"行测练习",if(b.errors.any{!it.mastered&&it.due<=day})"有错题等你重做" else "分项限时练习",{s.open("exam")})
            if(essay)StudyLine(R.drawable.ic_writing,"申论练习","一材多练、对读与大作文",{s.open("essays")})
            if(reviews>0)Line("词句复习",icon=R.drawable.ic_bookmark,value="$reviews 条"){s.open("review")}
            if(today&&clipCount>0)Line("句库复习",icon=R.drawable.ic_language,value="$clipCount 句"){s.open("clipReview",num=1)}
            resources.take(3).forEach{r->Line(r.title,"资料复习 · 第 "+r.bookmark()+" 页",R.drawable.ic_file_text){s.open("resource",r.id,text="review")}}
        }
        item{
            Gap(14);Headline(prefix+"日记")
            Row(Modifier.fillMaxWidth().heightIn(min=49.dp).clickable{s.open("entry",entry?.id.orEmpty(),day)},verticalAlignment=Alignment.CenterVertically){
                Space(5);Txt(if(entry==null)"记一笔…" else "继续写",Modifier.weight(1f),16,pens.soft)
                Glyph(if(b.config.diaryLock&&!s.unlock)R.drawable.ic_lock else R.drawable.ic_pencil,24);Space(6)
            }
            Rule();Gap(9)
        }
        if(b.config.showMeals)item{
            val total=remember(b.meals,day){b.onPlate(day).intake()}
            Line("餐食与体重",icon=R.drawable.ic_bowl_chopsticks,value=if(total.recorded==0)"记一餐" else total.caption()){s.open("meals",day=day)}
        }
        item{Line("随手工具","截止日倒排、跨时区会议、速算和文字整理",R.drawable.ic_calculator){s.open("kit")}}
        items(countdown.take(3)){g->Line(g.title,icon=R.drawable.ic_hourglass,value="还剩 ${ChronoUnit.DAYS.between(date,g.target.asDay())} 天"){s.open("goal",g.id)}}
        if(!b.config.shownIntro&&b.diary.isEmpty()&&b.tasks.isEmpty())item{
            Gap(5)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Inline("从备份恢复",icon=R.drawable.ic_restore){s.open("restore")}
                Spacer(Modifier.weight(1f));Tool(R.drawable.ic_x,"不再显示",size=17,color=pens.soft){s.config{it.copy(shownIntro=true)}}
            }
        }
    }
}
