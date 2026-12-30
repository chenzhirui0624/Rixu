package cn.rixu.daily

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Work instructions carry no URIs, app identifiers, executable code or credentials. */
internal enum class Pathway{DESK,OUTPUT,PHONE}
internal enum class Move(val label:String,val path:Pathway=Pathway.DESK){
    TODO("添加待办"), SHIFT("调整时间"), DONE("完成待办"), NOTE("存到速记"), FOCUS("开始专注"),
    DOCUMENT("写文件",Pathway.OUTPUT), INVENTORY("文件清单",Pathway.OUTPUT), REPORT("工作报告",Pathway.OUTPUT),
    GROUP("分类复制",Pathway.OUTPUT), ZIP("压缩打包",Pathway.OUTPUT), MERGE("合并表格",Pathway.OUTPUT),
    STATS("分列统计",Pathway.OUTPUT), SUMMARY("原文摘录",Pathway.OUTPUT), CONVERT("提取并排版",Pathway.OUTPUT),
    REPLACE("替换副本",Pathway.OUTPUT),
    CALENDAR("新建日历事件",Pathway.PHONE), ALARM("设置闹钟",Pathway.PHONE), TIMER("系统倒计时",Pathway.PHONE),
    MAP("地图搜索",Pathway.PHONE), MAIL("邮件草稿",Pathway.PHONE), DIAL("打开拨号盘",Pathway.PHONE),
    WEB("浏览器搜索",Pathway.PHONE), SHARE("分享文字",Pathway.PHONE), OPEN("打开应用",Pathway.PHONE),
    SETTINGS("打开设置",Pathway.PHONE), PAGE("日序功能",Pathway.PHONE)
}
internal val Move.usesFiles get()=this in listOf(Move.INVENTORY,Move.GROUP,Move.ZIP,Move.MERGE,Move.STATS,Move.SUMMARY,Move.CONVERT,Move.REPLACE)
internal val agentPages=linkedMapOf("英语" to "english","词典" to "dictionary","行测" to "exam","申论" to "essays","家园" to "world",
    "错题本" to "mistakes","生词本" to "words","专注" to "focus","餐食" to "meals","备份" to "backup","计划" to "plans","速记" to "notes",
    "模型中心" to "models","日记" to "journal","双语句库" to "clips","复习" to "clipReview","工具箱" to "kit","资料分析计算" to "quickMath","算式便笺" to "calcNote",
    "截止日倒排" to "ladder","跨时区会议" to "zones","文字整理" to "cleanText","快捷流程" to "flows")
internal val systemPanels=listOf("无线网络","蓝牙","通知","显示","声音","存储空间","省电","应用","日期和时间","定位","系统设置")

@Serializable data class ActionSpec(
    val action:String,val title:String="",val body:String="",val date:String="",val time:String="",
    val minutes:Int=0,val target:String="",val format:String="",val option:String="",
    val fromSteps:List<Int> = emptyList()
){
    internal val move get()=Move.entries.firstOrNull{it.name.equals(action,true)}?:throw UserIssue("不支持该操作，未执行")
    val minute get()=if(time=="")-1 else LocalTime.parse(time).toSecondOfDay()/60
    fun fileType(fallback:OfficeType)=if(format=="")fallback else OfficeType.byExt(format)?:throw UserIssue("文档格式无法识别")
}
internal fun step(op:Move,title:String="",body:String="",day:String="",time:String="",minutes:Int=0,
                  target:String="",format:String="",option:String="")=
    ActionSpec(op.name.lowercase(),title,body,day,time,minutes,target,format,option)
