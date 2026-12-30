package cn.rixu.daily

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.util.Collections
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Use the isolated test application only. Each scenario restores its starting book. */
@RunWith(AndroidJUnit4::class)
class RhythmDeviceTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val instr=InstrumentationRegistry.getInstrumentation()
    private val capture=InstrumentationRegistry.getArguments().getString("rhythmShots")=="yes"
    private lateinit var prior:Book
    private lateinit var r:Repo
    private val today=LocalDate.now()
    private val tomorrow=today.plusDays(1)
    private val morning="每天早上七点喝水、洗漱、吃早餐、换衣服"
    private val departure="明天下午四点有预约，三点二十出门。出门前要洗头、换衣服、准备证件和充电宝，再留半小时吃饭。"
    private val marker="hidden-key-for-test-only"
    private val messages=Collections.synchronizedList(mutableListOf<String>())
    private val keys=mutableMapOf<String,ByteArray?>()
    private var response="""{"items":[{"title":"参观展览","date":"后天","time":"15:00","mins":60}]}"""
    private val mock=ModelWire(OkHttpClient.Builder().addInterceptor{chain->
        val req=chain.request()
        val text=Buffer().also{req.body?.writeTo(it)}.readUtf8()
        messages.add(text)
        val packet=buildJsonObject{
            putJsonArray("choices"){add(buildJsonObject{putJsonObject("message"){put("content",response)}})}
        }
        Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("ok")
            .body(packet.toString().toResponseBody("application/json".toMediaType())).build()
    }.build())
    private fun desk(op:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.op()}
        rule.waitForIdle()
    }
    private fun checkBook()=runBlocking{r.snapshot()}
    private fun screenHeld():Boolean{
        fun held(v:android.view.View):Boolean{
            if(v.keepScreenOn)return true
            return v is android.view.ViewGroup&&(0 until v.childCount).any{held(v.getChildAt(it))}
        }
        var on=false
        rule.activityRule.scenario.onActivity{on=held(it.window.decorView)}
        return on
    }
    private fun ready(test:(Book)->Boolean){
        rule.waitUntil(13000){test(checkBook())}
        rule.waitForIdle()
    }
    private fun capture(tag:String){
        if(!capture)return
        rule.waitForIdle();Thread.sleep(270)
        val pic=instr.uiAutomation.takeScreenshot()?:return
        instr.targetContext.openFileOutput("rhythm_$tag.png",0).use{pic.compress(Bitmap.CompressFormat.PNG,100,it)}
        pic.recycle()
    }
    private fun getNode(matcher:SemanticsMatcher):SemanticsNodeInteraction{
        rule.waitForIdle()
        if(rule.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()){
            val list=rule.onAllNodes(hasScrollToIndexAction())
            if(list.fetchSemanticsNodes().isNotEmpty())runCatching{list.onFirst().performScrollToNode(matcher)}
        }
        try{rule.waitUntil(10000){rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()}}
        catch(ex:Throwable){capture("problem");throw AssertionError("找不到 "+matcher,ex)}
        val node=rule.onAllNodes(matcher).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(node.fetchSemanticsNode()))node.performScrollTo()
        return node.assertIsDisplayed()
    }
    private fun tap(text:String){getNode(hasText(text)).performClick();rule.waitForIdle()}
    private fun icon(text:String){getNode(hasContentDescription(text)).performClick();rule.waitForIdle()}
    private fun exists(label:String){getNode(hasText(label))}
    private fun fill(n:Int,text:String){
        rule.onAllNodes(hasSetTextAction())[n].performScrollTo().performTextReplacement(text)
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[n].assertTextContains(text)
    }
    private fun local(words:String){
        desk{open("spoken",day=dayNow())}
        fill(0,words)
        tap("本机整理")
        exists("核对安排")
    }
    private fun clean()=Book(config=Preferences(shownIntro=true,engDays="1234567",examDays="",essayDays=""))
    @Before fun begin(){
        require(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=checkBook()
        for(key in listOf(DIRECTORY_SLOT,CHAT_SLOT,PHOTO_SLOT,WORK_SLOT)){
            keys[key]=r.vault.get(key);r.vault.save(key,null)
        }
        runBlocking{r.commit{clean()}}
        desk{board.clear();tab("home");wire=mock}
        exists("时间线")
    }
    @After fun end(){
        if(::prior.isInitialized){
            desk{board.clear();tab("home");wire=modelWire}
            runBlocking{r.commit{prior}}
            for((key,value) in keys)r.vault.save(key,value)
        }
    }
    @Test fun spokenMultiplePreviewSelectEditAndUndo(){
        capture("empty")
        icon("一句话安排")
        exists("出门前");capture("compose")
        tap("出门前")
        rule.onAllNodes(hasSetTextAction()).onFirst().assertTextContains(departure)
        tap("本机整理")
        exists(tomorrow.dayCaption());capture("preview")
        assertTrue(checkBook().tasks.isEmpty())
        icon("不加入 换衣服")
        icon("修改 洗头")
        fill(0,"洗头吹干");fill(1,"35")
        tap("更新预览");exists("洗头吹干")
        assertTrue(checkBook().tasks.isEmpty())
        tap("确认加入 5 件")
        tap("确认加入")
        ready{it.tasks.size==5}
        val tasks=checkBook().tasks
        assertTrue(tasks.all{it.day==tomorrow.toString()})
        assertEquals(920,tasks.first{it.title=="出门"}.minute)
        assertEquals(960,tasks.first{it.title=="预约"}.minute)
        assertEquals(35,tasks.first{it.title=="洗头吹干"}.duration)
        assertTrue(tasks.all{tasks.clashes(it).isEmpty()})
        tap("撤销")
        ready{it.tasks.isEmpty()}
        assertTrue(messages.isEmpty())
    }
    @Test fun speakTimelineShowsAllAndKeepsChoice(){
        local(departure)
        tap("确认加入 6 件");tap("确认加入");ready{it.tasks.size==6}
        desk{snacks.currentSnackbarData?.dismiss()}
        exists("洗头")
        capture("departure")
        exists("预约");capture("all")
        tap("清单");ready{!it.config.timeline}
        desk{tab("home");selectDay(tomorrow)}
        exists("洗头")
        tap("时间线");ready{it.config.timeline}
        assertTrue(messages.isEmpty())
    }
    @Test fun morningThroughTimerBackupAndTomorrow(){
        local(morning);exists("确认加入 1 件")
        capture("groupPreview");tap("确认加入 1 件")
        if(rule.onAllNodesWithText("确认加入").fetchSemanticsNodes().isNotEmpty())tap("确认加入")
        ready{it.tasks.size==1}
        val parent=checkBook().tasks.single()
        assertEquals("D",parent.repeat)
        val occurrence=parent.forDate(today)
        desk{snacks.currentSnackbarData?.dismiss()}
        exists(parent.title)
        if(rule.onAllNodesWithContentDescription("完成 喝水").fetchSemanticsNodes().isEmpty())tap("0/4 步")
        icon("完成 喝水")
        ready{it.task(occurrence.id)!!.steps.first().done}
        capture("morning")
        tap("逐步做")
        ready{it.activeFocus()!=null}
        exists("暂停")
        tap("计时时保持亮屏")
        getNode(hasText("查看全部步骤")).performClick()
        exists("收起全部步骤")
        assertTrue(screenHeld())
        tap("收起全部步骤")
        assertEquals("洗漱",checkBook().activeFocus()!!.name)
        Thread.sleep(1150)
        tap("暂停");ready{it.activeFocus()?.until==0L}
        assertFalse(screenHeld())
        val before=checkBook().activeFocus()!!.remaining()
        tap("加 5 分钟");ready{it.activeFocus()?.remaining()==before+300}
        capture("pause")
        rule.activityRule.scenario.recreate()
        exists("继续")
        assertEquals(before+300,checkBook().activeFocus()!!.remaining())
        tap("继续");tap("完成这步，开始下一步")
        ready{it.activeFocus()?.name=="吃早餐"}
        exists("吃早餐")
        assertTrue(screenHeld())
        capture("timer")
        val snap=checkBook()
        assertEquals(2,snap.task(occurrence.id)!!.steps.count{it.done})
        assertTrue(snap.dayTasks(tomorrow).single().steps.none{it.done})
        val key=Archive.derive("rhythm-pass-test")
        val bytes=ByteArrayOutputStream().also{Archive.save(it,snap,r.files,key)}.toByteArray()
        val recovered=Archive.read(bytes.inputStream(),r.files,null,existing=key).first
        assertEquals(snap,recovered)
        tap("结束计时");ready{it.activeFocus()==null}
        assertFalse(screenHeld())
        desk{selectDay(tomorrow);snacks.currentSnackbarData?.dismiss()}
        exists("0/4 步")
        assertTrue(messages.isEmpty())
    }
    @Test fun modelOptInAndWrongDate(){
        val v=r.vault
        val old=v.directory()
        val p=Provider(label="日程演练",root="https://local.example/v1",model="calendar-mock",key=marker)
        v.publish(old,old.update(p,true,setOf(Purpose.AGENDA)))
        runBlocking{r.commit{it.copy(diary=listOf(Entry(text="私密日记")),
            tasks=listOf(Task(title="保密的现有日程",day=tomorrow.toString(),minute=900)))}}
        desk{open("spoken",day=dayNow())}
        fill(0,"明天下午三点参观展览")
        tap("用 AI 编排")
        exists("发送");assertTrue(messages.isEmpty())
        tap("取消");assertTrue(messages.isEmpty())
        tap("用 AI 编排");tap("发送")
        exists(tomorrow.dayCaption())
        getNode(hasText("纠正模型日期",substring=true))
        capture("modelReview")
        val req=messages.single()
        assertTrue("calendar-mock" in req)
        assertTrue(marker !in req&&"私密日记" !in req&&"保密的现有日程" !in req)
        assertEquals(1,checkBook().tasks.size)
        tap("确认加入 1 件");tap("取消")
        assertEquals(1,checkBook().tasks.size)
        tap("改原话")
        response="{}"
        tap("用 AI 编排");tap("发送")
        getNode(hasText("日程格式",substring=true))
        assertEquals(1,checkBook().tasks.size)
        tap("本机整理");exists("核对安排")
        assertEquals(2,messages.size)
    }
    @Test fun recurringTemplatesAndInbox(){
        tap("选日常流程")
        exists("晨间准备")
        capture("templates")
        tap("晨间准备")
        tap("保存")
        ready{it.tasks.size==1}
        val t=checkBook().tasks.single()
        assertEquals("D",t.repeat);assertEquals(4,t.steps.size)
        desk{tab("home");snacks.currentSnackbarData?.dismiss()}
        icon("完成 晨间准备")
        ready{it.dayTasks(today).single().done}
        assertTrue(checkBook().dayTasks(today).single().steps.all{it.done})
        assertTrue(!checkBook().dayTasks(tomorrow).single().done)
        tap("日常流程")
        exists("我的重复安排")
        tap("晨间准备")
        exists("管理重复安排")
        getNode(hasText("起停止重复",substring=true)).performClick()
        tap("停止重复")
        ready{it.dayTasks(tomorrow).isEmpty()}
        assertTrue(checkBook().dayTasks(today).single().done)
        desk{tab("home");open("spoken",day=tomorrow.toString());snacks.currentSnackbarData?.dismiss()}
        fill(0,"明天上午九点提醒我拿快递")
        tap("待安排");tap("本机整理")
        exists("确认加入 1 件");tap("确认加入 1 件")
        ready{it.unplanned().size==1}
        assertEquals(-1,checkBook().unplanned().single().alert)
        desk{snacks.currentSnackbarData?.dismiss()}
        tap("明天找空档")
        getNode(hasText("放到 ",substring=true)).performClick()
        ready{it.unplanned().isEmpty()}
        assertEquals(480,checkBook().dayTasks(tomorrow).single().minute)
    }
    @Test fun androidDictationIsEditableAndNeverAutosaved(){
        val filter=android.content.IntentFilter(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        val text="明天下午三点半提醒我拿快递"
        val output=android.content.Intent().putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS,arrayListOf(text))
        val sample=android.app.Instrumentation.ActivityResult(Activity.RESULT_OK,output)
        val watcher=instr.addMonitor(filter,sample,true)
        try{
            desk{memory.remove("speechNotice")}
            if(rule.onAllNodesWithText("说日程").fetchSemanticsNodes().isEmpty())icon("说日程")else tap("说日程")
            exists("开始说话")
            assertEquals(0,watcher.hits)
            tap("开始说话")
            rule.waitUntil(10000){rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()}
            assertEquals(1,watcher.hits)
            assertTrue(messages.isEmpty()&&checkBook().tasks.isEmpty())
            fill(0,"明天下午四点提醒我拿快递")
            tap("本机整理");exists("确认加入 1 件")
            assertTrue(checkBook().tasks.isEmpty())
            tap("确认加入 1 件")
            ready{it.tasks.size==1}
            assertEquals(960,checkBook().tasks.single().minute)
        }finally{instr.removeMonitor(watcher)}
    }
    @Test fun assistantTextArrivesButNeverSent(){
        val text="明天下午3点半提醒我拿快递"
        desk{tab("assistant");board.agent.query=text}
        tap("排日程")
        getNode(hasSetTextAction()).assertTextContains(text)
        tap("本机整理");exists("核对安排");tap("确认加入 1 件")
        ready{it.tasks.size==1}
        val item=checkBook().tasks.single()
        assertEquals(tomorrow.toString(),item.day)
        assertEquals(930,item.minute);assertEquals(0,item.alert)
        assertTrue(messages.isEmpty())
    }
    @Test fun movingWholeDateUpdatesOnlyPreview(){
        local("明天上午九点开会，整理清单")
        tap("整组改期");tap("后天")
        exists(tomorrow.plusDays(1).dayCaption())
        getNode(hasText("09:00",substring=true))
        assertTrue(checkBook().tasks.isEmpty())
        tap("确认加入 2 件")
        ready{it.tasks.size==2}
        assertTrue(checkBook().tasks.all{it.day==tomorrow.plusDays(1).toString()})
    }
    @Test fun planChangesWhileReviewing(){
        local("明天写周报半小时")
        getNode(hasText("08:00",substring=true))
        runBlocking{r.commit{it.putTask(Task(title="已排的会",day=tomorrow.toString(),minute=480,duration=30))}}
        getNode(hasText("08:35",substring=true))
        tap("确认加入 1 件")
        ready{it.tasks.size==2}
        val saved=checkBook()
        assertTrue(saved.tasks.all{saved.tasks.clashes(it).isEmpty()})
        assertEquals("已排的会",saved.tasks[0].title)
        assertEquals(515,saved.tasks[1].minute)
    }
    @Test fun eveningBatchAndUndo(){
        val meeting=Task(title="碰面",day=tomorrow.toString(),minute=480,duration=40)
        val a=Task(title="交寄快递",day=dayNow(),minute=480,duration=20)
        val b=Task(title="整理文件",day=dayNow(),duration=15)
        val done=Task(title="给花浇水",day=dayNow(),done=true)
        val book=clean().copy(tasks=listOf(a,b,meeting,done,rituals.first().task(today)))
        runBlocking{r.commit{book}}
        desk{tab("home")}
        tap("回顾");exists("一天回顾")
        tap("全选可移项")
        exists("移到明天 · 2 件")
        capture("review")
        tap("保留时刻")
        exists("还有 1 件要调整")
        tap("找空档")
        tap("移到明天 · 2 件")
        exists("移动 2 件")
        assertEquals(book.tasks,checkBook().tasks)
        tap("移动 2 件")
        ready{it.dayTasks(tomorrow).size==4}
        assertEquals(2,checkBook().dayTasks(today).size)
        assertEquals(525,checkBook().task(a.id)?.minute)
        tap("撤销")
        ready{it.tasks==book.tasks}
        assertEquals(4,checkBook().dayTasks(today).size)
    }
    @Test fun frontPageAndProgress(){
        val minute=clockMinute()
        val start=(minute-6).coerceIn(0,1410)
        val earlier=rituals[0].task(today).copy(steps=rituals[0].task(today).steps.take(3),repeat="",
            duration=25)
        val current=Task(title="整理周报",day=dayNow(),minute=start,duration=30,motif="file")
        val next=Task(title="和同事碰个面",day=dayNow(),minute=(start+55).coerceAtMost(1430),duration=10,motif="meet")
        val b=clean().copy(tasks=listOf(earlier,current,next))
        runBlocking{r.commit{b}}
        desk{tab("home")}
        exists("整理周报")
        capture("today")
        tap("0/3 步")
        icon("完成 喝水")
        ready{it.task(earlier.id)!!.steps.first().done}
        capture("openSteps")
        tap("1/3 步")
        icon("完成 整理周报")
        ready{it.task(current.id)!!.done}
        tap("撤销")
        ready{!it.task(current.id)!!.done}
        if(minute<1400){
            tap("开始专注");ready{it.activeFocus()!=null}
            exists("暂停")
            icon("返回")
            ready{it.activeFocus()!=null}
            icon("暂停计时");ready{it.activeFocus()?.until==0L}
            capture("session")
            icon("继续计时");ready{(it.activeFocus()?.until?:0L)>0L}
        }
    }
    @Test fun weeklyRibbonAndManualSteps(){
        val date=today.plusWeeks(1)
        val item=Task(title="准备联络",day=date.toString(),minute=600,duration=20)
        runBlocking{r.commit{it.putTask(item)}}
        rule.onNodeWithTag("dateStrip").performTouchInput{swipeLeft()}
        exists("准备联络")
        tap("准备联络");icon("编辑待办")
        tap("自动图标");icon("颜色 梅紫")
        capture("colors")
        icon("图标 沟通")
        tap("添加步骤")
        rule.onAllNodes(hasSetTextAction()).filter(hasAnyAncestor(isDialog())).onFirst().performTextReplacement("确认联系人")
        rule.onAllNodes(hasText("保存") and hasAnyAncestor(isDialog())).onFirst().performClick()
        exists("确认联系人")
        tap("保存")
        ready{it.tasks.single().steps.size==1}
        assertEquals(5,checkBook().tasks.single().duration)
        assertEquals(4,checkBook().tasks.single().tint)
        assertEquals("chat",checkBook().tasks.single().motif)
    }
}
