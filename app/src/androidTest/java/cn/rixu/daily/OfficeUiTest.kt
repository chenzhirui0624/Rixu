package cn.rixu.daily

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.activity.ComponentActivity
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
class OfficeUiTest {
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private lateinit var r:Repo
    private lateinit var prior:Book
    private fun desk(op:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.op()}
        rule.waitForIdle()
    }
    private fun tap(value:String){
        val item=rule.onAllNodesWithText(value).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(item.fetchSemanticsNode()))item.performScrollTo()
        item.assertIsDisplayed().performClick()
    }
    private fun hit(value:String)=rule.onNodeWithContentDescription(value).performClick()
    private fun enter(){
        hit("AI 工作助手")
        rule.onNodeWithText("工作助手").assertExists()
        hit("更多")
        rule.waitUntil(6000){rule.onAllNodesWithText("更多工具").fetchSemanticsNodes().isNotEmpty()}
        tap("更多工具")
        rule.waitUntil(6000){rule.onAllNodesWithText("本机执行").fetchSemanticsNodes().isNotEmpty()}
    }
    @Before fun start(){
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        check(rule.activity.packageName.endsWith(".testbed"))
        runBlocking{
            r.commit{Book(tasks=listOf(
                Task(title="完成资料核对",day=dayNow(),done=true),
                Task(title="发送邀请",day=dayNow()),
                Task(title="不应读取日记",day=dayNow(),source="journal-id",done=true)),
                config=Preferences(shownIntro=true))}
        }
        desk{tab("home")}
    }
    @After fun clean(){
        if(this::prior.isInitialized){desk{board.clear();tab("home")};runBlocking{r.commit{prior}}}
    }
    @Test fun plannerToReportAndPersistentCopy(){
        enter()
        tap("用清单写工作报告")
        rule.onNodeWithText("不应读取日记").assertDoesNotExist()
        tap("生成文稿 · 1 项")
        desk{
            val d=(board.current!!.offer as OfficeProposal.Write).output
            assertTrue(d.text.contains("完成资料核对"))
            assertFalse(d.text.contains("发送邀请")||d.text.contains("不应读取日记"))
        }
        tap("存到速记");tap("保存")
        rule.waitUntil(6000){r.books.value!!.notes.size==1}
        assertTrue(runBlocking{r.reloadForTest()}.notes.single().body.contains("完成资料核对"))
        desk{back()}
        rule.onNodeWithText("清单转工作报告").assertExists()
    }
    @Test fun templatePreviewAndNavigation(){
        enter();tap("新建文稿");tap("阶段汇报提纲")
        rule.onNodeWithText("另存为 PPT").assertExists()
        tap("另存为 PPT")
        rule.waitUntil(8000){rule.onAllNodesWithText("另存副本").fetchSemanticsNodes().isNotEmpty()}
        val box=rule.activity.desk.board.result!!
        assertTrue(box.size>1000&&box.name.endsWith(".pptx"))
        hit("返回")
        rule.onNodeWithText("文稿").assertExists()
        assertNull(rule.activity.desk.board.result)
        tap("转成待办")
        rule.onNodeWithText("确认待办").assertExists()
        hit("返回")
        rule.onNodeWithText("文稿").assertExists()
        rule.onNodeWithText("另存为 PPT").assertExists()
    }
    @Test fun proposedTasksRespectDuplicates(){
        enter()
        desk{board.remember("提取",emptyList(),OfficeProposal.Tasks(listOf("发送邀请","预约访谈")))}
        tap("添加 2 项待办");tap("添加")
        rule.waitUntil(7000){r.books.value!!.tasks.size==4}
        val now=runBlocking{r.reloadForTest()}
        assertEquals(1,now.tasks.count{it.title=="发送邀请"})
        assertEquals(1,now.tasks.count{it.title=="预约访谈"&&it.day==dayNow()})
    }
}
