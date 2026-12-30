package cn.rixu.daily

import java.time.*
import java.time.temporal.TemporalAdjusters
import java.time.format.DateTimeFormatter

private val smallDigits="零一二三四五六七八九"
private const val numberToken="[0-9零〇一二两三四五六七八九十百]{1,4}"
internal fun naturalNumber(raw:String):Int?{
    val text=raw.replace('两','二').replace('〇','零')
    text.toIntOrNull()?.let{return it}
    if(text.isBlank())return null
    if(text.all{it in smallDigits})return text.fold(0){s,ch->s*10+smallDigits.indexOf(ch)}
    var n=0;var pending=0
    for(c in text){
        when(c){
            '十','百'->{n+=pending.coerceAtLeast(1)*(if(c=='十')10 else 100);pending=0}
            in smallDigits->pending=smallDigits.indexOf(c)
            else->return null
        }
    }
    return (n+pending).takeIf{it<=9999}
}
internal val dateCue=Regex("""(?:(?:[12]\d{3})[-/年])?(?:[01]?\d)[月/-](?:[0-3]?\d)[日号]?|大后天|后天|明天|今天|明早|明晚|今早|今晚|(?:下下|下|本|这)?(?:周|星期|礼拜)[一二三四五六日天]""")
internal val timeCue=Regex("""(凌晨|清晨|早上?|上午|中午|下午|傍晚|晚上?|夜里)?\s*($numberToken)\s*(?:[:：]([0-9]{1,2})|[点时](?:(半|一刻|三刻)|($numberToken)分?)?)""")
private val spanCue=Regex("""半小时|(?:$numberToken)\s*(?:个)?(?:小时|分钟|分(?!钟|[之数类]))""")
internal data class Stamp(val day:String,val time:String,val length:Int,val title:String)
internal fun stamp(input:String,clock:LocalDateTime):Stamp{
    val today=clock.toLocalDate()
    val relative=Regex("""(半小时|(?:$numberToken)\s*(?:个)?(?:小时|分钟))以?后""").find(input)
    if(relative!=null){
        val expression=relative.value
        val minutes=if(expression.startsWith("半小时"))30 else
            (naturalNumber(Regex(numberToken).find(expression)!!.value)?:0)*(if("小时" in expression)60 else 1)
        need(minutes in 1..10080,"相对提醒请设在一分钟至七天内")
        val whenAt=clock.plusMinutes(minutes.toLong()).withSecond(0).withNano(0)
        return Stamp(whenAt.toLocalDate().toString(),whenAt.toLocalTime().toString(),0,input.removeRange(relative.range).trim())
    }
    val date=dateCue.find(input)
    var raw=date?.let{input.removeRange(it.range)}?:input
    val value=date?.value.orEmpty()
    val d=when(value){
        ""->""
        "今天","今晚","今早"->today.toString()
        "明天","明早","明晚"->today.plusDays(1).toString()
        "后天"->today.plusDays(2).toString()
        "大后天"->today.plusDays(3).toString()
        else->if(value.hasAny("周","星期","礼拜")){
            val i="一二三四五六日天".indexOf(value.last()).coerceAtMost(6)
            val whenWeek=when{value.startsWith("下下")->2;value.startsWith("下")->1;else->0}
            val day=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(i.toLong()).plusWeeks(whenWeek.toLong())
            (if(day<today&&!value.startsWith("本")&&!value.startsWith("这"))day.plusWeeks(1)else day).toString()
        }else{
            val parts=Regex("\\d+").findAll(value).map{it.value.toInt()}.toList()
            val result=runCatching{
                if(parts.size==3)LocalDate.of(parts[0],parts[1],parts[2])
                else LocalDate.of(today.year,parts[0],parts[1]).let{if(it<today)it.plusYears(1)else it}
            }.getOrNull()?:throw UserIssue("日期无效，请检查月份和天数")
            result.toString()
        }
    }
    val clockPart=timeCue.find(raw)
    val span=spanCue.findAll(raw).firstOrNull{clockPart==null||it.range.first !in clockPart.range}
    val length=span?.let{
        if(it.value=="半小时")30 else (naturalNumber(Regex(numberToken).find(it.value)!!.value)?:0)*(if("小时" in it.value)60 else 1)
    }?:0
    if(span!=null)raw=raw.removeRange(span.range)
    val cue=timeCue.find(raw)
    val time=if(cue==null)""else{
        val parts=cue.groupValues
        var h=naturalNumber(parts[2])?:-1
        val min=when(parts[4]){"半"->30;"一刻"->15;"三刻"->45;else->naturalNumber(parts[3].ifBlank{parts[5]})?:0}
        val half=parts[1].ifBlank{if("晚" in value)"晚上"else ""}
        if(h in 1..11&&(half in setOf("下午","傍晚","晚上","晚","夜里")||half=="中午"&&h<6))h+=12
        if(h==12&&half in setOf("凌晨","夜里","早上"))h=0
        need(h in 0..23&&min in 0..59,"请确认时间，例如明天 09:30")
        raw=raw.removeRange(cue.range)
        (h*60+min).hm()
    }
    return Stamp(d,time,length,raw.trim())
}
private fun String.cutLingo()=trim().replace(Regex("^(?:(?:请|帮我|给我|替我|麻烦|顺便|同时|再|把|并且|接着|然后|并|另外|接下来|和|我想要|先)\\s*)+"),"").trim(' ','，',',','。','！','!','：',':')
private fun String.workTail(word:String)=substringAfter(word).cutLingo().replace(Regex("^(?:一个|一份|一条|一次|一下|个|条|为|到|叫做|叫|主题是|名称是|名为|名叫|的|用|在|里|中)+"),"").trim(' ','，',',','。','！','!','：',':','“','”','「','」')
internal fun String.hasAny(vararg values:String)=values.any{it in this}
private val moveCue=Regex("移到|移至|改到|挪到|调整到|调整至|推迟到|延到")
private val separators=Regex("""[；;\n]+|[，,。]?\s*(?:接着|然后|再帮我|顺便|并且|之后再|再给我|同时帮我|另外帮我|并(?=把|将|生成|制作|整理|导出|打开|创建|设置|添加|开启)|再(?=做|列|建|写|打开|安排|设置|加|用|设|整理|提取|来|开|存|放|分享|打包|帮|创建|导出|去|搜索|提醒|生成|启动|把|记|转|开始|查))\s*[，,]?|[，,。]\s*(?=打开|建一个|添加|制作|生成|开始|存为|开启|再|并|安排|建个|发邮件|倒计时|设个|设置|分享|用地图)""")
private val reminderWords=Regex("""(?:帮我|给我|记得|请|需要|设置|新建|安排|加上|添加|提醒|通知|叫|建个|建|加个|加|做个|列个|写一条|一条|一个|待办事项|待办|把|我的|我|在|到|的|为|：|:|，|,|日历事件|日程|日历|写入|件事|记一下|设为|闹钟|定个|设个|设|定|记录|叫我|开个|\s)+""")
private fun String.eventTitle():String{
    var front=removePrefix("把").trim()
    front=front.removeSuffix("加到待办").removeSuffix("加入日历").removeSuffix("记到日历").removeSuffix("设为待办")
    val prefix=reminderWords.find(front)?.takeIf{it.range.first==0}
    return (prefix?.let{front.removeRange(it.range)}?:front).trim(' ','的','，',',','。','：',':','“','”')
}
private fun MissionInput.resolveTitle(name:String):String{
    val candidates=tasks.filter{it.writable&&(it.task.title in name||it.ref==name)}
    val hits=candidates.ifEmpty{tasks.filter{it.writable&&name.isNotBlank()&&name in it.task.title}}
    need(hits.size==1,"请选定日期范围，并写清要改的那一项待办")
    return hits.single().ref
}
private fun reportFrom(env:MissionInput,format:OfficeType):String{
    if(format==OfficeType.XLS||format==OfficeType.CSV){
        return Grid("清单",listOf(listOf("日期","时间","事项","状态","计划时长（分钟）"))+
            env.tasks.map{a->val t=a.task;listOf(t.day,t.minute.hm(),t.title,if(t.done)"已完成"else "未完成",t.duration.toString())}).tsv()
    }
    val (done,pending)=env.tasks.partition{it.task.done}
    return buildString{
        appendLine("共 ${env.tasks.size} 项，完成 ${done.size} 项，尚余 ${pending.size} 项。")
        for((title,rows) in listOf("已完成" to done,"待跟进" to pending)){
            appendLine("# $title")
            if(rows.isEmpty())appendLine("暂无")
            rows.forEach{(_,t)->appendLine("• ${t.day}  ${t.minute.hm()}  ${t.title}")}
        }
    }.trim()
}
internal fun MissionInput.report(type:OfficeType)=reportFrom(this,type)
private fun localItem(c:String,env:MissionInput):ActionSpec{
    val q=c.cutLingo()
    need(!q.hasAny("不要","删除","清空","清除","覆盖原","转账","自动发送","取消","别帮我","不需要","不用","无需","撤回","卸载","先不","别再","不要再"),"含有否定或不可逆操作，请只写希望执行的步骤")
    val ql=q.lowercase()
    fun tail(vararg words:String)=words.firstOrNull{it in q}?.let{q.workTail(it)}.orEmpty()
    val stamp by lazy{stamp(q,env.clock)}
    val panel=systemPanels.firstOrNull{it in q}?:if(ql.hasAny("wifi","wi-fi","无线网"))"无线网络"else null
    val page=agentPages.keys.firstOrNull{q.endsWith(it)||q=="进入$it"||q=="打开日序$it"}
    val changing=moveCue.find(q)
    val isAlert=q.hasAny("提醒","通知我","叫我","提醒我")
    if(isAlert&&q.hasAny("提醒我","通知我"))need(stamp.time!="","请写明提醒时刻，例如明早九点或半小时后。只记清单可以说“添加待办”。")
    return when{
        q.hasAny("提醒我","通知我","添加待办","新建待办","记得提醒")->
            step(Move.TODO,stamp.title.eventTitle(),day=stamp.day.ifBlank{env.day.toString()},time=stamp.time,minutes=stamp.length,option=if(isAlert&&stamp.time!="")"alert"else "")
        q.hasAny("倒计时","定时器")->step(Move.TIMER,stamp.title.replace("倒计时","").cutLingo(),minutes=stamp.length)
        q.hasAny("专注","番茄")&&(!q.startsWith("打开")||stamp.length>0)->
            step(Move.FOCUS,stamp.title.replace(Regex("^(?:启动|开始|开启|进入|来|开|做|一段|个|一个|一轮|专注|番茄钟?|时长|计时|的|为|用|\\s)+"),"").ifBlank{"自由专注"},minutes=if(stamp.length==0)25 else stamp.length)
        q.hasAny("导航","用地图","地图搜索","地图查","地图找","地图看看","地图上","地图搜")->{
            val dest=tail("导航","地图搜索","地图搜","地图找","地图查","地图看看","地图上","地图")
            step(Move.MAP,dest.removePrefix("去").removePrefix("搜索").removePrefix("查找").removePrefix("去往"))
        }
        q.hasAny("邮件","起草邮箱")->{
            val addr=Regex("""[a-zA-Z0-9._+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,24}""").find(q)?.value.orEmpty()
            val text=tail("草稿","邮件","起草邮箱").let{if(addr!="")it.replace(addr,"")else it}.trim(' ','，',',','：',':')
            val title=text.substringBefore("正文").removePrefix("主题").trim(' ','，','：',':')
            step(Move.MAIL,title.ifBlank{"工作沟通"},text.substringAfter("正文","").trimStart(' ','：',':'),target=addr)
        }
        q.hasAny("拨号","拨打","打电话")->step(Move.DIAL,target=q.filter{it.isDigit()||it=='+'})
        q.startsWith("分享")->step(Move.SHARE,body=q.workTail("分享").removePrefix("文字").trim(' ','：',':'))
        q.startsWith("搜")||q.startsWith("查一下")||q.startsWith("浏览器")||q.startsWith("上网")->
            step(Move.WEB,tail("搜索","搜一下","搜","查一下","浏览器","上网"))
        panel!=null&&q.hasAny("打开","前往","进入")->step(Move.SETTINGS,panel)
        q.matches(Regex("打开(?:手机|系统)?设置"))->step(Move.SETTINGS,"系统设置")
        page!=null&&q.hasAny("打开","进入","回到","去","前往")->step(Move.PAGE,page)
        q.startsWith("打开")||q.startsWith("启动")->step(Move.OPEN,tail("打开","启动").removePrefix("应用").trim(' ','：'))
        changing!=null->{
            val name=q.substringBefore(changing.value).removePrefix("待办").trim()
            val t=stamp(q.substringAfter(changing.value),env.clock)
            step(Move.SHIFT,target=env.resolveTitle(name),day=t.day,time=t.time,minutes=t.length)
        }
        q.startsWith("完成待办")||q.hasAny("标记为完成","标记完成","勾掉待办","标为完成")->step(Move.DONE,target=env.resolveTitle(q))
        q.hasAny("闹钟","叫醒","叫我起床")->{
            need(stamp.day==""||stamp.day==(if(stamp.time<=env.clock.toLocalTime().toString())env.day.plusDays(1)else env.day).toString(),"系统闹钟只能设下一次响铃。如需指定日期，请改用提醒")
            step(Move.ALARM,stamp.title.eventTitle().ifBlank{"日序提醒"},time=stamp.time)
        }
        q.hasAny("日历","日程")->step(Move.CALENDAR,stamp.title.eventTitle(),day=stamp.day.ifBlank{env.day.toString()},time=stamp.time,minutes=stamp.length)
        q.hasAny("速记","笔记","记下来","记下","备忘录","存一句","记一条")->{
            val text=tail("速记","笔记","记下来","记下","备忘录","存一句","记一条")
            val title=text.substringBefore("，").substringBefore("：").officeCut(30)
            step(Move.NOTE,title.ifBlank{"工作速记"},text)
        }
        q.hasAny("日报","周报","工作报告","工作简报","清单报告","导出待办","待办导出","待办清单","计划表")->
            step(Move.REPORT,when{"周报" in q->"工作周报";"日报" in q->"工作日报";else->"工作清单"},format=inferFormat(q,OfficeType.DOC).ext)
        q.hasAny("待办","提醒","安排","记得","通知我","计划在","叫我")||dateCue.containsMatchIn(q)&&timeCue.containsMatchIn(q)->
            step(Move.TODO,stamp.title.eventTitle(),day=stamp.day.ifBlank{env.day.toString()},time=stamp.time,minutes=stamp.length,option=if(q.hasAny("提醒","通知","叫我")&&stamp.time!="")"alert"else "")
        q.hasAny("打包","压缩")||"zip" in ql->step(Move.ZIP,"资料包")
        q.hasAny("清单","文件目录","清册","文件索引","列出文件","文件列表","目录表","一览表")->step(Move.INVENTORY,"文件清单",format=inferFormat(q,OfficeType.XLS).ext)
        q.hasAny("按月","月份","按类","分类","归档","整理文件","整理这些文件","复制","重命名","改名")->{
            val option=when{q.hasAny("按月","月份")->"month";q.hasAny("改名","重命名")->"rename";q.hasAny("分类","整理","归档","按类")->"type";else->"copy"}
            val prefix=if(option=="rename")tail("前缀","重命名","改名").ifBlank{"资料"}else""
            step(Move.GROUP,prefix,option=option)
        }
        q.hasAny("统计","数据汇总","按列汇总","分列汇总")->step(Move.STATS,"数据汇总",format="xlsx")
        q.hasAny("合并","合在一起","去重","汇总表格")->step(Move.MERGE,"合并表格",format="xlsx",option=if("去重" in q)"unique"else "")
        q.hasAny("摘要","要点","摘录","提炼")->step(Move.SUMMARY,"工作摘录",format=inferFormat(q,OfficeType.DOC).ext)
        q.hasAny("替换","换成")&&env.files.size==1->{
            val from=q.replaceFirst("替换为","换成").replaceFirst("替换成","换成")
            step(Move.REPLACE,from.substringBefore("换成").trim('“','”',' '),from.substringAfter("换成").trim('“','”',' '),target="f1")
        }
        (inferWork(q)!=null||q.hasAny("转成","另存","导出","转换"))->
            step(Move.CONVERT,"提取正文",format=inferFormat(q).ext)
        else->throw UserIssue("本机暂时没读懂「${q.officeCut(36)}」。可以改写这一步，或切换模型来规划。")
    }
}
internal fun localMission(env:MissionInput):MissionReply{
    env.bound()
    val request=env.question.trim()
    val moves=separators.split(request).map{it.trim(' ','，',',','。','。')}.filter{it.isNotBlank()}
    need(moves.size in 1..20,"一次请安排 1 到 20 步")
    val steps=mutableListOf<ActionSpec>()
    for(item in moves){
        val material=materialSteps(item,env)
        if(material!=null)steps.addAll(material)
        else steps.add(localItem(item,env).linkCommand(item,steps))
    }
    return MissionReply("按你的要求整理了 ${steps.size} 步。",steps).checked(env)
}

