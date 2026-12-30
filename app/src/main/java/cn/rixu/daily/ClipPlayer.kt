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


import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight

@Composable internal fun ClipBook(d:Dest){
    val b=book;val bank=rememberShelf()?:return
    if(!bank.valid(d.id,b,SENTENCE)){MissingClip();return}
    val voices=phoneVoices()?:return
    val more by voices.addon.collectAsState()
    val head=bank.chapterInfo(d.id,b)?:return MissingClip()
    val off=d.id.substringAfter('.').toInt()
    val review=d.text=="review"
    val wanted=remember(d.id,d.day,b.sheets){
        if(review)d.day.split(',').take(10).filter{bank.valid(it,b,SENTENCE)}.distinct()
        else head.range(off).map(head::key)
    }
    var fail by remember{mutableStateOf(false)}
    val raw by produceState<List<Phrase>?>(null,wanted,b.sheets){
        try{value=withContext(Dispatchers.IO){bank.phraseList(wanted,b)}}
        catch(c:CancellationException){throw c}
        catch(_:Exception){fail=true}
    }
    val lines=remember(raw,d.text,more){
        if(d.text!="audioOnly")raw else raw?.filter{voices.track(it).slice!=null}
    }
    if(fail||lines?.isEmpty()==true)MissingClip()
    else if(lines==null)Box(Modifier.fillMaxSize(),Alignment.Center){CircularProgressIndicator()}
    else ClipPanel(d,bank,voices,head,lines,review)
}

