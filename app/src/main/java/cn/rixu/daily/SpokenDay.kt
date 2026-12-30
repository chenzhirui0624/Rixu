package cn.rixu.daily

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.text.Normalizer

private const val numerals="[0-9零〇一二两三四五六七八九十百]{1,4}"
internal val dayRule=Regex("""每个工作日|每个周末|工作日|每(?:个)?(?:周|星期|礼拜)[一二三四五六日天](?:[、和及到至]?[一二三四五六日天])*|每天|每日|每早|每晚|天天""")
private val loosePeriod=Regex("""凌晨|清晨|早上|上午|中午|下午|傍晚|晚上|夜里|早晨""")
private val routineCue=Regex("""起床后|晨间|早起后|睡前|睡觉前|出门前|上班前|下班前|下班后|回家后|每天早上|每日早晨|每天晚上""")
private val everydayVerbs=Regex("""洗漱|刷牙|洗脸|洗头|洗澡|换衣服|穿衣服|喝水|吃早餐|吃早饭|吃午饭|吃晚饭|吃个?饭|吃药|吃保健品|带钥匙|拿(?:一个|个)?(?:大的?)?快递|取(?:个)?快递|准备证件|关灯|检查门窗|看邮件|回邮件|写日记|背单词|给.{1,6}?(?:回消息|打电话|发邮件)|买洗衣液|取文件|赶地铁""")
private val mainBreaks=Regex("""[，,、;\n。!?！？]+|接下来|接着|然后|之后再|还有(?:一件事)?|再(?=去|用|花|做|留|给|回|打|拿|取|洗|换|吃|看|喝|买|写|带|准备|整理|开会|出门)|最后(?:再)?|以及""")
private val instructionTail=Regex("""(?:你|请|就|帮我|麻烦你|都|一起)*(?:帮我|给我)?(?:安排(?:在|到|进|一下)|排(?:入|在|到|进)|放(?:进|在|到)|加(?:进|到|入)|记(?:进|到|入))(?:我|这|当天|今天|明天|里|面|后天|的|一下|吧|到|去|日程表?|时间线|计划|待办事项?|清单|上|中|就行了?|用中文|来|安排|好|找个空档|合适的时间|空档|空闲时间)*$""")
private val fluff=Regex("""^(?:(?:我|请|你|给我|帮我|替我|提醒我|提醒|麻烦你|记得|需要|想要|想|还要|还得|必须|要|可以|有一[个场件次]|有个|有场|有(?=预约|会议|安排)|一个|一项|一件事|一条|一次|一场|一份|一件|在|的|先|并且|再|并|顺便|记一下|顺手|另外|然后|比如|还需要|中间|预留|留出|留|安排一下|安排|加个|加一个|添加一个|补一个|打算|这几件事|花|抽出|用时|用|找个空档|找时间|找个时间|做一下|得)\s*|[\s:：])+""")
private val vague=Regex("""^(?:上午|下午|早上|晚上|日程|时间线|安排|待办|任务|清单|一下|事情|例行|重复|用中文来?安排|加到日程|开始|要做的事|这些事|其他|别的|我|之前|前|空档|日程里面|大概|中间|去|点)?$""")
private val amountCue=Regex("""(?:($numerals)个?半小时|半个?小时|($numerals)\s*个?\s*(小时|分钟|分(?!钟|类|之|数|析|享|组)))""")
private val stripAtEnd=Regex("""(?:大概|大约|约需|预计用时|预计|用时|需要|花费|共计|共|大概用|要用|留出|左右|左右吧|分钟左右|提醒我|提醒|准时|一下吧|吧|再|[\s:：])+$""")
private val beforeLeave=Regex("""(?:中午)?(?:在)?(?:出门|离开|出发)(?:之)?前""")
private val ChineseDate=Regex("""([零〇一二两三四五六七八九十]{1,3})月([零〇一二两三四五六七八九十]{1,3})[号日]?""")
private val amountRelative=Regex("""(?:半个?小时|$numerals\s*个?(?:小时|分钟))以?后""")
private val exactEnd=Regex("""^(?:到|至|[-~—])\s*((?:凌晨|清晨|早上?|上午|中午|下午|傍晚|晚上?|夜里)?\s*$numerals\s*(?:[:：]\d{1,2}|[点时](?:(?:半|一刻|三刻)|${numerals}分?)?))""")
private val reminderBefore=Regex("""提前\s*(半个?小时|$numerals\s*个?(?:小时|分钟))\s*提醒(?:我)?""")

