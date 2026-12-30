package cn.rixu.daily

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

fun uid()=UUID.randomUUID().toString()
fun now()=System.currentTimeMillis()
fun Long.local():LocalDateTime = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime()
fun dayNow()=LocalDate.now().toString()
fun String.asDay(): LocalDate=LocalDate.parse(this)
fun LocalDate.cn()=format(DateTimeFormatter.ofPattern("M月d日"))
fun LocalDate.weekName()="星期"+"一二三四五六日"[dayOfWeek.value-1]
fun Int.hm()=if(this<0) "" else "%02d:%02d".format(java.util.Locale.ROOT,this/60,this%60)
fun String.whenAt(minute:Int)=asDay().atStartOfDay().plusMinutes(minute.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun Long.stamp()=local().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
const val DAY=86400000L
val codec=Json { encodeDefaults=true; ignoreUnknownKeys=false; allowSpecialFloatingPointValues=false }
interface HasId {val id:String}
fun <T:HasId> List<T>.put(x:T)=if(none{it.id==x.id})this+x else map{if(it.id==x.id)x else it}
fun <T:HasId> List<T>.dropId(id:String)=filterNot{it.id==id}
fun <T:HasId> List<T>.byId(id:String)=firstOrNull{it.id==id}
fun <T:HasId> List<T>.edit(id:String,block:(T)->T)=map{if(it.id==id)block(it) else it}

@Serializable data class Task(
    override val id:String=uid(),
    val title:String="",val day:String="",val minute:Int=-1,val duration:Int=25,
    val due:String="",val dueMin:Int=1080,val alert:Int=-1,
    val priority:Int=0, val notes:String="", val project:String="",
    val repeat:String="",val until:String="",val skips:Set<String> = emptySet(),
    val done:Boolean=false, val finished:Long=0, val pin:Boolean=false, val postponed:Int=0,
    val source:String="",val origin:String="", val created:Long=now(), val modified:Long=now(),
    val reviewTarget:ReviewTarget?=null,
    val steps:List<DayStep> = emptyList(), val motif:String="", val tint:Int=-1
): HasId {
    fun deadline()=if(due.isBlank()) Long.MAX_VALUE else due.whenAt(dueMin)
    fun happens(d:LocalDate):Boolean {
        val key=d.toString()
        if(day==""||day>key||(until!="" && until<key)||key in skips)return false
        return when(repeat){
            ""->day==key
            "D"->true
            "M"->d.dayOfMonth==day.asDay().dayOfMonth.coerceAtMost(d.lengthOfMonth())
            else->repeat.contains(d.dayOfWeek.value.toString())
        }
    }
    fun forDate(d:LocalDate)=if(repeat=="")this else copy(id="$id@$d", day=d.toString(), repeat="",until="",skips=emptySet(),
        due=if(due=="")"" else due.asDay().plusDays(ChronoUnit.DAYS.between(day.asDay(),d)).toString())
    fun reminder():Long? = when{
        done||alert<0->null
        minute>=0 && day!=""->day.whenAt(minute)-alert*60000L
        due!=""->deadline()-alert*60000L
        day!=""->day.whenAt(540)-alert*60000L
        else->null
    }
}

@Serializable data class Goal(override val id:String=uid(),val title:String="",val target:String="",val detail:String="",val period:String="项目",
    val paused:Boolean=false,val achieved:Boolean=false,val countdown:Int=0,val modified:Long=now()):HasId
@Serializable data class MediaRef(val sha:String,val name:String,val type:String,val bytes:Long)
@Serializable data class Entry(override val id:String=uid(),val day:String=dayNow(),val text:String="",val mood:String="",val tags:String="",val project:String="",
    val files:List<MediaRef> = emptyList(),val deleted:Long=0,val draft:Boolean=true,val modified:Long=now()):HasId
@Serializable data class Note(override val id:String=uid(),val title:String="",val body:String="",val kind:String="速记",val modified:Long=now()):HasId
@Serializable data class Focus(override val id:String=uid(),val target:String="",val name:String="",val total:Int=1500,
    val left:Int=1500,val until:Long=0L,val completed:Long=0L,val started:Long=now(),val stepKey:String=""):HasId {
    fun remaining(at:Long=now())=if(until==0L) left else ((until-at).coerceIn(0L,total.toLong().coerceAtLeast(0L)*1000L)+999L).div(1000L).toInt()
    fun spent(at:Long=now())=total-remaining(at)
}
@Serializable data class Practice(override val id:String, val heard:Set<Int> = emptySet(),val line:Int=0,val step:Int=0,
    val answers:Map<Int,String> = emptyMap(),val checked:Set<Int> = emptySet(),val mistakes:Set<Int> = emptySet(),
    val rewrite:String="",val finished:Boolean=false,val changed:Long=now(),val selfRated:String=""):HasId
@Serializable data class Word(override val id:String=uid(),val text:String="",val cn:String="",val context:String="",val lesson:Int=0,
    val line:Int=-1,val group:String="单词",val due:String=dayNow(),val level:Int=0,val modified:Long=now()):HasId
@Serializable data class StudyLog(override val id:String=uid(),val kind:String,val item:String,val label:String,val day:String=dayNow(),val minutes:Int=0):HasId
@Serializable data class Attempt(override val id:String=uid(),val question:String,val mark:Int,val correct:Boolean,val seconds:Int,val time:Long=now(),val drill:String=""):HasId
@Serializable data class Mistake(override val id:String=uid(),val question:String="",val title:String="",val category:String="自录",val detail:String="",
    val reason:String="",val solution:String="",val due:String=dayNow(),val mastered:Boolean=false,val modified:Long=now()):HasId
@Serializable data class EssayDraft(override val id:String,val body:String="",val first:String="",val submitted:Boolean=false,
    val points:Set<Int> = emptySet(),val seconds:Int=0,val modified:Long=now(),val memo:String="",val marked:Set<Int> = emptySet()):HasId
@Serializable data class Resource(override val id:String=uid(),val title:String="",val link:String="",val file:MediaRef?=null,
    val category:String="",val area:String="",val year:String="",val notes:String="",val page:Int=1,val annotations:Map<Int,String> = emptyMap(),val reviewPage:Int=0,val review:String="",val read:Boolean=false,val modified:Long=now()):HasId
@Serializable data class Crop(val kind:String="",val planted:Long=0L,val water:Long=0L)
@Serializable data class Chat(override val id:String=uid(),val role:String,val text:String,val time:Long=now(),val mode:String="local"):HasId
@Serializable data class Pet(
    val name:String="栗子",val scene:Int=0,val x:Float=0f,val z:Float=3f,val yaw:Float=0f,
    val love:Int=0,val food:Int=78,val energy:Int=85,val touched:Long=now(), val lastPet:Long=0,
    val coins:Int=15, val bag:Map<String,Int> = mapOf("小鱼干" to 3,"萝卜种子" to 4,"番茄种子" to 2,"月芽种子" to 1),
    val plots:List<Crop> = List(6){Crop()},val active:Set<String> = emptySet(),val unlocked:Set<String> = emptySet(),
    val picked:Map<String,Long> = emptyMap(),val records:Map<String,Int> = emptyMap(),val visited:Set<Int> = setOf(0),
    val lastRest:Long=0,val coat:String="",val weather:Int=0,val giftDay:String="",val snooze:Boolean=false,
    val town:Town=Town()
)
@Serializable data class Preferences(
    val display:Int=0,val cat:Boolean=true,val engDays:String="1234567",val examDays:String="24",val engMins:Int=10,val examMins:Int=20,
    val quietStart:Int=1380,val quietEnd:Int=420, val engTime:Int=-1,val examTime:Int=-1,val diaryTime:Int=-1,
    val exam:String="国考",val examDate:String="",val accent:Int=0,val energyMode:Int=0,val haptic:Boolean=true,
    val playSpeed:Float=1f,val pauseMs:Int=900,val strict:Boolean=false,val diaryLock:Boolean=false,
    val shownIntro:Boolean=false,val startWeek:Int=1,val mealGoal:Int=0,val showMeals:Boolean=true,val studyTopic:String="",val focusDefault:Int=25,val widgetTitles:Boolean=true,val showStats:Boolean=true,val essayDays:String="",val studyPause:String="",val examPause:String="",val systemFont:Boolean=false,
    val gameSounds:Boolean=false,val calmPlay:Boolean=true,val showQuest:Boolean=true,val lightMode:Int=0,val reducedFX:Boolean=false,
    val timeline:Boolean=true, val pauseGap:Int=5
)
@Serializable data class Book(
    val config:Preferences=Preferences(),
    val tasks:List<Task> = emptyList(),val goals:List<Goal> = emptyList(),val diary:List<Entry> = emptyList(),
    val notes:List<Note> = emptyList(),val focus:List<Focus> = emptyList(),val practice:List<Practice> = emptyList(),
    val words:List<Word> = emptyList(),val logs:List<StudyLog> = emptyList(),val attempts:List<Attempt> = emptyList(),
    val drills:List<Drill> = emptyList(),val errors:List<Mistake> = emptyList(),val essays:List<EssayDraft> = emptyList(),val resources:List<Resource> = emptyList(),
    val meals:List<Meal> = emptyList(),val recipes:List<Recipe> = emptyList(),val weigh:List<Weigh> = emptyList(),
    val trials:List<TrialPaper> = emptyList(),val pins:List<StudyPin> = emptyList(),val sheets:List<PersonalSheet> = emptyList(),
    val phraseHistory:List<PhraseResult> = emptyList(),val flows:List<WorkFlow> = emptyList(),
    val conversations:List<AssistantLog> = emptyList(),
    val pet:Pet=Pet(),val messages:List<Chat> = emptyList(), val packs:List<String> = emptyList()
) {
    fun media()=(diary.flatMap{it.files}+resources.mapNotNull{it.file}+meals.mapNotNull{it.photo}+pet.town.photos.map{it.image}+sheets.flatMap{it.parts}).distinctBy{it.sha}
    fun dayEntry(d:String)=diary.lastOrNull{it.day==d&&it.deleted==0L}
    fun dayTasks(d:LocalDate,paused:Boolean=false):List<Task> {
        val hidden=if(paused) emptySet() else goals.filter{it.paused}.map{it.id}.toSet()
        return tasks.filter{it.project !in hidden&&it.happens(d)}.map{it.forDate(d)}.sortedWith(taskOrder())
    }
    fun task(id:String):Task? {
        tasks.byId(id)?.let{return it}
        if(!id.contains("@"))return null
        val d=runCatching{id.substringAfterLast("@").asDay()}.getOrNull()?:return null
        return tasks.byId(id.substringBeforeLast("@"))?.takeIf{it.happens(d)}?.forDate(d)
    }
    fun putTask(next:Task?,key:String=next?.id?:"",future:Boolean=false):Book {
        val exact=tasks.byId(key)
        val ancestor=if(exact==null&&'@' in key)tasks.byId(key.substringBeforeLast("@")) else null
        val recurring=ancestor?.takeIf{it.repeat!=""}
        var list=tasks
        if(recurring!=null){
            val dk=key.substringAfterLast("@")
            list=if(future) {
                if(dk==recurring.day) list.dropId(recurring.id)
                else list.put(recurring.copy(until=dk.asDay().minusDays(1).toString(),modified=now()))
            } else list.put(recurring.copy(skips=recurring.skips+dk,modified=now()))
        } else if(next==null) list=list.dropId(key)
        if(next!=null){
            val adjusted=if(recurring!=null&&future)next.copy(id=uid(),skips=recurring.skips.filter{it>=next.day}.toSet(),
                until=next.until.takeIf{next.repeat.isNotBlank()&&it>=next.day}.orEmpty()) else next
            list=list.put(adjusted.copy(modified=now()))
        }
        val result=copy(tasks=list)
        val running=activeFocus()?.takeIf{it.target.isNotBlank()&&it.target==key}
        return if(running!=null&&(next==null||next.done))result.endStep(running.id,false)else result
    }
    fun logged(kind:String,key:String,title:String,minutes:Int=0,date:String=dayNow()):Book {
        val id="$kind-$date-$key"
        return copy(logs=logs.put(StudyLog(id,kind,key,title,date,minutes)))
    }
    fun activeFocus()=focus.lastOrNull{it.completed==0L}
    fun cleaned(at:Long):Book {
        val remove=diary.filter{it.deleted>0 && at-it.deleted>30L*DAY}
        if(remove.isEmpty())return this
        return copy(diary=diary-remove.toSet(),tasks=tasks.map{t->if(remove.any{t.source==it.id}) t.copy(source="") else t})
    }
}
fun taskOrder(at:Long=now())=compareBy<Task>{it.done}.thenByDescending{!it.done && it.deadline()<=at+3600000}
    .thenByDescending{it.pin}.thenBy{if(it.minute<0)1440 else it.minute}.thenByDescending{it.priority}.thenBy{it.created}

fun Book.pendingDue(on:String):List<Task> {
    val paused=goals.filter{it.paused}.map{it.id}.toSet()
    return tasks.filter{!it.done && it.repeat.isBlank() && it.day!=on && it.project !in paused && it.due!="" && it.due<=on}
        .sortedBy{it.deadline()}
}

fun Book.summary():String {
    val files=media()
    return "待办 "+tasks.size+" 条，目标 "+goals.size+" 个\n日记 "+diary.count{it.deleted==0L}+" 篇，回收站 "+diary.count{it.deleted!=0L}+" 篇\n"+
        "速记和模板 "+notes.size+" 条，专注 "+focus.size+" 次，助手流程 "+flows.size+" 套\n英语课 "+practice.size+" 节，词句 "+words.size+" 条\n"+
        "已保存的助手对话 "+conversations.size+" 段，学习收藏 "+pins.size+" 条\n"+
        "自备题库 "+sheets.size+" 份，句子记录 "+phraseHistory.size+" 条\n"+
        "答题 "+attempts.size+" 次，错题 "+errors.size+" 道，申论 "+essays.size+" 篇\n资料 "+resources.size+" 份，附件 "+files.size+" 个（"+sizeText(files.sumOf{it.bytes})+"）\n"+
        "餐食 "+meals.size+" 餐，常吃 "+recipes.size+" 份，体重 "+weigh.size+" 天\n"+
        "宠物「"+pet.name+"」和 "+messages.size+" 条聊天记录\n"+
        "家园 "+pet.town.level()+" 级，风灯故事 "+pet.town.story+" 节，"+pet.coins+" 铜币\n"+
        "花溪相册 "+pet.town.photos.size+" 张，同行手记 "+pet.town.walks.size+" 页，印章 "+pet.town.stamps.size+" 枚"
}
fun sizeText(n:Long)=when{n>=1048576L->"%.1f MB".format(n/1048576.0);n>=1024L->"%.1f KB".format(n/1024.0);else->"$n B"}
fun wordsOf(text:String)=Regex("[A-Za-z]+(?:['’][a-zA-Z]+)*|[0-9]+").findAll(text).map{it.value.replace('’','\'')}.toList()

data class WordEdit(val op:String,val text:String,val actual:String="")
fun wordDiff(target:String,answer:String,strict:Boolean=false):List<WordEdit> {
    fun tokens(s:String)=if(strict) Regex("[\\p{L}\\p{N}]+(?:['’][\\p{L}]+)*|[^\\s]").findAll(s).map{it.value}.toList() else wordsOf(s)
    val a=tokens(target).take(180);val b=tokens(answer).take(220)
    fun eq(x:String,y:String)=x.equals(y,ignoreCase=!strict)
    val cost=Array(a.size+1){i->IntArray(b.size+1){j->if(i==0)j else if(j==0)i else 0}}
    for(i in 1..a.size)for(j in 1..b.size)cost[i][j]=minOf(cost[i-1][j]+1,cost[i][j-1]+1,cost[i-1][j-1]+if(eq(a[i-1],b[j-1]))0 else 1)
    var i=a.size;var j=b.size;val parts=mutableListOf<WordEdit>()
    while(i+j>0){
        when {
            i>0&&j>0&&eq(a[i-1],b[j-1])-> {parts+=WordEdit("对",a[--i],b[--j])}
            i>0&&j>0&&cost[i][j]==cost[i-1][j-1]+1->{parts+=WordEdit("改",a[--i],b[--j])}
            i>0&&cost[i][j]==cost[i-1][j]+1->parts+=WordEdit("漏",a[--i])
            else->parts+=WordEdit("多",b[--j])
        }
    }
    return parts.reversed()
}
fun Word.rated(ok:Boolean,date:LocalDate=LocalDate.now()):Word {
    val n=if(!ok)0 else (level+1).coerceAtMost(5)
    return copy(level=n,due=date.plusDays(listOf(0L,1,3,7,14,30)[n]).toString(),modified=now())
}

