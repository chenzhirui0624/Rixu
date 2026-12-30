package cn.rixu.daily

import kotlinx.serialization.Serializable

/** Saved only on request. Files, live buttons, URIs, tools and account bindings are deliberately absent. */
@Serializable data class TalkLine(val question:String,val answer:String)
@Serializable data class AssistantLog(
    override val id:String=uid(),val lines:List<TalkLine>,val modified:Long=now()
):HasId{
    val heading get()=lines.firstOrNull()?.question?.replace(Regex("\\s+")," ")?.officeCut(44).orEmpty()
    fun wellFormed()=lines.size in 1..40&&lines.all{
        it.question.isNotBlank()&&it.question.length<=4000&&it.answer.isNotBlank()&&it.answer.length<=12000
    }&&lines.sumOf{it.question.length+it.answer.length}<=64000
}
internal fun List<TalkLine>.dialogueContext():String{
    var left=7400
    val turns=ArrayDeque<String>()
    for((index,entry) in takeLast(7).asReversed().withIndex()){
        val q=entry.question.officeCut(if(index==0)1100 else 600)
        if(left<q.length+55)break
        val a=entry.answer.officeCut(minOf(left-q.length-30,if(index==0)4800 else 1100))
        val line="用户　$q\n助手　$a"
        left-=line.length+2
        turns.addFirst(line)
    }
    return turns.joinToString("\n\n")
}
internal data class ChatMaterials(
    val selected:List<OfficeFile>,val copied:String,val data:List<WorkExcerpt>,val unreadable:List<String>,val focus:ReadingFocus?=null
){
    val characters get()=data.sumOf{it.text.length}
    val shortened get()=data.any{it.text.isNotEmpty()&&it.text.length<it.fullLength}
    val hasBody get()=data.any{it.text.isNotBlank()}
    fun same(other:ChatMaterials?)=other!=null&&selected==other.selected&&copied==other.copied&&data==other.data
}
/** Extract once into a fixed-size snapshot. Later turns cannot silently read a changed edition. */
internal fun prepareChatFiles(files:List<OfficeFile>,notes:String,focus:ReadingFocus?=null,reader:(OfficeFile)->OfficeBody):ChatMaterials{
    need(files.size<=fileLimit&&notes.length<=CLIP_MAX,"请分批选择文件或精简文字")
    var remaining=agentCharBudget-notes.length
    val issues=mutableListOf<String>()
    val pieces=files.mapIndexed{i,f->
        val raw=try{reader(f)}catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){OfficeBody("",note=(e as? UserIssue)?.detail?:"暂时无法读取这份文件的正文")}
        val limit=remaining/(files.size-i)
        val take=selectReading(raw.text,f.ext,limit,focus,raw.pages)
        val body=take.text
        if(body.isBlank())issues.add(f.name+" · "+take.issue.ifBlank{raw.note.ifBlank{"没有可读取的文字"}})
        remaining-=body.length
        WorkExcerpt("f${i+1}",f.name,body,raw.text.length,raw.note,take.scope)
    }
    val data=if(notes.isBlank())pieces else pieces+WorkExcerpt("draft","附上的文字",notes,notes.length)
    return ChatMaterials(files,notes,data,issues,focus)
}
internal fun MissionInput.shrinkToNames()=copy(job=job.copy(data=job.data.map{
    if(it.id=="draft")it else it.copy(text="",info="仅文件名")
}))
internal fun chatQuestion(input:String,hasSource:Boolean)=input.trim().ifEmpty{
    if(hasSource)"帮我看看这些材料，概括内容和需要留意的地方。"else ""
}
internal data class ChatAnswer(val reply:MissionReply,val suggestModel:Boolean=false,val report:ChatReport?=null)

