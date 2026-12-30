package cn.rixu.daily

import kotlinx.serialization.Serializable
import kotlin.random.Random
import java.time.LocalDate

@Serializable data class TrialPaper(
    override val id:String=uid(),val title:String,val items:List<String>,val limit:Int,
    val cursor:Int=0,val answers:List<Int> = List(items.size){-1},val spent:List<Int> = List(items.size){0},
    val flags:Set<Int> = emptySet(),val created:Long=now(),val submitted:Long=0L,val solved:Int=0
):HasId{
    val seconds get()=spent.sum()
    val finished get()=submitted>0
    val left get()=(limit-seconds).coerceAtLeast(0)
    val entries get()=answers.count{it>=0}
    fun usable()=items.size in 1..200&&items.distinct().size==items.size&&items.all{it.isNotBlank()&&it.length<=100}&&
        title.length in 1..180&&cursor in items.indices&&limit in 60..86400&&
        answers.size==items.size&&answers.all{it in -1..3}&&spent.size==items.size&&spent.all{it in 0..86400}&&
        seconds<=limit&&flags.all{it in items.indices}&&submitted>=0&&solved in 0..entries
    fun tick(sec:Int):TrialPaper{
        if(finished||sec<=0||left==0)return this
        return copy(spent=spent.toMutableList().apply{this[cursor]+=minOf(left,sec)})
    }
    fun pick(n:Int):TrialPaper{
        if(finished||left==0||n !in -1..3)return this
        return copy(answers=answers.toMutableList().apply{this[cursor]=n})
    }
    fun flag()=if(finished)this else copy(flags=if(cursor in flags)flags-cursor else flags+cursor)
}
internal fun Book.savePaper(run:TrialPaper):Book{
    val saved=trials.byId(run.id)?:return this
    if(saved.items!=run.items||saved.finished||run.finished||saved.seconds>run.seconds)return this
    return copy(trials=trials.put(run))
}
internal fun Book.grade(run:TrialPaper,questions:List<QuizItem>,stamp:Long=now()):Book{
    val saved=trials.byId(run.id)?:return this
    if(saved.finished||run.finished)return this
    need(run.usable()&&saved.items==run.items&&questions.map{it.id}==run.items&&saved.limit==run.limit,"试卷已变更，未交卷")
    val day=stamp.local().toLocalDate()
    val marks=questions.mapIndexed{i,q->
        val pick=run.answers[i]
        Attempt(question=q.id,mark=pick,correct=pick==q.key,seconds=run.spent[i],time=stamp,drill=run.id)
    }
    val wrongById=errors.associateBy{it.question}
    val edits=linkedMapOf<String,Mistake>()
    questions.forEachIndexed{i,q->
        val m=wrongById[q.id]
        val result=marks[i]
        if(!result.correct){
            val old=m?:Mistake(question=q.id,title=q.topic,category=q.section)
            edits[old.id]=old.copy(due=day.plusDays(1).toString(),mastered=false,modified=stamp,
                reason=old.reason.ifBlank{if(result.mark<0)"整卷未答"else q.trap},solution=old.solution.ifBlank{q.explanation.officeCut(750)})
        }else if(m!=null&&!m.mastered)edits[m.id]=m.copy(due=day.plusDays(3).toString(),modified=stamp)
    }
    val all=errors.map{edits.remove(it.id)?:it}+edits.values
    val finished=run.copy(solved=marks.count{it.correct},submitted=stamp)
    return copy(trials=trials.put(finished),attempts=attempts+marks,errors=all)
        .logged("行测",run.id,run.title,(run.seconds+59)/60,day.toString())
}

internal data class DrillGroup(val label:String,val ids:List<String>)
/** Independent random order per chapter, sampled without replacement.
 * Draw all five rows of a shared table together. Never build a list of the
 * library's individual question objects just to start a session. */
