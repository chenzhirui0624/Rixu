package cn.rixu.daily

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties as KP
import android.util.Base64
import androidx.room.*
import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.serialization.encodeToString
import java.io.*
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class RixuApp:Application() {
    // Only the application process needs the database, secrets and widget.
    // An isolated page reader must not initialize them when starting.
    val repo by lazy { Repo(this).also{DayWidget.observeDate(this)} }
    override fun onCreate(){
        super.onCreate()
        if(android.os.Process.myUid()==applicationInfo.uid&&
            (android.os.Build.VERSION.SDK_INT<28||!android.os.Process.isIsolated())) repo
    }
}
val Context.repo get()=(applicationContext as RixuApp).repo
fun randomBytes(n:Int)=ByteArray(n).also{SecureRandom().nextBytes(it)}
fun ByteArray.b64():String=Base64.encodeToString(this,Base64.NO_WRAP)
fun String.unb64():ByteArray=Base64.decode(this,Base64.NO_WRAP)
fun ByteArray.hex()=joinToString(""){(256+it.toInt()).and(255).toString(16).padStart(2,'0')}
fun ByteArray.sha()=MessageDigest.getInstance("SHA-256").digest(this).hex()
fun String.utf()=toByteArray(Charsets.UTF_8)
class UserIssue(val detail:String):IOException(detail)
fun need(ok:Boolean,reason:String){if(!ok)throw UserIssue(reason)}
fun explain(t:Throwable,otherwise:String="操作未完成，请检查可用空间后重试"):String {
    val chain=generateSequence(t){it.cause}.take(10).toList()
    return when {
        t is UserIssue->t.detail
        chain.any{"ENOSPC" in it.message.orEmpty()||it is android.database.sqlite.SQLiteFullException}->"手机或目标目录空间不足，释放空间后重试"
        chain.any{it is SecurityException||it is FileNotFoundException}->"无法访问文件或目录，请检查权限并重新选择"
        t is CancellationException->"已取消"
        else->otherwise
    }
}
fun streamingKey(bytes:ByteArray)=AesGcmHkdfStreaming(bytes,"HmacSha256",32,256*1024,0)

