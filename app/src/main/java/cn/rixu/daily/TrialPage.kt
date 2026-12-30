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

import android.os.SystemClock

internal fun Desk.startTrial(title:String,minutes:Int,build:suspend (Book)->List<String>){
    fun begin(){
        work("准备试卷"){
            val old=r.snapshot()
            val ids=withContext(Dispatchers.Default){build(old)}
            val draft=TrialPaper(title=title.officeCut(160),items=ids,limit=minutes*60)
            need(draft.usable(),"请先选择有可用题目的试卷")
            r.commit{b->
                need(b.sheets==old.sheets&&b.trials==old.trials,"试卷有更新，请重新选择")
                b.copy(trials=listOf(draft)+b.trials.filter{it.finished})
            }
            working="";open("trial",draft.id)
        }
    }
    val active=r.books.value?.trials?.firstOrNull{!it.finished}
    if(active!=null)confirm("替换未交卷的练习？","「"+active.title+"」尚未交卷，已答 ${active.entries} 题。开始新试卷会丢弃这份未交卷的作答。","替换",true){begin()}
    else begin()
}
@Composable internal fun MockHome(){
    val s=ui;val b=book;val shelf=rememberShelf()?:return
    val current=b.trials.firstOrNull{!it.finished}
    var size by rememberSaveable{mutableIntStateOf(0)}
    val exams=listOf(30,60,120,135)
    val quantity=exams[size]
    var minutes by rememberSaveable{mutableStateOf("30")}
    val n=minutes.toIntOrNull()?:0
    BaseList("整卷模拟"){
        item{
            if(current!=null){
                Headline("正在进行")
                SheetNote{
                    Txt(current.title,bold=true)
                    Gap(5);Hint("已答 ${current.entries} / ${current.items.size} 题 · 剩余 "+secText(current.left))
                    Gap(12);Primary("继续这份试卷"){s.open("trial",current.id)}
                }
                Gap()
            }
            Label("练习长度","混合六类")
            Choices(exams.map{"$it 题"},size){size=it;minutes=minOf(120,exams[it]).toString()}
            Label("总时长","1 至 300 分钟")
            Field(minutes,"分钟",numeric=true,limit=3){minutes=it.filter(Char::isDigit)}
            Gap(12)
            Hint("练习卷按类别抽题，资料分析每五题共用一份材料。可跳题、标记、中途离开。交卷后看分项统计和逐题解析。")
            Gap(8);Hint("每题按一题计数，未答计入错题。题型比例与成绩只用于自测。")
            Gap(14)
            Primary("开始 $quantity 题模拟",enabled=n in 1..300){
                s.startTrial("行测模拟 · $quantity 题",n){QuestionPicker(shelf,it).paper(quantity)}
            }
            Gap(12)
            Label("已交试卷")
            if(b.trials.none{it.finished})Empty("交卷后会把结果和答题卡保存在这里。")
        }
        items(b.trials.filter{it.finished},key={it.id}){t->
            Line(t.title,t.submitted.stamp()+" · 用时 "+secText(t.seconds),R.drawable.ic_file_check,value="${t.solved} / ${t.items.size}"){
                s.open("trial",t.id)
            }
        }
    }
}
@Composable internal fun TrialPage(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    val trial=b.trials.byId(d.id)
    when{
        trial==null->Pad("整卷模拟"){Hint("这份试卷已移除。")}
        trial.finished->TrialReport(trial,b,bank)
        else->TrialInProgress(trial,bank)
    }
}
@Composable private fun TrialInProgress(saved:TrialPaper,bank:StudyShelf){
    val s=ui
    var run by remember(saved.id){mutableStateOf(saved)}
    var paused by rememberSaveable{mutableStateOf(false)}
    var card by rememberSaveable{mutableStateOf(false)}
    var closing by remember{mutableStateOf(false)}
    var failure by remember{mutableStateOf("")}
    val playing=s.active&&!paused&&!closing&&failure.isBlank()
    fun save(){
        val copy=run
        s.update{it.savePaper(copy)}
    }
    fun grade(){
        if(closing)return
        closing=true
        val ready=run
        failure=""
        if(ready.left==0)s.check=null
        s.work("核对 ${ready.items.size} 道题"){
            try{
                val initial=s.r.snapshot()
                val qs=withContext(Dispatchers.IO){
                    ready.items.map{bank.quiz(it,initial)?:throw UserIssue("试卷包含无法定位的题目，请检查对应的自备题库。")}
                }
                s.r.commit{it.grade(ready,qs)}
            }catch(t:Exception){
                if(t is CancellationException)throw t
                failure=explain(t,"未能提交，请检查试卷后重试")
                closing=false
            }
        }
    }
    fun ask(){
        val pending=run.items.size-run.entries
        s.confirm("确认交卷？","已答 ${run.entries} 题，标记 ${run.flags.size} 题。"+
            (if(pending>0)"还有 $pending 题没答，会计入错题。"else "")+"交卷后可以逐题查看解析。","交卷"){
            if(!closing)grade()
        }
    }
    fun jump(index:Int){if(index in run.items.indices){run=run.copy(cursor=index);card=false;save()}}
    DisposableEffect(Unit){onDispose{save()}}
    LaunchedEffect(playing){
        if(!playing){save();return@LaunchedEffect}
        var base=SystemClock.elapsedRealtime()
        while(run.left>0){
            delay(190)
            val gap=((SystemClock.elapsedRealtime()-base)/1000L).toInt()
            if(gap>0){
                run=run.tick(gap);base+=gap*1000L
                if(run.seconds%4==0||run.left==0)save()
            }
        }
        if(!closing)grade()
    }
    GuardBack({if(!closing){save();s.back()}}){
        key(if(card)-1 else run.cursor,paused){
            Pad(if(card)"答题卡"else "第 ${run.cursor+1} / ${run.items.size} 题",actions={
                Txt(secText(run.left),size=16,bold=true,color=if(run.left<60)pens.rust else pens.olive)
                Tool(if(paused)R.drawable.ic_player_play else R.drawable.ic_player_pause,if(paused)"继续计时"else "暂停计时"){paused=!paused}
                Tool(R.drawable.ic_layout_list,if(card)"回到题目"else "答题卡"){card=!card}
            },bottom={
                if(!closing&&!paused&&failure==""){
                    Rule()
                    Row(Modifier.fillMaxWidth().padding(14.dp,10.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        if(card){
                            Primary("回到题目",Modifier.weight(1f),outline=true){card=false}
                            Primary("去交卷",Modifier.weight(1f)){ask()}
                        }else{
                            Primary("上一题",Modifier.weight(1f),outline=true,enabled=run.cursor>0){jump(run.cursor-1)}
                            Primary(if(run.cursor==run.items.lastIndex)"去交卷"else "下一题",Modifier.weight(1f)){
                                if(run.cursor==run.items.lastIndex)card=true else jump(run.cursor+1)
                            }
                        }
                    }
                }
            }){
                if(failure!=""){Hint(failure,color=pens.rust);Gap();Primary("再试一次"){grade()};return@Pad}
                if(paused){
                    Gap(45);Headline("计时已暂停");Hint("返回时会保存答题进度。")
                    Gap();Primary("继续计时"){paused=false};return@Pad
                }
                if(card){
                    Label("已答 ${run.entries} / ${run.items.size}","标记 ${run.flags.size} 题")
                    Hint("深色为已答，方框标出待检查的题。点题号可以跳转。")
                    Gap(15);NumberCard(run,emptyMap(),::jump)
                    Gap(12)
                    val next=run.answers.indexOf(-1)
                    if(next>=0)Line("下一道没答的题","第 ${next+1} 题",R.drawable.ic_corner_down_right){jump(next)}
                    run.flags.minOrNull()?.let{Line("从第一处标记开始检查","第 ${it+1} 题",R.drawable.ic_flag){jump(it)}}
                }else{
                    val pos=run.cursor
                    WithQuiz(run.items[pos]){q->
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Txt(q.section,Modifier.weight(1f),15,pens.olive,bold=true)
                            PinQuiz(q)
                            Inline(if(pos in run.flags)"取消标记"else "标记",color=if(pos in run.flags)pens.rust else pens.olive,icon=R.drawable.ic_flag){
                                run=run.flag();save()
                            }
                        }
                        Gap(9);ExercisePrompt(q);Gap(13)
                        AnswerBoard(q,run.answers[pos]){pick->run=run.pick(if(run.answers[pos]==pick)-1 else pick);save()}
                        Hint("再次点已选项可取消。解答在交卷后显示。")
                        Inline("查看答题卡并交卷",icon=R.drawable.ic_list_check){card=true}
                    }
                }
            }
        }
    }
}
@Composable private fun NumberCard(run:TrialPaper,results:Map<String,Attempt>,go:(Int)->Unit){
    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        run.items.forEachIndexed{i,id->
            val result=results[id]
            val chosen=run.answers[i]!=-1
            val marked=i in run.flags
            val bg=when{
                result!=null&&!result.correct->pens.blush
                chosen->pens.olive
                else->pens.white
            }
            val color=when{
                result!=null&&!result.correct->pens.rust
                chosen->pens.paper
                else->pens.soft
            }
            val state=when{
                result!=null&&result.correct->"正确"
                result!=null&&!chosen->"未答"
                result!=null->"答错"
                chosen->"已答"
                else->"未答"
            }
            Box(Modifier.size(45.dp).clip(corner).background(bg)
                .border(if(marked)2.5.dp else 1.dp,if(marked)pens.rust else if(!chosen)pens.rule else bg,corner)
                .semantics{contentDescription="第 ${i+1} 题，$state"+if(marked)"，已标记"else ""}
                .clickable(role=Role.Button){go(i)},contentAlignment=Alignment.Center){
                Txt((i+1).toString(),size=14,color=color,bold=marked)
            }
        }
    }
}
@Composable private fun TrialReport(run:TrialPaper,b:Book,bank:StudyShelf){
    val s=ui
    val marks=remember(b.attempts,run.id){b.attempts.filter{it.drill==run.id}.associateBy{it.question}}
    val wrong=run.items.filter{marks[it]?.correct==false&&bank.valid(it,b)}
    Pad("模拟小结"){
        SheetNote{
            Txt(run.title,bold=true)
            Gap(6);Txt("${run.solved} / ${run.items.size} 正确",size=24,serif=true)
            Gap(5);Hint("用时 "+secText(run.seconds)+" · 标记 ${run.flags.size} 题 · 未答 ${run.items.size-run.entries} 题")
        }
        if(wrong.isNotEmpty()){
            Gap(12);Primary("重做错题 · ${minOf(30,wrong.size)} 题"){s.launchDrill("模拟错题",wrong.take(30),0)}
        }
        Label("分项表现")
        run.items.groupBy{bank.section(it)?:b.personal(it)?.title?:"自备题库"}.forEach{(key,items)->
            val results=items.mapNotNull{marks[it]}
            Line(key,results.scoreText(),arrow=false)
        }
        Label("逐题回看")
        Hint("绿色为正确，浅红为错题和未答题。点击题号查看解析，也可以在题下追问。")
        Gap(14);NumberCard(run,marks){i->
            marks[run.items[i]]?.let{s.open("explain",it.id)}?:s.notify("这道题的记录已移除")
        }
        Gap(18);Primary("回到模拟练习",outline=true){s.back()}
    }
}
