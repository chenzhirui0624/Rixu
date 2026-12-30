package cn.rixu.daily

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.core.content.FileProvider
import android.util.Log
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.*
import java.util.zip.*

@RunWith(AndroidJUnit4::class)
class SheetDeviceTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val instr=InstrumentationRegistry.getInstrumentation()
    private val ctx=instr.targetContext
    private val r get()=rule.activity.application.repo
    private lateinit var prior:Book
    private val scratch=File(ctx.cacheDir,"view/sets-"+uid())
    @Before fun start(){
        check(ctx.packageName.endsWith(".testbed"))
        assertTrue(scratch.mkdirs())
        val repo=r
        prior=runBlocking{repo.snapshot()}
        runBlocking{repo.commit{Book(config=Preferences(shownIntro=true))}}
        desk{tab("study");open("sheets")}
    }
    private fun desk(block:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.block()}
        rule.waitForIdle()
    }
    @After fun end(){
        if(::prior.isInitialized){
            val repo=r
            desk{tab("home")}
            runBlocking{repo.commit{prior}}
        }
        scratch.deleteRecursively()
    }
    private fun waitFor(label:String,timeout:Long=12000L){
        try{rule.waitUntil(timeout){try{rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}catch(_:IllegalStateException){false}}}
        catch(t:Throwable){throw AssertionError("No text $label",t)}
    }
    private fun tap(label:String){
        waitFor(label)
        val n=rule.onAllNodesWithText(label).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(n.fetchSemanticsNode()))n.performScrollTo()
        n.assertIsDisplayed().performClick()
        rule.waitForIdle()
    }
    private fun File.uri()=FileProvider.getUriForFile(ctx,ctx.packageName+".files",this)
    private fun file(kind:Int)=File(scratch,"试卷$kind.csv").apply{writeText(sheetTemplate(kind))}
    @Test fun savedLocalPersonalDataReopenedAfterTravel(){
        val repo=r
        runBlocking{
            val all=(0..2).map{kind->
                val p=repo.readSheet(kind,listOf(file(kind).uri()))
                assertEquals(1,p.result.deck!!.total)
                val d=repo.installSheet(p,"我的练习$kind")
                p.temp.deleteRecursively()
                d
            }
            val book=repo.reloadForTest()
            assertEquals(all,book.sheets)
            fun checkRows(b:Book){
                repo.releaseStudy()
                val bank=repo.shelf
                assertEquals(1,bank.quiz(all[0].entry(0),b)!!.key)
                assertEquals(2,bank.writing(all[1].entry(0),b)!!.criteria.size)
                assertTrue(bank.phrase(all[2].entry(0),b)!!.en.contains("minutes"))
            }
            checkRows(book)
            val queue=book.beginDrill("自备",listOf(all[0].entry(0)),90)
            assertTrue(runCatching{queue.detach(all[0])}.isFailure)
            val stage=File(scratch,"restore")
            assertTrue(stage.mkdir())
            val out=ByteArrayOutputStream()
            Archive.derive("test-personal-backup").use{k->
                Archive.save(out,book,repo.files,k)
                val again=Archive.read(out.toByteArray().inputStream(),repo.files,stage,existing=k).first
                assertEquals(book,again)
                assertEquals(3,stage.list()!!.size)
                repo.files.publish(stage,again)
                checkRows(again)
                assertTrue(book.detach(all[2]).sheets.size==2)
                assertNull(repo.shelf.phrase(all[2].entry(0),book.detach(all[2])))
            }
        }
    }
    @Test fun releaseSheetWithSeveralThousandItems(){
        val f=File(scratch,"many.zip")
        val repo=r
        val n=5631
        ZipOutputStream(BufferedOutputStream(f.outputStream())).use{zip->
            zip.putNextEntry(ZipEntry("材料.tsv"))
            val buf=zip.bufferedWriter()
            repeat(n){i->buf.write("言语理解与表达\t练习\t选择第${i}组题的首字母。\tH\tJ\tS\tW\tA\t这里选 H。\n")}
            buf.flush()
            zip.closeEntry()
        }
        runBlocking{
            val now=now()
            val fresh=repo.readSheet(0,listOf(f.uri()))
            assertTrue(repo.snapshot().sheets.isEmpty())
            val stored=repo.installSheet(fresh,"批量")
            val b=repo.reloadForTest()
            assertEquals(stored,b.sheets.single())
            assertEquals(n,stored.total)
            val after=now()
            val bank=repo.shelf
            listOf(0,1,19,20,21,41,331,2881,n-2,n-1).forEach{
                assertEquals("选择第${it}组题的首字母。",bank.quiz(stored.entry(it),b)!!.prompt)
            }
            fresh.temp.deleteRecursively()
            Log.i("RixuQA","Personal set $n, ${stored.parts.size} encrypted blocks, ${after-now} ms import, ${now()-after} ms samples")
        }
    }
    @Test fun previewAcceptAndDrill(){
        desk{scanSheet(0,listOf(file(0).uri()))}
        waitFor("可导入 1 条")
        tap("确认导入 1 条");tap("按序练习");waitFor("两个工作日每天平均接待多少人？")
        rule.onNodeWithContentDescription("选项 B").performScrollTo().performClick()
        tap("确认作答");waitFor("解析")
        val repo=r
        val b=runBlocking{repo.reloadForTest()}
        assertEquals(b.sheets.single().entry(0),b.attempts.single().question)
        assertTrue(b.attempts.single().correct)
        desk{tab("study");open("sheets");scanSheet(0,listOf(file(0).uri()))}
        tap("打开已导入的题库")
        waitFor("按序练习");assertEquals(1,runBlocking{repo.snapshot()}.sheets.size)
    }
    @Test fun physicalSaf(){
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("pickSheet")=="yes")
        tap("选择文件")
        waitFor("确认导入 2 条",160000)
        waitFor("跳过 2 条")
        tap("确认导入 2 条");tap("按序练习");waitFor("第一组共多少人？")
        val repo=r
        val b=runBlocking{repo.reloadForTest()}
        assertEquals(2,b.sheets.single().total)
        val q=repo.shelf.quiz(b.drills.single().current()!!,b)!!
        assertEquals("第一组有 16 人，第二组有 25 人。",q.extra)
        assertEquals("16 人",q.answers[q.key])
        Log.i("RixuQA","Sheet real SAF preview and drill passed")
    }
}
