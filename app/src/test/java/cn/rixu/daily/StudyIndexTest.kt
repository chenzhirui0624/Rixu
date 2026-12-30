package cn.rixu.daily

import java.nio.ByteBuffer
import java.io.File
import kotlin.random.Random
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class StudyIndexTest{
    private val assets=File("src/main/assets")
    private val original=CivilCourse(File(assets,"questions.txt").inputStream(),File(assets,"essays.txt").inputStream())
    private val bytes=File(assets,"study.rxs").readBytes()
    private val shelf=StudyShelf(original,StudyIndex(ByteBuffer.wrap(bytes)))
    @Test fun everyCompressedBlockAndEveryChoiceIsReadable(){
        val b=Book()
        var questions=0;var charts=0;var figures=0
        for(g in shelf.index.groups){
            for(i in 0 until g.count){
                val id=g.id(i)
                val row=shelf.index.row(g.start+i)
                assertEquals(g,shelf.index.chapter(id))
                when(g.kind){
                    EXERCISE->{
                        questions++
                        val q=shelf.quiz(id,b)!!
                        assertTrue(q.explanation.isNotBlank()&&q.trap.isNotBlank()&&q.topic.isNotBlank()&&q.answers.size==4)
                        val art=q.visuals()
                        if(art!=null){
                            if(art.type=="fig"){
                                figures++
                                assertEquals(4,q.answers.indices.map{q.optionLabel(it)}.distinct().size)
                            }else{
                                charts++
                                assertTrue(art.headers.isNotEmpty()&&art.rows.all{it.size==art.headers.size})
                                if(g.together==5)assertEquals(q.visual,shelf.index.row(g.start+i/5*5)[10])
                            }
                            assertTrue(art.studyCaption().isNotBlank())
                        }
                    }
                    WRITING->{
                        val w=shelf.writing(id,b)!!
                        assertTrue(w.sample.isNotBlank()&&w.sample.written()<=w.limit&&w.criteria.size in 2..100&&w.reading.isNotEmpty())
                    }
                    SENTENCE->{
                        val clip=shelf.phrase(id,b)!!
                        assertTrue(clip.en.isNotBlank()&&clip.zh.isNotBlank())
                    }
                }
                assertTrue(row.isNotEmpty())
            }
        }
        assertEquals(questions+60,shelf.qCount);assertTrue(questions>=50950)
        assertTrue(figures>=10490&&charts>=15000)
        println("Checked $questions questions, $figures diagram and $charts data items, ${shelf.eCount} clips and ${shelf.wCount} writing tasks.")
    }
    @Test fun rejectDamagedTableAndKeys(){
        assertNull(shelf.index.row("dg3.30000"));assertNull(shelf.index.row("dg3.-1"));assertNull(shelf.index.row("hours"))
        val corrupt=bytes.copyOf();corrupt[4]=0;corrupt[5]=0;corrupt[6]=0;corrupt[7]=0
        assertTrue(runCatching{StudyIndex(ByteBuffer.wrap(corrupt))}.isFailure)
        assertTrue(runCatching{StudyIndex(ByteBuffer.wrap(bytes.copyOf(600)))}.isFailure)
        val tail=bytes.copyOf();tail[tail.lastIndex]=1
        tail[tail.size-2]=127
        val f=StudyIndex(ByteBuffer.wrap(tail))
        assertTrue(runCatching{f.row(f.size-1)}.isFailure)
    }
    @Test fun buildsGroupedSetsAndKeepsStableIds(){
        var b=Book()
        repeat(8){n->
            val picker=QuestionPicker(shelf,b,Random(n))
            val q=picker.fromChapter(shelf.index.map.getValue("dg7"),10,true)
            assertEquals(10,q.size)
            for(block in q.chunked(5)){
                assertEquals(1,block.map{shelf.quiz(it,b)!!.visual}.distinct().size)
                assertTrue(block.none{key->b.attempts.any{it.question==key}})
            }
            b=b.copy(attempts=b.attempts+q.map{Attempt(question=it,mark=0,correct=false,seconds=14)})
        }
        for(length in listOf(30,60,120,135)){
            val ids=QuestionPicker(shelf,b).paper(length)
            assertEquals(length,ids.size)
            assertEquals(length,ids.distinct().size)
            assertEquals(areas.toSet(),ids.map{shelf.section(it)}.toSet())
            ids.forEach{assertTrue(shelf.valid(it,b))}
            ids.filter{shelf.section(it)==areas.last()}.chunked(5).forEach{chunk->
                assertEquals(1,chunk.map{shelf.quiz(it,b)!!.visual}.distinct().size)
            }
        }
    }
    @Test fun mockDoesNotReuseReadingPassages(){
        repeat(80){seed->
            val ids=QuestionPicker(shelf,Book(),Random(seed)).paper(135)
            val seen=ids.filter{shelf.index.chapter(it)?.unit=="reading"}.map{it.substringAfter('.')}
            assertEquals(seen.size,seen.distinct().size)
        }
    }
    @Test fun gradedAndBackedUpExactlyOnce(){
        val ids=QuestionPicker(shelf,Book()).paper(120)
        var run=TrialPaper(title="模拟",items=ids,limit=7200)
        val questions=ids.map{shelf.quiz(it,Book())!!}
        var b=Book(trials=listOf(run))
        questions.take(87).forEachIndexed{i,q->
            run=run.copy(cursor=i).tick(18).pick(if(i<57)q.key else (q.key+1)%4)
            if(i%7==0)run=run.flag()
            b=b.savePaper(run)
        }
        b=b.togglePin(StudyPin(ids.first(),"重读"))
        val old=codec.decodeFromString<Book>(codec.encodeToString(b))
        assertEquals(run,old.trials.single())
        val next=old.grade(run,questions)
        assertEquals(57,next.trials.single().solved)
        assertEquals(63,next.errors.size);assertEquals(120,next.attempts.size)
        assertEquals(87*18,next.attempts.sumOf{it.seconds})
        assertTrue(next.trials.single().finished)
        assertEquals(next,next.grade(run,questions).savePaper(run))
        Archive.validate(next)
        val over=run.tick(8000)
        assertEquals(0,over.left);assertEquals(over,over.pick(1))
        assertTrue(run.usable());assertFalse(run.copy(items=ids+ids.first()).usable())
        assertTrue(runCatching{Archive.validate(b.copy(trials=listOf(run.copy(cursor=900))))}.isFailure)
    }
}
