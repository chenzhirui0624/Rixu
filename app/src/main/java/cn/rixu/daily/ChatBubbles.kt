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


import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

@Composable internal fun ChatSendReview(chat:AssistantChat,review:ChatReview){
    val env=review.env
    val files=review.files
    val linked=env.files.isNotEmpty()
    var expand by remember{mutableStateOf(false)}
    val parts=if(review.omitText)env.shrinkToNames()else env
    val summary=buildList{
        if(linked)add("${env.files.size} 份文件名")
        val letters=parts.job.data.sumOf{it.text.length}
        if(letters>0)add("${letters.digits()} 字材料")
        if(env.tasks.isNotEmpty())add("${env.tasks.size} 条待办")
        if(!review.skipHistory&&env.previous.isNotBlank())add("最近问答")
    }.joinToString("、")
    Question("把材料发给模型？",ok="发送",cancel="返回修改",close=chat::retract,body={
        Txt(review.service.model,size=16,bold=true)
        Hint(review.service.host());Gap(10)
        Txt(if(summary.isEmpty())"只发送这条消息。"else "随消息发送$summary。",size=15)
        if(linked)Hint("不上传原始文件。相同附件在本次对话里可以连续追问。")
        if(files.shortened&&!review.omitText){
            val focus=files.data.map{it.scope}.filter{it.isNotBlank()}.distinct().take(3).joinToString("、")
            Hint((if(focus.isEmpty())"只包含部分正文"else "材料节选 · $focus")+"。可展开查看具体范围。",color=pens.rust)
        }
        if(files.data.any{'\uFFFD' in it.text}&&!review.omitText)Hint("部分文字未能识别，请先对照原文。",color=pens.rust)
        if(files.unreadable.isNotEmpty()&&!review.omitText)Hint(files.unreadable.take(4).joinToString("\n"),color=pens.rust)
        if(linked&&files.data.any{it.id!="draft"&&it.text.isNotBlank()})
            Flag("只发文件名",review.omitText,"适合分类、打包等操作"){review.omitText=it}
        if(env.previous.isNotBlank())Flag("不带上次问答",review.skipHistory,review.reason){review.skipHistory=it}
        Inline(if(expand)"收起"else "查看发送内容",icon=R.drawable.ic_eye){expand=!expand}
        if(expand){
            Rule();Gap()
            Txt(env.question,size=15)
            for(part in parts.job.data){
                Gap();Txt(part.name,size=15,bold=true)
                if(part.text.isNotEmpty()){
                    if(part.scope.isNotEmpty())Hint(part.scope)
                    Txt(part.text,size=14)
                }
            }
            parts.tasks.forEach{Hint(it.publicText())}
            if(!review.skipHistory&&parts.previous.isNotBlank()){Gap();Txt(parts.previous,size=14)}
        }
    },yes=chat::share)
}
private val emphasis=Regex("""\*\*([^*\n]+)\*\*""")
private fun answerStyle(text:String)=buildAnnotatedString{
    for((n,source)in text.lineSequence().withIndex()){
        if(n>0)append('\n')
        val line=source.trimEnd()
        val title=line.startsWith("# ")||line.startsWith("## ")||line.startsWith("### ")
        val body=when{
            title->line.trimStart('#',' ')
            line.startsWith("- ")||line.startsWith("* ")->"•  "+line.drop(2)
            else->line
        }
        if(title)pushStyle(SpanStyle(fontWeight=FontWeight.SemiBold,fontSize=18.sp))
        var at=0
        for(m in emphasis.findAll(body)){
            append(body.substring(at,m.range.first))
            withStyle(SpanStyle(fontWeight=FontWeight.SemiBold)){append(m.groupValues[1])}
            at=m.range.last+1
        }
        append(body.substring(at))
        if(title)pop()
    }
}
@Composable private fun ChatReply(text:String){
    val raw=remember(text){answerStyle(text)}
    SelectionContainer{
        Text(raw,color=pens.ink,fontFamily=readingFont,fontSize=16.sp,lineHeight=26.sp,letterSpacing=0.sp)
    }
}
@Composable private fun ProposalActions(chat:AssistantChat,run:MissionRun,choose:(MissionRun)->Unit){
    val a=chat.a;val s=ui
    val desk=run.steps.filter{it.spec.move.path==Pathway.DESK}
    val pending=desk.filter{it.actionable}
    if(desk.isNotEmpty()){
        Gap()
        Column(Modifier.fillMaxWidth().clip(corner).background(pens.white).border(1.dp,pens.rule,corner).padding(14.dp)){
            val allAdded=desk.all{it.spec.move==Move.TODO}
            for((i,item)in desk.withIndex()){
                if(i!=0){Gap(9);Rule();Gap(9)}
                val spec=item.spec
                Row(verticalAlignment=Alignment.CenterVertically){
                    Glyph(when{
                        item.state==StepState.OK->R.drawable.ic_circle_check
                        spec.move==Move.NOTE->R.drawable.ic_notes
                        spec.move==Move.FOCUS->R.drawable.ic_focus_2
                        else->R.drawable.ic_calendar
                    },18)
                    Space(8);Txt(spec.head(run.input),Modifier.weight(1f),16,bold=true)
                    if(item.state==StepState.OK)Inline("撤回",enabled=!chat.busy){a.undo(run,item)}
                }
                val desc=when{
                    item.state==StepState.REVERTED->"已撤回"
                    !item.enabled->"已跳过"
                    item.state==StepState.OK->item.report?.detail.orEmpty()
                    else->spec.describe(run.input)
                }
                Hint(desc)
                if(item.pending&&spec.body.isNotBlank()){
                    var full by remember(item){mutableStateOf(false)}
                    Txt(if(full)spec.body else spec.body.officeCut(160),size=15)
                    if(spec.body.length>160)Inline(if(full)"收起"else "看全文"){full=!full}
                }
                if(item.issue!="")Hint(item.issue,color=pens.rust)
            }
            if(pending.isNotEmpty()){
                Gap()
                val label=when{
                    run.active->"正在处理"
                    allAdded->if(pending.size==1)"添加待办"else "添加 ${pending.size} 项待办"
                    pending.size==1->pending.first().spec.move.label
                    else->"确认这 ${pending.size} 项"
                }
                Primary(label,enabled=!chat.busy){
                    val confirm=pending.any{it.spec.move in setOf(Move.DONE,Move.SHIFT,Move.FOCUS)||it.spec.body.length>160}
                    if(confirm)s.confirm("确认这次改动？",pending.joinToString("\n\n"){row->
                        listOf(row.spec.head(run.input),row.spec.describe(run.input),row.spec.body).filter{it.isNotBlank()}.joinToString("\n")
                    },"确认"){a.execute(run,deskOnly=true)}
                    else a.execute(run,deskOnly=true)
                }
            }
        }
    }
    for((index,item)in run.steps.withIndex()){
        if(item.spec.move.path==Pathway.PHONE){
            Gap();MissionRow(a,run,index,item,inChat=true)
        }
        if(item.spec.move==Move.GROUP){
            Gap()
            Txt(item.spec.head(run.input),size=16,bold=true)
            Hint(item.report?.detail?:item.spec.describe(run.input))
            if(item.pending)Inline("选择保存文件夹",icon=R.drawable.ic_folder,enabled=!chat.busy){
                if(item.spec.fromSteps.isNotEmpty())chat.advanced(run)else choose(run)
            }
        }
        if(item.issue.isNotBlank()&&item.spec.move.path==Pathway.OUTPUT)Hint(item.issue,color=pens.rust)
    }
    if(run.error.isNotBlank())Hint(run.error,color=pens.rust)
}
@Composable private fun ChatFileCard(chat:AssistantChat,product:ChatFile,save:(ChatFile)->Unit){
    val s=ui;val context=LocalContext.current
    val saved=product.saved
    val kind=product.value.name.substringAfterLast('.').uppercase()
    val ready=product.draft!=null
    val enabled=!chat.busy
    fun open(send:Boolean){
        if(saved==null)return
        try{context.startChecked(saved.showIntent(send))}catch(e:Exception){s.notify(explain(e,"找不到能打开这份文件的应用"))}
    }
    Gap(11)
    Column(Modifier.fillMaxWidth().clip(corner).background(pens.white).border(1.dp,pens.rule,corner).padding(13.dp)){
        Row(Modifier.fillMaxWidth().clip(corner).clickable(enabled=enabled&&(ready||saved!=null)){
            if(ready)chat.preview=product else open(false)
        },verticalAlignment=Alignment.CenterVertically){
            val color=if(kind in setOf("PDF","PPTX"))pens.rust else pens.olive
            Box(Modifier.size(44.dp).background(color.copy(alpha=.1f),RoundedCornerShape(10.dp)),Alignment.Center){
                Glyph(when(kind){
                    "XLSX","CSV"->R.drawable.ic_chart_bar
                    "PDF"->R.drawable.ic_file_type_pdf
                    "ZIP"->R.drawable.ic_folder
                    else->R.drawable.ic_file_text
                },24,color)
            }
            Space(10)
            Column(Modifier.weight(1f)){
                Txt(saved?.label?:product.value.name,size=15,bold=true,lines=2)
                Txt(sizeText(product.value.size)+" · "+when{saved!=null->"已保存并校验";ready->"点开预览";else->"待另存"},size=13,color=pens.soft)
            }
            if(ready)Glyph(R.drawable.ic_chevron_right,18,pens.soft)
        }
        Gap(8);Rule()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
            if(saved==null)Inline("保存文件",icon=R.drawable.ic_file_export,enabled=enabled){save(product)}
            else{
                Inline("打开",icon=R.drawable.ic_external_link){open(false)}
                Inline("分享",icon=R.drawable.ic_send){open(true)}
            }
            if(ready)Inline("接着改",icon=R.drawable.ic_edit,enabled=enabled){chat.takeFile(product)}
        }
    }
}
@Suppress("DEPRECATION")
@Composable internal fun ChatBubbles(chat:AssistantChat,t:ChatTurn,target:ApiLink?,save:(ChatFile)->Unit,choose:(MissionRun)->Unit,retry:()->Unit){
    val clip=LocalClipboardManager.current
    val s=ui
    val run=t.run
    Column(Modifier.fillMaxWidth().padding(top=13.dp,bottom=9.dp)){
        Column(Modifier.fillMaxWidth(.88f).align(Alignment.End),horizontalAlignment=Alignment.End){
            if(t.names.isNotEmpty()){
                Txt(t.names.take(3).joinToString(" · ")+if(t.names.size>3)" 等 ${t.names.size} 份"else "",
                    size=13,color=pens.soft,lines=2,align=androidx.compose.ui.text.style.TextAlign.End)
                Gap(6)
            }
            SelectionContainer{
                Box(Modifier.clip(RoundedCornerShape(19.dp,19.dp,5.dp,19.dp)).background(pens.wash)
                    .padding(horizontal=16.dp,vertical=12.dp)){
                    var all by remember{mutableStateOf(false)}
                    if(t.question.length<=500)Txt(t.question)
                    else Column{
                        Txt(if(all)t.question else t.question.officeCut(285)+"…")
                        Inline(if(all)"收起"else "展开消息"){all=!all}
                    }
                }
            }
        }
        Gap(19)
        if(t.status.isNotEmpty()){
            Row(verticalAlignment=Alignment.CenterVertically){
                if(chat.review?.turn!==t){CircularProgressIndicator(Modifier.size(15.dp),color=pens.olive,strokeWidth=1.6.dp);Space(10)}
                Hint(t.status)
            }
            Gap(8)
        }
        if(t.text.isNotEmpty())ChatReply(t.text)
        if(t.failure.isNotBlank())Hint(t.failure,color=if(t.failure=="已停止")pens.soft else pens.rust)
        if(t.info.isNotBlank()){Gap(9);Hint(t.info,color=pens.rust)}
        if(t.finished&&run!=null&&run.steps.isNotEmpty())ProposalActions(chat,run,choose)
        for(f in t.products)key(f.key){ChatFileCard(chat,f,save)}
        if(t.suggestModel&&target==null){
            Inline("接入模型",icon=R.drawable.ic_cloud,enabled=!chat.busy){
                if(chat.localOnly)chat.toggleLocal()
                aRestore(chat,t)
                s.open("officeApi")
            }
        }
        if(t.finished||t.failure.isNotEmpty()){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                if(t.text.isNotBlank())Tool(R.drawable.ic_copy,"复制回复",Modifier.size(40.dp),pens.soft,size=18){
                    clip.setText(AnnotatedString(t.text));s.notify("已复制回复")
                }
                if(!t.restored){
                    Tool(R.drawable.ic_pencil,"修改消息",Modifier.size(40.dp),pens.soft,size=18,enabled=!chat.busy,click=retry)
                    if(t.failure.isNotEmpty())Inline("重试",icon=R.drawable.ic_refresh,enabled=!chat.busy){
                        chat.send(target,t.question)
                    }
                }
                if(run!=null&&run.steps.isNotEmpty())Inline("详情",color=pens.soft,enabled=!chat.busy){chat.advanced(run)}
                if(t.model.isNotBlank()){Space(6);Txt(t.model,Modifier.widthIn(max=145.dp),12,color=pens.soft,lines=1)}
            }
        }
    }
}
private fun aRestore(chat:AssistantChat,t:ChatTurn){
    if(chat.a.query.isBlank())chat.a.query=t.question
}


