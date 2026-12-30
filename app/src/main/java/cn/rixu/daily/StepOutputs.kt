package cn.rixu.daily

import android.content.Context
import kotlinx.coroutines.*
import androidx.compose.runtime.snapshots.Snapshot

/** A link is a 1-based index within this exact, reviewed plan. It never names a path.
 * Editable steps retain their source even when another action is moved or removed. */
internal val Move.canLink:Boolean get()=usesFiles&&this!=Move.REPLACE
internal val Move.producesFile:Boolean get()=path==Pathway.OUTPUT&&this!=Move.GROUP
internal val ActionSpec.needsOriginals get()=move.usesFiles&&fromSteps.isEmpty()

internal fun List<ActionSpec>.checkLinks(){
    for((index,step)in withIndex()){
        val src=step.fromSteps
        if(src.isEmpty())continue
        need(step.move.canLink,"这类操作不能使用其他步骤生成的文件")
        need(src.size<=fileLimit&&src.distinct().size==src.size,"文件来源重复或过多")
        for(n in src){
            need(n in 1..index,"第 ${index+1} 步需要使用更早生成的文件，请检查顺序")
            val parent=this[n-1]
            need(parent.move.producesFile,"第 $n 步不会生成一份独立文件，无法作为来源")
            if(step.move==Move.STATS||step.move==Move.MERGE){
                val ext=parent.generatedExtension()
                need(ext in setOf("xlsx","csv","tsv")||parent.move==Move.REPLACE,
                    "第 $n 步不输出表格，请改用 Excel 或 CSV 文件")
            }
            if(step.move in listOf(Move.CONVERT,Move.SUMMARY))
                need(parent.move!=Move.ZIP,"请直接使用打包前的文档提取文字")
        }
    }
}
internal fun ActionSpec.generatedExtension():String=when(move){
    Move.ZIP->"zip"
    Move.REPLACE->""
    Move.MERGE,Move.STATS,Move.INVENTORY->fileType(OfficeType.XLS).ext
    else->fileType(OfficeType.DOC).ext
}
internal fun ActionSpec.inputsText()=if(fromSteps.isEmpty())"使用所选原文件"else
    "使用第 "+fromSteps.joinToString("、")+" 步生成的文件"

/** Translate the old indices into the proposed order, rejecting missing or forward edges. */
internal fun List<ActionSpec>.relinked(order:List<Int>):List<ActionSpec>{
    need(order.distinct().size==order.size&&order.all{it in indices},"步骤顺序已改变，请重新操作")
    val newPosition=order.mapIndexed{i,old->old+1 to i+1}.toMap()
    return order.map{ix->
        val op=this[ix]
        if(op.fromSteps.isEmpty())op else op.copy(fromSteps=op.fromSteps.map{ref->
            newPosition[ref]?:throw UserIssue("第 ${ix+1} 步会用到第 $ref 步的文件，请一起保留或先修改文件来源")
        })
    }.also{it.checkLinks()}
}
internal fun MissionRun.reorder(order:List<Int>){
    need(!active&&stage==RunStage.REVIEW,"请先等待当前工作完成")
    val original=steps.toList()
    need(original.indices.all{i->original[i].pending||i in order},"请保留已完成的记录")
    val next=original.map{it.spec}.relinked(order)
    Snapshot.withMutableSnapshot{
        val sorted=order.map(original::get)
        sorted.forEachIndexed{i,row->row.spec=next[i]}
        steps.clear();steps.addAll(sorted)
    }
}
internal fun MissionRun.sourceConflict(chosen:List<WorkStep>):String?{
    for(row in chosen){
        for(ref in row.spec.fromSteps){
            val parent=steps.getOrNull(ref-1)
            if(parent!=null&&((parent.state==StepState.OK&&parent.report?.written!=null)||
                (parent in chosen&&parent.actionable)))continue
            return "第 ${steps.indexOf(row)+1} 步缺少文件，请先完成第 $ref 步或把它一起勾选"
        }
    }
    return null
}
internal fun MissionRun.filesFromEarlierSteps(op:ActionSpec):List<ProducedFile> = op.fromSteps.map{n->
    val item=steps.getOrNull(n-1)
    item?.takeIf{it.state==StepState.OK}?.report?.written
        ?:throw UserIssue("第 $n 步还没有可以使用的文件，已暂停")
}
internal fun Context.verifiedProducts(outputs:List<ProducedFile>):List<OfficeFile>{
    need(outputs.size in 1..fileLimit&&outputs.map{it.uri}.distinct().size==outputs.size,"请选择不同的成品文件")
    return outputs.map{p->
        val data=workFile(p.uri)
        need(data.name==p.label&&p.bytes>0&&p.checksum.size==32,"成品名称或大小改变，请重新选取文件")
        try{verifyResult(p.uri,p.bytes,p.checksum)}
        catch(t:CancellationException){throw t}
        catch(_:Exception){throw UserIssue("成品「${p.label.officeCut(45)}」已改变或无法读取。本步已暂停，请重新选择文件。")}
        data
    }
}
internal suspend fun Context.continueOutput(run:MissionRun,row:WorkStep,folder:android.net.Uri):WorkReceipt{
    val spec=row.spec
    val original=run.input
    if(spec.fromSteps.isEmpty())return publishAction(original,spec,folder)
    val outputs=run.filesFromEarlierSteps(spec)
    val files=withContext(Dispatchers.IO){verifiedProducts(outputs)}
    val items=files.mapIndexed{i,f->WorkExcerpt("f${i+1}",f.name,"",info="来自前一步，已复核")}
    val actual=original.copy(files=files,job=ReviewedWork(original.question,items))
    actual.bound()
    return publishAction(actual,spec.copy(fromSteps=emptyList()),folder)
}

private val sourceNumber=Regex("""第\s*(\d{1,2}(?:\s*[、和及]\s*\d{1,2})*)\s*步""")
private val number=Regex("""\d+""")
/** Interpret only the command. Neither a filename nor the attached text can supply a link. */
internal fun ActionSpec.linkCommand(text:String,prior:List<ActionSpec>):ActionSpec{
    if(!move.canLink||text.hasAny("原文件","原表","原始材料","原材料","原件","分别统计"))return this
    val named=sourceNumber.findAll(text).flatMap{part->number.findAll(part.groupValues[1]).map{it.value.toInt()}}.toList()
    val refs=when{
        named.isNotEmpty()->named
        text.hasAny("全部成品","所有成品","生成的文件","这些成品","所有结果","全部结果","合并表和统计表","合并表与统计表")->
            prior.indices.filter{prior[it].move.producesFile}.map{it+1}.also{need(it.isNotEmpty(),"还没有可供下一步使用的成品")}
        text.hasAny("上一步","这份成品","上个结果","刚生成")||
            move==Move.STATS&&prior.lastOrNull()?.move==Move.MERGE->listOf(prior.size)
        else->emptyList()
    }
    return copy(fromSteps=refs)
}
