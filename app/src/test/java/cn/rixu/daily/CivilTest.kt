package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CivilTest {
    private val assets=File("src/main/assets")
    private val bank=CivilCourse(File(assets,"questions.txt").inputStream(),File(assets,"essays.txt").inputStream())
    @Test fun contentIntegrity(){
        assertEquals(60,bank.all.size);assertEquals(6,bank.sections.size)
        assertEquals(60,bank.all.distinctBy{it.prompt}.size)
        assertTrue(bank.sections.values.all{it.size==10})
        bank.all.forEach{q->
            assertEquals(4,q.answers.distinct().size);assertTrue(q.answers.all{it.isNotBlank()})
            assertTrue(q.key in 0..3)
            assertTrue(q.trap.isNotBlank()&&q.explanation.isNotBlank())
            if(q.section=="政治理论")assertTrue(q.cite.startsWith("宪法")||q.cite.startsWith("报告"))
        }
        assertEquals(8,bank.topics.size)
        assertTrue(bank.topics.groupBy{it.type}.values.all{it.size==2})
        bank.topics.forEach{w->
            assertTrue(w.title,w.sample.written() in 60..w.limit)
            assertTrue(w.reading.size>=3&&w.criteria.size>=4)
        }
    }
    @Test fun arithmeticKeys(){
        val qty=bank.sections.getValue("数量关系")
        val proof=listOf(12/(2+1),126*2/3+9,72/(3.0+2),4,4*3,100/30,30+26-(50-8),"15/28",26*16,24*5+18)
        qty.zip(proof).forEach{(q,n)->assertTrue(q.topic,q.answers[q.key].contains(n.toString()))}
        val analysis=bank.sections.getValue("资料分析")
        val solutions=listOf("环比增长 15%","30","41.7%","9 个","86 分","32","75%","下降 12%","丙","260")
        analysis.zip(solutions).forEach{(q,n)->assertEquals(q.topic,n,q.answers[q.key])}
    }
    @Test fun wrongToRightNoDuplicates(){
        val item=bank.all[50];val date="2026-12-29"
        val b=Book().beginDrill("资料分析",listOf(item.id),60)
        val r=b.drills.single()
        val wrong=b.mark(r,item,(item.key+1)%4,24,date.whenAt(80))
        assertEquals("2026-12-30",wrong.errors.single().due)
        assertTrue(wrong.errors.single().reason.contains("上月"))
        assertEquals(wrong,wrong.mark(r,item,2,24))
        val retry=wrong.beginDrill("复习",listOf(item.id),0)
        val passed=retry.mark(retry.drills.first(),item,item.key,12,date.whenAt(200))
        assertTrue(passed.attempts.last().correct)
        assertEquals(2,passed.attempts.size)
        assertEquals("2027-01-01",passed.errors.single().due)
        val again=passed.beginDrill("第 3 次",listOf(item.id),90)
        val timeout=again.mark(again.drills.single(),item,-1,90,date.whenAt(550))
        assertFalse(timeout.attempts.last().correct)
        assertEquals(1,timeout.errors.size)
        assertTrue(timeout.drills.single().next().done())
        Archive.validate(timeout)
    }
    @Test fun editsKeepFirst(){
        val e=EssayDraft("e2","原稿。\n 待补充").handIn()
        assertEquals(6,e.body.written())
        assertTrue(e.revise(clear=true).body.isEmpty())
        val f=e.revise().copy(body="修改内容",seconds=135).handIn()
        assertEquals(e.body,f.first)
        val b=Book().writeEssay(bank.topics[1],f,true)
        assertEquals(3,b.logs.single().minutes)
        assertEquals("修改内容",b.essays.single().body)
        assertTrue(Resource(page=12,reviewPage=12).annotate(23,"B 项").bookmark()==12)
        assertTrue(Resource().annotate(2,"草稿").annotate(2,"").annotations.isEmpty())
    }
}