@Composable internal fun ChatFilePreview(chat:AssistantChat,f:ChatFile,save:(ChatFile)->Unit){
    val draft=f.draft?:return
    val s=ui
    val grid=draft.type in setOf(OfficeType.XLS,OfficeType.CSV)
    fun close(){chat.preview=null}
    Dialog(onDismissRequest=::close,properties=DialogProperties(usePlatformDefaultWidth=false,securePolicy=SecureFlagPolicy.SecureOn)){
        Column(Modifier.fillMaxSize().background(pens.paper).safeDrawingPadding()){
            Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
                Tool(R.drawable.ic_x,"关闭预览",click=::close)
                Txt(f.value.name,Modifier.weight(1f),17,bold=true,lines=2)
                Inline("编辑"){close();s.board.draft(draft.type,draft.title,draft.text)}
            }
            Rule()
            val pdf=draft.type==OfficeType.PDF
            var paper by rememberSaveable(f.key){mutableStateOf(true)}
            if(pdf)Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
                Hint(if(paper)"PDF 预览"else "正文内容",Modifier.weight(1f))
                Inline(if(paper)"查看正文"else "查看排版"){paper=!paper}
            }
            if(grid)ChatSheetPreview(f,draft.text)
            else if(pdf&&paper)ChatPdfPreview(f)
            else{
                val lines=remember(f){draft.text.lineSequence().flatMap{it.chunked(1500).ifEmpty{listOf("")}.asSequence()}.toList()}
                SelectionContainer(Modifier.fillMaxWidth().weight(1f)){
                    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp)){
                        item{Txt(draft.title,size=23,serif=true);Gap(16)}
                        items(lines){line->
                            val heading=line.trimStart().startsWith("#")
                            Txt(if(heading)line.headingText()else line,Modifier.padding(vertical=4.dp),if(heading)18 else 16,bold=heading)
                        }
                    }
                }
            }
            Rule()
            Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically){
                Inline("接着改",icon=R.drawable.ic_edit){close();chat.takeFile(f)}
                Space()
                Primary(if(f.saved==null)"保存文件"else "再存一份",Modifier.weight(1f)){close();save(f)}
            }
        }
    }
}