/** Only a wrapped random content key is persisted. Each row and attachment carries its own authentication tag. */
class Vault(c:Context) {
    private val data=c.getSharedPreferences("seals",Context.MODE_PRIVATE)
    private val wrapping:SecretKey by lazy {
        val alias="rixu.private.v1"
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        ks.getKey(alias,null) as? SecretKey?:KeyGenerator.getInstance(KP.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KP.PURPOSE_ENCRYPT or KP.PURPOSE_DECRYPT)
                .setBlockModes(KP.BLOCK_MODE_GCM).setEncryptionPaddings(KP.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    private fun cipher()=Cipher.getInstance("AES/GCM/NoPadding")
    private fun lock(k:SecretKey,b:ByteArray,label:String)=cipher().run {
        init(Cipher.ENCRYPT_MODE,k);updateAAD(label.utf());check(iv.size==12);iv+doFinal(b)
    }
    private fun open(k:SecretKey,b:ByteArray,label:String)=cipher().run {
        init(Cipher.DECRYPT_MODE,k,GCMParameterSpec(128,b,0,12));updateAAD(label.utf());doFinal(b,12,b.size-12)
    }
    private val content by lazy {get("data-key")?:randomBytes(32).also{save("data-key",it)} }
    private val table by lazy{SecretKeySpec(content,"AES")}
    val stream by lazy {streamingKey(MessageDigest.getInstance("SHA-256").digest("media/v1".utf()+content))}
    @Synchronized fun save(name:String,bytes:ByteArray?) {
        val edit=data.edit()
        if(bytes==null)edit.remove(name) else edit.putString(name,lock(wrapping,bytes,name).b64())
        need(edit.commit(),"设备密钥未保存，请检查存储空间")
    }
    @Synchronized fun get(name:String):ByteArray?=data.getString(name,null)?.let{open(wrapping,it.unb64(),name)}
    @Synchronized internal fun saveDirectoryBytes(bytes:ByteArray){
        val out=data.edit().putString(DIRECTORY_SLOT,lock(wrapping,bytes,DIRECTORY_SLOT).b64())
        for(service in legacyServices)out.remove(service.slot)
        need(out.commit(),"模型设置未保存，请检查本机存储")
    }
    fun contains(name:String)=data.contains(name)
    fun encrypt(key:String,raw:String)=lock(table,raw.utf(),key)
    fun decrypt(key:String,bytes:ByteArray)=open(table,bytes,key).toString(Charsets.UTF_8)
}
@Entity(tableName="records",primaryKeys=["bank","bucket","rid"])
data class Record(val bank:Int,val bucket:String,val rid:String,val orderNo:Int,@ColumnInfo(typeAffinity=ColumnInfo.BLOB)val sealedData:ByteArray)
@Dao interface Records {
    @Query("SELECT * FROM records WHERE bank=:bank ORDER BY orderNo")fun read(bank:Int):List<Record>
    @Query("SELECT COUNT(*) FROM records WHERE bank=:bank")fun count(bank:Int):Int
    @Insert(onConflict=OnConflictStrategy.REPLACE)fun write(rows:List<Record>)
    @Query("DELETE FROM records WHERE bank=:bank")fun clear(bank:Int)
    @Query("DELETE FROM records WHERE bank=0 AND bucket=:bucket AND rid=:id")fun erase(bucket:String,id:String)
    @Query("INSERT INTO records SELECT 1,bucket,rid,orderNo,sealedData FROM records WHERE bank=0")fun hold()
}
@Database(entities=[Record::class],version=1,exportSchema=true)
abstract class LocalDb:RoomDatabase(){abstract fun records():Records}

class PersistentBook(ctx:Context,val vault:Vault) {
    private val db=Room.databaseBuilder(ctx,LocalDb::class.java,"notebook.db").build()
    private val dao=db.records()
    fun empty()=dao.count(0)==0
    fun hasUndo()=dao.count(1)>0
    fun load(bank:Int=0):Book {
        val rows=dao.read(bank).groupBy{it.bucket}
        if(rows.isEmpty()){check(bank==0);return Book()}
        fun texts(type:String)=rows[type].orEmpty().map{vault.decrypt("$type/"+it.rid,it.sealedData)}
        check("config" in rows)
        return Book(
            config=codec.decodeFromString(texts("config").single()),
            tasks=texts("task").map{codec.decodeFromString<Task>(it)},
            goals=texts("goal").map{codec.decodeFromString<Goal>(it)},
            diary=texts("diary").map{codec.decodeFromString<Entry>(it)},
            notes=texts("note").map{codec.decodeFromString<Note>(it)},
            focus=texts("focus").map{codec.decodeFromString<Focus>(it)},
            practice=texts("practice").map{codec.decodeFromString<Practice>(it)},
            words=texts("word").map{codec.decodeFromString<Word>(it)},
            logs=texts("log").map{codec.decodeFromString<StudyLog>(it)},
            drills=texts("drill").map{codec.decodeFromString<Drill>(it)},
            attempts=texts("attempt").map{codec.decodeFromString<Attempt>(it)},
            errors=texts("error").map{codec.decodeFromString<Mistake>(it)},
            trials=texts("trial").map{codec.decodeFromString<TrialPaper>(it)},
            pins=texts("pin").map{codec.decodeFromString<StudyPin>(it)},
            sheets=texts("sheet").map{codec.decodeFromString<PersonalSheet>(it)},
            flows=texts("macro").map{codec.decodeFromString<WorkFlow>(it)},
            conversations=texts("conversation").map{codec.decodeFromString<AssistantLog>(it)},
            phraseHistory=texts("phrase").map{codec.decodeFromString<PhraseResult>(it)},
            essays=texts("essay").map{codec.decodeFromString<EssayDraft>(it)},
            resources=texts("resource").map{codec.decodeFromString<Resource>(it)},
            pet=codec.decodeFromString(texts("pet").single()),
            messages=texts("chat").map{codec.decodeFromString<Chat>(it)},
            meals=texts("meal").map{codec.decodeFromString<Meal>(it)},
            recipes=texts("recipe").map{codec.decodeFromString<Recipe>(it)},
            weigh=texts("weigh").map{codec.decodeFromString<Weigh>(it)},
            packs=codec.decodeFromString(texts("packs").single())
        )
    }
    fun clearUndo(){dao.clear(1)}
    fun persist(previous:Book?,b:Book,keepUndo:Boolean=false,rollback:Boolean=false) {
        val out=ArrayList<Record>()
        val remove=ArrayList<Pair<String,String>>()
        val a=if(keepUndo||rollback)null else previous
        fun row(bucket:String,raw:String,id:String="-",position:Int=0) {
            val key=if(id=="-")id else id.utf().sha()
            out+=Record(0,bucket,key,position,vault.encrypt("$bucket/$key",raw))
        }
        fun <T:HasId> sync(bucket:String,old:List<T>?,next:List<T>,encode:(T)->String){
            if(old===next)return
            val lookup=old?.withIndex()?.associateBy{it.value.id}.orEmpty()
            val left=lookup.keys.toMutableSet()
            next.forEachIndexed{i,item->
                val one=lookup[item.id];left.remove(item.id)
                if(one==null||one.value!=item||one.index!=i)row(bucket,encode(item),item.id,i)
            }
            left.forEach{remove+=bucket to it.utf().sha()}
        }
        if(a?.config!=b.config)row("config",codec.encodeToString(b.config))
        if(a?.pet!=b.pet)row("pet",codec.encodeToString(b.pet))
        if(a?.packs!=b.packs)row("packs",codec.encodeToString(b.packs))
        sync("task",a?.tasks,b.tasks){codec.encodeToString(it)}
        sync("goal",a?.goals,b.goals){codec.encodeToString(it)}
        sync("diary",a?.diary,b.diary){codec.encodeToString(it)}
        sync("note",a?.notes,b.notes){codec.encodeToString(it)}
        sync("focus",a?.focus,b.focus){codec.encodeToString(it)}
        sync("practice",a?.practice,b.practice){codec.encodeToString(it)}
        sync("word",a?.words,b.words){codec.encodeToString(it)}
        sync("log",a?.logs,b.logs){codec.encodeToString(it)}
        sync("drill",a?.drills,b.drills){codec.encodeToString(it)}
        sync("attempt",a?.attempts,b.attempts){codec.encodeToString(it)}
        sync("error",a?.errors,b.errors){codec.encodeToString(it)}
        sync("trial",a?.trials,b.trials){codec.encodeToString(it)}
        sync("pin",a?.pins,b.pins){codec.encodeToString(it)}
        sync("sheet",a?.sheets,b.sheets){codec.encodeToString(it)}
        sync("macro",a?.flows,b.flows){codec.encodeToString(it)}
        sync("conversation",a?.conversations,b.conversations){codec.encodeToString(it)}
        sync("phrase",a?.phraseHistory,b.phraseHistory){codec.encodeToString(it)}
        sync("essay",a?.essays,b.essays){codec.encodeToString(it)}
        sync("resource",a?.resources,b.resources){codec.encodeToString(it)}
        sync("meal",a?.meals,b.meals){codec.encodeToString(it)}
        sync("recipe",a?.recipes,b.recipes){codec.encodeToString(it)}
        sync("weigh",a?.weigh,b.weigh){codec.encodeToString(it)}
        sync("chat",a?.messages,b.messages){codec.encodeToString(it)}
        db.runInTransaction{
            if(keepUndo||rollback){
                dao.clear(1)
                if(keepUndo)dao.hold()
                dao.clear(0)
            }
            remove.forEach{dao.erase(it.first,it.second)}
            if(out.isNotEmpty())dao.write(out)
        }
    }
}

const val MAX_FILE=160L*1024*1024
const val MAX_TOTAL=4L*1024*1024*1024
val hashPattern=Regex("[0-9a-f]{64}")
fun Context.input(u:Uri):InputStream {
    need(u.scheme=="content","请选择系统文件中的文档")
    return contentResolver.openInputStream(u)?:throw UserIssue("无法打开文档，请重新选择")
}
fun Context.output(u:Uri):OutputStream {
    need(u.scheme=="content","请选择可写文件")
    return contentResolver.openOutputStream(u,"wt")?:throw UserIssue("无法写入，请重新选择保存位置")
}
fun Context.fileName(u:Uri):String=runCatching{contentResolver.query(u,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
    if(it.moveToFirst())it.getString(0) else null
}}.getOrNull()?:"文档"
fun InputStream.copyLimited(out:OutputStream,limit:Long,hash:MessageDigest?=null,exact:Boolean=false):Long{
    val bytes=ByteArray(65536)
    var n=0L
    while(!exact||n<limit){
        val count=read(bytes,0,if(exact)minOf(bytes.size.toLong(),limit-n).toInt() else bytes.size)
        if(count<0)break
        n+=count
        need(n<=limit,"文件过大，单个附件最多 160 MB")
        hash?.update(bytes,0,count)
        out.write(bytes,0,count)
    }
    if(exact)need(n==limit,"文件不完整，请重新复制")
    return n
}
fun InputStream.limited(n:Int)=ByteArrayOutputStream().also{copyLimited(it,n.toLong())}.toByteArray()
class Filespace(val c:Context,val vault:Vault) {
    val folder=File(c.noBackupFilesDir,"media").apply{mkdirs()}
    private fun location(hash:String):File { require(hashPattern.matches(hash));return File(folder,hash) }
    fun contains(m:MediaRef)=location(m.sha).exists()
    fun read(m:MediaRef):InputStream=readTemp(m,folder)
    internal fun readTemp(m:MediaRef,dir:File):InputStream=vault.stream.newDecryptingStream(File(dir,m.sha.also{require(hashPattern.matches(it))}).inputStream().buffered(),"m1".utf())
    fun add(uri:Uri):MediaRef=c.input(uri).use { put(it,c.fileName(uri),c.contentResolver.getType(uri)?:"application/octet-stream") }
    fun put(source:InputStream,name:String,type:String,expected:MediaRef?=null,temp:File=folder):MediaRef {
        val tmp=File(temp,uid()+".part")
        try {
            val digest=MessageDigest.getInstance("SHA-256")
            val size=vault.stream.newEncryptingStream(tmp.outputStream().buffered(),"m1".utf()).use {
                source.copyLimited(it,expected?.bytes?:MAX_FILE,digest,expected!=null)
            }
            need(size>0,"文件内容为空")
            val item=MediaRef(digest.digest().hex(),name.take(240),type.take(128),size)
            need(expected==null||expected==item,"附件内容有误，未替换原记录")
            val dest=File(temp,item.sha)
            if(!dest.exists()||expected!=null)need(tmp.renameTo(dest),"无法保存附件，请检查剩余空间")
            return item
        }finally{tmp.delete()}
    }
    fun publish(dir:File,book:Book){
        for(m in book.media()){
            val src=File(dir,m.sha)
            if(src.exists())need(src.renameTo(location(m.sha)),"无法移入附件，原数据未改动")
            need(contains(m),"找不到附件，请重新选择完整备份")
        }
    }
    fun clean(needed:Set<String>,older:Long){
        folder.listFiles()?.filter{it.name !in needed && it.lastModified()<older}?.forEach{it.delete()}
    }
}

class Repo(val app:Application) {
    @Volatile var course:Course?=null;private set
    private var pantry=java.lang.ref.SoftReference<Pantry>(null)
    @Synchronized fun pantry():Pantry=pantry.get()?: Pantry(app.assets.open("foods.tsv")).also{pantry=java.lang.ref.SoftReference(it)}
    val civil by lazy{CivilCourse(app.assets.open("questions.txt"),app.assets.open("essays.txt"))}
    private val lexicon=lazy{Lexicon(app)}
    val lex by lexicon
    fun closeDictionaryIfOpen(){releaseStudy();if(lexicon.isInitialized())scope.launch{lex.close()}}
    val vault=Vault(app)
    val files=Filespace(app,vault)
    private val library=lazy{StudyShelf(civil,StudyIndex.open(app.assets),files){app.assets.open("sentences.rxi",android.content.res.AssetManager.ACCESS_STREAMING)}}
    internal val shelf by library
    internal val voices by lazy{PhoneVoices(app)}
    internal fun releaseStudy(){if(library.isInitialized())shelf.release()}
    val local=app.getSharedPreferences("device",Context.MODE_PRIVATE)
    private val disk by lazy{PersistentBook(app,vault)}
    val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val queue=Channel<suspend ()->Unit>(Channel.UNLIMITED)
    private val state=MutableStateFlow<Book?>(null)
    val books=state.asStateFlow()
    val error=MutableStateFlow("")
    val failure=MutableStateFlow("")
    val generation=MutableStateFlow(0)
    val undoAvailable=MutableStateFlow(false)
    val undoLocked=MutableStateFlow(true)
    val ready=CompletableDeferred<Unit>()
    init {
        scope.launch{
            try {
                course=Course(app)
                val raw=disk.load()
                val current=raw.cleaned(now())
                if(disk.empty())disk.persist(null,current) else if(raw!=current)disk.persist(raw,current)
                undoAvailable.value=disk.hasUndo()
                state.value=current
                ready.complete(Unit)
                runCatching{
                    val undo=if(undoAvailable.value)disk.load(1) else null
                    undoLocked.value=undo?.config?.diaryLock==true
                    val keep=current.media()+undo?.media().orEmpty()
                    clearOldPreviews()
                    files.clean(keep.map{it.sha}.toSet(),now()-DAY)
                    StagedOffice.cleanup(app)
                    File(app.cacheDir,"view").listFiles()?.filter{it.lastModified()<now()-DAY}?.forEach{it.delete()}
                    app.cacheDir.listFiles()?.filter{it.name.startsWith("stage-")||it.name.startsWith("reader-")}?.forEach{it.deleteRecursively()}
                }
                updateAlarms(current)
            }catch(t:Throwable){
                failure.value=explain(t,"本机记录无法解锁或读取。请保留应用和原数据，检查设备锁与剩余空间后重试。")
                ready.completeExceptionally(t)
            }
            for(operation in queue)operation()
        }
    }
    private var widgets:Job?=null
    private fun refreshDesk(){
        widgets?.cancel()
        widgets=scope.launch{delay(280);state.value?.let{book->runCatching{DayWidget.refresh(app,book)}}}
    }
    private fun updateAlarms(b:Book){refreshDesk();runCatching{Reminders.schedule(app,b)}.onFailure{error.value="提醒未更新，请检查通知权限"}}
    private suspend fun <T> serial(body:()->T):T {
        val result=CompletableDeferred<T>()
        queue.send {
            try{ready.await();result.complete(body())}
            catch(e:Throwable){result.completeExceptionally(e)}
        }
        return result.await()
    }
    fun change(mutate:(Book)->Book){
        val stamp=generation.value
        queue.trySend{
            try{if(stamp==generation.value)applyChange(mutate)}
            catch(e:Throwable){error.value=explain(e,"本次修改尚未保存，请检查手机存储空间后重试")}
        }
    }
    private fun applyChange(mutate:(Book)->Book):Book {
        val a=checkNotNull(state.value)
        val b=mutate(a)
        if(a==b)return b
        disk.persist(a,b)
        state.value=b
        if(a.practice!==b.practice)refreshDesk()
        if(a.tasks!==b.tasks||a.config!=b.config||a.resources!==b.resources||a.focus!==b.focus||a.goals!==b.goals)updateAlarms(b)
        return b
    }
    suspend fun commit(mutate:(Book)->Book)=serial{applyChange(mutate)}
    internal suspend fun reloadForTest(bank:Int=0)=serial{disk.load(bank)}
    suspend fun snapshot()=serial{checkNotNull(state.value)}
    suspend fun replace(next:Book,from:File,expected:Book)=serial{
        need(expected==state.value,"预览后有新修改，请重新打开备份核对")
        files.publish(from,next)
        disk.persist(expected,next,keepUndo=true)
        generation.value++
        state.value=next
        undoLocked.value=expected.config.diaryLock
        undoAvailable.value=true
        updateAlarms(next)
    }
    suspend fun rollback()=serial{
        need(disk.hasUndo(),"尚未创建回退副本")
        val prior=disk.load(1)
        need(prior.media().all{files.contains(it)},"回退副本缺少附件，已保留现有记录")
        disk.persist(state.value,prior,rollback=true)
        generation.value++
        state.value=prior
        undoAvailable.value=false
        updateAlarms(prior)
    }
    suspend fun discardUndo()=serial{
        disk.clearUndo();undoAvailable.value=false
        files.clean(checkNotNull(state.value).media().map{it.sha}.toSet(),now()-3600000)
    }
}