internal class QuestionPicker(val shelf:StudyShelf,book:Book,val random:Random=Random.Default){
    private val known=book.attempts.mapTo(hashSetOf()){it.question}
    private fun collect(group:Chapter,draw:Int,seen:Boolean?,out:MutableSet<String>){
        val chunk=group.together
        val avoid=if(group.unit=="reading")out.mapNotNullTo(hashSetOf()){
            key->if(shelf.index.chapter(key)?.unit=="reading")key.substringAfter('.').toIntOrNull()else null
        }else emptySet()
        val order=IntArray(group.count/chunk){it}
        var left=order.size
        while(left>0&&out.size<draw){
            val i=random.nextInt(left)
            val first=order[i]*chunk
            order[i]=order[--left]
            if(first in avoid)continue
            val unit=(first until first+chunk).map{group.id(it)}
            if(unit.any{it in out})continue
            if(seen!=null&&unit.any{it in known}!=seen)continue
            for(id in unit)if(out.size<draw)out.add(id)
        }
    }
    fun fromChapter(g:Chapter,want:Int,fresh:Boolean,at:Int?=null):List<String>{
        if(at!=null&&at in 0 until g.count)return (at until minOf(g.count,at+want)).map{g.id(it)}
        val result=linkedSetOf<String>()
        collect(g,want,false,result)
        if(result.size<want&&!fresh)collect(g,want,true,result)
        return result.toList()
    }
    fun area(area:String,want:Int,fresh:Boolean=false):List<String>{
        val out=linkedSetOf<String>()
        val classic=shelf.base.sections[area].orEmpty().map{it.id}
        val groups=shelf.exercises.filter{it.area==area}
        for(seen in if(fresh)listOf(false)else listOf(false,true)){
            val pick=groups.shuffled(random)
            var active=pick
            val core=classic.shuffled(random).filter{(it in known)==seen}.iterator()
            while(out.size<want){
                val keep=mutableListOf<Chapter>()
                val before=out.size
                for(g in active){
                    if(out.size>=want)break
                    val count=out.size
                    collect(g,minOf(out.size+g.together,want),seen,out)
                    if(out.size>count)keep+=g
                }
                if(out.size<want&&core.hasNext()&&(area!=areas[5]||groups.isEmpty()||keep.isEmpty()))out.add(core.next())
                if(out.size==before)break
                active=keep
            }
            if(out.size>=want)break
        }
        return out.toList()
    }
    fun mixed(n:Int,fresh:Boolean=false):List<String>{
        val goal=IntArray(areas.size){n/areas.size}
        for(i in areas.indices.shuffled(random).take(n%areas.size))goal[i]++
        val out=linkedSetOf<String>()
        areas.forEachIndexed{i,section->if(goal[i]>0)out+=area(section,goal[i],fresh)}
        if(out.size<n)for(section in areas.shuffled(random)){
            out.addAll(area(section,n-out.size+out.count{shelf.section(it)==section},fresh))
            if(out.size>=n)break
        }
        return out.toList().shuffled(random).take(n)
    }
    fun paper(size:Int):List<String>{
        val quota=when(size){
            30->listOf(4,3,7,3,8,5)
            60->listOf(8,6,15,6,15,10)
            120->listOf(15,10,30,12,33,20)
            135->listOf(20,10,32,13,40,20)
            else->throw UserIssue("请选择 30、60、120 或 135 题")
        }
        val result=areas.mapIndexed{i,section->area(section,quota[i]).toMutableList()}.toMutableList()
        var missing=size-result.sumOf{it.size}
        for(i in listOf(4,3,2,0,1,5)){
            if(missing<=0)break
            val larger=area(areas[i],result[i].size+missing)
            missing-=larger.size-result[i].size
            result[i]=larger.toMutableList()
        }
        val ordered=result.flatten()
        need(ordered.size==size&&ordered.distinct().size==size,"本次题目不足，请缩短试卷")
        return ordered
    }
}
