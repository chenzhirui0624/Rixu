package cn.rixu.daily

import java.time.LocalDate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val CLIP_PAGE=10
internal data class ClipChapter(val id:String,val title:String,val theme:String,val goal:String,val total:Int,val scene:Boolean){
    fun key(offset:Int)=id+"."+offset
    fun range(offset:Int):IntRange{
        val start=(offset.coerceIn(0,total-1)/CLIP_PAGE)*CLIP_PAGE
        return start until minOf(start+CLIP_PAGE,total)
    }
}
internal fun StudyShelf.chapterInfo(k:String,b:Book):ClipChapter?{
    val short=k.substringBefore('.')
    val g=index.map[short]
    if(g?.kind==SENTENCE)return ClipChapter(g.key,g.label,g.area,g.blurb,g.count,g.unit=="scene")
    val d=b.sheets.byId(short)?.takeIf{it.kind==SENTENCE}?:return null
    return ClipChapter(d.id,d.title,"我的句库",d.note,d.total,false)
}
internal fun Phrase.at()=id.substringAfter('.').toInt()
internal fun PhraseResult.missed()=tried>0&&!correct
internal fun PhraseResult.dueOn(day:String)=done&&correct&&due<=day
internal fun PhraseResult.label()=when{
    draft.isNotBlank()->"草稿"
    missed()->"待订正"
    done->"已练"
    heard->"已听"
    else->""
}
internal fun PhraseResult.score(typed:String,right:Boolean,today:String,stamp:Long,mode:Int=1):PhraseResult{
    val win=correct&&done&&level>0
    val advanced=when{
        !right->0
        !win->1
        due>today->level
        else->minOf(level+1,8)
    }
    val next=if(win&&due>today&&right)due else
        LocalDate.parse(today).plusDays(longArrayOf(0,1,3,7,14,30,60,90,180)[advanced]).toString()
    return copy(typed=typed.officeCut(2000),correct=right,tried=tried+1,level=advanced,due=next,last=stamp,done=right,
        mistakes=mistakes+if(right)0 else 1,drafts=drafts-mode,graded=today,selfChecked=false)
}
internal fun Book.clipResult(id:String)=phraseHistory.byId(id)?:PhraseResult(id,last=0)
internal fun Book.heardClip(id:String):Book{
    val p=clipResult(id)
    val stamp=now()
    if(p.heard&&stamp-p.last in 0..20000)return this
    return copy(phraseHistory=phraseHistory.put(p.copy(heard=true,last=stamp)))
}
internal fun Book.saveDraft(id:String,answer:String,mode:Int=1):Book{
    val p=clipResult(id)
    val value=answer.officeCut(2000)
    require(mode in 1..3)
    if(p.drafts[mode].orEmpty()==value)return this
    val rest=p.drafts-mode
    val draft=if(value.isBlank())rest else rest+(mode to value)
    return copy(phraseHistory=if(!p.heard&&p.tried==0&&draft.isEmpty())phraseHistory.dropId(id)
        else phraseHistory.put(p.copy(drafts=draft,last=now())))
}
internal fun Book.gradeClip(clip:Phrase,title:String,typed:String,correct:Boolean,mode:Int=1):Book{
    val today=dayNow()
    val item=clipResult(clip.id).score(typed,correct,today,now(),mode)
    return copy(phraseHistory=phraseHistory.put(item)).logged("句子练习",clip.id.substringBefore('.')+"-"+clip.at()/CLIP_PAGE,title,0,today)
}
internal fun Book.acceptDifferent(p:Phrase,typed:String):Book{
    val last=clipResult(p.id)
    if(last.typed!=typed||!last.missed())return this
    // A learner can accept an equally valid translation without adding a second attempt.
    val adjusted=last.copy(correct=true,selfChecked=true,done=true,level=1,
        mistakes=(last.mistakes-1).coerceAtLeast(0),last=now(),due=LocalDate.now().plusDays(1).toString())
    return copy(phraseHistory=phraseHistory.put(adjusted))
}
internal fun Phrase.diff(input:String,strict:Boolean):List<WordEdit>{
    // For long custom entries never silently truncate a comparison.
    val parts=if(strict)Regex("[\\p{L}\\p{N}]+(?:['’][\\p{L}]+)*|[^\\s]")else Regex("[A-Za-z]+(?:['’][A-Za-z]+)*|[0-9]+")
    val over=parts.findAll(en).take(181).count()>180||parts.findAll(input).take(221).count()>220
    if(!over)return wordDiff(en,input,strict)
    val good=if(strict)en.trim()==input.trim()else wordsOf(en).map{it.lowercase()}==wordsOf(input).map{it.lowercase()}
    return listOf(WordEdit(if(good)"对"else "改",en,input.trim()))
}
internal fun StudyShelf.phraseList(keys:List<String>,b:Book):List<Phrase> = keys.map{checkNotNull(phrase(it,b))}
internal data class TermHit(val phrase:Phrase,val chapter:String)
internal data class TermResults(val hits:List<TermHit>,val more:Boolean,val skipped:Int)
/** Read at most one compressed page at a time. Cancel on the next input. */
internal suspend fun StudyShelf.findClips(b:Book,search:String,library:Int,offset:Int=0,limit:Int=36):TermResults{
    require(offset>=0&&limit in 1..100)
    val q=search.clean()
    if(q.isEmpty())return TermResults(emptyList(),false,0)
    var count=0
    var skips=0
    val found=ArrayList<TermHit>(limit)
    fun hits(s:String)=s.contains(q,ignoreCase=true)||('’' in s&&s.clean().contains(q))
    fun accept(hit:Phrase,title:String):Boolean{
        if(count++<offset)return false
        if(found.size==limit)return true
        found+=TermHit(hit,title)
        return false
    }
    if(library!=3){
        // Sequential stream. Load the full row with notes and attribution only
        // for matching IDs. No large String table is retained between searches.
        val raw=sentences?.invoke()?.let{java.util.zip.GZIPInputStream(it,32768).reader(Charsets.UTF_8).buffered(16384)}
        raw.use{reader->
            if(reader!=null)require(reader.readLine()?.toInt()==eCount)
            for(g in english){
                val selected=library==0||library==1&&g.unit=="scene"||library==2&&g.unit=="community"
                val whole=hits(g.label)||hits(g.area)
                if(!selected&&reader==null)continue
                for(i in 0 until g.count){
                    if(i%32==0)currentCoroutineContext().ensureActive()
                    val line=if(reader!=null)checkNotNull(reader.readLine())else null
                    if(!selected)continue
                    if(!whole&&line!=null&&!line.contains(q))continue
                    val row=checkNotNull(phrase(g.id(i),b))
                    if(!whole&&!hits(row.en)&&!hits(row.zh)&&!hits(row.note))continue
                    if(accept(row,g.label))return TermResults(found,true,0)
                }
            }
            if(reader!=null)require(reader.readLine()==null)
        }
    }
    if(library==0||library==3){
        for(sheet in b.sheets.filter{it.kind==SENTENCE}){
            val whole=hits(sheet.title)||hits(sheet.section)
            for(i in 0 until sheet.total){
                if(i%PERSONAL_CHUNK==0)currentCoroutineContext().ensureActive()
                val hit=try{phrase(sheet.entry(i),b)?:continue}catch(e:Exception){
                    if(e is kotlinx.coroutines.CancellationException)throw e
                    skips++;break
                }
                if(!whole&&!hits(hit.en)&&!hits(hit.zh)&&!hits(hit.note))continue
                if(accept(hit,sheet.title))return TermResults(found,true,skips)
            }
        }
    }
    return TermResults(found,false,skips)
}

