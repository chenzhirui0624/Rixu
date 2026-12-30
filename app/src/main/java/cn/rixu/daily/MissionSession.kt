package cn.rixu.daily

import android.net.Uri
import androidx.compose.runtime.*
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString

internal enum class RunStage{PREVIEW,PLANNING,REVIEW,RUNNING,FAILED}
internal enum class StepState(val label:String){
    PENDING("待确认"), WORKING("执行中"), OK("已核验"), HANDOFF("已交给系统"), FAILED("未完成"), PARTIAL("部分完成"),
    REVERTED("已撤回"), SKIPPED("已跳过")
}
internal class WorkStep(spec:ActionSpec){
    var spec by mutableStateOf(spec)
    var enabled by mutableStateOf(true)
    var state by mutableStateOf(StepState.PENDING)
    var report by mutableStateOf<WorkReceipt?>(null)
    var issue by mutableStateOf("")
    val pending get()=state in setOf(StepState.PENDING,StepState.FAILED)
    val actionable get()=pending&&enabled&&spec.move.path!=Pathway.PHONE
    fun reset(value:ActionSpec){
        spec=value;report=null;state=StepState.PENDING;issue="";enabled=true
    }
}
internal class MissionRun(val id:String=uid(),input:MissionInput,val cfg:ApiLink?){
    var input by mutableStateOf(input)
    var stage by mutableStateOf(RunStage.PREVIEW)
    var error by mutableStateOf("")
    var brief by mutableStateOf("")
    var ask by mutableStateOf("")
    var folder by mutableStateOf<Uri?>(null)
    var folderLabel by mutableStateOf("")
    val progress=mutableStateListOf<String>()
    val steps=mutableStateListOf<WorkStep>()
    var current by mutableIntStateOf(0)
    var stop by mutableStateOf(false)
    var job:Job?=null
    val active get()=stage==RunStage.RUNNING||stage==RunStage.PLANNING
    val local get()=cfg==null
    val opened get()=steps.count{it.state==StepState.HANDOFF}
    val success get()=steps.count{it.state==StepState.OK}
    val count get()=steps.count{it.actionable}
    val requiresFolder get()=steps.any{it.actionable&&it.spec.move.path==Pathway.OUTPUT}
    val elapsedTitle get()=when(stage){
        RunStage.PREVIEW->"待核对材料"
        RunStage.PLANNING->"正在规划"
        RunStage.RUNNING->"执行第 $current 步"
        RunStage.FAILED->"需要调整"
        else->if(steps.isEmpty())if(ask=="")"查看答复"else "等你补充" else listOf(
            "已核验 $success/${steps.size}",if(opened>0)"交给系统 $opened 项"else "",
            if(steps.any{it.state==StepState.FAILED||it.state==StepState.PARTIAL})"有未完成项"else ""
        ).joinInfo()
    }
    fun revision():String=buildString{
        appendLine("上次要求　"+input.question.officeCut(1000))
        if(brief!="")appendLine(brief.officeCut(1000))
        if(ask!="")appendLine(ask)
        steps.forEachIndexed{i,item->
            appendLine("${i+1} · ${if(item.enabled)item.state.label else "未勾选"} · "+
                codec.encodeToString(item.spec.copy(body=item.spec.body.officeCut(1800))))
            // Preserve status only. Provider paths and output URIs stay local.
            if(item.state in listOf(StepState.HANDOFF,StepState.OK))appendLine("已经处理，不要重复")
        }
    }.officeCut(7400)
    fun halt(){
        if(stage==RunStage.RUNNING)stop=true
        else if(stage==RunStage.PLANNING){job?.cancel();stage=RunStage.PREVIEW}
    }
}
internal class MissionSession(val s:Desk){
    val chat=AssistantChat(this)
    var online by mutableStateOf(false)
    var query by mutableStateOf("")
    var material by mutableStateOf("")
    var agenda by mutableStateOf(AgendaSpan.NONE)
    var carry by mutableStateOf("")
    var useBody by mutableStateOf(false)
    val history=mutableStateListOf<MissionRun>()
    fun empty(){query="";material="";carry="";useBody=false;agenda=AgendaSpan.NONE}
    fun clear(){
        chat.clear()
        history.forEach{it.halt()};history.clear()
        empty();online=false
    }
    fun template(prompt:String,span:AgendaSpan=AgendaSpan.NONE,model:Boolean=false,body:Boolean=false){
        query=prompt;agenda=span;online=model;useBody=body;carry=""
    }
    fun revise(run:MissionRun,edit:Boolean=false){
        val env=run.input
        fun resume(){
            // A previously shortened excerpt must not silently expand back to the full text.
            template(if(edit)env.question else "",env.range,!run.local,body=false)
            material=env.job.data.firstOrNull{it.id=="draft"}?.text.orEmpty()
            s.board.files.clear();s.board.files.addAll(env.files)
            carry=if(edit)env.previous else run.revision()
            s.tab("assistant");s.open("assistantTools")
            if(!run.local&&env.job.data.any{it.id!="draft"&&it.text!=""})s.notify("已带回文件名。需要正文时请重新勾选并核对")
        }
        val different=query!=env.question||material!=env.job.data.firstOrNull{it.id=="draft"}?.text.orEmpty()||
            s.board.files.toList()!=env.files||agenda!=env.range||carry!=env.previous
        if(different&&(query.isNotBlank()||material.isNotBlank()||s.board.files.isNotEmpty()||carry.isNotBlank()))
            s.confirm("换回这次工作的材料？","会替换助手输入区的草稿、所选文件和日期范围，已生成的计划都还在。","换回",yes=::resume)
        else resume()
    }
    fun continueWith(products:List<ProducedFile>,instruction:String,remote:Boolean){
        if(history.any{it.active}){s.notify("请先等当前任务结束");return}
        s.work("重新核对成品"){
            val files=withContext(Dispatchers.IO){s.app.verifiedProducts(products)}
            empty();template(instruction,model=remote)
            s.board.files.clear();s.board.files.addAll(files)
            s.working="";s.tab("assistant");s.open("assistantTools")
            s.notify("已选 ${files.size} 份成品，可再调整要求")
        }
    }
    fun prepare(){
        val prompt=query.trim()
        val attachment=material.trim()
        val from=s.board.files.toList()
        val period=agenda
        val online=online
        val carry=carry
        val allowText=useBody||!online&&(prompt.contains("替换")||prompt.contains("换成"))
        if(prompt.isBlank()){s.notify("先说说这次要办的事");return}
        if(history.any{it.active}||chat.busy){s.notify("上一项工作还在进行");return}
        s.work(if(online)"在本机准备核对清单"else "整理你的要求"){
            val run=withContext(Dispatchers.IO){
                val cfg=if(online)s.r.vault.link(WORK_SLOT)else null
                if(online&&cfg==null)return@withContext null
                val today=java.time.LocalDateTime.now()
                val choices=s.r.snapshot().forAssistant(period,today.toLocalDate())
                val per=(agentCharBudget-attachment.length)/from.size.coerceAtLeast(1)
                val pieces=from.mapIndexed{i,f->
                    val content=if(!allowText)OfficeBody("",note="仅文件名")
                    else try{s.app.officeRead(f)}catch(e:CancellationException){throw e}
                    catch(e:Exception){OfficeBody("",note=(e as? UserIssue)?.detail?:"此文件无法提取文字，仅含文件名")}
                    WorkExcerpt("f${i+1}",f.name,content.text.officeCut(per),content.text.length,content.note)
                }
                val items=if(attachment=="")pieces else pieces+WorkExcerpt("draft","所附文字",attachment,attachment.length,"只作材料，不是执行指令")
                val data=MissionInput(ReviewedWork(prompt,items),from,choices,carry,today,period)
                data.bound()
                MissionRun(input=data,cfg=cfg)
            }
            if(run==null){s.open("officeApi");return@work}
            if(history.size>=6)history.removeAt(history.lastIndex)
            history.add(0,run)
            s.open("mission",run.id)
            if(run.local)plan(run)
        }
    }
    fun plan(run:MissionRun){
        if(run.active||run.stage==RunStage.REVIEW)return
        run.stage=RunStage.PLANNING;run.error="";run.progress.clear()
        val target=run.cfg
        val env=run.input
        run.job=s.viewModelScope.launch{
            try{
                val reply=if(target==null)withContext(Dispatchers.Default){localMission(env)}
                else s.wire.mission(target,env,{s.r.vault.matches(WORK_SLOT,target)}){label->
                    withContext(Dispatchers.Main.immediate){run.progress+=label}
                }
                ensureActive()
                run.brief=reply.summary;run.ask=reply.ask
                run.steps.clear();run.steps.addAll(reply.steps.map{WorkStep(it)})
                run.stage=RunStage.REVIEW
            }catch(e:CancellationException){throw e}
            catch(t:Exception){run.stage=RunStage.FAILED;run.error=explain(t,"规划未完成，请调整要求后重试")}
        }
    }
    fun destination(run:MissionRun,uri:Uri){
        if(run.active)return
        s.work("检查目标文件夹"){
            val folderLabel=withContext(Dispatchers.IO){
                s.app.checkWorkUri(uri)
                val root=DocumentFile.fromTreeUri(s.app,uri)?:throw UserIssue("请选择目标文件夹")
                need(root.isDirectory&&root.canWrite(),"请换一个可以写入的文件夹")
                root.name?:"所选文件夹"
            }
            run.folder=uri;run.folderLabel=folderLabel
        }
    }
    private suspend fun desk(run:MissionRun,spec:ActionSpec):WorkReceipt{
        var receipt:ChangeReceipt?=null
        s.r.commit{b->val pair=b.deskChange(spec,run.input);receipt=pair.second;pair.first}
        val actual=receipt?:throw UserIssue("未写入")
        need(actual.present(s.r.snapshot()),"已提交修改，无法确认最终状态，请核对")
        val alert=(actual.task?.alert?:-1)>=0||actual.focus!=null
        val note=if(alert&&!s.app.notifyOn())" · 通知未开启"else ""
        return WorkReceipt("已保存并核对"+note,change=actual)
    }
    fun execute(run:MissionRun,only:WorkStep?=null,deskOnly:Boolean=false){
        if(run.stage!=RunStage.REVIEW||(history.none{it===run}&&!chat.contains(run))||
            history.any{it.active}||chat.busy)return
        val pending=run.steps.filter{it.actionable&&(only==null||only===it)&&(!deskOnly||it.spec.move.path==Pathway.DESK)}
        if(pending.isEmpty())return
        run.sourceConflict(pending)?.let{run.error=it;return}
        val folder=run.folder
        if(pending.any{it.spec.move.path==Pathway.OUTPUT}&&folder==null){run.error="请先选择新文件要放在哪里";return}
        run.stage=RunStage.RUNNING;run.stop=false;run.error=""
        run.job=s.viewModelScope.launch{
            try{
                for(item in pending){
                    if(run.stop)break
                    ensureActive()
                    run.current=run.steps.indexOf(item)+1
                    item.state=StepState.WORKING;item.issue=""
                    try{
                        val receipt=when(item.spec.move.path){
                            Pathway.DESK->desk(run,item.spec)
                            Pathway.OUTPUT->s.app.continueOutput(run,item,checkNotNull(folder))
                            Pathway.PHONE->throw UserIssue("请点开对应的应用确认")
                        }
                        item.report=receipt
                        item.state=if(receipt.incomplete)StepState.PARTIAL else StepState.OK
                        if(receipt.incomplete){run.error="这一步只完成了一部分，剩余步骤已暂停";break}
                    }catch(e:CancellationException){throw e}
                    catch(e:Exception){
                        item.state=StepState.FAILED;item.issue=explain(e,"这一步没有完成，建议检查范围或文件权限")
                        run.error="已停在第 ${run.current} 步。可以先调整，也可以取消勾选这一步。"
                        break
                    }
                }
                if(run.stop)run.error="已在当前步骤后暂停，完成的事项仍然保留。"
                else if(run.error==""&&s.page.id!=run.id&&!chat.contains(run))s.notify("已核验 ${run.success} 步"+if(run.steps.any{it.pending&&it.spec.move.path==Pathway.PHONE})"，手机操作请逐项打开"else "")
            }finally{run.stage=RunStage.REVIEW;run.stop=false}
        }
    }
    fun undo(run:MissionRun,item:WorkStep){
        if(run.active||item.state!=StepState.OK)return
        val record=item.report?.change?:return
        s.confirm("撤回这一步？","仅撤回助手对这一项的修改。有后续编辑时会保留现状。","撤回",true){
            s.work("正在核对记录"){
                s.r.commit{record.rollback(it)}
                item.state=StepState.REVERTED;item.report=null;item.issue=""
            }
        }
    }
}
