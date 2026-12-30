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

import android.content.Intent

@Composable internal fun MissionPanel(a:MissionSession,run:MissionRun){
    val s=ui
    val env=run.input
    val target=run.cfg
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->uri?.let{a.destination(run,it)}}
    val label=when(run.stage){
        RunStage.PLANNING->"正在规划"
        RunStage.PREVIEW->"核对材料"
        RunStage.RUNNING->"执行进度"
        RunStage.REVIEW->if(run.steps.isEmpty())"工作计划"else if(run.steps.any{it.pending})"执行计划"else "本次结果"
        RunStage.FAILED->"需要调整"
    }
    var details by rememberSaveable{mutableStateOf(false)}
    Pad(label,actions={
        if(run.stage==RunStage.REVIEW)Tool(R.drawable.ic_layout_list,"编排步骤"){s.open("flowEdit",run.id)}
        if(!run.active)Inline("修改要求"){
            a.revise(run,edit=true)
        }
    },bottom={
        when{
            run.active->BottomSave(if(run.stage==RunStage.PLANNING)"停止规划"else if(run.stop)"正在暂停"else "做完这步后暂停",!run.stop){run.halt()}
            run.stage==RunStage.PREVIEW&&target!=null->BottomSave("允许发送，生成步骤"){a.plan(run)}
            run.stage==RunStage.REVIEW&&run.count>0->{
                if(run.requiresFolder&&run.folder==null)BottomSave("选择保存文件夹"){folder.launch(null)}
                else BottomSave("核对并执行 ${run.count} 步"){
                    val todo=run.steps.filter{it.actionable}
                    val body=todo.map{row->"${run.steps.indexOf(row)+1}. "+row.spec.move.label+"　"+row.spec.head(env).officeCut(46)+
                        if(row.spec.move.canLink)"\n　"+row.spec.inputsText()else ""}.joinToString("\n")
                    s.confirm("执行勾选的 ${todo.size} 步？",body+
                        (if(run.requiresFolder)"\n新文件存到「${run.folderLabel}」，保留原件。"else "")+
                        (if(run.steps.any{it.spec.move.path==Pathway.PHONE&&it.pending})"\n手机操作请逐项点开。"else ""),
                        "确认执行"){a.execute(run)}
                }
            }
        }
    }){
        SheetNote{
            Hint(if(target==null)"在本机处理"else target.model+" · "+target.host())
            Gap(6);SelectionContainer{Txt(env.question,lines=if(details)Int.MAX_VALUE else 5)}
            if(env.question.length>70||env.files.isNotEmpty()||env.tasks.isNotEmpty()||env.previous!=""){
                Inline(if(details)"收起要求"else "查看要求和材料",icon=R.drawable.ic_eye){details=!details}
                if(details){
                    if(env.files.isNotEmpty())Hint(env.files.joinToString("\n"){it.name})
                    if(env.tasks.isNotEmpty())Hint(env.tasks.joinToString("\n"){it.publicText()})
                    if(env.previous!="")Hint(env.previous)
                }
            }
        }
        when(run.stage){
            RunStage.PREVIEW->if(target!=null)ReviewMission(run,target)else{Gap(15);Primary("重新生成步骤"){a.plan(run)}}
            RunStage.PLANNING->{
                Gap(18);LinearProgressIndicator(modifier=Modifier.fillMaxWidth());Gap(14)
                if(run.progress.isEmpty())Hint("正在检查本机材料和可用步骤")
                run.progress.forEachIndexed{i,entry->
                    Row(Modifier.padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                        Glyph(if(i<run.progress.lastIndex)R.drawable.ic_circle_check else R.drawable.ic_clock,18)
                        Space();Txt(entry,size=15)
                    }
                }
                Gap(10);Hint("可以先回到工作助手，进度会保留在最近工作。")
            }
            RunStage.FAILED->{
                Gap(18);Txt(run.error,color=pens.rust);Gap(13)
                Primary("回去修改"){a.revise(run,edit=true)}
                if(target!=null){
                    Gap(9);Primary("重新核对后发送",outline=true){run.stage=RunStage.PREVIEW}
                    Line("检查工作助手的模型",icon=R.drawable.ic_settings){s.open("officeApi")}
                    Hint("更换模型后请回到工作助手重新规划。")
                }
            }
            else->{
                val done=run.stage==RunStage.REVIEW
                if(!run.local){
                    if(run.brief!=""){Gap(14);Hint("模型建议");Gap(4);SelectionContainer{Txt(run.brief)}}
                    if(run.ask!=""){Gap(12);Txt(run.ask,color=pens.rust,bold=true)}
                    Inline(if(run.progress.size>0)"查看规划过程 · ${run.progress.size}"else "查看模型",icon=R.drawable.ic_history){
                        s.confirm("规划过程",run.progress.joinToString("\n"),"知道了"){}
                    }
                }
                val n=run.steps.size
                if(n!=0){
                    Label("$n 个步骤",run.elapsedTitle)
                    if(!done){
                        LinearProgressIndicator(progress={run.current.toFloat()/n},modifier=Modifier.fillMaxWidth())
                        Gap(6);Hint("进度  ${run.current} / $n　"+run.steps.getOrNull(run.current-1)?.spec?.move?.label.orEmpty());Gap(6)
                    }
                    val conflict=run.sourceConflict(run.steps.filter{it.actionable})
                    if(done&&(run.error!=""||conflict!=null)){Hint(conflict?:run.error,color=pens.rust);Gap(7)}
                    if(run.success>0&&done&&run.error==""){Hint("本机已完成 ${run.success} 步，可在对应卡片查看成果。",color=pens.olive);Gap(7)}
                    if(run.requiresFolder&&done){
                        Line("新文件存到",run.folderLabel.ifBlank{"选择允许写入的目标文件夹"},R.drawable.ic_folder,value=if(run.folder!=null)"更换"else ""){
                            folder.launch(null)
                        }
                        Hint("逐个回读核验。同名文件跳过，原件保留。")
                    }
                    if(run.steps.any{it.pending&&it.spec.move.path==Pathway.PHONE}){
                        Gap(8);Hint("需要其他应用的步骤单独点开，未加入批量执行。")
                    }
                    if(run.steps.any{it.spec.move in setOf(Move.TODO,Move.SHIFT,Move.FOCUS)}&&!s.app.notifyOn()){
                        Line("通知未开启","可以记录事项，但无法收到提醒",R.drawable.ic_bell){s.open("remind")}
                    }
                    run.steps.forEachIndexed{i,row->
                        Gap(10);key(row){MissionRow(a,run,i,row)}
                    }
                }
                if(done){
                    Gap(14)
                    FlowRow{
                        Inline("调整或添加步骤",icon=R.drawable.ic_layout_list){s.open("flowEdit",run.id)}
                        if(run.flowSpecs().isNotEmpty())Inline("保存流程",icon=R.drawable.ic_bookmark){s.open("flowSave",run.id)}
                    }
                    ShareResults(run)
                    if(run.steps.isNotEmpty()||run.brief.isNotBlank())WorkReceiptNote(run)
                    if(!run.local){
                        Primary(if(run.ask!="")"补充信息"else "接着提要求",outline=true){a.revise(run)}
                        Gap(5);Hint("会附上当前要求与步骤摘要。下次发送前可展开查看或删去。")
                    }
                    if(run.brief!=""&&!run.local)Inline("把答复转为文稿",icon=R.drawable.ic_file_text){
                        s.board.remember("工作助手",emptyList(),OfficeProposal.Write(OfficeDraft("工作答复",OfficeType.DOC,run.brief)))
                    }
                    Inline("回到工作助手",icon=R.drawable.ic_arrow_left){s.tab("assistant")}
                }
            }
        }
    }
}
@Composable private fun ReviewMission(run:MissionRun,target:ApiLink){
    val env=run.input
    val list=env.job.data
    var original by remember{mutableStateOf(list)}
    var expanded by remember{mutableStateOf("")}
    Label("会发送哪些内容")
    Hint(if(target.tools)"发送当前要求、日期、附件名和勾选的待办。模型可按需读取以下文字、搜索、统计或计算。最多 7 次请求，服务商可能计费。"else
        "发送当前要求、日期和以下资料。模型将直接生成方案，格式出错时最多再试一次。服务商可能计费。")
    Gap(7);Hint("不会发送手机上的应用清单、其他目录和日记。模型不能直接执行步骤。")
    if(env.previous!=""){
        Line("上次的要求和结果","${env.previous.length} 字",R.drawable.ic_history,value=if(expanded=="rev")"收起"else "展开"){expanded=if(expanded=="rev")""else "rev"}
        if(expanded=="rev")SelectionContainer{Txt(env.previous,size=14)}
        Inline("不带上次内容"){run.input=env.copy(previous="")}
    }
    if(env.tasks.isNotEmpty()){
        Label("清单", "${env.tasks.size} 项")
        env.tasks.forEach{entry->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Txt(entry.publicText(),Modifier.weight(1f),14)
                Tool(R.drawable.ic_x,"不发送"+entry.task.title,size=17){run.input=env.copy(tasks=env.tasks-entry)}
            }
        }
    }
    if(list.isNotEmpty()){
        Label("所选材料", "${list.size} 份")
        list.forEachIndexed{i,d->
            val full=original[i]
            Line(d.name,"${d.id} · "+if(d.text.isEmpty())"只发文件名"else "已选 ${d.text.length} / ${d.fullLength} 字",R.drawable.ic_file_text){
                expanded=if(expanded==d.id)""else d.id
            }
            if(d.info!="")Hint(d.info)
            if(expanded==d.id&&full.text.isNotEmpty()){
                fun adjust(text:String){
                    val items=list.toMutableList();items[i]=d.copy(text=text)
                    run.input=env.copy(job=env.job.copy(data=items))
                }
                Inline(if(d.text.isEmpty())"恢复文字"else "只提供文件名"){adjust(if(d.text.isEmpty())full.text else "")}
                if(d.text.isNotBlank())Field(d.text,"材料",multi=true,minLines=3,limit=full.text.length){adjust(it)}
            }
        }
    }
    if(env.previous==""&&env.tasks.isEmpty()&&list.isEmpty()){Gap(11);Hint("本次没有选择资料。")}
    Gap(14)
    Hint("如果涉及合同、隐私或客户信息，请先把不便外发的文字删去。")
}

