package cn.rixu.daily

import java.io.InputStream
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.roundToInt

const val reportURL="https://www.news.cn/politics/2022-10/25/c_1129079429.htm"
const val constURL="https://www.fmprc.gov.cn/ziliao_674904/zt_674979/dnzt_674981/qtzt/twwt/stflgf/202206/t20220606_10698959.html"
const val syllabusURL="https://www.forestry.gov.cn/c/www/gsgg/645383.jhtml"
const val noticeURL="https://www.forestry.gov.cn/c/www/gsgg/645380.jhtml"
val choiceLetters=listOf("A","B","C","D")
data class QuizItem(val id:String,val section:String,val topic:String,val prompt:String,val answers:List<String>,val key:Int,
                    val explanation:String,val trap:String,val cite:String,val visual:String="",val extra:String="")
data class Writing(val id:String,val title:String,val type:String,val mins:Int,val limit:Int,val prompt:String,
                   val reading:List<String>,val criteria:List<String>,val sample:String)
fun String.written()=codePoints().filter{!Character.isWhitespace(it)}.count().toInt()
class CivilCourse(questions:InputStream,essays:InputStream){
    val all=buildList{
        var section=""
        questions.bufferedReader().useLines{lines->
            lines.filter{it.isNotBlank()}.forEach{line->
                if(line.startsWith("#"))section=line.drop(1).trim()else{
                    val p=line.split('|')
                    require(p.size in 9..10&&p[6] in choiceLetters&&section.isNotBlank())
                    add(QuizItem("q"+(size+1),section,p[0],p[1],p.subList(2,6).toList(),choiceLetters.indexOf(p[6]),p[7],p[8],p.getOrNull(9).orEmpty()))
                }
            }
        }
    }
    val sections=all.groupBy{it.section}
    val topics=essays.bufferedReader().use{it.readText()}.replace("\r\n","\n").trim().split("\n---\n").mapIndexed{i,chunk->
        val lines=chunk.trim().lines()
        val p=lines.first().split('|')
        fun get(what:String)=lines.filter{it.startsWith(what+" ")}.map{it.drop(2).replace("\\n","\n")}
        Writing("e"+(i+1),p[0],p[1],p[2].toInt(),p[3].toInt(),get("题").single(),get("材"),get("点"),get("例").single())
    }
    val byQuestion=all.associateBy{it.id}
    fun topic(id:String)=topics.find{it.id==id}
}
@Serializable data class Drill(override val id:String=uid(),val title:String,val ids:List<String>,val limit:Int=90,
    val step:Int=0,val seconds:Int=0,val picked:Int=-1,val answered:Boolean=false):HasId{
    fun current()=ids.getOrNull(step)
    fun done()=step>=ids.size
    fun next()=copy(step=step+1,seconds=0,picked=-1,answered=false)
}
fun Book.beginDrill(title:String,ids:List<String>,limit:Int)=copy(drills=listOf(Drill(title=title,ids=ids,limit=limit)))
fun Book.mark(drill:Drill,q:QuizItem,answer:Int,spent:Int,stamp:Long=now()):Book{
    val state=drills.firstOrNull()?:return this
    if(state.id!=drill.id||state.step!=drill.step||state.answered||q.id!=state.current()||answer !in -1..3)return this
    val day=stamp.local().toLocalDate()
    val pass=answer==q.key
    val attempt=Attempt(question=q.id,mark=answer,correct=pass,seconds=spent.coerceIn(0,86400),time=stamp,drill=drill.id)
    val oldError=errors.firstOrNull{it.question==q.id}
    val revised=when{
        !pass->{
            val old=oldError?:Mistake(question=q.id,title=q.topic,category=q.section)
            errors.put(old.copy(mastered=false,due=day.plusDays(1).toString(),modified=stamp,
                reason=old.reason.ifBlank{if(answer<0)"超时未答" else q.trap},solution=old.solution.ifBlank{q.explanation}))
        }
        oldError!=null&&!oldError.mastered->errors.put(oldError.copy(due=day.plusDays(3).toString(),modified=stamp))
        else->errors
    }
    val next=state.copy(answered=true,seconds=attempt.seconds,picked=answer)
    return copy(attempts=attempts+attempt,errors=revised,drills=listOf(next)).logged("行测",q.id,q.section+" · "+q.topic,
        (attempt.seconds+59)/60,day.toString())
}
fun List<Attempt>.scoreText():String{
    if(isEmpty())return "尚未作答"
    val n=count{it.correct}
    return "$n / $size 正确  ·  "+(100.0*n/size).roundToInt()+"%  ·  平均 "+map{it.seconds}.average().roundToInt()+" 秒"
}
fun EssayDraft.handIn(stamp:Long=now())=copy(first=first.ifBlank{body},submitted=true,modified=stamp)
fun EssayDraft.revise(clear:Boolean=false)=copy(body=if(clear)""else body,submitted=false,points=emptySet(),seconds=0,modified=now())
fun Book.writeEssay(w:Writing,draft:EssayDraft,finish:Boolean=false):Book{
    val result=copy(essays=essays.put(draft))
    return if(finish)result.logged("申论",w.id,w.title,(draft.seconds+59)/60)else result
}
