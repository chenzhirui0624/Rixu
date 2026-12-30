package cn.rixu.daily

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.serialization.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
class MissionDeviceTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private lateinit var prior:Book
    private lateinit var r:Repo
    private val originals=mutableMapOf<String,ByteArray?>()
    private fun desk(job:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.job()}
        rule.waitForIdle()
    }
    private fun tap(value:String){
        rule.waitUntil(8000){rule.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()}
        val item=rule.onAllNodesWithText(value).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(item.fetchSemanticsNode()))item.performScrollTo()
        item.assertIsDisplayed().performClick()
    }
    @Before fun start(){
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        for(key in listOf(DIRECTORY_SLOT,CHAT_SLOT,PHOTO_SLOT,WORK_SLOT)){
            originals[key]=r.vault.get(key)
            r.vault.save(key,null)
        }
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true))}}
        desk{board.clear();tab("assistant");open("assistantTools")}
    }
    @After fun clean(){
        if(::prior.isInitialized){
            desk{board.clear();wire=modelWire;tab("home")}
            runBlocking{r.commit{prior}}
            for((key,value) in originals)r.vault.save(key,value)
        }
    }
    @Test fun localTwoActionsPauseAndUndo(){
        tap("安排明天");tap("看步骤")
        tap("修改")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("现场核查")
        tap("更新步骤")
        tap("核对并执行 2 步");tap("确认执行")
        rule.waitUntil(7500){r.books.value!!.tasks.size==2}
        val b=runBlocking{r.reloadForTest()}
        assertEquals(listOf("现场核查","准备周会"),b.tasks.map{it.title})
        assertEquals(540,b.tasks.first().minute);assertEquals(900,b.tasks.last().minute)
        assertEquals(0,b.tasks.first().alert)
        tap("撤回这步");tap("撤回")
        rule.waitUntil(8000){r.books.value!!.tasks.size==1}
        assertEquals("准备周会",runBlocking{r.reloadForTest()}.tasks.single().title)
    }
    @Test fun mockedPlannerScopeAndPhoneHandoff(){
        val secret="never-in-book-demo"
        val provider=Provider(label="本机测试",root="https://example.invalid/v1",key=secret,model="m")
        val init=r.vault.directory()
        r.vault.publish(init,init.update(provider,true,setOf(Purpose.WORK)))
        runBlocking{r.commit{it.copy(tasks=listOf(Task(title="只发标题",notes="不发待办的说明",day=dayNow()),
            Task(title="日记保密",source="private",day=dayNow())))}}
        val request=AtomicReference("")
        val mock=ModelWire(OkHttpClient.Builder().addInterceptor{chain->
            val req=chain.request()
            request.set(Buffer().also{req.body?.writeTo(it)}.readUtf8())
            val answer=MissionReply("按要求核对",listOf(step(Move.NOTE,"纪要","当天的内容"),step(Move.TODO,"会后追踪",day=dayNow()),step(Move.PAGE,"英语")))
            val out=buildJsonObject{putJsonArray("choices"){add(buildJsonObject{put("message",jsonTurn("assistant",codec.encodeToString(answer)))})}}
            Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("ok")
                .body(out.toString().toResponseBody("application/json".toMediaType())).build()
        }.build())
        desk{wire=mock;externalReturn++;board.agent.template("核对清单，留一条纪要和一个待办，然后打开英语",AgendaSpan.TODAY,true)}
        tap("核对")
        assertEquals("",request.get())
        tap("允许发送，生成步骤")
        tap("核对并执行 2 步")
        assertTrue("只发标题" in request.get()&&"日记保密" !in request.get()&&"不发待办的说明" !in request.get()&&secret !in request.get())
        assertEquals(2,r.books.value!!.tasks.size)
        tap("确认执行")
        rule.waitUntil(8000){r.books.value!!.tasks.size==3}
        assertEquals("当天的内容",runBlocking{r.reloadForTest()}.notes.single().body)
        tap("现在打开")
        rule.waitForIdle()
        desk{
            assertEquals("english",page.name)
            val run=board.agent.history.first()
            assertEquals(1,run.opened);assertEquals(2,run.success)
            back();board.agent.execute(run)
        }
        assertEquals(3,runBlocking{r.reloadForTest()}.tasks.size)
        tap("接着提要求")
        desk{assertTrue("会后追踪" in board.agent.carry)}
    }
    @Test fun onlyTypedPlatformIntentsAndLocalLabels(){
        val ctx=rule.activity
        val p=ctx.packageName
        val dial=step(Move.DIAL,target="+15555550176").phoneIntent(p)
        assertEquals(Intent.ACTION_DIAL,dial.action)
        assertEquals("tel",dial.data!!.scheme)
        val alarm=step(Move.ALARM,"测试",time="09:05").phoneIntent(p)
        assertEquals(9,alarm.getIntExtra(AlarmClock.EXTRA_HOUR,-1))
        assertEquals(5,alarm.getIntExtra(AlarmClock.EXTRA_MINUTES,-1))
        assertFalse(alarm.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI,true))
        val timer=step(Move.TIMER,minutes=3).phoneIntent(p)
        assertEquals(180,timer.getIntExtra(AlarmClock.EXTRA_LENGTH,0))
        val calendar=step(Move.CALENDAR,"会议",day="2031-06-03",time="14:00",minutes=40).phoneIntent(p)
        assertEquals(40*60000L,calendar.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME,0)-calendar.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,0))
        assertEquals("mailto",step(Move.MAIL,"报告","草稿",target="test@example.org").phoneIntent(p).data!!.scheme)
        assertEquals("geo",step(Move.MAP,"车站").phoneIntent(p).data!!.scheme)
        assertEquals(Settings.ACTION_WIFI_SETTINGS,step(Move.SETTINGS,"无线网络").phoneIntent(p).action)
        val choices=ctx.appTargets()
        assertTrue(choices.isNotEmpty()&&choices.none{it.component.packageName==p})
        val sample=choices.first()
        assertEquals(sample.component,sample.launch().component)
        assertEquals(Intent.ACTION_MAIN,sample.launch().action)
    }
    /** Pick a fresh QA folder on an isolated emulator. Refuses any non-empty or unexpected directory. */
    @Test fun outputInPickedDirectory(){
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("missionFolder")=="yes")
        val ctx=rule.activity
        val picked=AtomicReference<Uri>()
        val folder=InstrumentationRegistry.getArguments().getString("qaFolder")?:"RixuMissionQA"
        require(folder.matches(Regex("RixuMissionQA[0-9]{0,8}")))
        check(ctx.packageName.endsWith(".testbed"))
        val begin=DocumentsContract.buildDocumentUri("com.android.externalstorage.documents","primary:Documents/$folder")
        rule.activityRule.scenario.onActivity{act->
            act.activityResultRegistry.register("test-mission-root",ActivityResultContracts.OpenDocumentTree()){picked.set(it)}.launch(begin)
        }
        rule.waitUntil(180000){picked.get()!=null}
        val root=DocumentFile.fromTreeUri(ctx,picked.get())!!
        check(root.name==folder)
        check(root.listFiles().isEmpty())
        val round=root.createDirectory("round-"+uid())!!
        val source=round.createDirectory("originals")!!
        try{
            val files=listOf("first.csv","second.csv").mapIndexed{i,name->
                val f=source.createFile("text/csv",name)!!
                ctx.output(f.uri).bufferedWriter().use{it.write("item,count\napples,2\ntype$i,3")}
                ctx.workFile(f.uri)
            }
            val e=MissionInput(ReviewedWork("整理",files.mapIndexed{i,f->WorkExcerpt("f"+(i+1),f.name,"")}),files)
            val cmd=step(Move.GROUP,option="month")
            runBlocking{
                assertFalse(ctx.publishAction(e,cmd,picked.get()).incomplete)
                assertTrue(ctx.publishAction(e,cmd,picked.get()).incomplete)
                val output=step(Move.MERGE,"合并检查",format="xlsx",option="unique")
                val excel=ctx.publishAction(e,output,picked.get()).written!!
                val cells=ctx.officeRead(ctx.workFile(excel.uri)).grids.single().rows
                assertEquals(4,cells.size)
                val chain=MissionRun(input=e,cfg=null)
                chain.stage=RunStage.REVIEW
                chain.steps.add(WorkStep(output).also{it.report=WorkReceipt("第一步",written=excel);it.state=StepState.OK})
                val stats=WorkStep(step(Move.STATS,"去重统计",format="xlsx").copy(fromSteps=listOf(1)))
                val zip=WorkStep(step(Move.ZIP,"成品包").copy(fromSteps=listOf(1,2)))
                chain.steps.add(stats);chain.steps.add(zip)
                chain.steps.map{it.spec}.checkLinks()
                assertTrue(runCatching{ctx.continueOutput(chain,zip,picked.get())}.exceptionOrNull() is UserIssue)
                stats.report=ctx.continueOutput(chain,stats,picked.get())
                stats.state=StepState.OK
                val values=ctx.officeRead(ctx.workFile(stats.report!!.written!!.uri)).grids.single().rows
                assertEquals(listOf("3","3","8"),values.single{it[1]=="count"}.subList(2,5))
                val parcel=ctx.continueOutput(chain,zip,picked.get())
                zip.report=parcel;zip.state=StepState.OK
                val result=parcel.written!!
                ZipInputStream(ctx.input(result.uri)).use{data->
                    val titles=generateSequence{data.nextEntry?.name}.toList()
                    assertEquals(listOf(excel.label,stats.report!!.written!!.label).sorted(),titles.sorted())
                }
                val naked=chain.summaryText(false,false,false)
                assertTrue(result.label !in naked&&excel.label !in naked&&excel.uri.toString() !in naked)
                assertTrue(excel.label in chain.summaryText(true,true,false))
                desk{board.agent.history.add(0,chain);open("mission",chain.id)}
                tap("写一份工作记录");tap("去编辑")
                rule.waitUntil(6000){ctx.desk.page.name=="note"}
                assertTrue(ctx.desk.page.text.contains("第 1、2 步的成品"))
                assertTrue(ctx.desk.page.text==naked)
                desk{back()}
                tap("用成品接着做")
                tap(excel.label)
                tap(result.label)
                tap("统计各列")
                tap("带到助手")
                rule.waitUntil(8000){ctx.desk.page.name=="assistantTools"&&ctx.desk.board.files.size==1}
                assertEquals(stats.report!!.written!!.uri.toString(),ctx.desk.board.files.single().uri)
                assertEquals("分列统计",ctx.desk.board.agent.query)
                assertFalse(ctx.desk.board.agent.online||ctx.desk.board.agent.useBody)
                tap("看步骤")
                rule.waitUntil(12000){ctx.desk.board.agent.history.first().let{it!==chain&&it.stage==RunStage.REVIEW}}
                val follow=ctx.desk.board.agent.history.first()
                assertEquals(Move.STATS,follow.steps.single().spec.move)
                assertEquals(0,follow.success)
                android.util.Log.i("RixuQA","Follow-up UI gave one selected spreadsheet to the planner; receipt retained no file names or provider URIs.")
                val changed=excel.copy(checksum=ByteArray(32))
                assertTrue(runCatching{ctx.verifiedProducts(listOf(changed))}.exceptionOrNull() is UserIssue)
                android.util.Log.i("RixuQA","Linked results over SAF: merged 4 records to 3 unique rows, count total 8 instead of 10, read back two XLSX files inside ZIP, rejected missing output and wrong hash.")
                assertTrue(runCatching{ctx.publishAction(e,output,picked.get())}.exceptionOrNull() is UserIssue)
                val inventory=ctx.publishAction(e,step(Move.INVENTORY,"文件目录"),picked.get()).written!!
                assertTrue("first" in ctx.officeRead(ctx.workFile(inventory.uri)).text)
                val archive=ctx.publishAction(e,step(Move.ZIP,"打包验证"),picked.get()).written!!
                ZipInputStream(ctx.input(archive.uri)).use{z->assertEquals(2,generateSequence{z.nextEntry}.count())}
                val word=ctx.publishAction(e,step(Move.DOCUMENT,"小结","核对两份文件",format="docx"),picked.get()).written!!
                assertTrue("核对两份" in ctx.officeRead(ctx.workFile(word.uri)).text)
                assertEquals(2,source.listFiles().size)
                assertTrue(files.all{ctx.input(Uri.parse(it.uri)).bufferedReader().use{r->"apples" in r.readText()}})
                android.util.Log.i("RixuQA","Mission real SAF copy + duplicates + spreadsheet + inventory + archive + Word verified")
            }
        }finally{round.delete()}
    }
}
