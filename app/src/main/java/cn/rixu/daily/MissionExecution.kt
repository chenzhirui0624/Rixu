package cn.rixu.daily

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.time.LocalDate
import kotlinx.coroutines.*

/** A before/after receipt is kept only for this open work session. If the user
 * changes a related record later, the assistant cannot silently revert it. */
internal data class ChangeReceipt(val earlier:Task?=null,val task:Task?=null,val note:Note?=null,val focus:Focus?=null){
    val open get()=when{task!=null->Dest("task",task.id);note!=null->Dest("note",note.id);focus!=null->Dest("focus");else->null}
    fun present(b:Book)=when{
        task!=null->b.tasks.byId(task.id)==task
        note!=null->b.notes.byId(note.id)==note
        focus!=null->b.focus.byId(focus.id)==focus
        else->false
    }
    fun rollback(b:Book):Book{
        need(present(b),"这项内容后来有改动，已保留现状")
        return when{
            note!=null->b.copy(notes=b.notes.dropId(note.id))
            focus!=null->{
                need(focus.remaining()>0,"专注已经结束，可到专注记录查看")
                b.copy(focus=b.focus.dropId(focus.id))
            }
            task!=null->{
                need(earlier!=null||b.focus.none{it.target==task.id},"这项待办已有专注记录，已保留现状")
                b.copy(tasks=if(earlier!=null)b.tasks.put(earlier)else b.tasks.dropId(task.id))
            }
            else->throw UserIssue("无可撤回的步骤")
        }
    }
}

