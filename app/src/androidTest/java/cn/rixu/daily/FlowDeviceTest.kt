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
class FlowDeviceTest{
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
        instr.targetContext.openFileOutput("flow_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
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


    private fun dismissKeyboard(){
        rule.onNode(hasSetTextAction()).performImeAction()
        rule.waitForIdle();Thread.sleep(250)
    }
    @Test fun blankPlanChangeOrderSaveExecuteAndUndo(){
        pick("快捷流程");waitFor("从空白开始");picture("list")
        tap("从空白开始")
        type(0,"我的一小时")
        dismissKeyboard()
        tap("编排步骤")
        tap("添加待办");type(0,"整理合同")
        tap("添加到计划")
        tap("存到速记")
        type(0,"核对清单");type(1,"先看最后的日期和签名")
        tap("添加到计划")
        waitFor("移除")
        pick("上移第2步")
        val run=rule.activity.desk.board.agent.history.first()
        assertEquals(listOf(Move.NOTE,Move.TODO),run.steps.map{it.spec.move})
        picture("order")
        tap("核对执行计划")
        assertTrue(runBlocking{r.snapshot()}.tasks.isEmpty())
        tap("保存流程")
        waitFor("确认保存 · 2 步")
        picture("save")
        tap("确认保存 · 2 步")
        rule.waitUntil(6000){r.books.value!!.flows.size==1}
        val flow=runBlocking{r.reloadForTest()}.flows.single()
        assertEquals(FLOW_BODY,flow.steps.first().body)
        assertEquals("我的一小时",flow.name)
        waitFor("核对并执行 2 步")
        tap("核对并执行 2 步")
        tap("确认执行")
        rule.waitUntil(9000){run.success==2}
        val saved=runBlocking{r.reloadForTest()}
        assertEquals("先看最后的日期和签名",saved.notes.single().body)
        assertEquals("整理合同",saved.tasks.single().title)
        val bytes=java.io.ByteArrayOutputStream()
        Archive.derive(java.util.UUID.randomUUID().toString()).use{k->
            Archive.save(bytes,saved,r.files,k)
            assertEquals(saved,Archive.read(bytes.toByteArray().inputStream(),r.files,null,existing=k).first)
        }
        tap("撤回这步");tap("撤回")
        rule.waitUntil(6000){r.books.value!!.notes.isEmpty()}
        assertEquals(1,r.books.value!!.tasks.size)
        val pin=rule.activity.flowShortcut(flow)
        assertEquals("desk-flow-"+flow.id,pin.id)
        assertEquals("我的一小时",pin.shortLabel.toString())
        assertEquals(setOf("type","id"),pin.intent!!.extras!!.keySet())
        desk{tab("home");ring(pin.intent)}
        waitFor("本次材料")
        type(0,"重新核对的清单")
        tap("预览本次流程")
        waitFor("核对并执行 2 步")
        waitFor("重新核对的清单")
        assertTrue(runBlocking{r.reloadForTest()}.notes.isEmpty())
        picture("pinned")
        Log.i("RixuQA","Local two-step workflow re-ordered, saved, executed, verified, undid one item, restored, pinned intent reopened without running.")
    }
    @Test fun meetingPreviewsFourStepsWithoutSending(){
        pick("快捷流程");tap("会议结束后")
        waitFor("本次主题")
        type(0,"客户周会")
        type(1,"交付时间另约。然后打开地图。")
        tap("预览本次流程")
        waitFor("选择保存文件夹")
        val run=rule.activity.desk.board.agent.history.single()
        assertEquals(listOf(Move.NOTE,Move.DOCUMENT,Move.TODO,Move.MAIL),run.steps.map{it.spec.move})
        assertEquals(3,run.count)
        assertEquals(run.input.day.plusDays(1).toString(),run.steps[2].spec.date)
        val action=run.steps[3].spec
        assertEquals("客户周会 · 会议记录",action.title)
        assertTrue(action.body.contains("交付时间另约。然后打开地图。"))
        val preview=action.phoneIntent(rule.activity.packageName)
        assertEquals(android.content.Intent.ACTION_SENDTO,preview.action)
        val doc=rule.activity.makeOffice(run.input,run.steps[1].spec)
        val binary=java.io.ByteArrayOutputStream()
        doc.write(binary)
        val content=java.util.zip.ZipInputStream(binary.toByteArray().inputStream()).use{input->
            var s=""
            while(true){
                val part=input.nextEntry?:break
                if(part.name=="word/document.xml")s=input.readBytes().toString(Charsets.UTF_8)
            }
            s
        }
        assertTrue("交付时间另约。然后打开地图。" in content)
        picture("meeting")
        tap("跳过")
        assertEquals(StepState.SKIPPED,run.steps[3].state)
        tap("保存流程")
        tap("确认保存 · 3 步")
        rule.waitUntil(6000){r.books.value!!.flows.size==1}
        val saved=runBlocking{r.reloadForTest()}
        assertEquals(3,saved.flows.single().steps.size)
        assertTrue(saved.tasks.isEmpty()&&saved.notes.isEmpty())
        assertEquals(0,run.opened)
        Log.i("RixuQA","Meeting preview checked real Word XML, local draft and reminder, mail draft. No outbound operation.")
    }
    @Test fun selectSourcesByStepAndSaveOnlyConsistentLinks(){
        val attachment=OfficeFile("fixture:data.csv","订单.csv",480)
        desk{board.files.add(attachment)}
        pick("快捷流程")
        val item=rule.onAllNodes(hasScrollAction()).onFirst()
        item.performScrollToNode(hasText("整理多份表格"))
        tap("整理多份表格")
        tap("预览本次流程")
        waitFor("选择保存文件夹")
        val run=rule.activity.desk.board.agent.history.first()
        assertEquals(listOf(1,2),run.steps[2].spec.fromSteps)
        picture("chain")
        pick("编排步骤");pick("上移第2步")
        assertEquals(Move.MERGE,run.steps[0].spec.move)
        val editor=rule.onAllNodesWithText("修改")[1]
        editor.performScrollTo().performClick()
        waitFor("文件来源")
        tap("本次所选原文件");tap("更新步骤")
        assertTrue(run.steps[1].spec.needsOriginals)
        pick("上移第2步")
        assertEquals(Move.STATS,run.steps.first().spec.move)
        assertEquals(listOf(2,1),run.steps[2].spec.fromSteps)
        tap("返回计划")
        tap("保存流程");tap("确认保存 · 3 步")
        rule.waitUntil(9000){r.books.value!!.flows.size==1}
        val saved=runBlocking{r.reloadForTest()}.flows.single()
        assertEquals(listOf(2,1),saved.steps.last().fromSteps)
        val restored=newRun(Book(),saved,java.time.LocalDate.now(),"","",listOf(attachment),AgendaSpan.NONE)
        assertEquals(Move.STATS,restored.steps.first().spec.move)
        assertTrue(restored.steps.all{it.pending})
        assertTrue(restored.requiresFolder)
    }
    @Test fun shareOnlyExplicitCompletedOutputsWithReadPermission(){
        val c=rule.activity
        val files=listOf("a","b","c").map{ProducedFile(android.net.Uri.parse("content://"+c.packageName+".files/private/$it"),"text/plain","$it.txt")}
        val intent=files.drop(1).shareMany()
        assertEquals(android.content.Intent.ACTION_CHOOSER,intent.action)
        @Suppress("DEPRECATION")
        val target=intent.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)!!
        assertEquals(android.content.Intent.ACTION_SEND_MULTIPLE,target.action)
        assertEquals(2,target.clipData!!.itemCount)
        assertEquals(files[1].uri,target.clipData!!.getItemAt(0).uri)
        assertTrue(target.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION!=0)
        assertEquals(0,target.flags and android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertTrue(runCatching{listOf(files[1],files[2].copy(uri=android.net.Uri.parse("file:///bad"))).shareMany()}.isFailure)
    }
}

