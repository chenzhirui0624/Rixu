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

import android.speech.RecognizerIntent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.encodeToString
import androidx.compose.ui.text.style.TextAlign

private val requestsSave=Saver<List<DayRequest>,String>({codec.encodeToString(it)},{codec.decodeFromString<List<DayRequest>>(it)})
private val requestSave=Saver<DayRequest,String>({codec.encodeToString(it)},{codec.decodeFromString<DayRequest>(it)})
private val examples=listOf(
    "出门前" to "明天下午四点有预约，三点二十出门。出门前要洗头、换衣服、准备证件和充电宝，再留半小时吃饭。",
    "临时加一件" to "下午找个空档拿快递，晚上七点提醒我打电话",
    "晨间流程" to "每天早上七点喝水、洗漱、吃早餐、换衣服",
    "工作安排" to "明天上午九点开会半小时，下午两点拜访客户，整理周报四十分钟"
)
@Composable internal fun SpeakSheet(d:Dest){
    val s=ui;val b=book;val ctx=LocalContext.current
    val focus=LocalFocusManager.current
    var text by rememberSaveable{mutableStateOf(d.text)}
    var day by rememberSaveable{mutableStateOf(d.day.ifBlank{dayNow()})}
    var where by rememberSaveable{mutableStateOf(WhereDay.FIT)}
    var flow by rememberSaveable{mutableStateOf(d.num==1)}
    var ask by rememberSaveable{mutableStateOf(false)}
    var initialSpeech by rememberSaveable{mutableStateOf(d.num==2)}
    var gap by rememberSaveable{mutableIntStateOf(b.config.pauseGap)}
    var requests by rememberSaveable(stateSaver=requestsSave){mutableStateOf(emptyList())}
    var reviewing by rememberSaveable{mutableStateOf(false)}
    var online by rememberSaveable{mutableStateOf(false)}
    var error by rememberSaveable{mutableStateOf("")}
    var original by rememberSaveable{mutableStateOf("")}
    var spokenAt by rememberSaveable{mutableStateOf("")}
    var inFlight by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    var job by remember{mutableStateOf<Job?>(null)}
    val link by produceState<ApiLink?>(null,s.externalReturn){
        value=withContext(Dispatchers.IO){runCatching{s.r.vault.link(RHYTHM_SLOT)}.getOrNull()}
    }
    val mic=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){a->
        if(a.resultCode==android.app.Activity.RESULT_OK){
            val words=a.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            when{
                words.isBlank()->error="没听清，试试再说一次。"
                text.length+words.length+1>1200->error="这段话超过 1200 字，分两次试试。"
                else->{error="";text=if(text.isBlank())words else text.trimEnd()+"，"+words}
            }
        }
    }
    fun say(){
        focus.clearFocus()
        fun start(){
            runCatching{
                mic.launch(voiceRequest().putExtra(RecognizerIntent.EXTRA_PROMPT,"把要做的几件事一起说出来"))
            }.onFailure{error="这部手机没有可用的语音服务。可以用输入法的麦克风，也可以打字。"}
        }
        if(s.memory["speechNotice"]=="ok")start()else
            s.confirm("用手机听写？","调用系统的中文语音服务，优先离线识别。部分手机会联网处理声音。听写后可以改字。","开始说话"){
                s.memory["speechNotice"]="ok"
                start()
            }
    }
    LaunchedEffect(initialSpeech){if(initialSpeech){initialSpeech=false;say()}}
    fun plan(model:ApiLink?){
        if(inFlight)return
        if(text.isBlank()){error="先说说想做的事";return}
        focus.clearFocus()
        val words=text.trim()
        val date=day.asDay()
        val clock=LocalDateTime.now().withNano(0)
        val mode=where
        val routine=flow
        error="";inFlight=true
        job=scope.launch{
            try{
                val parsed=if(model==null)withContext(Dispatchers.Default){
                    planFromWords(words,date,clock,mode,routine)
                }else s.wire.arrangeDay(model,words,date,clock,mode,routine)
                ensureActive()
                original=words
                requests=parsed
                spokenAt=clock.toString()
                reviewing=true
                online=model!=null
            }catch(e:CancellationException){throw e}
            catch(e:Exception){error=explain(e,"没能排好。试试把几件事用逗号分开，或者明确写上日期和时间。")}
            finally{inFlight=false}
        }
    }
    fun back(){
        when{
            inFlight->{job?.cancel();job=null}
            reviewing->reviewing=false
            text.isNotBlank()&&text!=d.text->s.confirm("放弃这段安排？","还没有写入日程。","放弃",true){s.back()}
            else->s.back()
        }
    }
    val target=link
    GuardBack({back()}){
        if(reviewing){
            DayReview(requests,LocalDateTime.parse(spokenAt),gap,original,online,
                {requests=it},{gap=it},{reviewing=false})
        }else{
            Pad("一句话安排",actions={
                if(!inFlight)Tool(R.drawable.ic_settings_2,"日程模型设置"){s.open("binding",RHYTHM_SLOT)}
            }){
                Row(Modifier.fillMaxWidth().heightIn(min=42.dp).clip(corner).clickable(enabled=!inFlight){
                    ctx.datePicker(day){day=it}
                },verticalAlignment=Alignment.CenterVertically){
                    Glyph(R.drawable.ic_calendar,18);Space(7)
                    Txt(day.asDay().dayCaption(),Modifier.weight(1f),16,pens.olive,bold=true)
                    Glyph(R.drawable.ic_chevron_down,17)
                }
                Gap(5)
                Column(Modifier.background(pens.white,RoundedCornerShape(16.dp)).border(1.dp,pens.rule,RoundedCornerShape(16.dp)).padding(9.dp)){
                    if(inFlight)Txt(text,Modifier.padding(11.dp),16)else
                        Field(text,"说一件事，或把一整天的安排写在这里…",multi=true,minLines=4,limit=1200){text=it;error=""}
                    Gap(3)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        if(!inFlight)Inline(if(text.isBlank())"按这里说话"else "接着说",icon=R.drawable.ic_mic){say()}
                        Spacer(Modifier.weight(1f))
                        if(text.isNotEmpty()&&!inFlight)Inline("清空",color=pens.soft){text="";error=""}
                    }
                }
                if(error!=""){Gap(10);Hint(error,color=pens.rust)}
                if(inFlight){
                    Gap(16)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)
                        Space(9);Txt("正在整理…",Modifier.weight(1f),15)
                        Inline("停止"){job?.cancel()}
                    }
                }else{
                    Label("怎么安排")
                    Choices(listOf("找空档","当天随时","待安排"),where.ordinal){where=WhereDay.entries[it]}
                    Gap(7)
                    Hint(when(where){
                        WhereDay.FIT->"未指定时刻的事自动找空档。原话有日期就按原话。"
                        WhereDay.ANYTIME->"保留明确时间，其他列在当天的「随时」。"
                        WhereDay.LATER->"本批全部只记待办，不设置日期、时间和提醒。"
                    })
                    if(flow||ask)Flag("合成一组步骤",flow,"适合晨间准备或睡前流程，重复周期可在预览里改。"){flow=it}
                    else Inline("合成一组步骤",icon=R.drawable.ic_list_check,color=pens.soft){ask=true;flow=true}
                    Gap(10)
                    Primary("本机整理",enabled=text.isNotBlank(),icon=R.drawable.ic_calendar_week){plan(null)}
                    if(target!=null){
                        Gap(8)
                        Primary("用 AI 编排",enabled=text.isNotBlank(),outline=true,icon=R.drawable.ic_wand){
                            focus.clearFocus()
                            s.confirm("交给 "+target.model.take(44)+" 编排？","将这段文字、手机时间和所选日期发送到 "+target.host()+"。已有日程留在本机，确认后才会写入。","发送"){
                                plan(target)
                            }
                        }
                    }
                    if(requests.isNotEmpty())Inline("回到上次预览",icon=R.drawable.ic_history){reviewing=true}
                    Label("试试这样说","点一下填入")
                    examples.forEachIndexed{i,e->
                        Line(e.first,e.second,arrow=false){
                            fun fill(){text=e.second;flow=i==2;where=WhereDay.FIT;error=""}
                            if(text.isNotBlank()&&text!=e.second)s.confirm("换成这段示例？","将替换输入框中的文字。","换成示例"){fill()}else fill()
                        }
                    }
                    if(target==null)Line("连接日程模型","复杂口述可以用自己的模型整理。",R.drawable.ic_wand){s.open("binding",RHYTHM_SLOT)}
                }
            }
        }
    }
}

