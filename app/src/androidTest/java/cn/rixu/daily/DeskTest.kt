package cn.rixu.daily

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking

/** End-to-end tests for the separate testbed package. No commercial API credentials are used. */
@RunWith(AndroidJUnit4::class)
class DeskTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var r:Repo
    private lateinit var prior:Book
    private fun snapshot()=runBlocking{r.snapshot()}
    private fun cold()=runBlocking{r.reloadForTest()}
    private fun desk(op:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.op()}
        rule.waitForIdle()
    }
    private fun text(label:String)=rule.onNodeWithText(label)
    private fun tap(label:String)=text(label).performScrollTo().performClick()
    private fun reveal(match:SemanticsMatcher) {
        if(rule.onAllNodes(match).fetchSemanticsNodes().isEmpty())
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(match)
    }
    private fun type(value:String) {
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(value)
        rule.activityRule.scenario.onActivity { a->
            val key=a.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            key.hideSoftInputFromWindow(a.window.decorView.windowToken,0)
        }
        rule.waitForIdle()
    }
    private fun persisted(cond:(Book)->Boolean){
        rule.waitUntil(8000){r.books.value?.let(cond)==true}
        assertTrue("Disk should match the update",cond(cold()))
        rule.waitForIdle()
    }
    @Before fun setup(){
        r=rule.activity.application.repo
        prior=snapshot()
        check(rule.activity.packageName.endsWith(".testbed"))
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true,playSpeed=1.35f,pauseMs=0))}}
        desk{tab("home")}
    }
    @After fun cleanup(){
        if(this::prior.isInitialized){
            desk{tab("home")}
            runBlocking{r.commit{prior}}
        }
    }
    @Test fun enableBundledDictionaryAndRetry(){
        val existing=r.lex.extended
        try{
            if(existing)r.lex.uninstall()
            val course=Course(rule.activity)
            val term="troubleshooting"
            assertTrue(r.lex.find(term,course,true).isEmpty())
            desk{open("dictionary",text=term)}
            fun visible(label:String){
                rule.waitUntil(9000){rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}
            }
            visible("启用并重新查找")
            tap("启用并重新查找")
            persisted{PACK in it.packs}
            rule.waitUntil(9000){
                rule.onAllNodesWithContentDescription("朗读 "+term).fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(r.lex.extended)
            assertEquals(17604608L,r.lex.size)
            r.lex.close()
            for(key in listOf(term,"scalability","prioritization","cross-functional")){
                val result=r.lex.find(key,course,true).single()
                assertTrue(result.cn.isNotBlank())
            }
            assertTrue(r.lex.find("会议",course).any{it.word.clean()=="meeting"})
            desk{open("storage")}
            tap("移除扩展版")
            text("移除").performClick()
            persisted{PACK !in it.packs}
            assertFalse(r.lex.extended)
            assertTrue(r.lex.find(term,course,true).isEmpty())
            assertTrue(r.lex.find("move",course,true).single().cn.isNotBlank())
            android.util.Log.i("RixuQA","Offline extension activated, query retried, reopened, removed, core available")
        }finally{
            if(existing)r.lex.installBundled()else if(r.lex.extended)r.lex.uninstall()
        }
    }
    @Test fun titleOnlyEditCheckAndJournalDraft(){
        desk{open("edit",day=dayNow())}
        type("比较两份报价")
        rule.onAllNodesWithText("保存").onFirst().performClick()
        persisted{it.tasks.size==1&&it.tasks[0].title=="比较两份报价"}
        val task=snapshot().tasks.single()
        assertEquals(dayNow(),task.day)
        desk{open("task",task.id)}
        rule.onNodeWithContentDescription("编辑待办").performClick()
        type("核对两份报价和税率")
        rule.onAllNodesWithText("保存").onFirst().performClick()
        persisted{it.tasks.single().title=="核对两份报价和税率"}
        rule.onNodeWithContentDescription("标记完成").performClick()
        persisted{it.dayTasks(LocalDate.now()).single().done}
        desk{tab("home")}
        rule.onNodeWithContentDescription("取消完成 核对两份报价和税率").performScrollTo().performClick()
        persisted{!it.tasks.single().done}
        desk{tab("plans")}
        reveal(hasContentDescription("完成 核对两份报价和税率"))
        rule.onNodeWithContentDescription("完成 核对两份报价和税率").performScrollTo().performClick()
        persisted{it.dayTasks(LocalDate.now()).single().done}
        desk{tab("home");open("entry",day=dayNow())}
        type("今天拿到了报价单。\n明天九点再核对一遍。")
        persisted{it.diary.singleOrNull()?.let{d->d.draft&&d.text.startsWith("今天拿到")}==true}
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        text("今天拿到了报价单。\n明天九点再核对一遍。").assertExists()
        text("引用当天").performClick()
        text("完成了核对两份报价和税率").performClick()
        text("插入").performClick()
        persisted{it.diary.single().text.endsWith("完成了核对两份报价和税率")}
        text("写好了").performClick()
        persisted{!it.diary.single().draft}
    }

    @Test fun listeningSpeedPausePlaybackCycle(){
        desk{open("lesson","21")}
        tap("播放整段对话")
        tap("暂停整段")
        desk{assertTrue(audio.paused)}
        tap("继续播放")
        rule.waitUntil(21000){r.books.value?.practice?.firstOrNull()?.heard?.size==3}
        assertEquals(setOf(0,1,2),cold().practice.single().heard)
        assertFalse(snapshot().practice.single().finished)
        rule.onNodeWithContentDescription("单句循环").performScrollTo().performClick()
        desk{assertEquals(Listen.REPEAT,audio.style);assertEquals(2,audio.current?.line)}
        rule.onNodeWithContentDescription("上一句").performClick()
        desk{assertEquals(Listen.REPEAT,audio.style);assertEquals(1,audio.current?.line)}
        tap("停止")
        tap("整段循环")
        desk{assertEquals(Listen.CYCLE,audio.style);assertNotNull(audio.current)}
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.onActivity{assertNull(it.desk.audio.current)}
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        desk{open("speech")}
        tap("0.8×")
        tap("1.5 秒")
        persisted{it.config.playSpeed==.8f&&it.config.pauseMs==1500}
    }

    @Test fun dictationReviewAndRewrite(){
        val l=r.course!!.lesson("21")
        desk{open("lesson",l.id)}
        tap("开始听写")
        type(l.text(0).lowercase().dropLast(1))
        tap("对照答案")
        persisted{0 in it.progress(l).checked}
        text("这句听对了").assertExists()
        tap("听写第 2 句")
        type("Could we move")
        persisted{it.progress(l).answers[1]=="Could we move"}
        desk{back();open("lesson",l.id)}
        text("Could we move").assertExists()
        type("Could we move the meeting an hour?")
        tap("对照答案")
        persisted{it.progress(l).checked==setOf(0,1)}
        text("看看这 1 处").assertExists()
        tap("收藏句子")
        tap("听写第 3 句")
        persisted{it.progress(l).line==2}
        type(l.lines[2])
        tap("对照答案")
        persisted{it.progress(l).checked.size==3}
        tap("精读查词")
        tap("收藏搭配")
        persisted{it.words.size==2}
        tap("换个情境，自己写")
        type("Could we reschedule our Wednesday meeting for Friday?")
        tap("对照一种写法")
        tap("能表达清楚")
        persisted{it.progress(l).let{p->p.finished&&p.mistakes==setOf(1)&&p.checked.size==3}}
        text("本课已练完").assertExists()
        val prev=snapshot().progress(l)
        desk{back();open("lesson",l.id,text="retry",num=1)}
        assertEquals(prev,snapshot().progress(l))
        type("Could we move the meeting back")
        rule.onNodeWithContentDescription("查词典").performClick()
        type("会议")
        rule.waitUntil(9000){rule.onAllNodes(hasContentDescription("朗读 ",substring=true)).fetchSemanticsNodes().isNotEmpty()}
        reveal(hasText("meeting",ignoreCase=true))
        rule.onNodeWithText("meeting",ignoreCase=true).assertExists()
        desk{back()}
        text("Could we move the meeting back").assertExists()
        type(l.text(1))
        tap("对照答案")
        persisted{it.progress(l).mistakes.isEmpty()&&it.progress(l).finished}
        assertEquals(1,snapshot().logs.count{it.kind=="英语"})
        desk{open("definition",id=l.id,text="move",num=1)}
        rule.onNodeWithContentDescription("发音").performClick()
        desk{assertTrue(audio.current?.file?.startsWith("pron/")==true)}
        tap("加入生词本")
        persisted{it.words.size==3&&it.words.any{w->w.text=="move"&&w.context==l.lines[1]}}
        desk{open("review")}
        tap("查看释义和例句")
        tap("记住了")
        persisted{it.words.any{w->w.due==LocalDate.now().plusDays(1).toString()}}
    }
}
