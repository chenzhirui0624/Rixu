package cn.rixu.daily

import android.net.Uri
import android.os.Build
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*

internal enum class WorkKind(val title:String){
    TEXT("提取正文"),STATS("表格汇总"),MERGE("合并表格"),UNIQUE("合并去重"),
    DRAFT("新建文稿"),ACTION("提取待办"),PATCH("替换文字"),ZIP("打包 ZIP"),SORT("按类型整理"),
    NAME("批量改名"),COPY("复制文件"),LIST("文件清单"),KEY("提取要点")
}
internal class WorkCard(val label:String,val files:List<OfficeFile>,proposal:OfficeProposal,val note:String="",val ai:Boolean=false){
    val id=uid()
    var offer by mutableStateOf(proposal)
    var status by mutableStateOf("")
    var report by mutableStateOf<List<String>>(emptyList())
    var added by mutableIntStateOf(-1)
    var prefix by mutableStateOf("")
    var saved by mutableStateOf<Pair<String,String>?>(null)
    val caption get()=when(val answer=offer){
        is OfficeProposal.Write->answer.output.fileName
        is OfficeProposal.Files->answer.filing.label+" · "+files.size+" 份"
        is OfficeProposal.Tasks->"待办 · "+answer.items.size+" 项"
        is OfficeProposal.Replace->"替换文字 · "+files.getOrNull(answer.index)?.name.orEmpty()
    }
    val route get()=when(offer){
        is OfficeProposal.Write->"workOutput"
        is OfficeProposal.Files->"workFiles"
        is OfficeProposal.Tasks->"workTasks"
        is OfficeProposal.Replace->"workPatch"
    }
}
internal fun noteActions(text:String):List<String>{
    val done=Regex("""^(?:[-*•]\s*)?(?:\[[xX✓√]\]|☑|✅|已完成[：:])""")
    val pattern=Regex("""^(?:(?:[-*•]\s*)?\[ \]|[-*•□☐]|待办[：:]|行动项[：:]|TODO[：:]|\d+[.、)])\s*""",RegexOption.IGNORE_CASE)
    val lines=text.lineSequence().map{it.trim()}.filter{it.isNotBlank()}.toList()
    val marked=lines.any{pattern.containsMatchIn(it)||done.containsMatchIn(it)}
    val selected=lines.filter{!done.containsMatchIn(it)&&(!marked||pattern.containsMatchIn(it))}.map{it.replaceFirst(pattern,"").trim()}
    return actionLines(selected.joinToString("\n")).filter{it.length<=160}.take(30)
}
internal fun localSummary(text:String):String{
    val all=text.split(Regex("""(?<=[。！？])|(?<=\.)\s+|\n+""")).map{it.trim()}
        .filter{it.isNotEmpty()&&it.length<=280&&!it.startsWith("#")}.distinct()
    if(all.isEmpty())return text.officeCut(600)
    // Extract original sentences. Rank on repeated CJK pairs, terms and concrete dates without fabricating new wording.
    val terms=Regex("""[\u4e00-\u9fff]{2}|[A-Za-z]{3,}""")
    val counts=mutableMapOf<String,Int>()
    val byLine=all.map{l->terms.findAll(l).map{it.value.lowercase()}.toSet().also{s->s.forEach{counts[it]=(counts[it]?:0)+1}}}
    val ranked=all.indices.map{i->
        val signal=byLine[i].sumOf{(counts[it]?:1).coerceAtMost(10)-1}/kotlin.math.sqrt(1.0+byLine[i].size)
        val score=signal+(if(i==0)4.0 else 0.0)+(if(all[i].any{it.isDigit()})1.1 else 0.0)+
            (if(listOf("决定","完成","结论","计划","截止","后续","建议").any{it in all[i]})2.2 else 0.0)
        i to score
    }
    return ranked.sortedByDescending{it.second}.take(7).map{it.first}.sorted().joinToString("\n"){"- "+all[it]}
}
private val conversionVerb=Regex("""(?:(?:转换|转化|转|另存|保存|导出)(?:成|为|到)?|(?:存|制|做|排|整理)(?:成|为))\s*(?:一份|一个|一张|为)?\s*(?=(?:带格式的|可编辑的?|新的?)?\s*(?:word|docx?|xlsx?|excel|csv|powerpoint|pptx?|pdf|txt|markdown|md|幻灯片?|演示文稿|纯文本|电子表格))|->|→""")
private val formatToken=Regex("""(?<![a-z])(?:word|docx?|xlsx?|excel|csv|powerpoint|pptx?|pdf|txt|markdown|md)(?![a-z])|幻灯片?|演示文稿|纯文本|电子表格""")
internal fun inferWork(q:String):WorkKind?{
    val p=q.lowercase()
    return when{
        "去重" in p->WorkKind.UNIQUE
        "合并" in p&&("表" in p||"excel" in p||"csv" in p)->WorkKind.MERGE
        conversionVerb.containsMatchIn(p)&&listOf("替换","待办","汇总","摘要","分类","复制","打包","要点","新建").none{it in p}->WorkKind.TEXT
        listOf("统计","合计","求和","平均","汇总").any{it in p}->WorkKind.STATS
        "替换" in p||"改为" in p&&"文字" in p->WorkKind.PATCH
        "改名" in p||"命名" in p->WorkKind.NAME
        "打包" in p||"压缩" in p||"zip" in p->WorkKind.ZIP
        "分类" in p||"整理文件" in p->WorkKind.SORT
        "复制" in p->WorkKind.COPY
        "待办" in p||"行动项" in p->WorkKind.ACTION
        "文件清单" in p||"目录清单" in p->WorkKind.LIST
        listOf("摘要","总结","要点","提炼","概括").any{it in p}->WorkKind.KEY
        listOf("提取","原文","正文","读取","合并","转成","转为","转换","转word","转pdf","转ppt","拼接").any{it in p}->WorkKind.TEXT
        "新建" in p||"模板" in p->WorkKind.DRAFT
        else->null
    }
}
internal fun explicitOutput(q:String,otherwise:OfficeType):OfficeType{
    val p=q.lowercase()
    if(!conversionVerb.containsMatchIn(p))return otherwise
    return inferFormat(q,otherwise)
}
internal fun inferFormat(q:String,otherwise:OfficeType=OfficeType.DOC):OfficeType{
    val p=q.lowercase()
    val start=conversionVerb.findAll(p).lastOrNull()?.range?.last?.plus(1)?:0
    return when(formatToken.find(p,start)?.value){
        "pdf"->OfficeType.PDF
        "ppt","pptx","powerpoint","幻灯","幻灯片","演示文稿"->OfficeType.PPT
        "word","doc","docx"->OfficeType.DOC
        "csv"->OfficeType.CSV
        "excel","xls","xlsx","电子表格"->OfficeType.XLS
        "markdown","md"->OfficeType.MD
        "txt","纯文本"->OfficeType.TXT
        else->otherwise
    }
}

