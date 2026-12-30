@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.io.File


@Composable fun MistakeList(){
    val s=ui;val b=book
    var term by rememberSaveable{mutableStateOf("")}
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var group by rememberSaveable{mutableStateOf("")}
    val groups=b.errors.map{it.category}.filter{it!=""}.distinct()
    val list=b.errors.filter{m->
        (group==""||group==m.category)&&when(tab){0->!m.mastered;1->!m.mastered&&m.due<=dayNow();2->m.mastered;else->true}&&
        (term==""||listOf(m.title,m.category,m.reason,m.solution,m.detail).any{it.contains(term,true)})
    }.sortedWith(compareBy<Mistake>{it.mastered}.thenBy{it.due}.thenByDescending{it.modified})
    val retry=list.map{it.question}.filter{it!=""}.distinct().take(10)
    BaseList("错题本",actions={Tool(R.drawable.ic_plus,"自录错题"){s.open("mistake")}}){
        item{
            Field(term,"搜索题目、错因或笔记"){term=it}
            Gap();Choices(listOf("待复习","到期","掌握","全部"),tab){tab=it}
            if(groups.isNotEmpty()){
                Gap(7)
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    (listOf("")+groups).forEach{g->Pick(g.ifBlank{"全部题型"},g==group){group=g}}
                }
            }
            Gap()
            if(retry.isNotEmpty())Primary("重做错题 · "+retry.size+" 道"){
                val ok=retry.filter{it in s.r.civil.byQuestion||s.r.shelf.valid(it,b)}
                s.launchDrill("错题重做",ok,0)
            }
            Inline("自录一道错题",icon=R.drawable.ic_plus){s.open("mistake")}
            if(list.isEmpty())Empty("这里还没有符合条件的错题。")
        }
        items(list,key={it.id}){m->
            Line(m.title,listOf(m.category,m.reason.ifBlank{m.detail}.take(55)).joinInfo(),
                value=if(m.mastered)"已掌握" else if(m.due<=dayNow())"到期"else m.due.asDay().cn()){s.open("mistake",m.id)}
        }
    }
}
private val errorSaver=Saver<Mistake,String>({codec.encodeToString(it)},{codec.decodeFromString<Mistake>(it)})
@Composable fun MistakeEdit(d:Dest){
    val s=ui;val b=book;val old=b.errors.byId(d.id)
    val initial=rememberSaveable(stateSaver=errorSaver){mutableStateOf(old?:Mistake())}.value
    var m by rememberSaveable(stateSaver=errorSaver){mutableStateOf(initial)}
    val sBook=rememberShelf()?:return
    val loaded by produceState<QuizItem?>(null,m.question){value=withContext(Dispatchers.IO){runCatching{sBook.quiz(m.question,b)}.getOrNull()}}
    val q=loaded
    var details by rememberSaveable{mutableStateOf(false)}
    fun store(){
        if(m.title.isBlank())return
        val x=m.copy(title=m.title.trim(),category=m.category.trim().ifBlank{"自录"},modified=now())
        s.update{it.copy(errors=it.errors.put(x))}
    }
    fun leave(){
        if(m!=initial)s.confirm("不保存修改？","直接返回将放弃刚才写的内容。","放弃",true){s.back()}else s.back()
    }
    GuardBack(::leave){
        Pad(if(old==null)"自录错题" else "错因与复习",actions={
            if(old!=null)Tool(R.drawable.ic_trash,"从错题本移除",color=pens.rust){
                s.confirm("从错题本移除？","以前的作答记录仍可查看。","移除",true){
                    s.saveAndBack{it.copy(errors=it.errors.dropId(m.id))}
                }
            }
        },bottom={BottomSave("保存记录",m.title.isNotBlank()){val x=m.copy(title=m.title.trim(),category=m.category.trim().ifBlank{"自录"},modified=now())
            s.saveAndBack{it.copy(errors=it.errors.put(x))}
        }}){
            if(q!=null){
                Headline(q.topic);ExercisePrompt(q)
                Gap(12);Primary("保存并重新答题",enabled=m.title.isNotBlank()){
                    store();s.launchDrill("重做 · "+q.topic,listOf(q.id),0,true)
                }
                Inline(if(details)"隐藏解析"else"查看解析"){details=!details}
                if(details){AnswerBoard(q,-1,true);SheetNote{Txt("正确答案 "+choiceLetters[q.key],bold=true);Gap(8);Hint(q.explanation)}}
                if(details)AskTutor(q.teach())
                Rule()
            }else{
                Label("标题");Field(m.title,"哪一道题？"){m=m.copy(title=it)}
                Label("题型");Field(m.category,"例如 资料分析"){m=m.copy(category=it)}
            }
            Label("错因")
            Field(m.reason,"下次先检查什么",multi=true,minLines=2){m=m.copy(reason=it)}
            Label("题干与笔记")
            Field(m.detail,"写下思路、资料页码或题目原文",multi=true,minLines=3){m=m.copy(detail=it)}
            Label("解法")
            Field(m.solution,"可以复用的解题步骤",multi=true,minLines=3){m=m.copy(solution=it)}
            Gap(12);Flag("标记为已掌握",m.mastered){m=m.copy(mastered=it)}
            if(!m.mastered){
                DayChoice("下次复习",m.due,clear=false){m=m.copy(due=it)}
                Choices(listOf("明天","3 天后","7 天后"),-1){i->m=m.copy(due=LocalDate.now().plusDays(listOf(1L,3L,7L)[i]).toString())}
                Gap(10);Hint("到期后会出现在错题本「到期」一栏。行测练习日首页也会提示。")
            }
        }
    }
}

