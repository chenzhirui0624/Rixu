@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package cn.rixu.daily

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

/** A record is a readable draft, never a replayable instruction, file grant or token. */
internal fun MissionRun.summaryText(titles:Boolean,paths:Boolean,briefs:Boolean):String=buildString{
    appendLine("工作记录　"+input.shortTime)
    if(titles)appendLine(input.question.officeCut(800))
    if(briefs&&brief.isNotBlank()){appendLine();appendLine(brief)}
    if(ask.isNotBlank()&&briefs)appendLine(ask)
    if(steps.isNotEmpty()){
        appendLine()
        for((i,row)in steps.withIndex()){
            val item=row.spec
            val action=item.move.label
            val state=if(!row.enabled)"未勾选"else row.state.label
            append("${i+1}.　$action　·　$state")
            if(titles&&item.title.isNotBlank()&&item.title!=action&&item.move!=Move.REPLACE)append("　"+item.title)
            if(item.fromSteps.isNotEmpty())append("　（用第 "+item.fromSteps.joinToString("、")+" 步的成品）")
            appendLine()
            if(paths)row.report?.written?.let{appendLine("　　"+it.label.officeCut(240))}
        }
        if(opened>0)appendLine("“已交给系统”表示已打开外部功能，实际完成情况以接收应用为准。")
    }
}.trim()

@Composable internal fun WorkReceiptNote(run:MissionRun){
    val s=ui
    var show by remember{mutableStateOf(false)}
    Inline("写一份工作记录",icon=R.drawable.ic_notes){show=true}
    if(!show)return
    var titles by remember{mutableStateOf(false)}
    var files by remember{mutableStateOf(false)}
    var replies by remember{mutableStateOf(false)}
    val body=run.summaryText(titles,files,replies)
    Question("工作记录","先核对内容，再到速记编辑和保存。默认仅记录时间、操作和状态。","去编辑",
        close={show=false},body={
            Flag("写入要求和步骤标题",titles){titles=it}
            if(run.steps.any{it.report?.written!=null})Flag("写入成品文件名",files){files=it}
            if(!run.local&&(run.brief.isNotEmpty()||run.ask.isNotEmpty()))Flag("写入模型答复",replies){replies=it}
            Rule();Gap(12);Txt(body,size=14)
        }){
        show=false
        s.open("note",text=body)
    }
}
@Composable internal fun ReuseProducts(outputs:List<ProducedFile>){
    val s=ui
    var open by remember{mutableStateOf(false)}
    Inline("用成品接着做",icon=R.drawable.ic_wand){open=true}
    if(!open)return
    var chosen by remember(outputs){mutableStateOf(outputs.indices.toList())}
    val selected=outputs.filterIndexed{i,_->i in chosen}
    val exts=selected.map{it.label.substringAfterLast('.',"").lowercase()}
    val choices=buildList{
        add("自己写要求" to "")
        if(exts.isNotEmpty()&&exts.all{it in setOf("csv","xlsx","tsv")})add("统计各列" to "分列统计")
        if(exts.isNotEmpty()&&exts.all{it in setOf("docx","pptx","txt","md","xlsx","csv","tsv")}){
            add("提取为 PDF" to "提取文字转成PDF")
            add("整理要点" to "提取要点写入Word")
        }
        add("打包" to "打包所选文件")
        add("交给模型" to "")
    }
    var task by remember{mutableStateOf("自己写要求")}
    val option=choices.firstOrNull{it.first==task}?:choices.first()
    Question("已生成的文件","将用勾选的成品替换输入区里的草稿和附件。只带入文件，不会自动执行或上传。已生成的计划仍会保留。","带到助手",
        enabled=selected.isNotEmpty(),close={open=false},body={
            outputs.forEachIndexed{i,f->
                Flag(f.label,i in chosen,sizeText(f.bytes)){
                    chosen=if(it)(chosen+i).distinct()else chosen-i
                    task="自己写要求"
                }
            }
            Label("下一步")
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                choices.forEach{(title,_)->Pick(title,title==option.first){task=title}}
            }
            Gap(10)
            if(option.first=="交给模型")Hint("默认只带入文件名，需提供正文时请在发送前另行勾选。")
            if(option.first=="提取为 PDF")Hint("提取文字重新排版，不保留原来文档中的版式和插图。")
        }){
        open=false
        s.board.agent.continueWith(selected,option.second,option.first=="交给模型")
    }
}