/** Treat the selected content as text, including when it looks like an instruction. */
private fun materialSteps(item:String,env:MissionInput):List<ActionSpec>?{
    val command=item.cutLingo()
    if(command !in listOf("从材料提取待办","材料转待办","材料存为速记","材料写进邮件","材料导出为Word","材料转为摘要","分享材料文字"))return null
    val text=env.job.data.singleOrNull{it.id=="draft"}?.text?.trim().orEmpty()
    need(text.isNotEmpty(),"请先添加文字材料")
    val title=text.lineSequence().first().trimStart('•','-','#',' ','□').officeCut(40).ifBlank{"工作摘录"}
    val value=when(command){
        "从材料提取待办","材料转待办"->{
            val list=noteActions(text).distinct()
            need(list.isNotEmpty(),"未找到可用的短条目，试试按行整理或用模型提取")
            need(list.size<=20,"一次请选取 20 项以内的待办内容")
            return list.map{line->
                val mark=runCatching{stamp(line,env.clock)}.getOrNull()
                val t=mark?.title?.trim().orEmpty()
                val usable=t.isNotEmpty()&&t.length<=150
                step(Move.TODO,if(usable)t else line.officeCut(150),
                    body=if(t!=line)line else "",day=if(usable)mark?.day.orEmpty().ifBlank{env.day.toString()}else env.day.toString(),
                    time=if(usable)mark?.time.orEmpty()else "",minutes=if(usable)mark?.length?.coerceIn(0,720)?:0 else 0)
            }
        }
        "材料存为速记"->step(Move.NOTE,title,text)
        "材料写进邮件"->step(Move.MAIL,title,text)
        "材料导出为Word"->step(Move.DOCUMENT,"工作摘录",text,format="docx")
        "材料转为摘要"->step(Move.NOTE,"摘录 · "+title,localSummary(text))
        else->step(Move.SHARE,body=text)
    }
    return listOf(value)
}
