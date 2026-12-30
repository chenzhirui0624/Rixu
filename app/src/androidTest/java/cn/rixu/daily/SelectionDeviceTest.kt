package cn.rixu.daily

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.util.concurrent.atomic.AtomicReference
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SelectionDeviceTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val c=InstrumentationRegistry.getInstrumentation().targetContext
    private fun selected(read:Boolean)=Intent(c,SelectionWork::class.java).apply{
        action=Intent.ACTION_PROCESS_TEXT;type="text/plain"
        putExtra(Intent.EXTRA_PROCESS_TEXT,"  例会    提纲  \n\n\n  明天提交  \n明天提交")
        putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY,read)
    }
    private fun launch(readOnly:Boolean,verify:()->Unit):ActivityResult{
        val result=AtomicReference<ActivityResult?>(null)
        rule.activityRule.scenario.onActivity{activity->
            check(activity.packageName.endsWith(".testbed"))
            activity.activityResultRegistry.register("selection-test",ActivityResultContracts.StartActivityForResult()){result.set(it)}
                .launch(selected(readOnly))
        }
        rule.waitUntil(9000){rule.onAllNodesWithText("处理选中文字").fetchSemanticsNodes().isNotEmpty()}
        rule.waitUntil(10500){
            rule.runOnUiThread{
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .any{it is SelectionWork&&it.hasWindowFocus()}
            }
        }
        rule.waitForIdle()
        verify()
        rule.waitUntil(9000){result.get()!=null}
        return result.get()!!
    }
    @Test fun editableTextReplacesOnlyOnExplicitReturn(){
        val answer=launch(false){
            rule.onNodeWithText("整理空行").performScrollTo().assertIsDisplayed().performClick()
            rule.waitForIdle()
            rule.onNodeWithText("例会 提纲\n\n明天提交\n明天提交").assertExists()
            rule.onNodeWithText("转清单").performScrollTo().assertIsDisplayed().performClick()
            rule.waitForIdle()
            rule.onNodeWithText("□ 例会 提纲\n□ 明天提交").assertExists()
            rule.onNodeWithText("替换选中文字").performClick()
        }
        assertEquals(Activity.RESULT_OK,answer.resultCode)
        assertEquals("□ 例会 提纲\n□ 明天提交",answer.data!!.getStringExtra(Intent.EXTRA_PROCESS_TEXT))
    }
    @Test fun readOnlyCantReturnAReplacement(){
        val answer=launch(true){
            rule.onNodeWithText("替换选中文字").assertDoesNotExist()
            rule.onNodeWithText("复制").assertExists()
            rule.onNodeWithContentDescription("取消").performClick()
        }
        assertEquals(Activity.RESULT_CANCELED,answer.resultCode)
    }
}