internal fun ActionSpec.toTask(env:MissionInput):Task{
    val old=if(move==Move.TODO)null else env.task(target).task
    if(move==Move.DONE)return old!!.marked(true).copy(modified=now())
    val at=if(time.isBlank())old?.minute?:-1 else minute
    val duration=minutes.takeIf{it>0}?:old?.duration?:25
    val day=date.ifBlank{old?.day?:env.day.toString()}
    val alert=if(option=="alert"&&at>=0)0 else if(option=="silent")-1 else old?.alert?:-1
    need(at<0||at+duration<=1440,"这项待办跨过了午夜，请缩短时长或分两天安排")
    return old?.copy(day=day,minute=at,duration=duration,alert=alert,modified=now())
        ?:Task(title=title.trim(),day=day,minute=at,duration=duration,alert=alert,notes=body)
}
internal fun Book.deskChange(spec:ActionSpec,env:MissionInput):Pair<Book,ChangeReceipt>{
    spec.checked(env)
    return when(spec.move){
        Move.NOTE->{
            val n=Note(title=spec.title.trim().ifBlank{"工作速记"},body=spec.body)
            need(notes.none{it.title==n.title&&it.body==n.body},"已有相同速记，未重复写入")
            copy(notes=notes+n) to ChangeReceipt(note=n)
        }
        Move.FOCUS->{
            need(activeFocus()==null,"已有进行中的专注，请先完成或暂停并结束上一段")
            val total=spec.minutes*60
            val f=Focus(name=spec.title.trim().ifBlank{"自由专注"},total=total,left=total,until=now()+total*1000L)
            copy(focus=focus+f) to ChangeReceipt(focus=f)
        }
        Move.TODO,Move.SHIFT,Move.DONE->{
            val start=if(spec.move==Move.TODO)null else env.task(spec.target).task
            if(start!=null)need(tasks.byId(start.id)==start&&start.source.isBlank()&&start.repeat.isBlank()&&!start.done,
                "这条待办已更改，请重新读取清单")
            val t=spec.toTask(env)
            if(!t.done){
                need(dayTasks(LocalDate.parse(t.day),true).none{it.id!=t.id&&!it.done&&it.title==t.title&&it.minute==t.minute},"已有同一天同时间的相同待办，未重复写入")
                if(t.alert>=0&&t.minute>=0)need(t.day.whenAt(t.minute)-t.alert*60000L>now(),"提醒时间已经过去，请修改时间")
            }
            val out=putTask(t)
            out to ChangeReceipt(start,out.tasks.byId(t.id))
        }
        else->throw UserIssue("这一步不是应用内操作")
    }
}
internal fun MissionInput.indexTable():String{
    val head=listOf("序号","文件名","类型","字节数","修改时间","月份")
    val rows=files.mapIndexed{i,f->listOf((i+1).toString(),f.name,f.bucket(),if(f.size<0)""else f.size.toString(),
        if(f.modified>0)f.modified.stamp()else "",f.monthKey())}
    return Grid("文件清单",listOf(head)+rows).tsv()
}
internal fun ActionSpec.head(env:MissionInput):String=when(move){
    Move.SHIFT,Move.DONE->env.task(target).task.title
    Move.DIAL->target
    Move.REPLACE->env.file(target).name
    Move.GROUP->when(option){"month"->"按修改月份整理副本";"type"->"按文件类型整理副本";"rename"->"按顺序改名 · "+title.ifBlank{"资料"};else->"复制所选文件"}
    Move.SHARE->title.ifBlank{"选择接收应用"}
    else->title.ifBlank{move.label}
}
internal fun ActionSpec.describe(env:MissionInput):String{
    val n=if(fromSteps.isEmpty())env.files.size else fromSteps.size
    val context=if(move.canLink)inputsText()+"\n"else ""
    return context+when(move){
        Move.SHIFT,Move.TODO->{
            val t=toTask(env)
            (if(move==Move.SHIFT)"原为 "+env.task(target).task.whenText()+"\n"else "")+
                t.whenText()+when{t.alert==0->" · 到点提醒";t.alert>0->" · 提前 ${t.alert} 分钟";else->" · 不提醒"}
        }
        Move.DONE->env.task(target).task.whenText()+" · 标为已完成"
        Move.NOTE->"存到速记 · ${body.length} 字"
        Move.FOCUS->"$minutes 分钟 · 执行时开始"
        Move.CALENDAR->"$date  $time · ${minutes.takeIf{it>0}?:60} 分钟 · 到日历保存"
        Move.ALARM->"下一次 $time · 交给系统时钟"
        Move.TIMER->"$minutes 分钟 · 交给系统时钟"
        Move.GROUP->"另存 $n 份 · 同名跳过"+if(option=="month")"\n无修改时间时按文件名日期，仍缺失的放入「日期未知」。"else ""
        Move.ZIP->"打包 $n 份 · ZIP"
        Move.REPLACE->"匹配「$title」 → 「$body」 · 保留原件"
        Move.INVENTORY->"$n 份文件 · ${fileType(OfficeType.XLS).title}"
        Move.REPORT->"${env.tasks.size} 项 · ${fileType(OfficeType.DOC).title} · 采用执行前核对的清单"
        Move.MERGE,Move.STATS->"$n 份 · ${fileType(OfficeType.XLS).title} · "+when{
            move==Move.STATS->"含原表小计行"
            option=="unique"->"按表头对齐，完全相同的行去重"
            else->"按表头对齐"
        }
        Move.SUMMARY,Move.CONVERT->"$n 份 · ${fileType(OfficeType.DOC).title} · 新排版，仅含文字"
        Move.DOCUMENT->"${fileType(OfficeType.DOC).title} · ${body.length} 字"
        Move.MAIL->"收件人  "+target.ifBlank{"由你选择"}+" · 到邮件应用确认"
        Move.DIAL->"只打开拨号盘"
        Move.WEB->"用浏览器或搜索应用查找"
        Move.MAP->"在地图中查看位置"
        Move.PAGE->"在日序中打开"
        Move.SETTINGS->"只打开对应的系统面板"
        Move.SHARE->"文字 ${body.length} 字 · 由你选择接收方"
        Move.OPEN->"按手机上的应用名称查找"
    }
}
internal data class ProducedFile(val uri:Uri,val mime:String,val label:String,val bytes:Long=0,val checksum:ByteArray=byteArrayOf())
internal data class WorkReceipt(val detail:String,val written:ProducedFile?=null,val change:ChangeReceipt?=null,val incomplete:Boolean=false)

