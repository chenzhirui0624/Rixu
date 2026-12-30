package cn.rixu.daily

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalDateTime

/** A step belongs to its task. Recurring occurrences are detached on the first check. */
@Serializable data class DayStep(
    override val id:String=uid(), val title:String="", val minutes:Int=5, val done:Boolean=false
):HasId

internal const val STEPS_LIMIT=32
internal fun List<DayStep>.validSteps()=size<=STEPS_LIMIT && distinctBy{it.id}.size==size &&
    all{it.id.isNotBlank() && it.id.length<=80 && it.title.isNotBlank() && it.title.length<=120 && it.minutes in 1..240} &&
    sumOf{it.minutes}<=1440
internal fun List<DayStep>.fresh()=map{it.copy(done=false)}
internal fun Task.progressLabel()=if(steps.isEmpty())""else "${steps.count{it.done}}/${steps.size} 步"
internal fun Task.marked(yes:Boolean,at:Long=now())=copy(
    done=yes,finished=if(yes)at else 0L, steps=when{
        steps.isEmpty()->steps
        yes->steps.map{it.copy(done=true)}
        steps.all{it.done}->steps.fresh()
        else->steps
    })
internal fun Task.checkStep(key:String,checked:Boolean,at:Long=now()):Task{
    if(steps.none{it.id==key})return this
    val changed=steps.edit(key){it.copy(done=checked)}
    val complete=changed.all{it.done}
    return copy(steps=changed,done=complete,finished=if(complete) finished.takeIf{it>0}?:at else 0L)
}
internal fun Book.toggleStep(taskId:String,stepId:String,checked:Boolean,at:Long=now()):Book{
    val t=task(taskId)?:return this
    val next=t.checkStep(stepId,checked,at)
    if(next==t)return this
    val f=activeFocus()
    val b=if(f!=null&&checked&&f.target==taskId&&(next.done||f.stepKey==stepId))
        endStep(f.id,false,at=at)else this
    return b.putTask(next)
}
internal fun Book.sourceRoutine(t:Task):Task?{
    if(t.repeat.isNotBlank())return t
    val on=t.id.substringAfterLast('@',"")
    if(on.isEmpty())return null
    return tasks.byId(t.id.substringBeforeLast('@'))?.takeIf{it.repeat!="" && (it.until==""||it.until>=on)}
}
internal fun Book.beginStep(taskId:String,stepId:String="",at:Long=now()):Book{
    val t=task(taskId)?:throw UserIssue("找不到这件事")
    need(activeFocus()==null,"先结束当前的计时")
    val step=if(stepId=="")null else t.steps.byId(stepId)?:throw UserIssue("这一步已调整")
    need(!t.done&&step?.done!=true,"这件事已经完成了")
    val sec=(step?.minutes?:t.duration)*60
    val f=Focus(target=t.id,stepKey=step?.id.orEmpty(),name=step?.title?:t.title,total=sec,
        left=sec,until=at+sec*1000L,started=at)
    return copy(focus=focus+f)
}
internal fun Book.endStep(session:String,mark:Boolean,advance:Boolean=false,at:Long=now()):Book{
    val f=activeFocus()?.takeIf{it.id==session}?:return this
    val left=f.remaining(at).coerceIn(0,f.total)
    val records=if(left==f.total)focus.dropId(session)
        else focus.edit(session){it.copy(left=left,until=0,completed=at)}
    val update=copy(focus=records)
    val current=task(f.target)?:return update
    if(!mark||current.done)return update
    if(f.stepKey=="")return update.putTask(current.marked(true,at))
    if(current.steps.none{it.id==f.stepKey})return update
    val next=current.checkStep(f.stepKey,true,at)
    val result=update.putTask(next)
    val open=next.steps.firstOrNull{!it.done}
    return if(advance&&open!=null)result.beginStep(current.id,open.id,at) else result
}
internal fun Book.changeTimer(session:String,extraMinutes:Int=0,at:Long=now()):Book{
    val f=activeFocus()?.takeIf{it.id==session}?:return this
    need(extraMinutes in 0..60 && f.total+extraMinutes*60<=86400,"这次已到计时上限")
    val rest=f.remaining(at).coerceIn(0,f.total)+extraMinutes*60
    val paused=if(extraMinutes==0) f.until>0L else f.until==0L&&f.left>0
    return copy(focus=focus.edit(f.id){it.copy(left=rest,until=if(paused||rest==0)0 else at+rest*1000L,total=f.total+extraMinutes*60)})
}

internal data class Ritual(val name:String,val parts:List<Pair<String,Int>>,val icon:String,val time:Int,val repeat:String){
    fun task(on:LocalDate):Task{
        var day=on
        while(repeat!=""&&repeat!="D"&&day.dayOfWeek.value.toString() !in repeat)day=day.plusDays(1)
        return Task(title=name,day=day.toString(),minute=time,duration=parts.sumOf{it.second},
            repeat=repeat,steps=parts.map{DayStep(title=it.first,minutes=it.second)},motif=icon)
    }
}
internal val rituals=listOf(
    Ritual("晨间准备",listOf("喝水" to 2,"洗漱" to 8,"吃早餐" to 15,"换衣服" to 5),"sunrise",-1,"D"),
    Ritual("出门前",listOf("带上钥匙和证件" to 2,"检查手机和充电宝" to 2,"关窗、关灯" to 1),"bag",-1,""),
    Ritual("开始工作",listOf("看今天的预约" to 3,"整理要回复的消息" to 5,"选出最重要的一件事" to 2),"work",540,"12345"),
    Ritual("下班收尾",listOf("跟进未回复的消息" to 5,"保存并备份文件" to 5,"写下明天的第一件事" to 3),"file",1050,"12345"),
    Ritual("英语练习",listOf("听一遍对话" to 3,"跟读重点句" to 4,"合上原文默写" to 3),"learn",-1,"D"),
    Ritual("睡前放松",listOf("放下手机" to 1,"洗漱" to 7,"写两句日记" to 5,"关灯" to 1),"moon",1350,"D")
)
internal fun LocalDate.dayCaption(today:LocalDate=LocalDate.now()):String{
    val short=when(this){today->"今天";today.plusDays(1)->"明天";today.plusDays(2)->"后天";else->""}
    return (if(short=="")""else "$short  ")+(if(year==today.year)""else "${year}年")+cn()+" "+weekName()
}
internal fun nextTick(now:LocalDateTime)=((now.toLocalTime().toSecondOfDay()+299)/300)*5
internal fun Task.arcEnd()=if(minute>=0)(minute+duration).coerceAtMost(1440)else -1
internal fun Task.slotText()=when{
    day==""->"待安排"
    minute<0->"随时"
    else->minute.hm()+"–"+arcEnd().hm()
}