private val fileRequest=Regex("""(?:生成|做[一份个张下]*|做成|写[一个份]*|导出[为成]?|排[成为版]?|保存[成为]?|转[成为换]?|整理[成为]?|存[成为]?|给我[一份个张]*|要[一份个张]*|另存[为成]?|输出[成为]?).{0,12}(?:Word|docx?|xlsx?|Excel|csv|PPTX?|PDF|txt|markdown|md\b|文稿|文档|幻灯片|演示稿|文件|汇总表)""",RegexOption.IGNORE_CASE)
private val formatOnly=Regex("""^(?:再|改成|换成|请|要|给我|来个|来份|\s)*(?:Word|docx?|xlsx?|Excel|csv|pptx?|PDF|txt|markdown|md)(?:版|格式|文件|文档|吧|就行|。|！|\s)*$""",RegexOption.IGNORE_CASE)
private val recapTerms=listOf("看看","讲讲","总结","概括","摘要","分析","解析","读一下","通读","说什么","说了什么","主要","重点","要点","提炼","内容","梳理","解读","是什么","读一读","帮我看","留意","说的啥","看一下","看下","拆解","讲了什么","提取","讲什么","是啥","讲了啥")
private val numberTerms=listOf("分析","统计","合计","总额","总数","加起来","多少","平均","最高","最大","最低","最小","总和","重复","行数","条数据","缺失","空白","汇总","解析","求和","查重","总计","最多","最少","有几行","有几条")
private fun tableAnswer(q:String,grids:List<Grid>):String=buildString{
    val requested=grids.filter{it.name.isNotBlank()&&it.name in q}.ifEmpty{grids}
    for((i,sheet)in requested.take(8).withIndex()){
        if(length>6000)break
        val head=sheet.rows.firstOrNull().orEmpty()
        val data=sheet.rows.drop(1)
        val repeats=data.size-data.distinct().size
        val missing=data.sumOf{row->head.indices.count{row.getOrNull(it).isNullOrBlank()}}
        if(i!=0)append("\n\n")
        append(sheet.name.ifBlank{"表格"}).append(" 有 ").append(data.size).append(" 行数据，").append(head.size).append(" 列。")
        if(repeats>0||"重复" in q)append("完全重复的多余行有 $repeats 行。")
        if(missing>0||q.hasAny("缺失","空白"))append("有 $missing 个空白项。")
        if(repeats>0&&q.hasAny("重复","查重","重了"))append(duplicateDetails(data))
        val stats=sheet.stats()
        val requestedCols=stats.indices.filter{stats[it][1].isNotBlank()&&stats[it][1] in q}
        val numeric=stats.indices.filter{stats[it][3]!="0"&&!stats[it][1].isIdColumn()}
        val shown=requestedCols.ifEmpty{numeric}.take(7)
        if(shown.isEmpty()){
            if(head.isNotEmpty())append("\n列名是 "+head.take(12).joinToString("、")+"。")
        }else for(col in shown){
            val r=stats[col]
            append("\n\n").append(r[1]).append(" · ")
            if(r[3]=="0"){append("有 ${r[2]} 个非空值");continue}
            append("合计 ${r[4]}，平均 ${r[5]}，最小 ${r[6]}，最大 ${r[7]}。")
            if(q.hasAny("最高","最大","最多","最低","最小","最少")){
                val value=r[if(q.hasAny("最低","最小","最少"))6 else 7]
                val matching=data.withIndex().filter{(_,row)->
                    row.getOrNull(col)?.trim()?.numberOrNull()?.readableDecimal()==value}
                if(matching.isNotEmpty())append("\n对应"+matching.take(5).joinToString("、"){(n,row)->
                    "第 ${n+2} 行"+if(col!=0&&row.firstOrNull()?.isNotBlank()==true)"（${row.first().officeCut(32)}）"else ""
                }+"。")
            }
        }
        if(numeric.size>7&&requestedCols.isEmpty())append("\n这里只列了前 7 个数值列。")
    }
    append("\n\n按第一行作表头。统计包含重复行及原表中的小计行。")
}.officeCut(7600)
private fun lookup(q:String,pieces:List<WorkExcerpt>):String?{
    val keyword=Regex("""[「“"]([^"”」]{1,48})["”」]""").find(q)?.groupValues?.get(1)
        ?:Regex("""(?:找(?:一下|下|出)?|搜索|查一下|检索|查找|提到|包含|有关|关于|有没有)[\s：:]*([^，。！、？?\n]{1,40})""")
        .find(q)?.groupValues?.get(1)?.trim()?.replace(Regex("""(?:的(?:内容|段落|地方|条目|部分|句子|记录)|在哪|吗)$"""),"")
    if(keyword.isNullOrBlank()||keyword in listOf("重点","内容","问题","重复","要点","重复行"))return null
    val rows=pieces.flatMap{d->d.text.split(Regex("""(?<=[。！？])|\n+""")).asSequence().map{it.trim()}
        .filter{it.contains(keyword,true)}.take(8).map{line->
            val at=line.indexOf(keyword,ignoreCase=true)
            val start=(at-73).coerceAtLeast(0)
            "· "+(if(pieces.size>1)d.name+"  "else "")+(if(start>0)"…"else "")+line.drop(start).officeCut(212)
        }.toList()}
    return if(rows.isEmpty())"在当前可读文字里没找到“$keyword”。换个关键词再试试。"
    else "和“$keyword”有关的原文摘录\n\n"+rows.take(10).joinToString("\n\n")
}