private fun String.trimWords():String=trim().replace(fluff,"").replace(stripAtEnd,"").trim()
internal fun String.cleanSpeech():String=Normalizer.normalize(this,Normalizer.Form.NFKC)
    .replace(Regex("""(\d{1,2}:\d{2})\s*[-—~]\s*(?=\d{1,2}:\d{2})"""),"$1到")
    .replace("明儿","明天").replace("今儿","今天").replace("明早","明天早上")
    .replace("今晚","今天晚上").replace("今早","今天早上").replace("明晚","明天晚上")
    .replace("每晚","每天晚上").replace("每早","每天早上").replace("早晨","早上")
    .replace("半个小时","半小时").replace("半钟头","半小时").replace("个钟头","小时")
    .replace(ChineseDate){m->"${naturalNumber(m.groupValues[1])}月${naturalNumber(m.groupValues[2])}日"}
    .replace(Regex("""(下午|上午|晚上|早上|中午)\s+(?=$numerals)"""),"$1")
    .replace(Regex("""[ \t]+""")," ").trim()
private fun minutesOf(value:String):Int{
    val parts=amountCue.matchEntire(value)?.groupValues?:throw UserIssue("没听清用时，请试试「半小时」")
    if(parts[1]!="")return (naturalNumber(parts[1])?:0)*60+30
    if(parts[2]=="")return 30
    return (naturalNumber(parts[2])?:0)*(if(parts[3]=="小时")60 else 1)
}
internal fun estimate(subject:String):Int=when{
    subject.hasAny("喝水","吃药","保健品","关灯","带钥匙","锁门")->2
    subject.hasAny("刷牙","洗脸","拿伞","换衣服","穿衣","准备证件","回消息","回复消息")->5
    subject.hasAny("洗漱","整理桌面","回邮件","打电话","检查","收拾","取快递","拿快递","快递")->10
    subject.hasAny("出门","出发","洗澡","早餐","早饭","散步","写日记","背单词")->15
    subject.hasAny("吃饭","午饭","晚饭","洗头","锻炼","跑步","通勤")->30
    subject.hasAny("预约","面试","培训","拜访","电影")->60
    subject.hasAny("会议","开会","例会","午餐","晚餐")->30
    else->25
}
private fun periodWindow(p:String)=when(p){
    "凌晨"->0 to 360
    "清晨"->360 to 540
    "早","早上","早晨"->420 to 660
    "上午"->480 to 720
    "中午"->690 to 840
    "下午"->780 to 1080
    "傍晚"->1020 to 1200
    "晚","晚上","夜里"->1080 to 1380
    else->480 to 1320
}
private fun String.repeatCode():String{
    if(isBlank())return ""
    if(contains("工作日"))return "12345"
    if(contains("周末"))return "67"
    if(!hasAny("周","星期","礼拜"))return "D"
    val days=mapNotNull{c->"一二三四五六日天".indexOf(c).takeIf{it>=0}?.coerceAtMost(6)?.plus(1)}
    if(hasAny("到","至")&&days.size==2&&days.first()<days.last())return (days.first()..days.last()).joinToString("")
    return days.distinct().sorted().joinToString("")
}
private fun List<String>.splitActions():List<String> = flatMap{raw->
    val matches=everydayVerbs.findAll(raw).toList()
    if(matches.size<=1)listOf(raw)else{
        val cuts=matches.drop(1).map{it.range.first}
        (listOf(0)+cuts).zipWithNextWithEnd(raw)
    }
}
private fun List<Int>.zipWithNextWithEnd(raw:String)=(this+raw.length).zipWithNext{a,b->
    raw.substring(a,b).trim().trimEnd('和','并','再','还','及','要')
}
private fun spokenChunks(text:String):List<String> {
    val boundaries=mutableSetOf<Int>()
    val cues=timeCue.findAll(text).filterNot{it.value.endsWith("点")&&text.getOrNull(it.range.last+1)=='心'}.toList()
    for((index,cue) in cues.withIndex()){
        if(cue.range.first==0)continue
        val before=text.substring(0,cue.range.first).trimEnd()
        if(before.endsWith("到")||before.endsWith("至")||before.endsWith("-")||before.endsWith("~"))continue
        if(index>0&&!mainBreaks.containsMatchIn(text.substring(cues[index-1].range.last+1,cue.range.first))){
            val whenPart=dateCue.findAll(before).lastOrNull()?.takeIf{it.range.last==before.lastIndex}
            boundaries.add(whenPart?.range?.first?:cue.range.first)
        }
    }
    for(phrase in beforeLeave.findAll(text)){
        if(phrase.range.first>0)boundaries.add(phrase.range.first)
    }
    val clean=buildString{text.forEachIndexed{i,c->if(i in boundaries)append('，');append(c)}}
    return clean.split(mainBreaks).map{it.trim().replace(instructionTail,"").trim()}
        .filter{it.isNotBlank()}.splitActions()
}

