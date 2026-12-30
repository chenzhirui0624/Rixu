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

import kotlinx.serialization.encodeToString
private val taskSave=Saver<Task,String>({codec.encodeToString(it)},{codec.decodeFromString<Task>(it)})
val rankLabels=listOf("普通","重要","优先")
@Composable fun TaskEdit(d:Dest){
    val s=ui;val b=book;val c=LocalContext.current
    val existing=d.id!=""
    val moving=d.name=="move"
    val original=remember(d.key){d.task?:b.task(d.id)?:Task(title=d.text,day=d.day)}
    var t by rememberSaveable(stateSaver=taskSave){mutableStateOf(original)}
    val parent=if(existing&&d.id.contains("@")&&b.tasks.byId(d.id)==null)b.tasks.byId(d.id.substringBeforeLast("@"))else null
    var future by rememberSaveable{mutableStateOf(d.num==1)}
    var show by rememberSaveable{mutableStateOf(existing||d.task!=null)}
    var split by rememberSaveable{mutableIntStateOf(0)}
    val list=remember(b.tasks,b.goals,t.day){b.others(t)}
    val clashes=list.clashes(t)
    val request=remember{FocusRequester()}
    val needDate=t.day=="" && (t.repeat!=""||t.minute>=0)
    val wrongEnd=t.until!=""&&t.repeat!=""&&t.until<t.day
    val wrongRepeat=t.repeat.any{it.isDigit()}&&t.day!=""&&!t.repeat.contains(t.day.asDay().dayOfWeek.value.toString())
    val over=t.minute>=0&&t.minute+t.duration>1440
    val canSave=t.title.isNotBlank()&&!needDate&&!wrongEnd&&!over&&!wrongRepeat
    fun save(parts:List<Task>){
        if(parts.any{it.alert>=0}&&!s.app.notifyOn())s.notifications?.invoke()
        s.saveAndBack(if(parts.size>1)"已拆成两段" else if(moving)"时间已调整" else ""){
            var next=it.putTask(parts.first(),if(existing)d.id else parts.first().id,future)
            parts.drop(1).forEach{p->next=next.putTask(p)}
            next
        }
    }
    fun submit(){
        val task=t.copy(title=t.title.trim(),postponed=t.postponed+if(existing && original.day!=""&&t.day>original.day)1 else 0,
            until=if(t.repeat=="")"" else t.until,alert=if(t.day==""&&t.due=="")-1 else t.alert)
        val late=task.day!=""&&task.due!=""&&(task.day>task.due||task.minute>=0&&task.day==task.due&&task.minute+task.duration>task.dueMin)
        val question=listOfNotNull(
            if(clashes.isNotEmpty())"与「"+clashes.first().title+"」的时间重叠，其他待办不会移动。"else null,
            if(late)"预计完成时间在截止时间之后。"else null,
            if(task.reminder()?.let{it<now()}==true&&task.repeat=="")"提醒时间已过，本次不会推送。"else null,
            if(task.source!=""&&b.config.diaryLock&&!existing)"标题会出现在清单中。请确认不含私密信息。"else null).joinToString("\n")
        if(question!="")s.confirm("仍按这个时间保存？",question,"保存"){save(listOf(task))}
        else save(listOf(task))
    }
    fun discard(){
        if(t!=original)s.confirm("放弃未保存的编辑？","已经保存的版本不会改变。","放弃",true){s.back()}else s.back()
    }
    BackHandler{discard()}
    if(!existing&&!moving&&t.title=="")LaunchedEffect(Unit){delay(150);runCatching{request.requestFocus()}}
    Column(Modifier.fillMaxSize()){
        Row(Modifier.fillMaxWidth().padding(start=5.dp,end=11.dp).heightIn(min=57.dp),verticalAlignment=Alignment.CenterVertically){
            Tool(R.drawable.ic_x,"关闭",color=pens.ink){discard()}
            Txt(when{moving->"调整时间";existing->"编辑待办";else->"添加待办"},Modifier.weight(1f),21,serif=true)
            if(!existing&&t.source=="")Inline("速记",icon=R.drawable.ic_note){s.open("note",text=t.title)}
            Inline("保存",color=pens.rust,enabled=canSave){submit()}
        }
        Rule()
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal=20.dp)){
            Gap(15)
            if(moving)Txt(t.title,size=20,bold=true)else Field(t.title,"要做什么？",Modifier.fillMaxWidth().focusRequester(request),multi=true,limit=280){t=t.copy(title=it)}
            if(t.reviewTarget!=null){Gap(8);Hint("已关联学习内容，保存后可从待办详情回到原题。")}
            if(t.source!=""){Gap(8);Hint("来自日记。标题会显示在清单里，改名不影响原文。",color=pens.rust)}
            if(parent!=null){
                Label("这是一件重复待办")
                Choices(listOf("仅本次","本次及以后"),if(future)1 else 0){
                    future=it==1;t=t.copy(repeat=if(future)parent.repeat else "",until=if(future)parent.until else "")
                }
            }
            Gap(14)
            val now=LocalDate.now()
            FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("今天" to now.toString(),"明天" to now.plusDays(1).toString(),"待安排" to "").forEach{(label,x)->
                    Pick(label,t.day==x){
                        t=if(x=="")t.copy(day="",minute=-1,repeat="",until="")else t.copy(day=x)
                    }
                }
            }
            DayChoice("执行日期",t.day,"待安排",false){t=t.copy(day=it)}
            TimeChoice("开始时间",t.minute,"不限时间"){t=t.copy(minute=it,day=if(it>=0)t.day.ifEmpty{dayNow()}else t.day)}
            Label("预计用时",durationText(t.duration))
            var other by rememberSaveable{mutableStateOf(false)}
            val lengths=listOf(10,25,30,45,60)
            Choices(lengths.map{"$it 分"}+"其他",lengths.indexOf(t.duration).let{if(it<0)5 else it}){
                if(it==5)other=true else t=t.copy(duration=lengths[it])
            }
            if(other){
                var value by remember{mutableStateOf(t.duration.toString())}
                Question("预计用时","输入 1 到 1440 分钟",enabled=value.toIntOrNull() in 1..1440,close={other=false},
                    body={Field(value,"分钟",numeric=true,limit=4){value=it.filter(Char::isDigit)}}){
                    t=t.copy(duration=value.toInt());other=false
                }
            }
            if(over||clashes.isNotEmpty()){
                val first=clashes.minOfOrNull{it.minute}?:1440
                val available=(first-t.minute).coerceAtLeast(0)
                Gap(14)
                SheetNote{
                    Txt(if(over)"安排已跨到次日" else "与「"+clashes.first().title+"」重叠",color=pens.rust,bold=true)
                    Hint("当前可用 $available 分钟，还差 "+(t.duration-available).coerceAtLeast(0)+" 分钟。")
                    FlowRow{
                        Inline("下一个空档",icon=R.drawable.ic_clock){
                            val open=b.freeTime(t,t.minute+1)
                            if(open==null)s.notify("两周内没有合适的空档")else t=t.copy(day=open.first,minute=open.second)
                        }
                        if(available>0&&available<t.duration&&t.repeat.isEmpty()&&t.steps.isEmpty()&&t.title.isNotBlank())Inline("拆成两段"){split=available}
                    }
                }
            }
            if(split>0){
                val second=t.copy(duration=t.duration-split)
                val free=remember(t,split,list){b.freeTime(second,t.minute+split)}
                Question("拆分待办","第一段 ${t.minute.hm()} 开始，$split 分钟。\n第二段 "+(free?.let{it.first+" "+it.second.hm()}?:"待安排")+"，${second.duration} 分钟。\n原截止时间不变。","拆分并保存",close={split=0}){
                    save(listOf(t.copy(duration=split,title=t.title+"（一）"),second.copy(id=uid(),title=t.title+"（二）",day=free?.first.orEmpty(),minute=free?.second?:-1)))
                    split=0
                }
            }
            if(!moving){Gap(9);StepFields(t){t=it}}
            if(needDate)Hint("请先选执行日期",color=pens.rust)
            if(moving&&t.due!=""){Gap(12);Hint("截止时间仍为 ${t.due} ${t.dueMin.hm()}")}
            Gap(13)
            if(!show)Line("备注、截止与重复","也可以设置提醒和优先级",R.drawable.ic_settings_2){show=true}
            else{
                DayChoice("截止日期",t.due,"不设截止"){t=t.copy(due=it)}
                if(t.due!="")TimeChoice("截止时间",t.dueMin,clear=false){t=t.copy(dueMin=it)}
                if(t.day!=""||t.due!=""){
                    Label("提醒",when{t.minute>=0->"按开始时间";t.due!=""->"按截止时间";else->"当天 09:00"})
                    val alerts=listOf(-1,0,5,15,30,60,1440)
                    Choices(listOf("关闭","准时","前 5 分","前 15 分","前 30 分","前 1 小时","前 1 天"),alerts.indexOf(t.alert)){t=t.copy(alert=alerts[it])}
                    if(t.alert>=0&&!s.app.notifyOn()){Gap(5);Hint("需要打开系统通知。不开启也可保留此设置。")}
                }
                if(t.day!=""&&(parent==null||future)&&!(existing&&'@' in d.id&&parent==null)){
                    Label("重复")
                    val repeat=listOf("","D","12345","M")
                    Choices(listOf("不重复","每天","工作日","每月","指定星期"),repeat.indexOf(t.repeat).let{if(it<0)4 else it}){
                        val days=repeat.getOrNull(it)?:t.day.asDay().dayOfWeek.value.toString()
                        t=t.copy(repeat=days)
                    }
                    if(t.repeat.any{it.isDigit()}){
                        Gap(9);WeekPick(t.repeat){t=t.copy(repeat=it)}
                        if(wrongRepeat){
                            val next=(1L..7L).map{t.day.asDay().plusDays(it)}.first{it.dayOfWeek.value.toString() in t.repeat}
                            Inline("从下一个"+next.weekName()+"（"+next.cn()+"）开始",color=pens.rust){t=t.copy(day=next.toString())}
                        }
                    }
                    if(t.repeat!="")DayChoice("最后一天",t.until,"持续重复"){t=t.copy(until=it)}
                    if(wrongEnd)Hint("结束日期须在开始日期当天或之后",color=pens.rust)
                }
                Label("优先级")
                Choices(rankLabels,t.priority){t=t.copy(priority=it)}
                Flag("清单置顶",t.pin){t=t.copy(pin=it)}
                ProjectChoice(t.project){t=t.copy(project=it)}
                Label("备注")
                Field(t.notes,"补充细节或下一步",multi=true,minLines=3){t=t.copy(notes=it)}
            }
            Gap(21);Primary("保存",enabled=canSave){submit()};Gap(36)
        }
    }
}
@Composable fun TaskDetail(d:Dest){
    val s=ui;val b=book
    val t=b.task(d.id)
    if(t==null){Pad("待办"){Empty("这件待办已改期或移除。");Inline("返回清单"){s.back()}};return}
    val recurring=b.tasks.byId(t.id.substringBeforeLast("@"))?.takeIf{it.repeat!=""&&it.id!=t.id&&b.tasks.byId(t.id)==null}
    var split by remember{mutableStateOf(false)}
    Pad("待办详情",actions={
        Tool(R.drawable.ic_edit,"编辑待办"){s.open("edit",t.id,task=t)}
        Tool(R.drawable.ic_dots,"调整日期"){s.open("move",t.id)}
    }){
        val toggle=s.toggleTask(t)
        Row(verticalAlignment=Alignment.Top){
            Box(Modifier.size(36.dp).clickable(onClick=toggle),Alignment.CenterStart){Glyph(if(t.done)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,29,what="标记完成")}
            Column(Modifier.weight(1f)){
                Txt(t.title,size=22,bold=true,through=t.done)
                Gap(6);Hint(t.whenText())
            }
        }
        Gap(16)
        Buttons(if(t.done)"移回清单" else "完成待办","开始专注",toggle,{s.open("focus",t.id)})
        Gap(13)
        if(t.steps.isNotEmpty()){
            val next=t.steps.firstOrNull{!it.done}
            Label("分步清单",t.progressLabel())
            StepsList(t)
            if(next!=null)Inline("从「"+next.title.take(15)+"」开始",icon=R.drawable.ic_player_play,click=s.runItem(t,next))
            Gap(6)
        }
        t.reviewTarget?.let{ReviewLink(it)}
        Line("执行时间",t.whenText(),R.drawable.ic_clock){s.open("move",t.id)}
        if(t.due!="")Line("截止时间",t.due+" "+t.dueMin.hm(),R.drawable.ic_calendar,accent=t.deadline()<now()&&!t.done)
        if(t.alert>=0)Line("提醒",if(t.alert==0)"准时" else "提前 "+durationText(t.alert),R.drawable.ic_bell){s.open("edit",t.id)}
        val rep=b.sourceRoutine(t)
        if(rep!=null)Line("重复",rep.repeats()+if(rep.until!="")" 至 "+rep.until else "",R.drawable.ic_repeat){s.open("routineDetail",rep.id,day=maxOf(t.day,dayNow()))}
        b.goals.byId(t.project)?.let{g->Line("目标",g.title,R.drawable.ic_target){s.open("goal",g.id)}}
        if(t.source!="")b.diary.byId(t.source)?.takeIf{it.deleted==0L}?.let{e->
            Line("查看原日记",e.day,if(b.config.diaryLock)R.drawable.ic_lock else R.drawable.ic_notebook){s.open("entry",e.id,e.day)}
        }
        if(t.notes!=""){Label("备注");androidx.compose.foundation.text.selection.SelectionContainer{Txt(t.notes)}}
        Label("接着安排")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Pick("改到明天"){
                val next=t.copy(day=LocalDate.now().plusDays(1).toString(),postponed=t.postponed+1)
                if(b.others(next).clashes(next).isNotEmpty()||next.due!=""&&next.due<next.day)s.open("move",t.id,task=next)
                else s.saveAndBack("已改到明天"){it.putTask(next)}
            }
            if(t.repeat==""&&t.day!="")Pick("放回待安排"){s.saveAndBack{it.putTask(t.copy(day="",minute=-1,alert=if(t.due=="")-1 else t.alert))}}
            if(t.repeat==""&&t.duration>1&&t.steps.isEmpty())Pick("拆分"){split=true}
            Pick("复制"){s.open("edit",task=t.copy(id=uid(),done=false,finished=0,steps=t.steps.fresh(),created=now(),skips=emptySet(),source="",origin=""))}
        }
        val sessions=b.focus.filter{it.target==d.id&&it.completed!=0L}
        if(sessions.isNotEmpty()){Gap(15);Hint("累计专注 ${sessions.sumOf{it.spent()}/60} 分钟 · ${sessions.size} 次")}
        Gap(22);Rule()
        Inline(if(recurring==null)"删除待办"else "删除本次",color=pens.rust,icon=R.drawable.ic_trash){
            s.confirm("删除「"+t.title.take(19)+"」？",if(recurring!=null)"其他日期的安排会保留。" else "专注记录和日记不受影响。","删除",true){
                s.saveAndBack{it.putTask(null,t.id)}
            }
        }
        if(recurring!=null)Inline("删除本次及以后",color=pens.rust){
            s.confirm("停止这项重复安排？","之前的记录和单独调整过的日期会保留。","停止",true){
                s.saveAndBack{it.putTask(null,t.id,true)}
            }
        }
    }
    if(split){
        var name by remember{mutableStateOf(t.title+"（下一步）")}
        var minute by remember{mutableStateOf((t.duration/2).toString())}
        val k=minute.toIntOrNull()?:0
        Question("拆分待办","第二段先放在「待安排」，两段沿用同一截止时间。","拆分",
            enabled=k in 1 until t.duration&&name.isNotBlank(),close={split=false},body={
                Label("第二段标题");Field(name,"标题"){name=it}
                Label("第二段用时（分钟）","共 ${t.duration} 分钟")
                Field(minute,"分钟",numeric=true,limit=4){minute=it.filter(Char::isDigit)}
            }){
            val a=t.copy(duration=t.duration-k)
            val next=t.copy(id=uid(),title=name,day="",minute=-1,alert=-1,done=false,finished=0,duration=k,origin="")
            split=false;s.saveAndBack("已拆分，下一步在待安排里"){it.putTask(a).putTask(next)}
        }
    }
}
@Composable fun Pending(d:Dest){
    val b=book;val s=ui
    val date=if(d.day=="")LocalDate.now()else d.day.asDay()
    val pending=when(d.id){"previous"->b.dayTasks(date.minusDays(1)).filterNot{it.done};"due"->b.pendingDue(date.toString())
        "past"->b.carry(date);else->b.unplanned()}
    BaseList(when(d.id){"previous"->"昨日未完";"due"->"到期待办";"past"->"过往未完";else->"待安排"},
        actions={
            if(d.id=="previous")Inline("一起改期",icon=R.drawable.ic_calendar){s.open("closeDay",day=date.minusDays(1).toString())}
            Tool(R.drawable.ic_plus,"添加待办"){s.open("edit")}
        }){
        if(pending.isEmpty())item{Empty("这里没有待处理的事。")}
        items(pending,key={it.id}){TaskLine(it,true);if(it.day.isEmpty())InboxGap(it,date)}
    }
}
