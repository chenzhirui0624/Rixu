package cn.rixu.daily


import org.junit.Assert.*
import org.junit.Test
import java.time.*

class CloseDayTest{
    private val date=LocalDate.of(2026,12,31)
    private val tomorrow=date.plusDays(1)
    private val clock=date.atTime(22,19)
    private val series=rituals.first().task(date)
    private val held=Task(title="保留的会",day=tomorrow.toString(),minute=480,duration=60)
    private val one=Task(title="整理清单",day=date.toString(),minute=500,duration=30,alert=5,tint=4,
        steps=listOf(DayStep(title="收集",done=true,minutes=5),DayStep(title="汇总",minutes=25)))
    private val two=Task(title="回个电话",day=date.toString(),minute=600,duration=15,due=tomorrow.toString(),dueMin=610)
    private val done=Task(title="已经做完",day=date.toString(),done=true)
    private val book=Book(tasks=listOf(one,two,done,series,held))
    private val chosen=listOf(one.id,two.id)
    private fun deny(run:()->Unit){try{run();fail("expected validation")}catch(_:UserIssue){}}
    @Test fun transferAndUndo(){
        val preview=book.closeDay(date,tomorrow,chosen,false,clock)
        assertEquals(4,preview.count);assertEquals(listOf(done),preview.finished)
        assertEquals(2,preview.choices.size)
        assertEquals(listOf(545,580),preview.moves.map{it.to!!.minute})
        val saved=book.applyClosing(preview,book,chosen,false,clock)
        assertEquals(1,saved.task(one.id)?.postponed)
        assertEquals(one.steps,saved.task(one.id)?.steps)
        assertEquals(4,saved.task(one.id)?.tint)
        assertEquals(tomorrow.toString().whenAt(540),saved.task(one.id)?.reminder())
        assertEquals(two.due,saved.task(two.id)?.due)
        assertEquals(held,saved.task(held.id))
        assertEquals(2,saved.dayTasks(date).size)
        assertEquals(4,saved.dayTasks(tomorrow).size)
        assertEquals(book,saved.undoClosing(book,saved,chosen.toSet()))
        deny{saved.putTask(held.copy(title="更新过")).undoClosing(book,saved,chosen.toSet())}
    }
    @Test fun fixedTimeConflictsAndDeadlines(){
        val fixed=book.closeDay(date,tomorrow,chosen,true,clock)
        assertEquals(0,fixed.moves.size)
        assertTrue(fixed.open.first{it.from==one}.note.contains("重叠"))
        assertTrue(fixed.open.first{it.from==two}.note.contains("截止"))
        deny{book.applyClosing(fixed,book,chosen,true,clock)}
        val late=book.closeDay(date,tomorrow.plusDays(1),chosen,false,clock)
        assertEquals(listOf(one),late.choices.map{it.from})
        assertEquals(1,late.moves.size)
        deny{book.applyClosing(late,book,chosen,false,clock)}
    }
    @Test fun safeAgainstLiveChanges(){
        val preview=book.closeDay(date,tomorrow,chosen,false,clock)
        val active=book.beginStep(one.id)
        val curr=active.closeDay(date,tomorrow,chosen,false,clock)
        assertEquals(listOf(two),curr.choices.map{it.from})
        deny{active.applyClosing(preview,book,chosen,false,clock)}
        deny{book.applyClosing(preview,book,chosen,false,clock.plusDays(1))}
        deny{book.putTask(held.copy(duration=35)).applyClosing(preview,book,chosen,false,clock)}
        deny{book.applyClosing(preview,book,listOf(done.id,series.forDate(date).id),false,clock)}
        assertTrue(book.closeDay(date,date,chosen,false,clock).choices.isEmpty())
        assertTrue(book.closeDay(date,tomorrow,emptySet(),false,clock).moves.isEmpty())
    }
    @Test fun yesterdayAndAlert(){
        val stamp=tomorrow.atTime(11,0,27)
        val sample=book.putTask(one.copy(alert=20))
        val preview=sample.closeDay(date,tomorrow,setOf(one.id),false,stamp)
        assertEquals(665,preview.moves.single().to?.minute)
        assertTrue("提醒时间已过" in preview.moves.single().note)
        val instant=sample.applyClosing(preview,sample,setOf(one.id),false,stamp)
        assertEquals(665,instant.task(one.id)?.minute)
    }
}