@Composable internal fun MissionRow(a:MissionSession,run:MissionRun,index:Int,row:WorkStep,inChat:Boolean=false){
    val s=ui;val env=run.input;val spec=row.spec;val op=spec.move
    val context=LocalContext.current
    val inPhone=op.path==Pathway.PHONE
    val ok=row.state==StepState.OK
    val pending=row.pending
    val result=row.report
    val edit=pending&&!run.active
    val heading=spec.head(env)
    var detail by rememberSaveable{mutableStateOf(false)}
    val files=op==Move.GROUP||op==Move.ZIP||op==Move.INVENTORY
    fun pass(cmd:Intent){
        try{
            context.startChecked(cmd)
            row.state=StepState.HANDOFF;row.issue=""
            row.report=WorkReceipt("已打开系统或其他应用，完成情况请到对应应用确认。")
        }catch(e:Exception){
            row.state=StepState.FAILED;row.issue=explain(e,"未能打开")
        }
    }
    var targets by remember{mutableStateOf<List<LocalTarget>?>(null)}
    fun dispatch(){
        if(!edit)return
        if(op==Move.OPEN){
            s.work("查找能打开的应用"){
                val list=withContext(Dispatchers.IO){context.appTargets()}
                if(list.isEmpty())s.notify("本机没有找到可启动的应用")
                else targets=list
            }
        }else if(op==Move.PAGE){
            s.open(agentPages.getValue(spec.title));row.state=StepState.HANDOFF;row.issue="";row.report=WorkReceipt("已打开日序页面")
        }else{
            val desc=listOf(heading,spec.describe(env),if(op==Move.CALENDAR)spec.target else "",spec.body,
                if(op in setOf(Move.ALARM,Move.TIMER))"部分时钟会立即创建提醒，确定后请在时钟中核对。"else
                    "仅将上述内容交给你选择的应用处理。").filter{it!=""}.joinToString("\n")
            s.confirm("${op.label}？",desc,"继续"){pass(spec.phoneIntent(context.packageName))}
        }
    }
    targets?.let{apps->
        var query by remember{mutableStateOf(spec.title)}
        val matches=apps.filter{it.label.contains(query.trim(),true)}
        Question("选择要打开的应用","应用名称和列表只留在手机上。","关闭",cancel="取消",close={targets=null},body={
            Field(query,"搜索应用名称",limit=90){query=it}
            if(matches.isEmpty())Inline("没有匹配项，查看全部"){query=""}
            matches.take(100).forEach{app->
                Line(app.label,app.component.packageName,R.drawable.ic_arrow_up_right){targets=null;pass(app.launch())}
            }
        }){targets=null}
    }
    if(inChat&&inPhone){
        val passed=row.state==StepState.HANDOFF
        Column(Modifier.fillMaxWidth().background(pens.wash,corner).padding(horizontal=13.dp,vertical=9.dp)){
            Txt(heading,bold=true)
            Hint(if(passed)"已打开，请在对应应用中核对"else spec.describe(env))
            if(spec.body.isNotBlank())Txt(spec.body.officeCut(600),size=15)
            if(row.issue.isNotBlank())Hint(row.issue,color=pens.rust)
            if(!passed)Inline(op.label,icon=R.drawable.ic_arrow_up_right,enabled=edit,click=::dispatch)
        }
        return
    }
    Column(Modifier.fillMaxWidth().background(pens.white,corner).border(1.dp,pens.rule,corner).padding(13.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            val tint=if(row.state==StepState.FAILED||row.state==StepState.PARTIAL)pens.rust else pens.olive
            Box(Modifier.size(28.dp).background(if(inPhone)pens.blush else pens.wash,CircleShape),contentAlignment=Alignment.Center){
                if(ok)Glyph(R.drawable.ic_check,16) else Txt((index+1).toString(),size=14,color=if(inPhone)pens.rust else pens.olive,bold=true)
            }
            Space(9);Txt(op.label,Modifier.weight(1f),15,bold=true)
            if(edit&&!inPhone){
                Tool(if(row.enabled)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,
                    (if(row.enabled)"取消勾选"else "勾选")+"第${index+1}步",size=22){row.enabled=!row.enabled;run.error=""}
            }else Txt(if(!row.enabled)"未勾选"else if(pending&&inPhone)"单独打开"else row.state.label,size=14,color=tint)
        }
        if(heading!=op.label){Gap(5);Txt(heading,bold=true,through=!row.enabled)}
        Gap(4);Hint(spec.describe(env))
        if(op==Move.CALENDAR&&spec.target.isNotBlank())Hint("地点　"+spec.target)
        if(op==Move.TODO||op==Move.SHIFT){
            val t=spec.toTask(env)
            val conflict=book.others(t).clashes(t)
            val newConflict=run.steps.any{other->
                if(other===row||!other.actionable||other.spec.move !in listOf(Move.SHIFT,Move.TODO))false
                else{
                    val peer=other.spec.toTask(env)
                    peer.day==t.day&&listOf(peer).clashes(t).isNotEmpty()
                }
            }
            if(pending&&(conflict.isNotEmpty()||newConflict)){
                Gap(4);Hint("时段与其他待办重叠，可修改时间。",color=pens.rust)
            }
        }
        if(spec.body.isNotBlank()&&op!=Move.REPLACE){
            Gap(6)
            SelectionContainer{Txt(spec.body,size=15,lines=if(detail)Int.MAX_VALUE else 3)}
        }
        if(files||spec.body.isNotBlank()&&op!=Move.REPLACE||op==Move.REPORT){
            Inline(if(detail)"收起内容"else if(files)"查看清单"else "展开内容"){detail=!detail}
            if(detail){
                val text=if(spec.fromSteps.isNotEmpty())spec.fromSteps.joinToString("\n"){n->
                    val source=run.steps[n-1]
                    "第 $n 步 · "+(source.report?.written?.label?:source.spec.head(env))
                }else when(op){
                    Move.INVENTORY->env.indexTable()
                    Move.GROUP,Move.ZIP->env.copies(spec).joinToString("\n"){it.src.name+" → "+it.destination}
                    Move.REPORT->env.report(spec.fileType(OfficeType.DOC))
                    else->""
                }
                if(text!="")SelectionContainer{Txt(text,size=14)}
            }
        }
        if(row.issue!=""){Gap(6);Hint(row.issue,color=pens.rust)}
        if(result!=null){
            Gap(6);Hint(result.detail,color=if(result.incomplete)pens.rust else pens.olive)
            val wrote=result.written
            if(wrote!=null){
                Row{
                    for(share in listOf(false,true))Inline(if(share)"分享文件"else "打开文件",icon=if(share)R.drawable.ic_send else R.drawable.ic_external_link){
                        try{context.startChecked(wrote.showIntent(share))}catch(_:Exception){s.notify("请到保存目录打开文件")}
                    }
                }
            }
            val record=result.change
            if(record!=null&&ok){
                Row{
                    record.open?.let{go->Inline("查看",icon=R.drawable.ic_eye){s.open(go.name,go.id)}}
                    Inline("撤回这步",enabled=!run.active,icon=R.drawable.ic_arrow_back){a.undo(run,row)}
                }
            }
        }
        if(edit){
            Row(verticalAlignment=Alignment.CenterVertically){
                if(inPhone)Inline(if(op==Move.PAGE)"现在打开"else "交给手机",icon=R.drawable.ic_arrow_up_right){dispatch()}
                else if(row.enabled)Inline("只做这步",enabled=(op.path!=Pathway.OUTPUT||run.folder!=null)&&run.sourceConflict(listOf(row))==null,icon=R.drawable.ic_player_play){
                    s.confirm("${op.label}？",heading+"\n"+spec.describe(env)+if(op.path==Pathway.OUTPUT)"\n新文件存到「${run.folderLabel}」。"else "","确认执行"){a.execute(run,row)}
                }
                Spacer(Modifier.weight(1f))
                if(op!=Move.DONE)Inline("修改",icon=R.drawable.ic_edit){s.open("missionEdit",run.id,num=index)}
                if(inPhone)Inline("跳过"){row.state=StepState.SKIPPED}
            }
        }
        if(row.state==StepState.SKIPPED&&!run.active)Inline("重新启用"){row.state=StepState.PENDING}
    }
}