internal fun localChat(env:MissionInput,prior:TalkLine?=null,grids:List<Grid> = emptyList(),priorTable:ChatReport?=null):ChatAnswer{
    env.bound()
    val q=env.question.trim()
    val pieces=env.job.data.filter{it.text.isNotBlank()}
    fun say(text:String,suggest:Boolean=false)=ChatAnswer(MissionReply(text.officeCut(8800)),suggest)
    fun draft(text:String,title:String="整理结果"):ChatAnswer{
        val format=inferFormat(q)
        need(text.length<=30000,"这份正文超过 3 万字，可在文件工坊分批转换，避免漏掉后半段")
        return ChatAnswer(MissionReply(steps=listOf(step(Move.DOCUMENT,title,text,format=format.ext))).checked(env))
    }
    if(q.matches(Regex("""(?:你好|您好|嗨|哈喽|在吗|在不在|你好呀|hey|hi|hello)[吗啊呀！!。，?\s？.]*""",RegexOption.IGNORE_CASE)))
        return say("你好。把文件发过来，或者告诉我你想做什么。")
    if(q.hasAny("你会什么","怎么用你","你能干","怎么使用","你能做","如何使用","什么功能","能帮我做什么","你是谁"))
        return say("我可以从文件里找原文、算表格合计、合并去重，或把文字整理成新文档。也能设待办、起草邮件、打开地图。\n\n试试发一张表，问我“哪项金额最高？”需要自由对话、翻译或改写时，可以接入你自己的模型。",true)
    if(q in listOf("谢谢","谢谢你","多谢","感谢","谢啦","好的","好","嗯","收到"))return say("好，有需要再叫我。")
    val expr=q.replaceFirst(Regex("""^(请|帮我|算一下|计算|算算|算一算|算下|\s)+"""),"")
        .replace(Regex("""(?:等于多少|是多少|等于|等于几|=|？|\?|\s)+$"""),"")
    if(expr.length in 3..260&&expr.matches(Regex("""[0-9 .+*/()（）×÷−%％\s-]+"""))&&expr.any{it.isDigit()})
        return say("$expr = "+DeskMath(expr).result())
    val directFile=fileRequest.containsMatchIn(q)||formatOnly.matches(q)
    val focus=focusOf(q,env.files)
    if(focus!=null&&pieces.isEmpty())return say("这次没有找到对应的可读正文。可以换一个页码或关键词。")
    if(focus?.pages==true&&pieces.isNotEmpty()&&!q.hasAny("替换","翻译","改写","查找","有没有","提到","润色","合并文件")){
        val contents=pieces.joinToString("\n\n"){it.text}
        val full=if(q.hasAny("概括","总结","摘要","要点","重点"))localSummary(contents)else contents
        if(directFile)return draft(full,"选页摘录")
        return say("以下内容摘自选定的页面。\n\n"+full.officeCut(8100)+if(full.length>8100)"\n\n只展示了前 8,100 字，请缩小页码范围。"else "",q.hasAny("为什么","分析","解读"))
    }
    val explicitAnalysis=q.hasAny("分组","求和","按组","按姓名","按部门","查重","合计","按人","统计","去掉重复","只看","只统计")||
        grids.any{g->g.rows.firstOrNull()?.any{it.isNotBlank()&&(q.contains("按$it")||q.contains("各$it"))}==true}
    val follow=prior!=null&&(formatOnly.matches(q)||q.hasAny("刚才","上一","这个结果","以上","你的回复","回答","刚刚","据此","这些要点","这份摘要","这段","再导出","改成","换成"))
    if(directFile&&prior!=null&&!explicitAnalysis&&(follow||pieces.isEmpty()||q.hasAny("再转成","再转为","给我一份","发我一份","给个","做成","导出成","另存为","导出为","转成","再给我","导出","发我","生成","给我"))&&!q.hasAny("原文件","合并","原文","去重","附件","分类","打包")&&
        !(env.files.isNotEmpty()&&q.hasAny("PDF 转","PDF转","excel转","表格转","文档转","文件转")))
        return if(priorTable!=null&&inferFormat(q) in setOf(OfficeType.XLS,OfficeType.CSV))priorTable.fileReply(q,env)
            else draft(prior.answer,priorTable?.title?:"对话整理")
    val breakdown=breakdown(q,grids,priorTable)
    if(breakdown!=null){
        return if((directFile||q.hasAny("做成表","导出表","生成表格","做个汇总表","做一张表","给我表格"))&&breakdown.tsv!=null)
            breakdown.fileReply(q,env)
        else ChatAnswer(MissionReply(breakdown.answer),report=breakdown)
    }
    if(Regex("""^(?:再|稍微|能不能|能否|麻烦|帮我|请|\s)*(?:精简|短点|再短|更短|简短|浓缩|简洁|简化|说短|简略)""").containsMatchIn(q)&&prior!=null){
        val parts=prior.answer.split(Regex("""(?<=[。！？])|\n+""")).filter{it.isNotBlank()}
        return say(parts.take(2).joinToString("").officeCut(188))
    }
    val containsEdit=q.hasAny("替换","换成","重命名","改名","分类","按月","归档","分组","整理文件","合并","去重","删除重复","打包","压缩","复制","文件清单","文件列表","转成","另存","导出")
    if(pieces.isNotEmpty()&&!containsEdit&&!directFile&&q.hasAny("找","搜索","查","检索","提到","包含","关于","有没有","有关")){
        if(!q.hasAny("重复","查重","最高","最低","多少","待办","汇总","合计"))lookup(q,pieces)?.let{return say(it)}
    }
    val table=grids.isNotEmpty()&&(numberTerms.any{it in q}||recapTerms.any{it in q})
    val source=pieces.singleOrNull{it.id=="draft"}
    if(table&&!containsEdit){
        val report=tableAnswer(q,grids)
        if(!directFile&&!q.hasAny("生成表格","统计表","导出","分列统计"))return ChatAnswer(MissionReply(report),report=generalSheetReport(q,grids,report))
        if(q.hasAny("统计","合计","汇总","分析","摘要","总额")){
            val format=inferFormat(q,OfficeType.XLS)
            val output=if(format in setOf(OfficeType.XLS,OfficeType.CSV))
                step(Move.STATS,"数据汇总",format=format.ext)else step(Move.DOCUMENT,"数据汇总",report,format=format.ext)
            return ChatAnswer(MissionReply(report,listOf(output)).checked(env))
        }
    }
    if(pieces.isNotEmpty()&&!containsEdit&&!q.hasAny("译成","译为","翻成","邮件","待办","速记","周报","简报","行动项","日程","翻译","润色","改写","转为","ppt","PPT")&&recapTerms.any{it in q}){
        val excerpt=pieces.take(8).joinToString("\n\n"){p->
            val title=if(pieces.size>1)p.name+"\n"else ""
            val summary=localSummary(p.text).ifBlank{p.text}.officeCut(if(pieces.size>1)700 else 1800)
            title+summary.trim()
        }
        if(directFile)return draft(excerpt,"重点摘录")
        return say("我从原文里摘出了这些内容\n\n"+excerpt+
            (if(pieces.size>8)"\n\n这里只展示了前 8 份材料。"else ""),q.hasAny("分析","解析","解读","原因","建议","评价"))
    }
    if(source!=null&&env.files.isEmpty()&&directFile&&!q.hasAny("周报","日报","待办清单","重写","扩写","润色","改写","翻译","提取待办")){
        return draft(source.text,"文稿")
    }
    if(pieces.isEmpty()&&env.files.isEmpty()&&q.hasAny("分析这","看看这","总结这","帮我分析","帮我总结","帮我看看","解析这","统计这","合并表格","文件内容","总结文档"))
        return say("把需要处理的文件发给我就好。也可以直接粘贴文字。")
    if(env.tasks.isNotEmpty()&&q.hasAny("有什么","有哪些","还要做什么","还有什么","看看","看一下","有几项","有几条","列出")&&!q.hasAny("修改","改为","完成待办","移到","推迟","导出","添加")){
        val plans=env.tasks.groupBy{it.task.day}
        return say(plans.entries.joinToString("\n\n"){(day,items)->day+"\n"+items.joinToString("\n"){
            (if(it.task.done)"✓ "else "· ")+it.task.minute.hm()+"  "+it.task.title
        }})
    }
    if(q.hasAny("译成","译为","翻成","翻译","校对语法","改写","润色","写成英文","提取观点","分析原因","找出风险"))
        return say("需要语言模型来理解和改写正文。接入后可以在这里继续。",true)
    if(q.hasAny("润色","帮我写","创作","改写","翻译","解答","原因","解释","评估","写一篇","对比","风险","建议","分析一下为什么","推测","解读这段")&&
        !q.hasAny("速记","清单","待办","日历","备忘录","提醒","邮件","转换","转成"))
        return say("这需要用到语言模型。连好模型后，可以在这里接着问。",true)
    return try{
        val reply=localMission(env)
        ChatAnswer(reply.copy(summary=""))
    }catch(e:UserIssue){
        if(!e.detail.contains("没读懂"))throw e
        say("我现在用本机工具处理。可以让我从材料里找内容、整理表格、做文档或设待办。想直接聊这个问题，接入模型后就可以了。",true)
    }
}

