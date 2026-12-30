package cn.rixu.daily

import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.LocalDateTime

internal class ChatTurn(val question:String,val model:String="",val names:List<String> = emptyList()){
    val id=uid()
    var text by mutableStateOf("")
    var status by mutableStateOf("")
    var failure by mutableStateOf("")
    var info by mutableStateOf("")
    var suggestModel by mutableStateOf(false)
    var run by mutableStateOf<MissionRun?>(null)
    val products=mutableStateListOf<ChatFile>()
    var table:ChatReport?=null
    var restored=false
    var finished by mutableStateOf(false)
    fun line(context:Boolean):TalkLine?{
        if(!finished||failure.isNotBlank())return null
        val actions=run
        val body=buildString{
            append(text)
            actions?.steps?.forEach{r->
                if(r.spec.move.path==Pathway.OUTPUT)return@forEach
                append("\n").append(r.spec.head(actions.input)).append(" · ").append(r.state.label)
                if(context&&r.state in setOf(StepState.OK,StepState.HANDOFF))append("，不要重复")
            }
            if(context)products.lastOrNull()?.draft?.let{d->
                append("\n文稿《").append(d.title).append("》\n").append(d.text.officeCut(4000))
            }
        }.trim().officeCut(12000)
        if(body.isBlank())return null
        return TalkLine(question,body)
    }
    fun release(){
        products.forEach{it.close()}
        products.clear()
        run=null;table=null
    }
}
internal class ChatReview(val turn:ChatTurn,val env:MissionInput,val service:ApiLink,val files:ChatMaterials,val reason:String){
    var omitText by mutableStateOf(false)
    var skipHistory by mutableStateOf(false)
}
private data class ChatGrant(val service:ApiLink,val files:ChatMaterials,val tasks:List<SelectedTask>,val range:AgendaSpan,val namesOnly:Boolean)

