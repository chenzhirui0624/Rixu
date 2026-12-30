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
class ClipDeviceTest{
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
        instr.targetContext.openFileOutput("spoken_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        img.recycle()
    }
    @Before fun start(){
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true))}}
        desk{tab("study");open("clips")}
        waitFor("试听第一组对话")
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
        Thread.sleep(320)
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[n].assertTextContains(value)
    }

    private fun back(){
        desk{back()}
    }
    private fun group(label:String){
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
        tap(label)
    }
    private fun clip(id:String)=r.shelf.phrase(id,Book())!!
    @Test fun primarySceneAndDictationAreSaved(){
        picture("landing")
        group("求职与面试")
        waitFor("01   第一次联系招聘方")
        picture("interviews")
        tap("01   第一次联系招聘方");waitFor("整段播放")
        val first=clip("job0101.0")
        picture("player")
        pick("收藏此项")
        tap("隐藏英文");rule.onAllNodesWithText(first.en).assertCountEquals(0)
        tap("显示英文");tap("听写")
        waitFor("对照答案")
        type(0,"I saw a post.")
        picture("entered")
        tap("对照答案");waitFor("重填")
        picture("wrong")
        val b=runBlocking{r.reloadForTest()}
        assertEquals(first.id,b.pins.single().id)
        assertTrue(b.clipResult(first.id).missed())
        tap("问 AI · 练表达");waitFor("安排复习")
        tap("重填");type(0,first.en)
        tap("对照答案");waitFor("这句听对了")
        val fixed=runBlocking{r.reloadForTest()}.clipResult(first.id)
        assertTrue(fixed.done&&fixed.correct)
        assertEquals(1,fixed.mistakes)
        assertEquals(2,fixed.tried)
        tap("译写")
        type(0,"A draft for later.")
        back();tap("01   第一次联系招聘方");tap("译写")
        waitFor("A draft for later.")
        tap("接话");waitFor("轮到你了")
        picture("reply")
        tap("看示范");waitFor(clip("job0101.1").en)
        tap("A · 候选人");waitFor("这轮由你先开口。")
        rule.onAllNodesWithText("A draft for later.").assertCountEquals(0)
        picture("switch")
        val saved=runBlocking{r.reloadForTest()}
        assertEquals("A draft for later.",saved.clipResult(first.id).draft)
        val bytes=java.io.ByteArrayOutputStream()
        Archive.derive(java.util.UUID.randomUUID().toString()).use{k->
            Archive.save(bytes,saved,r.files,k)
            assertEquals(saved,Archive.read(bytes.toByteArray().inputStream(),r.files,null,existing=k).first)
        }
    }
    @Test fun playPauseResumeAndSkipWithoutCrossingProgress(){
        val set=(0..3).map{clip("job0101.$it")}
        val box=r.voices
        runBlocking{r.commit{it.copy(config=it.config.copy(playSpeed=1.35f,pauseMs=90))}}
        val a=rule.activity.desk.audio
        desk{audio.listen(box,set,Listen.ALL)}
        Thread.sleep(220)
        desk{audio.pause();assertTrue(audio.paused)}
        Thread.sleep(700)
        assertEquals(set[0].id,a.current?.clipId)
        assertTrue(runBlocking{r.snapshot()}.phraseHistory.isEmpty())
        desk{audio.pause()}
        rule.waitUntil(22000){a.current==null}
        assertEquals("",a.problem)
        val b=runBlocking{r.reloadForTest()}
        assertEquals(set.map{it.id},b.phraseHistory.map{it.id})
        assertTrue(b.phraseHistory.all{it.heard&&!it.done})
        desk{audio.listen(box,set.takeLast(1),Listen.REPEAT)}
        Thread.sleep(160)
        desk{audio.listen(box,set.take(1))}
        rule.waitUntil(10000){a.current==null}
        assertEquals("",a.problem)
        assertNull(a.current)
        Log.i("RixuQA","Four clips played at 1.35x with pause, override, repeat and gap. ${box.info.built} bundled.")
    }
    @Test fun lexicalSearchAndSupport(){
        pick("搜索句库")
        val ms=SystemClock.elapsedRealtime()
        rule.onNode(hasSetTextAction()).performTextReplacement("门禁")
        waitFor("My badge stopped working at the main entrance.")
        Log.i("RixuQA","First Chinese query visible in ${SystemClock.elapsedRealtime()-ms} ms including debounce")
        picture("search")
        tap("My badge stopped working at the main entrance.")
        waitFor("整段播放")
        desk{open("definition","job0502.0",text="badge")}
        waitFor("再听这一句")
        tap("加入生词本")
        val b=runBlocking{r.reloadForTest()}
        assertEquals("My badge stopped working at the main entrance.",b.words.single().context)
        back();back()
        rule.onNode(hasSetTextAction()).performTextReplacement("permission")
        val matches=runBlocking{r.shelf.findClips(b,"permission",0)}
        waitFor(matches.hits.first().phrase.en)
        picture("latin")
        for(i in 1..(args.getString("rechecks")?.toIntOrNull()?:1)){
            for(term in listOf("Monday","shipment","供应商","面试","权限","license")){
                val hit=runBlocking{r.shelf.findClips(b,term,0)}.hits.first()
                rule.onNode(hasSetTextAction()).performTextReplacement(term)
                waitFor(hit.phrase.en)
                waitFor(hit.phrase.zh)
            }
        }
    }
    @Test fun reviewQueueAndCalendar(){
        val items=listOf("job0101.1","job0702.4","job0809.5")
        val lines=items.map(::clip)
        runBlocking{r.commit{book->
            var next=book
            for(p in lines)next=next.gradeClip(p,"demo","saved",false)
            next.copy(phraseHistory=next.phraseHistory.mapIndexed{i,p->p.copy(last=now()+i*1000)})
        }}
        tap("错句订正")
        waitFor("复练前 3 句")
        picture("review")
        tap("复练前 3 句")
        waitFor("对照答案")
        type(0,lines[2].en)
        tap("对照答案")
        waitFor("这句听对了")
        tap("下一句")
        tap("中文提示");waitFor(lines[1].zh)
        assertEquals(2,runBlocking{r.reloadForTest()}.phraseHistory.count{it.missed()})
    }
    @Test fun optionalVoiceUIAndCommunity(){
        tap("拓展语料")
        group("一般疑问")
        waitFor("有音频");tap("有音频")
        picture("index")
        tap("第 1 组   ·   1–10 句")
        waitFor("内置语音");waitFor("整组播放")
        picture("community")
        tap("许可");waitFor("语料和许可")
        back()
        back();back()
        pick("管理句库语音")
        waitFor("句库语音");waitFor(AUDIO_TITLE)
        picture("pack")
    }
}

