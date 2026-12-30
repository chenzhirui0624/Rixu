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


@Composable fun TapSentence(l:Lesson,i:Int){
    LinkSentence(l.text(i),l.id,i)
}
@Composable internal fun LinkSentence(raw:String,id:String,index:Int=0){
    val s=ui
    val text=remember(raw,id,index){
        buildAnnotatedString {
            append(raw)
            Regex("[A-Za-z]+(?:['’][a-zA-Z]+)*").findAll(raw).forEach{match->
                addLink(LinkAnnotation.Clickable(match.value,linkInteractionListener=LinkInteractionListener{
                    s.open("definition",id=id,text=match.value,num=index)
                }),match.range.first,match.range.last+1)
            }
        }
    }
    Text(text,fontFamily=readingFont,fontSize=19.sp,lineHeight=31.sp,color=pens.ink,fontWeight=FontWeight.Medium)
}
@Composable fun ReadSentence(l:Lesson,i:Int,save:()->Unit){
    val s=ui
    Column{
        Row(verticalAlignment=Alignment.CenterVertically){
            Txt(l.who(i),Modifier.weight(1f),15,color=pens.olive,bold=true)
            Tool(R.drawable.ic_volume,"朗读第 ${i+1} 句"){s.audio.play(l,i)}
            val saved=book.words.any{it.lesson==l.no&&it.line==i&&it.group=="句子"}
            Tool(if(saved)R.drawable.ic_circle_check else R.drawable.ic_bookmark,if(saved)"已收藏" else "收藏第 ${i+1} 句",click=save)
        }
        TapSentence(l,i);Gap(5);Hint(l.chinese(i));Gap(13);Rule()
    }
}
@Composable fun Dictionary(d:Dest){
    val s=ui;val b=book
    var term by rememberSaveable{mutableStateOf(d.text)}
    val word=d.name=="definition"
    val k=term.clean()
    val local=b.words.filter{it.text.contains(k,true)||it.cn.contains(k,true)}.take(8)
    var problem by remember(k){mutableStateOf("")}
    val results by produceState<List<WordInfo>?>(null,k,s.externalReturn){
        value=null
        problem=""
        if(k.isBlank()){value=emptyList();return@produceState}
        if(!word)delay(165)
        try{value=withContext(Dispatchers.IO){s.r.lex.find(k,s.course,word)}}
        catch(t:CancellationException){throw t}
        catch(t:Throwable){problem=explain(t,"词典打开失败，请检查可用空间或重新安装扩展包");value=emptyList()}
    }
    val selected=if(word)results?.firstOrNull() else null
    val source=if(d.id.toIntOrNull() in 1..s.course.lessons.size)s.course.lesson(d.id)else null
    val clip by produceState<Pair<Phrase,PhoneVoices>?>(null,d.id,b.sheets){
        if(d.id.contains('.'))value=withContext(Dispatchers.IO){
            runCatching{s.r.shelf.phrase(d.id,b)?.let{it to s.r.voices}}.getOrNull()
        }
    }
    val usages by produceState(emptyList<Usage>(),k){
        if(word)value=withContext(Dispatchers.Default){s.course.examples[k].orEmpty().filterNot{it.lesson.id==source?.id&&it.line==d.num}.take(5)}
    }
    val state=rememberLazyListState()
    LaunchedEffect(k){state.scrollToItem(0)}
    Column(Modifier.fillMaxSize()){
        Top(if(word)"查词"else"英汉词典",actions={
            Tool(R.drawable.ic_bookmark,"生词和句子"){s.open("words")}
            Tool(R.drawable.ic_plus,"自建词条"){s.open("word",text=term)}
        })
        if(!word)Box(Modifier.padding(19.dp,10.dp)){Field(term,"输入英文或中文，如 move、改期",limit=90){term=it}}
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=state,contentPadding=PaddingValues(19.dp,7.dp,19.dp,26.dp)){
            if(problem!="")item{Hint(problem,color=pens.rust)}
            if(k==""&&!word)item{
                Gap()
                Label("试着查一查")
                val items=listOf("deadline","move","availability","follow","会议","提议","推迟")
                Choices(items,-1){term=items[it]}
                Label("离线词库")
                Hint(if(s.r.lex.extended)"已启用扩展词典，共 208,048 条。"else"常用词库 36,000 条，课内用法和例句排在前面。扩展词典随应用提供，启用后共 208,048 条。")
                Inline("管理词库",icon=R.drawable.ic_database){s.open("storage")}
            }
            if(!word&&k!=""){
                if(local.isNotEmpty()){
                    item{Label("我的词句")}
                    items(local){w->Line(w.text,w.cn){s.open("word",w.id)}}
                    item{Label("词典")}
                }
                if(results==null)item{Hint("正在查找…")}
                else if(results?.isEmpty()==true)item{
                    if(!s.r.lex.extended){
                        Empty("常用词库里没有这个词。可以离线启用 208,048 条扩展词典，解压后约占 16.8 MiB。")
                        Primary("启用并重新查找",icon=R.drawable.ic_database){s.enableFullDictionary()}
                        Inline("自建词条",icon=R.drawable.ic_plus){s.open("word",text=term)}
                    }else{
                        Empty("没有找到这个词。可以改用原形，或保存为自己的词条。")
                        Primary("自建词条"){s.open("word",text=term)}
                    }
                }
                items(results.orEmpty(),key={it.word}){w->
                    Row(Modifier.fillMaxWidth().heightIn(min=66.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f).clickable{s.open("definition",text=w.word)}.padding(vertical=11.dp)){
                            Txt(w.word,size=18,bold=true)
                            Txt(w.sense.ifBlank{w.cn},size=14,color=pens.soft,lines=2)
                        }
                        Tool(R.drawable.ic_volume,"朗读 "+w.word){s.audio.word(w.word,s.course)}
                    }
                    Rule()
                }
            }
            if(word){
                item{
                    val meaning=selected?.sense.orEmpty().ifBlank{s.course.sense(term)}
                    val line=source?.text(d.num)?:clip?.first?.en.orEmpty()
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Txt(term,Modifier.weight(1f),28,bold=true)
                        Tool(R.drawable.ic_volume,"发音",Modifier.background(pens.wash,CircleShape)){s.audio.word(term,s.course)}
                    }
                    if(!selected?.phonetic.isNullOrBlank())Hint("/"+selected!!.phonetic.replace("ә","ə")+"/")
                    if(meaning!=""){Label(if(source!=null)"职场语境"else"课内常用义");Txt(meaning,size=18,color=pens.olive,bold=true)}
                    if(source!=null){
                        Gap(15)
                        SheetNote{
                            Txt(line,size=17);Gap(4);Hint(source.chinese(d.num))
                            Inline("再听原句",icon=R.drawable.ic_volume){s.audio.play(source,d.num)}
                            Txt(source.phrase,bold=true);Hint(source.gloss)
                            if(source.no==21&&k=="move"){Gap(5);Hint("move a meeting up 指把会议提前。")}
                        }
                    }
                    clip?.let{(sentence,voice)->
                        Gap(13);SheetNote{
                            Txt(sentence.en,size=17)
                            Gap(4);Hint(sentence.zh)
                            Inline("再听这一句",icon=R.drawable.ic_volume){s.audio.listen(voice,listOf(sentence))}
                            Byline(sentence)
                        }
                    }
                    if(selected!=null){
                        Label("通用释义")
                        Txt(selected.cn.replace("；","\n"))
                        if(selected.forms.isNotBlank()){Label("相关词形");Txt(selected.forms)}
                    }else if(results==null){Gap();Hint("正在查找…")}else if(meaning==""){Gap();Hint("通用词库未收录，可添加自己的释义。")}
                    Gap(18)
                    val has=b.words.firstOrNull{it.text.clean()==k&&it.group=="单词"&&it.context==line}
                    Primary(if(has==null)"加入生词本" else "查看收藏",icon=if(has==null)R.drawable.ic_bookmark else R.drawable.ic_circle_check){
                        if(has!=null)s.open("word",has.id)
                        else if(meaning==""&&selected==null)s.open("word",text=term)
                        else{
                            val item=Word(text=term,cn=meaning.ifBlank{selected?.cn.orEmpty()},context=line,lesson=source?.no?:0,line=if(source!=null)d.num else -1)
                            s.update{it.collect(item)}
                        }
                    }
                    Inline("查其他词",icon=R.drawable.ic_search){s.open("dictionary")}
                    if(usages.isNotEmpty())Label("课程例句")
                }
                items(usages){u->
                    val l=u.lesson;val i=u.line
                    Column(Modifier.padding(vertical=10.dp)){
                        Txt(l.text(i),size=17);Hint(l.chinese(i))
                        Row{
                            Inline("朗读",icon=R.drawable.ic_volume){s.audio.play(l,i)}
                            Inline("第 ${l.no} 课 · "+l.title){s.open("lesson",l.id,text="read",num=i)}
                        }
                    }
                    Rule()
                }
            }
        }
    }
}
@Composable fun Words(){
    val s=ui;val b=book
    var filter by rememberSaveable{mutableIntStateOf(0)}
    var q by rememberSaveable{mutableStateOf("")}
    val groups=listOf("全部","单词","搭配","句子")
    val due=b.words.filter{it.due<=dayNow()}
    val rows=remember(b.words,filter,q){b.words.filter{(filter==0||it.group==groups[filter])&&
        (it.text.contains(q,true)||it.cn.contains(q,true)||it.context.contains(q,true))}.sortedBy{it.due}}
    BaseList("生词与句子",actions={
        Tool(R.drawable.ic_search,"查词"){s.open("dictionary")}
        Tool(R.drawable.ic_plus,"手动添加"){s.open("word")}
    }){
        item{
            Gap(5);SheetNote{
                Txt("今天可复习 ${due.size} 条",size=20,serif=true);Gap(6)
                Hint("记住后依次安排在 1、3、7、14、30 天后，没记住的留在今天。");Gap(12)
                Primary(if(due.isEmpty())"自由复习" else "开始复习",enabled=b.words.isNotEmpty()){s.open("review",num=if(due.isEmpty())1 else 0)}
            }
            Gap(15);Field(q,"搜索收藏"){q=it};Gap(11);Choices(groups,filter){filter=it};Gap(8)
            if(rows.isEmpty())Empty("可从课程或词典收藏，也可以点右上角的加号手动添加。")
        }
        items(rows,key={it.id}){w->
            Line(w.text,listOf(w.cn.take(62),if(w.due<=dayNow())"今天复习" else w.due).joinInfo(),R.drawable.ic_bookmark){s.open("word",w.id)}
        }
    }
}
fun Desk.pronounce(w:Word){
    val l=if(w.lesson in 1..100)course.lesson(w.lesson.toString())else null
    if(l!=null&&w.line in 0..3&&l.text(w.line).clean()==w.text.clean())audio.play(l,w.line)
    else audio.word(w.text,course)
}
@Composable fun WordPage(d:Dest){
    val s=ui;val b=book
    val original=remember{b.words.byId(d.id)?:Word(text=d.text)}
    var text by rememberSaveable{mutableStateOf(original.text)}
    var cn by rememberSaveable{mutableStateOf(original.cn)}
    var context by rememberSaveable{mutableStateOf(original.context)}
    var group by rememberSaveable{mutableStateOf(original.group)}
    var due by rememberSaveable{mutableStateOf(original.due)}
    val l=if(original.lesson>0)s.course.lesson(original.lesson.toString())else null
    Pad(if(d.id=="")"添加词句"else"我的收藏",actions={
        if(d.id!="")Tool(R.drawable.ic_trash,"移除收藏"){
            s.confirm("移除这条收藏？","不会删除课程进度。","移除",true){s.saveAndBack{it.copy(words=it.words.dropId(d.id))}}
        }
    },bottom={BottomSave("保存",text.isNotBlank()){
        val word=original.copy(text=text.trim(),cn=cn,context=context,due=due,group=group,modified=now())
        s.saveAndBack{it.copy(words=it.words.put(word))}
    }}){
        val groups=listOf("单词","搭配","句子")
        Choices(groups,groups.indexOf(group)){group=groups[it]}
        Label("英文");Field(text,"英文词句",multi=true,english=true,limit=1200){text=it}
        Row{
            Inline("发音",icon=R.drawable.ic_volume,enabled=text.isNotBlank()){s.pronounce(original.copy(text=text))}
            Inline("查词典",icon=R.drawable.ic_book_2,enabled=text.isNotBlank()){s.open("dictionary",text=text)}
        }
        Label("释义");Field(cn,"中文或自己的记忆提示",multi=true,minLines=2){cn=it}
        Label("例句与笔记");Field(context,"保留上下文",multi=true,minLines=3){context=it}
        if(l!=null)Line("回到第 ${l.no} 课",l.title,R.drawable.ic_headphones){s.open("lesson",l.id,text="read",num=original.line)}
        Gap(12);DayChoice("下次复习",due,clear=false){due=it}
    }
}
@Composable fun ReviewPage(d:Dest){
    val s=ui;val b=book
    val ids=rememberSaveable{ArrayList(b.words.filter{d.num==1||it.due<=dayNow()}.sortedBy{it.due}.map{it.id})}
    var index by rememberSaveable{mutableIntStateOf(0)}
    var show by rememberSaveable(index){mutableStateOf(false)}
    var missed by rememberSaveable{mutableIntStateOf(0)}
    val w=ids.getOrNull(index)?.let{b.words.byId(it)}
    fun grade(know:Boolean){
        if(w==null)return
        if(!know)missed++
        s.update{it.copy(words=it.words.put(w.rated(know))).logged("复习",w.id,w.text)}
        s.audio.stop();index++
    }
    Pad("词句复习"){
        if(w==null){
            Gap(30);Txt("这一轮结束了",size=24,serif=true);Gap()
            Hint("复习 $index 条 · $missed 条留在今天")
            Gap(23);if(missed>0)Primary("再过一遍"){s.swap("review")}
            Inline("返回"){s.back()}
        }else{
            Hint("${index+1} / ${ids.size} · "+w.group)
            Gap(12);LinearProgressIndicator(progress={index.toFloat()/ids.size},modifier=Modifier.fillMaxWidth())
            Gap(28)
            Txt(w.text,size=24,bold=true)
            Inline("听发音",icon=R.drawable.ic_volume){s.pronounce(w)}
            Gap(24)
            if(!show)Primary("查看释义和例句"){show=true}
            else{
                SheetNote{
                    Txt(w.cn.ifBlank{"尚未填写释义"},size=18)
                    if(w.context!=""){Gap(9);Txt(w.context)}
                    if(w.line>=0&&w.lesson>0)Inline("朗读语境",icon=R.drawable.ic_headphones){s.audio.play(s.course.lesson(w.lesson.toString()),w.line)}
                }
                Gap(22);Hint("记住后将在 "+w.rated(true).due+" 再见。")
                Gap(14);Buttons("记住了","再练练",{grade(true)},{grade(false)})
            }
        }
    }
}

