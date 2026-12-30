package cn.rixu.daily

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.media.*
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest
import java.util.*
import java.util.zip.GZIPInputStream

data class Lesson(val no:Int,val topic:String,val title:String,val roles:String,val lines:List<String>,val translations:List<String>,
    val phrase:String,val gloss:String,val prompt:String,val example:String) {
    val id get()=no.toString()
    fun file(i:Int)="audio/"+id.padStart(3,'0')+"_"+i+".m4a"
    fun text(i:Int)=lines.getOrElse(i){example}
    fun chinese(i:Int)=translations.getOrElse(i){prompt}
    fun who(i:Int)=if(i==3)"参考" else if(roles[i]=='1')"你" else if(no<=20)"面试官" else "同事"
}
data class WordInfo(val word:String,val phonetic:String,val cn:String,val forms:String,val sense:String="")
data class Usage(val lesson:Lesson,val line:Int)
class Course(private val c:Context){
    private fun lines(name:String)=c.assets.open(name).bufferedReader().use{it.readLines().filter(String::isNotBlank)}
    val lessons=lines("course.tsv").mapIndexed{i,s->
        val v=s.split('\t');require(v.size==13)
        Lesson(i+1,v[0],v[1],v[2],listOf(v[3],v[5],v[7]),listOf(v[4],v[6],v[8]),v[9],v[10],v[11],v[12])
    }
    val topics=lessons.map{it.topic}.distinct()
    val vocab=lines("spoken.txt")
    private val definitions=lines("senses.txt")
    private val lookup=vocab.withIndex().associate{it.value to it.index}
    val examples by lazy{
        val out=mutableMapOf<String,MutableList<Usage>>()
        for(l in lessons)for(i in 0..3)for(k in wordsOf(l.text(i)).distinct()){
            out.getOrPut(k.lowercase()){mutableListOf()}.add(Usage(l,i))
        }
        out
    }
    fun pronunciation(w:String)=lookup[w.clean()]?.let{"pron/$it.m4a"}
    fun sense(w:String)=lookup[w.clean()]?.let{definitions.getOrNull(it)}.orEmpty()
    fun lesson(id:String)=lessons.getOrElse((id.toIntOrNull()?:1)-1){lessons[0]}
    fun next(b:Book):Lesson{
        val group=lessons.filter{it.topic==b.config.studyTopic}.ifEmpty{lessons}
        return b.practice.filter{!it.finished&&group.any{l->l.id==it.id}}.maxByOrNull{it.changed}?.let{lesson(it.id)}
            ?:group.firstOrNull{b.practice.byId(it.id)?.finished!=true}?:group.first()
    }
}
fun String.clean()=trim().lowercase().replace('’','\'')
fun Book.progress(l:Lesson)=practice.byId(l.id)?:Practice(l.id,changed=0)
fun Book.practice(l:Lesson,f:(Practice)->Practice):Book {
    val prev=progress(l)
    val n=f(prev).copy(changed=now())
    val complete=n.checked.containsAll(listOf(0,1,2))&&n.rewrite.isNotBlank()&&n.selfRated.isNotBlank()
    var result=copy(practice=practice.put(n.copy(finished=prev.finished||complete)))
    if(complete&&!prev.finished)result=result.logged("英语",l.id,l.topic+" · "+l.title,config.engMins)
    else if(n.heard.isNotEmpty()&&logs.none{it.kind=="听过"&&it.item==l.id&&it.day==dayNow()})result=result.logged("听过",l.id,l.title)
    return result
}
fun Book.collect(item:Word):Book {
    val previous=words.firstOrNull{it.text.clean()==item.text.clean()&&it.group==item.group&&it.context==item.context}
    return if(previous!=null)this else copy(words=words+item)
}
const val PACK="ECDICT · 扩展词典 1"
class Lexicon(val c:Context){
    private val full=File(c.noBackupFilesDir,"extra-v1.db")
    private val small=File(c.noBackupFilesDir,"core-v1.db")
    private val coreHash="40e2bc7ef15810db407ad1699f69bb957dc26db796712fe46bf673efe26352a9"
    private val extraHash="83266fd53df2e139834e55d3c5432874cdd3419117a68e724bb7cae09925d3be"
    private var db:SQLiteDatabase?=null
    private val tmp get()=File(c.noBackupFilesDir,"lex.tmp")
    val extended get()=full.exists()
    val size get()=full.length()+small.length()
    private fun copy(input:java.io.InputStream,to:File,expected:String){
        try{
            val hash=MessageDigest.getInstance("SHA-256")
            tmp.outputStream().buffered().use{input.copyLimited(it,19000000,hash)}
            need(hash.digest().hex()==expected,"词库版本不匹配，请选择随应用提供的 Rixu-Dictionary-1.lex")
            need(tmp.renameTo(to),"保存词典失败，请检查手机存储空间")
        }finally{tmp.delete()}
    }
    private fun expand(input:java.io.InputStream){
        input.use{raw->GZIPInputStream(raw,32768).use{copy(it,full,extraHash)}}
        close();small.delete()
    }
    // The packaged copy and an imported copy go through the same bounded,
    // verified temporary file. Leave the active dictionary intact on failure.
    @Synchronized fun installBundled(){
        if(!extended)expand(c.assets.open("lex-extended-v1.rxlex",android.content.res.AssetManager.ACCESS_STREAMING))
    }
    @Synchronized fun install(uri:Uri){expand(c.input(uri))}
    @Synchronized fun uninstall(){
        close();need(!extended||full.delete(),"词库仍在使用，请稍后重试")
    }
    @Synchronized fun close(){db?.close();db=null}
    private fun open():SQLiteDatabase{
        db?.let{return it}
        val file=if(extended)full else small
        if(!file.isFile)c.assets.open("lex.db").use{copy(it,small,coreHash)}
        return SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).also{db=it}
    }
    @Synchronized fun find(input:String,courses:Course,only:Boolean=false):List<WordInfo>{
        val key=input.clean().take(90)
        if(key.isBlank())return emptyList()
        val db=open()
        val fields="select word,sound,cn,forms from lex where "
        val results=mutableListOf<WordInfo>()
        fun query(filter:String,vararg args:String){
            db.rawQuery(fields+filter,args).use{cur->
                while(cur.moveToNext()){
                    val word=cur.getString(0)
                    results+=WordInfo(word,cur.getString(1),cur.getString(2),cur.getString(3),courses.sense(word))
                }
            }
        }
        if(only)query("k=?",key)
        else if(key.any{it.code>=0x3400}){
            query("instr(cn,?)>0 order by rank,length(k) limit 55",key)
            courses.vocab.filter{courses.sense(it).contains(key)}.take(8).filter{w->results.none{it.word.clean()==w}}.forEach{w->query("k=?",w)}
            results.sortByDescending{it.sense.contains(key)}
        }else query("k>=? and k<? order by k=? desc,rank,length(k) limit 55",key,key+"\uffff",key)
        return results
    }
}
data class Track(val file:String="",val id:String="",val line:Int=-1,val tts:String="",
    val clipId:String="",val slice:VoiceSlice?=null,val extra:File?=null)
