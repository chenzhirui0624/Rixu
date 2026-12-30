package cn.rixu.daily

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import org.junit.Test
import org.junit.Assert.*

class ClipTest {
    private val assets=File("src/main/assets")
    private val shelf=StudyShelf(CivilCourse(File(assets,"questions.txt").inputStream(),File(assets,"essays.txt").inputStream()),
        StudyIndex(ByteBuffer.wrap(File(assets,"study.rxs").readBytes())))
    @Test fun allConversationRolesAndEverySoundKey(){
        val b=Book()
        val scene=shelf.english.filter{it.unit=="scene"}
        val library=shelf.english.filter{it.unit=="community"}
        assertEquals(100,scene.size)
        assertEquals(10,scene.map{it.area}.distinct().size)
        assertTrue(scene.all{it.count==10})
        assertTrue(library.sumOf{it.count}>23500)
        val idx=VoiceIndex.fromFile(File(assets,"talk.rxv"))
        val meta=codec.decodeFromString<VoiceManifest>(File(assets,"voice.json").readText())
        assertEquals(idx.total,shelf.eCount);assertEquals(idx.count,meta.built)
        val seen=mutableSetOf<String>()
        var seq=0
        val by=Regex("""[os]#\d+ \(.+?\) & #\d+ \(.+?\)""")
        for(g in scene+library){
            val header=shelf.chapterInfo(g.key,b)!!
            for(i in 0 until g.count){
                val p=shelf.phrase(g.id(i),b)!!
                assertEquals(i,p.at())
                assertTrue(p.id,seen.add(p.en.lowercase().filter{it.isLetter()}))
                assertTrue(i in header.range(i))
                assertEquals(seq.toString(),p.sound)
                if(header.scene){
                    assertNotNull(idx.at(seq))
                    assertTrue(p.note.startsWith(if(i%2==0)"A · "else "B · "))
                    assertTrue(p.source.isEmpty())
                }else assertTrue(by.matches(p.source))
                seq++
            }
        }
        assertEquals(idx.total,seq)
        assertNull(shelf.phrase("job0101.10",b))
        assertNull(shelf.phrase("job0111.0",b))
    }
    @Test fun realSearchBothLanguagesAndPagination()=runBlocking{
        val b=Book()
        val t=shelf.findClips(b,"SUBMIT",1)
        assertTrue(t.hits.any{it.phrase.zh.contains("提交")})
        assertTrue(shelf.findClips(b,"门禁",1).hits.any{it.chapter.contains("门禁")})
        val first=shelf.findClips(b,"time",2,limit=28)
        val next=shelf.findClips(b,"time",2,offset=28)
        assertTrue(first.more)
        assertTrue(first.hits.none{it in next.hits})
        assertEquals(0,shelf.findClips(b,"nonsensicalplaceholder",0).hits.size)
    }
    @Test fun streamingKeyMatchesEveryOriginalAndSearch()=runBlocking{
        val fast=StudyShelf(shelf.base,shelf.index,null){File(assets,"sentences.rxi").inputStream()}
        val b=Book()
        java.util.zip.GZIPInputStream(fast.sentences!!.invoke()).bufferedReader().use{reader->
            assertEquals(fast.eCount,reader.readLine().toInt())
            for(g in fast.english)for(i in 0 until g.count){
                val p=fast.phrase(g.id(i),b)!!
                assertEquals((p.en+"\t"+p.zh+"\t"+p.note.replace('\n','\t')).lowercase().replace('’','\''),reader.readLine())
            }
            assertNull(reader.readLine())
        }
        for(term in listOf("Monday","shipment","供应商","面试","权限","license","meet","明天","doesn't","I’m","全部不存在的例句")){
            for(source in 0..2)assertEquals(term,shelf.findClips(b,term,source,3,14),fast.findClips(b,term,source,3,14))
        }
    }
    @Test fun markDraftCorrectionReviewScheduleAndDayCap(){
        val b=Book()
        val p=shelf.phrase("job0706.0",b)!!
        val b1=b.heardClip(p.id).saveDraft(p.id,"Could").gradeClip(p,"test","Could",false)
        val wrong=b1.clipResult(p.id)
        assertTrue(wrong.missed())
        assertTrue(wrong.heard&&wrong.draft.isEmpty())
        val date="2026-06-01"
        val right=wrong.score(p.en,true,date,12)
        assertEquals("2026-06-02",right.due)
        assertFalse(right.missed())
        val repeat=right.score(p.en,true,date,13)
        assertEquals(1,repeat.level)
        val advance=repeat.score(p.en,true,repeat.due,14)
        assertEquals(2,advance.level)
        assertEquals("2026-06-05",advance.due)
        assertEquals(1,advance.mistakes)
        assertEquals(4,advance.tried)
        assertEquals(1,b1.gradeClip(p,"test",p.en,true).logs.size)
        assertTrue(p.diff(p.en.dropLast(1).lowercase(),false).all{it.op=="对"})
        assertTrue(p.diff(p.en.dropLast(1).lowercase(),true).any{it.op!="对"})
        val long=p.copy(en="oh ".repeat(250))
        assertFalse(long.diff("oh ".repeat(180),false).all{it.op=="对"})
    }
    @Test fun threeIndependentDraftsAndAcceptedAlternative(){
        val p=shelf.phrase("job0101.6",Book())!!
        val initial=Book().saveDraft(p.id,"draft").saveDraft(p.id,"review",2).saveDraft(p.id,"reply",3)
        val graded=initial.gradeClip(p,"job","review",false,2)
        assertEquals(mapOf(1 to "draft",3 to "reply"),graded.clipResult(p.id).drafts)
        val alt=graded.acceptDifferent(p,"review")
        val q=alt.clipResult(p.id)
        assertTrue(q.done&&q.selfChecked)
        assertFalse(q.missed())
        assertEquals(1,q.tried);assertEquals(0,q.mistakes)
        assertEquals(alt,alt.acceptDifferent(p,"review"))
    }
    @Test fun validatedFileAndNoPartialOverwrite(){
        fun bytes(second:Boolean)=ByteBuffer.allocate(535).order(ByteOrder.LITTLE_ENDIAN).apply{
            putInt(0x31565852);putInt(2);putInt(1);putInt(32);putInt(0)
            putInt(0);putInt(if(second)0 else 503);putInt(503)
        }.array()
        val extra=bytes(true)
        val core=bytes(false)
        val info=VoiceManifest(1,2,1,1,core.sha(),extra.sha(),extra.size.toLong())
        val dir=java.nio.file.Files.createTempDirectory("voice-unit").toFile()
        try{
            val idx=VoiceIndex(ByteArrayInputStream(core),core.size.toLong())
            val bank=PhoneVoices(idx,info,dir)
            assertNull(bank.addon.value)
            val clip=Phrase("clip.1","语料","A word.","词语。","","","1")
            assertEquals("A word.",bank.track(clip).tts)
            bank.install(extra.inputStream())
            val valid=bank.track(clip)
            assertNotNull(valid.extra)
            assertEquals(VoiceSlice(32,503),valid.slice)
            for(file in listOf(extra.copyOf(139),extra+extra,core,extra.copyOf().apply{this[400]=1})){
                assertTrue(runCatching{bank.install(file.inputStream())}.isFailure)
                assertEquals(valid,bank.track(clip))
                assertArrayEquals(extra,valid.extra!!.readBytes())
                assertEquals(1,dir.listFiles()!!.size)
            }
            val reopened=PhoneVoices(idx,info,dir)
            assertEquals(valid,reopened.track(clip))
            reopened.uninstall()
            assertNull(reopened.addon.value)
            assertFalse(valid.extra!!.exists())
            assertEquals("内置语音",reopened.source(clip.copy(sound="0")))
        }finally{dir.deleteRecursively()}
    }
}

