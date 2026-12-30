package cn.rixu.daily

import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt-in emulator QA on an already open, signed game surface. No debug
 * activity, game hooks, file access in the target, or recording during play.
 * The test driver and load stay in the separate debug instrumentation process.
 */
@RunWith(AndroidJUnit4::class)
class SignedInputTest {
    @Test fun gameGestures() {
        val args = InstrumentationRegistry.getArguments()
        if (args.getString("externalGame") != "RixuTestEmulator") return
        val probe = InstrumentationRegistry.getInstrumentation()
        val ctx = probe.targetContext
        check(ctx.packageName == "cn.rixu.daily.testbed")
        check(Build.HARDWARE.startsWith("ranchu") || Build.HARDWARE.startsWith("goldfish"))
        val robot = probe.uiAutomation
        fun checkGame() {
            // Compose exposes the stick as a virtual accessibility child. Its
            // label can be a description, not searchable text on older APIs.
            fun containsStick(node:android.view.accessibility.AccessibilityNodeInfo):Boolean {
                if(node.contentDescription?.toString()=="拖动摇杆走路"||node.text?.toString()=="拖动摇杆走路"){
                    val bounds=android.graphics.Rect()
                    node.getBoundsInScreen(bounds)
                    return bounds.contains(args.getString("stickX")!!.toInt(),args.getString("stickY")!!.toInt())
                }
                for(i in 0 until node.childCount)if(node.getChild(i)?.let(::containsStick)==true)return true
                return false
            }
            repeat(35){
                val root=robot.rootInActiveWindow
                if(root!=null&&root.packageName?.toString()=="cn.rixu.daily"&&containsStick(root))return
                Thread.sleep(90)
            }
            error("Open the town and verify the stick position")
        }
        checkGame()
        val w = args.getString("width")!!.toInt()
        val h = args.getString("height")!!.toInt()
        val stickX = args.getString("stickX")!!.toFloat()
        val stickY = args.getString("stickY")!!.toFloat()
        require(stickX in w*.10f..w*.28f && stickY in h*.65f..h*.88f)
        val radius = stickX*.48f
        val jobs = (args.getString("jobs")?.toInt() ?: 2).coerceIn(0,3)
        val duty = (args.getString("duty")?.toInt() ?: 85).coerceIn(0,100)
        val span = (args.getString("span")?.toLong() ?: 5000L).coerceIn(1500L,9500L)
        val ids = Array(2){k-> MotionEvent.PointerProperties().apply{id=k;toolType=MotionEvent.TOOL_TYPE_FINGER}}
        val coords = Array(2){MotionEvent.PointerCoords().apply{pressure=1f;size=.04f}}
        val lastId = arrayOf(ids[1])
        val lastCoords = arrayOf(coords[1])
        var down = 0L
        fun send(action:Int,count:Int=1,offset:Int=0) {
            val now=SystemClock.uptimeMillis()
            if(action==MotionEvent.ACTION_DOWN)down=now
            val event=MotionEvent.obtain(down,now,action,count,if(offset==0)ids else lastId,
                if(offset==0)coords else lastCoords,0,0,1f,1f,0,0,InputDevice.SOURCE_TOUCHSCREEN,0)
            try { check(robot.injectInputEvent(event,action==MotionEvent.ACTION_UP)) }
            finally { event.recycle() }
        }

        val alive=AtomicBoolean(true)
        val cpu=LongArray(jobs)
        val work=LongArray(jobs)
        val report=StringBuilder()
        val started=System.nanoTime()
        val workers=Array(jobs){ index->
            Thread({
                val start=Debug.threadCpuTimeNanos()
                val x=FloatArray(1024){it*.009f+index}
                var n=0L
                while(alive.get() && System.nanoTime()-started<85_000_000_000L){
                    val t=System.nanoTime()
                    while(alive.get() && System.nanoTime()-t<duty*200_000L){
                        for(k in x.indices)x[k]=(x[k]+.715f)*.84f+x[(k+11) and 1023]*.06f
                        n+=x[n.toInt() and 1023].toInt()+1L
                    }
                    val rest=20_000_000L-(System.nanoTime()-t)
                    if(rest>0)Thread.sleep(rest/1_000_000,(rest%1_000_000).toInt())
                }
                work[index]=n;cpu[index]=Debug.threadCpuTimeNanos()-start
            },"TourCompetitor-$index").apply{start()}
        }
        try {
            Thread.sleep(780)
            for((k,label) in listOf("walk","orbit","leftFirstRightUp","rightFirstRightUp","leftFirstLeftUp","rightFirstLeftUp").withIndex()) {
                checkGame()
                val pair=k>1
                val left=if(k%2==0)0 else 1
                val right=1-left
                val remove=if(k<4)right else left
                val n=if(pair)2 else 1
                var sent=0
                fun point(t:Double) {
                    val phase=t*PI*2
                    coords[left].x=stickX+radius*sin(phase).toFloat()
                    coords[left].y=stickY-radius*cos(phase).toFloat()
                    coords[right].x=w*(.586f+.213f*cos(phase*2).toFloat())
                    coords[right].y=h*(.423f+.038f*sin(phase).toFloat())
                }
                point(0.0)
                coords[left].x=stickX;coords[left].y=stickY
                val begin=System.nanoTime()
                send(MotionEvent.ACTION_DOWN)
                if(pair)send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
                val releaseAt=begin+span*1_000_000L
                var until=begin
                while(true){
                    val time=System.nanoTime()
                    if(time>=releaseAt)break
                    point((time-begin).toDouble()/(releaseAt-begin))
                    send(MotionEvent.ACTION_MOVE,n);sent++
                    until=maxOf(until+13_000_000L,time+1_000_000L)
                    val delay=until-System.nanoTime()
                    if(delay>0)Thread.sleep(delay/1_000_000,(delay%1_000_000).toInt())
                }
                val end=System.nanoTime()
                if(pair){
                    send(MotionEvent.ACTION_POINTER_UP or (remove shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
                    repeat(28){
                        point(1.0+(it+1)*.005)
                        send(MotionEvent.ACTION_MOVE,1,1-remove);Thread.sleep(14)
                    }
                    send(MotionEvent.ACTION_UP,1,1-remove)
                }else send(MotionEvent.ACTION_UP)
                report.append("G $label $begin $end $sent\n")
                check(sent>20)
                Thread.sleep(520)
            }
            checkGame()
        }finally{
            alive.set(false)
            workers.forEach{it.join(3500);check(!it.isAlive)}
        }
        report.append("C $jobs $duty ${System.nanoTime()-started} ${cpu.sum()} ${work.sum()}\n")
        check(jobs==0||duty==0||work.all{it>0L})
        ctx.openFileOutput("gestures.tsv",0).bufferedWriter().use{it.write(report.toString())}
    }
}
