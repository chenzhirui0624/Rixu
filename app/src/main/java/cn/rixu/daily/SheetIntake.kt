package cn.rixu.daily

import android.net.Uri
import java.io.File
import kotlinx.coroutines.*
import androidx.lifecycle.viewModelScope

internal class SheetIntake(val temp:File,val kind:Int,val result:SheetPreview)
private const val shelfScratch="personal-intake"
internal fun Repo.clearOldPreviews(){
    File(app.cacheDir,shelfScratch).listFiles()?.filter{it.lastModified()+DAY<now()}?.forEach{it.deleteRecursively()}
}
internal fun Desk.clearSheet(){
    val previous=intake?:return
    intake=null
    r.scope.launch(Dispatchers.IO){previous.temp.deleteRecursively()}
}
internal suspend fun Repo.readSheet(kind:Int,paths:List<Uri>,progress:(String)->Unit={}):SheetIntake=withContext(Dispatchers.IO){
    val dir=File(File(app.cacheDir,shelfScratch),uid())
    try{
        need(paths.size in 1..600,"一次最多选择 600 个文件，更多请使用 ZIP")
        need(dir.mkdirs(),"无法暂存题库，请检查手机可用空间")
        val job=coroutineContext
        val scan=SheetImport(kind){raw,i->
            job.ensureActive()
            if(i%10==0)progress("已整理 ${i*PERSONAL_CHUNK} 条")
            files.put(raw.inputStream(),"题库-"+(i+1)+".rxq","application/octet-stream",temp=dir)
        }
        paths.distinct().forEach{path->
            job.ensureActive()
            app.input(path).use{scan.consume(app.fileName(path),it)}
        }
        SheetIntake(dir,kind,scan.finish())
    }catch(t:Throwable){dir.deleteRecursively();throw t}
}
internal suspend fun Repo.installSheet(item:SheetIntake,name:String):PersonalSheet{
    val d=item.result.deck?.copy(title=name.trim())?:throw UserIssue("文件里没有找到完整题目")
    need(d.usable()&&d.authentic(),"题库信息有误，请重新选择")
    commit{b->
        need(b.sheets.none{it.id==d.id},"相同的题库已导入，不会重复添加")
        val merged=b.copy(sheets=b.sheets+d)
        Archive.validate(merged)
        files.publish(item.temp,Book(sheets=listOf(d)))
        merged
    }
    return d
}
internal fun Book.workingOn(d:PersonalSheet):Boolean{
    fun List<String>.owns()=any{it.substringBefore('.')==d.id}
    return drills.any{!it.done()&&it.ids.owns()}||trials.any{!it.finished&&it.items.owns()}
}
internal fun Book.detach(d:PersonalSheet):Book{
    need(!workingOn(d),"正在练习这份题库，请先结束练习或提交试卷")
    return copy(sheets=sheets.dropId(d.id))
}
internal fun Desk.scanSheet(kind:Int,uris:List<Uri>){
    if(uris.isEmpty())return
    val token=page.key
    work("读取自备题库"){
        val review=r.readSheet(kind,uris){status(it)}
        if(page.key!=token){withContext(Dispatchers.IO){review.temp.deleteRecursively()};return@work}
        clearSheet();intake=review
        open("sheetPreview")
    }
}
