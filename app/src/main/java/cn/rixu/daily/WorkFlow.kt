package cn.rixu.daily

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

/** These are inert, user-saved instructions. An imported flow has no grants,
 * session, selected task, application component or executable entry point. */
@Serializable data class WorkFlow(override val id:String=uid(),val name:String,val steps:List<ActionSpec>,
    val base:String=dayNow(),val moving:Boolean=true,val agenda:String="NONE",val changed:Long=now(),
    val dynamic:Set<Int> = emptySet()):HasId

internal val neverReplay=setOf(Move.DONE,Move.SHIFT,Move.REPLACE)
internal const val FLOW_NAME="【主题】"
internal const val FLOW_BODY="【材料】"
internal const val FLOW_DATE="【日期】"
private val variables=Regex("【主题】|【材料】|【日期】")
internal fun WorkFlow.validFlow()=runCatching{
    require(id.matches(Regex("[A-Za-z0-9-]{1,96}")))
    require(name.isNotBlank()&&name.length<=64&&name.none{it.code<32})
    require(base.length==10&&base.asDay().year in 1900..2200)
    AgendaSpan.valueOf(agenda)
    require(steps.size in 1..20&&steps.sumOf{it.body.length}<=64000&&steps.distinct().size==steps.size)
    require(steps.count{it.move==Move.FOCUS}<=1&&dynamic.all{it>=0&&it<2*steps.size})
    steps.checkLinks()
    for(row in steps){
        require(row.move !in neverReplay)
        require(row.title.length<=150&&row.title.none{it.code<32}&&row.body.length<=30000)
        require(row.target.length<=240&&row.target.none{it.code<32}&&row.option.length<=100&&row.option.none{it.code<32})
        require(row.format.length<=12&&row.minutes in 0..1440)
        if(row.date!="")require(row.date.length==10&&row.date.asDay().year in 1900..2200)
        if(row.time!="")require(row.time.matches(Regex("""(?:[01]\d|2[0-3]):[0-5]\d""")))
        if(row.move==Move.PAGE)require(row.title in agentPages)
        if(row.move==Move.SETTINGS)require(row.title in systemPanels)
        if(row.move==Move.GROUP)require(row.option in listOf("month","type","rename","copy"))
        if(row.format!="")row.fileType(OfficeType.DOC)
        if(2*steps.indexOf(row) in dynamic)require(FLOW_BODY !in row.title)
    }
    true
}.getOrDefault(false)
internal fun WorkFlow.containsToken(target:String)=steps.indices.any{i->
    (2*i in dynamic&&target in steps[i].title)||(2*i+1 in dynamic&&target in steps[i].body)
}
internal fun WorkFlow.fileSteps()=steps.any{it.needsOriginals}
internal fun WorkFlow.shifted(step:ActionSpec,anchor:LocalDate):String{
    if(!moving)return step.date
    if(step.date==""&&step.move==Move.TODO)return anchor.toString()
    return if(step.date=="")""else anchor.plusDays(ChronoUnit.DAYS.between(base.asDay(),step.date.asDay())).toString()
}
internal fun WorkFlow.expand(input:MissionInput,anchor:LocalDate,topic:String,source:String):MissionReply{
    need(validFlow(),"流程格式有误，请重新创建")
    need(!containsToken(FLOW_NAME)||topic.isNotBlank()&&topic.length<=80,"请填写本次主题")
    need(!containsToken(FLOW_BODY)||source.isNotBlank()&&source.length<=CLIP_MAX,"请填写本次材料")
    // Single pass only. Variable values never introduce a directive or step.
    fun fixed(value:String)=variables.replace(value){m->when(m.value){
        FLOW_NAME->topic
        FLOW_BODY->source
        else->anchor.toString()
    }}
    val mapped=steps.mapIndexed{i,step->
        step.copy(title=if(2*i in dynamic)fixed(step.title)else step.title,
            body=if(2*i+1 in dynamic)fixed(step.body)else step.body,date=shifted(step,anchor))
    }
    return MissionReply(name,mapped).checked(input)
}
internal fun MissionRun.flowSpecs():List<ActionSpec>{
    val ids=mutableListOf<Int>()
    steps.forEachIndexed{i,row->
        if(row.enabled&&row.state !in setOf(StepState.SKIPPED,StepState.REVERTED)&&row.spec.move !in neverReplay&&row.spec.fromSteps.all{it-1 in ids})ids.add(i)
    }
    return steps.map{it.spec}.relinked(ids)
}
internal fun MissionRun.saveAs(name:String,steps:List<ActionSpec>,slide:Boolean,titles:Boolean=false,bodies:Boolean=false):WorkFlow{
    need(steps.isNotEmpty(),"勾选至少一个可以复用的步骤")
    val range=if(steps.any{it.move==Move.REPORT})input.range else AgendaSpan.NONE
    val fields=buildSet{
        steps.forEachIndexed{i,row->
            if(titles&&row.title==FLOW_NAME)add(2*i)
            if(bodies&&row.body==FLOW_BODY)add(2*i+1)
        }
    }
    val result=WorkFlow(name=name.trim(),steps=steps,base=input.day.toString(),moving=slide,agenda=range.name,dynamic=fields)
    need(result.validFlow(),"检查名称和步骤内容后再保存")
    return result
}
internal fun Book.rememberFlow(flow:WorkFlow):Book{
    need(flow.validFlow(),"流程内容无法保存")
    need(flows.none{it.name==flow.name&&it.id!=flow.id},"有一个同名流程，请换个名字")
    need(flows.size<100||flows.byId(flow.id)!=null,"最多保留 100 套流程，请先整理")
    return copy(flows=flows.put(flow))
}
internal fun newRun(b:Book,flow:WorkFlow?,date:LocalDate,topic:String,material:String,files:List<OfficeFile>,span:AgendaSpan,
                    at:LocalDateTime=LocalDateTime.now()):MissionRun{
    val name=flow?.name?:topic.trim().ifBlank{"自定义工作"}
    val selected=if(flow==null||flow.fileSteps())files else emptyList()
    val parts=selected.mapIndexed{i,f->WorkExcerpt("f${i+1}",f.name,"",info="仅文件名")}
    val ready=if(material.isBlank()||flow!=null&&!flow.containsToken(FLOW_BODY))parts
        else parts+WorkExcerpt("draft","本次材料",material)
    val tasks=b.forAssistant(span,at.toLocalDate())
    val env=MissionInput(ReviewedWork(name,ready),selected,tasks,clock=at,range=span)
    env.bound()
    val list=flow?.expand(env,date,topic.trim(),material.trim())?.steps.orEmpty()
    return MissionRun(input=env,cfg=null).also{run->
        run.stage=RunStage.REVIEW
        run.steps.addAll(list.map(::WorkStep))
    }
}
internal val starters by lazy{
    val day="2026-01-01"
    fun sample(key:String,name:String,vararg steps:ActionSpec,range:AgendaSpan=AgendaSpan.NONE)=
        WorkFlow(id="sample-$key",name=name,steps=steps.toList(),base=day,agenda=range.name,changed=0,dynamic=(0 until steps.size*2).toSet())
    listOf(
        sample("meet","会议结束后",
            step(Move.NOTE,"$FLOW_NAME · $FLOW_DATE",FLOW_BODY),
            step(Move.DOCUMENT,"$FLOW_NAME 会议记录",FLOW_BODY,format="docx"),
            step(Move.TODO,"跟进$FLOW_NAME",day="2026-01-02",time="09:30",minutes=30,option="alert"),
            step(Move.MAIL,"$FLOW_NAME · 会议记录","大家好，附上本次会议记录，请核对。\n\n$FLOW_BODY")),
        sample("arrange","整理本月资料",
            step(Move.GROUP,option="month"),
            step(Move.INVENTORY,"$FLOW_DATE 文件清单",format="xlsx"),
            step(Move.ZIP,"$FLOW_DATE 归档")),
        sample("week","一周工作小结",
            step(Move.REPORT,"$FLOW_DATE 工作周报",format="docx"),
            step(Move.REPORT,"$FLOW_DATE 待办清单",format="xlsx"),
            step(Move.TODO,"跟进周报中的未完成事项",day="2026-01-02",time="10:00",minutes=25),range=AgendaSpan.PREVIOUS),
        sample("road","会面和出行",
            step(Move.TODO,"准备$FLOW_NAME 相关材料",day=day,time="09:00",minutes=30,option="alert"),
            step(Move.CALENDAR,"与$FLOW_NAME 会面",day=day,time="14:00",minutes=60),
            step(Move.MAP,FLOW_NAME)),
        sample("english","留出二十分钟练口语",step(Move.FOCUS,"职场口语",minutes=20),step(Move.PAGE,"双语句库")),
        sample("table","整理多份表格",step(Move.MERGE,"$FLOW_DATE 合并明细",format="xlsx",option="unique"),
            step(Move.STATS,"$FLOW_DATE 统计",format="xlsx").copy(fromSteps=listOf(1)),step(Move.ZIP,"$FLOW_DATE 合并结果").copy(fromSteps=listOf(1,2))),
        sample("clock","外出前的准备",step(Move.ALARM,"准备出门",time="07:30"),step(Move.MAP,FLOW_NAME),step(Move.OPEN,"日历"))
    )
}

