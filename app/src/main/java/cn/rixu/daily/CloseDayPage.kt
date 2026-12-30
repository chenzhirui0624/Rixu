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


import java.time.LocalDate
import java.time.LocalDateTime

@Composable internal fun CloseDayPage(d:Dest){
    val b=book;val s=ui;val context=LocalContext.current
    val day=d.day.asDay()
    val tick=if(s.active)liveClock(60000).local()else LocalDateTime.now()
    val today=tick.toLocalDate()
    val earliest=maxOf(today,day.plusDays(1))
    var dest by rememberSaveable(d.day){mutableStateOf(earliest.toString())}
    var fixed by rememberSaveable{mutableStateOf(false)}
    var checked by rememberSaveable(d.day){mutableStateOf(arrayListOf<String>())}
    val plan=remember(day,dest,tick,fixed,checked,b.tasks,b.goals,b.focus,b.config.pauseGap){
        b.closeDay(day,dest.asDay(),checked,fixed,tick)
    }
    val possible=plan.choices.map{it.from.id}
    val picked=checked.filter{it in possible}
    val selected=plan.moves
    val active=selected.isNotEmpty()&&selected.size==picked.size&&plan.target>=earliest
    val entry=b.dayEntry(d.day)
    val targetLabel=when(plan.target){today->"今天";today.plusDays(1)->"明天";else->plan.target.cn()}
    fun select(group:List<String>){checked=ArrayList(group.take(32))}
    fun move(){
        val chosen=picked.toSet()
        val style=fixed
        s.work("移动日程"){
            val saved=s.r.commit{it.applyClosing(plan,b,chosen,style)}
            s.working=""
            s.tab("home");s.selectDay(plan.target)
            s.notify("已移到 $targetLabel · ${chosen.size} 件"){
                s.work("撤销改期"){
                    s.r.commit{it.undoClosing(b,saved,chosen)}
                    s.selectDay(day)
                }
            }
        }
    }
    fun confirm(){
        val lines=selected.take(6).map{row->row.from.title.take(22)+"  "+row.to!!.slotText()+
            if(row.note.isNotBlank())"\n"+row.note else ""}
        val count=selected.size
        val extra=if(count>6)"\n还有 ${count-6} 件"else ""
        val cautions=selected.drop(6).count{it.note.isNotBlank()}
        val more=if(cautions>0)"，其中 $cautions 件有提示"else ""
        s.confirm("移到 ${plan.target.cn()}？",lines.joinToString("\n")+extra+more+"\n\n保留已做的步骤和截止时间，提醒随日程移动。","移动 $count 件"){move()}
    }
    BaseList("一天回顾",actions={
        Inline(if(entry==null)"写日记"else "看日记",icon=R.drawable.ic_pencil){s.open("entry",entry?.id.orEmpty(),d.day)}
    },bottom={
        if(possible.isNotEmpty())BottomSave(when{
            picked.isEmpty()->"选择要改期的事"
            !active->"还有 ${picked.size-selected.size} 件要调整"
            else->"移到$targetLabel · ${selected.size} 件"
        },active){confirm()}
    }){
        item("summary"){
            Column(Modifier.fillMaxWidth().background(pens.wash,RoundedCornerShape(20.dp)).padding(17.dp,14.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Glyph(R.drawable.ic_moon,18,pens.olive);Space(7)
                    Txt(day.dayCaption(today),Modifier.weight(1f),15,pens.olive)
                }
                Gap(10)
                Txt(when{
                    plan.count==0->"这一天留了白"
                    plan.open.isEmpty()->"这一天的事都做完了"
                    plan.finished.isEmpty()->"还有 ${plan.open.size} 件事"
                    else->"完成了 ${plan.finished.size} 件"
                },size=23,serif=true)
                if(plan.count>0){
                    Gap(11)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.weight(1f).height(5.dp).background(pens.paper,CircleShape)){
                            if(plan.finished.isNotEmpty())Box(Modifier.fillMaxHeight()
                                .fillMaxWidth(plan.finished.size.toFloat()/plan.count).background(pens.olive,CircleShape))
                        }
                        Space(10)
                        Txt("${plan.finished.size} / ${plan.count}",size=13,color=pens.olive)
                    }
                }
                if(plan.spent>0){Gap(10);Txt("专注了 "+durationText(plan.spent),size=14,color=pens.soft)}
            }
        }
        if(plan.open.isNotEmpty()){
            item("destination"){
                val brief=when{
                    plan.target==today||plan.target==today.plusDays(1)->targetLabel+"  "+plan.target.cn()
                    plan.target.year!=today.year->plan.target.toString()
                    else->plan.target.cn()+"  "+plan.target.weekName()
                }
                FlowRow(Modifier.fillMaxWidth().heightIn(min=54.dp).clip(corner).clickable(role=Role.Button){
                    context.datePicker(dest){if(it.asDay()>=earliest)dest=it else s.notify("请选 "+earliest.cn()+" 或之后的日期")}
                }.padding(vertical=9.dp),horizontalArrangement=Arrangement.SpaceBetween,
                    verticalArrangement=Arrangement.spacedBy(4.dp),itemVerticalAlignment=Alignment.CenterVertically){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Glyph(R.drawable.ic_calendar,21);Space(10);Txt("移到哪天",size=16,bold=true);Space(5)
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Txt(brief,size=15,color=pens.olive);Space(3);Glyph(R.drawable.ic_chevron_right,17)
                    }
                }
                Rule()
                Gap(4)
                Choices(listOf("找空档","保留时刻"),if(fixed)1 else 0){fixed=it==1}
                Gap(8);Hint(if(fixed)"保留原来的时刻和「随时」。时间冲突会提示。"else "避开已有安排和截止时间。勾选后可以看到新时段。")
                if(dest<earliest.toString())Hint("日期已变，请重新选择。",color=pens.rust)
                Row(Modifier.fillMaxWidth().heightIn(min=50.dp),verticalAlignment=Alignment.CenterVertically){
                    Txt("还没做完",Modifier.weight(1f),17,bold=true)
                    if(possible.isNotEmpty()){
                        val group=possible.take(32)
                        val clear=picked.isNotEmpty()
                        Inline(if(clear)"清空选择"else if(group.size<possible.size)"选前 32 件"else "全选可移项"){
                            select(if(clear)emptyList()else group)
                        }
                    }
                }
            }
            items(plan.open,key={"carry-"+it.from.id}){row->
                val t=row.from
                val on=t.id in picked
                fun toggle(){
                    if(on)select(picked-t.id)else if(picked.size<32)select(picked+t.id)else s.notify("一次最多移动 32 件")
                }
                Row(Modifier.fillMaxWidth().padding(vertical=3.dp).clip(RoundedCornerShape(16.dp))
                    .background(if(on)pens.wash else pens.white),verticalAlignment=Alignment.CenterVertically){
                    if(row.available)Box(Modifier.size(45.dp).clip(CircleShape).semantics{
                        stateDescription=if(on)"已选"else "未选"
                    }.clickable(role=Role.Checkbox){toggle()},Alignment.Center){
                        Glyph(if(on)R.drawable.ic_square_rounded_check else R.drawable.ic_square_rounded,24,
                            if(on)pens.olive else pens.soft,if(on)"留在原日 "+t.title else "改期 "+t.title)
                    }else Box(Modifier.width(45.dp),Alignment.Center){TaskStamp(t,31)}
                    Column(Modifier.weight(1f).clickable(role=Role.Button){s.open("task",t.id)}.padding(vertical=12.dp)){
                        Txt(t.title,size=16,bold=true)
                        Gap(3)
                        Txt(if(row.to==null)listOf(t.slotText(),durationText(t.duration),t.progressLabel()).joinInfo()
                            else t.slotText()+"  →  "+row.to.slotText(),size=14,color=if(on)pens.olive else pens.soft)
                        if(t.due!="")Txt("截止 "+t.due.asDay().cn()+" "+t.dueMin.hm(),size=13,color=pens.soft)
                        if(row.note!="")Txt(row.note,size=13,color=if(on)pens.rust else pens.soft)
                    }
                    MarkCircle(false,t.title,click=s.toggleTask(t))
                }
            }
        }
        if(plan.finished.isNotEmpty()){
            item{Label("做完的事","${plan.finished.size} 件")}
            items(plan.finished,key={"finished-"+it.id}){TaskLine(it)}
        }
    }
}

