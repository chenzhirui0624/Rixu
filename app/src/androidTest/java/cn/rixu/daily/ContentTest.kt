package cn.rixu.daily
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.util.Log
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.*
import java.nio.ByteBuffer

@RunWith(AndroidJUnit4::class)
class ContentTest {
    private val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    private val r=ctx.repo
    private val course by lazy{Course(ctx)}
    @Test fun offlineLessonsAndLexicon(){
        val c=course
        assertEquals(100,c.lessons.size)
        assertEquals(10,c.topics.size)
        assertEquals(100,c.lessons.distinctBy{it.title}.size)
        val terms=c.lessons.flatMap{l->(0..3).flatMap{n->wordsOf(l.text(n)).map{it.clean()}}}.toSet()
        assertEquals(terms,c.vocab.toSet())
        assertEquals(722,c.vocab.size)
        val missing=mutableListOf<String>()
        for(w in c.vocab){
            assertTrue(w,c.sense(w).isNotBlank())
            assertNotNull(w,c.pronunciation(w))
            if(r.lex.find(w,c,true).none{it.word.clean()==w})missing+=w
        }
        assertEquals(emptyList<String>(),missing)
        assertTrue(r.lex.find("move",c).first().sense.isNotBlank())
        assertTrue(r.lex.find("会议",c).any{it.word.clean()=="meeting"})
        assertTrue(c.lesson("21").lines[1].contains("back"))
        val l=c.lesson("21")
        val b=Book().practice(l){it.copy(heard=setOf(2),line=2,step=1,answers=mapOf(2 to "sure I"))}
        assertEquals("21",c.next(b).id)
        assertFalse(b.progress(l).finished)
        val passed=b.practice(l){it.copy(checked=setOf(0,1,2),selfRated="还行",rewrite="Would Friday work for you?")}
        assertTrue(passed.progress(l).finished)
        assertEquals(1,passed.logs.count{it.kind=="英语"})
    }
    @Test fun everyAudioTrackIsReadable(){
        val c=course;var micros=0L
        val files=c.lessons.flatMap{l->(0..3).map{l.file(it)}}+c.vocab.map{c.pronunciation(it)!!}
        assertEquals(1122,files.distinct().size)
        val buf=ByteBuffer.allocate(96*1024)
        files.forEach{name->
            val extractor=MediaExtractor()
            try{
                ctx.assets.openFd(name).use{extractor.setDataSource(it.fileDescriptor,it.startOffset,it.length)}
                assertEquals(name,1,extractor.trackCount)
                val f=extractor.getTrackFormat(0)
                assertTrue(name,f.getString(MediaFormat.KEY_MIME)!!.startsWith("audio/"))
                val duration=f.getLong(MediaFormat.KEY_DURATION)
                assertTrue(name,duration in 115000..30000000L)
                micros+=duration
                extractor.selectTrack(0)
                assertTrue(name,extractor.readSampleData(buf,0)>0)
                buf.clear()
            }finally{extractor.release()}
        }
        assertTrue(micros>1700L*1000000)
        Log.i("RixuQA","Tracks="+files.size+" audio time (ms)="+micros/1000)
    }
    @Test fun strippedJpegAndBackup(){
        val temp=File.createTempFile("camera-test-",".jpg",ctx.cacheDir)
        try{
            val b=Bitmap.createBitmap(1600,1152,Bitmap.Config.ARGB_8888)
            b.eraseColor(Color.rgb(175,90,60))
            temp.outputStream().use{b.compress(Bitmap.CompressFormat.JPEG,92,it)};b.recycle()
            val ex=ExifInterface(temp.path)
            ex.setAttribute(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_ROTATE_90.toString())
            ex.setAttribute(ExifInterface.TAG_MAKE,"Test-Location-Only")
            ex.setAttribute(ExifInterface.TAG_GPS_LATITUDE,"31/1,13/1,34/1")
            ex.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF,"N")
            ex.saveAttributes()
            val m=temp.inputStream().use{r.files.put(it,"camera-test.jpg","image/jpeg")}
            val bytes=r.files.imageForRequest(m)
            val jpeg=BitmapFactory.decodeByteArray(bytes,0,bytes.size)
            assertTrue(jpeg.width<jpeg.height&&jpeg.height<=896)
            jpeg.recycle()
            val stripped=ExifInterface(bytes.inputStream())
            assertNull(stripped.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(stripped.getAttribute(ExifInterface.TAG_MAKE))
            val meal=Meal(photo=m,items=listOf(Portion("苹果",125.0,52.0)))
            val sample=Book(meals=listOf(meal),diary=listOf(Entry(files=listOf(m))))
            assertEquals(1,sample.media().size)
            val archive=ByteArrayOutputStream()
            Archive.derive("test-qa-试用2026").use{k->
                Archive.save(archive,sample,r.files,k)
                val stage=File(ctx.cacheDir,uid()).apply{mkdir()}
                try{
                    val restored=Archive.read(archive.toByteArray().inputStream(),r.files,stage,existing=k).first
                    assertEquals(sample,restored)
                    assertEquals(1,stage.listFiles()!!.size)
                    assertArrayEquals(temp.readBytes(),r.files.read(m).use{it.readBytes()})
                }finally{stage.deleteRecursively()}
            }
        }finally{temp.delete()}
    }
    @Test fun pagedMaterialAndNotes(){
        val out=ByteArrayOutputStream()
        val src=PdfDocument()
        try{
            for(i in 1..15){
                val page=src.startPage(PdfDocument.PageInfo.Builder(250,360,i).create())
                val paint=Paint().apply{color=Color.rgb(30*i%252,100,10)}
                page.canvas.drawRect(12f,12f,120f,190f,paint)
                src.finishPage(page)
            }
            src.writeTo(out)
        }finally{src.close()}
        val f=r.files.put(out.toByteArray().inputStream(),"测试文件.pdf","application/pdf")
        StudyDocument.open(r.files,f).use{doc->
            assertEquals(15,doc.count)
            val b=doc.draw(11,1080)!!
            assertEquals(1080,b.width);assertTrue(Color.green(b.getPixel(160,130)) in 97..103)
            b.recycle()
            assertNull(doc.draw(15,1280))
        }
        val body="第 10 页  阅读 👏\n".repeat(725)
        val text=r.files.put(body.byteInputStream(),"文本.txt","text/plain")
        StudyDocument.open(r.files,text).use{doc->
            assertTrue(doc.count>=9);assertEquals(body,doc.texts!!.joinToString(""))
        }
        assertTrue(runCatching{
            val bad=r.files.put("broken".byteInputStream(),"bad.pdf","application/pdf")
            StudyDocument.open(r.files,bad).close()
        }.isFailure)
        // Reproduce Android 8's persistent Pdfium error with both a random
        // file and a truncated PDF. A subsequent valid file must still work.
        for(payload in listOf(out.toByteArray().take(37).toByteArray(),"not-a-doc".utf())){
            assertTrue(runCatching{StudyDocument.open(r.files,
                r.files.put(payload.inputStream(),"truncated.pdf","application/pdf")).close()}.isFailure)
            StudyDocument.open(r.files,f).use{doc->
                assertEquals(15,doc.count)
                val page=doc.draw(14,1920)!!
                assertTrue(page.width>1280&&page.width*page.height<=3_405_000)
                page.recycle()
            }
        }
        assertFalse(ctx.cacheDir.listFiles()!!.any{it.name.startsWith("reader-")})
    }
}

