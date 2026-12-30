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
class KitDeviceTest{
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
        catch(e:Throwable){picture("miss_$label");throw AssertionError("No text $label",e)}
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
        instr.targetContext.openFileOutput("kit_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        img.recycle()
    }
    @Before fun start(){
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true))}}
        desk{board.clear();tab("assistant");open("assistantTools")}
        waitFor("本机执行")
    }
    @After fun done(){
        if(::prior.isInitialized){
            desk{board.clear();tab("home")};rule.waitForIdle()
            runBlocking{r.commit{prior}}
        }
    }
    private fun type(n:Int,value:String){
        rule.onAllNodes(hasSetTextAction())[n].performScrollTo().performTextReplacement(value)
        rule.waitForIdle()
        Thread.sleep(320)
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[n].assertTextContains(value)
    }


    @Test fun scheduleAroundOtherWorkAndRollBack(){
        tap("随手工具");picture("index")
        tap("截止日倒排")
        tap("准备面试")
        waitFor("添加目标和 5 项待办")
        rule.onAllNodesWithText("确认交通、材料和时间").onLast().performScrollTo()
        picture("back")
        assertTrue(runBlocking{r.snapshot()}.goals.isEmpty())
        tap("添加目标和 5 项待办")
        tap("确认添加")
        rule.waitUntil(8500){r.books.value!!.tasks.size==5}
        val saved=r.books.value!!
        assertEquals(5,saved.tasks.filter{it.project==saved.goals.single().id&&it.minute==570}.size)
        assertTrue(saved.tasks.all{it.day.asDay().dayOfWeek.value<=5})
        tap("撤销");rule.waitUntil(7500){r.books.value!!.tasks.isEmpty()}
        val end=runBlocking{r.reloadForTest()}
        assertTrue(end.goals.isEmpty()&&end.tasks.isEmpty())
    }
    @Test fun changeTwoWeightsAndCalculateManually(){
        tap("随手工具");tap("资料分析计算")
        tap("两期比重");tap("填入例子");waitFor("上升 3.75 个百分点")
        rule.onNodeWithText("上升 3.75 个百分点").performScrollTo()
        picture("delta")
        pick("算式便笺")
        for(label in listOf("1","2","0","÷","(","1","+","2","0","%",")"))tap(label)
        waitFor("= 100")
        picture("calculator")
    }
    @Test fun importedChecklistIsStillOnlyAPreview(){
        tap("随手工具");tap("文字整理")
        type(0,"• 收拾资料\n收拾资料\n\n- 安排会议")
        tap("待办清单");waitFor("□ 收拾资料\n□ 安排会议")
        rule.onNodeWithText("交给工作助手").performScrollTo()
        picture("clean")
        tap("交给工作助手")
        waitFor("材料转待办")
        rule.onNodeWithContentDescription("发送").assertIsEnabled().performClick()
        waitFor("添加 2 项待办")
        val steps=rule.activity.desk.board.agent.chat.turns.single().run!!.steps
        assertEquals(listOf("收拾资料","安排会议"),steps.map{it.spec.title})
        assertTrue(runBlocking{r.reloadForTest()}.tasks.isEmpty())
        picture("preview")
    }
    @Test fun convertTimeThenDraftTask(){
        tap("随手工具");tap("跨时区会议")
        waitFor("伦敦")
        rule.onNodeWithText("伦敦").performScrollTo()
        picture("zones")
        tap("以这里为准")
        waitFor("Europe/London")
        tap("按本机时间创建待办")
        val task=rule.activity.desk.page.task!!
        assertTrue(listOf("伦敦","北京","本机","纽约","UTC").all{it in task.notes})
        assertEquals(30,task.duration)
        assertTrue(runBlocking{r.snapshot()}.tasks.isEmpty())
    }
}
