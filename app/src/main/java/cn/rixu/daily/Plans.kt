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

import kotlin.math.roundToInt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex

fun LocalDate.monday():LocalDate=minusDays((dayOfWeek.value-1).toLong())
fun List<Task>.match(label:String,level:Int)=filter{(label==""||it.project==label)&&(level<0||it.priority==level)}
@Composable fun Plans(){
    val b=book;val s=ui
    val date=s.planDate.asDay()
    var filters by rememberSaveable{mutableStateOf(false)}
    val mode=s.planMode
    val hidden=b.goals.filter{it.paused}.map{it.id}.toSet()
    val filtered=remember(b.tasks,b.goals,s.planProject,s.planLevel){
        b.tasks.match(s.planProject,s.planLevel).filter{it.project !in hidden||s.planProject==it.project}
    }
    val slice=remember(filtered,date){filtered.filter{it.happens(date)}.map{it.forDate(date)}.sortedWith(taskOrder())}
    val list=remember(filtered){filtered.filter{it.day==""&&!it.done}.sortedWith(taskOrder())}
    val later=b.carry(LocalDate.now()).match(s.planProject,s.planLevel)
    val filter=s.planLevel!=-1||s.planProject!=""
    val names=listOf("月历","周表","当天","待安排","目标")
    Column(Modifier.fillMaxSize()){
        Top("计划",false){
            Tool(R.drawable.ic_mic,"一句话安排"){s.open("spoken",day=date.toString())}
            Tool(R.drawable.ic_search,"全局搜索"){s.open("search")}
            Tool(R.drawable.ic_filter,"筛选",color=if(filter)pens.rust else pens.olive){filters=!filters}
            Tool(R.drawable.ic_plus,if(mode==4)"新建目标"else"添加待办"){
                if(mode==4)s.open("goalEdit")else s.open("edit",task=Task(project=s.planProject))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=15.dp),verticalAlignment=Alignment.CenterVertically){
            names.forEachIndexed{i,n->
                Box(Modifier.weight(if(i==3)1.32f else 1f).clickable{s.planMode=i}.heightIn(min=47.dp),
                    contentAlignment=Alignment.Center){
                    Txt(n,size=15,color=if(mode==i)pens.rust else pens.soft,bold=mode==i)
                    if(i==mode)Box(Modifier.align(Alignment.BottomCenter).height(2.dp).fillMaxWidth(.57f).background(pens.rust))
                }
            }
        }
        Rule(Modifier.padding(horizontal=19.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(19.dp,3.dp,19.dp,32.dp)){
            if(filters)item{
                Label("优先级")
                Choices(listOf("全部")+rankLabels,s.planLevel+1){s.planLevel=it-1}
                if(b.goals.isNotEmpty()){
                    Label("目标")
                    Choices(listOf("全部")+b.goals.map{it.title},b.goals.indexOfFirst{it.id==s.planProject}+1){s.planProject=b.goals.getOrNull(it-1)?.id.orEmpty()}
                }
                Inline("收起筛选"){filters=false}
            }else if(filter)item{
                Inline(listOf(b.goals.byId(s.planProject)?.title?:"",rankLabels.getOrNull(s.planLevel).orEmpty(),"清除筛选").joinInfo(),icon=R.drawable.ic_x){s.planLevel=-1;s.planProject=""}
            }
            if(mode<=2)item{
                DateStrip(date,mode)
                if(mode==0)MonthGrid(date,filtered)
                if(mode==1)WeekGrid(date,filtered)
                Gap(9)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Txt(date.cn()+" · "+date.weekName(),Modifier.weight(1f),19,serif=true)
                    Tool(R.drawable.ic_calendar_plus,"给这一天添加待办"){
                        s.open("edit",task=Task(day=date.toString(),project=s.planProject,priority=s.planLevel.coerceAtLeast(0)))
                    }
                }
                if(slice.isNotEmpty()){
                    val total=slice.sumOf{it.duration}
                    val work=slice.filter{!it.done}
                    val window=work.map{it.copy(minute=it.minute.coerceAtLeast(540),duration=(minOf(1080,it.minute+it.duration)-maxOf(540,it.minute)).coerceAtLeast(0))}
                    val left=(540-window.occupied()).coerceAtLeast(0)
                    val busy=work.filter{it.minute>=0}.sumOf{it.duration}-work.occupied()
                    Hint("计划 "+durationText(total)+" · 9 到 18 时空档 "+durationText(left))
                    if(busy>0)Hint("有 $busy 分钟重叠，点时间调整。",color=pens.rust)
                    Gap(6)
                }else Inline("这一天还留白，添加待办",icon=R.drawable.ic_plus){s.open("edit",task=Task(day=date.toString(),project=s.planProject))}
                Rule()
            }
            if(mode<=2){
                items(slice,key={"calendar-"+it.id}){TaskLine(it)}
                val deadlines=filtered.filter{it.repeat==""&&it.due==date.toString()&&it.day!=date.toString()&&!it.done}
                if(deadlines.isNotEmpty()){
                    item{Label("当天截止")}
                    items(deadlines,key={"due-"+it.id}){TaskLine(it,true)}
                }
            }
            if(mode==3){
                item{
                    Label("待安排","共 ${list.size} 项")
                    Hint("点时钟选日期，或点下方的「找空档」试排。");Gap(8)
                }
                items(list,key={it.id}){TaskLine(it,true);InboxGap(it,date)}
                if(list.isEmpty())item{Inline("添加待办",icon=R.drawable.ic_plus){s.open("edit")}}
                if(later.isNotEmpty())item{
                    Label("更早的安排")
                    Line("过往未完","原日期不变，可逐项改期",R.drawable.ic_history,"${later.size} 项"){s.open("pending","past")}
                }
            }
            if(mode==4){
                item{
                    Gap();Primary("新建目标",icon=R.drawable.ic_plus){s.open("goalEdit")}
                    Line("截止日倒排","分解步骤并按空档安排到每天",R.drawable.ic_calendar_week){s.open("ladder")}
                }
                if(b.goals.isEmpty())item{Empty("可以从一个月目标开始，给它设个日期，再拆成几件小事。")}
                items(b.goals.filter{s.planProject==""||it.id==s.planProject}.sortedBy{it.achieved||it.paused},key={it.id}){g->
                    val (n,total)=b.goalProgress(g.id)
                    Line(g.title,listOf(g.period,g.target,when{g.achieved->"已完成";g.paused->"已暂停";else->"已完成 $n / $total 项"}).joinInfo(),
                        if(g.achieved)R.drawable.ic_circle_check else R.drawable.ic_target){s.open("goal",g.id)}
                }
            }
            item{
                Gap(17);Label("随手工具")
                Line("本周回顾","完成情况、改期和学习记录",R.drawable.ic_chart_bar){s.open("weekly",day=date.toString())}
                Line("专注计时",icon=R.drawable.ic_focus_2,value=if(b.activeFocus()!=null)"继续" else ""){s.open("focus")}
                Line("速记与模板",icon=R.drawable.ic_notes,value=if(b.notes.isNotEmpty())"${b.notes.size} 条" else ""){s.open("notes")}
            }
        }
    }
}
@Composable private fun DateStrip(date:LocalDate,mode:Int){
    val s=ui;val c=LocalContext.current
    fun shift(sign:Long){
        s.planDate=when(mode){0->date.plusMonths(sign);1->date.plusWeeks(sign);else->date.plusDays(sign)}.toString()
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        val text=if(mode==1)date.monday().cn()+" – "+date.monday().plusDays(6).cn()else "${date.year} 年 ${date.monthValue} 月"
        Txt(text,Modifier.weight(1f).clickable{c.datePicker(date.toString()){s.planDate=it}},17,serif=true)
        Inline("今天"){s.planDate=dayNow()}
        Tool(R.drawable.ic_chevron_left,"上一段",Modifier.size(39.dp)){shift(-1)}
        Tool(R.drawable.ic_chevron_right,"下一段",Modifier.size(39.dp)){shift(1)}
    }
}
@Composable private fun MonthGrid(date:LocalDate,tasks:List<Task>){
    val s=ui;val month=date.withDayOfMonth(1);val head=month.monday()
    val today=dayNow()
    val count=(month.lengthOfMonth()+month.dayOfWeek.value-1+6)/7
    val grid=remember(month,tasks){
        val due=tasks.filter{!it.done&&it.due!=""}.map{it.due}.toSet()
        val daily=tasks.filter{it.repeat==""}.groupBy{it.day}
        val recurring=tasks.filter{it.repeat!=""}
        List(count*7){i->
            val d=head.plusDays(i.toLong())
            Triple(d,daily[d.toString()].orEmpty().isNotEmpty()||recurring.any{it.happens(d)},d.toString() in due)
        }
    }
    Row(Modifier.fillMaxWidth()){
        "一二三四五六日".forEach{Txt(it.toString(),Modifier.weight(1f),14,pens.soft,align=TextAlign.Center)}
    }
    Gap(3)
    for(w in 0 until count){
        Row(Modifier.fillMaxWidth()){
            for(i in 0..6){
                val (d,has,until)=grid[w*7+i];val on=date==d
                Box(Modifier.weight(1f).heightIn(min=42.dp).clip(corner).clickable{s.planDate=d.toString()}.semantics{
                    selected=on;contentDescription=d.toString()+if(until)"有截止事项"else if(has)"有待办"else ""
                },Alignment.Center){
                    Column(Modifier.fillMaxWidth().padding(2.dp).clip(corner)
                        .background(if(on)pens.olive else Color.Transparent).padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        val col=when{on->pens.paper;d.toString()==today->pens.rust;month.month!=d.month->pens.soft.copy(alpha=.55f);else->pens.ink}
                        Txt(d.dayOfMonth.toString(),size=16,color=col,bold=on||d.toString()==today)
                        Row(Modifier.height(5.dp)){
                            if(has)Box(Modifier.size(4.dp).background(if(on)pens.paper else pens.olive,CircleShape))
                            if(until){Space(2);Box(Modifier.size(4.dp).background(if(on)pens.blush else pens.rust,CircleShape))}
                        }
                    }
                }
            }
        }
    }
    Gap(4);Hint("绿点表示有安排，陶红点表示有截止事项。");Gap(10);Rule()
}
@Composable private fun WeekGrid(date:LocalDate,tasks:List<Task>){
    val s=ui;val b=book
    val monday=date.monday()
    val days=remember(monday){List(7){monday.plusDays(it.toLong())}}
    val rows=remember(monday,tasks){days.map{d->tasks.filter{it.minute>=0&&it.happens(d)}.map{it.forDate(d)}}}
    val start=minOf(8,(rows.flatten().minOfOrNull{it.minute}?:480)/60)
    val end=maxOf(20,((rows.flatten().maxOfOrNull{it.minute+it.duration}?:1200)+59)/60).coerceAtMost(24)
    val h=47.dp
    Row(Modifier.fillMaxWidth()){
        Space(34)
        days.forEachIndexed{i,d->
            Column(Modifier.weight(1f).clip(corner).background(if(date==d)pens.wash else Color.Transparent)
                .clickable{s.planDate=d.toString()}.padding(vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Txt("一二三四五六日"[i].toString(),size=12,color=pens.soft)
                Txt(d.dayOfMonth.toString(),size=15,color=if(date==d)pens.rust else pens.ink,bold=date==d)
            }
        }
    }
    Gap(7);Hint("点空档新增，长按并拖动已有安排可改期。");Gap(10)
    Row(Modifier.fillMaxWidth()){
        Column(Modifier.width(34.dp)){
            for(t in start until end)Txt("$t",Modifier.height(h),13,pens.soft)
        }
        BoxWithConstraints(Modifier.weight(1f).height(h*(end-start))){
            val column=maxWidth/7;val dx=with(LocalDensity.current){column.toPx()};val dy=with(LocalDensity.current){h.toPx()}
            Column{
                for(hr in start until end){
                    Box(Modifier.height(h)){
                        Rule()
                        Row(Modifier.fillMaxSize()){
                            days.forEach{d->Box(Modifier.weight(1f).fillMaxHeight().clickable{s.open("edit",task=Task(project=s.planProject,day=d.toString(),minute=hr*60))})}
                        }
                    }
                }
            }
            rows.forEachIndexed{i,list->list.forEach{t->
                key(t.id){
                    var drag by remember{mutableStateOf(Offset.Zero)}
                    val moving=drag!=Offset.Zero
                    val newDay=(i+(drag.x/dx).roundToInt()).coerceIn(0,6)
                    val newTime=(t.minute+(drag.y/dy*4).roundToInt()*15).coerceIn(0,(1440-t.duration).coerceAtLeast(0))
                    val live by rememberUpdatedState(b)
                    fun finish(){
                        val dest=t.copy(day=days[newDay].toString(),minute=newTime,postponed=t.postponed+if(newDay>i)1 else 0)
                        if(dest.day==t.day&&dest.minute==t.minute)return
                        val clash=live.others(dest).clashes(dest)
                        val msg=dest.whenText()+if(clash.isEmpty())"" else "\n与「"+clash[0].title+"」时间重叠。"
                        s.confirm("移动「"+t.title+"」？",msg,"移动"){
                            s.update{it.putTask(dest,t.id)}
                            s.planDate=dest.day
                        }
                    }
                    val latestFinish by rememberUpdatedState({finish()})
                    Box(Modifier.offset(x=column*i,y=h*((t.minute-start*60)/60f))
                        .zIndex(if(moving)3f else 1f).graphicsLayer{translationX=drag.x;translationY=drag.y}
                        .width(column).height(maxOf(32.dp,h*(t.duration/60f))).padding(1.dp)
                        .clip(RoundedCornerShape(6.dp)).background(if(moving)pens.olive else if(t.priority>1)pens.blush else pens.wash)
                        .pointerInput(t.id,t.day,t.minute){detectDragGesturesAfterLongPress(
                            onDragEnd={latestFinish();drag=Offset.Zero},onDragCancel={drag=Offset.Zero},
                            onDrag={change,offset->change.consume();drag+=offset})}
                        .clickable{s.open("task",t.id)}.padding(2.dp)){
                        Txt(if(moving)newTime.hm()else t.title,size=11,color=if(moving)pens.paper else pens.ink,through=t.done,lines=3)
                    }
                }
            }}
        }
    }
    Rule()
}


@Composable fun GoalDetail(d:Dest){
    val s=ui;val b=book
    val g=b.goals.byId(d.id)
    if(d.name=="goalEdit"){
        val orig=remember{g?:Goal()}
        var title by rememberSaveable{mutableStateOf(orig.title)}
        var detail by rememberSaveable{mutableStateOf(orig.detail)}
        var target by rememberSaveable{mutableStateOf(orig.target)}
        var period by rememberSaveable{mutableStateOf(orig.period)}
        var countdown by rememberSaveable{mutableIntStateOf(orig.countdown)}
        var steps by rememberSaveable{mutableStateOf("")}
        Pad(if(g==null)"新建目标" else "编辑目标",bottom={BottomSave("保存目标",title.isNotBlank()){
            val goal=orig.copy(title=title.trim(),target=target,period=period,countdown=if(target=="")0 else countdown,detail=detail)
            val add=steps.lines().filter{it.isNotBlank()}.map{Task(title=it.trim(),project=orig.id)}
            s.saveAndBack(if(add.isNotEmpty())"分解的步骤已放进待安排"else ""){it.updateGoal(goal).copy(tasks=it.tasks+add)}
        }}){
            Field(title,"想完成什么？"){title=it}
            Label("计划周期");val options=listOf("本周","本月","季度","项目","考试")
            Choices(options,options.indexOf(period).coerceAtLeast(0)){i->
                period=options[i]
                if(target=="")target=when(i){
                    0->LocalDate.now().monday().plusDays(6).toString()
                    1->YearMonth.now().atEndOfMonth().toString()
                    2->YearMonth.now().withMonth((YearMonth.now().monthValue+2)/3*3).atEndOfMonth().toString()
                    4->b.config.examDate;else->""
                }
                if(i==4)countdown=1
            }
            Gap(7);DayChoice("目标日期",target,"暂不设定"){target=it}
            if(target!=""){Label("首页倒计时");Choices(listOf("不显示","一直显示","最后一周"),countdown){countdown=it}}
            Label("完成标准");Field(detail,"怎样算做好了？",multi=true,minLines=3){detail=it}
            Label(if(g==null)"拆成小步骤" else "追加步骤","每行一件")
            Field(steps,"例如，整理项目素材\n写一段介绍\n做一次模拟面试",multi=true,minLines=4){steps=it}
        }
        return
    }
    if(g==null){Pad("目标"){Empty("这个目标已移除。")};return}
    val all=b.tasks.filter{it.project==g.id}.sortedWith(taskOrder())
    val (done,total)=b.goalProgress(g.id)
    BaseList(g.title,actions={
        Tool(R.drawable.ic_edit,"编辑目标"){s.open("goalEdit",g.id)}
        Tool(R.drawable.ic_plus,"添加步骤"){s.open("edit",task=Task(project=g.id))}
    }){
        item{
            Gap(4)
            if(g.target!=""){
                val left=ChronoUnit.DAYS.between(LocalDate.now(),g.target.asDay())
                Txt(if(left==0L)"就在今天" else if(left<0)"已过 ${-left} 天" else "还剩 $left 天",size=26,serif=true)
                Hint(g.period+" · "+g.target);Gap()
            }
            if(g.detail!=""){Txt(g.detail);Gap()}
            Txt("已完成 $done / $total 项",bold=true);Gap(7)
            LinearProgressIndicator(progress={if(total==0)0f else done.toFloat()/total},modifier=Modifier.fillMaxWidth().height(5.dp))
            Gap(8);Hint("进度按单次待办和已经单独处理的重复事项计算。")
            if(g.paused)Hint("暂停期间，关联待办不会出现在首页或发送提醒。",color=pens.rust)
            Gap(17)
            Buttons(if(g.achieved)"重新打开" else "完成目标",if(g.paused)"恢复安排" else "暂停目标",
                {s.update{it.updateGoal(g.copy(achieved=!g.achieved))}},
                {s.update{it.updateGoal(g.copy(paused=!g.paused))}})
            Gap();Headline("具体步骤"){
                Tool(R.drawable.ic_plus,"添加步骤到今天"){s.open("edit",task=Task(project=g.id,day=dayNow()))}
            }
        }
        if(all.isEmpty())item{Inline("添加第一步",icon=R.drawable.ic_plus){s.open("edit",task=Task(project=g.id))}}
        items(all,key={it.id}){t->
            if(t.repeat=="")TaskLine(t,true)else Line(t.title,t.repeats(),R.drawable.ic_repeat){s.open("task",t.id)}
        }
        item{
            Gap()
            Inline("移除目标",color=pens.rust,icon=R.drawable.ic_trash){
                s.confirm("移除目标？","保留待办和日记，解除它们与该目标的关联。","移除",true){
                    if(s.planProject==g.id)s.planProject=""
                    s.saveAndBack{it.copy(goals=it.goals.dropId(g.id),
                        tasks=it.tasks.map{t->if(t.project==g.id)t.copy(project="")else t},
                        diary=it.diary.map{e->if(e.project==g.id)e.copy(project="")else e})}
                }
            }
        }
    }
}
@Composable fun Weekly(d:Dest){
    val b=book;val s=ui
    var on by rememberSaveable{mutableStateOf(d.day.ifBlank{dayNow()})}
    val head=on.asDay().monday()
    val tail=head.plusDays(6)
    val all=remember(b.tasks,b.goals,head){(0..6).flatMap{b.dayTasks(head.plusDays(it.toLong()),true)}}
    val logged=b.logs.filter{it.day in head.toString()..tail.toString()}
    val done=all.filter{it.done}
    val foc=b.focus.filter{it.completed>0&&it.completed.local().toLocalDate() in head..tail}.sumOf{it.spent()}/60
    val delayed=b.tasks.filter{it.postponed>0&&it.modified.local().toLocalDate() in head..tail}.sortedByDescending{it.postponed}
    val en=b.practice.filter{it.mistakes.isNotEmpty()&&it.changed.local().toLocalDate() in head..tail}
    BaseList("一周回顾",actions={Tool(if(b.config.showStats)R.drawable.ic_eye else R.drawable.ic_eye_off,"切换统计"){s.config{it.copy(showStats=!it.showStats)}}}){
        item{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Tool(R.drawable.ic_chevron_left,"上一周"){on=head.minusWeeks(1).toString()}
                Txt(head.cn()+" – "+tail.cn(),size=19,serif=true)
                Tool(R.drawable.ic_chevron_right,"下一周"){on=head.plusWeeks(1).toString()}
            }
            if(b.config.showStats){
                Gap(10)
                SheetNote{
                    Txt("完成了 ${done.size} / ${all.size} 项安排",size=19,serif=true)
                    Hint("专注 $foc 分钟 · 学习 ${logged.map{it.day}.distinct().size} 天 · 写日记 ${b.diary.count{it.deleted==0L&&it.day in head.toString()..tail.toString()}} 篇")
                }
            }
            Gap(10)
            Inline("给下周添一件重点",icon=R.drawable.ic_calendar_plus){s.open("edit",task=Task(day=head.plusWeeks(1).toString(),priority=2,pin=true))}
            Label("已经完成")
            if(done.isEmpty())Hint("本周暂无完成的安排。")
        }
        items(done){TaskLine(it,true)}
        item{Label("改期过的事");if(delayed.isEmpty())Hint("这一周没有改期记录。")}
        items(delayed){Line(it.title,it.day,value="${it.postponed} 次"){s.open("task",it.id)}}
        item{Label("适合再听一遍");if(en.isEmpty())Hint("这周没有记下听写错句。")}
        items(en){p->
            val l=s.course.lesson(p.id)
            Line(l.title,p.mistakes.sorted().joinToString("  "){"第 ${it+1} 句"},R.drawable.ic_headphones){s.open("lesson",p.id)}
        }
        item{Label("学习记录");if(logged.isEmpty())Hint("暂无练习。")}
        items(logged){log->Line(log.label,log.day+" · "+log.kind)}
    }
}

