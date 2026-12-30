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


import android.content.ClipData
import android.content.Intent
import java.time.LocalDate

private fun Move.needsDate()=this==Move.CALENDAR||this==Move.TODO
@Composable internal fun FlowIndex(){
    val s=ui
    val mine=book.flows.sortedByDescending{it.changed}
    BaseList("快捷流程",actions={
        Tool(R.drawable.ic_plus,"从空白新建流程"){s.open("flowUse")}
    }){
        item{
            Gap(4);SheetNote{
                Txt("把常做的事排在一起",size=20,serif=true)
                Gap(6);Hint("直接在本机准备一组操作。每次可改日期、顺序和文字，核对后再执行。")
                Gap(10)
                Primary("从空白开始",icon=R.drawable.ic_plus){s.open("flowUse")}
            }
        }
        if(mine.isNotEmpty()){
            item{Label("我的流程","${mine.size} 套")}
            items(mine,key={it.id}){row->
                Line(row.name,row.steps.joinToString("  ·  "){it.move.label},R.drawable.ic_pin,value="${row.steps.size} 步"){
                    s.open("flowUse",row.id)
                }
            }
        }
        item{Label("可以直接试的流程")}
        items(starters,key={it.id}){row->
            val first=row.steps.first().move
            val icon=when(first){
                Move.GROUP->R.drawable.ic_folder
                Move.REPORT->R.drawable.ic_notebook
                Move.FOCUS->R.drawable.ic_headphones
                Move.TODO->R.drawable.ic_map
                Move.MERGE->R.drawable.ic_chart_bar
                Move.ALARM->R.drawable.ic_alarm
                else->R.drawable.ic_calendar
            }
            Line(row.name,row.steps.joinToString("  ·  "){it.move.label},icon,value="${row.steps.size} 步"){s.open("flowUse",row.id)}
        }
        item{
            Gap(14);Hint("已保存的流程随加密备份迁移。打开其他应用、发邮件和交给系统的操作需手动点开。")
        }
    }
}

