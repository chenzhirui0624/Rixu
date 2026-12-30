package cn.rixu.daily

import android.content.res.AssetManager
import kotlinx.serialization.*
import kotlinx.serialization.json.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.LinkedHashMap
import java.util.zip.Inflater
import kotlin.random.Random
import java.util.Locale

internal const val EXERCISE=0
internal const val WRITING=1
internal const val SENTENCE=2
internal const val PERSONAL_CHUNK=20
internal const val PERSONAL_BYTES=1600000
internal val areas=listOf("政治理论","常识判断","言语理解与表达","数量关系","判断推理","资料分析")
internal fun Int.digits()=String.format(Locale.ROOT,"%,d",this)

@Serializable internal data class Chapter(val key:String,val kind:Int,val area:String,val label:String,val style:String,
    val start:Int,val count:Int,val forms:Int,val blurb:String="",val unit:String="",val order:Int=0,val level:Int=0){
    fun id(index:Int):String{
        require(index in 0 until count)
        return "$key.$index"
    }
    val together get()=if(kind==EXERCISE&&unit=="5")5 else 1
}

/** Only touch the directory and four-byte page offsets at open time. Cold
 * chapter blocks stay mapped directly out of the signed APK, not on the heap. */
internal class StudyIndex(data:ByteBuffer){
    private val bytes=data.slice().asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
    val size:Int
    private val block:Int
    private val keys:IntArray
    private val start:Int
    val groups:List<Chapter>
    val map:Map<String,Chapter>
    private val cache=LinkedHashMap<Int,List<List<String>>>(6,0.75f,true)
    init{
        require(bytes.remaining() in 36..60000000&&bytes.int==0x31535852)
        val length=bytes.int
        size=bytes.int;block=bytes.int
        val count=bytes.int
        require(size in 1..500000&&block in 1..50&&count==(size+block-1)/block+1&&length in 2..500000)
        require(bytes.remaining()>length+4*count)
        val header=ByteArray(length);bytes.get(header)
        groups=codec.decodeFromString(header.toString(Charsets.UTF_8))
        map=groups.associateBy{it.key}
        require(groups.isNotEmpty()&&map.size==groups.size)
        var expected=0
        for(g in groups){
            require(g.kind in 0..2&&g.key.matches(Regex("[a-zA-Z0-9]{1,16}"))&&g.start==expected&&g.count in 1..20000)
            require(g.count%g.together==0&&g.label.isNotBlank()&&g.area.isNotBlank())
            expected+=g.count
        }
        require(expected==size)
        keys=IntArray(count){bytes.int}
        start=bytes.position()
        require(keys.first()==0&&keys.last()==bytes.remaining())
        for(i in 1 until count)require(keys[i]>keys[i-1]&&keys[i]-keys[i-1]<=1700000)
    }
    fun chapter(id:String):Chapter?{
        val g=map[id.substringBefore('.')]?:return null
        val i=id.substringAfter('.',"").toIntOrNull()?:return null
        return if(i in 0 until g.count&&g.id(i)==id)g else null
    }
    fun row(id:String):List<String>?{
        val g=chapter(id)?:return null
        return row(g.start+id.substringAfter('.').toInt())
    }
    fun row(index:Int):List<String>{
        require(index in 0 until size)
        return page(index/block)[index%block]
    }
    @Synchronized fun drop(){cache.clear()}
    private fun page(p:Int):List<List<String>>{
        synchronized(this){cache[p]?.let{return it}}
        val input=ByteArray(keys[p+1]-keys[p])
        bytes.duplicate().apply{position(start+keys[p]);get(input)}
        val stream=Inflater()
        val unpacked=try{
            stream.setInput(input)
            var b=ByteArray((input.size*4).coerceIn(8192,192000));var off=0
            while(!stream.finished()){
                if(off==b.size){
                    require(off<1800000)
                    b=b.copyOf((off*2).coerceAtMost(1800000))
                }
                val n=stream.inflate(b,off,b.size-off)
                require(n>0||stream.finished());off+=n
            }
            require(stream.remaining==0)
            String(b,0,off,Charsets.UTF_8)
        }finally{stream.end()}
        val rows=codec.decodeFromString<List<List<String>>>(unpacked)
        require(rows.size==minOf(block,size-p*block))
        synchronized(this){
            if(unpacked.length<=110000){
                cache[p]=rows
                while(cache.size>6)cache.remove(cache.keys.first())
            }
        }
        return rows
    }
    companion object{
        fun open(assets:AssetManager)=assets.openFd("study.rxs").use{fd->
            fd.createInputStream().use{stream->
                StudyIndex(stream.channel.map(FileChannel.MapMode.READ_ONLY,fd.startOffset,fd.length))
            }
        }
    }
}

