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


@Composable fun StudyHome(){
    val s=ui;val b=book;val c=s.course
    val l=c.next(b);val p=b.progress(l)
    val done=b.practice.count{it.finished}
    val due=b.words.count{it.due<=dayNow()}
    val errors=b.errors.count{!it.mastered}
    val prefs=b.config
    val examLabel=if(prefs.examDate=="")"未设日期" else {
        val n=ChronoUnit.DAYS.between(LocalDate.now(),prefs.examDate.asDay())
        when{n==0L->"就在今天";n>0->"还有 $n 天";else->"日期已过"}
    }
    Pad("学习",false,actions={
        Tool(R.drawable.ic_search,"全局搜索"){s.open("search")}
        Tool(R.drawable.ic_calendar_week,"安排练习日"){s.open("schedule")}
    }){
        Headline("职场英语","$done / 100"){
            Inline("全部课程",icon=R.drawable.ic_books){s.open("english")}
        }
        Gap(4)
        SheetNote{
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Hint("第 ${l.no} 课 · "+l.topic)
                    Gap(2);Txt(l.title,size=21,serif=true)
                }
                val playing=s.audio.current?.id==l.id&&!s.audio.paused
                Tool(if(playing)R.drawable.ic_player_pause else R.drawable.ic_player_play,if(playing)"暂停"else"试听",
                    Modifier.background(pens.white,CircleShape),size=25){
                    if(s.audio.current?.id==l.id)s.audio.pause()else s.audio.play(l,p.line,Listen.ALL)
                }
            }
            Gap(13)
            Primary(when{p.finished->"重新练习";p.changed==0L->"开始今天的对话";else->"继续"+stepNames.getOrElse(p.step){"听写"}+" · 第 ${p.line.coerceAtMost(2)+1} 句"}){
                s.open("lesson",l.id)
            }
        }
        Gap(12)
        val clipTotal by produceState<Int?>(null){value=withContext(Dispatchers.IO){runCatching{s.r.shelf.eCount}.getOrNull()}}
        Line("双语句库",clipTotal?.let{"100 组职场对话 · 共 ${it.digits()} 句"}?:"听对话、分角色练习和译写",R.drawable.ic_language){s.open("clips")}
        Line("英汉词典","中英文检索，点词听发音",R.drawable.ic_book_2){s.open("dictionary")}
        Line("生词与句子","${b.words.size} 条收藏",R.drawable.ic_bookmark,value=if(due>0)"$due 条待复习"else ""){s.open("words")}
        Line("听写错句",icon=R.drawable.ic_headphones,value="${b.practice.sumOf{it.mistakes.size}+b.phraseHistory.count{it.missed()}} 句"){s.open("missed")}
        Gap(18)
        Headline("考公练习"){Inline("计划",icon=R.drawable.ic_calendar){s.open("schedule")}}
        Hint(prefs.exam+" · "+examLabel+" · 每个练习日 ${prefs.examMins} 分钟")
        Gap(7)
        val titles by produceState<Pair<Int,Int>?>(null){value=withContext(Dispatchers.IO){runCatching{s.r.shelf.let{it.qCount to it.wCount}}.getOrNull()}}
        Line("行测分项",titles?.let{"6 个类别 · ${it.first.digits()} 道内置练习"}?:"专项、整卷和答题记录",R.drawable.ic_list_check){s.open("exam")}
        Line("申论练习",titles?.let{"${it.second.digits()} 个写作任务 · 可对照修改稿"}?:"材料、作答和修改稿",R.drawable.ic_writing){s.open("essays")}
        Line("错题本",icon=R.drawable.ic_history,value=if(errors>0)"$errors 道未掌握"else""){s.open("mistakes")}
        Line("自备题库","行测、申论和双语句库",R.drawable.ic_file_import,value="${b.sheets.size} 份"){s.open("sheets")}
        Line("备考资料夹","导入资料，定位到阅读页",R.drawable.ic_folder,value="${b.resources.size} 份"){s.open("resources")}
        Gap(16);Line("学习计划",icon=R.drawable.ic_adjustments_horizontal){s.open("schedule")}
        Line("学习计时",icon=R.drawable.ic_focus_2){s.open("focus",text="学习")}
    }
}
val stepNames=listOf("盲听","听写","精读","改写")
fun Practice.label()=when{
    finished->"练完"
    checked.isNotEmpty()->"听写 ${checked.size}/3"
    heard.isNotEmpty()->"听过 ${heard.size}/3"
    changed>0L->"进行中"
    else->""
}
@Composable fun EnglishList(d:Dest){
    val s=ui;val b=book;val course=s.course
    val missed=d.name=="missed"
    var topic by rememberSaveable{mutableStateOf(if(missed)""else b.config.studyTopic)}
    var keyword by rememberSaveable{mutableStateOf("")}
    var filter by rememberSaveable{mutableIntStateOf(0)}
    val list=course.lessons.filter{l->
        val p=b.practice.byId(l.id)
        (!missed||p?.mistakes?.isNotEmpty()==true)&&(topic==""||l.topic==topic)&&
            (when(filter){1->p?.finished!=true;2->p?.changed!=null&&p.finished==false;3->p?.finished==true;else->true})&&
            (keyword==""||listOf(l.topic,l.title,l.phrase,l.gloss,l.lines.joinToString(),l.translations.joinToString()).any{it.contains(keyword,true)})
    }
    BaseList(if(missed)"听写错句"else"职场英语",actions={
        Tool(R.drawable.ic_book_2,"查词"){s.open("dictionary")}
        Tool(R.drawable.ic_adjustments_horizontal,"播放偏好"){s.open("speech")}
    }){
        if(!missed)item{
            Line("双语句库","更多职场情境、角色练习和听写",R.drawable.ic_language){s.open("clips")}
            Gap(7)
            Field(keyword,"搜话题、英文原句或中文意思"){keyword=it};Gap(13)
            Choices(listOf("全部")+course.topics,course.topics.indexOf(topic)+1){topic=course.topics.getOrNull(it-1).orEmpty()}
            if(topic!=b.config.studyTopic)Inline(if(topic=="")"按全部课程安排每天的学习"else "优先练「$topic」",icon=R.drawable.ic_pin){
                val chosen=topic;s.config{it.copy(studyTopic=chosen)}
            }else if(topic!=""){Gap(6);Hint("首页会优先显示这个话题")}
            Gap(13);Choices(listOf("所有进度","未完成","进行中","已练完"),filter){filter=it}
            Gap();Hint("共 ${list.size} 课 · 每课 3 句和一个改写情境");Gap(5)
        }
        if(missed)item{
            Line("句库错句","职场对话和拓展练习",R.drawable.ic_language,value="${b.phraseHistory.count{it.missed()}} 句"){s.open("clipReview")}
            Gap();Hint("基础课答错的句子会留在这里，重新听写正确后移出。")
        }
        if(list.isEmpty())item{Empty(if(missed)"没有需要重听的错句。"else "没有符合条件的对话。")}
        items(list,key={it.id}){l->
            val p=b.progress(l)
            if(missed){
                p.mistakes.sorted().filter{it in 0..2}.forEach{i->
                    Line("第 ${l.no} 课 · "+l.title+" · 第 ${i+1} 句",l.chinese(i),R.drawable.ic_headphones){
                        s.open("lesson",l.id,text="retry",num=i)
                    }
                }
            }else Line(l.no.toString().padStart(2,'0')+"    "+l.title,l.topic+" · "+l.phrase,value=p.label()){
                s.open("lesson",l.id)
            }
        }
    }
}
@Composable fun SpeechSettings(){
    val s=ui;val p=book.config
    Pad("语音和听写"){
        Label("朗读速度")
        SpeedChoices()
        Label("每句之间停一停")
        val delays=listOf(0,500,900,1500,2500,4000)
        ChoiceGrid(listOf("不停","0.5 秒","0.9 秒","1.5 秒","2.5 秒","4 秒"),delays.indexOf(p.pauseMs)){n->s.config{it.copy(pauseMs=delays[n])}}
        Gap(16)
        Flag("严格听写",p.strict,"开启后对照大小写和标点。默认按词比较，忽略大小写和句末标点。"){on->s.config{it.copy(strict=on)}}
        Gap(13);Label("离线语音")
        Hint("100 节基础课、改写参考句、722 个课内词和 100 组职场情境对话自带发音。跟读无需开启麦克风。")
        Line("句库扩展语音","管理拓展例句的离线朗读",R.drawable.ic_headphones){s.open("voiceShelf")}
        Gap()
        Primary("试听课内对话",icon=R.drawable.ic_headphones){s.audio.play(s.course.lesson("21"),0,Listen.ALL)}
        Inline("试听手机的英语语音",icon=R.drawable.ic_volume){s.audio.word("Could we set up a quick chat for Friday afternoon?",s.course)}
        Inline("打开系统语音设置",icon=R.drawable.ic_settings){
            runCatching{s.app.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}
                .onFailure{s.notify("请在手机设置中搜索「文字转语音」")}
        }
    }
}
@Composable fun SpeedChoices(){
    val s=ui;val p=book.config
    val speeds=listOf(.65f,.8f,1f,1.15f,1.35f)
    Choices(listOf("0.65×","0.8×","1×","1.15×","1.35×"),speeds.indexOf(p.playSpeed)){n->
        s.audio.speed(speeds[n]);s.config{it.copy(playSpeed=speeds[n])}
    }
}
@Composable private fun Transport(l:Lesson,index:Int,playIdx:(Int)->Unit){
    val s=ui;val a=s.audio;val track=a.current
    val active=track?.id==l.id
    val pos=if(active&&track!!.line in 0..2)track.line else index
    var mode by rememberSaveable(l.id){mutableIntStateOf(0)}
    var settings by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(a.current,a.style){if(active)mode=if(a.style==Listen.REPEAT)1 else 0}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
        Tool(R.drawable.ic_player_skip_back,"上一句",enabled=pos>0){
            val n=pos-1;playIdx(n);a.play(l,n,if(mode==1)Listen.REPEAT else Listen.SINGLE)
        }
        Tool(if(active&&!a.paused)R.drawable.ic_player_pause else R.drawable.ic_player_play,if(active&&!a.paused)"暂停"else"播放此句",
            Modifier.size(53.dp).background(pens.olive,CircleShape),color=pens.paper,size=25){
            if(active)a.pause()else a.play(l,index,if(mode==1)Listen.REPEAT else Listen.SINGLE)
        }
        Tool(R.drawable.ic_player_skip_forward,"下一句",enabled=pos<2){
            val n=pos+1;playIdx(n);a.play(l,n,if(mode==1)Listen.REPEAT else Listen.SINGLE)
        }
        Tool(R.drawable.ic_repeat_once,if(mode==1)"关闭循环" else "单句循环",
            Modifier.then(if(mode==1)Modifier.background(pens.wash,CircleShape)else Modifier),color=if(mode==1)pens.rust else pens.olive){
            mode=1-mode
            if(mode==1)a.play(l,pos,Listen.REPEAT)else a.stop()
        }
        Inline(book.config.playSpeed.toString()+"×",icon=R.drawable.ic_chevron_down){settings=!settings}
    }
    if(settings){
        Gap(8);SpeedChoices()
        Inline("句间停顿和听写偏好",icon=R.drawable.ic_settings_2){s.open("speech")}
    }
    if(active||mode!=0){
        val state=when{a.paused->"已暂停";a.style==Listen.REPEAT&&active->"单句循环";a.style==Listen.CYCLE&&active->"整段循环";active->"正在朗读";else->"单句循环已选"}
        Row(verticalAlignment=Alignment.CenterVertically){
            Hint("$state · 第 ${pos+1} 句",Modifier.weight(1f));Inline("停止",icon=R.drawable.ic_player_stop){mode=0;a.stop()}
        }
    }
}
@Composable fun LessonPage(d:Dest){
    val s=ui;val b=book;val a=s.audio;val l=s.course.lesson(d.id)
    val p=b.progress(l)
    var step by rememberSaveable{mutableIntStateOf(when(d.text){"retry"->1;"read"->2;else->p.step.coerceIn(0,3)})}
    var line by rememberSaveable{mutableIntStateOf(if(d.text in listOf("retry","read"))d.num.coerceIn(0,2)else p.line.coerceIn(0,2))}
    var showListen by rememberSaveable{mutableStateOf(false)}
    var reveal by rememberSaveable{mutableStateOf(p.selfRated!="")}
    var rewrite by rememberSaveable{mutableStateOf(p.rewrite)}
    fun answerAt(i:Int)=if(d.text=="retry"&&i==d.num&&i in p.checked)""else p.answers[i].orEmpty()
    var answer0 by rememberSaveable{mutableStateOf(answerAt(0))}
    var answer1 by rememberSaveable{mutableStateOf(answerAt(1))}
    var answer2 by rememberSaveable{mutableStateOf(answerAt(2))}
    val value=when(line){0->answer0;1->answer1;else->answer2}
    var tip by rememberSaveable(line){mutableStateOf(false)}
    var showText by rememberSaveable(line){mutableStateOf(false)}
    var showResult by rememberSaveable(line){mutableStateOf(line in p.checked&&value.isNotBlank())}
    val scroll=rememberScrollState()
    val keyboard=LocalSoftwareKeyboardController.current
    fun write(update:(Practice)->Practice){s.update{it.practice(l,update)}}
    fun choose(j:Int,lineNo:Int=line,stop:Boolean=true){
        if(stop)a.stop()
        line=lineNo.coerceIn(0,2)
        step=j.coerceIn(0,3)
        val savedLine=line;val savedStep=step
        write{it.copy(line=savedLine,step=savedStep)}
        keyboard?.hide()
    }
    fun type(text:String){
        when(line){0->answer0=text;1->answer1=text;else->answer2=text}
        val idx=line;showResult=false
        write{it.copy(answers=it.answers+(idx to text),line=idx,step=1,checked=it.checked-idx)}
    }
    fun saveLine(i:Int){
        val word=Word(text=l.text(i),cn=l.chinese(i),context=l.title,lesson=l.no,line=i,group="句子")
        s.update{it.collect(word)}
    }
    LaunchedEffect(step){scroll.scrollTo(0)}
    LaunchedEffect(a.current){
        val active=a.current
        if(step==0&&active?.id==l.id&&active.line in 0..2)line=active.line
    }
    Column(Modifier.fillMaxSize()){
        Top("第 ${l.no} 课 · "+l.title,actions={
            Tool(R.drawable.ic_book_2,"查词典"){s.open("dictionary")}
            Tool(R.drawable.ic_adjustments_horizontal,"语音设置"){s.open("speech")}
        })
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp)){
            stepNames.forEachIndexed{i,title->
                val done=when(i){0->p.heard.size>=3;1->p.checked.size>=3;2->false;else->p.selfRated!=""}
                Column(Modifier.weight(1f).clickable{choose(i)}.semantics{selected=step==i},horizontalAlignment=Alignment.CenterHorizontally){
                    Row(Modifier.heightIn(min=46.dp),verticalAlignment=Alignment.CenterVertically){
                        if(done)Glyph(R.drawable.ic_check,15,pens.olive)
                        Txt(title,color=if(i==step)pens.rust else pens.soft,bold=i==step)
                    }
                    Box(Modifier.fillMaxWidth(.62f).height(2.dp).background(if(i==step)pens.rust else Color.Transparent))
                }
            }
        }
        Rule()
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal=20.dp)){
            Gap(17)
            val active=a.current
            val isFull=active?.id==l.id&&a.style in listOf(Listen.CYCLE,Listen.ALL)
            if(step==0){
                Txt("先听，试着跟读",size=22,serif=true)
                Gap(5);Hint(l.topic+" · 听一遍整段，再点某一句反复听。")
                Gap(16)
                Primary(if(isFull&&!a.paused)"暂停整段" else if(isFull)"继续播放"else"播放整段对话",
                    icon=if(isFull&&!a.paused)R.drawable.ic_player_pause else R.drawable.ic_headphones){
                    if(isFull)a.pause()else{line=0;a.play(l,0,Listen.ALL)}
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                    Inline(if(a.style==Listen.CYCLE&&isFull)"取消整段循环"else "整段循环",icon=R.drawable.ic_repeat){
                        if(isFull&&a.style==Listen.CYCLE)a.stop()else a.play(l,0,Listen.CYCLE)
                    }
                    Inline(if(showListen)"隐藏原文" else "查看原文",icon=if(showListen)R.drawable.ic_eye_off else R.drawable.ic_eye){showListen=!showListen}
                }
                for(i in 0..2){
                    Row(Modifier.fillMaxWidth().clip(corner).background(if(i==line)pens.wash else Color.Transparent)
                        .clickable{choose(0,i);a.play(l,i)}.padding(13.dp,16.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Txt(l.who(i)+"  ·  第 ${i+1} 句",size=15,bold=true,color=if(i==line)pens.olive else pens.soft)
                            if(showListen){Gap(6);Txt(l.text(i),size=18);Gap(4);Hint(l.chinese(i))}
                            else{
                                Gap(8)
                                val color=if(i==line)pens.olive else pens.soft.copy(alpha=.56f)
                                Canvas(Modifier.width(140.dp).height(22.dp)){
                                    repeat(36){j->
                                        val f=.18f+((j*17+i*7+j*j*3)%31)/41f
                                        val x=size.width*(j+.5f)/36f
                                        drawLine(color,Offset(x,(1-f)*size.height*.5f),Offset(x,(1+f)*size.height*.5f),strokeWidth=1.9.dp.toPx(),cap=StrokeCap.Round)
                                    }
                                }
                            }
                        }
                        if(i in p.heard)Glyph(R.drawable.ic_circle_check,17)
                        Space();Glyph(if(active?.id==l.id&&active.line==i&&!a.paused)R.drawable.ic_volume else R.drawable.ic_player_play,21)
                    }
                    if(!showListen)Gap(3)
                }
                Gap(10);Transport(l,line){choose(0,it)}
                Gap(15)
                Primary("开始听写",outline=true){choose(1,(0..2).firstOrNull{it !in p.checked}?:0)}
                Gap(8);Hint("已听 ${p.heard.size} / 3 句。听写和改写都交过后，这节才记为练完。")
            }
            if(step==1){
                Choices((0..2).map{if(it in p.checked)"第 ${it+1} 句 ✓" else "第 ${it+1} 句"},line){choose(1,it)}
                Gap(11)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Txt(l.who(line),Modifier.weight(1f),18,serif=true)
                    Inline(if(tip)"收起中文"else"中文提示",icon=R.drawable.ic_language){tip=!tip}
                }
                if(tip)Hint(l.chinese(line))
                Transport(l,line){choose(1,it)}
                Gap(15)
                key(line){Field(value,"写下你听到的句子…",multi=true,minLines=3,english=true,limit=650){type(it)}}
                Gap(8)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Hint(if(b.config.strict)"严格对照大小写与标点"else"忽略大小写与句末标点",Modifier.weight(1f))
                    Inline(if(showText)"收起原句"else "看原句"){showText=!showText}
                }
                if(showText&&!showResult){Txt(l.text(line),size=18);Gap(10)}
                if(!showResult)Primary("对照答案",enabled=value.isNotBlank()){
                    keyboard?.hide()
                    val idx=line
                    val ok=wordDiff(l.text(idx),value,b.config.strict).all{it.op=="对"}
                    write{it.copy(checked=it.checked+idx,mistakes=if(ok)it.mistakes-idx else it.mistakes+idx,line=idx,step=1)}
                    showResult=true
                }else{
                    val diff=wordDiff(l.text(line),value,b.config.strict)
                    Feedback(diff)
                    Gap(8)
                    Txt(l.text(line),size=18,bold=true);Hint(l.chinese(line))
                    val saved=b.words.any{it.lesson==l.no&&it.line==line&&it.group=="句子"}
                    FlowRow{
                        Inline("重填",icon=R.drawable.ic_eraser){type("");showText=false;tip=false}
                        Inline(if(saved)"已收藏"else "收藏句子",icon=if(saved)R.drawable.ic_circle_check else R.drawable.ic_bookmark,enabled=!saved){saveLine(line)}
                        Inline("点词精读"){choose(2,line)}
                    }
                    val next=(1..3).map{(line+it)%3}.firstOrNull{it !in p.checked&&it!=line}
                    Primary(if(next==null)"精读查词"else"听写第 ${next+1} 句"){
                        if(next==null)choose(2,0)else{choose(1,next);a.play(l,next)}
                    }
                }
            }
            if(step==2){
                Hint("轻点英文单词看这里的意思，点喇叭听整句。")
                Gap(17)
                for(i in 0..2){
                    ReadSentence(l,i,{saveLine(i)})
                    Gap(14)
                }
                SheetNote{
                    Txt(l.phrase,size=19,bold=true);Gap(4);Txt(l.gloss)
                    if(l.no==21){Gap(6);Hint("move a meeting up 表示把会议提前。为了避免歧义，也可以直接说新的时间。")}
                    val saved=b.words.any{it.lesson==l.no&&it.text==l.phrase&&it.group=="搭配"}
                    Inline(if(saved)"已收藏搭配"else"收藏搭配",icon=if(saved)R.drawable.ic_circle_check else R.drawable.ic_bookmark,enabled=!saved){
                        val ref=(0..2).maxBy{n->wordsOf(l.phrase).count{l.text(n).contains(it,true)}}
                        val w=Word(text=l.phrase,cn=l.gloss,context=l.text(ref),lesson=l.no,line=ref,group="搭配")
                        s.update{it.collect(w)}
                    }
                }
                AskTutor(teachEnglish("lesson-"+l.id,l.title,l.lines.indices.joinToString("\n"){l.text(it)+"　"+l.chinese(it)}))
                Gap(18);Primary("换个情境，自己写"){choose(3)}
            }
            if(step==3){
                Txt("换你来写",size=23,serif=true)
                Gap(9);Txt(l.prompt,size=17)
                Gap(14)
                Field(rewrite,"用自己的话回一句…",multi=true,minLines=4,english=true,limit=1500){txt->
                    rewrite=txt;reveal=false
                    write{it.copy(rewrite=txt,selfRated="",step=3)}
                }
                Gap(12)
                if(!reveal)Primary("对照一种写法",enabled=rewrite.isNotBlank()){keyboard?.hide();reveal=true}
                else{
                    SheetNote{
                        Txt("参考写法",color=pens.olive,bold=true)
                        Gap(6);TapSentence(l,3)
                        Row{
                            Inline("朗读",icon=R.drawable.ic_volume){a.play(l,3)}
                            val saved=b.words.any{it.lesson==l.no&&it.line==3&&it.group=="句子"}
                            Inline(if(saved)"已收藏"else"收藏",icon=if(saved)R.drawable.ic_circle_check else R.drawable.ic_bookmark,enabled=!saved){saveLine(3)}
                        }
                    }
                    AskTutor(teachEnglish("rewrite-"+l.id,l.title,l.prompt+"\n参考写法\n"+l.example,rewrite))
                    Label("你会怎么评价自己的表达？")
                    Hint("意思准确、语气合适即可，不必与参考句完全一样。")
                    Gap(10)
                    val ratings=listOf("再练一次","能表达清楚","很顺手")
                    Choices(ratings,ratings.indexOf(p.selfRated)){n->
                        write{it.copy(selfRated=ratings[n],rewrite=rewrite,step=3)}
                        if(n==0)saveLine(3)
                    }
                    Gap(17)
                    if(p.finished){
                        Txt("本课已练完",size=21,serif=true,color=pens.olive)
                        Gap(8)
                        val next=s.course.next(b)
                        if(next.id!=l.id)Primary("下一课 · "+next.title){s.swap("lesson",next.id)}
                        else Primary("查看全部课程"){s.swap("english")}
                    }else if(p.checked.size<3)Inline("还有 ${3-p.checked.size} 句听写",icon=R.drawable.ic_headphones){
                        choose(1,(0..2).firstOrNull{it !in p.checked}?:0)
                    }else Hint("选择一项自评后记为练完。")
                }
            }
            Gap(25)
        }
    }
}
@Composable fun Feedback(diff:List<WordEdit>,right:String="这句听对了",prefix:String="看看这"){ 
    val wrong=diff.filter{it.op!="对"}
    SheetNote{
        Txt(if(wrong.isEmpty())right else "$prefix ${wrong.size} 处",color=if(wrong.isEmpty())pens.olive else pens.rust,bold=true)
        if(wrong.isNotEmpty()){
            Gap(9)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                diff.forEach{w->
                    val text=when(w.op){"多"->w.actual;"改"->w.actual+" → "+w.text;"漏"->"＋"+w.text;else->w.text}
                    Txt(text,if(w.op=="对")Modifier else Modifier.background(pens.blush,RoundedCornerShape(5.dp)).padding(horizontal=4.dp),16,
                        if(w.op=="对")pens.ink else pens.rust,bold=w.op!="对",through=w.op=="多")
                }
            }
            Gap(8);Hint("＋ 为漏写，箭头指向原词，划掉的词多写了。")
        }
    }
}

