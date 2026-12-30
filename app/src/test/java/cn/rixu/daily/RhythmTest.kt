package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import java.time.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*

class RhythmTest {
    private val today=LocalDate.of(2026,12,31)
    private val clock=today.atTime(10,13)
    private val tomorrow=today.plusDays(1)
    private val book=Book()
    private fun local(s:String,kind:WhereDay=WhereDay.FIT)=planFromWords(s,today,clock,kind)
    private fun heard(s:String)=book.propose(local(s),clock,5).map{it.task}
    private fun denied(run:()->Unit){try{run();fail("expected validation to fail")}catch(_:UserIssue){}}
    private fun entry(title:String,start:Int,mins:Int=25)=Task(title=title,day=tomorrow.toString(),minute=start,duration=mins)
    private fun label(tasks:List<Task>)=tasks.joinToString(" · "){it.title+" "+it.minute.hm()+"/"+it.duration}
    @Test fun departure(){
        val tasks=heard("我明天下午4:00有一个预约3:20要出门中午出门前我想要洗头换衣服准备证件和充电宝然后中间我还要留半个小时吃饭你帮我安排在明天的日程里面用中文来安排")
        val msg=label(tasks)
        assertEquals(msg,listOf("预约","出门","洗头","换衣服","准备证件和充电宝","吃饭"),tasks.map{it.title})
        assertEquals(msg,listOf(960,920),tasks.take(2).map{it.minute})
        assertTrue(msg,tasks.all{it.day=="2027-01-01"})
        assertTrue(msg,tasks.drop(2).all{it.minute>=600&&it.arcEnd()<=920})
        assertEquals(msg,30,tasks.last().duration)
        assertTrue(msg,tasks.all{tasks.clashes(it).isEmpty()})
    }
    @Test fun departureWithPunctuation(){
        val a=heard("明天下午四点有预约，三点二十要出门。出门前要洗头、换衣服、准备证件和充电宝，再留半小时吃饭。")
        val msg=label(a)
        assertEquals(msg,6,a.size)
        assertEquals(msg,"预约",a.first().title)
        assertTrue(msg,a.all{it.day==tomorrow.toString()})
        assertEquals(msg,920,a[1].minute)
        assertTrue(msg,a.drop(2).all{it.arcEnd()<=920&&it.minute>=0})
    }
    @Test fun justOne(){
        val a=heard("明天下午三点半提醒我拿快递").single()
        assertEquals(930,a.minute);assertEquals("拿快递",a.title);assertEquals("2027-01-01",a.day)
        assertEquals(0,a.alert)
        val b=heard("提醒我半小时后回电话").single()
        assertEquals(643,b.minute);assertEquals("回电话",b.title);assertEquals(0,b.alert)
        val c=heard("明晚八点提前10分钟提醒我打电话").single()
        assertEquals(1200,c.minute);assertEquals(10,c.alert);assertEquals("打电话",c.title)
    }
    @Test fun slotsInRealGaps(){
        val existing=listOf(entry("A",480,180),entry("B",680,60))
        val before=book.copy(tasks=existing)
        val props=before.propose(local("明天拿快递、写周报30分钟、下午两点开会"),clock,5)
        val tasks=props.map{it.task}
        assertEquals(label(tasks),listOf(665,745,840),tasks.map{it.minute})
        assertEquals(label(tasks),listOf("拿快递","写周报","开会"),tasks.map{it.title})
        val written=before.acceptDay(props,before)
        assertEquals(5,written.tasks.size)
        assertEquals(existing,written.tasks.take(2))
        denied{written.acceptDay(props,before)}
        denied{written.acceptDay(props,written)}
    }
    @Test fun timeWithoutSlot(){
        val p=book.copy(tasks=listOf(entry("全天",0,1440))).propose(local("明天拿快递"),clock,5).single()
        assertEquals(-1,p.task.minute);assertTrue(p.caution.contains("放不下"))
        val anytime=local("明天散步",WhereDay.ANYTIME).single()
        assertFalse(anytime.flex);assertEquals(-1,anytime.task.minute)
        val inbox=local("明天下午四点开会",WhereDay.LATER).single().task
        assertEquals("",inbox.day);assertEquals(-1,inbox.minute)
        val late=book.propose(local("拿快递"),today.atTime(23,59),0).single()
        assertEquals(-1,late.task.minute)
    }
    @Test fun workAndRecurring(){
        val a=heard("每个工作日上午九点看邮件").single()
        assertEquals("12345",a.repeat);assertEquals(540,a.minute)
        val b=heard("每周一三五晚上七点跑步半小时").single()
        assertEquals("135",b.repeat);assertEquals(1140,b.minute)
        assertEquals(tomorrow.toString(),b.day);assertEquals("跑步",b.title);assertEquals(30,b.duration)
        val c=heard("下周二上午九点到十点开会，后天晚上八点半复习英语十五分钟")
        assertEquals(label(c),"2027-01-05",c.first().day);assertEquals(60,c.first().duration)
        assertEquals(label(c),"2027-01-02",c.last().day);assertEquals(15,c.last().duration)
        assertEquals(1230,c.last().minute)
    }
    @Test fun routineIsOneTask(){
        val t=heard("我每天早上起床要吃保健品然后洗漱喝水换衣服").single()
        assertEquals(t.toString(),listOf("吃保健品","洗漱","喝水","换衣服"),t.steps.map{it.title})
        assertEquals("晨间准备",t.title);assertEquals("D",t.repeat);assertEquals(-1,t.minute)
        val timed=heard("每天早上七点刷牙、洗脸、吃早餐").single()
        assertEquals(420,timed.minute);assertEquals(3,timed.steps.size)
        val separate=heard("每天早上八点喝水，下午三点散步")
        assertEquals(2,separate.size)
        assertTrue(separate.all{it.repeat=="D"})
    }
    @Test fun invalidAndBoundary(){
        denied{heard("明天25:01起床")}
        denied{heard("2月30日吃饭")}
        denied{heard("明天晚上十一点到一点读书")}
        denied{heard("明天")}
        denied{heard("明天散步1500分钟")}
        denied{heard("开会，".repeat(80))}
        denied{heard("很".repeat(1201))}
        val a=heard("二月十日14:20提交报告一个半小时").single()
        assertEquals("2027-02-10",a.day);assertEquals("提交报告",a.title);assertEquals(90,a.duration)
    }
    @Test fun repeatingSteps(){
        val t=rituals.first().task(today)
        val b=book.copy(tasks=listOf(t))
        val id=b.dayTasks(today).single().id
        val a=b.toggleStep(id,t.steps.first().id,true)
        assertEquals(2,a.tasks.size)
        assertEquals(1,a.dayTasks(today).single().steps.count{it.done})
        assertTrue(a.dayTasks(tomorrow).single().steps.none{it.done})
        assertEquals(t.id,a.sourceRoutine(a.task(id)!!)?.id)
        val complete=t.steps.fold(a){v,step->v.toggleStep(id,step.id,true,12300)}
        assertTrue(complete.task(id)!!.done)
        val undo=complete.toggleStep(id,t.steps.last().id,false)
        assertFalse(undo.task(id)!!.done)
        assertEquals(3,undo.task(id)!!.steps.count{it.done})
        assertEquals(undo,codec.decodeFromString<Book>(codec.encodeToString(undo)))
    }
    @Test fun timerPauseAcrossRestart(){
        val t=rituals.first().task(today)
        val b=book.copy(tasks=listOf(t))
        val id=b.dayTasks(today).single().id
        val started=b.beginStep(id,t.steps[0].id,1000)
        val f=started.activeFocus()!!
        assertEquals(120,f.total);assertEquals(120,f.remaining(999));assertEquals(0,f.spent(999))
        val p=started.changeTimer(f.id,at=21000)
        assertEquals(100,p.activeFocus()!!.remaining(90000))
        val resumed=codec.decodeFromString<Book>(codec.encodeToString(p)).changeTimer(f.id,at=100000)
        assertEquals(50,resumed.activeFocus()!!.remaining(150000))
        val ext=resumed.changeTimer(f.id,5,175000)
        assertEquals(325,ext.activeFocus()!!.remaining(175000));assertEquals(95,ext.activeFocus()!!.spent(175000))
        val next=ext.endStep(f.id,true,true,180000)
        assertEquals(t.steps[1].id,next.activeFocus()!!.stepKey)
        assertEquals(100,next.focus.first().spent())
        assertEquals(1,next.task(id)!!.steps.count{it.done})
        assertEquals(next,next.endStep(f.id,true,true))
        denied{next.beginStep(id)}
        assertTrue(next.dayTasks(tomorrow).single().steps.none{it.done})
    }
    @Test fun deletedStepDoesNotCheckNext(){
        val t=rituals[1].task(today)
        val b=book.copy(tasks=listOf(t)).beginStep(t.id,t.steps[0].id,1000)
        val f=b.activeFocus()!!
        val dropped=b.putTask(t.copy(steps=t.steps.drop(1))).endStep(f.id,true,true,3000)
        assertNull(dropped.activeFocus());assertTrue(dropped.task(t.id)!!.steps.none{it.done})
        assertEquals(2,dropped.focus.single().spent())
    }
    @Test fun dayGaps(){
        val items=listOf(entry("A",600,60),entry("B",630,45),entry("C",500,80),entry("D",1300,30),entry("E",-1))
        assertEquals(listOf(580 until 600,675 until 1080),items.freeWindows(540,1080))
        assertEquals(680,items.nextOpening(540,25,1080,5))
        assertEquals(580,items.nextOpening(540,20,1080,0))
        assertNull(items.nextOpening(540,20,660,5))
    }
    @Test fun duplicatesConflictsAndOffSwitch(){
        val b=book.copy(tasks=listOf(entry("开会",540,30)))
        val preview=b.propose(local("明天上午九点开会，九点十五写日记"),clock,5)
        assertTrue(preview.first().duplicate);assertTrue(preview.first().conflict)
        assertTrue(preview.last().conflict)
        val only=b.propose(preview.mapIndexed{i,p->p.request.copy(include=i==1)},clock,5)
        assertEquals(2,b.acceptDay(only,b).tasks.size)
        assertTrue(only[0].caution=="")
    }
    @Test fun constrainedReply(){
        val prompt="明天下午两点见客户"
        fun decode(body:String)=modelDay(body,prompt,today,clock,WhereDay.FIT,false)
        val r=decode("""{"items":[{"title":"见客户","date":"后天","time":"14:00","mins":60}]}""").single()
        assertEquals(tomorrow.toString(),r.task.day)
        assertEquals(840,r.task.minute);assertTrue("纠正" in r.reason)
        denied{decode("""{"items":[{"title":"A","time":"25:00"}]}""")}
        denied{decode("""{"items":[{"title":"A","steps":[{"title":"x","mins":-4}]}]}""")}
        denied{decode("""{"items":[{"title":"A","tool":"write"}]}""")}
        denied{decode("""{"items":[{"title":"A","repeat":"xx"}]}""")}
        val turns=rhythmMessages(prompt,today,clock,false)
        assertEquals(2,turns.size)
        val sent=codec.parseToJsonElement(turns.last().jsonObject.getValue("content").jsonPrimitive.content).jsonObject
        assertEquals(setOf("手机时间","没有明确日期时选用","原话"),sent.keys)
    }
    @Test fun anchorsProtectLunchAndAllowRest(){
        val a=heard("明天下午四点有预约，三点二十出门。出门前要洗头、换衣服、准备证件和充电宝，再留半小时吃饭。")
        assertEquals(label(a),listOf(960,920,755,790,800,810),a.map{it.minute})
        assertEquals(840,a.last().arcEnd())
        val near=heard("明天下午三点开会，之前取个快递")
        assertEquals(label(near),listOf(900,885),near.map{it.minute})
        val quick=heard("明天找个时间拿快递给朋友回消息买洗衣液")
        assertEquals(label(quick),listOf("拿快递","给朋友回消息","买洗衣液"),quick.map{it.title})
    }
    @Test fun flexibleIntervalsAndNoInventedTimes(){
        val a=heard("明天晚上练口语，上午回电话，下午备课")
        assertTrue(label(a),a[0].minute>=1080&&a[1].arcEnd()<=720&&a[2].minute in 780..1080)
        val b=heard("明天9:00-10:00开会，提前十分钟提醒我")
        assertEquals(label(b),1,b.size)
        assertEquals(540,b.first().minute);assertEquals(60,b.first().duration);assertEquals(10,b.first().alert)
        val c=heard("只记待办，拿快递、买洗衣液")
        assertEquals(2,c.size);assertTrue(c.all{it.day==""&&it.minute<0&&it.alert<0})
        val d=heard("明天下午两点开始，写工作总结半小时")
        assertEquals(840,d.single().minute)
    }
    @Test fun closingStepByHandStopsTimer(){
        val t=rituals.first().task(today)
        val b=book.copy(tasks=listOf(t))
        val id=b.dayTasks(today).single().id
        val started=b.beginStep(id,t.steps.first().id,1000)
        val end=started.toggleStep(id,t.steps.first().id,true,6000)
        assertNull(end.activeFocus())
        assertEquals(5,end.focus.single().spent())
        assertFalse(end.dayTasks(tomorrow).single().steps.any{it.done})
    }
    @Test fun nextOrPreviousMustBeAnActualGap(){
        val random=kotlin.random.Random(7)
        repeat(200){
            val fixed=List(random.nextInt(0,16)){i->entry("slot$i",random.nextInt(0,1380),random.nextInt(1,60))}
            val gap=listOf(0,5,10,20).random(random)
            val len=random.nextInt(1,65)
            val max=random.nextInt(600,1400)
            val min=random.nextInt(30,500)
            val possibilities=(min..max-len).filter{m->fixed.all{it.minute+it.duration+gap<=m||m+len+gap<=it.minute}}
            assertEquals(possibilities.firstOrNull(),fixed.nextOpening(min,len,max,gap))
            assertEquals(possibilities.lastOrNull(),fixed.previousOpening(min,len,max,gap))
        }
    }
    @Test fun bulkMoveRecomputesGaps(){
        val day2=tomorrow.plusDays(1)
        val b=book.copy(tasks=listOf(entry("保留会议",480,60).copy(day=day2.toString())))
        val batch=local("明天拿快递，下午三点开会，今天晚上八点打电话")
        val changed=batch.moveGroup(tomorrow.toString(),day2)
        val items=b.propose(changed,clock,5).map{it.task}
        assertEquals(listOf(day2.toString(),day2.toString(),today.toString()),items.map{it.day})
        assertEquals(listOf(545,900,1200),items.map{it.minute})
        assertEquals(480,b.tasks.single().minute)
    }
    @Test fun alertAndUnsupportedTimeAreNotHidden(){
        val event=entry("开会",625).copy(day=today.toString(),alert=15)
        val p=book.propose(listOf(DayRequest(event,alarm=true)),clock,5).single()
        assertTrue(p.caution.contains("提醒时间已过"))
        val q=book.propose(listOf(DayRequest(event.copy(alert=0),alarm=true)),clock,5).single()
        assertEquals("",q.caution)
        val date=local("明天下午四点有预约，三点出门").moveGroup(tomorrow.toString(),today)
        assertTrue(date[1].reason.contains("15:00"))
    }
    @Test fun acceptsOldFormat(){
        val old="""{"tasks":[{"id":"q","title":"保留旧数据","day":"2026-12-31"}],"focus":[{"id":"s","name":"读书"}],"config":{"cat":false}}"""
        val b=codec.decodeFromString<Book>(old)
        assertTrue(b.config.timeline);assertEquals(5,b.config.pauseGap)
        assertTrue(b.tasks.single().steps.isEmpty());assertFalse(b.config.cat)
        assertEquals("",b.activeFocus()!!.stepKey)
    }
}
