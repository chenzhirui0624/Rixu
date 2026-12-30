package cn.rixu.daily

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WritingDeviceTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val args=InstrumentationRegistry.getArguments()
    private val instr=InstrumentationRegistry.getInstrumentation()
    private lateinit var prior:Book
    private lateinit var r:Repo
    private fun desk(job:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.job()};rule.waitForIdle()
    }
    private fun waitFor(label:String){
        try{rule.waitUntil(12000){rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}}
        catch(e:Throwable){throw AssertionError("No text $label",e)}
    }
    private fun tap(label:String){
        waitFor(label)
        val it=rule.onAllNodesWithText(label).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(it.fetchSemanticsNode()))it.performScrollTo()
        it.assertIsDisplayed().performClick()
        rule.waitForIdle()
    }
    private fun pick(label:String){
        rule.waitUntil(10000){rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()}
        val found=rule.onAllNodesWithContentDescription(label).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(found.fetchSemanticsNode()))found.performScrollTo()
        found.assertIsDisplayed().performClick();rule.waitForIdle()
    }
    private fun picture(tag:String){
        if(args.getString("studyShots")!="yes")return
        rule.waitForIdle()
        Thread.sleep(150)
        val img=instr.uiAutomation.takeScreenshot()?:return
        instr.targetContext.openFileOutput("ink_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        img.recycle()
    }
    @Before fun start(){
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true))}}
        desk{tab("study");open("essays")}
        waitFor("按主题")
    }
    @After fun done(){
        if(::prior.isInitialized){
            desk{tab("home")};rule.waitForIdle()
            runBlocking{r.commit{prior}}
        }
    }
    private fun type(n:Int,value:String){
        rule.onAllNodes(hasSetTextAction())[n].performScrollTo().performTextReplacement(value)
        rule.waitForIdle()
    }
    @Test fun caseNotesAndFirstDraftSurviveRevision(){
        picture("catalog")
        tap("基层治理");tap("楼道里的一张折叠桌")
        waitFor("选择任务")
        waitFor("归纳概括")
        picture("case")
        tap("归纳概括")
        tap("标记此段");tap("只看标记 · 1")
        rule.onNodeWithText("材料 2").assertDoesNotExist()
        picture("notes")
        pick("收藏此项");tap("收起材料");tap("审题摘记")
        val secret="只写在摘记里"
        val answer="老人换鞋难，推车也不方便。"
        type(0,secret)
        type(1,answer)
        pick("返回")
        tap("归纳概括")
        waitFor("已存草稿")
        var saved=runBlocking{r.reloadForTest()}
        val essay=saved.essays.single()
        assertEquals(setOf(0),essay.marked);assertEquals(secret,essay.memo);assertEquals(answer,essay.body)
        assertEquals(essay.id,saved.pins.single().id)
        tap("交卷核对");tap("交卷")
        tap("问 AI · 点评作答")
        picture("critique")
        tap("修改作答")
        val second=answer+"楼道改为户内添凳，协商时间也做了调整。"
        type(0,second);tap("交卷核对");tap("交卷");tap("对照首稿")
        waitFor(answer);waitFor(second)
        tap("同一材料继续练");waitFor("综合分析")
        saved=runBlocking{r.reloadForTest()}
        val updated=saved.essays.byId(essay.id)!!
        assertEquals(answer,updated.first);assertTrue(updated.submitted);assertEquals(second,updated.body)
        val helper=r.shelf.writing(essay.id,saved)!!.teach(second)
        assertFalse(helper.context(false).contains(second))
        assertTrue(helper.context(true).contains(second))
        assertFalse(helper.context(true).contains(secret))
    }
    @Test fun reviewBacklinkAndExplicitTransfer(){
        desk{open("pinnedQuiz","q1")}
        waitFor("题目回顾")
        tap("安排复习");waitFor("添加待办")
        assertTrue(runBlocking{r.snapshot()}.tasks.isEmpty())
        tap("保存");waitFor("查看复习待办")
        val saved=runBlocking{r.reloadForTest()}.tasks.single()
        assertEquals(ReviewTarget("pinnedQuiz","q1"),saved.reviewTarget)
        assertTrue(saved.notes.isBlank())
        tap("查看复习待办");tap("回看题目和解析")
        waitFor("重做这道题")
        tap("交给工作助手")
        tap("存入速记")
        picture("transfer")
        tap("带到工作助手")
        rule.onNodeWithContentDescription("发送").assertIsEnabled().performClick()
        waitFor("存到速记")
        assertTrue(runBlocking{r.snapshot()}.notes.isEmpty())
        tap("存到速记")
        rule.waitForIdle()
        if(rule.onAllNodesWithText("确认这次改动？").fetchSemanticsNodes().isNotEmpty())tap("确认")
        waitFor("撤回")
        val new=runBlocking{r.reloadForTest()}
        assertTrue(new.notes.single().body.contains(r.shelf.base.byQuestion.getValue("q1").explanation))
    }
    @Test fun worksheetPrintsAndReopensOnDevice(){
        val c=instr.targetContext
        val w=r.shelf.writing("wl0101.0",Book())!!
        val e=EssayDraft(w.id,"试写内容","第一次尝试",true,setOf(0),memo="勿导出")
        val doc=c.getFileStreamPath("ink_review.docx")
        val pdf=c.getFileStreamPath("ink_work.pdf")
        c.stageWriting(w,e,true).use{assertTrue(it.size>10000L)}
        doc.outputStream().use{w.printout(e,false).write(it)}
        pdf.outputStream().use{c.pdfForOffice(w.printout(e,true),it,w.limit)}
        android.os.ParcelFileDescriptor.open(pdf,android.os.ParcelFileDescriptor.MODE_READ_ONLY).use{fd->
            android.graphics.pdf.PdfRenderer(fd).use{opened->
                assertTrue(opened.pageCount in 3..6)
                Log.i("RixuQA","Essay A4: ${opened.pageCount} pages, ${pdf.length()} bytes.")
                opened.openPage(opened.pageCount-1).use{page->
                    val pixels=Bitmap.createBitmap(page.width,page.height,Bitmap.Config.ARGB_8888)
                    page.render(pixels,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    assertEquals(595,page.width);assertEquals(842,page.height)
                    val marks=(96..563).count{y->(72..78).any{x->android.graphics.Color.green(pixels.getPixel(x,y))<248}}
                    assertTrue("Expected horizontal answer rules, got $marks",marks>27)
                    pixels.recycle()
                }
            }
        }
    }
    @Test fun keywordAndLongForm(){
        tap("按题型")
        type(0,"从小事")
        tap("从小事里看治理")
        waitFor("文章写作")
        waitFor("材料 1");picture("full")
        tap("收起材料")
        type(0,"一张桌子，一间活动室。")
        tap("交卷核对");tap("交卷");waitFor("参考作答")
        val q=r.shelf.writing("wl0101.0",runBlocking{r.snapshot()})!!
        assertTrue(q.sample.written() in 800..1100)
        assertTrue(q.reading.size>=3)
        Log.i("RixuQA","Writing programs: ${r.shelf.wCount}, article ${q.sample.written()} chars. Notes separated.")
    }
}
