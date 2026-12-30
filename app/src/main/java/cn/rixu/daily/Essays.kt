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


import androidx.compose.foundation.text.selection.SelectionContainer
import android.os.SystemClock

private val essaySaver=Saver<EssayDraft,String>({codec.encodeToString(it)},{codec.decodeFromString<EssayDraft>(it)})
@Composable fun WritingPage(d:Dest){
    val s=ui;val b=book
    var missing by remember(d.id){mutableStateOf(false)}
    val data by produceState<Writing?>(null,d.id,b.sheets){
        try{value=withContext(Dispatchers.IO){s.r.shelf.writing(d.id,b)};missing=value==null}
        catch(c:CancellationException){throw c}
        catch(_:Exception){missing=true}
    }
    if(missing){OldEssay(d);return}
    val w=data
    if(w==null){Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()};return}
    val privateTask=b.personal(w.id)!=null
    val group=s.r.shelf.index.chapter(w.id)?.takeIf{it.unit=="notebook"}
    var memoOpen by rememberSaveable{mutableStateOf(false)}
    var markedOnly by rememberSaveable{mutableStateOf(false)}
    var e by rememberSaveable(stateSaver=essaySaver){mutableStateOf(b.essays.byId(w.id)?:EssayDraft(w.id))}
    var reading by rememberSaveable{mutableStateOf(!e.submitted&&e.body.isBlank())}
    var opened by rememberSaveable{mutableStateOf(false)}
    var timed by rememberSaveable{mutableStateOf(false)}
    var changed by remember{mutableStateOf(false)}
    var lastSaved by remember{mutableLongStateOf(b.essays.byId(w.id)?.modified?:0L)}
    val total=w.mins*60
    val remain=(total-e.seconds).coerceAtLeast(0)
    val words=remember(e.body){e.body.written()}
    val focus=LocalFocusManager.current
    fun keep(hand:Boolean=false){
        if(!changed&&!hand)return
        val snapshot=e.copy(modified=now());changed=false
        s.update{it.writeEssay(w,snapshot,hand)}
        lastSaved=snapshot.modified
    }
    fun setDraft(x:EssayDraft){e=x;changed=true}
    fun revise(clear:Boolean){
        val next=e.revise(clear);setDraft(next)
        reading=clear;opened=false;timed=false;keep()
    }
    fun submit(){
        timed=false;focus.clearFocus()
        s.confirm("交卷并对照参考？","已写 $words 字。"+(if(words>w.limit)"超过了 "+(words-w.limit)+" 字，建议先精简。" else "")+
            (if(e.first=="")"本次内容将作为首稿保留。" else "将保留首稿与这次作答。"),"交卷"){
            setDraft(e.handIn());reading=false;opened=false;keep(true)
        }
    }
    val active=s.active&&!e.submitted&&timed
    LaunchedEffect(active){
        if(!active){keep();return@LaunchedEffect}
        val start=SystemClock.elapsedRealtime()-e.seconds*1000L
        while(e.seconds<total){
            delay(250)
            val next=((SystemClock.elapsedRealtime()-start)/1000).toInt().coerceIn(0,total)
            if(e.seconds!=next){setDraft(e.copy(seconds=next));if(next%10==0)keep()}
        }
        timed=false;keep();s.notify("建议时间到，当前稿已保留，可以继续写。")
    }
    LaunchedEffect(e.body,e.memo){delay(320);keep()}
    DisposableEffect(w.id){onDispose{keep()}}
    key(e.submitted){
        Pad(w.type,actions={
            PinButton(w.id,WRITING,w.title+" · "+w.type)
            if(!e.submitted){
                Txt(secText(remain),size=15,color=if(remain<=60)pens.rust else pens.olive)
                Tool(if(timed)R.drawable.ic_player_pause else R.drawable.ic_player_play,if(timed)"暂停计时"else"开始计时",enabled=remain>0){timed=!timed}
            }else Inline("修改作答"){revise(false)}
        },bottom={
            if(!e.submitted){
                Row(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Txt("$words / ${w.limit} 字",size=15,color=if(words>w.limit)pens.rust else pens.olive,bold=true)
                        Txt(if(changed)"正在记录"else if(lastSaved>0)"已存草稿"else "含标点，不含空白",size=12,color=pens.soft)
                    }
                    Primary("交卷核对",Modifier.widthIn(min=124.dp),enabled=e.body.isNotBlank()){submit()}
                }
            }
        }){
            Txt(w.title,size=23,serif=true)
            Hint((if(privateTask)"自备材料"else "原创模拟")+" · 建议 "+w.mins+" 分钟 · "+w.limit+" 字以内")
            Gap(12);SheetNote{SelectionContainer{Txt(w.prompt)}}
            WritingExport(w,e){timed=false;focus.clearFocus();keep()}
            Line("阅读材料","共 "+w.reading.size+" 段"+(if(privateTask)""else " · 虚构情境"),R.drawable.ic_file_text,value=if(reading)"收起"else "展开",arrow=false){reading=!reading}
            if(reading){
                if(e.marked.isNotEmpty()){
                    Gap(8);Choices(listOf("完整材料","只看标记 · "+e.marked.size),if(markedOnly)1 else 0){markedOnly=it==1}
                }
                w.reading.forEachIndexed{i,body->
                    val flagged=i in e.marked
                    if(!markedOnly||e.marked.isEmpty()||flagged){
                        val color=if(flagged)pens.wash else Color.Transparent
                        Gap(11)
                        Column(Modifier.fillMaxWidth().background(color,corner).padding(horizontal=8.dp,vertical=4.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Txt("材料 ${i+1}",Modifier.weight(1f),size=14,bold=true,color=pens.olive)
                                Inline(if(flagged)"取消标记"else "标记此段",icon=if(flagged)R.drawable.ic_star else R.drawable.ic_bookmark){
                                    setDraft(e.copy(marked=if(flagged)e.marked-i else e.marked+i))
                                    if(e.marked.isEmpty())markedOnly=false
                                    keep()
                                }
                            }
                            SelectionContainer{Txt(body,size=17)}
                            Gap(7)
                        }
                    }
                }
                Gap(10);Inline("收起材料",icon=R.drawable.ic_chevron_up){reading=false};Rule()
            }
            Line("审题摘记",if(e.memo.isBlank())"记关键词，不计入作答"else e.memo.officeCut(42),R.drawable.ic_writing,value=if(memoOpen)"收起"else "展开",arrow=false){memoOpen=!memoOpen}
            if(memoOpen){
                Field(e.memo,"例如，材料 2 提到的时间、对象和限制",multi=true,minLines=3,limit=4000){setDraft(e.copy(memo=it))}
                Gap(6);Hint("与这道题一起保存在本机和备份中，AI 点评时不发送摘记。")
            }
            if(!e.submitted){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    LabelLeft("我的作答",Modifier.weight(1f))
                    Inline(if(timed)"暂停计时"else if(remain==0)"时间已到"else if(e.seconds>0)"继续计时"else"开始计时",icon=R.drawable.ic_clock,enabled=remain>0){timed=!timed}
                }
                Field(e.body,"在这里落笔，返回后保留草稿。",multi=true,minLines=6,limit=5000){t->setDraft(e.copy(body=t))}
                Gap(9);Hint("计时自选，离开时暂停。到时保留现有内容，由你决定何时交卷。")
                if(e.seconds>0)Inline("重新计时",icon=R.drawable.ic_rotate_clockwise){
                    timed=false;s.confirm("清零本次计时？","文字不会丢失。","清零"){setDraft(e.copy(seconds=0));keep()}
                }
            }else{
                Label("本次作答","$words 字 · 计时 "+secText(e.seconds))
                SelectionContainer{Txt(e.body,size=17)}
                if(words>w.limit)Hint("比字数上限多 "+(words-w.limit)+" 字。",color=pens.rust)
                if(e.first!=""&&e.first!=e.body){
                    Inline(if(opened)"收起首稿"else"对照首稿",icon=R.drawable.ic_history){opened=!opened}
                    if(opened)SheetNote{SelectionContainer{Txt(e.first)};Hint(e.first.written().toString()+" 字")}
                }
                AskTutor(w.teach(e.body))
                Label("核对要点","已勾 "+e.points.size+" / "+w.criteria.size)
                Hint("勾选自己写到的内容。意思相同的表述也算，这里不做自动评分。")
                w.criteria.forEachIndexed{i,point->
                    val checked=i in e.points
                    Row(Modifier.fillMaxWidth().semantics{selected=checked}.clickable{
                        setDraft(e.copy(points=if(checked)e.points-i else e.points+i));keep()
                    }.padding(vertical=13.dp)){
                        Glyph(if(checked)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,23)
                        Space(10);Txt(point,Modifier.weight(1f))
                    };Rule()
                }
                if(w.sample.isNotBlank()){
                    Label("参考作答",w.sample.written().toString()+" 字")
                    SheetNote{SelectionContainer{Txt(w.sample)}}
                }
                group?.let{g->
                    val other=(1 until g.count).map{g.id((w.id.substringAfter('.').toInt()+it)%g.count)}.firstOrNull{b.essays.byId(it)?.submitted!=true}
                    if(other!=null)Line("同一材料继续练","${writingSkills[other.substringAfter('.').toInt()]} · "+g.label,R.drawable.ic_writing){
                        keep();s.swap("essay",other)
                    }
                }
                Gap(18)
                Primary("修改本次作答"){revise(false)}
                Gap(9)
                Primary("隐藏首稿再写",outline=true){
                    s.confirm("开始重写？","首稿会一直保留。新的修改稿将替换上一次修改稿。","重写"){revise(true)}
                }
            }
        }
    }
}
@Composable private fun LabelLeft(text:String,mod:Modifier)=Txt(text,mod,size=17,bold=true)

