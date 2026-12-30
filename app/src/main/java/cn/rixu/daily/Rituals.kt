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
import java.time.LocalDate

private data class Kind(val id:String,val title:String,val icon:Int,val tone:Int=0)
private val kinds=listOf(
    Kind("auto","自动",R.drawable.ic_leaf),Kind("sunrise","清晨",R.drawable.ic_sunrise,1),
    Kind("work","工作",R.drawable.ic_file_check,2),Kind("bag","出门",R.drawable.ic_backpack,3),
    Kind("food","吃饭",R.drawable.ic_bowl_chopsticks,1),Kind("water","喝水",R.drawable.ic_droplet,2),
    Kind("book","阅读",R.drawable.ic_book_2,3),Kind("learn","学习",R.drawable.ic_headphones,0),
    Kind("move","运动",R.drawable.ic_trees,0),Kind("meet","约见",R.drawable.ic_calendar,4),
    Kind("file","文件",R.drawable.ic_file_text,2),Kind("rest","休息",R.drawable.ic_sofa,3),
    Kind("shopping","购物",R.drawable.ic_shopping_bag,1),Kind("moon","夜晚",R.drawable.ic_moon,4),
    Kind("pet","宠物",R.drawable.ic_paw),Kind("chat","沟通",R.drawable.ic_message_circle,2),
    Kind("home","居家",R.drawable.ic_building_cottage,1),Kind("care","照顾自己",R.drawable.ic_heart,1),
    Kind("tree","日常",R.drawable.ic_plant),Kind("star","重要",R.drawable.ic_star,3)
)
private fun Task.kind():Kind{
    val tag=if(motif!=""&&motif!="auto")motif else when{
        title.hasAny("早上","晨间","起床","刷牙","洗漱")->"sunrise"
        title.hasAny("睡","晚安","熄灯")->"moon"
        title.hasAny("午餐","晚餐","吃","早餐","饭","点餐","做菜")->"food"
        title.hasAny("开会","会议","例会","面试","约","客户","培训","拜访")->"meet"
        title.hasAny("水","淋浴","洗")->"water"
        title.hasAny("跑步","健身","散步","锻炼","运动","瑜伽")->"move"
        title.hasAny("日记","写作","阅读","书")->"book"
        title.hasAny("出门","出发","证件","换衣","通勤","车","打包")->"bag"
        title.hasAny("快递","买","购物")->"shopping"
        title.hasAny("表","资料","材料","报告","合同","文件","周报")->"file"
        title.hasAny("消息","电话","邮件","回访","沟通")->"chat"
        title.hasAny("备考","复习","学","英语","英文","行测","申论","听力","单词","练习")->"learn"
        title.hasAny("放松","午休","休息")->"rest"
        title.hasAny("猫","狗","宠物")->"pet"
        title.hasAny("家","整理","打扫")->"home"
        title.hasAny("药","保健","检查","体检")->"care"
        title.hasAny("工作","上班","下班","办公")->"work"
        priority>=2||pin->"star"
        steps.isNotEmpty()->"tree"
        else->"auto"
    }
    return kinds.firstOrNull{it.id==tag}?:kinds.first()
}
@Composable private fun tone(n:Int):Color = when(n){
    1->pens.rust
    2->if(pens.dim)Color(0xFFA9CBDC)else Color(0xFF416D7A)
    3->if(pens.dim)Color(0xFFEAC489)else Color(0xFF916126)
    4->if(pens.dim)Color(0xFFD0BEDC)else Color(0xFF805775)
    else->pens.olive
}
@Composable internal fun TaskStamp(t:Task,size:Int=37){
    val k=t.kind()
    val ink=if(t.done)pens.soft else tone(if(t.tint in 0..4)t.tint else k.tone)
    Box(Modifier.size(size.dp).background(ink.copy(alpha=if(pens.dim).18f else .115f),CircleShape),Alignment.Center){
        Glyph(k.icon,(size*.55f).toInt(),ink)
    }
}
@Composable internal fun MarkCircle(on:Boolean,title:String,modifier:Modifier=Modifier,size:Int=42,click:()->Unit){
    val color=if(on)pens.olive else pens.soft.copy(.66f)
    val act=if(on)"取消完成 " else "完成 "
    Box(modifier.size(size.dp).clip(CircleShape).semantics{
        contentDescription=act+title
        stateDescription=if(on)"已完成"else "未完成"
        toggleableState=if(on)androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off
    }.clickable(role=Role.Checkbox,onClick=click),Alignment.Center){
        if(on)Box(Modifier.size(23.dp).background(color,CircleShape),Alignment.Center){Glyph(R.drawable.ic_check,16,pens.paper)}
        else Box(Modifier.size(22.dp).border(1.5.dp,color,CircleShape))
    }
}
@Composable internal fun Desk.runItem(t:Task,step:DayStep?=null):()->Unit={
    val live=r.books.value?.activeFocus()
    if(live!=null){
        if(live.target!=t.id||step!=null&&live.stepKey!=step.id)
            notify("「"+live.name.take(14)+"」还在计时，结束后可以切换")
        open("focus")
    }else{
        work("开始计时"){
            r.commit{it.beginStep(t.id,step?.id.orEmpty())}
            open("focus",t.id)
            if(!app.notifyOn())notifications?.invoke()
        }
    }
}
@Composable internal fun StepsList(t:Task,run:Boolean=true){
    val s=ui
    val active=book.activeFocus()
    Column{
        t.steps.forEach{p->
            key(p.id){
                val current=active?.target==t.id&&active.stepKey==p.id
                val doCheck={
                    s.update{it.toggleStep(t.id,p.id,!p.done)}
                    Unit
                }
                Row(Modifier.fillMaxWidth().heightIn(min=47.dp),verticalAlignment=Alignment.CenterVertically){
                    if(run&&!p.done){
                        if(current)Tool(R.drawable.ic_focus_2,"回到计时",Modifier.size(41.dp),pens.rust,19){s.open("focus")}
                        else Tool(R.drawable.ic_player_play,"计时 "+p.title,Modifier.size(41.dp),pens.olive,17,click=s.runItem(t,p))
                    }else if(run){Box(Modifier.size(41.dp),Alignment.Center){Glyph(R.drawable.ic_check,16,pens.olive)}}else Space(9)
                    Column(Modifier.weight(1f).clip(corner).clickable(onClick=doCheck).padding(vertical=7.dp)){
                        Txt(p.title,size=15,color=if(p.done)pens.soft else pens.ink,through=p.done)
                    }
                    Space(4)
                    Txt("${p.minutes} 分",size=13,color=pens.soft)
                    MarkCircle(p.done,p.title,click=doCheck)
                }
            }
        }
    }
}
@Composable internal fun StepFields(t:Task,showStart:Boolean=true,change:(Task)->Unit){
    var selecting by rememberSaveable{mutableStateOf(false)}
    var current by rememberSaveable{mutableStateOf("")}
    var bulk by rememberSaveable{mutableStateOf(false)}
    val s=ui
    fun accept(items:List<DayStep>){
        if(!items.validSteps()){s.notify("最多 32 步，总用时不超过一天");return}
        val done=if(items.isEmpty())t.done else items.all{it.done}
        change(t.copy(steps=items,duration=if(items.isEmpty())t.duration else items.sumOf{it.minutes},
            done=done,finished=if(done)t.finished.takeIf{it>0}?:now()else 0L))
    }
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).clip(corner).clickable{selecting=!selecting}.padding(vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically){
            TaskStamp(t,32);Space(8)
            Txt(if(t.motif==""||t.motif=="auto")"自动图标"else t.kind().title,size=15,color=pens.soft)
            Glyph(if(selecting)R.drawable.ic_chevron_up else R.drawable.ic_chevron_down,15)
        }
        if(t.steps.size<STEPS_LIMIT){
            if(t.steps.isEmpty()&&showStart)Inline("批量",color=pens.soft){bulk=true}
            Inline("添加步骤",icon=R.drawable.ic_plus){current="new"}
        }
    }
    if(selecting){
        val colors=listOf("自动","橄榄绿","陶红","湖蓝","琥珀","梅紫")
        Txt("标记颜色 · "+colors.getOrElse(t.tint+1){"自动"},size=14,color=pens.soft)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(3.dp)){
            colors.forEachIndexed{i,name->
                val chosen=i==t.tint+1
                val ink=tone(if(i==0)t.kind().tone else i-1)
                Box(Modifier.size(44.dp).clip(CircleShape).semantics{
                    contentDescription="颜色 "+name;selected=chosen
                }.clickable(role=Role.RadioButton){change(t.copy(tint=i-1))},Alignment.Center){
                    if(chosen)Box(Modifier.size(36.dp).border(1.5.dp,ink,CircleShape))
                    Box(Modifier.size(27.dp).background(if(i==0)pens.wash else ink,CircleShape),Alignment.Center){
                        if(i==0)Glyph(R.drawable.ic_leaf,17,ink)
                        else if(chosen)Glyph(R.drawable.ic_check,16,pens.paper)
                    }
                }
            }
        }
        Gap(6);Txt("图标",size=14,color=pens.soft)
    }
    if(selecting)FlowRow(horizontalArrangement=Arrangement.spacedBy(2.dp)){
        kinds.forEach{symbol->
            val chosen=symbol.id==t.motif.ifBlank{"auto"}
            Tool(symbol.icon,"图标 "+symbol.title,Modifier.size(45.dp).then(if(chosen)Modifier.background(pens.wash,CircleShape)else Modifier),
                tone(symbol.tone),23){selecting=false;change(t.copy(motif=symbol.id))}
        }
    }
    if(t.steps.isNotEmpty()){
        t.steps.forEachIndexed{i,part->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Txt("${i+1}",Modifier.width(23.dp),14,pens.soft)
                Row(Modifier.weight(1f).clip(corner).clickable{current=part.id}.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                    Txt(part.title,Modifier.weight(1f),15,through=part.done);Space(8)
                    Txt("${part.minutes} 分",size=13,color=pens.soft);Space(6);Glyph(R.drawable.ic_edit,16)
                }
                if(i>0)Tool(R.drawable.ic_arrow_up,"上移 "+part.title,Modifier.size(42.dp),size=18){
                    accept(t.steps.toMutableList().apply{add(i-1,removeAt(i))})
                }else Space(42)
                Tool(R.drawable.ic_minus,"移除 "+part.title,Modifier.size(38.dp),color=pens.rust,size=18){accept(t.steps.dropId(part.id))}
            }
            Rule()
        }
        Hint("${t.steps.size} 步共 "+durationText(t.steps.sumOf{it.minutes})+"，修改步骤后自动合计。",Modifier.padding(vertical=6.dp))
    }
    if(current!=""){
        val original=t.steps.byId(current)
        var title by rememberSaveable(current){mutableStateOf(original?.title.orEmpty())}
        var mins by rememberSaveable(current){mutableStateOf((original?.minutes?:5).toString())}
        val valid=title.isNotBlank()&&mins.toIntOrNull() in 1..240&&
            t.steps.sumOf{it.minutes}-(original?.minutes?:0)+(mins.toIntOrNull()?:0)<=1440
        Question(if(original==null)"添加步骤"else "编辑步骤",ok="保存",enabled=valid,close={current=""},body={
            Field(title,"比如带上证件",limit=120){title=it}
            Label("这一步用时","1–240 分")
            Field(mins,"分钟",numeric=true,limit=3){mins=it.filter(Char::isDigit)}
            Gap(10);Choices(listOf("2 分","5 分","10 分","15 分"),listOf("2","5","10","15").indexOf(mins)){
                mins=listOf(2,5,10,15)[it].toString()
            }
        }){
            val next=(original?:DayStep()).copy(title=title.trim(),minutes=mins.toInt())
            accept(t.steps.put(next));current=""
        }
    }
    if(bulk){
        var text by rememberSaveable{mutableStateOf("")}
        val pieces=text.split(Regex("[，、,。\n]+")).map{it.trim()}.filter{it!=""}
        Question("一次加几步","每行或每个逗号一件事。单步时间保存后可修改。","加入",enabled=pieces.size in 1..STEPS_LIMIT&&pieces.all{it.length<=120},
            close={bulk=false},body={
                Field(text,"洗漱，喝水，换衣服",multi=true,minLines=3,limit=1200){text=it}
                if(pieces.size>STEPS_LIMIT||pieces.any{it.length>120})Hint("最多 32 步，每步不超过 120 字",color=pens.rust)
            }){
            val proposed=pieces.map{DayStep(title=it,minutes=estimate(it))}
            accept(if(proposed.validSteps())proposed else pieces.map{DayStep(title=it)})
            bulk=false
        }
    }
}