@Serializable internal data class MissionReply(val summary:String="",val steps:List<ActionSpec> = emptyList(),val ask:String="")
internal enum class AgendaSpan(val label:String,val shift:Int=0,val count:Int=1){
    NONE("不附清单"), TODAY("今天"), TOMORROW("明天",1), WEEK("未来七天",0,7), PREVIOUS("近七天",-6,7)
}
internal data class SelectedTask(val ref:String,val task:Task,val writable:Boolean){
    fun publicText()="$ref  ${task.day} ${task.minute.hm()}  ${task.duration}分钟  "+(if(task.done)"已完成 "else "未完成 ")+
        (if(writable)""else "只读 ")+task.title.replace(Regex("[\\r\\n\\t]+")," ")
}
internal fun Book.forAssistant(span:AgendaSpan,today:LocalDate):List<SelectedTask>{
    if(span==AgendaSpan.NONE)return emptyList()
    val data=buildList<SelectedTask>{
        repeat(span.count){i->
            val date=today.plusDays((span.shift+i).toLong())
            for(t in dayTasks(date).filter{it.source.isBlank()}.sortedBy{if(it.minute>=0)it.minute else 1441}){
                val edit=t.repeat.isBlank()&&t.origin.isBlank()&&t.day==date.toString()&&!t.id.contains('@')&&!t.done
                add(SelectedTask("a"+(size+1),t,edit))
            }
        }
    }
    need(data.size<=90&&data.sumOf{it.task.title.length}<=6500,"这段日期的待办过多，请缩小到一天")
    return data
}
internal fun SelectedTask.exposed()=buildJsonObject{
    put("id",ref);put("date",task.day);put("time",task.minute.hm());put("minutes",task.duration)
    put("status",if(task.done)"已完成"else"未完成");put("can_change",writable);put("title",task.title)
}
internal data class MissionInput(
    val job:ReviewedWork,val files:List<OfficeFile> = emptyList(),
    val tasks:List<SelectedTask> = emptyList(), val previous:String="",
    val clock:LocalDateTime=LocalDateTime.now().withSecond(0).withNano(0),
    val range:AgendaSpan=AgendaSpan.NONE,
    val dialogue:Boolean=false
){
    val question get()=job.question
    val day get()=clock.toLocalDate()
    val shortTime get()=clock.withSecond(0).withNano(0).toString().replace('T',' ')
    fun task(ref:String)=tasks.singleOrNull{it.ref==ref}?:throw UserIssue("只能操作已选日期里显示的待办编号")
    fun file(ref:String):OfficeFile{
        val i=job.data.indexOfFirst{it.id==ref&&it.id!="draft"}
        return files.getOrNull(i)?:throw UserIssue("只允许处理本次选择的文件")
    }
    fun bound(){
        need(job.valid()&&previous.length<=7500&&tasks.size<=90,"请精简要求或附件")
        need(files.size==job.data.count{it.id!="draft"}&&files.indices.all{job.data[it].id=="f"+(it+1)},"附件已改变，请重新选择")
        need(tasks.map{it.ref}.distinct().size==tasks.size&&tasks.all{it.task.source==""},"清单中不能包含关联日记的事项")
    }
}
internal fun ActionSpec.checked(env:MissionInput):ActionSpec{
    val m=move
    need(title.length<=150&&title.none{it.code<32}&&body.length<=30000&&target.length<=240&&target.none{it.code<32}&&
        format.length<=12&&option.length<=100&&option.none{it.code<32},"步骤内容超出可处理范围")
    val hasDate= date.isNotEmpty()
    if(hasDate)need(date.matches(Regex("""\d{4}-\d{2}-\d{2}"""))&&runCatching{LocalDate.parse(date).year in 1900..2200}.getOrDefault(false),"请填写有效日期，如 2026-12-31")
    need(time==""||time.matches(Regex("""(?:[01]\d|2[0-3]):[0-5]\d""")),"时间格式应为 09:30 或 18:00")
    need(minutes in 0..1440,"时长需在一天以内")
    if(needsOriginals)need(env.files.isNotEmpty(),"请先选择文件")
    if(m in setOf(Move.TODO,Move.CALENDAR,Move.OPEN,Move.WEB,Move.MAP,Move.DOCUMENT))need(title.isNotBlank(),"请写明${m.label}的内容")
    when(m){
        Move.SHIFT,Move.DONE->{
            need(env.task(target).writable,"已完成、循环或只读待办不能批量更改")
            if(m==Move.SHIFT)need(hasDate||time.isNotEmpty(),"请指定移动到的日期或时刻")
        }
        Move.TODO->{need(body.length<=4000&&minutes<=720,"待办说明太长或时长超过 12 小时")}
        Move.NOTE,Move.SHARE->need(body.isNotBlank(),"请填写正文")
        Move.FOCUS->need(minutes in 1..180,"专注时长请选择 1 到 180 分钟")
        Move.TIMER->need(minutes in 1..1440,"请告诉我倒计时多少分钟")
        Move.ALARM->need(time!=""&&date.isBlank(),"系统闹钟只接受时刻，指定日期请用日历或待办")
        Move.CALENDAR->need(hasDate&&time!=""&&minutes<=720,"日历事件请给出日期、时间及 12 小时内的时长")
        Move.MAIL->{
            need(body.isNotBlank()||title.isNotBlank()||target.isNotBlank(),"请说明要起草的邮件")
            need(target.isBlank()||target.matches(Regex("""[a-zA-Z0-9._+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,24}""")),"一次只能填写一个邮件地址")
        }
        Move.DIAL->need(Regex("""\+?[0-9]{3,20}""").matches(target),"请填写纯数字或国际区号电话号码")
        Move.PAGE->need(title in agentPages,"这项日序功能暂时无法打开")
        Move.SETTINGS->need(title in systemPanels,"请从设置列表中选择")
        Move.REPLACE->{
            val file=env.file(target)
            need(file.ext in setOf("docx","pptx","txt","md","xlsx"),"这个文件暂不能替换")
            TextChange(title,body).check()
            need(env.job.data.first{it.id==target}.text.contains(title),"在已核对的材料内找不到需要替换的文字")
        }
        Move.GROUP->need(option in listOf("month","type","rename","copy"),"请指定按月、类型、改名或复制")
        Move.REPORT->need(env.tasks.isNotEmpty(),"请先选择有待办的日期范围")
        Move.DOCUMENT->OfficeDraft(title,fileType(OfficeType.DOC),body).validate()
        else->Unit
    }
    if(m==Move.SHIFT||m==Move.TODO)toTask(env)
    return this
}
internal fun MissionReply.checked(env:MissionInput):MissionReply{
    need(steps.size<=20&&summary.length<=9000&&ask.length<=1300&&(summary.isNotBlank()||ask.isNotBlank()||steps.isNotEmpty()),"没有可执行的方案，或动作超过 20 步")
    need(steps.sumOf{it.body.length}<=64000,"本次生成的正文太多，请拆成两次处理")
    steps.checkLinks()
    steps.forEach{it.checked(env)}
    need(steps.count{it.move==Move.FOCUS}<=1,"一次只能启动一段专注")
    val updates=steps.filter{it.move in setOf(Move.SHIFT,Move.DONE)}
    need(updates.map{it.target}.distinct().size==updates.size,"同一次操作不能多次调整一条待办")
    need(steps.distinct().size==steps.size,"计划中存在重复操作")
    return this
}
internal fun OfficeFile.monthKey():String{
    if(modified>0)return Instant.ofEpochMilli(modified).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM",Locale.ROOT))
    val inferred=Regex("""(?<!\d)((?:19|20)\d{2})[-_.年]?(0[1-9]|1[0-2])(?=[^0-9]|[0-3]\d(?:\D|$)|$)""").find(name)
    return if(inferred==null)"日期未知" else inferred.groupValues[1]+"-"+inferred.groupValues[2]
}
internal fun MissionInput.copies(s:ActionSpec):List<FileCopy>{
    val mode=when(s.option){"rename"->Filing.RENAME;"type"->Filing.SORT;else->Filing.COPY}
    val copy=workCopies(files,mode,s.title)
    return if(s.option=="month")copy.map{it.copy(dir=it.src.monthKey())} else copy
}
