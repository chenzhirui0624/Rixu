package cn.rixu.daily

import android.os.Debug
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import android.util.Log
import java.util.Locale
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import kotlin.math.hypot

@RunWith(AndroidJUnit4::class)
class WorldDeviceTest {
    private fun find(view:View):GardenSurface?{
        if(view is GardenSurface)return view
        if(view is ViewGroup)for(i in 0 until view.childCount)find(view.getChildAt(i))?.let{return it}
        return null
    }
    private fun waitFor(label:String,timeout:Long=10000,cond:()->Boolean){
        val limit=SystemClock.elapsedRealtime()+timeout
        while(!cond()){
            if(SystemClock.elapsedRealtime()>limit)fail(label)
            Thread.sleep(40)
        }
    }
    private fun measure(p:Controls,label:String,ms:Long=2250L){
        val period=SystemClock.elapsedRealtime()
        val start=p.frameCount
        val draw=ArrayList<Long>()
        var prev=start
        while(SystemClock.elapsedRealtime()-period<ms){
            if(p.frameCount!=prev){
                prev=p.frameCount
                draw+=p.lastFrame
            }
            Thread.sleep(6)
        }
        val elapsed=SystemClock.elapsedRealtime()-period
        val frames=p.frameCount-start
        val fps=frames*1000.0/elapsed
        val p50=draw.sorted().getOrNull(draw.size/2)?.div(1000000.0)?:0.0
        Log.i("RixuQA",String.format(Locale.ROOT,"%s: scene=%d mode=%d resolution=%dx%d mesh=%d frames=%d time=%d fps=%.2f medianDrawMs=%.2f PSSkB=%d",
            label,p.pet.scene,p.mode,p.targetWidth,p.targetHeight,p.scenePoints,frames,elapsed,fps,p50,Debug.getPss()))
        assertTrue(label+" has no frames",frames>0)
    }
    @Test fun twelveScenesMotionAndStop(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val r=ctx.repo
        val before=runBlocking{r.snapshot()}
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        try{
            runBlocking{r.commit{it.copy(pet=Pet(),config=it.config.copy(energyMode=0))}}
            scenario.onActivity{it.desk.open("world")}
            var surface:GardenSurface?=null
            waitFor("3D view",16000){
                scenario.onActivity{a->surface=find(a.window.decorView)}
                surface!=null
            }
            val p=surface!!.pad
            for(scene in places.indices){
                val begin=SystemClock.uptimeMillis()
                if(scene>0)runBlocking{r.commit{it.copy(pet=it.pet.visit(scene))}}
                waitFor("ready $scene",14000){p.ready==scene&&p.pet.scene==scene||p.issue!=""}
                assertEquals("",p.issue)
                Log.i("RixuQA","Ready area="+scene+" after "+(SystemClock.uptimeMillis()-begin)+"ms")
                if(InstrumentationRegistry.getArguments().getString("gallery")=="yes"){
                    Thread.sleep(620)
                    val shot=InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                    if(shot!=null){
                        ctx.openFileOutput("area_$scene.png",0).use{shot.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
                        shot.recycle()
                    }
                }
                Log.i("RixuQA","Build area $scene costMs=${p.lastLoad/1000000} bytes=${p.staticBytes} cache=${p.cacheBytes}")
                assertTrue("static cache",p.cacheBytes<=8*1024*1024)
                val pose=p.pose
                p.joystick(.3f,-.85f)
                Thread.sleep(650)
                val d=hypot(p.pose.x-pose.x,p.pose.z-pose.z)
                assertTrue("motion "+scene+" distance "+d,d>.05f)
                measure(p,"moving",if(InstrumentationRegistry.getArguments().getString("fast")!=null)320 else if(scene==0)3200 else 2100)
                p.joystick(0f,0f)
            }
            if(InstrumentationRegistry.getArguments().getString("fast")!=null)return
            Thread.sleep(1880)
            measure(p,"idle")
            for(mode in listOf(1,2)){
                runBlocking{r.commit{it.copy(config=it.config.copy(energyMode=mode))}}
                waitFor("mode $mode"){p.mode==mode}
                p.joystick(0f,.7f)
                Thread.sleep(500);measure(p,"mode_$mode")
                p.joystick(0f,0f)
                if(mode==1)assertTrue(p.targetWidth<=580)
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            Thread.sleep(1200)
            val first=p.frameCount
            Thread.sleep(1600)
            Log.i("RixuQA","background delta="+(p.frameCount-first))
            assertEquals("Background should stop frame loop",first,p.frameCount)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitFor("resume",12000){p.frameCount>=first+4}
            scenario.onActivity{it.desk.back()}
            Thread.sleep(1000)
            val end=p.frameCount
            Thread.sleep(800)
            assertEquals("Leaving animation",end,p.frameCount)
            assertEquals("",p.issue)
        } finally{
            scenario.close()
            runBlocking{r.commit{it.copy(pet=before.pet,config=before.config)}}
        }
    }
}