@Composable internal fun RitualPage(d:Dest){
    val s=ui;val b=book
    val day=d.day.ifEmpty{dayNow()}.asDay()
    val mine=b.tasks.filter{it.repeat!=""&&(it.until==""||it.until>=day.toString())}
    BaseList("日常流程",actions={Inline("新建",icon=R.drawable.ic_plus){
        s.open("edit",day=day.toString(),task=Task(day=day.toString(),repeat="D",motif="tree"))}}){
        item{
            Line("说一组小事","把几件事放进一张能计时的清单",R.drawable.ic_mic){s.open("spoken",day=day.toString(),num=1)}
        }
        if(mine.isNotEmpty()){
            item{Label("我的重复安排",mine.size.toString()+" 组")}
            items(mine,key={it.id}){t->
                Row(Modifier.fillMaxWidth().clip(corner).clickable{s.open("routineDetail",t.id,day=day.toString())}
                    .padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                    TaskStamp(t);Space(12)
                    Column(Modifier.weight(1f)){
                        Txt(t.title,bold=true)
                        Hint(listOf(t.repeats(),t.minute.hm(),if(t.steps.isNotEmpty())"${t.steps.size} 步"else durationText(t.duration)).joinInfo())
                    }
                    Glyph(R.drawable.ic_chevron_right,19)
                }
                Rule()
            }
        }
        item{Gap(6);Label("从模板开始","可调整日期和步骤")}
        items(rituals,key={it.name}){r->
            val task=remember(r,day){r.task(day)}
            Row(Modifier.fillMaxWidth().clip(corner).clickable{s.open("edit",task=task)}.padding(vertical=13.dp),
                verticalAlignment=Alignment.CenterVertically){
                TaskStamp(task,42);Space(12)
                Column(Modifier.weight(1f)){
                    Txt(r.name,bold=true,size=17)
                    Gap(2)
                    Txt(task.steps.joinToString(" · "){it.title},size=14,color=pens.soft,lines=3)
                }
                Space(7);Txt(durationText(task.duration),size=13,color=pens.olive)
                Glyph(R.drawable.ic_chevron_right,16)
            }
            Rule()
        }
    }
}