@Serializable data class PersonalSheet(override val id:String,val title:String,val total:Int,val parts:List<MediaRef>,val kind:Int=0,
                                       val added:Long=now(),val section:String="",val origin:String="",val note:String=""):HasId{
    fun entry(i:Int)="$id.$i"
    fun usable()=id.matches(Regex("own[a-f0-9]{24}"))&&kind in 0..2&&title.length in 1..144&&
        total in 1..20000&&parts.size==(total+PERSONAL_CHUNK-1)/PERSONAL_CHUNK&&
        parts.all{it.bytes in 1..PERSONAL_BYTES.toLong()}&&note.length<=2000&&origin.length<=540&&section.length<=64
}
@Serializable data class StudyPin(override val id:String,val title:String,val kind:Int=0,val time:Long=now()):HasId
@Serializable data class PhraseResult(override val id:String,val typed:String="",val correct:Boolean=false,val tried:Int=0,
    val level:Int=0,val due:String=dayNow(),val last:Long=now(),val heard:Boolean=false,val done:Boolean=false,val mistakes:Int=0,
    val graded:String="",val drafts:Map<Int,String> = emptyMap(),val selfChecked:Boolean=false):HasId{
    val latestMode:Int get()=drafts.keys.lastOrNull()?:0
    val draft:String get()=drafts[latestMode].orEmpty()
}
internal data class Phrase(val id:String,val area:String,val en:String,val zh:String,val note:String,val source:String="",val sound:String="")
@Serializable internal data class Visual(
    val type:String="",val shape:String="",val title:String="",val headers:List<String> = emptyList(),
    val rows:List<List<String>> = emptyList(),val column:Int=1,val tiles:List<String> = emptyList(),
    val cols:Int=3,val size:Int=3,val choice:String="",val legend:String=""
)
internal fun QuizItem.visuals():Visual?=if(visual.isEmpty())null else codec.decodeFromString<Visual>(visual)
internal fun Book.personal(id:String):PersonalSheet?{
    if(!id.startsWith("own"))return null
    val d=sheets.byId(id.substringBefore('.'))?:return null
    val n=id.substringAfter('.',"").toIntOrNull()?:return null
    return d.takeIf{n in 0 until d.total&&d.entry(n)==id}
}
internal fun Book.togglePin(pin:StudyPin)=copy(pins=if(pins.byId(pin.id)!=null)pins.dropId(pin.id)else pins+pin)

internal fun List<String>.asQuiz(id:String,section:String):QuizItem{
    require(size==12)
    val q=QuizItem(id,section,get(0),get(1),subList(2,6).toList(),get(6).toInt(),get(7),get(8),get(9),get(10),get(11))
    require(q.key in 0..3&&q.prompt.isNotBlank()&&q.answers.distinct().size==4&&q.answers.none{it.isBlank()})
    return q
}
internal fun List<String>.asWriting(id:String)=Writing(id,get(0),get(1),get(2).toInt(),get(3).toInt(),get(4),
    codec.decodeFromString<List<String>>(get(5)),codec.decodeFromString<List<String>>(get(6)),get(7))
internal fun List<String>.asPhrase(id:String,area:String)=Phrase(id,area,get(0),get(1),getOrNull(2).orEmpty(),getOrNull(3).orEmpty(),getOrNull(4).orEmpty())

internal class StudyShelf(val base:CivilCourse,val index:StudyIndex,val files:Filespace?=null,val sentences:(()->java.io.InputStream)?=null){
    val exercises=index.groups.filter{it.kind==EXERCISE}
    val essays=index.groups.filter{it.kind==WRITING}
    val english=index.groups.filter{it.kind==SENTENCE}
    val qCount=base.all.size+exercises.sumOf{it.count}
    val wCount=base.topics.size+essays.sumOf{it.count}
    val eCount=english.sumOf{it.count}
    private val personal=LinkedHashMap<String,List<List<String>>>(3,0.75f,true)
    fun section(id:String)=base.byQuestion[id]?.section?:index.chapter(id)?.area
    fun valid(id:String,b:Book,kind:Int=EXERCISE)=index.chapter(id)?.kind==kind||
        (kind==EXERCISE&&id in base.byQuestion)||(kind==WRITING&&base.topic(id)!=null)||b.personal(id)?.kind==kind
    fun shortTitle(id:String,b:Book)=base.byQuestion[id]?.topic?:index.chapter(id)?.label?:b.personal(id)?.title?:"无法定位原题"
    fun quiz(id:String,b:Book):QuizItem?{
        base.byQuestion[id]?.let{return it}
        val g=index.chapter(id)
        if(g?.kind==EXERCISE)return index.row(id)?.asQuiz(id,g.area)
        val part=privateRow(id,b,EXERCISE)?:return null
        require(part[10].isBlank())
        return part.take(12).asQuiz(id,part[12])
    }
    fun writing(id:String,b:Book):Writing?{
        base.topic(id)?.let{return it}
        return (if(index.chapter(id)?.kind==WRITING)index.row(id)else privateRow(id,b,WRITING))?.asWriting(id)
    }
    fun phrase(id:String,b:Book):Phrase?{
        val g=index.chapter(id)
        if(g?.kind==SENTENCE)return index.row(id)?.asPhrase(id,g.area)
        val part=privateRow(id,b,SENTENCE)?:return null
        return part.take(3).asPhrase(id,part[3])
    }
    fun release(){synchronized(personal){personal.clear()};index.drop()}
    private fun privateRow(id:String,b:Book,kind:Int):List<String>?{
        val d=b.personal(id)?.takeIf{it.kind==kind}?:return null
        val pos=id.substringAfter('.').toInt()
        val p=d.parts[pos/PERSONAL_CHUNK]
        val hit=synchronized(personal){personal[p.sha]}
        if(hit!=null)return hit[pos%PERSONAL_CHUNK]
        val raw=checkNotNull(files).read(p).use{it.limited(PERSONAL_BYTES)}
        require(raw.size.toLong()==p.bytes&&raw.sha()==p.sha)
        val set=codec.decodeFromString<List<List<String>>>(raw.toString(Charsets.UTF_8))
        require(personalBlockValid(kind,set,minOf(PERSONAL_CHUNK,d.total-pos/PERSONAL_CHUNK*PERSONAL_CHUNK)))
        if(raw.size<220000)synchronized(personal){
            personal[p.sha]=set
            while(personal.size>3)personal.remove(personal.keys.first())
        }
        return set[pos%PERSONAL_CHUNK]
    }
}
