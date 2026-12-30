package cn.rixu.daily

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Test
import org.junit.Assert.*

class DeskKitTest {
    @Test fun splitSelectionNormalizesSpacingAndRetainsLongLines(){
        val raw="  例会    提纲  \r\n\n\n  明天提交  \n明天提交"
        assertEquals("例会 提纲\n\n明天提交\n明天提交",raw.cleanParagraphs())
        assertEquals("□ 例会 提纲\n□ 明天提交",raw.linesToPlan())
        assertEquals("□ 例会 提纲","• 例会\u3000提纲\n- 例会 提纲".linesToPlan())
        val long=(1..2450).joinToString("\n"){"事项 $it"}
        assertTrue(long.linesToPlan().endsWith("□ 事项 2450"))
    }
    @Test fun growthAndWeightAreNotConfused(){
        fun value(f:QuickFormula,vararg raw:String)=f.calculate(if(raw.isEmpty())f.example else raw.toList()).main
        assertEquals("增长率  20%",value(QuickFormula.CHANGE))
        assertEquals("增长率  -20%",value(QuickFormula.CHANGE,"100","80"))
        assertEquals("基期量  120",value(QuickFormula.BASE))
        assertEquals("基期量  5000",value(QuickFormula.BASE,"4,000","-20%"))
        assertEquals("比重  45%",value(QuickFormula.SHARE))
        assertEquals("上升 3.75 个百分点",value(QuickFormula.DELTA))
        assertEquals("下降 3.75 个百分点",value(QuickFormula.DELTA,"66","160","10","20"))
        assertEquals("比重持平",value(QuickFormula.DELTA,"12","36","8.6","8.60"))
        assertEquals("年均增长率  ≈ 10%",value(QuickFormula.ANNUAL))
        assertEquals("平均数增长率  6.6667%",value(QuickFormula.AVERAGE))
        assertEquals("合计增长率  2%",value(QuickFormula.COMPOUND))
        fun rejects(f:QuickFormula,vararg strings:String){assertTrue(runCatching{f.calculate(strings.toList())}.exceptionOrNull() is UserIssue)}
        rejects(QuickFormula.CHANGE,"0","18")
        rejects(QuickFormula.SHARE,"140","10")
        rejects(QuickFormula.DELTA,"95","100","10","20")
        rejects(QuickFormula.DELTA,"10","15","-100","2")
        rejects(QuickFormula.ANNUAL,"10","15","2.5")
        rejects(QuickFormula.BASE,"176","-100")
        rejects(QuickFormula.BASE,"1100,10","10")
        rejects(QuickFormula.AVERAGE,"250","-100")
        rejects(QuickFormula.COMPOUND,"abc","1.2")
        assertEquals("100",DeskMath("120 ÷ (1 + 20%)").result())
        assertEquals("478",DeskMath("85 × 6 − 32").result())
    }
    @Test fun reverseFromWeekendAndAvoidExistingAppointments(){
        val now=LocalDateTime.of(2026,2,23,8,5)
        val slot=Task(title="原有会议",day="2026-02-27",minute=570,duration=45)
        val b=Book(tasks=listOf(slot,slot.copy(id="b",minute=615,duration=30)))
        val deadlines=b.ladder("第一份材料",LocalDate.of(2026,3,1),"提纲\n初稿\n校对",2,true,570,30,true,now)
        assertEquals(listOf("2026-02-23","2026-02-25","2026-02-27"),deadlines.items.map{it.day})
        assertEquals(listOf(570,570,645),deadlines.items.map{it.minute})
        assertEquals(1,deadlines.shifts)
        assertEquals(0,deadlines.beforeToday)
        assertTrue(deadlines.items.all{it.alert==0})
        val saved=deadlines.add(b)
        assertEquals(3,saved.goalProgress(saved.goals.single().id).second)
        assertEquals(b,deadlines.undo(saved))
        assertTrue(runCatching{deadlines.add(saved)}.isFailure)
        val changed=saved.copy(tasks=saved.tasks+slot.copy(project=deadlines.goal.id,id=uid()))
        assertTrue(runCatching{deadlines.undo(changed)}.isFailure)
        val occupied=b.copy(tasks=b.tasks+slot.copy(id="c",minute=645))
        assertTrue(runCatching{deadlines.add(occupied)}.isFailure)
        val past=b.ladder("很早",now.toLocalDate(),"one\ntwo",1,false,480,30,false,now)
        assertEquals(1,past.beforeToday)
        assertTrue(runCatching{past.add(b)}.isFailure)
        val late=b.ladder("今天",now.toLocalDate(),"one",1,true,540,30,true,now.withHour(23).withMinute(50))
        assertEquals(-1,late.items.single().minute)
        assertEquals(-1,late.items.single().alert)
        assertEquals(1,late.unavailable)
        assertTrue(runCatching{late.add(b)}.isFailure)
    }
    @Test fun daylightSavingAndOvernight(){
        val us=ZoneId.of("America/New_York")
        val cn=ZoneId.of("Asia/Shanghai")
        val missing=runCatching{meetingAt(LocalDate.of(2025,3,9),135,30,us,false)}
        assertTrue(missing.exceptionOrNull() is UserIssue)
        val first=meetingAt(LocalDate.of(2025,11,2),90,15,us,false)
        val second=meetingAt(LocalDate.of(2025,11,2),90,15,us,true)
        assertTrue(first.repeated&&second.repeated)
        assertFalse(first.start.isLateOccurrence());assertTrue(second.start.isLateOccurrence())
        assertFalse(second.start.withZoneSameInstant(cn).isLateOccurrence())
        assertEquals(3600,second.start.toEpochSecond()-first.start.toEpochSecond())
        assertEquals(13*60+30,first.calendarTask("转发","",cn).minute)
        assertEquals(14*60+30,second.calendarTask("转发","",cn).minute)
        assertTrue(runCatching{second.calendarTask("本地","",us)}.isFailure)
        val evening=meetingAt(LocalDate.of(2026,3,22),1420,60,cn,false)
        assertTrue(runCatching{evening.calendarTask("会议","",cn)}.isFailure)
        assertTrue(evening.inZone(cn).contains("23 日"))
        for(zone in commonZones.values)assertTrue(evening.inZone(ZoneId.of(zone)).contains("UTC"))
    }
    @Test fun textNormalizesOnlyOnRequest(){
        val raw="今天开会\r\n在  B1。\n\nWe'll discuss\nthe agenda."
        val stats=raw.textCount()
        assertEquals(5,stats.han);assertEquals(5,stats.english);assertEquals(4,stats.paragraphs)
        assertEquals(raw,DeskEdit.ORIGINAL.edited(raw))
        assertEquals("今天开会在 B1。\n\nWe'll discuss the agenda.",DeskEdit.JOIN.edited(raw))
        assertEquals("□ 收拾资料\n□ 安排会议",DeskEdit.LIST.edited("• 收拾资料\n收拾资料\n\n- 安排会议"))
        val clean=DeskEdit.COVER.edited("手机138 0000 0000，证件12345678901234567X，邮箱test@example.org，保留4000和2026-01-02")
        assertEquals("手机[手机号]，证件[证件号]，邮箱[邮箱]，保留4000和2026-01-02",clean)
    }
}

