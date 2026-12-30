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


import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable data class ReviewTarget(val page:String,val key:String){
    fun usable():Boolean{
        if(page=="lesson")return key.toIntOrNull() in 1..100
        if(page !in setOf("pinnedQuiz","essay","clip"))return false
        return key.matches(Regex("[a-zA-Z0-9]{1,30}(?:[.][0-9]{1,6})?"))
    }
    val title get()=when(page){"essay"->"查看申论作答";"pinnedQuiz"->"回看题目和解析";"clip"->"练这一句";else->"打开英语课"}
}
internal fun Teaching.reviewTarget()=when(purpose){
    Purpose.QUIZ->ReviewTarget("pinnedQuiz",id)
    Purpose.ESSAY->ReviewTarget("essay",id)
    Purpose.ENGLISH->if(id.startsWith("lesson-")||id.startsWith("rewrite-"))ReviewTarget("lesson",id.substringAfter('-'))else ReviewTarget("clip",id)
    else->null
}?.takeIf{it.usable()}
internal fun Teaching.reviewTask(tomorrow:LocalDate=LocalDate.now().plusDays(1)):Task{
    val index=reviewTarget()?:throw UserIssue("当前内容不能关联复习")
    val length=when(purpose){Purpose.QUIZ->5;Purpose.ESSAY->25;else->10}
    val label=if(index.key.startsWith("own"))"自备"+when(purpose){Purpose.ESSAY->"申论";Purpose.ENGLISH->"英语";else->"行测"}+" · 第 "+(index.key.substringAfter('.').toInt()+1)+" 题" else title
    return Task(title=("复习 · "+label).officeCut(96),day=tomorrow.toString(),minute=20*60,duration=length,reviewTarget=index)
}
@Composable internal fun ReviewLink(target:ReviewTarget){
    if(!target.usable())return
    val s=ui
    val removed=target.key.startsWith("own")&&book.personal(target.key)==null
    Line(if(removed)"原题库已移除"else target.title,if(removed)"导入相同题库后可以再练"else "关联的学习内容",R.drawable.ic_book){
        if(removed)s.open("sheets",num=when(target.page){"essay"->WRITING;"clip"->SENTENCE;else->EXERCISE})
        else s.open(target.page,target.key)
    }
}
internal fun Teaching.toMaterial(withAnswer:Boolean,reply:LessonTurn?):String=buildString{
    val input=if(purpose==Purpose.QUIZ&&!withAnswer)text.lineSequence().filterNot{it=="我的选择 "+choice.ifBlank{"未提供"}}.joinToString("\n")else context(withAnswer)
    if(input.substringBefore('\n')!=title)appendLine(title)
    append(input)
    if(reply!=null){
        appendLine();appendLine("最近一轮答疑")
        appendLine(reply.question);append(reply.reply)
    }
}.trim()

@Composable internal fun HomeworkActions(topic:Teaching,last:LessonTurn?){
    val s=ui;val target=topic.reviewTarget()?:return
    val booked=book.tasks.find{it.reviewTarget==target&&!it.done&&(it.until==""||it.until>=dayNow())}
    var show by rememberSaveable(topic.id){mutableStateOf(false)}
    var draft by rememberSaveable(topic.id){mutableStateOf(false)}
    var useAnswer by remember(topic.id,last){mutableStateOf(false)}
    var recipe by rememberSaveable(topic.id){mutableIntStateOf(0)}
    var detail by rememberSaveable(topic.id){mutableStateOf(false)}
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Inline(if(booked==null)"安排复习"else "查看复习待办",icon=R.drawable.ic_calendar){
            if(booked!=null)s.open("task",booked.id)else s.open("edit",task=topic.reviewTask())
        }
        Inline(if(show)"收起整理"else "交给工作助手",icon=R.drawable.ic_file_text){show=!show}
    }
    if(show)SheetNote{
        val jobs=listOf("导出 Word","存入速记","模型整理")
        Txt("只带本次学习材料",bold=true)
        Gap(9);Choices(jobs,recipe){recipe=it}
        if(last!=null&&useAnswer)Hint("所选问答中可能提及你的答案。")
        if(topic.draft.isNotBlank()||topic.choice.isNotEmpty())Flag("附上本次作答",draft){draft=it}
        if(last!=null)Flag("附上最后一轮问答",useAnswer){useAnswer=it}
        val text=topic.toMaterial(draft,if(useAnswer)last else null)
        val model=recipe==2
        val prompt=when(recipe){
            0->"材料导出为Word"
            1->"材料存为速记"
            else->when(topic.purpose){
                Purpose.QUIZ->"把这道题整理成一份 Word 复习卡，写清推理依据、易错点和一道新练习。答案放在最后。"
                Purpose.ESSAY->"根据所附的申论材料提炼关键信息和写作结构，附一份限时练习提纲，整理为 Word。"
                else->"按所附英语材料设计一组职场对话，附中英对照、语气提示和三道填空练习，整理为 Word。"
            }
        }
        Inline((if(detail)"收起"else "核对")+"材料 · "+text.written().digits()+" 字"){detail=!detail}
        if(detail)SelectionContainer{Txt(text,size=15)}
        Hint(if(model)"先在工作助手核对内容和模型，确认后再发送。"else "在本机处理。可在工作助手中调整要求。")
        Gap(9)
        val tooBig=text.length>CLIP_MAX
        if(tooBig)Hint("材料较长，将保留前 ${CLIP_MAX.digits()} 个字符，进入助手后可以编辑。",color=pens.rust)
        Primary("带到工作助手"){
            val w=s.board;val a=w.agent
            fun attach(){
                w.files.clear();a.empty();a.chat.trimContext();a.chat.localOnly=!model
                a.template(prompt,model=model);a.material=text.officeCut(CLIP_MAX)
                s.open("assistant")
            }
            if(a.chat.busy||a.history.any{it.active})s.notify("请先完成或暂停工作助手中的操作")
            else if(a.query!=""||a.carry!=""||a.material!=""||w.files.isNotEmpty()){
                s.confirm("换成本次学习内容？","会替换输入框中的要求和附件选择，已保存文件及最近工作不变。","替换"){attach()}
            }else attach()
        }
    }
}
