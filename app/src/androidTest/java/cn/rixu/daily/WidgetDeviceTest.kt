package cn.rixu.daily

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetDeviceTest{
    private val harness=InstrumentationRegistry.getInstrumentation()
    private val app=harness.targetContext
    private val sample=Book(tasks=listOf(
        Task(title="十点开会",day=dayNow(),minute=600),
        Task(title="准备调研提纲",day=dayNow(),minute=690),
        Task(title="读完会议通知",day=dayNow(),minute=700,done=true)))
    private fun setup(scale:Float):Context{
        val cfg=Configuration(app.resources.configuration)
        cfg.fontScale=scale
        return app.createConfigurationContext(cfg)
    }
    private fun apply(c:Context,b:Book,w:Int,h:Int):View {
        val density=c.resources.displayMetrics.density
        val root=DayWidget.layouts(c,b)(w,h).apply(c,FrameLayout(c))
        val width=(w*density).toInt()
        val height=(h*density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY))
        root.layout(0,0,width,height)
        return root
    }
    @Before fun initialize(){runBlocking{app.repo.snapshot()}}
    @Test fun actionsAndTextFitFromCompactToExpanded(){
        harness.runOnMainSync{
            for(scale in listOf(1f,1.55f))for((w,h) in listOf(145 to 95,180 to 100,240 to 125,292 to 164,288 to 244,320 to 394,430 to 519)){
                val c=setup(scale)
                val density=c.resources.displayMetrics.density
                val view=apply(c,sample,w,h)
                val label="Device ${w}x$h at $scale"
                val add=view.findViewById<View>(R.id.wAdd)
                assertTrue(label+" plus button",add.width>=density*32&&add.right<=view.width)
                val mic=view.findViewById<View>(R.id.wSpeak)
                if(w>=if(scale>1.3f)374 else 294){
                    assertTrue(label+" quick planner",mic.visibility==View.VISIBLE&&mic.width>=density*32&&mic.right<=add.left)
                }else assertEquals(View.GONE,mic.visibility)
                val check=view.findViewById<View>(R.id.wCheck0)
                assertEquals(View.VISIBLE,check.visibility)
                val name=view.findViewById<TextView>(R.id.wName0)
                assertTrue(label+" first line",name.height>density*21&&name.width>density*44)
                assertTrue(label+" content",name.text.isNotBlank())
                val more=view.findViewById<View>(R.id.wQuick)
                val gloss=view.findViewById<View>(R.id.wPhrase)
                if(h>=240)assertEquals(View.VISIBLE,more.visibility)
                if(h<165)assertEquals(View.GONE,more.visibility)
                if(w>=320&&h>=394&&scale==1f)assertEquals(View.VISIBLE,gloss.visibility)
            }
        }
    }
    @Test fun protectsTitlesAndDiaryTasks(){
        harness.runOnMainSync{
            for(hidden in listOf(true,false)){
                val p=Preferences(widgetTitles=!hidden,diaryLock=true)
                val b=sample.copy(config=p,tasks=listOf(sample.tasks.first().copy(source="diary1")))
                val root=apply(app,b,316,338)
                assertFalse(root.findViewById<TextView>(R.id.wName0).text.contains("开会"))
                assertEquals(View.GONE,root.findViewById<View>(R.id.wCheck0).visibility)
                assertEquals("",root.findViewById<TextView>(R.id.wTime0).text.toString())
            }
        }
    }
}