@Composable private fun PageSteps(names:List<String>,mode:Int,go:(Int)->Unit){
    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp)){
        names.forEachIndexed{i,v->
            val on=i==mode
            Column(Modifier.weight(1f).clip(RoundedCornerShape(topStart=10.dp,topEnd=10.dp))
                .clickable(role=Role.Tab){go(i)}.semantics{selected=on},horizontalAlignment=Alignment.CenterHorizontally){
                Box(Modifier.heightIn(min=45.dp),Alignment.Center){Txt(v,size=16,color=if(on)pens.rust else pens.soft,bold=on)}
                Box(Modifier.fillMaxWidth(.5f).height(2.dp).background(if(on)pens.rust else Color.Transparent))
            }
        }
    }
    Rule()
}
@Composable private fun ClipPanel(d:Dest,bank:StudyShelf,v:PhoneVoices,head:ClipChapter,lines:List<Phrase>,review:Boolean){
    val s=ui;val b=book;val a=s.audio
    val scene=head.scene&&!review
    val steps=if(scene)listOf("精听","听写","译写","接话")else listOf("精听","听写","译写")
    var mode by rememberSaveable{mutableIntStateOf(d.num.coerceIn(steps.indices))}
    var offset by rememberSaveable{mutableIntStateOf(lines.indexOfFirst{it.id==d.id}.coerceAtLeast(0))}
    val idx=offset.coerceIn(lines.indices)
    val p=lines[idx]
    var auto by rememberSaveable{mutableStateOf(d.text in listOf("listen","autoplay"))}
    var original by rememberSaveable{mutableStateOf(true)}
    var translate by rememberSaveable{mutableStateOf(true)}
    var speed by rememberSaveable{mutableStateOf(false)}
    var role by rememberSaveable{mutableIntStateOf(if(mode==3)idx%2 else 1)}
    val scroll=rememberScrollState()
    val list=rememberCoroutineScope()
    val kb=LocalSoftwareKeyboardController.current
    val title=if(review)"句子复练"else head.title
    val pos=if(review)"第 ${idx+1} 句"else if(scene)p.note.substringBefore('\n')else "第 ${p.at()+1} 句"
    val source=v.source(p)
    val active=a.current
    val playing=active?.clipId==p.id
    val whole=a.style==Listen.ALL||a.style==Listen.CYCLE
    val queue=whole&&lines.any{it.id==active?.clipId}
    val lastIndex=lines.last().at()
    val next=when{
        review->null
        scene->bank.english.dropWhile{it.key!=head.id}.getOrNull(1)?.takeIf{it.unit=="scene"}?.id(0)
        else->((lastIndex/CLIP_PAGE+1)*CLIP_PAGE).takeIf{it<head.total}?.let{head.key(it)}
    }
    fun cue(i:Int){if(i>0)a.listen(v,listOf(lines[i-1]))}
    fun resetScroll(){kb?.hide();list.launch{scroll.scrollTo(0)}}
    fun advance(i:Int,play:Boolean=false){
        if(i !in lines.indices)return
        a.stop();offset=i;resetScroll()
        if(mode==3)cue(i)else if(play)a.listen(v,listOf(lines[i]))
    }
    fun change(which:Int){
        a.stop()
        if(which==mode)return
        mode=which
        if(which==3){offset=role;cue(role)}
        else if(which==1)a.listen(v,listOf(p))
        resetScroll()
    }
    fun full(how:Listen){
        offset=0;resetScroll();a.listen(v,lines,how)
    }
    fun nextSet(){
        if(next==null){s.back();return}
        s.swap("clip",next,num=mode,text=if(mode==1)"autoplay"else "")
    }
    LaunchedEffect(auto){
        if(auto){
            auto=false
            if(mode==0)full(Listen.ALL)else a.listen(v,listOf(p))
        }
    }
    LaunchedEffect(active?.clipId){
        if(mode==0&&whole){
            val posNow=lines.indexOfFirst{it.id==active?.clipId}
            if(posNow>=0)offset=posNow
        }
    }
    val stride=if(mode==3)2 else 1
    val canGo=idx+stride in lines.indices
    Column(Modifier.fillMaxSize()){
        Top(title,actions={
            PinButton(p.id,SENTENCE,if(scene)head.labelFor(p)else p.en)
            Tool(R.drawable.ic_adjustments_horizontal,"播放偏好"){s.open("speech")}
        })
        PageSteps(steps,mode,::change)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(horizontal=19.dp)){
            Gap(14)
            if(mode==0){
                if(scene){
                    Txt(head.theme,size=14,color=pens.rust,bold=true)
                    Gap(3);Hint(head.goal)
                }else Hint(if(review)bank.shortTitle(p.id,b)else head.theme+"  ·  第 ${p.at()/CLIP_PAGE+1} 组"+
                    if(d.text=="audioOnly")"  ·  仅配套音频"else "")
                Gap(12)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Primary(if(queue)if(a.paused)"继续播放"else "暂停播放"else if(scene)"整段播放"else "整组播放",
                        Modifier.weight(1f),if(queue&&!a.paused)R.drawable.ic_player_pause else R.drawable.ic_headphones){
                        if(queue)a.pause()else full(Listen.ALL)
                    }
                    val cycling=queue&&a.style==Listen.CYCLE
                    Space(6)
                    Inline(if(cycling)"停止循环"else "整组循环",icon=R.drawable.ic_repeat){if(cycling)a.stop()else full(Listen.CYCLE)}
                }
                Gap(11)
                SheetNote{
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        Txt(pos,Modifier.weight(1f),size=15,bold=true,color=pens.olive)
                        Hint(source);Space(6)
                        Tool(if(playing&&!a.paused)R.drawable.ic_player_pause else R.drawable.ic_volume,"朗读当前句",Modifier.background(pens.white,CircleShape)){
                            if(playing&&!whole)a.pause()else a.listen(v,listOf(p))
                        }
                    }
                    Gap(7)
                    if(original)LinkSentence(p.en,p.id)else Txt("听听这一句",size=21,serif=true)
                    Gap(6)
                    if(translate)Txt(p.zh,size=16,color=pens.soft)
                    val tip=if(scene)p.note.substringAfter('\n',"")else if(review&&p.id.startsWith("job"))p.note.substringAfter('\n',"")else p.note
                    if(original&&tip.isNotBlank()){Gap(10);Txt(tip,size=15,color=pens.olive,bold=true)}
                    Gap(4)
                    FlowRow{
                        Inline(if(original)"隐藏英文"else "显示英文",icon=if(original)R.drawable.ic_eye_off else R.drawable.ic_eye){original=!original}
                        Inline(if(translate)"隐藏中文"else "显示中文",icon=R.drawable.ic_language){translate=!translate}
                    }
                }
            }else if(mode==3&&scene){
                val speakers=lines.take(2).map{it.note.substringBefore('\n')}
                Hint("选一个角色，听对方说完后用英语回答。")
                Gap(9)
                Choices(speakers,role){r->role=r;advance(r)}
                Gap(10)
            }
            if(mode!=0){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Txt(if(mode==3)"轮到你了"else pos,Modifier.weight(1f),size=18,serif=true)
                    Txt(if(review)bank.shortTitle(p.id,b)else source,Modifier.widthIn(max=176.dp),size=14,color=pens.soft,lines=2)
                }
                Gap(8)
            }
            if(mode==3&&scene){
                if(idx>0){
                    val previous=lines[idx-1]
                    Row(Modifier.fillMaxWidth().background(pens.wash,corner).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            Hint(previous.note.substringBefore('\n'))
                            Gap(3);Txt(previous.en,size=17)
                        }
                        Tool(R.drawable.ic_volume,"再听对方说"){cue(idx)}
                    }
                }else Hint("这轮由你先开口。")
            }
            if(mode==2||mode==3){
                Gap(10);Txt(p.zh,size=19,bold=true);Gap(6)
                Hint(if(mode==3)"试着直接说出来，也可以写下你的回应。"else "试着用英文表达，对照按原句逐词标记，其他自然译法也可能成立。")
            }
            if(mode!=0)Gap(9)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                val repeating=playing&&a.style==Listen.REPEAT
                if(mode==0)Inline(if(repeating)"停止单句"else "单句循环",icon=R.drawable.ic_repeat){
                    if(repeating)a.stop()else a.listen(v,listOf(p),Listen.REPEAT)
                }else Inline(if(playing&&!a.paused)"暂停"else if(playing)"继续"else if(mode==1)"听这一句"else "听参考句",
                    icon=if(playing&&!a.paused)R.drawable.ic_player_pause else R.drawable.ic_volume){
                    if(playing)a.pause()else a.listen(v,listOf(p))
                }
                if(mode!=0)Tool(R.drawable.ic_repeat,if(repeating)"取消循环"else "单句循环",color=if(repeating)pens.rust else pens.olive){
                    if(repeating)a.stop()else a.listen(v,listOf(p),Listen.REPEAT)
                }
                Inline("${b.config.playSpeed}×",icon=R.drawable.ic_adjustments_horizontal){speed=!speed}
                if(mode==0)Inline("查词",icon=R.drawable.ic_book_2){s.open("dictionary")}
            }
            if(speed){Gap(4);SpeedChoices();Gap(8)}
            if(source=="手机语音"){
                if(p.sound.isNotEmpty())Inline("安装配套语音",icon=R.drawable.ic_file_import){s.open("voiceShelf")}
                else Inline("检查手机英文语音",icon=R.drawable.ic_settings_2){s.open("speech")}
            }
            val label=bank.shortTitle(p.id,b)
            if(mode==0){
                Hint("轻点英文单词查词和收藏。")
                Byline(p)
                key(p.id){AskTutor(p.coach(label))}
                Gap(16)
                Headline(if(scene)"整段对话"else "本组句子"){
                    Inline("从这里连播",icon=R.drawable.ic_player_play){resetScroll();a.listen(v,lines.drop(idx),Listen.ALL)}
                }
                for((i,row)in lines.withIndex()){
                    val selected=i==idx
                    Row(Modifier.fillMaxWidth().clip(corner).background(if(selected)pens.wash else Color.Transparent).clickable{advance(i,true)}
                        .padding(vertical=13.dp,horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){
                            val score=b.phraseHistory.byId(row.id)?.label().orEmpty()
                            val who=if(scene)row.note.substringBefore('\n')else if(review)bank.shortTitle(row.id,b)else "第 ${row.at()+1} 句"
                            Txt(listOf(who,score).filter{it.isNotBlank()}.joinToString("   ·   "),size=14,color=pens.olive,bold=true)
                            Gap(4)
                            if(original)Txt(row.en,size=16)
                            if(translate){Gap(2);Hint(row.zh)}
                            if(row.source.isNotEmpty()&&(original||translate))Txt("Tatoeba "+row.source.drop(1)+" · CC BY 2.0 FR",size=12,color=pens.soft)
                        }
                        Space(8);Glyph(if(row.id==a.current?.clipId&&!a.paused)R.drawable.ic_volume else R.drawable.ic_player_play,19)
                    }
                }
            }else key(p.id,mode){
                ClipExercise(p,mode,label,if(canGo)"下一句"else if(review)"完成这组"else if(mode==3)"完成角色练习"else if(next!=null)"下一组"else "完成这组"){
                    if(canGo)advance(idx+stride,mode==1)else if(mode==3)change(0)else nextSet()
                }
            }
            Gap(25)
        }
        Rule()
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
            Inline("上一句",icon=R.drawable.ic_chevron_left,enabled=idx-stride>=0){advance(idx-stride,mode==1)}
            Hint(if(mode==3)"${idx/2+1} / ${lines.size/2}"else "${idx+1} / ${lines.size}")
            if(canGo)Inline("下一句",icon=R.drawable.ic_chevron_right){advance(idx+stride,mode==1)}
            else if(mode==3)Inline("换个角色"){role=1-role;advance(role)}
            else Inline(if(next!=null)"下一组"else "返回列表",icon=R.drawable.ic_chevron_right){nextSet()}
        }
    }
}
private fun ClipChapter.labelFor(p:Phrase)=title+" · "+p.en
private fun Phrase.coach(title:String,typed:String="")=teachEnglish(id,title,buildString{
    appendLine(en);appendLine(zh)
    if(note.isNotEmpty())appendLine(note)
    if(source.isNotBlank())appendLine("Tatoeba "+source.drop(1)+" · CC BY 2.0 FR"+if(source.startsWith("s"))" · 中文转简体"else "")
}.trim(),typed)


