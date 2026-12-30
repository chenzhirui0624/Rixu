package cn.rixu.daily
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BasicTest {
    @Test fun recurrence(){
        val d="2026-12-29".asDay()
        val b=Book(tasks=listOf(Task("evt","写作",d.toString(),600,due="2026-12-30",repeat="12345")))
        assertEquals(0,b.dayTasks(d.plusDays(4)).size)
        assertEquals("2026-12-31",b.dayTasks(d.plusDays(1)).first().due)
        val occurrence=b.dayTasks(d).single()
        val next=b.putTask(occurrence.copy(done=true))
        assertTrue(next.dayTasks(d).single().done)
        assertFalse(next.dayTasks(d.plusDays(1)).single().done)
        val split=next.dayTasks(d.plusDays(2)).single()
        val moved=next.putTask(split.copy(minute=660,repeat="D"),future=true)
        assertEquals(600,moved.dayTasks(d.plusDays(1)).single().minute)
        assertEquals(660,moved.dayTasks(d.plusDays(4)).single().minute)
        val jan=Task(title="月末",day="2028-01-31",repeat="M")
        assertTrue(jan.happens("2028-02-29".asDay()))
        assertFalse(jan.happens("2028-03-29".asDay()))
    }
    @Test fun dictation(){
        val text="Could we move the meeting back an hour?"
        assertEquals(listOf("back"),wordDiff(text,"could we move the meeting an hour").filter{it.op!="对"}.map{it.text})
        assertEquals(0,wordDiff(text,text.lowercase().removeSuffix("?")).count{it.op!="对"})
        assertEquals(2,wordDiff(text,text.lowercase().removeSuffix("?"),true).count{it.op!="对"})
        assertEquals("多",wordDiff("We can","We really can")[1].op)
        assertEquals(3,wordDiff("Let's do this.","").count{it.op=="漏"})
        assertTrue(wordDiff("I’ll call.","I'll call").all{it.op=="对"})
    }
    @Test fun reviews(){
        val d=LocalDate.of(2026,12,29)
        val w=Word(text="appointment").rated(true,d)
        assertEquals("2026-12-30",w.due)
        assertEquals("2027-01-01",w.rated(true,d).due)
        assertEquals("2026-12-29",w.rated(false,d).due)
    }
    @Test fun preserveCsv(){
        assertEquals(listOf("a,b","c","d\ne","f\"g",""),Exchange.csv("\"a,b\",c,\"d\ne\",\"f\"\"g\",\r\n").single())
    }
}
