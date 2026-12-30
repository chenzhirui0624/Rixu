package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.*
import java.io.*
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class Opened(val book:Book,val time:Long,val dir:File,val prior:Book):Closeable{
    override fun close(){dir.deleteRecursively()}
}
class TravelKey(val salt:ByteArray,val key:ByteArray):Closeable {
    override fun close(){key.fill(0)}
}
object Archive {
    private val magic="RIXUDATA".utf()
    private const val format=1
    private const val maxJson=32*1024*1024
    private fun header(salt:ByteArray)=magic+byteArrayOf(format.toByte())+salt
    fun derive(password:String,salt:ByteArray=randomBytes(24)):TravelKey{
        need(password.length in 8..256,"备份密码应为 8 至 256 个字符")
        require(salt.size==24)
        val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
        return try{TravelKey(salt,SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)}
        finally{spec.clearPassword()}
    }
    fun validate(b:Book) {
        val bad="文件含有不兼容或损坏的记录，请使用其他副本"
        fun checkIt(cond:Boolean)=need(cond,bad)
        fun date(s:String,optional:Boolean=true){
            if(s==""&&optional)return
            checkIt(s.length==10&&runCatching{s.asDay().year in 1..9999}.getOrDefault(false))
        }
        for(group in listOf<List<HasId>>(b.tasks,b.goals,b.diary,b.notes,b.focus,b.practice,b.words,b.logs,b.attempts,b.errors,b.essays,b.resources,b.messages,b.meals,b.recipes,b.weigh,b.drills,b.trials,b.pins,b.sheets,b.phraseHistory,b.flows,b.conversations)){
            checkIt(group.size<=200000 && group.all{it.id.isNotBlank()&&it.id.length<=512}&&group.map{it.id}.toSet().size==group.size)
        }
        checkIt(b.config.pauseGap in 0..60)
        checkIt(b.focus.all{it.stepKey.length<=80})
        checkIt(b.focus.count{it.completed==0L}<=1)
        b.focus.forEach{checkIt(it.total in 1..86400&&it.left in 0..it.total&&it.until>=0)}
        b.tasks.forEach{
            date(it.day);date(it.due);date(it.until);it.skips.forEach{d->date(d,false)}
            it.reviewTarget?.let{target->checkIt(target.usable())}
            checkIt(it.steps.validSteps()&&it.motif.length<=40&&it.tint in -1..4)
            checkIt(it.title.isNotBlank()&&it.minute in -1..1439&&it.dueMin in 0..1439&&it.duration in 1..1440&&it.alert in -1..10080&&it.priority in 0..3)
            checkIt(it.repeat==""||it.day!=""&&(it.repeat in listOf("D","M")||it.repeat.matches(Regex("[1-7]{1,7}"))))
        }
        b.goals.forEach{date(it.target)}
        b.diary.forEach{date(it.day,false)}
        b.words.forEach{date(it.due,false);checkIt(it.text.isNotBlank()&&it.level in 0..5&&it.line in -1..3&&it.lesson in 0..100)}
        b.practice.forEach{checkIt(it.id.toIntOrNull() in 1..100&&it.line in 0..3&&it.step in 0..4)}
        b.logs.forEach{date(it.day,false)}
        checkIt(b.drills.size<=1)
        b.drills.forEach{checkIt(it.ids.size in 1..100&&it.step in 0..it.ids.size&&it.limit in 0..3600&&it.picked in -1..3&&it.seconds in 0..86400)}
        checkIt(b.trials.count{!it.finished}<=1)
        b.trials.forEach{checkIt(it.usable())}
        b.pins.forEach{checkIt(it.kind in 0..2&&it.title.length<=230)}
        b.sheets.forEach{checkIt(it.usable()&&it.authentic())}
        checkIt(b.flows.size<=100&&b.flows.all{it.validFlow()})
        checkIt(b.conversations.size<=30&&b.conversations.all{it.wellFormed()})
        b.phraseHistory.forEach{date(it.due,false);date(it.graded);checkIt(it.typed.length<=2000&&it.drafts.all{(mode,raw)->mode in 1..3&&raw.length<=2000}&&it.level in 0..8&&it.tried>=0&&it.mistakes in 0..it.tried)}
        b.attempts.forEach{checkIt(it.seconds in 0..86400&&it.mark in -1..3)}
        b.essays.forEach{checkIt(it.seconds in 0..1000000&&it.points.all{n->n in 0..100}&&it.memo.length<=4000&&it.marked.all{n->n in 0..500})}
        b.errors.forEach{date(it.due)}
        b.resources.forEach{date(it.review);checkIt(it.page in 1..1000000&&it.reviewPage in 0..1000000&&it.annotations.keys.all{k->k in 1..1000000})}
        b.meals.forEach{date(it.day,false);checkIt(it.period in 0..3&&it.minute in 0..1439&&it.items.size<=100&&it.items.all{p->p.valid()}&&it.filled())}
        b.recipes.forEach{checkIt(it.title.isNotBlank()&&it.items.size in 1..100&&it.items.all{p->p.valid()})}
        b.weigh.forEach{date(it.id,false);checkIt(it.kg in 1.0..1500.0)}
        with(b.config){
            checkIt(mealGoal in 0..50000)
            date(examDate);date(examPause);date(studyPause)
            checkIt(display in 0..2 && playSpeed in 0.4f..2.1f&&pauseMs in 0..10000&&energyMode in 0..2)
            checkIt(listOf(quietStart,quietEnd,engTime,examTime,diaryTime).all{it in -1..1439})
        }
        val refs=b.diary.flatMap{it.files}+b.resources.mapNotNull{it.file}+b.meals.mapNotNull{it.photo}+b.pet.town.photos.map{it.image}+b.sheets.flatMap{it.parts}
        checkIt(refs.size<=20000 && refs.all{it.bytes in 1..MAX_FILE && hashPattern.matches(it.sha)&&it.name.length<=240&&it.type.length<=128})
        checkIt(refs.groupBy{it.sha}.all{(_,list)->list.all{it.bytes==list[0].bytes}})
        need(b.media().sumOf{it.bytes}<=MAX_TOTAL,"附件总量超出本版可处理的 4 GB")
        checkIt(b.config.lightMode in 0..3 && b.pet.sensibleTown())
        with(b.pet){checkIt(plots.size==6&&scene in places.indices&&x.isFinite()&&z.isFinite()&&yaw.isFinite()&&name.isNotBlank())}
    }
    fun save(output:OutputStream,book:Book,files:Filespace,key:TravelKey,progress:(String)->Unit={}){
        validate(book)
        val raw=codec.encodeToString(book).utf()
        need(raw.size<=maxJson,"文字记录超过 32 MB，请先分批导出历史记录")
        val media=book.media()
        val missing=media.filterNot{files.contains(it)}
        need(missing.isEmpty(),"缺少 "+missing.size+" 个附件，请检查「"+missing.firstOrNull()?.name+"」等原件")
        val aad=header(key.salt)
        output.write(aad)
        DataOutputStream(streamingKey(key.key).newEncryptingStream(output,aad).buffered(65536)).use{out->
            out.writeLong(now());out.writeInt(raw.size);out.write(raw)
            out.writeInt(media.size)
            media.forEachIndexed{i,m->
                progress("正在写入附件 ${i+1} / ${media.size}")
                val hash=MessageDigest.getInstance("SHA-256")
                val length=files.read(m).use{it.copyLimited(out,m.bytes,hash)}
                need(length==m.bytes&&hash.digest().hex()==m.sha,"有附件损坏，请检查「"+m.name+"」")
            }
            out.writeInt(0x1a3b5c7d)
        }
    }
    private val sink=object:OutputStream(){
        override fun write(b:Int){}
        override fun write(b:ByteArray,off:Int,len:Int){}
    }
    fun read(input:InputStream,files:Filespace,dir:File?,existing:TravelKey?=null,
             password:String="",progress:(String)->Unit={}):Pair<Book,Long> {
        val src=DataInputStream(input.buffered())
        val prefix=ByteArray(magic.size)
        need(runCatching{src.readFully(prefix);prefix.contentEquals(magic)}.getOrDefault(false),"请选择日序生成的 .rixu 加密备份")
        val version=src.read()
        need(version==format,if(version>format)"备份由较新版本创建，请先升级日序" else "文件不完整或格式不支持")
        val salt=ByteArray(24)
        need(runCatching{src.readFully(salt);true}.getOrDefault(false),"文件头不完整，请重新复制")
        val key=existing?:derive(password,salt)
        try {
            need(salt.contentEquals(key.salt),"备份头校验未通过")
            val decrypted=streamingKey(key.key).newDecryptingStream(src,header(salt))
            DataInputStream(decrypted.buffered(65536)).use{data->
                val at=data.readLong()
                val n=data.readInt()
                need(n in 2..maxJson,"备份目录长度错误")
                val raw=ByteArray(n);data.readFully(raw)
                val book=codec.decodeFromString<Book>(raw.toString(Charsets.UTF_8))
                validate(book)
                val media=book.media()
                need(data.readInt()==media.size,"备份附件目录缺失")
                if(dir!=null)need(dir.usableSpace>media.sumOf{it.bytes}+n.toLong()*2+8388608L,"本机空间不足，请先留出 "+sizeText(media.sumOf{it.bytes}+n.toLong()*2+8388608L))
                media.forEachIndexed{i,m->
                    progress("正在校验附件 ${i+1} / ${media.size}")
                    if(dir==null){
                        val hash=MessageDigest.getInstance("SHA-256")
                        data.copyLimited(sink,m.bytes,hash,true)
                        need(hash.digest().hex()==m.sha,"附件校验未通过")
                    }else files.put(data,m.name,m.type,m,dir)
                }
                need(data.readInt()==0x1a3b5c7d&&data.read()==-1,"文件不完整或含有额外数据")
                return book to at
            }
        }catch(e:UserIssue){throw e}
        catch(e:SerializationException){throw UserIssue("备份内容不兼容，请检查应用版本")}
        catch(e:Exception){throw UserIssue(explain(e,"密码不正确或备份损坏，原记录已保留"))}
        finally{if(existing==null)key.close()}
    }
    suspend fun preview(repo:Repo,uri:Uri,password:String,progress:(String)->Unit={}):Opened=withContext(Dispatchers.IO){
        val before=repo.snapshot()
        val dir=File(repo.app.cacheDir,"stage-"+uid())
        need(dir.mkdir(),"无法创建恢复区，请检查存储空间")
        try{
            val (next,at)=repo.app.input(uri).use{read(it,repo.files,dir,password=password,progress=progress)}
            Opened(next,at,dir,before)
        }catch(t:Throwable){dir.deleteRecursively();throw t}
    }
    suspend fun create(repo:Repo,uri:Uri,key:TravelKey,progress:(String)->Unit={}):Book=withContext(Dispatchers.IO){
        val book=repo.snapshot()
        repo.app.output(uri).use{save(it.buffered(65536),book,repo.files,key,progress)}
        progress("正在重新读取文件")
        val copy=repo.app.input(uri).use{read(it,repo.files,null,existing=key,progress=progress).first}
        need(copy==book,"重读内容不一致，请换一个保存位置")
        repo.local.edit().putLong("lastGood",now()).apply()
        book
    }
}
@kotlinx.serialization.Serializable data class FolderKey(val uri:String,val salt:String,val key:String,val owned:List<String> = emptyList())
object RegularBackup {
    private const val name="regular-backup-v1"
    private val mutex=Mutex()
    private const val permissions=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    fun enabled(r:Repo)=r.vault.contains(name)
    fun schedule(ctx:Context){
        val weekly=PeriodicWorkRequestBuilder<BackupWorker>(1,TimeUnit.DAYS).setInitialDelay(1,TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build()).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.UPDATE,weekly)
    }
    private fun key(r:Repo):FolderKey?=r.vault.get(name)?.let{codec.decodeFromString<FolderKey>(it.toString(Charsets.UTF_8))}
    private fun keep(r:Repo,x:FolderKey){r.vault.save(name,codec.encodeToString(x).utf())}
    suspend fun start(r:Repo,u:Uri,pw:String)=withContext(Dispatchers.IO){
        mutex.withLock{
            val k=Archive.derive(pw)
            val prior=runCatching{key(r)}.getOrNull()
            val settings=k.use{FolderKey(u.toString(),it.salt.b64(),it.key.b64(),if(prior?.uri==u.toString())prior.owned else emptyList())}
            try{
                val updated=one(r,settings)
                keep(r,updated)
            }catch(e:Throwable){
                if(prior?.uri!=u.toString())runCatching{r.app.contentResolver.releasePersistableUriPermission(u,permissions)}
                throw e
            }
            if(prior!=null&&prior.uri!=u.toString())runCatching{r.app.contentResolver.releasePersistableUriPermission(Uri.parse(prior.uri),permissions)}
            r.local.edit().putLong("autoTime",now()).remove("autoIssue").apply()
            schedule(r.app)
        }
    }
    suspend fun stop(r:Repo)=withContext(Dispatchers.IO){mutex.withLock{
        WorkManager.getInstance(r.app).cancelUniqueWork(name)
        val old=runCatching{key(r)}.getOrNull()
        r.vault.save(name,null)
        if(old!=null)runCatching{r.app.contentResolver.releasePersistableUriPermission(Uri.parse(old.uri),permissions)}
        r.local.edit().remove("autoIssue").apply()
    }}
    private suspend fun one(r:Repo,conf:FolderKey):FolderKey {
        val folder=DocumentFile.fromTreeUri(r.app,Uri.parse(conf.uri))
        need(folder!=null&&folder.isDirectory&&folder.canWrite(),"无法访问目录，请重新选择自动备份文件夹")
        val title="日序自动_"+now()+"_"+uid().take(8)+".rixu"
        val file=folder!!.createFile("application/octet-stream",title)?:throw UserIssue("目录不可写，请重新选择")
        try{
            TravelKey(conf.salt.unb64(),conf.key.unb64()).use{Archive.create(r,file.uri,it)}
        }catch(t:Throwable){runCatching{file.delete()};throw t}
        val saved=(conf.owned+file.uri.toString()).distinct()
        val expired=saved.dropLast(7)
        val retain=mutableListOf<String>()
        if(expired.isNotEmpty()){
            runCatching {
                val children=folder.listFiles().associateBy{it.uri.toString()}
                expired.forEach{uri->
                    val f=children[uri]
                    if(f!=null && f.isFile && f.name?.startsWith("日序自动_")==true&&!f.delete())retain.add(uri)
                }
            }.onFailure{retain.addAll(expired)}
        }
        return conf.copy(owned=(retain+saved.takeLast(7)).distinct())
    }
    suspend fun run(r:Repo)=withContext(Dispatchers.IO){
        mutex.withLock{
            try{
                val cfg=key(r)?:return@withLock
                keep(r,one(r,cfg))
                r.local.edit().putLong("autoTime",now()).remove("autoIssue").apply()
            }catch(t:Throwable){
                r.local.edit().putString("autoIssue",explain(t,"自动备份未完成，请检查目录权限与剩余空间并重试")).apply()
                throw t
            }
        }
    }
}
class BackupWorker(c:Context,params:WorkerParameters):CoroutineWorker(c,params){
    override suspend fun doWork():Result {
        val r=applicationContext.repo
        if(!RegularBackup.enabled(r))return Result.success()
        return try{RegularBackup.run(r);Result.success()}
        catch(e:CancellationException){throw e}
        catch(e:Throwable){if(runAttemptCount<2)Result.retry() else Result.failure()}
    }
}