internal class AssistantChat(val a:MissionSession){
    val s get()=a.s
    private val w get()=s.board
    val turns=mutableStateListOf<ChatTurn>()
    val recent=mutableStateListOf<AssistantLog>()
    var thread by mutableStateOf(uid())
    var localOnly by mutableStateOf(false)
    var preparing by mutableStateOf(false)
    var review by mutableStateOf<ChatReview?>(null)
    var jump by mutableIntStateOf(0)
    private var grant:ChatGrant?=null
    private var source:ChatMaterials?=null
    private var tableCache:List<Grid>?=null
    private var beginContext=0
    private var lastModel:ApiLink?=null
    private var needsReview=false
    private var worker:Job?=null
    private var statusTurn:ChatTurn?=null
    var preview by mutableStateOf<ChatFile?>(null)
    var choosing by mutableStateOf<ChatFile?>(null)
    var folder by mutableStateOf<MissionRun?>(null)
    val busy get()=preparing||review!=null||turns.any{it.run?.active==true}
    val dirty get()=turns.isNotEmpty()||recent.isNotEmpty()||preview!=null
    fun contains(run:MissionRun)=turns.any{it.run===run}
    private fun textHistory()=turns.mapNotNull{it.line(false)}
    fun snapshot():AssistantLog?{
        val lines=textHistory()
        if(lines.isEmpty())return null
        return AssistantLog(thread,lines)
    }
    fun keep(){
        val saved=snapshot()?:return s.notify("有回复后就能保存对话")
        if(!saved.wellFormed()){s.notify("对话较长，请分段复制到速记");return}
        s.confirm("保存这段对话？","保存问答文字，随完整备份迁移。附件、成品、临时权限和操作按钮不会保存。","保存"){
            s.work("正在保存对话"){
                s.r.commit{b->
                    val list=b.conversations.put(saved)
                    need(list.size<=30,"已保存 30 段对话，请先移除不再使用的记录")
                    b.copy(conversations=list)
                }
                s.notify("已保存到对话记录")
            }
        }
    }
    fun forget(id:String){
        s.confirm("移除这段对话？","保存在手机其他位置的文件不受影响。","移除",true){
            recent.removeAll{it.id==id}
            s.update{it.copy(conversations=it.conversations.filterNot{c->c.id==id})}
            if(id==thread&&!busy)reset()
        }
    }
    private fun reset(){
        worker?.cancel();worker=null;statusTurn=null;preparing=false;review=null
        a.history.removeAll{contains(it)&&!it.active}
        turns.forEach{it.release()};turns.clear();preview=null;choosing=null;folder=null
        grant=null;source=null;tableCache=null;lastModel=null;beginContext=0;needsReview=false
        thread=uid();jump++
    }
    fun clear(){recent.clear();reset();localOnly=false}
    fun newThread(entry:AssistantLog?=null,clean:Boolean=true){
        if(busy){s.notify("请先等当前回复结束，或点停止");return}
        if(entry?.id==thread)return
        val pending=snapshot()
        if(pending!=null){
            recent.removeAll{it.id==pending.id}
            recent.add(0,pending)
            while(recent.size>8)recent.removeAt(recent.lastIndex)
        }
        reset()
        if(clean){w.files.clear();a.empty()}
        localOnly=false
        if(entry!=null){
            thread=entry.id
            entry.lines.forEach{l->turns.add(ChatTurn(l.question).apply{text=l.answer;finished=true;restored=true})}
            needsReview=true
        }
    }
    fun open(entry:AssistantLog?=null){
        if(busy)return
        fun proceed(){newThread(entry)}
        val haveFiles=turns.any{it.products.any{f->f.saved==null}}
        if(haveFiles||a.query.isNotBlank())s.confirm(if(entry==null)"开始新对话？"else "切换对话？",
            if(haveFiles)"未另存的文件会关闭。对话文字在本次使用期间仍可查看。"else "输入框里的这段文字还没有发送。","继续",yes=::proceed)
        else proceed()
    }
    fun trimContext(){
        grant=null;source=null;tableCache=null;beginContext=turns.size;lastModel=null;needsReview=false
    }
    fun toggleLocal(){
        if(!busy){localOnly=!localOnly;trimContext()}
    }
    fun remove(f:OfficeFile){if(!busy){w.files.remove(f);trimContext()}}
    fun stop(){
        val t=statusTurn?:return
        if(!preparing&&review==null)return
        worker?.cancel();worker=null;review=null;preparing=false;statusTurn=null
        t.failure="已停止";t.status="";jump++
    }
    fun retract(){
        val t=review?.turn?:return
        if(turns.lastOrNull()===t)turns.removeAt(turns.lastIndex)
        a.query=t.question
        review=null;statusTurn=null;preparing=false;jump++
    }
    fun share(){
        val r=review?:return
        if(turns.lastOrNull()!==r.turn)return
        review=null
        var input=if(r.omitText)r.env.shrinkToNames()else r.env
        if(r.skipHistory){input=input.copy(previous="");beginContext=turns.lastIndex}
        launch(r.turn){
            withContext(Dispatchers.IO){s.r.vault.matches(WORK_SLOT,r.service)}
            grant=ChatGrant(r.service,r.files,r.env.tasks,r.env.range,r.omitText)
            respond(r.turn,input,r.service,emptyList())
        }
    }
    private fun launch(t:ChatTurn,block:suspend ()->Unit){
        statusTurn=t;preparing=true
        worker=s.viewModelScope.launch{
            try{block()}
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                if(statusTurn===t){
                    t.failure=explain(e,"这次没能处理完，检查附件和模型设置后再试")
                    t.status=""
                    if(t.failure.hasAny("联网","服务","模型","API","密钥"))t.suggestModel=true
                }
            }finally{
                if(statusTurn===t){
                    preparing=false
                    if(review==null){statusTurn=null;worker=null}
                    jump++
                }
            }
        }
    }
    fun send(service:ApiLink?,retry:String?=null){
        if(busy||a.history.any{it.active}){s.notify("上个请求还没结束");return}
        val selected=w.files.toList()
        val notes=a.material.trim()
        val range=a.agenda
        val target=if(localOnly)null else service
        val q=chatQuestion(retry?:a.query,selected.isNotEmpty()||notes.isNotEmpty()||range!=AgendaSpan.NONE)
        if(q.isBlank())return
        if(q.length>4000){s.notify("消息过长，可以把长文字作为材料附上");return}
        val labels=selected.map{it.name}+(if(notes.isBlank())emptyList()else listOf("文字材料"))+
            (if(range==AgendaSpan.NONE)emptyList()else listOf(range.label+"的待办"))
        val t=ChatTurn(q,target?.model.orEmpty(),labels)
        if(turns.size>=40){s.notify("这段对话已经有 40 条消息，请另开一段");return}
        val ongoing=turns.drop(beginContext)
        val previous=ongoing.mapNotNull{it.line(true)}
        val last=ongoing.lastOrNull{it.finished&&it.failure.isBlank()}
        val previousDraft=last?.products?.lastOrNull{it.draft!=null}?.draft
        val follow=if(previousDraft!=null)TalkLine(last.question,previousDraft.text)else previous.lastOrNull()
        val changed=previous.isNotEmpty()&&(lastModel!=target||needsReview)
        if(retry==null)a.query=""
        t.status=if(selected.isEmpty())"正在整理"else "正在读取附件"
        turns.add(t);jump++
        launch(t){
            val time=LocalDateTime.now().withSecond(0).withNano(0)
            val tasks=withContext(Dispatchers.IO){s.r.snapshot().forAssistant(range,time.toLocalDate())}
            val requested=focusOf(q,selected)
            val cache=source?.takeIf{it.selected==selected&&it.copied==notes&&(requested==null||it.focus==requested)}
            val cached=cache?.takeIf{it.unreadable.isEmpty()&&(target!=null||it.focus==requested&&tableCache!=null)}
            val grids=mutableListOf<Grid>()
            var n=0
            var tooBig=false
            val materials=if(cached!=null){
                if(target==null)grids.addAll(tableCache.orEmpty())
                cached
            }else withContext(Dispatchers.IO){
                prepareChatFiles(selected,notes,requested){f->
                    ensureActive()
                    val doc=s.app.officeRead(f)
                    n+=doc.text.length
                    if(target==null&&doc.grids.isNotEmpty()){
                        if(n<=workCharLimit)grids+=doc.grids else tooBig=true
                    }
                    doc
                }
            }
            currentCoroutineContext().ensureActive()
            if(target==null&&(tooBig||n>workCharLimit&&grids.isNotEmpty()))throw UserIssue("表格较大，请分开选择，以便完整核算")
            source=materials
            tableCache=if(target==null)grids.toList()else null
            val input=MissionInput(ReviewedWork(q,materials.data),selected,tasks,
                previous.dialogueContext(),time,range,dialogue=true)
            input.bound()
            t.info=listOf(
                if(materials.shortened&&!(target==null&&grids.isNotEmpty()&&materials.selected.size==1))
                    "材料节选 · "+materials.data.map{it.scope}.filter{it.isNotBlank()}.distinct().take(2).joinToString("、")+" · "+materials.characters.digits()+" 字" else "",
                materials.unreadable.take(3).joinToString("\n"),
                if(materials.data.any{'\uFFFD' in it.text})"原文件有未识别的文字，重要数字请对照原件。"else "",
                if(range!=AgendaSpan.NONE&&tasks.isEmpty())"所选日期没有可用的待办"else ""
            ).filter{it.isNotBlank()}.joinToString("\n")
            val asksForText=q.hasAny("解析","分析","梳理","总结","概括","摘要","提取","解读","读一下","看看这些","原文","要点","说了什么")||requested!=null
            if(asksForText&&!materials.hasBody&&tasks.isEmpty()&&materials.unreadable.isNotEmpty()&&!q.hasAny("打包","归档","文件名","重命名")){
                t.status=""
                t.failure=when{
                    requested?.pages==true->"没有读到指定页面，请核对页码。"
                    requested?.term?.isNotBlank()==true->"没有在可读正文中找到这个词。"
                    selected.any{it.ext=="pdf"}->"没能读到正文。如果是扫描件，可以把需要的几页截图，点＋从截图提取。"
                    else->"没能读到这份材料。请换一份可读的文档，或直接粘贴文字。"
                }
                return@launch
            }
            if(target!=null){
                val known=grant?.takeIf{it.service==target&&materials.same(it.files)&&it.tasks==tasks&&it.range==range}
                val data=materials.data.isNotEmpty()||tasks.isNotEmpty()
                if(changed||data&&known==null){
                    t.status="等你确认";review=ChatReview(t,input,target,materials,
                        if(changed)"接着聊会带上最近的问答"else "")
                    return@launch
                }
                respond(t,if(known?.namesOnly==true)input.shrinkToNames()else input,target,emptyList())
            }else{
                respond(t,input,null,grids,follow,last?.table)
            }
        }
    }

    private suspend fun respond(t:ChatTurn,input:MissionInput,target:ApiLink?,grids:List<Grid>,prior:TalkLine?=null,priorTable:ChatReport?=null){
        t.status=if(target==null)"在本机处理"else "正在思考"
        val answer=if(target==null)withContext(Dispatchers.Default){localChat(input,prior,grids,priorTable)}
        else ChatAnswer(s.wire.mission(target,input,{s.r.vault.matches(WORK_SLOT,target)}){label->
            withContext(Dispatchers.Main.immediate){
                if(statusTurn===t&&!label.hasAny("模型规划","核对通过","收到答复"))
                    t.status=if("继续核对" in label)"正在整理结果"else label
            }
        })
        currentCoroutineContext().ensureActive()
        lastModel=target;needsReview=false
        val reply=answer.reply.checked(input)
        t.suggestModel=answer.suggestModel
        t.table=answer.report
        val run=MissionRun(input=input,cfg=target)
        run.brief=reply.summary;run.ask=reply.ask
        run.stage=RunStage.REVIEW
        run.steps.addAll(reply.steps.map{WorkStep(it)})
        t.run=run
        val built=linkedMapOf<Int,ChatFile>()
        t.text=listOf(reply.summary,reply.ask).filter{it.isNotBlank()}.joinToString("\n\n")
        for((i,row)in run.steps.withIndex()){
            if(!row.spec.move.producesFile)continue
            t.status="正在制作 "+row.spec.head(input).officeCut(24)
            var file:ChatFile?=null
            var keep=false
            try{
                withContext(Dispatchers.IO){file=s.app.stageInChat(input,row,built)}
                currentCoroutineContext().ensureActive()
                val result=checkNotNull(file)
                need(turns.sumOf{it.products.sumOf{p->p.value.size}}+result.value.size<=2*outputLimit,
                    "对话里的文件较多，请另存后开始新对话")
                t.products.add(result);built[i+1]=result;keep=true
            }catch(e:CancellationException){throw e}
            catch(e:Exception){row.issue=explain(e,"文件没有生成，请检查原件或换一种格式");row.state=StepState.FAILED}
            finally{if(!keep)file?.close()}
        }
        if(t.text.isBlank())t.text=when{
            built.isNotEmpty()->if(built.size==1)"文件做好了，可以预览或另存。"else "做好了 ${built.size} 份文件，点文件名可以预览。"
            run.steps.any{it.state==StepState.FAILED}->"这份文件暂时没做成。"
            run.steps.any{it.spec.move.path==Pathway.DESK}->"这样安排可以吗？"
            run.steps.any{it.spec.move==Move.GROUP}->"选一个文件夹，我会把整理好的副本放进去。"
            else->"点下面的入口继续。"
        }
        t.status="";t.finished=true
        // Only the most recent few turns need full in-memory file descriptors.
        // Earlier exchanges remain readable. Never replay or persist an action.
        for(old in turns.dropLast(8))if(old.products.isEmpty()&&old.run?.steps?.isEmpty()==true)old.run=null
    }
    fun takeFile(product:ChatFile){
        if(busy)return
        val draft=product.draft?:return
        fun attach(){
            trimContext()
            w.files.clear();a.material=draft.text.officeCut(CLIP_MAX)
            a.agenda=AgendaSpan.NONE
            s.notify(if(draft.text.length>CLIP_MAX)"已附上前 ${CLIP_MAX.digits()} 字"else "已把这版正文附在输入框中")
        }
        if(w.files.isNotEmpty()||a.material.isNotEmpty())s.confirm("用这版继续改？","用文稿正文替换当前附件，原文件不变。","继续",yes=::attach)
        else attach()
    }
    fun save(product:ChatFile,uri:Uri){
        if(turns.none{it.products.contains(product)})return
        val staged=product.value
        s.work("正在另存文件"){
            val record=withContext(Dispatchers.IO){
                staged.save(s.app,uri)
                val label=s.app.fileName(uri)
                ProducedFile(uri,staged.mime,label,staged.size,staged.checksum())
            }
            product.saved=record
            product.row.report=WorkReceipt("已保存并校验",record)
            product.row.state=StepState.OK;product.row.issue=""
            // The card itself shows the name and the verification result.
        }
    }
    fun advanced(run:MissionRun){
        if(a.history.none{it===run}){
            if(a.history.size>=6)a.history.removeAt(a.history.lastIndex)
            a.history.add(0,run)
        }
        s.open("mission",run.id)
    }
    fun attachOutput(run:MissionRun,uri:Uri){
        val groups=run.steps.filter{it.pending&&it.enabled&&it.spec.move==Move.GROUP}
        if(groups.isEmpty())return
        if(groups.size!=1||groups[0].spec.fromSteps.isNotEmpty()){advanced(run);a.destination(run,uri);return}
        run.folder=uri
        a.execute(run,groups.single())
    }
}