internal fun Context.loadMissionDocs(env:MissionInput):List<OfficeBody>{
    var length=0
    return env.files.map{file->
        val read=officeRead(file)
        length+=read.text.length
        need(length<=workCharLimit,"合并的总字数过多，请分批处理")
        read
    }
}
internal fun Context.makeOffice(env:MissionInput,s:ActionSpec):OfficeDraft{
    val title=s.title.ifBlank{s.move.label}
    val default=if(s.move in setOf(Move.INVENTORY,Move.MERGE,Move.STATS))OfficeType.XLS else OfficeType.DOC
    val kind=s.fileType(default)
    val input by lazy{loadMissionDocs(env)}
    val body=when(s.move){
        Move.INVENTORY->env.indexTable()
        Move.REPORT->env.report(kind)
        Move.MERGE->mergeGrids(input,s.option=="unique")
        Move.STATS->officeStats(input)
        Move.DOCUMENT->s.body
        Move.SUMMARY,Move.CONVERT->input.mapIndexed{i,item->
            val v=if(s.move==Move.SUMMARY)localSummary(item.text)else item.text
            need(v.isNotBlank(),"文件不含可提取的文字")
            if(input.size==1)v else "# "+env.files[i].stem+"\n"+v
        }.joinToString("\n\n")
        else->throw UserIssue("这一步不生成文稿")
    }
    return OfficeDraft(title,kind,body).also{it.validate()}
}
internal fun Context.checkSources(env:MissionInput){
    for(file in env.files){
        val read=workFile(Uri.parse(file.uri))
        need(read.name==file.name&&(file.size<0L||read.size==file.size)&&(file.modified<=0||file.modified==read.modified),
            "文件信息已改变，请重新选择")
    }
}
/** Only write fresh children under the tree chosen by the user. */
internal suspend fun Context.publishAction(env:MissionInput,s:ActionSpec,into:Uri):WorkReceipt=withContext(Dispatchers.IO){
    checkWorkUri(into)
    val root=DocumentFile.fromTreeUri(this@publishAction,into)?:throw UserIssue("请选择目标文件夹")
    need(root.isDirectory&&root.canWrite(),"请授权一个可写的文件夹")
    need(s.fromSteps.isEmpty(),"请先核对来源文件")
    s.checked(env)
    if(s.move.usesFiles)checkSources(env)
    ensureActive()
    if(s.move==Move.GROUP){
        val items=copyWork(env.copies(s),into)
        val verified=items.count{it.startsWith("已校验")}
        return@withContext WorkReceipt("成功校验 $verified / ${items.size} 份\n"+items.joinToString("\n"),incomplete=verified!=items.size)
    }
    val staged=when(s.move){
        Move.ZIP->StagedOffice.archive(this@publishAction,env.copies(s),s.title)
        Move.REPLACE->StagedOffice.patched(this@publishAction,env.file(s.target),TextChange(s.title,s.body))
        else->StagedOffice.draft(this@publishAction,makeOffice(env,s),env.files)
    }
    staged.use{ready->
        ensureActive()
        need(root.findFile(ready.name)==null,"有同名文件，已跳过。请更换文件夹或修改标题")
        val child=root.createFile(ready.mime,ready.name)?:throw UserIssue("目录不允许新建文件")
        need(env.files.none{sameWorkFile(Uri.parse(it.uri),child.uri)},"目标文件与原文件相同，已停止")
        // Never delete a URI if the provider exposes a pre-existing object.
        val empty=runCatching{workFile(child.uri).size==0L}.getOrDefault(false)
        try{ready.save(this@publishAction,child.uri)}catch(t:Exception){
            if(empty)runCatching{child.delete()}
            throw t
        }
        val name=child.name?:ready.name
        WorkReceipt("已回读校验 · $name · ${sizeText(ready.size)}",ProducedFile(child.uri,ready.mime,name,ready.size,ready.checksum()))
    }
}
