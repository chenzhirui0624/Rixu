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


import android.os.SystemClock
import kotlin.math.roundToInt

@Composable fun rememberCivil():CivilCourse?{
    val s=ui
    val c by produceState<CivilCourse?>(null){value=withContext(Dispatchers.IO){s.r.civil}}
    if(c==null)Box(Modifier.fillMaxSize(),Alignment.Center){CircularProgressIndicator()}
    return c
}
fun Desk.launchDrill(title:String,ids:List<String>,limit:Int,replace:Boolean=false){
    if(ids.isEmpty()){notify("没有需要练习的题目");return}
    fun begin(){
        work("准备练习"){
            r.commit{it.beginDrill(title,ids,limit)}
            working=""
            if(replace)swap("drill")else open("drill")
        }
    }
    if(r.books.value?.drills?.any{!it.done()}==true)
        confirm("开始新一组？","会结束上次未完成的练习，已作答的成绩和错题仍会保留。","开始"){begin()}
    else begin()
}
@Composable private fun DrillSummary(b:Book,bank:StudyShelf,session:Drill){
    val s=ui
    val rows=b.attempts.filter{it.drill==session.id}
    val wrong=rows.filter{!it.correct}.map{it.question}.distinct()
    Pad("练习小结"){
        Headline(session.title)
        SheetNote{
            Txt(rows.scoreText(),bold=true)
            Gap(5);Hint("总用时 "+secText(rows.sumOf{it.seconds})+" · 超时未答 "+rows.count{it.mark<0}+" 道")
        }
        Gap()
        if(wrong.isNotEmpty())Primary("再练错题 · "+wrong.size+" 道"){s.launchDrill("错题重做",wrong,session.limit,true)}
        else Txt("全部答对了。",color=pens.olive)
        Inline("返回分项练习",icon=R.drawable.ic_arrow_left){s.back()}
        Label("按题查看")
        rows.forEach{row->
            Line(bank.shortTitle(row.question,b),(bank.section(row.question)?:"自备题库")+" · "+row.seconds+" 秒",value=if(row.correct)"正确"else if(row.mark<0)"超时"else"答错",
                icon=if(row.correct)R.drawable.ic_circle_check else R.drawable.ic_history){s.open("explain",row.id)}
        }
    }
}
@Composable fun DrillPage(){
    val s=ui;val b=book
    val bank=rememberShelf()?:return
    val session=b.drills.firstOrNull()
    if(session==null){Pad("行测"){Hint("本组已结束。")};return}
    if(session.done()){DrillSummary(b,bank,session);return}
    key(session.id,session.step){WithQuiz(session.current().orEmpty()){q->PracticeOne(q,session)}}
}
@Composable private fun PracticeOne(q:QuizItem,r:Drill){
    val s=ui;val b=book
    var seconds by rememberSaveable{mutableIntStateOf(r.seconds)}
    var picked by rememberSaveable{mutableIntStateOf(r.picked)}
    var pause by rememberSaveable{mutableStateOf(false)}
    val active=s.active&&!r.answered&&!pause
    fun saveProgress(){
        val position=seconds
        val choice=picked
        s.update{state->
            val m=state.drills.firstOrNull()
            if(m==null||m.id!=r.id||m.step!=r.step||m.answered)state else
                state.copy(drills=listOf(m.copy(picked=choice,seconds=position)))
        }
    }
    fun submit(timeout:Boolean=false){
        val n=if(timeout&&picked<0)-1 else picked
        val elapsed=seconds
        s.update{it.mark(r,q,n,elapsed)}
    }
    DisposableEffect(Unit){onDispose{if(!r.answered)saveProgress()}}
    LaunchedEffect(active){
        if(active){
            val start=SystemClock.elapsedRealtime()-seconds*1000L
            while(seconds<86400&&(r.limit==0||seconds<r.limit)){
                delay(180)
                val n=((SystemClock.elapsedRealtime()-start)/1000).toInt().coerceIn(0,if(r.limit==0)86400 else r.limit)
                if(seconds!=n){
                    seconds=n
                    if(n%5==0)saveProgress()
                }
            }
            if(r.limit>0)submit(true)
        }else if(!r.answered)saveProgress()
    }
    GuardBack({saveProgress();s.back()}){
        Pad(q.section,actions={
            Txt("${r.step+1} / ${r.ids.size}",size=15,color=pens.soft)
            PinQuiz(q)
            if(!r.answered)Tool(if(pause)R.drawable.ic_player_play else R.drawable.ic_player_pause,if(pause)"继续答题"else"暂停答题"){pause=!pause}
        },bottom={
            if(!pause)BottomSave(if(!r.answered)"确认作答"else if(r.step==r.ids.lastIndex)"查看小结"else"下一题",r.answered||picked!=-1){
                if(r.answered)s.update{if(it.drills.firstOrNull()==r)it.copy(drills=listOf(r.next()))else it}
                else submit()
            }
        }){
            Row(verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_clock,18);Space(7)
                Txt(if(r.answered||r.limit==0)"已用 "+secText(seconds) else "剩余 "+secText((r.limit-seconds).coerceAtLeast(0)),size=15,
                    color=if(r.limit>0&&!r.answered&&r.limit-seconds<=10)pens.rust else pens.olive)
                Spacer(Modifier.weight(1f));Hint(if(q.id.startsWith("own"))"自备题库"else "原创练习")
            }
            if(pause){Gap(50);Primary("继续答题"){pause=false};return@Pad}
            Gap(15)
            if(r.answered)ResultBlock(q,r.picked,r.seconds)
            else{
                ExercisePrompt(q);Gap(12)
                AnswerBoard(q,picked){picked=it;saveProgress()}
                if(r.limit>0)Hint("时间到时自动提交已选项，未选记为超时。返回会保存本组进度。")
            }
        }
    }
}
@Composable internal fun ResultBlock(q:QuizItem,pick:Int,seconds:Int){
    val s=ui;val b=book
    val correct=q.key==pick
    val m=b.errors.firstOrNull{it.question==q.id}
    SheetNote{
        Txt((if(correct)"答对了" else if(pick== -2)"收藏回顾" else if(pick<0)"未作答"else "再想一想")+"   ·   正确答案 "+choiceLetters[q.key],size=18,color=if(correct)pens.olive else pens.rust,bold=true)
        if(pick!= -2)Hint("用时 $seconds 秒"+if(pick in 0..3)"  ·  你的选择 "+choiceLetters[pick] else "")
    }
    Gap(12);ExercisePrompt(q);Gap(12);AnswerBoard(q,pick,true)
    Label("解析");Txt(q.explanation)
    if(q.trap.isNotBlank()){Label("容易错在哪儿");Txt(q.trap)}
    AskTutor(q.teach(pick))
    if(q.cite.isNotEmpty()){
        if(q.id.matches(Regex("q[0-9]+"))){
            val law=q.cite.startsWith("宪法")
            Line(if(law)"《中华人民共和国宪法》（2018年修正）" else "党的二十大报告（2022年）",q.cite,R.drawable.ic_external_link){
                s.link(if(law)constURL else reportURL)
            }
        }else{
            val url=q.source()
            if(url!=null)Line(q.cite,"查阅原文",R.drawable.ic_external_link){s.link(url)}else{Gap(7);Hint(q.cite)}
        }
    }
    Gap(12)
    if(m!=null){
        Line("查看错因笔记",if(m.mastered)"已掌握"else "下次复习 "+m.due,R.drawable.ic_edit){s.open("mistake",m.id)}
        if(correct&&!m.mastered)Inline("标记已掌握",icon=R.drawable.ic_circle_check){
            s.update{it.copy(errors=it.errors.edit(m.id){e->e.copy(mastered=true,modified=now())})}
        }
    }else Inline("加入错题本",icon=R.drawable.ic_bookmark){
        s.update{v->if(v.errors.any{it.question==q.id})v else v.copy(errors=v.errors+Mistake(question=q.id,title=q.topic,category=q.section,solution=q.explanation,reason=q.trap))}
    }
}
@Composable fun AttemptPage(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    if(d.name=="explain"||d.name=="pinnedQuiz"){
        val a=b.attempts.byId(d.id)
        val id=if(d.name=="explain")a?.question.orEmpty()else d.id
        WithQuiz(id){q->
            Pad("题目回顾",actions={PinQuiz(q)}){
                if(a==null){
                    Primary("重做这道题"){s.launchDrill("收藏复练",listOf(q.id),0,true)}
                    Gap()
                }
                ResultBlock(q,a?.mark?:-2,a?.seconds?:0)
            }
        }
    }else{
        val rows=b.attempts.asReversed()
        BaseList("答题记录"){
            item{Label("累计 "+rows.size+" 次");Hint(rows.scoreText());Gap(12)}
            items(rows,key={it.id}){a->
                Line(bank.shortTitle(a.question,b),a.time.stamp()+" · "+a.seconds+" 秒",value=if(a.correct)"答对"else if(a.mark<0)"超时"else "答错"){
                    s.open("explain",a.id)
                }
            }
        }
    }
}