internal enum class WhereDay { FIT, ANYTIME, LATER }
private data class HeardTask(val proposal:DayRequest,val before:Boolean,val period:String)
private fun makeRoutine(items:List<HeardTask>,raw:String,rule:String,group:String,mode:WhereDay):DayRequest{
    val first=items.first().proposal
    val parts=items.map{it.proposal.task}
    need(parts.all{it.day==parts[0].day},"这组小事跨了日期，请分别建立日常流程")
    val steps=parts.map{DayStep(title=it.title,minutes=it.duration)}
    need(steps.validSteps(),"每一步请控制在 120 字和 240 分钟内，整组不超过一天")
    val name=group.ifBlank{when{
        "睡前" in raw||"睡觉前" in raw||"晚上" in raw->"睡前准备"
        "出门前" in raw->"出门前"
        "下班" in raw->"下班收尾"
        "上班" in raw->"开始工作"
        "回家后" in raw->"回家后"
        raw.hasAny("洗漱","起床","早上","早起","晨间","刷牙")->"晨间准备"
        else->"日常清单"
    }}
    val timed=parts.firstOrNull{it.minute>=0}
    val task=first.task.copy(title=name,steps=steps,duration=steps.sumOf{it.minutes},
        minute=timed?.minute?:-1, repeat=if(mode==WhereDay.LATER)""else rule,alert=timed?.alert?:-1)
    return first.copy(task=task,flex=false,suggested=items.any{it.proposal.suggested},alarm=task.alert>=0)
}
private fun parseTime(cue:String,period:String,clock:LocalDateTime):Int{
    val value=stamp((if(loosePeriod.containsMatchIn(cue))""else period)+cue.trim(),clock)
    need(value.time!="","请换一种时间写法，例如 15:30")
    return LocalTime.parse(value.time).toSecondOfDay()/60
}
/** Local parse only. No database mutation or network. Unspecified days use the date shown in the planner. */
internal fun planFromWords(input:String,on:LocalDate,clock:LocalDateTime,where:WhereDay=WhereDay.FIT,
        asRoutine:Boolean=false,groupName:String=""):List<DayRequest>{
    need(input.isNotBlank()&&input.length<=1200,"说说要做的事，最多 1200 字")
    val normalized=input.cleanSpeech()
    val repeatMatch=dayRule.find(normalized)
    val rule=repeatMatch?.value.orEmpty().repeatCode()
    val raw=if(repeatMatch!=null)normalized.removeRange(repeatMatch.range)else normalized
    val useInbox=where==WhereDay.LATER||raw.hasAny("只记待办","只记下来","先不排时间","先放待安排","放进待安排")
    val grouped=asRoutine || (rule.isNotBlank() && routineCue.containsMatchIn(normalized))
    val initialDay=if(dateCue.containsMatchIn(raw)&&dateCue.findAll(raw).map{it.value}.distinct().count()==1)
        stamp(dateCue.find(raw)!!.value,clock).day.asDay() else on
    var current=initialDay
    var period=""
    var before=false
    var cutoff:Int?=null
    var loose=""
    var pendingStart:Int?=null
    val parsed=mutableListOf<HeardTask>()
    val sequence=spokenChunks(raw)
    need(sequence.size<=50,"事情有点多，请分两次说")
    for(part in sequence){
        var chunk=part
        val relative=amountRelative.find(chunk)
        val dayMatch=dateCue.find(chunk)
        var day=current
        if(dayMatch!=null){
            day=stamp(dayMatch.value,clock).day.asDay()
            current=day
            period="";before=false;cutoff=null
            chunk=chunk.removeRange(dayMatch.range)
        }
        val head=beforeLeave.find(chunk)
        if(head!=null){before=true;cutoff=null}
        if(head==null&&chunk.trim().matches(Regex("""(?:在那|这)?之前.*"""))){
            cutoff=parsed.lastOrNull{it.proposal.task.day==day.toString()&&it.proposal.task.minute>=0}?.proposal?.task?.minute
            before=cutoff!=null
            chunk=chunk.trim().replaceFirst(Regex("""^(?:在那|这)?之前"""),"")
        }
        if(chunk.hasAny("出门后","回来后","回家后","到家后")){before=false;cutoff=null}
        val whenDay=loosePeriod.find(chunk)?.value.orEmpty()
        if(whenDay!="")period=whenDay
        val requested=reminderBefore.find(chunk)
        val lead=if(requested!=null)minutesOf(requested.groupValues[1])else if("提醒" in chunk)0 else -1
        need(lead<=10080,"提前提醒最长为七天")
        if(requested!=null)chunk=chunk.removeRange(requested.range)
        var fixed=-1
        var duration=0
        var assumed=false
        if(relative!=null){
            before=false;cutoff=null
            val whenAt=stamp(relative.value,clock)
            day=whenAt.day.asDay();current=day
            fixed=LocalTime.parse(whenAt.time).toSecondOfDay()/60
            chunk=chunk.replaceFirst(relative.value,"")
        }else{
            val cue=timeCue.find(chunk)?.takeUnless{it.value.endsWith("点")&&chunk.getOrNull(it.range.last+1)=='心'}
            if(cue!=null){
                before=false;cutoff=null
                val hour=naturalNumber(cue.groupValues[2])?:-1
                val inherited=if(whenDay==""&&period!=""&&hour in 1..11)period else ""
                fixed=parseTime(cue.value,inherited,clock)
                assumed=inherited!=""&&fixed/60!=hour
                val after=chunk.substring(cue.range.last+1).trimStart()
                val end=exactEnd.find(after)
                if(end!=null){
                    val until=parseTime(end.groupValues[1],period,clock)
                    need(until>fixed,"结束时间要晚于开始，请把跨天的事分成两条")
                    duration=until-fixed
                }
                chunk=chunk.substring(0,cue.range.first)+" "+after.removePrefix(end?.value.orEmpty())
                if(cue.groupValues[1]!="")period=cue.groupValues[1]
            }
        }
        val length=amountCue.find(chunk)
        if(length!=null){
            if(duration==0)duration=minutesOf(length.value)
            need(duration in 1..1440,"单件用时应为 1 至 1440 分钟")
            chunk=chunk.removeRange(length.range)
        }
        if(fixed<0&&whenDay!="")chunk=chunk.replaceFirst(whenDay,"")
        chunk=chunk.replace(beforeLeave,"").replace("出发之前","").replace("之前我","我")
        if(grouped)chunk=chunk.replace(routineCue,"").replace("早起","").replace("起床","").replace("睡前","")
        chunk=chunk.replace(Regex("""只记待办|只记下来|先不排时间|先放待安排|放进待安排|随时都行|时间不限|不限时间"""),"")
        val title=chunk.trimWords().replace(Regex("""^(?:的)?(?:时候|之后|之前|前要|前|后要|后|需要做|做完|要做|这几件|分别是|清单|开始)[:：\s]*"""),"").trimWords()
        if(vague.matches(title)){
            if(lead>=0&&fixed<0&&duration==0&&parsed.isNotEmpty()){
                val last=parsed.last()
                parsed[parsed.lastIndex]=last.copy(proposal=last.proposal.copy(alarm=!useInbox,task=last.proposal.task.copy(alert=if(useInbox)-1 else lead)))
            }else if(fixed>=0&&duration==0&&"开始" in part){
                pendingStart=fixed
            }else if(fixed>=0||duration>0)loose=part
            continue
        }
        need(title.length<=280,"有一件事太长了，试着用逗号分开")
        val later=useInbox
        val target=if(later)"" else dateForRepeat(day,rule).toString()
        val minute=if(later)-1 else fixed.takeIf{it>=0}?:pendingStart?:-1
        pendingStart=null
        val anytime=where==WhereDay.ANYTIME||raw.hasAny("不限时间","随时都行","时间不限")
        val flex=!later&&!anytime&&minute==-1&&!grouped&&rule==""
        val range=periodWindow(if(before&&period=="下午"&&whenDay=="")""else period)
        val task=Task(title=title,minute=minute,duration=if(duration==0)estimate(title)else duration,
            repeat=if(later)""else rule,day=target,alert=if(later)-1 else lead)
        val caution=if(assumed)"按上文理解为 "+fixed.hm() else ""
        parsed+=HeardTask(DayRequest(task,flex,range.first,cutoff?:range.second,duration==0,caution,lead>=0&&!later,
            towardEnd=cutoff!=null),before,period)
    }
    need(parsed.isNotEmpty(),"没找到要做的事。可以说「明天下午三点拿快递」")
    need(parsed.size<=32,"一次最多 32 件，试试分开说")
    need(loose==""&&pendingStart==null,"有时间没有对应事项，请把时间和要做的事写在一起")
    if(grouped&&parsed.size>1&&parsed.map{it.proposal.task}.count{it.minute>=0}<=1)
        return listOf(makeRoutine(parsed,normalized,rule,groupName.take(60).trim(),if(useInbox)WhereDay.LATER else where))
    return parsed.map{heard->
        val r=heard.proposal
        if(!heard.before||!r.flex)r else{
            val departure=if(r.towardEnd)r.last else
                parsed.map{it.proposal.task}.filter{it.day==r.task.day&&it.minute>=0&&it.title.hasAny("出门","出发","离开")}.minOfOrNull{it.minute}
            if(departure==null)r.copy(reason="没说出门时间，请核对")else{
                val lunch=heard.period=="中午"||r.task.title.hasAny("吃午饭","午餐")||
                    (r.task.title=="吃饭"&&departure in 810..1019)
                val upper=if(lunch)minOf(departure,840)else departure
                val lower=when{lunch->660;departure<600->minOf(360,departure);else->minOf(r.first,480)}
                r.copy(first=lower,last=upper,towardEnd=true,anchor=departure)
            }
        }
    }
}
