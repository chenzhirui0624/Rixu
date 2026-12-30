package cn.rixu.daily

import java.nio.ByteBuffer
import java.io.File
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.*
import org.junit.Test

class WritingTest{
    private val assets=File("src/main/assets")
    private val shelf=StudyShelf(CivilCourse(File(assets,"questions.txt").inputStream(),File(assets,"essays.txt").inputStream()),
        StudyIndex(ByteBuffer.wrap(File(assets,"study.rxs").readBytes())))
    @Test fun eachAnswerGridEndsExactlyAtLimit(){
        for(n in 1..4000){
            val pages=answerPages(n)
            assertEquals(1,pages.first().first)
            assertEquals(n,pages.last().last)
            assertTrue(pages.all{it.count() in 1..600})
            assertEquals((n+599)/600,pages.size)
            assertTrue(pages.zipWithNext().all{(a,b)->a.last+1==b.first&&a.last%100==0})
        }
    }
    @Test fun printVersionsAvoidAccidentalDisclosures(){
        val homework=shelf.assignments()
        assertEquals(shelf.wCount,homework.size)
        assertEquals(homework.size,homework.distinctBy{it.id}.size)
        for(item in homework){
            val w=shelf.writing(item.id,Book())!!
            val e=EssayDraft(w.id,"MyBody123","Original947",true,setOf(0),memo="PrivMemo365",marked=setOf(1))
            val sheet=w.printout(e,true,true)
            assertTrue(sheet.text.contains(w.prompt))
            assertFalse(sheet.text.contains(e.body)||sheet.text.contains(e.first)||sheet.text.contains(e.memo)||sheet.text.contains("已标记")||sheet.text.contains(w.sample))
            val out=w.printout(e,false)
            assertTrue(out.text.contains(e.body)&&out.text.contains(e.first)&&out.text.contains(w.sample))
            assertFalse(out.text.contains(e.memo))
            assertTrue(w.printout(e,false,true).text.contains(e.memo))
            if(w.type=="文章写作")assertTrue(w.sample.written() in 800..1100)
        }
        val w=shelf.writing("wl0101.0",Book())!!
        val out=ByteArrayOutputStream()
        w.printout(EssayDraft(w.id,"First & <second>",memo="secret"),false).write(out)
        ZipInputStream(out.toByteArray().inputStream()).use{source->
            while(true){
                val entry=source.nextEntry?:error("no document")
                if(entry.name=="word/document.xml"){
                    val content=source.readBytes().decodeToString()
                    assertTrue(content.contains("First &amp; &lt;second&gt;")&&!content.contains("secret"))
                    break
                }
            }
        }
    }
}