@Composable private fun DayReview(data:List<DayRequest>,clock:LocalDateTime,gap:Int,words:String,online:Boolean,
    change:(List<DayRequest>)->Unit,adjust:(Int)->Unit,back:()->Unit){
    val s=ui;val b=book
    val tick=if(s.active)liveClock(60000L).local()else LocalDateTime.now()
    var edit by rememberSaveable{mutableStateOf("")}
    var full by rememberSaveable{mutableStateOf(false)}
    var tune by rememberSaveable{mutableStateOf(false)}
    val context=LocalContext.current
    var groupEdit by rememberSaveable{mutableStateOf<String?>(null)}
    var adding by rememberSaveable(stateSaver=requestSave){mutableStateOf(DayRequest(Task()))}
    val slots=remember(data,b.tasks,b.goals,gap,tick){b.propose(data,tick,gap)}
    val chosen=slots.filter{it.request.include}
    val ordered=slots.sortedWith(compareBy<PreviewSlot>{it.task.day.ifBlank{"9999-12-31"}}.thenBy{if(it.task.minute<0)1440 else it.task.minute})
    val caution=chosen.filter{it.caution!=""}
    val stale=tick.toLocalDate()!=clock.toLocalDate()
    val canSave=chosen.isNotEmpty()&&chosen.none{it.task.minute+it.task.duration>1440}
    val changing=if(edit=="+")adding else data.find{it.task.id==edit}
    if(changing!=null){
        GuardBack({edit=""}){
            EditSlot(changing,slots.firstOrNull{it.task.id==edit}?.task?:changing.task,edit=="+"){
                change(if(edit=="+")data+it else data.map{p->if(p.task.id==edit)it else p})
                edit=""
            }
        }
        return
    }
    fun commit(){
        val all = chosen.map { it.task }
        val ids = all.mapTo(mutableSetOf()) { it.id }
        val firstDate = all.map { it.day }.filter { it.isNotBlank() }.minOrNull()
        s.work("保存日程"){
            val saved=s.r.commit{book->
                book.acceptDay(slots,b).copy(config=book.config.copy(pauseGap=gap))
            }
            s.working=""
            s.tab("home")
            if(firstDate!=null)s.selectDay(firstDate.asDay())else s.open("pending")
            if(all.any{it.alert>=0}&&!s.app.notifyOn())s.notifications?.invoke()
            val whenText=firstDate?.asDay()?.dayCaption()?:"待安排"
            s.notify("已加入 ${all.size} 件 · $whenText"){
                s.work("撤销日程"){
                    s.r.commit{live->
                        need(ids.all{live.tasks.byId(it)==saved.tasks.byId(it)}&&live.focus.none{it.target.substringBefore("@") in ids},
                            "部分安排已变更，为避免误删，请在清单中单独处理")
                        live.copy(tasks=live.tasks.filterNot{it.id in ids})
                    }
                }
            }
        }
    }
    fun confirm(){
        if(caution.isEmpty()&&!stale)commit()else{
            val details=buildList{
                if(stale)add("日期已变，请再核对「今天」和「明天」。")
                caution.take(6).forEach{add(it.task.title.take(22)+" · "+it.caution)}
                if(caution.size>6)add("还有 "+(caution.size-6)+" 项提示")
                add("已有安排不会移动。")
            }.joinToString("\n")
            s.confirm("按这份预览加入？",details,"确认加入"){commit()}
        }
    }
    groupEdit?.let{from->
        val members=data.count{it.task.day==from}
        val now=LocalDate.now()
        Question("一起改日期","这组共 $members 件。指定时刻保留，找空档的事项重新排。未勾选的仍不加入。","其他日期",
            close={groupEdit=null},body={
                listOf("今天","明天","后天").forEachIndexed{i,name->
                    val dest=now.plusDays(i.toLong())
                    Line(name,value=dest.cn()+" "+dest.weekName(),arrow=false){
                        change(data.moveGroup(from,dest))
                        groupEdit=null
                    }
                }
            }){
            groupEdit=null
            context.datePicker(from){change(data.moveGroup(from,it.asDay()))}
        }
    }
    BaseList("核对安排",actions={
        Inline("改原话",icon=R.drawable.ic_edit,click=back)
    },bottom={BottomSave("确认加入 ${chosen.size} 件",canSave){confirm()}}){
        item{
            Column(Modifier.fillMaxWidth().clip(corner).background(pens.wash).clickable{full=!full}.padding(13.dp,10.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Txt(if(online)"AI 建议"else "本机整理",Modifier.weight(1f),14,pens.olive,bold=true)
                    Txt("原话",size=13,color=pens.soft)
                    Glyph(if(full)R.drawable.ic_chevron_up else R.drawable.ic_chevron_down,16)
                }
                Gap(4);Txt(words,size=15,lines=if(full)60 else 2)
            }
            if(stale){Gap(10);Hint("手机日期已经改变，请核对日期或返回重排。",color=pens.rust)}
            if(data.any{it.flex}){
                Row(Modifier.fillMaxWidth().clip(corner).clickable{tune=!tune}.heightIn(min=45.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Txt(if(gap>0)"找空档时留 $gap 分钟"else "找空档时不留间隔",Modifier.weight(1f),14,pens.olive)
                    Glyph(R.drawable.ic_adjustments_horizontal,18)
                }
                if(tune){
                    val options=listOf(0,5,10,15,20,30)
                    Choices(options.map{if(it==0)"不留"else "$it 分"},options.indexOf(gap)){adjust(options[it])}
                    Gap(7)
                    Hint("仅影响自动找的空档，手动指定的时间不变。")
                }
            }
            if(chosen.any{it.task.repeat!=""}){
                Hint("重复安排按首日核对，后续可逐天调整。",Modifier.padding(vertical=7.dp))
            }
        }
        ordered.groupBy{it.task.day}.forEach{(date,group)->
            item("head-"+date){
                Row(Modifier.fillMaxWidth().heightIn(min=51.dp),verticalAlignment=Alignment.CenterVertically){
                    Txt(if(date=="")"待安排"else date.asDay().dayCaption(),Modifier.weight(1f),16,bold=true)
                    Inline(if(date=="")"选日期"else if(group.size<2)"改日期"else "整组改期",icon=R.drawable.ic_calendar){groupEdit=date}
                }
            }
            items(group,key={it.task.id}){slot->
                val r=slot.request;val t=slot.task
                val enabled=r.include
                Column(Modifier.fillMaxWidth().padding(vertical=4.dp).clip(RoundedCornerShape(16.dp))
                    .background(pens.white).alpha(if(enabled)1f else .65f)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(43.dp).clip(CircleShape).clickable(role=Role.Checkbox){
                            change(data.map{if(it.task.id==t.id)it.copy(include=!enabled)else it})
                        }.semantics{stateDescription=if(enabled)"已选"else "未选"},Alignment.Center){
                            Glyph(if(enabled)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,24,
                                if(enabled)pens.olive else pens.soft,if(enabled)"不加入 "+t.title else "加入 "+t.title)
                        }
                        Row(Modifier.weight(1f).clickable(role=Role.Button,onClickLabel="修改安排"){edit=t.id}
                            .padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){
                                Txt(t.title,size=16,bold=true)
                                Txt(listOf(t.slotText(),durationText(t.duration)).joinInfo(),size=15,color=pens.olive)
                                if(slot.message!="")Txt(slot.message,size=13,color=pens.soft)
                                if(t.steps.isNotEmpty())Txt(t.steps.joinToString(" · "){it.title},size=14,color=pens.soft,lines=5)
                                if(slot.caution!="")Txt(slot.caution,size=14,color=pens.rust)
                            }
                            Box(Modifier.width(39.dp),Alignment.Center){Glyph(R.drawable.ic_edit,17,pens.olive,"修改 "+t.title)}
                        }
                    }
                }
            }
        }
        item{
            if(data.size<32)Inline("再加一件",icon=R.drawable.ic_plus){
                val day=chosen.lastOrNull()?.task?.day?:data.first().task.day
                adding=DayRequest(Task(day=day),flex=day!="")
                edit="+"
            }
            Hint("点事项改时间和用时。取消勾选的事项不会加入。")
            Gap(10)
        }
    }
}
@Composable private fun EditSlot(initial:DayRequest,placed:Task,adding:Boolean,save:(DayRequest)->Unit){
    var r by rememberSaveable(stateSaver=requestSave){mutableStateOf(initial)}
    val t=r.task
    var mins by rememberSaveable{mutableStateOf(t.duration.toString())}
    val duration=mins.toIntOrNull()?:0
    val start=t.minute
    val fixed=start>=0&&!r.flex
    val ok=t.title.isNotBlank()&&duration in 1..1440&&(!fixed||start+duration<=1440)&&(!r.flex||r.first+duration<=r.last)
    fun update(block:(Task)->Task){r=r.copy(task=block(t))}
    val mode=when{t.day==""->3;r.flex->0;fixed->1;else->2}
    Pad(if(adding)"再加一件"else "调整这件事",bottom={BottomSave(if(adding)"放进预览"else "更新预览",ok){
        save(r.copy(task=t.copy(title=t.title.trim(),duration=duration,alert=if(r.alarm)t.alert.coerceAtLeast(0)else -1),
            include=true,suggested=false,reason=""))
    }}){
        Field(t.title,"要做什么？",limit=280){value->update{it.copy(title=value)}}
        Gap(12)
        Choices(listOf("找空档","指定时间","随时","待安排"),mode){n->
            val date=if(n==3)""else t.day.ifBlank{dayNow()}
            r=r.copy(flex=n==0,towardEnd=false,first=480,last=1320,task=t.copy(day=date,minute=if(n==1)placed.minute.takeIf{it>=0}?:540 else -1,
                repeat=if(n==3)""else t.repeat),alarm=r.alarm&&n<2)
        }
        if(mode<3)DayChoice("日期",t.day,clear=false){date->update{it.copy(day=dateForRepeat(date.asDay(),t.repeat).toString())}}
        if(fixed)TimeChoice("开始时间",start,clear=false){m->update{it.copy(minute=m)}}
        if(mode==0){
            TimeChoice("最早开始",r.first,clear=false){m->r=r.copy(first=m)}
            TimeChoice("最晚结束",r.last.coerceAtMost(1439),clear=false){m->r=r.copy(last=m)}
        }
        Label("预计用时","分钟")
        Field(mins,"1 至 1440",numeric=true,limit=4){mins=it.filter(Char::isDigit)}
        Gap(8);val choices=listOf(5,10,15,20,30,45,60)
        Choices(choices.map{"$it 分"},choices.indexOf(duration)){mins=choices[it].toString()}
        if(fixed&&start+duration>1440)Hint("时间跨天，请选更早的时间或缩短用时。",color=pens.rust)
        if(r.flex&&r.first+duration>r.last)Hint("时间段太短，请调整可用时段。",color=pens.rust)
        if(mode<2){
            Flag("提醒",r.alarm){r=r.copy(alarm=it)}
            if(r.alarm){
                val options=listOf(0,5,10,15,30,60)
                Choices(options.map{if(it==0)"准时"else "提前 $it 分"},options.indexOf(t.alert.coerceAtLeast(0))){
                    i->update{it.copy(alert=options[i])}
                }
            }
        }
        if(mode<3){
            Label("重复",t.repeats())
            val rules=listOf("","D","12345","67")
            Choices(listOf("一次","每天","工作日","周末"),rules.indexOf(t.repeat)){i->
                update{it.copy(repeat=rules[i],day=dateForRepeat(it.day.asDay(),rules[i]).toString())}
            }
            Gap(12)
        }
        StepFields(t){next->
            if(next.steps!=t.steps)mins=next.duration.toString()
            r=r.copy(task=next)
        }
    }
}
