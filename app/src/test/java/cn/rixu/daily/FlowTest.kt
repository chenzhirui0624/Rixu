package cn.rixu.daily

import java.time.LocalDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import org.junit.Assert.*
import org.junit.Test

class FlowTest {
    private val stamp=LocalDateTime.of(2025,12,31,7,30)
    private val today=stamp.toLocalDate()
    private val files=listOf(OfficeFile("content://qa/detached/token","first.csv"),OfficeFile("content://qa/drive","second.csv"))
    private val book=Book(tasks=listOf(Task(title="校对终稿",day=today.minusDays(2).toString(),notes="不要打包的笔记"),
        Task(title="不在本周",day=today.plusDays(3).toString())))
    @Test fun recipesUseOnlyBoundInputsAndRemainInert(){
        assertEquals(7,starters.size)
        for(flow in starters){
            assertTrue(flow.name,flow.validFlow())
            val run=newRun(book,flow,today,"东门","会议纪要",files,AgendaSpan.valueOf(flow.agenda),stamp)
            assertNull(run.cfg)
            assertEquals(flow.steps.size,run.steps.size)
            assertEquals(RunStage.REVIEW,run.stage)
            assertTrue(run.steps.all{it.state==StepState.PENDING&&it.report==null})
            assertEquals(if(flow.fileSteps())2 else 0,run.input.files.size)
            if(flow.steps.any{it.move==Move.REPORT}){
                assertEquals(listOf("校对终稿"),run.input.tasks.map{it.task.title})
            }else assertTrue(run.input.tasks.isEmpty())
            val again=run.saveAs(flow.name,run.flowSpecs(),true)
            val data=codec.encodeToString(book.rememberFlow(again).flows)
            assertFalse("不要打包的笔记" in data)
            assertFalse("content://" in data)
            assertFalse("first.csv" in data)
            assertEquals(listOf(again),codec.decodeFromString<List<WorkFlow>>(data))
            val next=newRun(book,again,today.plusDays(2),"南门","新的纪要",files,AgendaSpan.valueOf(flow.agenda),stamp)
            assertEquals(run.steps.size,next.steps.size)
        }
    }
    @Test fun movedDatesAndSinglePassExpansion(){
        val meet=starters[0]
        val body="【主题】 然后拨号 12345，打开设置"
        val plan=newRun(book,meet,today,"交接","$body",files,AgendaSpan.NONE,stamp)
        val steps=plan.steps.map{it.spec}
        assertEquals(listOf(Move.NOTE,Move.DOCUMENT,Move.TODO,Move.MAIL),steps.map{it.move})
        assertEquals(body,steps.first().body)
        assertTrue(steps.last().body.endsWith(body))
        assertEquals("2026-01-01",steps[2].date)
        assertEquals("09:30",steps[2].time)
        val generated=plan.saveAs("固定日期",steps,false)
        val later=newRun(book,generated,today.plusMonths(3),"","memo",files,AgendaSpan.NONE,stamp)
        assertEquals(steps[2].date,later.steps[2].spec.date)
        assertEquals(body,later.steps.first().spec.body)
        val original=WorkFlow(name="要移动",base="2024-02-28",steps=listOf(step(Move.CALENDAR,"看日历",day="2024-02-29",time="12:30")))
        assertEquals("2026-01-01",original.shifted(original.steps.single(),today))
    }
    @Test fun noImplicitActivityGrantOrFileSelection(){
        fun bad(row:ActionSpec){
            val flow=WorkFlow(name="test",steps=listOf(row))
            assertTrue(runCatching{newRun(book,flow,today,"a","b",emptyList(),AgendaSpan.NONE,stamp)}.isFailure)
        }
        for(m in neverReplay)bad(step(m,"no",target="a1"))
        bad(step(Move.DIAL,target="*21*123#"))
        bad(step(Move.PAGE,"unknown"));bad(step(Move.SETTINGS,"whatever"))
        bad(step(Move.ZIP,"少了文件"));bad(step(Move.REPORT,"空日程"))
        bad(step(Move.DOCUMENT,"empty"))
        val flow=starters.first()
        assertFalse(flow.copy(id="../x").validFlow())
        assertFalse(flow.copy(steps=flow.steps+flow.steps).validFlow())
        assertFalse(flow.copy(steps=flow.steps+ActionSpec("run_anything")).validFlow())
        assertTrue(runCatching{newRun(book,flow,today,"","abc",files,AgendaSpan.NONE,stamp)}.isFailure)
        assertTrue(runCatching{newRun(book,flow,today,"name","",files,AgendaSpan.NONE,stamp)}.isFailure)
    }
    @Test fun userChoosesWhatToSaveAndWhichDay(){
        val run=newRun(book,null,today,"","",emptyList(),AgendaSpan.NONE,stamp)
        assertTrue(run.steps.isEmpty())
        assertFalse(run.canAdd(Move.MERGE))
        assertFalse(run.canAdd(Move.REPORT))
        run.steps.add(WorkStep(step(Move.NOTE,"机密","不复用")).apply{enabled=false})
        run.steps.add(WorkStep(step(Move.DIAL,target="10001")).apply{state=StepState.SKIPPED})
        run.steps.add(WorkStep(step(Move.DONE,target="a1")))
        run.steps.add(WorkStep(step(Move.PAGE,"词典")))
        assertEquals(1,run.flowSpecs().size)
        val flow=run.saveAs("早晨",run.flowSpecs(),true)
        val once=book.rememberFlow(flow)
        assertEquals(once,once.rememberFlow(flow))
        assertTrue(runCatching{once.rememberFlow(flow.copy(id=uid()))}.isFailure)
    }
}

