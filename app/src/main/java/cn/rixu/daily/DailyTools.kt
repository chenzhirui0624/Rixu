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


@Composable fun TimerPage(d:Dest){
    val s=ui;val b=book;val cfg=b.config
    val t=b.task(d.id)
    val f=b.activeFocus()
    val tick=if(f!=null&&f.until!=0L&&s.active)key(f.id,f.until){liveClock()}else now()
    var mins by rememberSaveable{mutableStateOf((t?.duration?.coerceAtMost(cfg.focusDefault)?:cfg.focusDefault).toString())}
    var title by rememberSaveable{mutableStateOf(t?.title?:d.text)}
    val minutes=mins.toIntOrNull()?:0
    val total=f?.total?:minutes*60
    val left=f?.remaining(tick)?:total
    val today=b.focus.filter{it.completed>0&&it.completed.local().toLocalDate().toString()==dayNow()}
    val next=b.task(f?.target.orEmpty())
    fun conclude(mark:Boolean){
        if(f==null)return
        s.saveAndBack(if(mark)"专注和待办已完成" else "已记录本次专注"){old->
            old.endStep(f.id,mark)
        }
    }
    fun finish(){
        if(f!=null&&next!=null&&!next.done){
            s.confirm("这件待办也完成了吗？","若尚未完成，选择取消，再点「只记录时长」。","一起完成"){conclude(true)}
        }else conclude(false)
    }
    val one=next?.steps?.byId(f?.stepKey.orEmpty())
    val more=next?.steps?.firstOrNull{it.id!=one?.id&&!it.done}
    val stepMode=f!=null&&f.stepKey.isNotEmpty()
    var awake by rememberSaveable{mutableStateOf(false)}
    val keepAwake=awake&&s.active&&f!=null&&f.until>0L&&left>0
    val view=LocalView.current
    DisposableEffect(view,keepAwake){
        val original=view.keepScreenOn
        if(keepAwake)view.keepScreenOn=true
        onDispose{if(keepAwake)view.keepScreenOn=original}
    }
    Pad(if(stepMode)"一步一步"else "专注计时"){
        if(stepMode&&next!=null){
            Txt(next.title,Modifier.fillMaxWidth(),15,pens.olive,align=TextAlign.Center)
            Txt(next.progressLabel(),Modifier.fillMaxWidth(),14,pens.soft,align=TextAlign.Center)
            Gap(9)
            Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max=300.dp).fillMaxWidth(.83f),
                horizontalArrangement=Arrangement.spacedBy(if(next.steps.size>18)2.dp else 5.dp)){
                next.steps.forEach{p->
                    val ink=when{p.done->pens.olive;one?.id==p.id->pens.rust;else->pens.rule}
                    Box(Modifier.weight(1f).height(5.dp).background(ink,CircleShape))
                }
            }
            Gap(10)
        }
        if(f!=null&&d.id!=""&&f.target!=d.id)Hint("还有一次专注未结束。结束后就能切换到这件事。")
        if(f==null)Field(title,"这段时间想做什么？（可不填）"){title=it}
        else Txt(f.name,Modifier.fillMaxWidth(),20,serif=true,align=TextAlign.Center)
        Gap(28)
        Box(Modifier.align(Alignment.CenterHorizontally).size(208.dp),contentAlignment=Alignment.Center){
            CircularProgressIndicator(progress={if(total<=0)0f else (left.toFloat()/total).coerceIn(0f,1f)},
                modifier=Modifier.fillMaxSize(),strokeWidth=5.dp,trackColor=pens.rule)
            Column(horizontalAlignment=Alignment.CenterHorizontally){
                Txt(secText(left),size=if(left>=6000)28 else 34,serif=true)
                Hint(when{f==null->"分钟 / 秒";left<=0->if(stepMode)"这一步时间到"else "去歇一会儿吧";f.until==0L->"已暂停";else->"专注中"})
            }
        }
        Gap(24)
        if(f==null){
            val choices=listOf("5","10","15","25","45","60")
            ChoiceGrid(choices.map{"$it 分"},choices.indexOf(mins)){mins=choices[it]}
            Gap()
            Field(mins,"自定分钟，1 到 240",numeric=true,limit=3){mins=it.filter(Char::isDigit)}
            Gap(14)
            Primary("开始专注",icon=R.drawable.ic_player_play,enabled=minutes in 1..240){
                val item=Focus(target=t?.id.orEmpty(),name=title.ifBlank{"自由专注"},total=total,left=total,until=now()+total*1000L)
                s.update{if(it.activeFocus()==null)it.copy(focus=it.focus+item,config=it.config.copy(focusDefault=minutes))else it}
                if(!s.app.notifyOn())s.notifications?.invoke()
            }
        }else if(stepMode){
            if(one!=null&&!one.done){
                if(more!=null){
                    Txt("下一步   "+more.title+"   "+durationText(more.minutes),Modifier.fillMaxWidth(),15,pens.soft,align=TextAlign.Center)
                    Gap(12)
                    Primary("完成这步，开始下一步",icon=R.drawable.ic_check){
                        s.update{it.endStep(f.id,true,true)}
                    }
                    Inline("只完成这一步"){s.saveAndBack("已完成这一步"){it.endStep(f.id,true)}}
                }else Primary("完成最后一步",icon=R.drawable.ic_check){
                    s.saveAndBack("整组清单已完成"){it.endStep(f.id,true)}
                }
            }else Hint(if(one==null)"原步骤已调整，可以结束计时。"else "这一步已勾选，可以结束计时。")
            FlowRow(horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
                if(left>0)Inline(if(f.until==0L)"继续"else "暂停",icon=if(f.until==0L)R.drawable.ic_player_play else R.drawable.ic_player_pause){
                    s.update{it.changeTimer(f.id)}
                }
                if(f.total<=86100)Inline("加 5 分钟",icon=R.drawable.ic_plus){s.update{it.changeTimer(f.id,5)}}
                Inline("结束计时",color=pens.soft){conclude(false)}
            }
            Hint("结束计时只保留已用时间，不会代你勾选。")
        }else{
            if(left>0){
                Buttons(if(f.until==0L)"继续" else "暂停","提前结束",{
                    s.update{it.changeTimer(f.id)}
                },{
                    if(f.spent()<2)s.update{it.copy(focus=it.focus.dropId(f.id))}else finish()
                })
            }else Primary("完成本次专注"){finish()}
            if(f.total<=86100)Inline("加 5 分钟",icon=R.drawable.ic_plus){s.update{it.changeTimer(f.id,5)}}
            if(next!=null&&!next.done)Inline("只记录时长"){conclude(false)}
            Inline("放弃本次",color=pens.soft){
                s.confirm("不记录这次专注？","会停止计时，待办状态保持不变。","放弃",true){s.update{it.copy(focus=it.focus.dropId(f.id))}}
            }
        }
        if(f!=null){
            if(stepMode&&next!=null&&next.steps.isNotEmpty()){
                var all by rememberSaveable(next.id){mutableStateOf(false)}
                Inline(if(all)"收起全部步骤"else "查看全部步骤",icon=if(all)R.drawable.ic_chevron_up else R.drawable.ic_chevron_down){all=!all}
                if(all){
                    next.steps.forEachIndexed{i,step->
                        val current=one?.id==step.id
                        val ink=when{step.done->pens.soft;current->pens.rust;else->pens.ink}
                        Row(Modifier.fillMaxWidth().padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                            if(step.done)Glyph(R.drawable.ic_check,18,pens.olive)
                            else if(current)Glyph(R.drawable.ic_focus_2,18,pens.rust)
                            else Txt((i+1).toString(),Modifier.width(18.dp),14,ink)
                            Space(8)
                            Txt(step.title,Modifier.weight(1f),15,ink,bold=current,through=step.done)
                            Space(10)
                            Txt(durationText(step.minutes),size=14,color=ink)
                        }
                    }
                    Gap(10)
                }
            }
            Flag("计时时保持亮屏",awake,"暂停、时间到或离开此页后恢复系统设置。"){awake=it}
        }
        Gap(10)
        if(!s.app.notifyOn())Hint("通知未开启，后台计时照常，到点后请回到这里确认。")
        else if(!s.app.precise())Hint("系统可能延后通知。可在提醒设置里允许准时提醒。")
        if(today.isNotEmpty()){
            Label("今日专注",durationText((today.sumOf{it.spent()}+59)/60))
            today.asReversed().take(20).forEach{Line(it.name,it.started.stamp(),value=secText(it.spent()))}
        }
    }
}
@Composable fun NotePage(d:Dest){
    val s=ui;val b=book
    if(d.name=="notes"){
        var key by rememberSaveable{mutableStateOf("")}
        val list=b.notes.filter{it.title.contains(key,true)||it.body.contains(key,true)||it.kind.contains(key)}.sortedByDescending{it.modified}
        BaseList("速记与模板",actions={Tool(R.drawable.ic_plus,"新建速记"){s.open("note")}}){
            item{
                Field(key,"搜索速记与模板"){key=it}
                Gap(15);Buttons("新速记","建模板",{s.open("note")},{s.open("note",num=1)})
                if(list.isEmpty())Empty("随手写下想法，或保存一份常用的日记格式。")
            }
            items(list,key={it.id}){n->Line(n.title.ifBlank{n.body.take(32)},n.kind+" · "+n.modified.stamp(),if(n.kind=="模板")R.drawable.ic_copy else R.drawable.ic_note){s.open("note",n.id)}}
        }
        return
    }
    val n=remember{b.notes.byId(d.id)?:Note(body=d.text,kind=if(d.num==1)"模板"else "速记")}
    var title by rememberSaveable{mutableStateOf(n.title)}
    var body by rememberSaveable{mutableStateOf(n.body)}
    var type by rememberSaveable{mutableStateOf(n.kind)}
    val current=n.copy(title=title.trim(),body=body,kind=type)
    val valid=body.isNotBlank()||title.isNotBlank()
    fun store(){
        if(valid)s.update{it.copy(notes=it.notes.put(current.copy(modified=now())))}
    }
    Pad("随手写",actions={
        if(b.notes.byId(n.id)!=null)Tool(R.drawable.ic_trash,"删除速记"){
            s.confirm("删除这份$type？","已引用的文字仍保留。","删除",true){s.saveAndBack{it.copy(notes=it.notes.dropId(n.id))}}
        }
        Inline("保存",enabled=valid){store();s.back()}
    }){
        Choices(listOf("速记","模板"),if(type=="模板")1 else 0){type=if(it==0)"速记" else "模板"}
        Gap(15);Field(title,"标题（可不填）"){title=it};Gap(10)
        Field(body,"写在这里…",multi=true,minLines=9){body=it}
        Gap(15)
        if(type=="模板")Hint("保存在这里的模板也可以在写日记时插入。")
        if(valid){
            if(body.length in 1..CLIP_MAX)Inline("统计和整理文字",icon=R.drawable.ic_writing){store();s.open("cleanText",text=body)}
            Inline("用工作助手排版",icon=R.drawable.ic_file_text){
                store()
                s.board.remember("从速记打开",emptyList(),OfficeProposal.Write(OfficeDraft(title.ifBlank{"工作文稿"}.officeCut(100),OfficeType.DOC,body)),"速记内容已复制到本机文稿，修改不会覆盖原速记。")
            }
            Inline("转成待办",icon=R.drawable.ic_square_check){store();s.open("edit",task=Task(title=title.ifBlank{body.lineSequence().firstOrNull().orEmpty()}.take(180),notes=body,day=dayNow()))}
            Inline("写进今日日记",icon=R.drawable.ic_notebook){store();s.open("entry",b.dayEntry(dayNow())?.id.orEmpty(),dayNow(),listOf(title,body).filter{it!=""}.joinToString("\n"))}
        }
        Inline("查看全部速记和模板",icon=R.drawable.ic_notes){store();s.open("notes")}
    }
}
private data class Match(val name:String,val hint:String,val dest:Dest)
@Composable fun SearchPage(){
    val s=ui;val b=book
    var text by rememberSaveable{mutableStateOf("")}
    val q=text.trim()
    val locked=b.config.diaryLock&&!s.unlock
    val results by produceState(emptyList<Match>(),q,b,locked){
        value=emptyList()
        if(q.isNotEmpty()){
            delay(160)
            value=withContext(Dispatchers.Default){
                buildList {
                    fun has(vararg parts:String)=parts.any{it.contains(q,true)}
                    b.tasks.filter{has(it.title,it.notes,it.day)}.forEach{add(Match(it.title,"待办 · "+it.day.ifBlank{"待安排"},Dest("task",it.id)))}
                    b.goals.filter{has(it.title,it.detail)}.forEach{add(Match(it.title,"目标",Dest("goal",it.id)))}
                    if(!locked)b.diary.filter{it.deleted==0L&&has(it.day,it.text,it.mood,it.tags)}.forEach{
                        add(Match(it.day+" · 日记",it.text.take(40),Dest("entry",it.id,it.day)))}
                    b.notes.filter{has(it.title,it.body)}.forEach{add(Match(it.title.ifBlank{it.body.take(40)},it.kind,Dest("note",it.id)))}
                    b.words.filter{has(it.text,it.cn,it.context)}.forEach{add(Match(it.text,"词句 · "+it.cn,Dest("word",it.id)))}
                    b.resources.filter{has(it.title,it.notes,it.category,it.year,it.area,it.annotations.values.joinToString())}.forEach{add(Match(it.title,"资料 · "+it.category,Dest("resource",it.id)))}
                    b.errors.filter{has(it.title,it.reason,it.detail,it.solution)}.forEach{add(Match(it.title,"错题 · "+it.category,Dest("mistake",it.id)))}
                    s.course.lessons.filter{has(it.topic,it.title,it.phrase,it.gloss,it.example,it.lines.joinToString(),it.translations.joinToString())}
                        .forEach{add(Match(it.title,"职场英语 · "+it.topic,Dest("lesson",it.id)))}
                }.take(300)
            }
        }
    }
    BaseList("查找",top={
        Column(Modifier.fillMaxWidth().padding(18.dp,13.dp)){
            Field(text,"任务、笔记、词句或课程…",limit=100){text=it}
            if(locked)Inline("日记已隐藏，验证后搜索",icon=R.drawable.ic_lock){s.verify{}}
        }
    }){
        if(q!="")item{Hint("当前结果 ${results.size} 条，最多显示 300 条")}
        items(results){m->Line(m.name,m.hint){s.open(m.dest.name,m.dest.id,m.dest.day)}}
        if(q!="")item{Inline("在英汉词典中查找",icon=R.drawable.ic_book_2){s.open("dictionary",text=q)}}
    }
}

