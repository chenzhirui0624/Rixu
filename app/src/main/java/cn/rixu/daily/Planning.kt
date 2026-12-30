package cn.rixu.daily
import java.time.*

fun Task.whenText()=listOf(day.ifBlank{"待安排"},minute.hm(),duration.let{durationText(it)}).joinInfo()
fun Task.repeats()=when(repeat){
    ""->"不重复";"D"->"每天";"M"->"每月 "+day.asDay().dayOfMonth+" 日";"12345"->"周一至周五"
    else->"每周"+repeat.mapNotNull{d->"一二三四五六日".getOrNull(d.digitToInt()-1)}.joinToString("、")
}
fun Book.others(t:Task)=if(t.day=="")emptyList() else dayTasks(t.day.asDay()).filter{!it.done&&it.id!=t.id&&it.minute>=0&&it.id.substringBefore("@")!=t.id}
fun Collection<Task>.clashes(t:Task)=filter{it.id!=t.id&&t.minute>=0&&it.minute>=0&&it.minute<t.minute+t.duration&&it.minute+it.duration>t.minute}
fun Collection<Task>.firstFree(start:Int,duration:Int,end:Int=1440):Int?{
    var pos=start
    for(slot in sortedBy{it.minute}){
        if(slot.done||slot.minute<0)continue
        if(pos+duration<=slot.minute)break
        pos=maxOf(pos,slot.minute+slot.duration)
    }
    return pos.takeIf{pos+duration<=end}
}
fun Book.freeTime(t:Task,from:Int):Pair<String,Int>?{
    val d=t.day.ifEmpty{dayNow()}.asDay()
    for(i in 0L..14){
        val day=d.plusDays(i).toString()
        val start=if(i==0L)from.coerceAtLeast(0) else 540
        val m=others(t.copy(day=day)).firstFree(start,t.duration)
        if(m!=null)return day to m
    }
    return null
}
fun Collection<Task>.occupied():Int{
    var sum=0;var cursor=0
    for(t in filter{it.minute>=0}.sortedBy{it.minute}){
        val left=maxOf(t.minute,cursor);val end=minOf(1440,t.minute+t.duration)
        sum+=maxOf(0,end-left);cursor=maxOf(cursor,end)
    }
    return sum
}
fun Book.updateGoal(g:Goal)=copy(goals=goals.put(g.copy(modified=now())))
fun Book.goalProgress(g:String):Pair<Int,Int>{
    val all=tasks.filter{it.project==g&&it.repeat.isBlank()}
    return all.count{it.done} to all.size
}
fun Book.unplanned()=tasks.filter{it.day==""&&!it.done}.sortedWith(taskOrder())
fun Book.dayMatch(d:LocalDate,project:String,level:Int)=dayTasks(d,project!="").filter{(project==""||it.project==project)&&(level<0||it.priority==level)}
fun Book.carry(on:LocalDate)=tasks.filter{it.repeat==""&&!it.done&&it.day!=""&&it.day<on.toString()&&goals.byId(it.project)?.paused!=true}