@Composable internal fun FlowUse(d:Dest){
    val s=ui;val w=s.board;val a=w.agent
    val custom=book.flows.byId(d.id)
    val flow=custom?:starters.byId(d.id)
    if(flow==null&&d.id.isNotBlank()){
        Pad("快捷流程"){Hint("这个流程已经移除。")};return
    }
    val initial=flow?.let{AgendaSpan.valueOf(it.agenda)}?:AgendaSpan.NONE
    var date by rememberSaveable{mutableStateOf(dayNow())}
    var topic by rememberSaveable{mutableStateOf("")}
    var material by rememberSaveable{mutableStateOf("")}
    var range by rememberSaveable{mutableStateOf(initial)}
    var issue by rememberSaveable{mutableStateOf("")}
    val attach=flow==null||flow.fileSteps()
    val source=flow?.containsToken(FLOW_BODY)==true
    val name=flow?.containsToken(FLOW_NAME)==true
    val prompt=if(flow==null)"编排步骤"else "预览本次流程"
    val good=(!source||material.isNotBlank())&&(!name||topic.isNotBlank())&&(flow==null||!attach||w.files.isNotEmpty())
    WorkLaunchers(w){open,folder->
        Pad(flow?.name?:"新建快捷流程",actions={
            if(flow!=null)Tool(R.drawable.ic_pin,"固定到桌面"){
                s.confirm("固定这套流程？","桌面将显示「${flow.name.officeCut(15)}」。轻点只进入预览，不会直接执行。","申请添加"){
                    if(!runCatching{s.app.pinFlow(flow)}.getOrDefault(false))s.notify("桌面没有接收请求。仍可从工作助手的快捷流程打开。")
                }
            }
        },bottom={BottomSave(prompt,good){
            if(a.history.any{it.active}){s.notify("请先结束正在进行的工作");return@BottomSave}
            val files=w.files.toList()
            val preparation=range
            val at=date.asDay()
            val title=topic
            val content=material
            s.work("核对本次输入"){
                try{
                    val saved=withContext(Dispatchers.IO){
                        newRun(s.r.snapshot(),flow,at,title,content,files,preparation)
                    }
                    issue=""
                    if(a.history.size>=6)a.history.removeAt(a.history.lastIndex)
                    a.history.add(0,saved)
                    s.open(if(flow==null)"flowEdit"else "mission",saved.id)
                }catch(c:CancellationException){throw c}
                catch(t:Exception){issue=explain(t,"请检查所选材料、日期和流程内容");s.notify(issue)}
            }
        }}){
            if(flow==null){
                Txt("新建本机流程",size=20,serif=true)
                Gap(6);Hint("可以只用日序，也可以组合手机操作、待办和文件处理。需要处理文件或生成报告时请先选择来源。")
                Gap(10)
                Field(topic,"流程名称（选填）",limit=64){topic=it}
            }else{
                SheetNote{
                    Hint("${flow.steps.size} 步 · 本机准备")
                    flow.steps.forEachIndexed{i,op->
                        Gap(9)
                        Txt("${i+1}     "+op.move.label,bold=true,size=15)
                        val time=if(op.move.needsDate())flow.shifted(op,date.asDay())else ""
                        val detail=listOf(if(op.move.canLink)op.inputsText()else "",time,op.time,op.title,op.target,op.body).filter{it.isNotBlank()}.joinToString("　")
                        if(detail!="")Txt(detail,size=14,color=pens.soft,lines=3)
                    }
                }
                if(name){
                    Label("本次主题")
                    Field(topic,if(flow.steps.any{it.move==Move.MAP})"公司或目的地名称"else "例如  产品沟通",limit=80){topic=it}
                }
                if(source){
                    Label("本次材料")
                    Field(material,"粘贴或写下内容…",multi=true,minLines=4,limit=CLIP_MAX){material=it}
                    if(a.material.isNotBlank())Inline("带入助手里已选的文字",icon=R.drawable.ic_copy){material=a.material.officeCut(CLIP_MAX)}
                }
                if((flow.moving&&flow.steps.any{it.move.needsDate()})||flow.containsToken(FLOW_DATE)){
                    Gap(4);DayChoice("基准日",date,clear=false){date=it}
                    if(flow.moving)Hint("待办与日历日期随基准日前后移动。闹钟仍按下一次响铃计算。")
                }
            }
            if(attach){
                Label(if(flow==null)"文件来源 · 选填"else "本次要处理的文件")
                WorkList(w,open,folder)
            }
            if(flow==null||flow.steps.any{it.move==Move.REPORT}){
                Label("日报与周报的待办来源")
                val choices=AgendaSpan.entries.filter{flow==null||it!=AgendaSpan.NONE}
                Choices(choices.map{it.label},choices.indexOf(range)){range=choices[it]}
                Gap(8);Hint("相对今天计算。不会读取关联日记的事项。")
            }
            Gap(13);Hint("请在下一页核对每一步，不会自动调用模型或写入文件。")
            if(custom!=null){
                Gap(14)
                Inline("删除这个流程",color=pens.rust,icon=R.drawable.ic_eraser){
                    s.confirm("删除「${custom.name}」？","只删除这套流程，已完成的工作不变。","删除",true){
                        s.update{it.copy(flows=it.flows.dropId(custom.id))};s.back()
                    }
                }
            }
            if(issue.isNotBlank()){Gap(10);Hint(issue,color=pens.rust)}
        }
    }
}
internal fun MissionRun.freshStep(move:Move):ActionSpec{
    val day=input.day.toString()
    return when(move){
        Move.TODO->step(move,day=day,minutes=25)
        Move.CALENDAR->step(move,day=day,time="14:00",minutes=60)
        Move.ALARM->step(move,time="08:00")
        Move.TIMER->step(move,minutes=10)
        Move.FOCUS->step(move,minutes=25)
        Move.PAGE->step(move,"双语句库")
        Move.SETTINGS->step(move,"系统设置")
        Move.MERGE->step(move,"合并表格",option="unique",format="xlsx")
        Move.GROUP->step(move,option="month")
        Move.ZIP->step(move,"归档文件")
        Move.REPORT->step(move,"工作小结",format="docx")
        Move.STATS,Move.INVENTORY->step(move,move.label,format="xlsx")
        Move.SUMMARY,Move.CONVERT->step(move,move.label,format="docx")
        else->step(move)
    }
}
internal fun MissionRun.canAdd(move:Move):Boolean{
    if(move in neverReplay||steps.size>=20)return false
    if(move.usesFiles&&input.files.isEmpty()&&(!move.canLink||steps.none{it.spec.move.producesFile}))return false
    if(move==Move.REPORT&&input.tasks.isEmpty())return false
    if(move==Move.FOCUS&&steps.any{it.spec.move==Move.FOCUS})return false
    return true
}