@Composable internal fun RoutineDetail(d:Dest){
    val b=book;val s=ui
    val t=b.tasks.byId(d.id)
    if(t==null){Pad("日常流程"){Empty("这组安排已移除。")};return}
    val selected=maxOf(d.day.ifBlank{dayNow()}.asDay(),t.day.asDay())
    val first=(0L..366L).asSequence().map{selected.plusDays(it)}.firstOrNull{t.happens(it)}
    Pad("管理重复安排"){
        Gap(8)
        Row(verticalAlignment=Alignment.CenterVertically){
            TaskStamp(t,46);Space(11)
            Column(Modifier.weight(1f)){Txt(t.title,size=21,bold=true);Hint(listOf(t.repeats(),t.slotText(),durationText(t.duration)).joinInfo())}
        }
        if(t.steps.isNotEmpty()){
            Label("固定步骤")
            t.steps.forEachIndexed{i,p->Line("${i+1}   "+p.title,value=durationText(p.minutes))}
        }
        Gap(14)
        if(first!=null){
            val each=t.forDate(first)
            Primary("从 "+first.cn()+" 起调整",icon=R.drawable.ic_edit){
                s.open("edit",each.id,num=1,task=each.copy(repeat=t.repeat,until=t.until))
            }
            Gap(10)
            Hint("已勾选或单独调整过的日期保留原记录。")
            Line("只查看 "+first.cn()+" 这一次",icon=R.drawable.ic_calendar){s.open("task",each.id)}
            Inline("从 "+first.cn()+" 起停止重复",color=pens.rust,icon=R.drawable.ic_minus){
                s.confirm("停止这组安排？","过去的记录和单独调整过的日期会保留。","停止重复",true){
                    s.saveAndBack("已停止重复"){it.putTask(null,each.id,true)}
                }
            }
        }else Hint("之后没有未调整的日期了。")
        Line("复制为新流程",icon=R.drawable.ic_copy){
            s.open("edit",task=t.copy(id=uid(),day=dateForRepeat(selected,t.repeat).toString(),until="",
                skips=emptySet(),done=false,finished=0,steps=t.steps.fresh(),source="",origin="",created=now()))
        }
    }
}