@Composable internal fun EditMove(a:MissionSession,run:MissionRun,index:Int,added:String=""){
    val s=ui;val item=run.steps.getOrNull(index)
    val fresh=Move.entries.firstOrNull{it.name==added}
    if(run.active||run.stage!=RunStage.REVIEW||(fresh==null&&(item==null||!item.pending))||
        (fresh!=null&&(!run.canAdd(fresh)||index!=run.steps.size))){
        LaunchedEffect(Unit){s.back()};return
    }
    val old=if(fresh==null)checkNotNull(item).spec else run.freshStep(fresh)
    val op=old.move
    var title by remember{mutableStateOf(old.title)}
    var body by remember{mutableStateOf(old.body)}
    var day by remember{mutableStateOf(old.date)}
    var time by remember{mutableIntStateOf(old.minute)}
    var length by remember{mutableStateOf(if(old.minutes==0)""else old.minutes.toString())}
    var target by remember{mutableStateOf(old.target)}
    var option by remember{mutableStateOf(old.option)}
    var format by remember{mutableStateOf(old.format)}
    var linked by remember{mutableStateOf(old.fromSteps)}
    var issue by remember{mutableStateOf("")}
    fun update(){
        try{
            val next=old.copy(title=if(op==Move.GROUP&&option!="rename")""else title.trim(),body=body,date=day,time=time.hm(),
                minutes=if(length=="")0 else length.toIntOrNull()?:-1,target=target.trim(),option=option,format=format,fromSteps=linked)
            val all=if(fresh==null)run.steps.map{if(it===item)next else it.spec}else run.steps.map{it.spec}+next
            MissionReply(steps=all).checked(run.input)
            if(fresh==null)requireNotNull(item).reset(next)else run.steps.add(WorkStep(next))
            run.error="";s.back()
        }catch(e:Exception){issue=explain(e,"请检查这一步的内容")}
    }
    Pad(if(fresh!=null)"添加第 ${index+1} 步"else "修改第 ${index+1} 步",bottom={BottomSave(if(fresh!=null)"添加到计划"else "更新步骤"){update()}}){
        Txt(op.label,size=19,bold=true)
        if(op.usesFiles){
            Gap(8)
            val previous=if(op.canLink)run.steps.take(index).withIndex().filter{it.value.spec.move.producesFile}else emptyList()
            if(previous.isEmpty())Hint("使用本次所选 ${run.input.files.size} 份文件，执行前需选保存目录。")
            else{
                Label("文件来源")
                Hint("从原文件或前面生成的成品中选择。每份成品都会重新校验。")
                if(run.input.files.isNotEmpty())Flag("本次所选原文件",linked.isEmpty(),"共 ${run.input.files.size} 份"){linked=emptyList()}
                for((pos,parent)in previous){
                    val n=pos+1
                    val display=parent.report?.written?.label?:parent.spec.head(run.input)
                    Flag("用第 $n 步的文件",n in linked,display){
                        linked=if(it)(linked+n).distinct().sorted()else linked-n
                    }
                }
                if(linked.isEmpty()&&run.input.files.isEmpty())Hint("请选择一个或多个来源。",color=pens.rust)
                else Hint(if(linked.isEmpty())"已选原文件"else "使用第 "+linked.joinToString("、")+" 步的成品",color=pens.olive)
            }
        }
        if(op==Move.GROUP){
            val kinds=linkedMapOf("month" to "按月","type" to "按类型","copy" to "复制","rename" to "改名")
            Gap(12);Choices(kinds.values.toList(),kinds.keys.indexOf(option)){option=kinds.keys.elementAt(it)}
        }
        when(op){
            Move.PAGE,Move.SETTINGS->{
                val choices=if(op==Move.PAGE)agentPages.keys.toList()else systemPanels
                Gap(15)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                    choices.forEach{value->Pick(value,value==title){title=value}}
                }
            }
            Move.SHIFT->Hint("待办　"+old.head(run.input))
            Move.DIAL,Move.SHARE->Unit
            else->if(op!=Move.GROUP||option=="rename"){
                Gap();Field(title,when(op){
                    Move.REPLACE->"要替换的文字";Move.GROUP->"新文件名前缀";Move.OPEN->"应用名";Move.MAP->"地点";Move.WEB->"搜索关键词"
                    else->"标题"
                },limit=150){title=it}
            }
        }
        if(op in listOf(Move.DIAL,Move.MAIL,Move.CALENDAR)){
            Gap();Field(target,when(op){Move.DIAL->"电话号码";Move.MAIL->"收件人邮箱（可留空）";else->"活动地点（可留空）"},limit=220){target=it}
        }
        if(op in listOf(Move.NOTE,Move.DOCUMENT,Move.SHARE,Move.MAIL,Move.REPLACE,Move.TODO,Move.CALENDAR)){
            Gap();Field(body,when(op){Move.TODO,Move.CALENDAR->"说明（可留空）";Move.REPLACE->"替换后的文字";else->"正文"},multi=true,
                minLines=if(op==Move.DOCUMENT)9 else 3,limit=30000){body=it}
        }
        if(op in listOf(Move.NOTE,Move.DOCUMENT,Move.SHARE,Move.MAIL,Move.TODO)){
            val material=run.input.job.data.firstOrNull{it.id=="draft"}?.text.orEmpty()
            FlowRow{
                if(material!="")Inline("填入所选材料",icon=R.drawable.ic_copy){body=material}
                if(run.brief.isNotBlank()&&!run.local)Inline("引用模型答复",icon=R.drawable.ic_copy){body=run.brief}
                val products=run.steps.filter{it!==item&&it.spec.body.isNotBlank()&&it.spec.move in listOf(Move.DOCUMENT,Move.NOTE,Move.MAIL,Move.SHARE)}
                products.take(4).forEach{v->
                    Inline("沿用第 ${run.steps.indexOf(v)+1} 步正文"){body=v.spec.body}
                }
            }
        }
        if(op in listOf(Move.CALENDAR,Move.SHIFT,Move.TODO))DayChoice("日期",day,clear=op!=Move.CALENDAR){day=it}
        if(op in listOf(Move.CALENDAR,Move.ALARM,Move.TODO,Move.SHIFT))TimeChoice("时刻",time,"未指定",clear=op==Move.TODO){time=it}
        if(op in listOf(Move.CALENDAR,Move.TODO,Move.SHIFT,Move.FOCUS,Move.TIMER)){
            Gap(9);Field(length,"时长（分钟）",numeric=true,limit=4){length=it.filter{c->c.isDigit()}}
        }
        if(op in listOf(Move.SHIFT,Move.TODO)&&time>=0){
            Flag("到点提醒",option=="alert"||option==""&&op==Move.SHIFT&&run.input.task(target).task.alert>=0){option=if(it)"alert"else "silent"}
        }
        if(op in listOf(Move.REPORT,Move.DOCUMENT,Move.INVENTORY,Move.SUMMARY,Move.STATS,Move.MERGE,Move.CONVERT)){
            val forms=when(op){
                Move.INVENTORY,Move.MERGE,Move.STATS->listOf(OfficeType.XLS,OfficeType.CSV)
                Move.REPORT->listOf(OfficeType.DOC,OfficeType.XLS,OfficeType.PDF,OfficeType.MD)
                else->OfficeType.entries.toList()
            }
            Label("生成格式")
            FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                forms.forEach{f->Pick(f.title,f.ext==format.ifBlank{forms.first().ext}){format=f.ext}}
            }
        }
        if(op==Move.MERGE)Flag("合并时去重",option=="unique"){option=if(it)"unique"else ""}
        if(issue.isNotEmpty()){Gap(8);Hint(issue,color=pens.rust)}
    }
}