@Composable internal fun EditRun(run:MissionRun){
    val s=ui
    if(run.stage!=RunStage.REVIEW){
        Pad("编排步骤"){Hint("请等当前工作完成后再编辑。")};return
    }
    val pending=run.steps.all{it.pending}
    fun reorder(indices:List<Int>){
        try{run.reorder(indices)}
        catch(e:Exception){s.notify(explain(e,"请先检查步骤间的文件来源"))}
    }
    fun swap(i:Int,j:Int){
        if(i !in run.steps.indices||j !in run.steps.indices)return
        val order=run.steps.indices.toMutableList()
        order[i]=j;order[j]=i
        reorder(order)
    }
    val fromPlan=s.pages.getOrNull(s.pages.lastIndex-1)?.let{it.name=="mission"&&it.id==run.id}==true
    Pad("编排步骤",bottom={
        BottomSave(if(fromPlan)"返回计划"else "核对执行计划",run.steps.isNotEmpty()){
            if(fromPlan)s.back()else s.swap("mission",run.id)
        }
    }){
        val total=run.steps.size
        Hint("$total / 20 步　·　手机操作需要单独打开。")
        if(total==0){
            Gap(12)
            SheetNote{Txt("先添加一个步骤",size=19,serif=true);Gap(5);Hint("例如先建待办，再启动一段专注。这里仅组装计划，不会立即执行。")}
        }else{
            run.steps.forEachIndexed{i,row->
                key(row){
                    Column(Modifier.fillMaxWidth().padding(vertical=12.dp)){
                        val spec=row.spec
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Txt("${i+1}    "+spec.move.label,Modifier.weight(1f),size=16,bold=true)
                            if(pending&&total>1){
                                Tool(R.drawable.ic_chevron_up,"上移第${i+1}步",enabled=i>0){
                                    swap(i,i-1)
                                }
                                Tool(R.drawable.ic_chevron_down,"下移第${i+1}步",enabled=i<total-1){
                                    swap(i,i+1)
                                }
                            }
                        }
                        if(spec.head(run.input)!=spec.move.label)Txt(spec.head(run.input),lines=2)
                        Hint(spec.describe(run.input))
                        if(row.pending){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                if(spec.move!=Move.DONE)Inline("修改",icon=R.drawable.ic_edit){s.open("missionEdit",run.id,num=i)}
                                Inline("移除",color=pens.rust){
                                    s.confirm("移除第 ${i+1} 步？","只移除这一步，已完成的工作不变。","移除",true){
                                        if(!run.active&&row.pending)reorder(run.steps.indices.filter{run.steps[it]!==row})
                                    }
                                }
                            }
                        }else Hint(row.state.label)
                    }
                    Rule()
                }
            }
            if(run.flowSpecs().isNotEmpty())Inline("另存为快捷流程",icon=R.drawable.ic_bookmark){s.open("flowSave",run.id)}
        }
        if(total<20){
            for((name,group)in listOf("日序操作" to Pathway.DESK,"手机联动" to Pathway.PHONE,"材料与文件" to Pathway.OUTPUT)){
                val choices=Move.entries.filter{it.path==group&&run.canAdd(it)}
                Label(name)
                if(group==Pathway.OUTPUT&&run.input.files.isEmpty()){
                    Hint("新建流程时选取文件，还可添加归档、合并、统计等步骤。");Gap(8)
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    choices.forEach{m->Pick(m.label){s.open("flowAdd",run.id,text=m.name,num=run.steps.size)}}
                }
            }
        }
    }
}
@Composable internal fun SaveFlow(run:MissionRun){
    val s=ui
    val list=run.flowSpecs()
    if(list.isEmpty()){Pad("保存快捷流程"){Hint("没有可保存的步骤。")};return}
    var title by rememberSaveable{mutableStateOf(run.input.question.substringBefore('\n').officeCut(28))}
    var slide by rememberSaveable{mutableStateOf(true)}
    var selected by rememberSaveable{mutableStateOf(list.indices.filter{n->
        list[n].move !in listOf(Move.DIAL,Move.MAIL)&&list[n].target==""})}
    var generic by rememberSaveable{mutableStateOf(true)}
    var templated by rememberSaveable{mutableStateOf(false)}
    var error by rememberSaveable{mutableStateOf("")}
    val latest=list.mapIndexed{i,op->
        val repl=if(generic&&op.body.isNotBlank()&&op.move in setOf(Move.NOTE,Move.DOCUMENT,Move.SHARE,Move.MAIL))FLOW_BODY else op.body
        val label=if(templated&&op.move !in setOf(Move.SETTINGS,Move.PAGE,Move.DIAL,Move.OPEN,Move.GROUP,Move.ALARM)&&op.title.isNotBlank())FLOW_NAME else op.title
        op.copy(body=repl,title=label)
    }
    val chosen=latest.filterIndexed{i,_->i in selected}
    Pad("保存快捷流程",bottom={BottomSave("确认保存 · ${chosen.size} 步",chosen.isNotEmpty()&&title.isNotBlank()){
        s.work("正在本机保存流程"){
            try{
                val linked=latest.relinked(latest.indices.filter{it in selected})
                val flow=run.saveAs(title,linked,slide,templated,generic)
                s.r.commit{it.rememberFlow(flow)}
                s.working="";s.back();s.notify("已保存到工作助手的快捷流程")
            }catch(t:CancellationException){throw t}
            catch(e:Exception){error=explain(e,"请检查各步骤后再试");s.notify(error)}
        }
    }}){
        Field(title,"给流程起个名字",limit=64){title=it}
        Gap(12);Hint("只保存下面勾选的内容，随加密备份迁移。不会保存文件授权、应用列表、模型密钥或聊天。")
        if(run.steps.size!=list.size){Gap(5);Hint("不保存跳过的操作，以及绑定原文件或具体待办的替换、改期、完成步骤。")}
        if(list.any{it.fromSteps.isNotEmpty()})Hint("已串联的步骤会使用前面的成品。请一起勾选它们需要的来源。")
        if(list.any{it.move.needsDate()})Flag("日期跟着使用当天移动",slide,"例如今天建的明日提醒，下次使用仍安排在基准日后一天。"){slide=it}
        if(list.any{it.body.isNotBlank()&&it.move in setOf(Move.NOTE,Move.DOCUMENT,Move.SHARE,Move.MAIL)}){
            Flag("每次重新填写正文",generic,"所选速记、文稿、分享和邮件共用一份材料。"){generic=it}
        }
        if(list.any{it.title.isNotBlank()&&it.move in setOf(Move.NOTE,Move.DOCUMENT,Move.TODO,Move.CALENDAR,Move.MAP,Move.WEB,Move.MAIL)}){
            Flag("标题换成本次主题",templated,"复用时填写一个共同主题。"){templated=it}
        }
        Label("核对将保存的文字")
        Hint("含电话和收件人的操作默认不选。如要保留，请先核对个人信息。")
        latest.forEachIndexed{i,row->
            val label=row.move.label
            val whenTo=listOf(row.date,row.time,if(row.minutes>0)"${row.minutes} 分钟"else "",row.format).filter{it.isNotBlank()}.joinToString("  ")
            val desc=listOf(row.title,row.target,whenTo,if(row.move.canLink)row.inputsText()else "",row.body).filter{it.isNotBlank()}.joinToString("\n")
            Row(Modifier.fillMaxWidth().clickable{selected=if(i in selected)selected-i else selected+i}.padding(vertical=14.dp)){
                Glyph(if(i in selected)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,21)
                Space()
                Column(Modifier.weight(1f)){
                    Txt("${i+1}  ·  $label",bold=true);Gap(3)
                    Txt(desc.ifBlank{label},size=14,color=pens.soft)
                }
            }
            Rule()
        }
        if(error!=""){Gap();Hint(error,color=pens.rust)}
    }
}
internal fun List<ProducedFile>.shareMany():Intent{
    need(size in 2..20&&all{it.uri.scheme=="content"},"请选择至少两份已保存的文件")
    val files=ArrayList(map{it.uri})
    val intent=Intent(Intent.ACTION_SEND_MULTIPLE).apply{
        type=map{it.mime}.distinct().singleOrNull()?:"*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM,files)
        clipData=ClipData.newRawUri("日序",files.first()).also{clip->files.drop(1).forEach{clip.addItem(ClipData.Item(it))}}
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(intent,"分享已选文件")
}
@Composable internal fun ShareResults(run:MissionRun){
    val s=ui;val c=LocalContext.current
    val done=run.steps.filter{it.state==StepState.OK}.mapNotNull{it.report?.written}.distinctBy{it.uri}
    if(done.isNotEmpty())ReuseProducts(done)
    if(done.size<=1)return
    var share by remember{mutableStateOf(false)}
    Inline("一起分享多份文件",icon=R.drawable.ic_send){share=true}
    if(share){
        var chosen by remember(done){mutableStateOf(done.indices.toList())}
        Question("选择要分享的成品","只将勾选的文件交给你指定的应用。","选择应用",enabled=chosen.isNotEmpty(),close={share=false},body={
            done.forEachIndexed{i,item->
                Flag(item.label,i in chosen,item.mime.substringAfterLast('/').officeCut(45)){
                    chosen=if(it)chosen+i else chosen-i
                }
            }
        }){
            val selected=done.filterIndexed{i,_->i in chosen}
            try{c.startChecked(if(selected.size==1)selected.first().showIntent(true)else selected.shareMany());share=false}
            catch(t:Exception){s.notify(explain(t,"未能启动分享"))}
        }
    }
}

