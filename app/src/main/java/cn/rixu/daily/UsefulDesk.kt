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


import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.*

@Composable internal fun PocketDesk(){
    val s=ui
    Pad("随手工具"){
        Label("安排工作")
        Line("截止日倒排","每行写一个步骤，避开已有日程",R.drawable.ic_calendar_week){s.open("ladder")}
        Line("跨时区会议","多地时间、夏令时和本机日程",R.drawable.ic_clock){s.open("zones")}
        Line("快捷流程","常用的手机操作和文档处理",R.drawable.ic_layout_list){s.open("flows")}
        Label("计算和文字")
        Line("资料分析计算","增长率、基期量、比重和年均增长",R.drawable.ic_chart_bar){s.open("quickMath")}
        Line("算式便笺","加减乘除、括号、百分数",R.drawable.ic_calculator){s.open("calcNote")}
        Line("文字整理","字数、去重、合并断行、遮盖号码",R.drawable.ic_writing){s.open("cleanText")}
        Label("手边常用")
        Line("计时专注","选择时长，留一段安静时间",R.drawable.ic_focus_2){s.open("focus")}
        Line("速记与模板",icon=R.drawable.ic_notes){s.open("notes")}
        Line("自备题库","导入自己的练习或双语句子",R.drawable.ic_file_import){s.open("sheets")}
    }
}
internal fun Desk.bringText(content:String,prompt:String){
    val a=board.agent
    fun attach(){
        board.files.clear();a.empty();a.chat.trimContext();a.chat.localOnly=true;a.template(prompt);a.material=content
        open("assistant")
    }
    if(content.length>CLIP_MAX){notify("单次可带到工作助手的文字上限为 18,000 字，请分段处理");return}
    if(a.chat.busy||a.history.any{it.active})notify("请先完成工作助手正在进行的操作")
    else if(a.query.isNotBlank()||a.material.isNotBlank()||a.carry.isNotBlank()||board.files.isNotEmpty())
        confirm("替换助手内的草稿？","这次只带入工具里的结果。已生成的步骤仍会保留，尚未提交的输入会被替换。","带入",yes=::attach)
    else attach()
}
@Composable private fun TextActions(raw:String,prompt:String="材料存为速记"){
    val s=ui;val clipboard=LocalClipboardManager.current
    if(raw.isBlank())return
    FlowRow{
        Inline("复制",icon=R.drawable.ic_copy){clipboard.setText(AnnotatedString(raw));s.notify("已复制")}
        Inline("写进速记",icon=R.drawable.ic_notes){s.open("note",text=raw)}
        Inline("交给工作助手",icon=R.drawable.ic_wand,enabled=raw.length<=CLIP_MAX){s.bringText(raw,prompt)}
    }
}
@Composable internal fun QuickMath(){
    val s=ui
    var kind by rememberSaveable{mutableStateOf(QuickFormula.CHANGE)}
    var saved by rememberSaveable{mutableStateOf(List(4){""})}
    val entry=saved.take(kind.fields.size)
    val done=entry.all{it.isNotBlank()}
    val result=remember(kind,entry){if(done)runCatching{kind.calculate(entry)}else null}
    val show=result?.getOrNull()
    val error=result?.exceptionOrNull()
    Pad("资料分析计算",actions={
        Tool(R.drawable.ic_calculator,"算式便笺"){s.open("calcNote")}
    }){
        Choices(QuickFormula.entries.map{it.label},kind.ordinal){n->
            val f=QuickFormula.entries[n]
            if(kind!=f){kind=f;saved=List(4){""}}
        }
        Gap(16)
        Hint(kind.how)
        Gap(5)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Inline("填入例子",icon=R.drawable.ic_pencil){saved=List(4){kind.example.getOrElse(it){""}}}
            Inline("清空",icon=R.drawable.ic_eraser){saved=List(4){""}}
        }
        kind.fields.forEachIndexed{i,label->
            Gap(6)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Txt(label,Modifier.weight(1f),size=15)
                Space(10)
                Field(saved[i],"如 "+kind.example[i],Modifier.weight(1.25f),limit=32,english=true){t->saved=saved.toMutableList().apply{set(i,t)}}
            }
        }
        Gap(15)
        if(error!=null)Hint(explain(error,"请检查填写的数字与单位"),color=pens.rust)
        else if(show==null)Hint("输入后自动计算。单位需统一，百分数可填 12 或 12%。")
        else{
            SheetNote{
                Txt(show.main,size=21,bold=true,color=pens.olive)
                show.lines.forEach{Gap(5);Txt(it)}
                Gap(10);Hint(show.steps)
            }
            TextActions(show.describe(kind,entry))
        }
        Gap(13);Hint("中间步骤保留计算精度，结果通常显示到小数点后四位。")
    }
}
@Composable internal fun CalcNote(){
    val s=ui
    var input by rememberSaveable{mutableStateOf("")}
    var tape by rememberSaveable{mutableStateOf(listOf<String>())}
    val answer=remember(input){if(input.isBlank())null else runCatching{DeskMath(input).result()}}
    val value=answer?.getOrNull()
    Pad("算式便笺",actions={Tool(R.drawable.ic_chart_bar,"资料分析计算"){s.open("quickMath")}}){
        Hint("可以计算 120 ÷ (1 + 20%) 或 85 × 6 − 32。")
        Gap(10);Field(input,"输入算式…",multi=true,minLines=2,limit=220,english=true){input=it}
        Gap(12)
        Column(Modifier.fillMaxWidth().background(pens.wash,corner).padding(13.dp)){
            if(input.isBlank())Hint("百分号表示除以 100")
            else if(value==null)Hint(explain(answer?.exceptionOrNull()?:Exception(),"继续输入完整的算式"))
            else SelectionContainer{Txt("= $value",size=22,color=pens.olive,bold=true)}
        }
        Gap(12)
        listOf("7 8 9 ÷ (","4 5 6 × )","1 2 3 − %","0 . 退格 + 清空").forEach{row->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                row.split(" ").forEach{key->
                    Box(Modifier.weight(1f).heightIn(min=46.dp).clip(corner).background(if(key.first().isDigit())pens.white else pens.wash)
                        .clickable{
                            input=when(key){"退格"->input.dropLast(1);"清空"->"";else->(input+key).officeCut(220)}
                        }.padding(4.dp),Alignment.Center){
                        Txt(key,size=if(key.length==1)19 else 14,bold=true)
                    }
                }
            }
            Gap(7)
        }
        FlowRow{
            Inline("记一行",enabled=value!=null,icon=R.drawable.ic_plus){
                val line=input+" = "+value
                tape=(listOf(line)+tape.filter{it!=line}).take(15)
                input=""
            }
            Inline("用结果继续算",enabled=value!=null&&value.length<=22){
                if(value!=null)input=value
            }
        }
        if(tape.isNotEmpty()){
            Label("本次记录","点一行重算")
            tape.forEach{line->Line(line){input=line.substringBefore(" = ")}}
            TextActions(tape.asReversed().joinToString("\n"))
            Inline("清空本次记录",color=pens.rust){tape=emptyList()}
        }
    }
}
@Composable internal fun PlanBack(){
    val s=ui;val b=book
    var title by rememberSaveable{mutableStateOf("")}
    var date by rememberSaveable{mutableStateOf(LocalDate.now().plusDays(14).toString())}
    var start by rememberSaveable{mutableIntStateOf(570)}
    var length by rememberSaveable{mutableIntStateOf(45)}
    var avoid by rememberSaveable{mutableStateOf(true)}
    var remind by rememberSaveable{mutableStateOf(false)}
    var gap by rememberSaveable{mutableIntStateOf(1)}
    var lines by rememberSaveable{mutableStateOf("")}
    val exampleNames=listOf("准备面试","材料交付","考前复盘")
    val examples=listOf("梳理岗位要求\n整理三个工作案例\n练习英文自我介绍\n模拟面试\n确认交通、材料和时间",
        "确认范围和验收要求\n收集附件\n交出首稿\n根据意见修改\n校对并提交",
        "限时练习\n复盘行测错题\n写一篇申论\n检查薄弱题型\n整理证件和路线")
    val preview=remember(title,date,lines,gap,avoid,start,length,remind,b.tasks,b.goals){
        if(title.isBlank()||lines.isBlank())null else runCatching{
            b.ladder(title,date.asDay(),lines,gap,avoid,start,length,remind)
        }
    }
    val plan=preview?.getOrNull()
    val good=plan!=null&&plan.beforeToday==0&&plan.unavailable==0
    Pad("截止日倒排",bottom={
        BottomSave(if(plan==null)"预览后添加"else "添加目标和 ${plan.items.size} 项待办",good){
            if(plan!=null)s.confirm("添加到计划？",plan.goal.title+"\n"+
                plan.items.joinToString("\n"){it.day+"  "+it.minute.hm()+"   "+it.title},"确认添加"){
                s.work("正在核对安排"){
                    s.r.commit{b->plan.add(b)}
                    s.working="";s.swap("goal",plan.goal.id)
                    s.notify("已加入计划","撤销"){
                        s.work("正在撤销"){
                            s.r.commit{plan.undo(it)};s.working=""
                            if(s.page.name=="goal"&&s.page.id==plan.goal.id)s.back()
                            s.notify("已撤销本次倒排")
                        }
                    }
                }
            }
        }
    }){
        Gap(4);Hint("先写截止日，再从最后一步往前排。可以选择一份示例改写。")
        Gap(10)
        Choices(exampleNames,-1){i->
            fun apply(){title=exampleNames[i];lines=examples[i]}
            if(title.isNotBlank()||lines.isNotBlank())s.confirm("替换当前草稿？","用示例填入标题和步骤，日期和时长保持不变。","填入"){apply()}else apply()
        }
        Gap(12);Field(title,"计划名称",limit=100){title=it}
        DayChoice("截止日",date,clear=false){date=it}
        Field(lines,"从第一步开始写，每行一件事…",multi=true,minLines=4,limit=4000){lines=it}
        Label("每隔几天安排一步")
        val values=listOf(1,2,3,5,7,14,30)
        Choices(values.map{it.toString()+" 天"},values.indexOf(gap)){gap=values[it]}
        Gap(10)
        Flag("只排周一至周五",avoid,"不自动识别节假日和调休。截止日在周末时，最后一步会提前。"){avoid=it}
        TimeChoice("优先开始时间",start,clear=false){start=it}
        val lengths=listOf(15,25,30,45,60,90,120)
        Choices(lengths.map{"$it 分"},lengths.indexOf(length)){length=lengths[it]}
        Gap(8)
        Flag("开始时提醒",remind,"遇到日序中已有的时间安排，顺延至当天的空档。"){remind=it}
        if(remind&&!s.app.notifyOn())Inline("开启系统通知",icon=R.drawable.ic_bell){s.open("remind")}
        Label("安排预览")
        val why=preview?.exceptionOrNull()
        when{
            why!=null->Hint(explain(why,"请检查日期和步骤"),color=pens.rust)
            plan==null->Hint("填好名称和步骤后会显示日期。")
            else->{
                if(plan.shifts>0)Hint("${plan.shifts} 步已调整到同一天的其他空档。")
                if(plan.beforeToday>0)Hint("${plan.beforeToday} 步落在过去，请缩小间隔或调整截止日。",color=pens.rust)
                if(plan.unavailable>0)Hint("有 ${plan.unavailable} 天没有足够时间，请提早开始或缩短时长。",color=pens.rust)
                for(t in plan.items){
                    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.width(96.dp)){
                            Txt(t.day.asDay().cn(),bold=true,color=if(t.day<dayNow())pens.rust else pens.olive)
                            Hint(t.day.asDay().weekName())
                        }
                        Column(Modifier.weight(1f)){
                            Txt(t.title)
                            Hint(if(t.minute>=0)t.minute.hm()+"–"+(t.minute+t.duration).hm()else "没有足够空档",color=if(t.minute>=0)pens.soft else pens.rust)
                        }
                    };Rule()
                }
            }
        }
    }
}