enum class Listen { SINGLE, ALL, REPEAT, CYCLE }
class AudioReader(val app:Application,val repo:Repo) {
    var current by mutableStateOf<Track?>(null);private set
    var paused by mutableStateOf(false);private set
    var problem by mutableStateOf("");private set
    var style by mutableStateOf(Listen.SINGLE);private set
    private val h=Handler(Looper.getMainLooper())
    private var player:MediaPlayer?=null
    private var reader:TextToSpeech?=null
    private var ttsOk=false
    private var sayToken=0L
    private var gen=0
    private var prepared=false
    private var next:Runnable?=null
    private var tracks=listOf<Track>()
    private var index=0
    private val attr=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val am=app.getSystemService(AudioManager::class.java)
    private val focus=AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attr)
        .setOnAudioFocusChangeListener({change->if(change<0)stop()},h).build()
    private val config get()=repo.books.value?.config?:Preferences()
    private fun release(){player?.let{runCatching{it.release()}};player=null;prepared=false}
    fun stop(){
        gen++;sayToken++;next?.let(h::removeCallbacks);next=null
        release();reader?.stop()
        current=null;paused=false;tracks=emptyList()
        am.abandonAudioFocusRequest(focus)
    }
    fun pause(){
        if(current==null)return
        if(current?.tts?.isNotEmpty()==true&&next==null){
            if(paused){paused=false;open(gen)}
            else {paused=true;sayToken++;reader?.stop()}
            return
        }
        if(paused){paused=false;if(next!=null)next?.run() else if(prepared)runCatching{speed(config.playSpeed);player?.start()}.onFailure{stop()}}
        else {paused=true;next?.let(h::removeCallbacks);if(prepared)runCatching{player?.pause()}}
    }
    fun shutdown(){stop();reader?.shutdown();reader=null;ttsOk=false}
    fun play(l:Lesson,line:Int=0,mode:Listen=Listen.SINGLE){
        val a=when(mode){Listen.ALL,Listen.CYCLE->(line.coerceIn(0,2)..2).toList();else->listOf(line.coerceIn(0,3))}
        start(a.map{Track(l.file(it),l.id,it)},mode)
    }
    internal fun listen(catalog:PhoneVoices,entries:List<Phrase>,how:Listen=Listen.SINGLE){
        if(entries.isEmpty())return
        val portion=if(how==Listen.REPEAT||how==Listen.SINGLE)entries.take(1)else entries
        start(portion.map(catalog::track),how)
    }
    fun word(w:String,course:Course){
        val s=w.trim()
        if(s.isBlank())return
        for(l in course.lessons)for(i in 0..3)if(s.clean()==l.text(i).clean()){play(l,i);return}
        val local=course.pronunciation(s)
        if(local!=null)start(listOf(Track(file=local)),Listen.SINGLE)
        else start(listOf(Track(tts=s.take(1200))),Listen.SINGLE)
    }
    fun speed(value:Float){
        if(prepared&&!paused)runCatching{player?.let{it.playbackParams=it.playbackParams.setSpeed(value)}}
    }
    private fun error(msg:String){problem=msg;repo.error.value=msg;stop()}
    private fun start(list:List<Track>,how:Listen) {
        stop();problem=""
        if(am.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){error("其他应用正使用音频，请稍后重试");return}
        tracks=list;index=0;style=how;open(gen)
    }
    private fun open(ticket:Int) {
        if(gen!=ticket||tracks.isEmpty())return
        val track=tracks[index];current=track;next=null;release()
        if(track.tts!=""){speak(track,ticket);return}
        try{
            val mp=MediaPlayer()
            player=mp
            mp.setAudioAttributes(attr)
            if(track.slice!=null)mp.openVoice(app.assets,track.slice,track.extra)
            else app.assets.openFd(track.file).use{mp.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
            mp.setOnPreparedListener{
                if(ticket==gen&&it===player){
                    prepared=true
                    if(!paused){
                        runCatching{it.playbackParams=it.playbackParams.setSpeed(config.playSpeed)}
                        runCatching{it.start()}.onFailure{error("播放器未能开始，请重试")}
                    }
                }
            }
            mp.setOnCompletionListener{
                if(ticket!=gen||it!==player)return@setOnCompletionListener
                complete(track,ticket)
            }
            mp.setOnErrorListener{p,_,_->if(ticket==gen&&p===player)error("无法解码音频，请重新打开课程");true}
            mp.prepareAsync()
        }catch(_:Exception){error("未能读取课程音频，请重新打开课程")}
    }
    private fun complete(track:Track,ticket:Int){
        if(ticket!=gen||track!==current)return
        sayToken++
        if(track.id!=""){
            val lesson=repo.course?.lesson(track.id)
            if(lesson!=null&&track.line in 0..2)repo.change{b->b.practice(lesson){p->p.copy(heard=p.heard+track.line,line=if(p.step==0)track.line else p.line)}}
        }else if(track.clipId.isNotEmpty()){
            repo.change{it.heardClip(track.clipId)}
        }
        release()
        if(index+1>=tracks.size && style!=Listen.REPEAT && style!=Listen.CYCLE){stop();return}
        index=(index+1)%tracks.size
        next=Runnable{open(ticket)}.also{r->if(!paused)h.postDelayed(r,config.pauseMs.toLong())}
    }
    private fun speak(track:Track,ticket:Int){
        val msg="手机未提供可用的离线英语语音。可以先练内置音频，或在语音设置中安装英文语音。"
        val token=++sayToken
        fun active()=token==sayToken&&ticket==gen&&current===track&&!paused
        fun read(){
            if(!active())return
            val t=reader?:return
            val en=t.voices?.filter{!it.isNetworkConnectionRequired&&it.locale.language=="en"&&TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()}
                ?.sortedWith(compareByDescending<android.speech.tts.Voice>{it.locale.country=="US"}.thenByDescending{it.quality})?.firstOrNull()
            if(en==null||t.setVoice(en)!=TextToSpeech.SUCCESS){error(msg);return}
            t.setAudioAttributes(attr);t.setSpeechRate(config.playSpeed)
            t.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                override fun onStart(id:String?){}
                override fun onDone(id:String?){h.post{if(active()&&id==token.toString())complete(track,ticket)}}
                @Deprecated("Android callback") override fun onError(id:String?){h.post{if(active()&&id==token.toString())error(msg)}}
            })
            if(t.speak(track.tts,TextToSpeech.QUEUE_FLUSH,null,token.toString())!=TextToSpeech.SUCCESS)error(msg)
        }
        if(ttsOk)runCatching{read()}.onFailure{error(msg)}
        else{
            reader?.shutdown()
            reader=TextToSpeech(app){status->h.post{
                if(active()){
                    ttsOk=status==TextToSpeech.SUCCESS
                    if(ttsOk)runCatching{read()}.onFailure{error(msg)} else error(msg)
                }
            }}
        }
    }
}
