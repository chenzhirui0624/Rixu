package cn.rixu.daily


import java.time.LocalDate
import java.time.LocalDateTime

/** A transfer plan holds the original objects, so review never writes through a stale preview. */
internal data class DayTransfer(val from:Task,val to:Task?=null,val note:String="",val available:Boolean=true)
internal data class Closing(
    val day:LocalDate,val target:LocalDate,val finished:List<Task>,val open:List<DayTransfer>,val spent:Int
){
    val moves get()=open.filter{it.to!=null}
    val choices get()=open.filter{it.available}
    val count get()=finished.size+open.size
}
private fun Task.afterDeadline(day:String)=due!=""&&due<day

internal fun Book.closeDay(date:LocalDate,target:LocalDate,chosen:Collection<String>,keep:Boolean,
    clock:LocalDateTime=LocalDateTime.now()):Closing{
    val today=clock.toLocalDate()
    val work=dayTasks(date)
    val targetKey=target.toString()
    val reserved=dayTasks(target).toMutableList()
    val completed=work.filter{it.done}
    val occupiedBy=activeFocus()?.target
    val spent=focus.filter{it.completed>0&&it.completed.local().toLocalDate()==date}.sumOf{it.spent().toLong()}/60
    val chosenIds=chosen.toSet()
    val parents=tasks.filter{it.repeat!=""}.mapTo(hashSetOf()){it.id}
    val names=reserved.mapTo(hashSetOf()){it.title.simpleTitle()}
    val next=if(target==today)nextTick(clock)else 0
    val earliest=if(keep)next else maxOf(480,next)
    val rows=work.filterNot{it.done}.map{t->
        val blocked=when{
            t.id==occupiedBy->"正在计时，先结束专注"
            '@' in t.id&&t.id.substringBeforeLast('@') in parents->"按原周期重复，只调整这一次请点标题"
            t.afterDeadline(targetKey)->"所选日期已过截止日"
            target<=date||target<today->"请选晚于原安排且还没过去的日期"
            else->""
        }
        if(blocked!="")return@map DayTransfer(t,note=blocked,available=false)
        if(t.id !in chosenIds)return@map DayTransfer(t)
        val end=if(t.due==targetKey)t.dueMin else 1440
        val start=if(keep)t.minute else reserved.nextOpening(earliest,t.duration,minOf(end,1320),config.pauseGap)
        val candidate=start?.let{minute->t.copy(day=targetKey,minute=minute,postponed=t.postponed+1)}
        val problem=when{
            start==null||candidate==null->"没有足够空档，点标题可手动安排"
            start>=0&&start<earliest->"这个时刻已过"
            start>=0&&start+t.duration>end->if(end<1440)"会超过截止时间"else "结束时间跨天"
            start>=0&&reserved.clashes(candidate).isNotEmpty()->"时间重叠，试试找空档"
            else->""
        }
        if(candidate==null||problem.isNotBlank())return@map DayTransfer(t,note=problem)
        reserved.add(candidate)
        val duplicate=!names.add(t.title.simpleTitle())
        val note=listOf(if(duplicate)"这天已有同名安排"else "",
            if(candidate.minute<0&&candidate.due==targetKey)"请留意截止时间"else "",
            if((candidate.reminder()?:Long.MAX_VALUE)<=clock.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())"提醒时间已过"else "").joinInfo()
        DayTransfer(t,candidate,note)
    }
    return Closing(date,target,completed,rows,spent.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
}
internal fun Book.applyClosing(preview:Closing,original:Book,chosen:Collection<String>,keep:Boolean,
    at:LocalDateTime=LocalDateTime.now()):Book{
    val stale="安排刚有变化，请再核对一次"
    need(tasks==original.tasks&&goals==original.goals&&config.pauseGap==original.config.pauseGap,stale)
    val updated=closeDay(preview.day,preview.target,chosen,keep,at)
    need(updated.moves==preview.moves,stale)
    val changes=updated.moves.associate{it.from.id to requireNotNull(it.to)}
    need(changes.size in 1..32&&changes.keys==chosen.toSet(),"请先处理有提示的事项")
    val stamp=now()
    return copy(tasks=tasks.map{t->changes[t.id]?.copy(modified=stamp)?:t})
}
internal fun Book.undoClosing(original:Book,applied:Book,ids:Set<String>):Book{
    val changed="有事项已再次调整，请单独改期"
    val before=original.tasks.filter{it.id in ids}.associateBy{it.id}
    need(before.size==ids.size&&ids.all{task(it)==applied.task(it)}&&activeFocus()?.target !in ids,changed)
    need(tasks==applied.tasks,changed)
    return copy(tasks=tasks.map{t->before[t.id]?:t})
}