@Composable private fun ClipExercise(p:Phrase,mode:Int,title:String,next:String,proceed:()->Unit){
    val s=ui;val b=book;val kb=LocalSoftwareKeyboardController.current
    val past=b.clipResult(p.id)
    val strict=b.config.strict
    var answer by rememberSaveable(p.id){mutableStateOf(past.drafts[mode].orEmpty())}
    var hint by rememberSaveable(p.id){mutableStateOf(false)}
    var inspect by rememberSaveable(p.id){mutableStateOf(false)}
    var result by rememberSaveable(p.id){mutableStateOf(false)}
    var originalStrict by rememberSaveable(p.id){mutableStateOf(strict)}
    var seen by rememberSaveable(p.id){mutableStateOf(false)}
    var touched by rememberSaveable(p.id){mutableStateOf(false)}
    val edited=rememberUpdatedState(answer)
    val draft=rememberUpdatedState(touched&&!result)
    val gen=remember{s.r.generation.value}
    DisposableEffect(p.id){
        onDispose{
            if(draft.value&&s.r.generation.value==gen){
                val value=edited.value
                s.update{it.saveDraft(p.id,value,mode)}
            }
        }
    }
    LaunchedEffect(answer,result){
        if(!result&&touched){
            delay(440)
            val value=answer
            if(s.r.generation.value==gen)s.update{it.saveDraft(p.id,value,mode)}
        }
    }
    if(mode==1){
        FlowRow{
            Inline(if(hint)"收起中文"else "中文提示",icon=R.drawable.ic_language){hint=!hint}
            if(past.tried>0)Inline(if(seen)"收起上次"else "上次作答"){seen=!seen}
        }
        if(hint){Txt(p.zh,size=17);Gap(7)}
    }else if(past.tried>0)Inline(if(seen)"收起上次"else "上次作答"){seen=!seen}
    if(seen){Hint("上次写下");Txt(past.typed);Gap(8)}
    if(!result){
        Field(answer,when(mode){1->"写下你听到的英文…";2->"写下英文译句…";else->"写下你的回应，或直接口头练习…"},
            multi=true,minLines=3,english=true,limit=1800){touched=true;answer=it}
        FlowRow(verticalArrangement=Arrangement.Center,itemVerticalAlignment=Alignment.CenterVertically){
            Inline(if(inspect)"收起原句"else if(mode==3)"看示范"else "看原句",icon=if(inspect)R.drawable.ic_eye_off else R.drawable.ic_eye){
                inspect=!inspect
            }
            if(mode==1)Hint(if(strict)"对照大小写和标点"else "按单词对照")
        }
        if(inspect){
            LinkSentence(p.en,p.id)
            Gap(5);Hint(p.zh);Gap(12)
        }
        Primary(if(mode==1)"对照答案"else "逐词对照",enabled=answer.isNotBlank()){
            kb?.hide();s.audio.stop()
            val input=answer.trim()
            val ok=p.diff(input,strict).all{it.op=="对"}
            originalStrict=strict
            result=true;touched=false;inspect=false;seen=false
            s.update{it.gradeClip(p,title,input,ok,mode)}
        }
    }else{
        val diff=remember(answer,p,originalStrict){p.diff(answer.trim(),originalStrict)}
        val yes=diff.all{it.op=="对"}
        Hint("我的作答")
        Txt(answer.trim(),size=17);Gap(12)
        Feedback(diff,if(mode==1)"这句听对了"else "和参考句一致",if(mode==1)"看看这"else "与原句不同的地方有")
        Gap(14);LinkSentence(p.en,p.id)
        Gap(4);Txt(p.zh,size=16,color=pens.soft)
        if(mode!=1&&!yes){Gap(9);Hint("这里标出与参考句的差异。想判断另一种说法合不合适，可以在下方选择附上作答，继续问 AI。")}
        if(mode!=1&&!yes){
            if(past.selfChecked&&past.typed==answer.trim())Hint("已按你的判断记为通过。",color=pens.olive)
            else Inline("我的意思也对，记为通过",icon=R.drawable.ic_circle_check){
                val value=answer.trim()
                s.update{it.acceptDifferent(p,value)}
            }
        }
        Gap(7)
        FlowRow(itemVerticalAlignment=Alignment.CenterVertically){
            Inline("重填",icon=R.drawable.ic_eraser){result=false;answer="";hint=false;touched=false}
            if(past.done&&(yes||past.selfChecked))Hint("下次复习  ${past.due}")else if(!yes)Hint("可在错句订正中重练")
        }
        Gap(6)
        Primary(next){proceed()}
    }
    if(result||inspect){
        val tip=if(p.id.startsWith("job"))p.note.substringAfter('\n',"")else p.note
        if(tip.isNotEmpty()){Gap(10);Txt(tip,color=pens.olive)}
    }
    Byline(p)
    if(result||inspect||mode!=1)AskTutor(p.coach(title,answer.trim()))
}

