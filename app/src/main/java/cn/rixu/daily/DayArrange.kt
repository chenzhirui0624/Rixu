package cn.rixu.daily

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** Flexible requests can fill empty intervals. Fixed minutes and existing tasks never move implicitly. */
@Serializable internal data class DayRequest(
    val task:Task, val flex:Boolean=false, val first:Int=480, val last:Int=1320,
    val suggested:Boolean=false, val reason:String="", val alarm:Boolean=false,
    val include:Boolean=true, val towardEnd:Boolean=false,val anchor:Int=0
)
internal data class PreviewSlot(
    val request:DayRequest,val task:Task,val message:String="",val caution:String="",
    val conflict:Boolean=false,val duplicate:Boolean=false
)
internal fun friendlyTime(min:Int)=if(min<0)"随时"else min.hm()
internal fun dateForRepeat(day:LocalDate,rule:String):LocalDate {
    if(rule.isEmpty()||rule=="D"||rule=="M")return day
    need(rule.matches(Regex("[1-7]{1,7}")),"请选择重复日期")
    var d=day
    while(d.dayOfWeek.value.digitToChar() !in rule)d=d.plusDays(1)
    return d
}
internal fun String.simpleTitle()=trim().lowercase().replace(Regex("""[\s，。！？、,!.?]"""),"")
internal fun List<Task>.nextOpening(start:Int,duration:Int,end:Int,gap:Int):Int?{
    if(start+duration>end)return null
    var cursor=start
    for(t in sortedBy{it.minute}){
        if(t.minute<0)continue
        if(cursor+duration+gap<=t.minute)break
        cursor=maxOf(cursor,t.minute+t.duration+gap)
    }
    return cursor.takeIf{it+duration<=end}
}
internal fun List<Task>.previousOpening(earliest:Int,duration:Int,end:Int,gap:Int):Int?{
    var stop=end
    for(t in sortedByDescending{it.minute+it.duration}){
        if(t.minute<0||t.minute>=stop+gap)continue
        if(stop-duration>=t.minute+t.duration+gap)break
        stop=minOf(stop,t.minute-gap)
    }
    return (stop-duration).takeIf{it>=earliest}
}
internal fun Book.propose(entries:List<DayRequest>,clock:LocalDateTime,gap:Int):List<PreviewSlot>{
    need(entries.size<=32&&gap in 0..60,"一次可以编排 32 件事")
    val today=clock.toLocalDate()
    val times=mutableMapOf<String,MutableList<Task>>()
    val present=mutableMapOf<String,List<Task>>()
    val positions=mutableMapOf<String,Int>()
    val backwards=mutableMapOf<Pair<String,Int>,Int>()
    val duplicates=mutableSetOf<Pair<String,String>>()
    val selected=entries.filter{it.include}
    val anchors=selected.filterNot{it.flex}.map{it.task}.filter{it.day!=""&&it.minute>=0}
    fun already(day:String):List<Task> = present.getOrPut(day){
        if(day=="")unplanned() else dayTasks(day.asDay())
    }
    fun reserved(day:String)=times.getOrPut(day){
        val d=day.asDay()
        (already(day)+anchors.filter{it.happens(d)}).filter{it.minute>=0}.toMutableList()
    }
    // Anchor preparations to the appointment, working backwards. Other requests fill
    // the remaining space, small windows before the unconstrained items.
    fun place(r:DayRequest,reverse:Boolean){
        val t=r.task;val day=t.day.asDay()
        val dayStart=if(day==today)nextTick(clock)else 0
        val room=reserved(t.day)
        val earliest=maxOf(dayStart,r.first)
        val approaching=t.day to (r.anchor.takeIf{it>0}?:r.last)
        val found=when{
            day<today->null
            reverse->room.previousOpening(earliest,t.duration,minOf(r.last,backwards[approaching]?:r.last),gap)
            else->room.nextOpening(earliest,t.duration,r.last,gap)
        }
        if(found!=null){
            positions[t.id]=found
            if(reverse)backwards[approaching]=found-gap
            room.add(t.copy(minute=found))
        }
    }
    val movable=selected.filter{it.flex&&it.task.day!=""}
    movable.filter{it.towardEnd}.asReversed().forEach{place(it,true)}
    movable.filterNot{it.towardEnd}.sortedWith(compareBy<DayRequest>{it.last-it.first}.thenBy{it.first}).forEach{place(it,false)}
    return entries.map{r->
        val t=r.task
        if(!r.include)return@map PreviewSlot(r,t)
        val date=t.day
        val occupied=if(date.isBlank())mutableListOf() else reserved(date)
        val on=date.takeIf{it!=""}?.asDay()
        val useFlex=r.flex&&on!=null
        val start=when{
            date==""->-1
            !useFlex->t.minute
            else->positions[t.id]?:-1
        }
        val task=t.copy(minute=start,alert=if(start<0)-1 else if(r.alarm)t.alert.coerceAtLeast(0) else -1)
        val overlap=if(start<0)emptyList()else occupied.clashes(task)
        val duplicate=!duplicates.add(date to t.title.simpleTitle())||
            already(date).any{!it.done&&it.id!=t.id&&it.title.simpleTitle()==t.title.simpleTitle()}
        val caution=buildList{
            if(start>=0&&start+t.duration>1440)add("结束时间跨天，请缩短或改时间")
            if(duplicate)add("已有同名事项，请核对")
            if(overlap.isNotEmpty())add("与「"+overlap.first().title.take(16)+"」重叠")
            if(on!=null&&(on<today||on==today&&start>=0&&start<clock.toLocalTime().toSecondOfDay()/60))add("时间已过")
            if(useFlex&&start<0)add("这段时间放不下，先列为随时")
            if(r.alarm&&start<0)add("没有具体时间，尚未设置提醒")
            if(start>=0&&task.alert>0&&on!=null&&on.atStartOfDay().plusMinutes(start.toLong())>=clock&&
                on.atStartOfDay().plusMinutes((start-task.alert).toLong())<=clock)add("提前提醒时间已过，可改成准时提醒")
            if(r.reason.isNotBlank())add(r.reason)
        }.joinInfo()
        val message=listOf(when{
            useFlex&&start>=0&&r.towardEnd->"提前准备"
            useFlex&&start>=0->"空档"
            start>=0->"指定"
            else->""
        },if(r.suggested)"时长预估"else "",if(task.alert>0)"提前${task.alert}分钟"else if(task.alert==0)"提醒"else "",
            if(t.repeat.isNotEmpty())task.repeats()else "").joinInfo()
        PreviewSlot(r,task,message,caution,overlap.isNotEmpty(),duplicate)
    }
}
internal fun Book.acceptDay(slots:List<PreviewSlot>,source:Book):Book{
    val items=slots.filter{it.request.include}.map{it.task}
    need(items.isNotEmpty()&&items.size<=32,"先勾选要加入的事情")
    need(tasks==source.tasks&&goals==source.goals,"日程刚有变化，请再核对一次")
    need(items.distinctBy{it.id}.size==items.size&&items.none{task(it.id)!=null},"已经保存过这批安排")
    items.forEach{t->
        need(t.title.isNotBlank()&&t.title.length<=280&&t.duration in 1..1440&&t.minute in -1..1439&&
            t.minute+t.duration<=1440&&t.steps.validSteps(),"请检查标题、时间和步骤")
        if(t.day=="")need(t.minute<0&&t.repeat=="","重复安排需要先选日期")
        else need(dateForRepeat(t.day.asDay(),t.repeat)==t.day.asDay(),"请核对重复安排的开始日期")
    }
    return copy(tasks=tasks+items)
}
internal fun List<Task>.freeWindows(from:Int,to:Int):List<IntRange>{
    if(to<=from)return emptyList()
    val gaps=mutableListOf<IntRange>()
    var at=from
    for(t in filter{it.minute>=0}.sortedBy{it.minute}){
        if(t.minute>=to)break
        if(t.minute>at)gaps+=at until t.minute
        at=maxOf(at,t.minute+t.duration)
    }
    if(at<to)gaps+=at until to
    return gaps
}
internal fun Book.inGap(t:Task,day:LocalDate,now:LocalDateTime=LocalDateTime.now()):Task?{
    val changed=t.copy(day=day.toString(),minute=-1)
    val open=dayTasks(day).filter{it.id!=t.id}
    val from=if(day==now.toLocalDate())maxOf(480,nextTick(now))else 480
    val limit=if(t.due==changed.day)t.dueMin.coerceAtMost(1320)else 1320
    return open.nextOpening(from,t.duration,limit,config.pauseGap)?.let{changed.copy(minute=it)}
}

/** Move only the items in this preview group. */
internal fun List<DayRequest>.moveGroup(from:String,day:LocalDate):List<DayRequest> = map{r->
    if(r.task.day!=from)r else{
        val adjusted=dateForRepeat(day,r.task.repeat)
        val caution=listOf(r.reason.takeUnless{it.contains("日期")||it.startsWith("按重复周期改到")}.orEmpty(),
            if(adjusted==day)""else "按重复周期改到 "+adjusted.cn()).joinInfo()
        r.copy(task=r.task.copy(day=adjusted.toString()),reason=caution)
    }
}