@Composable internal fun TimeZones(){
    val s=ui;val b=book
    val local=ZoneId.systemDefault()
    val zones=remember(local){linkedMapOf("本机" to local.id).apply{putAll(commonZones)}}
    val names=zones.keys.toList()
    var source by rememberSaveable{mutableStateOf("北京")}
    var targets by rememberSaveable{mutableStateOf(listOf("伦敦","纽约"))}
    var day by rememberSaveable{mutableStateOf(LocalDate.now().plusDays(1).toString())}
    var minute by rememberSaveable{mutableIntStateOf(1200)}
    var duration by rememberSaveable{mutableIntStateOf(30)}
    var title by rememberSaveable{mutableStateOf("")}
    var pick by rememberSaveable{mutableIntStateOf(0)}
    var late by rememberSaveable{mutableStateOf(false)}
    val info=remember(source,day,minute,duration,late,local){
        runCatching{meetingAt(day.asDay(),minute,duration,ZoneId.of(zones.getValue(source)),late)}
    }
    val event=info.getOrNull()
    val rows=if(event!=null)(listOf(source)+targets+"本机").distinct().map{name->
        name to event.inZone(ZoneId.of(zones.getValue(name)))
    }else emptyList()
    val summary=rows.joinToString("\n"){it.first+"　"+it.second}
    Pad("跨时区会议"){
        Hint("输入其中一地的时间，换算结果会按所选日期处理夏令时。规则来自本机时区库。")
        Gap()
        Line("从哪里算起",zones.getValue(source),R.drawable.ic_map,value=source){pick=1}
        DayChoice("当地日期",day,clear=false){if(day!=it)late=false;day=it}
        TimeChoice("当地时间",minute,clear=false){if(minute!=it)late=false;minute=it}
        Gap(6)
        val lengths=listOf(15,30,45,60,90,120)
        Choices(lengths.map{"$it 分"},lengths.indexOf(duration)){duration=lengths[it]}
        Gap(11)
        Line("对照城市",targets.joinToString("、").ifEmpty{"仅对照本机"},R.drawable.ic_clock,value="选择"){pick=2}
        val problem=info.exceptionOrNull()
        if(problem!=null)Hint(explain(problem,"时间无法换算"),color=pens.rust)
        if(event!=null){
            if(event.repeated){
                Hint("这个时刻因夏令时结束而出现两次。请选择其中一次。",color=pens.rust)
                Gap(6);Choices(listOf("较早一次","较晚一次"),if(late)1 else 0){late=it==1}
            }
            Gap()
            SheetNote{
                for((place,text) in rows){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Txt(place,Modifier.weight(1f),bold=true,color=pens.olive)
                        if(place!=source)Inline("以这里为准"){
                            val dest=event.start.withZoneSameInstant(ZoneId.of(zones.getValue(place)))
                            if(place!="本机")targets=targets.map{if(it==place)source else it}.filter{it!="本机"}
                            else if(source!="本机"&&source !in targets&&targets.size<6)targets=targets+source
                            day=dest.toLocalDate().toString();minute=dest.hour*60+dest.minute;source=place;late=dest.isLateOccurrence()
                        }
                    }
                    Txt(text,size=15);Gap(10)
                }
            }
            TextActions(summary)
            Gap(14)
            Field(title,"会议名称（选填）",limit=100){title=it}
            Gap(10)
            val check=runCatching{event.calendarTask(title,summary,local)}
            val task=check.getOrNull()
            if(task!=null){
                val conflict=b.others(task).clashes(task)
                if(conflict.isNotEmpty())Hint("和本机的 ${conflict.size} 项待办冲突，可调整会议时间。",color=pens.rust)
                if(task.day.whenAt(task.minute)<now())Hint("这个时刻已经过去。",color=pens.rust)
                Gap(6)
                Primary("按本机时间创建待办",icon=R.drawable.ic_calendar_plus){s.open("edit",task=task)}
            }else check.exceptionOrNull()?.let{Hint(explain(it,"请在系统日历创建跨天会议"),color=pens.rust)}
        }
    }
    if(pick>0){
        var selected by remember{mutableStateOf(targets)}
        var current by remember{mutableStateOf(source)}
        val chooseSource=pick==1
        val list=if(chooseSource)names else names.filter{it!="本机"&&it!=source}
        Question(if(chooseSource)"选择起始时区"else "选择对照城市",if(chooseSource)"保留输入的日期和时间。"else "最多 6 座。本机时间始终显示。",
            close={pick=0},body={
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    for(name in list)Pick(name,if(chooseSource)name==current else name in selected){
                        when{
                            chooseSource->current=name
                            name in selected->selected=selected-name
                            selected.size<6->selected=selected+name
                        }
                    }
                }
            }){
            if(chooseSource){if(current!=source)late=false;source=current;targets=targets-current}else targets=selected
            pick=0
        }
    }
}
@Composable internal fun TidyText(d:Dest){
    val s=ui
    var input by rememberSaveable{mutableStateOf(d.text.officeCut(CLIP_MAX))}
    var which by rememberSaveable{mutableStateOf(DeskEdit.ORIGINAL)}
    val clipboard=LocalClipboardManager.current
    val kb=LocalSoftwareKeyboardController.current
    var applied by rememberSaveable{mutableStateOf(false)}
    val output by produceState<Pair<TextStats,String>?>(null,input,which){
        value=null
        if(input.isBlank())return@produceState
        delay(120)
        val raw=input
        val edit=which
        value=withContext(Dispatchers.Default){raw.textCount() to edit.edited(raw)}
    }
    val entry=output
    Pad("文字整理",actions={Tool(R.drawable.ic_eraser,"清空原文",enabled=input.isNotBlank()){
        s.confirm("清空这段文字？","已存的速记和文件不会删除。","清空",true){input="";applied=false}
    }}){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Hint("本机处理  ·  最多 18,000 字")
            Inline("粘贴",icon=R.drawable.ic_copy){
                val raw=clipboard.getText()?.text.orEmpty()
                if(raw.isBlank()||raw.length+input.length>CLIP_MAX)s.notify("没有可粘贴的文字，或超出长度上限")
                else{input+=raw;kb?.hide();applied=false}
            }
        }
        Field(input,"在这里输入或粘贴文字…",Modifier.fillMaxWidth().heightIn(max=245.dp),multi=true,minLines=5,limit=CLIP_MAX){input=it;applied=false}
        Gap(9)
        entry?.first?.let{stat->
            Hint("非空白字符 ${stat.count.digits()}  ·  汉字 ${stat.han.digits()}  ·  英文词 ${stat.english.digits()}")
            Hint("非空行 ${stat.paragraphs.digits()}  ·  去重后 ${stat.unique.digits()} 行")
        }
        Label("选择处理方式")
        val modes=listOf(DeskEdit.ORIGINAL,DeskEdit.CLEAN,DeskEdit.UNIQUE,DeskEdit.JOIN,DeskEdit.LIST,DeskEdit.COVER)
        Choices(modes.map{it.title},modes.indexOf(which)){i->which=modes[i];kb?.hide();applied=false}
        if(which==DeskEdit.COVER){Gap(8);Hint("仅匹配常见手机号码、18 位证件号码和邮箱格式。姓名、地址和遗漏项请自行核对。",color=pens.rust)}
        val raw=entry?.second
        if(raw!=null){
            Gap(14)
            if(which!=DeskEdit.ORIGINAL){
                SheetNote{
                    Hint("结果预览  ·  "+raw.written().digits()+" 字")
                    Gap(6);SelectionContainer{Txt(if(applied)raw else raw.officeCut(1000))}
                    if(raw.length>1000)Inline(if(applied)"收起"else"展开全部"){applied=!applied}
                }
            }
            TextActions(raw,if(which==DeskEdit.LIST)"材料转待办"else "材料存为速记")
        }
    }
}

