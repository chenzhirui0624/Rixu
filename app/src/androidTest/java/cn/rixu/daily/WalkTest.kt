package cn.rixu.daily

import android.graphics.Bitmap
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale
import kotlin.math.*

@RunWith(AndroidJUnit4::class)
class WalkTest{
    private val instr=InstrumentationRegistry.getInstrumentation()
    private val ctx=instr.targetContext
    private val args=InstrumentationRegistry.getArguments()
    private fun find(view:View):GardenSurface?{
        if(view is GardenSurface)return view
        if(view is ViewGroup)for(j in 0 until view.childCount)find(view.getChildAt(j))?.let{return it}
        return null
    }
    private fun await(label:String,cond:()->Boolean){
        val end=SystemClock.elapsedRealtime()+18000
        while(!cond()){if(SystemClock.elapsedRealtime()>end)fail(label);Thread.sleep(18)}
    }
    private fun shoot(tag:String){
        val img=instr.uiAutomation.takeScreenshot()?:return
        ctx.openFileOutput("tour_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)};img.recycle()
    }
    private fun detailedPet(area:Int):Pet{
        val base=Pet().copy(unlocked=furnishings.keys+decorItems+outfits,active=furnishings.keys,coat="麦穗草帽",
            town=Town(story=30,xp=2019,bond=List(6){65},home=3,stamps=places.indices.toSet(),buddy=if(area==6)1 else 0,
                neck="水手领巾",decor=listOf("晶簇盆景","风帆模型","花田风车"),landmark=1))
        val moment=now()-600000L
        return base.visit(area).copy(plots=seeds.map{Crop(it.name,moment,moment)})
    }
    private lateinit var gameWindow:MainActivity
    private lateinit var gameView:GardenSurface
    private fun testWorld(block:(p:Controls)->Unit){
        check(ctx.packageName.endsWith(".testbed"))
        val r=ctx.repo
        val prior=runBlocking{r.snapshot()}
        val scenario=ActivityScenario.launch(MainActivity::class.java)
        try{
            val mode=args.getString("quality")?.toIntOrNull()?:0
            runBlocking{r.commit{it.copy(pet=detailedPet(0),config=it.config.copy(energyMode=mode,shownIntro=true,reducedFX=args.getString("reduced")=="yes",showQuest=false))}}
            scenario.onActivity{gameWindow=it;it.desk.open("world")}
            var view:GardenSurface?=null
            await("surface"){scenario.onActivity{view=find(it.window.decorView)};view!=null}
            gameView=view!!
            instr.runOnMainSync{gameView.testClock(args.getString("ticker")!="main")}
            val p=view!!.pad
            p.palette=args.getString("palette")!="off"
            p.blockSize=args.getString("blocks")?.toIntOrNull()?:2
            await("ready"){p.ready==0||p.issue!=""}
            assertEquals("",p.issue)
            block(p)
            assertEquals(0,p.glFaults)
            assertEquals("",p.issue)
        }finally{
            scenario.close()
            runBlocking{r.commit{it.copy(pet=prior.pet,config=prior.config)}}
        }
    }
    private fun visit(p:Controls,index:Int):Long{
        val start=SystemClock.elapsedRealtime()
        if(index!=p.pet.scene)runBlocking{ctx.repo.commit{it.copy(pet=detailedPet(index))}}
        await("load $index"){p.ready==index&&p.pet.scene==index||p.issue!=""}
        assertEquals("",p.issue)
        val flush=SystemClock.elapsedRealtime()-start
        assertTrue(p.cacheBytes<9*1024*1024)
        return flush
    }
    /** Synthetic multi-pointer MotionEvents enter the same Android window as a finger.
     * Verify both orders and both lift orders. Direct joystick events alone cannot
     * catch Compose/View interception and touch-pointer reassignment bugs. */
    @Test fun twoFingerTravel(){
        if(args.getString("touch")!="yes")return
        testWorld{p->
            val win=gameWindow
            val xy=IntArray(2)
            var w=0;var h=0;var dp=0f
            instr.runOnMainSync{
                gameView.getLocationInWindow(xy)
                w=gameView.width;h=gameView.height;dp=gameView.resources.displayMetrics.density
            }
            val stickX=71f*dp;val stickY=h-134f*dp
            val ids=Array(2){i->MotionEvent.PointerProperties().apply{id=i;toolType=MotionEvent.TOOL_TYPE_FINGER}}
            val points=Array(2){MotionEvent.PointerCoords().apply{pressure=1f;size=.04f}}
            var start=0L
            fun point(index:Int,x:Float,y:Float){points[index].x=xy[0]+x;points[index].y=xy[1]+y}
            fun send(action:Int,n:Int=1,offset:Int=0){
                val now=SystemClock.uptimeMillis()
                if(action==MotionEvent.ACTION_DOWN)start=now
                val e=MotionEvent.obtain(start,now,action,n,if(offset==0)ids else arrayOf(ids[1]),
                    if(offset==0)points else arrayOf(points[1]),0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                try{instr.runOnMainSync{win.dispatchTouchEvent(e)}}finally{e.recycle()}
            }
            fun secondDown()=send(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
            fun lift(index:Int)=send(MotionEvent.ACTION_POINTER_UP or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),2)
            Log.i("RixuQA","touch window $w×$h offset=${xy.toList()} stick=$stickX,$stickY")
            val faults=mutableListOf<String>()
            for(k in 0..3){
                visit(p,if(k%2==0)7 else 11)
                p.push("reset")
                Thread.sleep(475)
                await("input ready"){!p.paused&&abs(p.camera)<.002f}
                val area=requireNotNull(p.thumb.window)
                val icon=requireNotNull(p.thumb.target)
                assertEquals(stickX,icon.left+icon.w*.5f-area.left,2f)
                assertEquals(stickY,icon.top+icon.h*.5f-area.top,2f)
                assertEquals(w,area.w);assertEquals(h,area.h)
                val firstStick=k%2==0
                val index=if(firstStick)0 else 1
                val drag=1-index
                val release=if(k<2)1 else 0
                val label="$k stick=$index lift=$release"
                // A host-side input interval can span many renders. Keep the
                // per-render displacement independent from the test driver's timing.
                p.debugStepMax=0f
                var previous=p.pose
                var route=0f;var held=0;var maxStep=0f
                point(index,stickX,stickY);point(drag,w*.797f,h*.45f)
                send(MotionEvent.ACTION_DOWN)
                repeat(9){i->
                    if(firstStick)point(index,stickX,stickY-dp*4f*i)
                    else point(drag,w*(.797f-.01f*i),h*.45f)
                    send(MotionEvent.ACTION_MOVE)
                    Thread.sleep(16)
                }
                previous=p.pose
                val origin=p.camera
                secondDown()
                repeat(83){i->
                    val f=(i+1)/83f
                    point(index,stickX+dp*11f*sin(f*PI*1.32f),stickY-32f*dp)
                    point(drag,w*((if(firstStick).797f else .717f)-.387f*f),h*(.45f+.034f*sin(f*TAU)))
                    send(MotionEvent.ACTION_MOVE,2)
                    Thread.sleep(14)
                    val q=p.pose
                    if(p.stick!=0L)held++
                    route+=hypot(q.x-previous.x,q.z-previous.z)
                    maxStep=max(maxStep,hypot(q.x-previous.x,q.z-previous.z))
                    previous=q
                }
                Thread.sleep(100)
                val pan=turnGap(origin,p.camera)
                val direct=p.thumb.shift!=ThumbControl.REST
                if(p.software&&direct!=p.drawStickInScene())faults+="wrong drag path"
                Log.i("RixuQA","stick path direct=$direct supported=${p.thumb.supported} target=${icon.w}x${icon.h}")
                lift(release)
                val left=1-release
                val after=p.camera
                repeat(16){i->
                    if(left==index)point(index,stickX+.7f*i*dp,stickY-27f*dp)
                    else point(drag,w*((if(firstStick).41f else .33f)+.006f*i),h*.45f)
                    send(MotionEvent.ACTION_MOVE,1,left);Thread.sleep(14)
                }
                Thread.sleep(120)
                val kept=if(left==index)p.stick!=0L else p.stick==0L&&abs(turnGap(after,p.camera))>.16f
                send(MotionEvent.ACTION_UP,1,left)
                Thread.sleep(250)
                val stopped=p.stick==0L&&p.thumb.shift==ThumbControl.REST
                val state="$label input=$held meters=$route turn=$pan sampleSpan=$maxStep frameStep=${p.debugStepMax} kept=$kept stop=$stopped"
                Log.i("RixuQA","fingers $state")
                if(held<72||route<1f||pan !in 1.29f..1.89f||!kept||!stopped||p.debugStepMax !in .0001f.. .26f)faults+=state
                if(p.paused)break
            }
            if(!p.paused){
                p.push("reset")
                Thread.sleep(510)
                point(0,.37f*w,.489f*h);point(1,.631f*w,.489f*h)
                send(MotionEvent.ACTION_DOWN);secondDown()
                repeat(36){n->
                    point(0,(.37f-.003f*n)*w,.489f*h);point(1,(.631f+.003f*n)*w,.489f*h)
                    send(MotionEvent.ACTION_MOVE,2);Thread.sleep(14)
                }
                lift(0);send(MotionEvent.ACTION_UP,1,1);Thread.sleep(310)
                Log.i("RixuQA","pinch zoom=${p.cameraZoom} heading=${p.camera}")
                if(p.cameraZoom !in .51f.. .651f||abs(p.camera)>.072f)faults+="pinch"
                point(0,stickX,stickY)
                send(MotionEvent.ACTION_DOWN)
                point(0,stickX-25f*dp,stickY+8f*dp)
                send(MotionEvent.ACTION_MOVE)
                Thread.sleep(133)
                assertTrue(p.stick!=0L)
                send(MotionEvent.ACTION_CANCEL)
                Thread.sleep(155)
                assertEquals(0L,p.stick)
                assertEquals(ThumbControl.REST,p.thumb.shift)
                assertEquals(0,p.glFaults)
                Log.i("RixuQA","gesture cancelled, stick centred")
            }else faults+="unexpected action"
            assertTrue(faults.joinToString(),faults.isEmpty())
        }
    }

    @Test fun compareVisibleTerrain(){
        if(args.getString("compare")!="yes")return
        testWorld{p->
            Log.i("RixuQA","Palette available=${p.paletteSupported}, enabled=${p.palette}")
            var compared=0;var errors=0;var total=0L;var removed=0L
            val shots=Array(2){java.nio.ByteBuffer.allocateDirect(if(p.modest)6*1024*1024 else 12*1024*1024).order(java.nio.ByteOrder.nativeOrder())}
            val focus=args.getString("frames")?.split(",")?.map{it.toInt()}?:places.indices.toList()
            val samples=(args.getString("rounds")?.toIntOrNull()?:1).coerceIn(1,16)
            for(i in focus){
                visit(p,i)
                val a=places[i]
                p.push("point",a.spawnX,if(i==2||i==7)1.1f else a.spawnZ-2.5f)
                Thread.sleep(1070)
                p.push("halt");Thread.sleep(220)
                var clips=0;var triangles=0
                for(view in 0 until 6*samples){
                    val k=view%6
                    p.push("reset")
                    val heading=k*TAU/6f
                    p.push("look",-heading/4.2f,if(k%2==0)-.16f else .135f)
                    p.push("zoom",if(k==1||k==4)1.38f else if(k==0||k==3).51f else 1f)
                    val first=p.frameCount
                    await("turn"){p.frameCount>first+5&&abs(p.camera-heading)<.008f}
                    Thread.sleep(136)
                    var bytes=0;var width=1
                    val info=Array(2){""}
                    p.inspectFrame={pass,w,h->
                        width=w
                        info[pass]="$w/${p.targetWidth}/${p.low}/${p.lean}/${p.minimal}"
                        bytes=w*h*4
                        shots[pass].clear()
                        android.opengl.GLES30.glReadPixels(0,0,w,h,android.opengl.GLES30.GL_RGBA,
                            android.opengl.GLES30.GL_UNSIGNED_BYTE,shots[pass])
                    }
                    await("pixels $i / $k"){p.inspectFrame==null||p.issue!=""}
                    assertEquals("",p.issue);assertTrue(bytes>0)
                    shots[0].rewind();shots[1].rewind()
                    shots[0].limit(bytes);shots[1].limit(bytes)
                    val full=shots[0].asIntBuffer();val reduced=shots[1].asIntBuffer()
                    if(full!=reduced){
                        var changed=0
                        var x0=width;var y0=bytes;var x1=0;var y1=0;var delta=0
                        for(n in 0 until bytes/4)if(full[n]!=reduced[n]){
                            val x=n%width;val y=n/width
                            x0=min(x0,x);x1=max(x1,x);y0=min(y0,y);y1=max(y1,y);changed++
                            for(j in 0..3){
                                val u=full[n] ushr (8*j) and 255
                                val v=reduced[n] ushr (8*j) and 255
                                delta=max(delta,abs(u-v))
                            }
                        }
                        errors+=changed
                        Log.i("RixuQA","different $i @ $k = $changed / ${bytes/4} box=$x0,$y0-$x1,$y1 delta=$delta ${info.toList()}")
                    }
                    clips+=p.culled;triangles+=p.scenePoints;compared++
                }
                Log.i("RixuQA","visible area $i, skipped $clips / $triangles, errors=$errors")
                removed+=clips;total+=triangles
            }
            Log.i("RixuQA","pixelPair $compared, $removed / $total, errors=$errors")
            assertEquals(6*focus.size*samples,compared)
            if(p.blockSize>0&&focus.size==places.size)assertTrue(removed>0L)
            assertEquals(0,errors)
        }
    }

    /** Read back the real device image with the same shader, camera and
     * accessory slots as normal play. A default invocation does no file IO. */
    @Test fun inspectCat(){
        if(args.getString("portraits")!="yes")return
        testWorld{p->
            visit(p,7)
            fun dress(hat:String,neck:String){
                runBlocking{ctx.repo.commit{b->b.copy(pet=b.pet.copy(coat=hat,town=b.pet.town.copy(buddy=-1,neck=neck)))}}
                await("dress $hat $neck"){p.pet.coat==hat&&p.pet.town.neck==neck}
            }
            fun view(a:Float,lift:Float=-.14f){
                p.push("reset");p.push("look",-a/4.2f,lift);p.push("zoom",.51f)
                await("view $a"){abs(turnGap(p.camera,a))<.008f&&p.cameraZoom<.514f}
                Thread.sleep(130)
            }
            var n=0
            fun photo(tag:String){
                val pose=p.pose
                Log.i("RixuQA","turntable $n $tag camera=${p.camera} yaw=${pose.yaw}")
                assertEquals("",p.issue)
                assertTrue(walkable(pose.area,pose.x,pose.z))
                shoot("kitten_${n.toString().padStart(2,'0')}_$tag")
                n++
            }
            dress("","");view(0f);Thread.sleep(345)
            Log.i("RixuQA","turntable ready")
            for(j in listOf(0,1,2,3,4,5,6,7)){
                view(j*PI/4f);photo("look")
            }
            view(-1.3f)
            p.push("nap",4.1f)
            Thread.sleep(960)
            photo("sleep");view(.31f);photo("sleep")
            view(2.11f,-.027f);photo("sleep")
            p.push("still",.55f);view(0f);Thread.sleep(430)
            p.push("food",2.7f);Thread.sleep(667);photo("eat")
            p.push("still",.6f);view(.45f);Thread.sleep(600)
            for(i in hats.indices){
                dress(hats[i],scarves[i])
                view(.49f);photo("hat");view(-1.31f);photo("side")
                view(.0f);p.push("love",1.65f);Thread.sleep(523);photo("hug")
                p.push("still",.55f);Thread.sleep(340)
            }
            assertEquals(30,n)
        }
    }
    /** A deterministic route for reviewing the joint animation in a real SurfaceView recording. */
    @Test fun inspectAnimation(){
        if(args.getString("kinematics")!="yes")return
        testWorld{p->
            visit(p,7)
            val id=args.getString("friend")?.toIntOrNull()?:0
            runBlocking{ctx.repo.commit{b->b.copy(pet=b.pet.copy(coat="",town=b.pet.town.copy(buddy=id,neck="")))}}
            p.push("reset")
            p.push("look",-PI/8.4f,-.141f)
            p.push("zoom",.51f)
            await("profile"){abs(p.camera-PI/2)<.01f}
            fun checkPose(label:String){
                val pose=p.pose
                assertTrue("off land $label",walkable(pose.area,pose.x,pose.z))
                Log.i("RixuQA","motionClip $label $pose")
            }
            Thread.sleep(350)
            checkPose("ready")
            Thread.sleep(1000)
            p.joystick(.51f,0f);Thread.sleep(1650)
            p.joystick(.98f,0f);Thread.sleep(2040)
            p.joystick(0f,0f);Thread.sleep(860)
            checkPose("pier")
            p.joystick(-.88f,0f);Thread.sleep(3100)
            p.joystick(0f,0f);Thread.sleep(800)
            checkPose("return")
            for(tag in listOf("jump","food","love","nap","nod")){
                p.push(tag,if(tag=="nap")2.8f else 1.52f)
                Thread.sleep(if(tag=="nap")3280L else 1880L)
                checkPose(tag)
            }
            p.push("reset");p.push("look",0f,-.103f);p.push("zoom",.6f)
            p.push("point",0f,2.31f);Thread.sleep(1930)
            val site=sites[7].first{it.key=="local1"}
            p.push("walk",site.x,site.z)
            await("dialogue"){p.conversation==1}
            checkPose("talk")
            if(args.getString("reactions")=="yes"){
                for(kind in Reply.entries){
                    assertEquals(1,p.conversation)
                    if(kind!=Reply.HELLO)p.respond(1,kind)
                    Log.i("RixuQA","dialogue $kind")
                    Thread.sleep(1850)
                }
            }else Thread.sleep(3100)
            instr.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            await("dismiss"){!p.paused}
            Thread.sleep(650)
            p.push("point",-4.3f,4.13f)
            Thread.sleep(2300)
            p.push("point",4.68f,4.53f)
            Thread.sleep(2950)
            checkPose("across")
        }
    }
    /** Side-by-side stress run. Work is bounded to the test process, stops at the
     * end of the scenario, and never blocks an application or GL thread on purpose. */
    @Test fun pressureTour(){
        if(args.getString("stress")!="yes")return
        val jobs=(args.getString("jobs")?.toInt()?:2).coerceIn(0,3)
        val duty=(args.getString("duty")?.toInt()?:85).coerceIn(0,100)
        val seconds=(args.getString("span")?.toInt()?:3000).coerceIn(420,12000)
        val sequence=args.getString("sequence")?.split(',')?.map{it.toInt()}?:
            listOf(7,6,4,11,9,10,3,8,5,2,1,0,7,6,7,4,7,10)
        check(sequence.isNotEmpty()&&sequence.size<=90&&sequence.all{it in places.indices})
        testWorld{p->
            val traffic=java.util.concurrent.atomic.AtomicBoolean(true)
            val uiDelay=(args.getString("uiDelay")?.toLongOrNull()?:0L).coerceIn(0L,52L)
            // Synthetic UI backlog, separate from the steady CPU workload.
            // Always leave a gap for input and never block a window for long.
            val ui=android.os.Handler(android.os.Looper.getMainLooper())
            val layout=object:Runnable{
                override fun run(){
                    if(!traffic.get())return
                    SystemClock.sleep(uiDelay)
                    if(traffic.get())ui.postDelayed(this,13L)
                }
            }
            if(uiDelay>0L)ui.post(layout)
            val ops=LongArray(jobs)
            val cpuNanos=LongArray(jobs)
            val workers=Array(jobs){ index->
                Thread({
                    val start=Debug.threadCpuTimeNanos()
                    val scratch=FloatArray(1024){it*.0117f+index}
                    var counter=0L
                    while(traffic.get()){
                        val cycle=SystemClock.elapsedRealtimeNanos()
                        val stop=cycle+duty*200000L
                        while(traffic.get()&&SystemClock.elapsedRealtimeNanos()<stop){
                            for(i in scratch.indices){
                                val v=scratch[i]+.748f
                                scratch[i]=v*.846f+scratch[(i+13) and 1023]*.041f
                            }
                            counter+=scratch[(counter.toInt() ushr 3) and 1023].toRawBits().toLong() and 255L
                        }
                        val left=cycle+20000000-SystemClock.elapsedRealtimeNanos()
                        if(left>0)java.util.concurrent.locks.LockSupport.parkNanos(left)
                    }
                    cpuNanos[index]=Debug.threadCpuTimeNanos()-start
                    ops[index]=counter
                },"Town-qa-load-$index").also{it.start()}
            }
            val frames=StringBuilder(480000)
            val startLoad=System.nanoTime()
            try{
                p.joystick(.26f,-.94f);p.active()
                Thread.sleep(1900)
                val time=LongArray(1024);val cost=LongArray(1024)
                for((i,index) in sequence.withIndex()){
                    p.joystick(.38f,-.88f);p.active()
                    p.traceCount=0;p.traced=true
                    val first=System.nanoTime()
                    val load=visit(p,index)
                    val ready=System.nanoTime()
                    val until=ready+seconds*1000000L
                    var last=ready
                    var samples=0;var distance=0f;var cause=0f
                    var skipped=0L;var drawGroups=0L
                    var prev=p.pose
                    while(true){
                        val now=System.nanoTime()
                        if(now>=until)break
                        val progress=(now-ready)*1e-6f
                        val f=progress*.00167f
                        val turn=if(progress<seconds*.54f)1f else -.74f
                        val input=(now-last)*.00000000051f*turn
                        p.push("look",input,.0014f*cos(2.6f*f))
                        p.joystick(.94f*cos(f),.94f*sin(f))
                        val pose=p.pose
                        check(pose.area==index&&walkable(index,pose.x,pose.z)){"off path $index $pose"}
                        distance+=hypot(pose.x-prev.x,pose.z-prev.z)
                        prev=pose;last=now;cause+=input;samples++
                        skipped+=p.culled;drawGroups+=p.groups
                        Thread.sleep(8)
                    }
                    p.traced=false
                    val n=p.traceCount
                    check(n in 4..1023){"frame count $n at $index"}
                    p.timings.copyInto(time,0,0,n);p.intervals.copyInto(cost,0,0,n)
                    val stop=System.nanoTime()
                    frames.append("S $i $index $first $ready $stop $n ${p.targetWidth} ${p.smooth} ${p.terrainHit} $distance $cause $samples ${p.cacheBytes} ${p.lastLoad}\n")
                    for(j in 0 until n)frames.append("F $i ${time[j]} ${cost[j]}\n")
                    Log.i("RixuQA","busy $i scene=$index ready=$load frames=$n width=${p.targetWidth} samples=$samples errors=${p.glFaults} skipped=${skipped/max(1,samples)}/${p.scenePoints} groups=${drawGroups.toFloat()/max(1,samples)}")
                }
            }finally{
                traffic.set(false);ui.removeCallbacks(layout)
                workers.forEach{it.join(3500);check(!it.isAlive)}
                p.traced=false;p.joystick(0f,0f)
            }
            val elapsed=System.nanoTime()-startLoad
            frames.append("C $jobs $duty $elapsed ${cpuNanos.sum()} ${ops.sum()}\n")
            Thread.sleep(890)
            ctx.openFileOutput("pressure.tsv",0).bufferedWriter().use{it.write(frames.toString())}
            check(jobs==0||duty==0||ops.all{it>0L})
        }
    }

    @Test fun busyWalkAndPan(){
        testWorld{p->
            val startAt=args.getString("runMs")?.toIntOrNull()?:1650
            val areas=args.getString("sequence")?.split(",")?.map{it.toInt()}?:listOf(0,1,2,3,4,5,6,7,8,9,10,11,7,6,7,0)
            for(index in areas){
                val load=visit(p,index)
                p.push("reset");p.active()
                if(args.getString("gallery")=="yes"){Thread.sleep(570);shoot("max$index")}
                p.joystick(.37f,-.73f)
                Thread.sleep(if(startAt>2500)1700 else 360)
                p.traceCount=0;p.traced=true
                val begin=SystemClock.elapsedRealtime()
                var last=begin;var distance=0f;var cur=p.pose
                while(true){
                    val stamp=SystemClock.elapsedRealtime()
                    val f=(stamp-begin)/startAt.toFloat()
                    if(f>=1f)break
                    p.push("look",.001496f*(stamp-last)*1000f/startAt,.0023f*cos(TAU*f))
                    p.joystick(cos(f*TAU*1.21f)*.91f,sin(f*TAU*1.21f)*.91f)
                    val a=p.pose
                    assertTrue("$index $a",walkable(index,a.x,a.z))
                    distance+=hypot(cur.x-a.x,cur.z-a.z);cur=a
                    last=stamp
                    Thread.sleep(16)
                }
                p.traced=false;p.joystick(0f,0f)
                val count=p.traceCount
                assertTrue("No frames at $index",count>3)
                val dt=(1 until count).map{(p.timings[it]-p.timings[it-1])/1e6}.sorted()
                val render=p.intervals.take(count).sorted()
                val fps=(count-1)*1e9/(p.timings[count-1]-p.timings[0])
                val p95=dt[((dt.size-1)*.95).roundToInt()]
                val p99=dt[((dt.size-1)*.99).roundToInt()]
                Log.i("RixuQA",String.format(Locale.ROOT,
                    "pan area=%d mode=%d width=%d frames=%d fps=%.2f p50=%.2f p95=%.2f p99=%.2f maxMs=%.2f slow100=%d render95=%.2f load=%d mesh=%d cache=%d hit=%b meters=%.1f pss=%d smoothing=%b firstNs=%d lastNs=%d" ,
                    index,p.mode,p.targetWidth,count,fps,dt[dt.size/2],p95,p99,dt.last(),dt.count{it>100.0},
                    render[(count*.95).toInt()]/1e6,load,p.scenePoints,p.cacheBytes,p.terrainHit,distance,Debug.getPss(),p.smooth,p.timings[0],p.timings[count-1]))
            }
        }
    }
    /** Unlike pressureTour the destination must be reached through the normal
     * walk, arrival, persistence and landing path. Test every directed gate. */
    @Test fun followGateRoutes(){
        if(args.getString("gates")!="yes")return
        testWorld{p->
            val interrupted=sites[0].first{it.target==3}
            val prior=p.pet.visited
            p.push("walk",interrupted.x,interrupted.z)
            await("leave spawn"){p.inMotion}
            Thread.sleep(142)
            p.joystick(-.48f,0f)
            Thread.sleep(186)
            p.joystick(0f,0f)
            await("released"){!p.inMotion}
            assertEquals(0,p.pet.scene)
            assertEquals(prior,p.pet.visited)
            var n=0
            for(area in sites.indices){
                for(gate in sites[area].filter{it.target>=0}){
                    visit(p,area)
                    await("gate visible"){p.ready==area&&!p.paused&&p.pose.area==area}
                    val steps=p.frameCount
                    val begin=SystemClock.uptimeMillis()
                    var committed=0L
                    var samples=0
                    val dest=gate.target
                    p.push("walk",gate.x,gate.z)
                    while(p.ready!=dest||p.pose.area!=dest||p.pet.scene!=dest){
                        if(p.pet.scene==dest&&committed==0L)committed=SystemClock.uptimeMillis()
                        val pos=p.pose
                        check(pos.area==area||pos.area==dest)
                        assertTrue("off path $area -> $dest $pos",walkable(pos.area,pos.x,pos.z))
                        if(++samples%4==0)p.push("look",.003f,0f)
                        if(SystemClock.uptimeMillis()-begin>14500L)fail("gate $area -> $dest stalled at $pos")
                        Thread.sleep(11)
                    }
                    val end=SystemClock.uptimeMillis()
                    await("after $dest"){p.frameCount>steps+3&&!p.paused}
                    val landed=p.pose
                    assertTrue(walkable(dest,landed.x,landed.z))
                    assertTrue(dest in p.pet.visited)
                    assertEquals(0,p.glFaults)
                    n++
                    Log.i("RixuQA","gate $n $area->$dest samples=$samples walkMs=${end-begin} afterMs=${if(committed==0L)0 else end-committed} loadUs=${p.lastLoad/1000}")
                }
            }
            assertEquals(sites.sumOf{area->area.count{it.target>=0}},n)
            Log.i("RixuQA","gates=$n cancel=ok faults=${p.glFaults}")
        }
    }
    @Test fun replayLightingAndHops(){
        if(args.getString("hops")==null)return
        val rounds=(args.getString("hops")!!.toInt()).coerceIn(12,180)
        testWorld{p->
            val r=ctx.repo
            val change=ArrayList<Long>()
            val touch=listOf(7,11,0,10,9,4,1,6,5,2,3,8,7,6,7,8)
            val memory=mutableListOf<Long>()
            for(index in 0 until rounds){
                val area=touch[index%touch.size]
                val light=when(index/touch.size%3){0->2;1->3;else->1}
                if(index%touch.size==0)runBlocking{r.commit{it.copy(config=it.config.copy(lightMode=light))}}
                val ms=visit(p,area)
                change+=ms
                val mark=p.frameCount
                await("draw $index $area"){p.frameCount>mark+3&&p.lightMode==light&&p.ready==area}
                if(index%8==0)memory+=Debug.getPss()
                assertTrue(walkable(area,p.pose.x,p.pose.z))
                assertEquals(0,p.glFaults)
                if(args.getString("gallery")=="yes"&&index<32&&index%16<12){
                    Thread.sleep(252)
                    shoot("light${light}_$area")
                }
            }
            val t=change.sorted()
            Log.i("RixuQA","switches $rounds p50=${t[t.size/2]} p95=${t[(t.size*.95).toInt()]} max=${t.last()} ms, PSS sampled every eight hops (kB): $memory, faults=${p.glFaults}")
        }
    }
    /** Optional camera QA. Walk up to one solid or narrow edge per scene,
     * then frame it from low, overhead, normal and close viewpoints. */
    private fun orbitFixtures(){
        val keys=listOf("apple","bed","fish","plot3","cauldron","cache","wires","seaFish","local2","crystal","kitchen","fire")
        testWorld { p->
            val selected=args.getString("areas")?.split(",")?.map{it.toInt()}?:places.indices.toList()
            for(index in selected){
                visit(p,index)
                val site=sites[index].first{it.key==keys[index]}
                val end=site.routeFrom(index,p.pose.x,p.pose.z).last()
                p.push("point",site.x,site.standZ)
                await("reach $index"){hypot(p.pose.x-end.x,p.pose.z-end.z)<.024f}
                Thread.sleep(425)
                val offset=atan2(site.x-p.pose.x,site.z-p.pose.z)
                val sheet=Bitmap.createBitmap(6*272,488,Bitmap.Config.ARGB_8888)
                val canvas=android.graphics.Canvas(sheet)
                val brush=android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                repeat(6){viewpoint->
                    p.push("reset")
                    val pitchDelta=when(viewpoint){0,1,3->-.3f;4->.25f;else->0f}
                    val heading=offset+when(viewpoint){1->PI/2;2->PI;3->-PI/2;4->PI;5->.18f;else->0f}
                    p.push("look",-heading/4.2f,pitchDelta)
                    p.push("zoom",when(viewpoint){0,5->.51f;4->1.48f;else->1f})
                    val start=p.frameCount
                    await("view $viewpoint"){p.frameCount>=start+8&&abs(p.camera-heading)<.004f}
                    assertTrue(walkable(index,p.pose.x,p.pose.z))
                    val image=checkNotNull(instr.uiAutomation.takeScreenshot())
                    val top=max(0,(image.height-image.width*488/272)/2)
                    canvas.drawBitmap(image,android.graphics.Rect(0,top,image.width,image.height-top),
                        android.graphics.Rect(viewpoint*272,0,(viewpoint+1)*272,488),brush)
                    if(args.getString("full")=="yes")ctx.openFileOutput("angle_${index}_$viewpoint.png",0).use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
                    image.recycle()
                }
                ctx.openFileOutput("orbit_$index.png",0).use{sheet.compress(Bitmap.CompressFormat.PNG,100,it)}
                sheet.recycle()
                Log.i("RixuQA","orbit area=$index target=${site.key} views=6 errors=${p.glFaults}")
            }
        }
    }
    /** Force every internal resolution tier in the same live Surface and inspect
     * the composited screen, including both sides of the world view. */
    private fun checkBorders(){
        testWorld{p->
            val sizes=intArrayOf(860,671,516,396,320,860)
            for(index in places.indices){
                visit(p,index)
                var darkest=0;var sample=0
                val widths=mutableListOf<Int>()
                for(limit in sizes){
                    p.active()
                    val start=p.frameCount
                    await("scale $index / $limit"){
                        p.testWidth=limit
                        p.frameCount>=start+5&&p.ready==index&&min(p.targetWidth,p.targetHeight)<=limit+1
                    }
                    widths+=min(p.targetWidth,p.targetHeight)
                    val img=checkNotNull(instr.uiAutomation.takeScreenshot())
                    val band=img.height*18/100
                    val strip=IntArray(img.width)
                    var black=0;sample=0
                    for(y in band until img.height-band step 7){
                        img.getPixels(strip,0,img.width,0,y,img.width,1)
                        for(x in img.width/30 until img.width-img.width/30 step 7){
                            if(strip[x] and 0x00ffffff==0)black++
                            sample++
                        }
                    }
                    img.recycle()
                    darkest=max(darkest,black)
                    assertTrue("black frame edges $index $limit count=$black / $sample",black*100<sample)
                }
                assertTrue("unchanged $widths",widths.toSet().size>=2)
                assertEquals(widths.first(),widths.last())
                Log.i("RixuQA","border area=$index views=${sizes.size} widths=${widths.joinToString(",")} worst=$darkest pixels=$sample errors=${p.glFaults}")
            }
        }
    }
    private fun counters(){
        testWorld{p->
            for((area,key,rear) in listOf(Triple(3,"shop",.25f),Triple(6,"market",-4f),Triple(6,"boutique",-.25f))){
                visit(p,area)
                val site=sites[area].first{it.key==key}
                p.push("reset")
                p.push("point",site.x,rear)
                await("behind $key"){hypot(p.pose.x-site.x,p.pose.z-rear)<.035f}
                Thread.sleep(625)
                shoot("rear_$key")
                p.push("walk",site.x,site.z)
                await("open $key"){p.paused}
                assertTrue("$key from ${p.pose}",site.arrived(p.pose.x,p.pose.z))
                Thread.sleep(533)
                shoot("open_$key")
                instr.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                await("return $key"){!p.paused}
                Thread.sleep(433)
                shoot("front_$key")
                p.push("look",-PI/4.2f,0f)
                Thread.sleep(681);shoot("spin_$key")
                assertEquals(0,p.glFaults)
                Log.i("RixuQA","counter $key front=${p.pose.z} back=$rear live=true faults=${p.glFaults}")
            }
        }
    }
    @Test fun approachEveryFixture(){
        if(args.getString("counters")=="yes"){counters();return}
        if(args.getString("borders")=="yes"){checkBorders();return}
        if(args.getString("orbit")=="yes"){orbitFixtures();return}
        if(args.getString("walkAll")!="yes")return
        testWorld{p->
            var count=0
            for(index in places.indices){
                visit(p,index)
                for((k,site) in sites[index].withIndex()){
                    val path=site.routeFrom(index,p.pose.x,p.pose.z)
                    val end=path.lastOrNull()?:continue
                    p.push("point",site.x,site.standZ)
                    val start=SystemClock.elapsedRealtime()
                    while(hypot(p.pose.x-end.x,p.pose.z-end.z)>.086f){
                        val a=p.pose
                        assertTrue("off path $index $a",walkable(index,a.x,a.z))
                        if(SystemClock.elapsedRealtime()-start>14800)fail("$index ${site.key} stuck $a going to $end")
                        Thread.sleep(41)
                    }
                    assertTrue("$index $site",site.distance(p.pose.x,p.pose.z)<site.reach+.056f)
                    if(args.getString("gallery")=="yes"&&site.key in listOf("apple","bed","seaFish","iceFish","stamp6","sail","local0","local1","local2","plot3","wires","fire","shop")){
                        p.push("reset");Thread.sleep(268);shoot("walk${site.key}")
                    }
                    count++
                }
                Log.i("RixuQA","walked area=$index sites=$count errors=${p.glFaults}")
            }
            assertEquals(sites.sumOf{it.size},count)
        }
    }
}