internal class Workbench(val s:Desk){
    val agent=MissionSession(s)
    private val app get()=s.app
    val files=mutableStateListOf<OfficeFile>()
    var folder by mutableStateOf<List<OfficeFile>>(emptyList())
    var prompt by mutableStateOf("")
    var online by mutableStateOf(false)
    var carry by mutableStateOf<OfficeDraft?>(null)
    val cards=mutableStateListOf<WorkCard>()
    var current by mutableStateOf<WorkCard?>(null)
    var result by mutableStateOf<StagedOffice?>(null)
    var readBody by mutableStateOf<OfficeBody?>(null)
    var review by mutableStateOf<ReviewedWork?>(null)
    var reviewFiles:List<OfficeFile> = emptyList()
    var confirmedModel:ApiLink?=null
    val progress=mutableStateListOf<String>()
    var running by mutableStateOf(false)
    var runError by mutableStateOf("")
    private var net:Job?=null
    fun clear(){
        agent.clear()
        net?.cancel();net=null;running=false;runError=""
        files.clear();cards.clear();progress.clear()
        prompt="";carry=null;folder=emptyList();current=null;readBody=null;online=false
        result?.close();result=null
        forgetReview()
    }
    fun forgetReview(){review=null;confirmedModel=null;reviewFiles=emptyList()}
    fun select(items:List<OfficeFile>){
        val all=(files+items).distinctBy{it.uri}
        if(all.size>fileLimit){s.notify("一次最多选择 $fileLimit 份文件");return}
        files.clear();files.addAll(all)
    }
    fun see(card:WorkCard,swap:Boolean=false){
        current=card
        if(swap)s.swap(card.route,card.id)else s.open(card.route,card.id)
    }
    fun remember(label:String,from:List<OfficeFile>,op:OfficeProposal,info:String="",ai:Boolean=false,swap:Boolean=false){
        val card=WorkCard(label,from,op,info,ai)
        if(cards.size>=14)cards.removeAt(cards.lastIndex)
        cards.add(0,card)
        see(card,swap)
    }
    fun draft(format:OfficeType,title:String,body:String=""){
        remember("新建"+format.title,files.toList(),OfficeProposal.Write(OfficeDraft(title,format,body)))
    }
    fun viewFile(file:OfficeFile){
        s.work("正在读取正文"){
            readBody=withContext(Dispatchers.IO){app.officeRead(file)}
            s.open("workRead",text=file.name)
        }
    }
    fun stage(build:()->StagedOffice){
        s.work("正在准备副本"){
            result?.close();result=null
            result=withContext(Dispatchers.IO){build()}
            s.open("workExport",s.page.id)
        }
    }
    fun revise(d:OfficeDraft){
        carry=d;online=true;prompt="";s.tab("assistant");s.open("workStudio")
        files.clear()
    }


