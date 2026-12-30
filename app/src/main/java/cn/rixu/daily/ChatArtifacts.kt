package cn.rixu.daily

import android.content.Context
import androidx.compose.runtime.*
import java.io.Closeable
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Originals never get replaced. The chat holds a disposable encrypted copy. */
internal class ChatFile(val row:WorkStep,val value:StagedOffice,val draft:OfficeDraft?):Closeable{
    val key=uid()
    var saved by mutableStateOf<ProducedFile?>(null)
    override fun close()=value.close()
    fun fileInfo()=OfficeFile("",value.name,value.size)
    fun body():OfficeBody{
        val file=fileInfo()
        val text=draft?.text
        return if(text!=null){
            if(draft.type==OfficeType.XLS||draft.type==OfficeType.CSV)
                OfficeBody(text,listOf(Grid(draft.title,draftRows(text))))
            else OfficeBody(text)
        }else value.inspect{file.readOffice(it)}
    }
}
internal fun Context.stageInChat(env:MissionInput,row:WorkStep,built:Map<Int,ChatFile>):ChatFile{
    val step=row.spec.checked(env)
    val parents=step.fromSteps.map{built[it]?:throw UserIssue("缺少前面生成的文件")}
    need(step.move.producesFile,"请在手机上选择目标文件夹")
    if(step.needsOriginals)checkSources(env)
    if(step.move==Move.ZIP){
        val staged=if(parents.isEmpty())StagedOffice.archive(this,env.copies(step),step.title)
        else{
            val names=workCopies(parents.map{it.fileInfo()},Filing.COPY,"")
            need(parents.sumOf{it.value.size}<=outputLimit,"待打包的文件过大")
            StagedOffice.prepare(this,officeSafeName(step.title.ifBlank{"资料包"})+".zip","application/zip",env.files){stream->
                ZipOutputStream(stream.buffered()).use{zip->
                    parents.forEachIndexed{i,f->
                        zip.putNextEntry(ZipEntry(names[i].destination))
                        f.value.inspect{input->need(input.copyLimited(zip,f.value.size)==f.value.size,"成品不完整，请重新生成")}
                        zip.closeEntry()
                    }
                }
                "包含 ${parents.size} 份文件"
            }
        }
        return ChatFile(row,staged,null)
    }
    if(step.move==Move.REPLACE){
        val f=env.file(step.target)
        return ChatFile(row,StagedOffice.patched(this,f,TextChange(step.title,step.body)),null)
    }
    val draft=if(parents.isEmpty())makeOffice(env,step)else{
        val kind=step.fileType(if(step.move in setOf(Move.INVENTORY,Move.MERGE,Move.STATS))OfficeType.XLS else OfficeType.DOC)
        val src by lazy{parents.map{it.body()}}
        val text=when(step.move){
            Move.INVENTORY->env.copy(files=parents.map{it.fileInfo()}).indexTable()
            Move.MERGE->mergeGrids(src,step.option=="unique")
            Move.STATS->officeStats(src)
            Move.CONVERT,Move.SUMMARY->src.mapIndexed{i,item->
                val v=if(step.move==Move.SUMMARY)localSummary(item.text)else item.text
                if(src.size==1)v else "# "+parents[i].fileInfo().stem+"\n"+v
            }.joinToString("\n\n")
            else->throw UserIssue("这项操作请使用原文件")
        }
        OfficeDraft(step.title.ifBlank{step.move.label},kind,text).also{it.validate()}
    }
    val value=StagedOffice.draft(this,draft,env.files)
    return ChatFile(row,value,draft)
}

