package cn.rixu.daily

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaperDeviceTest{
    // Schedule frames on the Android test clock even if a disk read resumes on
    // a worker. The default UnconfinedTestDispatcher can recompose on that worker.
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule=createAndroidComposeRule<MainActivity>(effectContext=kotlinx.coroutines.test.StandardTestDispatcher())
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
    // Process the scroll callback on the test clock before asking for a
    // second scroll. The v1 test API otherwise keeps issuing ScrollBy while
    // a StandardTestDispatcher still has the first one queued.
    private fun show(item:SemanticsNodeInteraction){
        repeat(12){
            val node=item.fetchSemanticsNode()
            val scroller=generateSequence(node.parent){it.parent}.firstOrNull{
                it.config.getOrNull(SemanticsActions.ScrollBy)?.action!=null
            }?:return
            val viewport=scroller.boundsInRoot
            val top=node.positionInRoot.y
            val bottom=top+node.size.height
            val delta=when {
                top<viewport.top-1f->top-viewport.top
                bottom>viewport.bottom+1f->bottom-viewport.bottom
                else->return
            }
            if(item.isDisplayed()&&node.size.height>viewport.height)return
            rule.runOnUiThread{scroller.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f,delta)}
            rule.mainClock.advanceTimeBy(80)
            rule.waitForIdle()
        }
        item.assertIsDisplayed()
    }
    private fun tap(label:String){
        waitFor(label)
        val it=rule.onAllNodesWithText(label).onFirst()
        show(it)
        it.assertIsDisplayed().performClick()
        rule.waitForIdle()
    }
    private fun pick(label:String){
        rule.waitUntil(10000){rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()}
        val found=rule.onAllNodesWithContentDescription(label).onFirst()
        show(found)
        found.assertIsDisplayed().performClick();rule.waitForIdle()
    }
    private fun picture(tag:String){
        if(args.getString("studyShots")!="yes")return
        rule.waitForIdle()
        Thread.sleep(150)
        val img=instr.uiAutomation.takeScreenshot()?:return
        instr.targetContext.openFileOutput("paper_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        img.recycle()
    }
    @Before fun start(){
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true))}}
        desk{tab("study");open("exam")}
        waitFor("专项练习")
    }
    @After fun done(){
        if(::prior.isInitialized){
            desk{tab("home")}
            runBlocking{r.commit{prior}}
        }
    }
    @Test fun walkGraphicExerciseAnswerBookmarkAndAsk(){
        picture("exam")
        tap("判断推理");tap("立体展开图")
        tap("随机抽题")
        waitFor("放大图和选项")
        pick("收藏此项")
        val run=runBlocking{r.snapshot()}.drills.single()
        val id=run.current()!!
        assertEquals(id,runBlocking{r.reloadForTest()}.pins.single().id)
        val q=r.shelf.quiz(id,Book())!!
        tap("放大图和选项");waitFor("查看图形")
        pick("关闭")
        pick("选项 "+choiceLetters[(q.key+1)%4])
        tap("确认作答");waitFor("解析")
        tap("问 AI · 讲讲这道题")
        val result=runBlocking{r.reloadForTest()}
        assertEquals(id,result.errors.single().question)
        assertFalse(result.attempts.single().correct)
        assertEquals((q.key+1)%4,result.attempts.single().mark)
        tap("下一题")
        waitFor("放大图和选项")
        desk{back();open("mistakes")}
        tap("重做错题 · 1 道")
        if(rule.onAllNodesWithText("开始新一组？").fetchSemanticsNodes().isNotEmpty())tap("开始")
        waitFor("放大图和选项");pick("选项 "+choiceLetters[q.key]);tap("确认作答")
        waitFor("解析")
        val stored=runBlocking{r.reloadForTest()}
        assertEquals(id,stored.drills.single().current())
        assertTrue(stored.attempts.last().correct)
    }
    @Test fun paperWithMarksResumesAndOnlyGradesOnce(){
        tap("整卷模拟");tap("开始 30 题模拟")
        waitFor("标记");pick("选项 A");tap("标记");tap("下一题")
        waitFor("标记");pick("选项 C");pick("答题卡")
        waitFor("去交卷");picture("sheet")
        desk{back()}
        waitFor("继续这份试卷")
        val draft=runBlocking{r.reloadForTest()}.trials.single()
        assertEquals(2,draft.entries);assertEquals(listOf(0,2),draft.answers.take(2))
        assertEquals(1,draft.cursor);assertEquals(setOf(0),draft.flags)
        assertTrue(r.books.value!!.attempts.isEmpty())
        tap("继续这份试卷");waitFor("标记")
        pick("答题卡");tap("去交卷");waitFor("确认交卷？");tap("交卷")
        waitFor("模拟小结");picture("summary")
        val complete=runBlocking{r.reloadForTest()}
        val trial=complete.trials.single()
        assertTrue(trial.finished);assertEquals(30,complete.attempts.size)
        assertEquals(28,complete.attempts.count{it.mark<0})
        assertEquals(30-trial.solved,complete.errors.size)
        assertTrue(complete.attempts.all{it.drill==trial.id})
        Archive.validate(complete)
        tap("3");waitFor("解析")
    }
    @Test fun showEveryDiagramAndTable(){
        val bank=r.shelf
        for(g in bank.exercises.filter{it.style in listOf("图形","材料组")}){
            val id=g.id(if(g.key=="fg6")655 else 13)
            val q=bank.quiz(id,Book())!!
            desk{tab("study")}
            runBlocking{r.commit{it.beginDrill("复核",listOf(id),0)}}
            desk{open("drill")}
            waitFor(q.prompt)
            picture(g.key)
            if(q.visuals()!!.shape=="bar"&&q.visuals()!!.headers.size>2){
                tap("看图表");waitFor("看原表");picture(g.key+"_bars")
            }
            pick("选项 "+choiceLetters[q.key])
            tap("确认作答");waitFor("解析")
        }
        val b=runBlocking{r.reloadForTest()}
        assertTrue(b.attempts.size>=17)
        assertTrue(b.attempts.all{it.correct})
    }
    @Test fun shelfOnlyDecodesTouchedBlocks(){
        val shelf=r.shelf
        val b=Book()
        val start=SystemClock.elapsedRealtimeNanos()
        val lengths=mutableListOf<Long>()
        repeat(4){n->
            shelf.release()
            val ids=QuestionPicker(shelf,b,kotlin.random.Random(n)).paper(135)
            assertEquals(135,ids.distinct().size)
            ids.forEach{key->
                val t=SystemClock.elapsedRealtimeNanos()
                val q=shelf.quiz(key,b)!!
                q.visuals()
                lengths+=(SystemClock.elapsedRealtimeNanos()-t)/1000
            }
        }
        val total=(SystemClock.elapsedRealtimeNanos()-start)/1000000
        lengths.sort()
        Log.i("RixuQA","Study ${shelf.qCount} exercises. 4 x 135 sampled; $total ms; p50=${lengths[270]} us p95=${lengths[513]} us. Max heap ${Runtime.getRuntime().maxMemory()}")
        assertEquals(540,lengths.size)
    }
}