    fun local(action:WorkKind,question:String=""){
        val selected=files.toList()
        val label=question.ifBlank{action.title}
        if(action==WorkKind.DRAFT){draft(inferFormat(question),"新文稿");return}
        if(selected.isEmpty()){s.notify("请先添加文件，也可以直接点「新建文稿」");return}
        if(action==WorkKind.PATCH){
            if(selected.size!=1||selected[0].ext !in listOf("docx","xlsx","pptx","md","txt")){
                s.notify("替换时只选一份 Word、Excel、PPT 或文本");return
            }
            val match=Regex("""(?:把文字|将文字|把|将)?[“「"]?([^“”「」"]+?)[”」"]?(?:替换为|替换成|改为)[“「"]?([^“”「」"]+)[”」"]?""").find(question)
            val edit=TextChange(match?.groupValues?.get(1)?.trim().orEmpty(),match?.groupValues?.get(2)?.trim().orEmpty())
            remember(label,selected,OfficeProposal.Replace(0,edit))
            return
        }
        val mode=when(action){
            WorkKind.NAME->Filing.RENAME
            WorkKind.ZIP->Filing.ZIP
            WorkKind.COPY->Filing.COPY
            WorkKind.SORT->Filing.SORT
            else->null
        }
        if(mode!=null){remember(label,selected,OfficeProposal.Files(mode));return}
        if(action==WorkKind.LIST){
            val lines=selected.map{f->listOf(f.name.replace(Regex("[\t\n\r]")," "),f.bucket(),f.ext,f.size.takeIf{it>=0}?.toString().orEmpty()).joinToString("\t")}
            val draft=OfficeDraft("文件清单",OfficeType.XLS,"文件名\t类别\t扩展名\t字节数\n"+lines.joinToString("\n"))
            remember(label,selected,OfficeProposal.Write(draft));return
        }
        if(action in listOf(WorkKind.STATS,WorkKind.MERGE,WorkKind.UNIQUE)&&selected.any{it.ext !in listOf("xlsx","csv","tsv")}){
            s.notify("请只选 Excel 或 CSV 表格，可在清单中移除其他文件");return
        }
        s.work("在本机处理 ${selected.size} 份文件"){
            val (proposal,note)=withContext(Dispatchers.IO){
                var fullSize=0;var cells=0
                val bodies=selected.map{f->
                    val data=app.officeRead(f)
                    fullSize+=data.text.length;cells+=data.grids.sumOf{g->g.rows.sumOf{it.size}}
                    need(fullSize<=workCharLimit&&cells<=workCells,officeLarge)
                    data
                }
                val all=bodies.mapIndexed{i,b->if(selected.size==1)b.text else "# "+selected[i].stem+"\n"+b.text}.joinToString("\n\n")
                var note=bodies.map{it.note}.distinct().filter{it.isNotEmpty()}.joinToString("\n")
                fun doc(title:String,content:String,default:OfficeType):OfficeProposal{
                    need(content.isNotBlank(),"没有可用正文，请选择含文字的文档")
                    return OfficeProposal.Write(OfficeDraft(title,default,content.workBounded()))
                }
                val proposal=when(action){
                    WorkKind.ACTION->{
                        val values=noteActions(all)
                        need(values.isNotEmpty(),"没有找到合适的短句，可以先提取正文再编辑")
                        note="从列表、待办标记或原文短句中选取，最多展示 30 条。"
                        OfficeProposal.Tasks(values)
                    }
                    WorkKind.STATS->{
                        note="首行作表头。按列统计非空单元格和数值，原有小计行也会计入合计和平均值。公式仅读取已保存的结果。"
                        doc("分列汇总",officeStats(bodies),explicitOutput(question,OfficeType.XLS))
                    }
                    WorkKind.MERGE,WorkKind.UNIQUE->{
                        note="按表头自动对齐。"+if(action==WorkKind.UNIQUE)"对于内容完全相同的行，仅保留第一次出现的记录。" else "保留全部数据行。"
                        doc(action.title,mergeGrids(bodies,action==WorkKind.UNIQUE),explicitOutput(question,OfficeType.XLS))
                    }
                    WorkKind.KEY->{
                        note="按重复词和数字摘选原句，未生成新的结论。"
                        val key=bodies.mapIndexed{i,b->"# "+selected[i].stem+"\n"+localSummary(b.text)}.joinToString("\n\n")
                        doc("原文摘录",key,explicitOutput(question,OfficeType.DOC))
                    }
                    else->doc(if(selected.size==1)selected.first().stem.officeCut(69)+"_正文" else "合并文稿",all,inferFormat(question,OfficeType.DOC))
                }
                proposal to note
            }
            remember(label,selected,proposal,note)
        }
    }
    fun prepareOnline(){
        val items=files.toList();val question=prompt.trim();val previous=carry
        if(question.isEmpty()){s.notify("请先写下要做的事");return}
        s.work("正在准备材料，仅在本机读取"){
            val config=withContext(Dispatchers.IO){s.r.vault.link(WORK_SLOT)}
            if(config?.enabled!=true){s.open("officeApi");return@work}
            val records=withContext(Dispatchers.IO){
                val per=agentCharBudget/(items.size+(if(previous!=null)1 else 0)).coerceAtLeast(1)
                val rows=items.mapIndexed{i,f->
                    val body=try{app.officeRead(f)}catch(t:UserIssue){OfficeBody("",note=t.detail)}catch(_:Exception){OfficeBody("",note="无法读取，只能核对文件名。")}
                    WorkExcerpt("f${i+1}",f.name,body.text.officeCut(per),body.text.length,body.note)
                }
                if(previous==null)rows else rows+WorkExcerpt("draft",previous.fileName,previous.text.officeCut(per),previous.text.length,"上次选择继续修改的文稿")
            }
            confirmedModel=config;reviewFiles=items;review=ReviewedWork(question,records)
            s.open("workReview")
        }
    }
    fun runOnline(){
        val job=review?:return
        val config=confirmedModel?:return
        val chosen=reviewFiles
        if(!job.valid()||running)return
        progress.clear();runError="";running=true
        s.open("workRun")
        net=s.viewModelScope.launch{
            try{
                val proposal=withTimeoutOrNull(180000L){
                    withContext(Dispatchers.IO){s.r.vault.matches(WORK_SLOT,config)}
                    s.wire.runOffice(config,job){msg->withContext(Dispatchers.Main){progress+=msg}}
                }?:throw UserIssue("本次处理已超时，可缩短材料重试")
                if(s.page.name=="workRun"){
                    s.pages.removeAt(s.pages.lastIndex)
                    if(s.page.name=="workReview")s.pages.removeAt(s.pages.lastIndex)
                    remember(job.question,chosen,proposal,"由 ${config.model} 拟稿，请核对后使用。",true)
                    forgetReview();prompt="";carry=null
                }
            }catch(t:CancellationException){throw t}
            catch(t:Throwable){runError=explain(t,"模型返回的格式不兼容，请核对工具调用设置")}
            finally{running=false}
        }
    }
    fun cancelRun(){net?.cancel();running=false;s.back()}
}

