package cn.rixu.daily

import android.content.Context
import android.opengl.GLSurfaceView
import android.opengl.Matrix as M
import android.util.Log
import android.os.SystemClock
import androidx.compose.runtime.*
import java.util.LinkedHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class Pose(val area:Int,val x:Float,val z:Float,val yaw:Float)
internal class Controls(private val initial:Pet,private val records:kotlinx.coroutines.flow.StateFlow<Book?>) {
    // The render thread observes the last committed snapshot even while a bottom
    // sheet is closing. Loading a destination never waits for another UI frame.
    val pet:Pet get()=records.value?.pet?:initial
    val thumb=ThumbControl()
    fun drawStickInScene()=thumb.canDraw(software||modest||low,targetWidth,targetHeight)
    @Volatile var stick=0L
        private set
    @Volatile var frameClock=0L
    @Volatile var pose=Pose(initial.scene,initial.x,initial.z,initial.yaw)
    @Volatile var mode=records.value?.config?.energyMode?:0
    @Volatile var lightMode=0
    @Volatile var lensLight=0
    @Volatile var photograph=false
    var inFrame by mutableIntStateOf(-1)
    var photoScene by mutableIntStateOf(-1)
    @Volatile var conversation=-1
    @Volatile var reduced=false
    @Volatile var pointer=""
    @Volatile var inMotion=false
    @Volatile var staticBytes=0
    @Volatile var cacheBytes=0
    @Volatile var traced=false
    @Volatile var glFaults=0
    @Volatile var traceCount=0
    val timings=if(BuildConfig.DEBUG)LongArray(1024)else LongArray(0)
    val intervals=if(BuildConfig.DEBUG)LongArray(1024)else LongArray(0)
    @Volatile var lastLoad=0L
    @Volatile var terrainHit=false
    @Volatile var play=""
    @Volatile var paused=false
    @Volatile var lure:Site?=null
    @Volatile var floatUp=false
    @Volatile var fishStage=-1
    @Volatile var tug=.45f
    @Volatile var busy=false
    @Volatile var fastUntil=0L
    @Volatile var steeringUntil=0L
    @Volatile var camera=0f
    @Volatile var cameraZoom=1f
    @Volatile var lastFrame=0L
    @Volatile var frameCount=0L
    @Volatile var renderScene=-1
    @Volatile var fault=false
    @Volatile var scenePoints=0
    @Volatile var debugStepMax=0f
    @Volatile var preparedPin=-1
    @Volatile var previewTriangles=0
    @Volatile var detailTriangles=0
    @Volatile var palette=true
    @Volatile var paletteSupported=false
    @Volatile var blockSize=2
    @Volatile var culled=0
    @Volatile var groups=0
    @Volatile var inspectFrame:((Int,Int,Int)->Unit)?=null
    @Volatile var testWidth=0
    @Volatile var requestedTier=0
    @Volatile var renderLimit=renderLimit(mode,0)
    // Apply as a unit on the renderer. Vsync must never switch wind, scale or
    // lighting while an earlier frame is still drawing on a slower context.
    fun beginFrame(){
        val tier=requestedTier
        low=tier>=2;lean=tier>=3;minimal=tier==4
        renderLimit=if(BuildConfig.DEBUG&&testWidth>0)testWidth else renderLimit(mode,tier)
    }
    @Volatile var targetWidth=0
    @Volatile var targetHeight=0
    @Volatile var low=false
    @Volatile var lean=false
    @Volatile var minimal=false
    @Volatile var software=false
    @Volatile var smooth=false
    @Volatile var modest=false
    @Volatile var progress=0
    var board by mutableStateOf<Play?>(null)
    var near by mutableStateOf<Site?>(null)
    var ready by mutableIntStateOf(-1)
    var entered by mutableStateOf(false)
    var forecast:((Int)->Unit)?=null
    @Volatile var waitFrames=0
    @Volatile var packetBytes=0
    var issue by mutableStateOf("")
    var bubble by mutableStateOf("")
    var touch:((Site?)->Unit)?=null
    var stepped:((Site)->Unit)?=null
    var persist:((Pose)->Unit)?=null
    val queue=Gestures()
    fun respond(i:Int,reply:Reply)=push("respond",i.toFloat(),reply.ordinal.toFloat())
    fun push(event:String,x:Float=0f,y:Float=0f){
        queue.push(event,x,y);active()
        if(event=="look"||event=="zoom"||event=="reset"||event=="click")steeringUntil=fastUntil-920L
    }
    fun active(){fastUntil=SystemClock.uptimeMillis()+1650}
    fun joystick(x:Float,z:Float){
        if(!x.isFinite()||!z.isFinite()||x==0f&&z==0f){stick=0;return}
        stick=(x.toRawBits().toLong() shl 32) or (z.toRawBits().toLong() and 0xffffffffL)
        active();steeringUntil=fastUntil-920L
    }
}

internal class GardenSurface(c:Context,val pad:Controls):GLSurfaceView(c){
    private val pulses=DisplayPulse(::doFrame)
    private val power=c.getSystemService(android.os.PowerManager::class.java)
    @Volatile private var saving=false
    private var independent=true
    private var resumed=false
    private var pumping=false
    private val pacer=FramePacer()
    private var requestedAt=0L
    private var requestedScene=-1
    val landscapes=Landscapes(ModelFiles(c.applicationContext.assets))
    private val draw=SceneRenderer(pad,this)
    @Volatile var preview=-1
    suspend fun prepareTrip(id:Int){
        val source=pad.pet.scene
        preview=id
        if(!landscapes.installed(id))landscapes.predict(id)
        // Debounce rapid pin browsing. No render request, no spinning while
        // the sheet covers the game. The coroutine is owned by the map.
        kotlinx.coroutines.delay(64)
        repeat(8){
            if(!resumed||!isAttachedToWindow||preview!=id||pad.pet.scene!=source)return
            if(landscapes.installed(id)||landscapes.ready(id)){
                queueEvent{
                    if(preview==id&&pad.paused&&pad.pet.scene==source&&
                        android.opengl.EGL14.eglGetCurrentContext()!=android.opengl.EGL14.EGL_NO_CONTEXT)
                        draw.prepareTrip(source,id)
                }
                return
            }
            kotlinx.coroutines.delay(36)
        }
    }
    init{
        pad.fault=false;pad.renderScene=-1
        val ram=c.getSystemService(android.app.ActivityManager::class.java)
        pad.modest=ram.isLowRamDevice||ram.memoryClass<128
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8,8,8,8,16,0)
        preserveEGLContextOnPause=false
        landscapes.start(pad.pet.scene,pad.modest||pad.mode==1)
        setRenderer(draw)
        renderMode=RENDERMODE_WHEN_DIRTY
        isFocusable=true
    }
    private var surfaceW=0
    private var surfaceH=0
    // Keep EGL and SurfaceFlinger dimensions stable while adapting. Only resize
    // the actual window on rotation/layout change or first CPU-renderer detection.
    fun configureWindow(){
        val w=width;val h=height
        if(w<=0||h<=0)return
        val limit=when{pad.software->ThumbControl.SURFACE_FLOOR;pad.modest||pad.mode==1->580;else->860}
        val ratio=renderScale(w,h,limit)
        val sw=(w*ratio).roundToInt().coerceAtLeast(1);val sh=(h*ratio).roundToInt().coerceAtLeast(1)
        if(sw!=surfaceW||sh!=surfaceH){
            surfaceW=sw;surfaceH=sh
            holder.setFixedSize(sw,sh)
        }
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh);configureWindow()
    }
    fun runGame(on:Boolean,show:Boolean){
        if(on&&!resumed){
            landscapes.start(pad.pet.scene,pad.modest||pad.mode==1)
            saving=power.isPowerSaveMode
            onResume();resumed=true;pad.active()
        }
        if(!on&&resumed){
            pad.thumb.stop();pad.joystick(0f,0f)
            preview=-1;stopLoop();pulses.close();pad.persist?.invoke(pad.pose);onPause();landscapes.stop();resumed=false;pad.busy=false
        }
        if(on&&show&&!pumping){pumping=true;pulses.start(independent)}
        if(!show)stopLoop()
    }
    private fun stopLoop(){
        if(!pumping)return
        pulses.stop()
        pumping=false
        pacer.stop()
    }
    internal fun testClock(separate:Boolean){
        if(!BuildConfig.DEBUG||independent==separate)return
        val restart=pumping
        stopLoop()
        independent=separate
        if(restart){pumping=true;pulses.start(independent)}
    }
    override fun onDetachedFromWindow(){
        pad.thumb.stop();pad.thumb.supported=false;pad.joystick(0f,0f)
        preview=-1;stopLoop();pulses.close();landscapes.stop();super.onDetachedFromWindow()
    }
    private fun doFrame(frameTimeNanos:Long){
        if(pad.fault)return
        pacer.bootstrap(pad.software)
        val now=SystemClock.uptimeMillis()
        val moving=pad.stick!=0L||pad.inMotion||pad.play!=""
        val fast=pad.fastUntil>now||moving
        val responsive=(moving||pad.steeringUntil>now)&&!pad.modest&&!pad.software&&!pad.reduced&&!saving
        val scene=pad.pet.scene
        val visible=pad.renderScene.takeIf{it==scene}?:-1
        val changed=requestedScene!=scene
        // Start a missed prediction while the old frame is still on the GPU.
        // Don't make a travel request wait behind the idle frame cap.
        if(changed)landscapes.predict(scene)
        if(pacer.observe(frameTimeNanos,pad.frameCount,pad.mode,visible,fast,responsive))pad.requestedTier=pacer.level
        // A surface resize or a system dialog may consume an outstanding
        // render request. Never queue a backlog. Re-arm a lost wakeup once.
        if(pad.busy&&frameTimeNanos-requestedAt<120_000_000L)return
        if(!pacer.due(frameTimeNanos)&&!changed)return
        requestedScene=scene
        requestedAt=frameTimeNanos;pad.frameClock=frameTimeNanos;pad.busy=true;requestRender()
    }
}


internal class SceneRenderer(val pad:Controls,val screen:GardenSurface):GLSurfaceView.Renderer {
    private var w=1;private var h=1
    private var area=-1
    private var terrain:Mesh?=null
    private var props:Mesh?=null
    private data class DecorKey(val phase:Int,val items:Set<String>,val plots:List<Crop>,val home:Int,
        val stamped:Boolean,val story:Int,val monument:Int,val decor:List<String>,val tools:Map<String,Int>)
    private class Decor(val key:DecorKey,val mesh:Mesh?)
    private val decorations=LinkedHashMap<Int,Decor>()
    private var decorBytes=0
    private var shadowArea=-1
    private fun dropDecor(i:Int){
        decorations.remove(i)?.mesh?.let{decorBytes-=it.bytes;it.dispose()}
    }
    private fun shadowQuality()=when{
        pad.minimal||pad.low&&(pad.mode==1||pad.reduced)->0
        pad.low||pad.mode==1||pad.reduced->1
        else->2
    }
    private val terrains=LinkedHashMap<Int,Mesh>()
    private val effects=arrayOfNulls<Weather>(places.size)
    private val propsSpace=GeometrySpace(3000)
    private var switchingTo=-1
    private var cast=Cast()
    private var elapsed=.016f
    private var previous:Pet?=null
    private var phase=0
    private var lastCheck=0L
    private lateinit var smoothing:Smoothing
    private lateinit var sun:Sunlight
    private lateinit var cat:CatPainter
    private lateinit var moving:MovingDetails
    private var weather:Weather?=null
    private val viewVolume=ViewVolume()
    private val proj=FloatArray(16);private val view=FloatArray(16)
    private val matrix=FloatArray(16);private val inv=FloatArray(16)
    private val v=FloatArray(4);private val q=FloatArray(4)
    private var x=pad.pose.x;private var z=pad.pose.z;private var yaw=pad.pose.yaw
    private val orbit=OrbitRig()
    private val drive=TrailDrive()
    private val walkClock=StepClock()
    private val angle get()=orbit.angle
    private val pitch get()=orbit.pitch
    private val zoom get()=orbit.zoom
    private var cx=x;private var cz=z;private var height=0f
    private var focusHeight=0f
    private var saved=0L
    private var bend=0f
    private var facing=0f
    private var time=0f;private var run=0f;private var stride=0f
    private var gesture="";private var forTime=-1f
    private var lastNear:Site?=null
    private var route=emptyList<V>();private var cursor=0
    private var desired:Site?=null
    private var down=false
    private var lastGame:Site?=null
    private var lastMoved=0f
    private var changed=false
    private var fail=false
    private var aimTogether=false
    private var composing=false
    private var thumbLayer:ThumbLayer?=null
    private var photoFrames=0
    private var clearRise=0f
    private var framing=0f;private var dialogueX=0f;private var dialogueZ=0f
    private fun error(t:Throwable){
        pad.fault=true;fail=true;Log.e("RixuView","3D unavailable",t)
        screen.post{pad.issue="这台设备暂时无法绘制 3D。可以切换到省电模式后重试。"}
    }
    override fun onSurfaceCreated(gl:GL10?,cfg:EGLConfig?){
        try{
            // Give only the surface thread display priority. The terrain producer,
            // storage queue and all other application threads keep their own priorities.
            val tid=android.os.Process.myTid()
            if(android.os.Process.getThreadPriority(tid)>android.os.Process.THREAD_PRIORITY_DISPLAY){
                runCatching{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY)}
            }
            if(BuildConfig.DEBUG)Log.i("RixuStages","Display thread nice=${android.os.Process.getThreadPriority(tid)}")
            val engine=android.opengl.GLES30.glGetString(android.opengl.GLES30.GL_RENDERER).orEmpty()
            if(BuildConfig.DEBUG)Log.i("RixuView","GL renderer $engine")
            pad.software=engine.contains("swiftshader",true)||engine.contains("llvmpipe",true)||engine.contains("softpipe",true)
            if(pad.software)screen.post{if(screen.isAttachedToWindow)screen.configureWindow()}
            pad.renderScene=-1
            screen.landscapes.contextCreated(pad.pet.scene)
            beginMeshes()
            smoothing=Smoothing()
            sun=Sunlight(when{pad.software||pad.modest->512;pad.mode==1->768;else->1024})
            if(BuildConfig.DEBUG)pad.paletteSupported=sun.paletteSupported
            cat=CatPainter(screen.landscapes.cat(),screen.context.assets,sun.paletteSupported,pad.modest)
            moving=MovingDetails()
            val dm=screen.resources.displayMetrics
            thumbLayer=if(minOf(dm.widthPixels,dm.heightPixels)<ThumbControl.SURFACE_FLOOR*2)null
                else try{ThumbLayer(screen.context)}catch(e:RuntimeException){
                    Log.w("RixuView","Using native stick",e)
                    for(i in 0..7)if(android.opengl.GLES30.glGetError()==0)break
                    null
                }
            pad.thumb.supported=thumbLayer!=null
            terrains.clear();effects.fill(null);weather=null;cast=Cast();switchingTo=-1
            decorations.clear();decorBytes=0;shadowArea=-1
            terrain=null;props=null;previous=null;area=-1;walkClock.reset()
        }catch(t:Throwable){error(t)}
    }
    override fun onSurfaceChanged(gl:GL10?,width:Int,height:Int){w=width.coerceAtLeast(1);h=height.coerceAtLeast(1)}
    override fun onDrawFrame(gl:GL10?){
        val begin=System.nanoTime()
        try{
            if(fail)return
            pad.beginFrame()
            val next=pad.pet
            val start=area!=next.scene
            val scene=next.scene.coerceIn(0,places.lastIndex)
            if(start&&switchingTo!=scene){switchingTo=scene;pad.waitFrames=0}
            val packet=if(start&&!terrains.containsKey(scene))screen.landscapes.take(scene)else null
            val waiting=start&&packet==null&&!terrains.containsKey(scene)
            val request=pad.frameClock
            val dt=walkClock.tick(if(request>0L&&begin-request in 0..195_000_000L)request else begin,start&&!waiting)
            elapsed=dt;time+=dt
            if(waiting){
                pad.waitFrames++
                val old=previous
                if(old!=null){
                    draw(old)
                }else{
                    android.opengl.GLES30.glClearColor(.98f,.956f,.91f,1f)
                    android.opengl.GLES30.glClear(android.opengl.GLES30.GL_COLOR_BUFFER_BIT)
                }
            }else{
                val announce=start||switchingTo>=0
                switchingTo=-1
                if(start)load(next,packet)
                val loaded=if(BuildConfig.DEBUG&&start)System.nanoTime()else 0L
                if(start||renderChange(next))details(next)
                val propped=if(BuildConfig.DEBUG&&start)System.nanoTime()else 0L
                cast.load(next,pad.modest||pad.mode==1,screen.landscapes)
                val entered=if(BuildConfig.DEBUG&&start)System.nanoTime()else 0L
                move(dt)
                val probe=if(BuildConfig.DEBUG)pad.inspectFrame else null
                if(probe==null)draw(next)
                else{
                    // Test-only comparison in one swap. Camera, lighting, actor pose,
                    // resolution and simulation time are identical for both renders.
                    elapsed=0f
                    val limit=pad.blockSize
                    val requested=pad.palette
                    pad.blockSize=0;pad.palette=false;draw(next);probe(0,w,h)
                    pad.blockSize=limit;pad.palette=requested;draw(next);probe(1,w,h)
                    pad.inspectFrame=null
                }
                if(BuildConfig.DEBUG&&start)Log.i("RixuStages","area=$area wait=${pad.waitFrames} " +
                    "load=${(loaded-begin)/1000} props=${(propped-loaded)/1000} cast=${(entered-propped)/1000} " +
                    "draw=${(System.nanoTime()-entered)/1000} cpuBytes=${pad.packetBytes}")
                if(announce){
                    val current=area
                    pad.renderScene=current
                    screen.post{if(pad.pet.scene==current){pad.ready=current;pad.entered=true}}
                }
            }
            pad.frameCount++
            if(BuildConfig.DEBUG){
                val code=android.opengl.GLES30.glGetError()
                if(code!=0){pad.glFaults++;Log.w("RixuView","GL code $code")}
                if(pad.traced&&pad.traceCount<pad.timings.size){
                    val at=pad.traceCount
                    pad.timings[at]=System.nanoTime()
                    pad.intervals[at]=pad.timings[at]-begin
                    pad.traceCount=at+1
                }
            }
        }catch(t:Throwable){error(t)}
        finally{pad.lastFrame=System.nanoTime()-begin;pad.busy=false}
    }
    /** Called only on the GL thread while viewing a pin. Do not replace the
     * current scene, actor state, shadow target or the presented back buffer. */
    fun prepareTrip(source:Int,id:Int){
        if(fail||area!=source||switchingTo>=0||terrain==null||id==area)return
        val started=if(BuildConfig.DEBUG)System.nanoTime()else 0L
        try{
            if(!terrains.containsKey(id)){
                if(!screen.landscapes.ready(id))return
                val packet=screen.landscapes.take(id)?:return
                val mesh=packet.upload()
                if(android.opengl.GLES30.glGetError()==android.opengl.GLES30.GL_NO_ERROR){
                    terrains[id]=mesh
                    effects[id]=packet.weather
                }else{
                    mesh.dispose()
                    if(BuildConfig.DEBUG)pad.glFaults++
                }
                trimLandscapes(true)
            }
            if(terrains.containsKey(id)&&screen.preview==id){
                val pet=pad.pet
                // No visit or reward is recorded here. The key is checked again
                // at the actual crossing in case a crop ripens or the user edits.
                val props=decorFor(pet,id,visualKey(pet,id))
                if(BuildConfig.DEBUG){pad.previewTriangles=(props?.count?:0)/3;pad.preparedPin=id}
                if(screen.preview==id)cast.preview(id,pad.modest||pad.mode==1,screen.landscapes)
            }
            if(BuildConfig.DEBUG)Log.i("RixuStages","pin=$id uploadUs=${(System.nanoTime()-started)/1000}")
        }catch(t:Exception){
            // The next real trip can request a fresh copy. Never let a
            // speculative upload take the GL thread down on a rejected pin.
            trimLandscapes(true)
            Log.w("RixuView","Preview skipped",t)
        }
    }
    private fun trimLandscapes(preview:Boolean){
        val compact=pad.modest||pad.mode==1
        val limit=if(compact)3*1024*1024 else 8*1024*1024
        var bytes=terrains.values.sumOf{it.bytes}
        while(bytes>limit&&terrains.size>1){
            val i=terrains.keys.first{it!=area}
            val drop=terrains.remove(i)!!
            bytes-=drop.bytes;drop.dispose()
            effects[i]=null;dropDecor(i)
        }
        var mask=0
        for(i in terrains.keys)mask=mask or (1 shl i)
        if(preview)screen.landscapes.changes(mask,!compact,bytes)
        else screen.landscapes.displayed(area,mask,!compact,bytes)
        pad.packetBytes=screen.landscapes.bytes()
        pad.cacheBytes=bytes
    }
    private fun load(b:Pet,packet:Landscape?){
        val t=System.nanoTime()
        terrain=null;props=null
        area=b.scene.coerceIn(0,places.lastIndex)
        val start=pad.pose.takeIf{it.area==area}
        x=start?.x?:b.x;z=start?.z?:b.z;yaw=start?.yaw?:b.yaw
        val landing=TrailFinder.landing(area,x,z)
        if(landing.x!=x||landing.z!=z||!yaw.isFinite()){x=landing.x;z=landing.z;yaw=0f}
        cx=x;cz=z;cat.pose.reset();framing=0f;clearRise=0f;composing=false;photoFrames=0
        orbit.set(0f,when(area){1->.708f;4->.475f;5->.49f;7->.458f;else->.551f},
            when(area){1->.847f;4->1.07f;7->1.08f;else->1f})
        drive.stop();bend=0f;facing=yaw;stride=0f;gateCheck=0f
        height=floorAt(area,x,z);focusHeight=height;run=0f;desired=null;route=emptyList();cursor=0;lastNear=null;lastGame=null
        changed=false;gesture="";forTime=0f;pad.inMotion=false;pad.queue.clear()
        pad.pose=Pose(area,x,z,yaw);screen.post{pad.near=null}
        val cached=terrains.remove(area)
        pad.terrainHit=cached!=null
        val landed=if(BuildConfig.DEBUG)System.nanoTime()else 0L
        val mesh=cached?:checkNotNull(packet).upload()
        val uploaded=if(BuildConfig.DEBUG)System.nanoTime()else 0L
        mesh.resetFade()
        terrain=mesh;terrains[area]=mesh
        trimLandscapes(false)
        pad.staticBytes=mesh.bytes;pad.scenePoints=mesh.count/3
        val evicted=if(BuildConfig.DEBUG)System.nanoTime()else 0L
        if(shadowQuality()>0&&shadowArea!=area){sun.bake(mesh,area==1);shadowArea=area}
        val baked=if(BuildConfig.DEBUG)System.nanoTime()else 0L
        if(packet!=null)effects[area]=packet.weather
        weather=effects[area]
        pad.lastLoad=System.nanoTime()-t
        if(BuildConfig.DEBUG)Log.i("RixuStages","area=$area land=${(landed-t)/1000} upload=${(uploaded-landed)/1000} " +
            "free=${(evicted-uploaded)/1000} shadow=${(baked-evicted)/1000} weather=${(System.nanoTime()-baked)/1000}")
        if(BuildConfig.DEBUG)Log.i("RixuView","area $area · ${pad.scenePoints} triangles ${mesh.bytes} bytes ${pad.lastLoad/1000000}ms cached=${pad.terrainHit}")
    }
    private fun renderChange(b:Pet):Boolean{
        val clock=SystemClock.elapsedRealtime()
        val p=previous
        if(b!==p){
            if(p==null||p.scene!=area||p.active!=b.active||p.plots!=b.plots||p.picked!=b.picked)return true
            if(p.town.home!=b.town.home||p.town.stamps!=b.town.stamps||p.town.story!=b.town.story||p.town.landmark!=b.town.landmark||p.town.decor!=b.town.decor||p.town.tools!=b.town.tools)return true
            previous=b
        }
        if(clock-lastCheck<1000)return false
        lastCheck=clock
        return phase!=visualKey(b,area)
    }
    private fun visualKey(b:Pet,id:Int):Int{
        var n=0;val t=now()
        if(id==3)b.plots.forEach{n=n*5+it.phase(t)}
        for(s in sites[id])if(s.key in collectables)n=n*2+(if(b.waitCollect(s.key,t)>0)1 else 0)
        return n
    }
    private fun details(b:Pet){
        previous=b;phase=visualKey(b,area)
        props=decorFor(b,area,phase)
        if(BuildConfig.DEBUG)pad.detailTriangles=(props?.count?:0)/3
        props?.resetFade()
    }
    private fun decorFor(b:Pet,id:Int,stage:Int):Mesh?{
        val town=b.town
        val key=DecorKey(stage,if(id==1)b.active else emptySet(),if(id==3)b.plots else emptyList(),
            town.home,id in town.stamps,town.story,town.landmark,if(id==0)town.decor else emptyList(),town.tools)
        val prior=decorations[id]
        if(prior!=null&&prior.key==key){
            decorations.remove(id);decorations[id]=prior
            return prior.mesh
        }
        val g=Geo(3000,propsSpace);g.extras(b,id)
        dropDecor(id)
        val mesh=if(g.size>0)g.upload()else null
        if(id!=area&&mesh!=null&&android.opengl.GLES30.glGetError()!=android.opengl.GLES30.GL_NO_ERROR){
            mesh.dispose()
            if(BuildConfig.DEBUG)pad.glFaults++
            return null
        }
        decorations[id]=Decor(key,mesh);decorBytes+=mesh?.bytes?:0
        val budget=if(pad.modest||pad.mode==1)768*1024 else 2*1024*1024
        while(decorBytes>budget&&decorations.size>1){
            val drop=decorations.keys.first{it!=area}
            dropDecor(drop)
            if(drop==id)return null
        }
        return mesh
    }
    private fun project(a:Float,b:Float,c:Float):Boolean{
        v[0]=a;v[1]=b;v[2]=c;v[3]=1f
        M.multiplyMV(q,0,matrix,0,v,0)
        if(q[3]<.01f)return false
        q[0]=(q[0]/q[3]+1f)*.5f;q[1]=(1f-q[1]/q[3])*.5f
        return true
    }
    private fun click(u:Float,y:Float){
        if(w<2||h<2||pad.play=="fish"||pad.photograph)return
        val ratio=h.toFloat()/w
        fun range()=hypot(u-q[0],(y-q[1])*ratio)
        if(project(x,height+.832f,z)&&range()<.152f/zoom&&pad.play==""){
            gesture="love";forTime=1.65f;screen.post{pad.touch?.invoke(null)}
            return
        }
        var nearest:Site?=null;var best=.112f/zoom
        fun compare(s:Site){
            if(project(s.x,s.h,s.z)){
                val k=range()
                if(k<best){nearest=s;best=k}
            }
        }
        pad.lure?.let{compare(it)}
        if(pad.play=="")sites[area].forEach{compare(it)}
        val choice=nearest
        if(choice!=null){
            if(choice.arrived(x,z)){activate(choice);return}
            auto(choice.x,choice.z,choice);return
        }
        if(!M.invertM(inv,0,matrix,0))return
        fun touch(depth:Float):V{
            v[0]=u*2-1;v[1]=1-2*y;v[2]=depth;v[3]=1f
            M.multiplyMV(q,0,inv,0,v,0)
            val d=q[3]
            return V(q[0]/d,q[1]/d,q[2]/d)
        }
        val front=touch(-1f);val back=touch(.8f)
        if(front.y<=back.y)return
        val a=front+(back-front)*(front.y/(front.y-back.y))
        auto(a.x,a.z,null)
    }
    private fun auto(px:Float,pz:Float,site:Site?){
        desired=site;cursor=0;lastMoved=time
        // Starting a route is a useful hint even on the 1.5 MiB compact
        // cache. Give the worker the whole walk instead of one frame at the gate.
        if(site!=null&&site.target>=0)screen.landscapes.predict(site.target)
        route=site?.routeFrom(area,x,z)?:TrailFinder.find(area,x,z,px,pz)
    }
    private var gateCheck=0f
    private fun activate(s:Site){
        route=emptyList();desired=null;cursor=0
        if(s==pad.lure){if(lastGame!=s){lastGame=s;screen.post{pad.stepped?.invoke(s)}}}
        else {
            val was=area
            screen.post{if(!pad.paused&&pad.pet.scene==was)pad.touch?.invoke(s)}
        }
    }
    private fun move(dt:Float){
        if(composing!=pad.photograph){
            composing=pad.photograph;aimTogether=composing;photoFrames=0
            if(composing){route=emptyList();cursor=0;desired=null}
        }
        var command=pad.queue.poll()
        while(command!=null){
            val cmd=command
            when(cmd.mode){
                "look"->{aimTogether=false;orbit.drag(cmd.u,cmd.v)}
                "zoom"->orbit.pinch(cmd.u)
                "click"->click(cmd.u,cmd.v)
                "point"->auto(cmd.u,cmd.v,null)
                "walk"->auto(cmd.u,cmd.v,sites[area].firstOrNull{it.x==cmd.u&&it.z==cmd.v})
                "reset"->{aimTogether=false;orbit.aim(0f,if(area==1).65f else .551f,1f)}
                "angling"->{
                    route=emptyList();desired=null
                    orbit.aim(atan2(x-poolX(area),z-poolZ(area))+.39f,.531f,if(area==11).695f else .847f)
                }
                "halt"->{route=emptyList();desired=null}
                "respond"->if(pad.conversation==cmd.u.toInt()){
                    Reply.entries.getOrNull(cmd.v.toInt())?.let{cast.respond(pad.conversation,it)}
                }
                else->{
                    gesture=cmd.mode;forTime=if(cmd.u>0)cmd.u else 1.84f
                    cat.pose.start(gesture,forTime)
                    if(gesture=="pose")aimTogether=composing
                }
            }
            command=pad.queue.poll()
        }
        orbit.advance(dt,pad.reduced)
        val topSpeed=if(pad.play!="")4.12f else 3.36f
        val sticks=pad.stick
        val horizontal=Float.fromBits((sticks shr 32).toInt())
        val vertical=Float.fromBits(sticks.toInt())
        if(!pad.paused&&sticks!=0L){
            route=emptyList();cursor=0;desired=null
        }else if(!pad.paused&&cursor<route.size)pad.active()
        val prevX=x;val prevZ=z
        drive.step(area,x,z,horizontal,vertical,angle,topSpeed,route,cursor,dt,pad.paused)
        x=drive.x;z=drive.z;cursor=drive.cursor
        val pace=drive.distance
        if(BuildConfig.DEBUG)pad.debugStepMax=max(pad.debugStepMax,hypot(x-prevX,z-prevZ))
        pad.inMotion=pace>.0004f||cursor<route.size
        if(pace>.0004f){
            lastMoved=time;changed=true
            facing=atan2(x-prevX,z-prevZ)
            if(gesture=="nap")forTime=0f
        }else if(!pad.paused&&time-lastMoved>.5f&&cursor<route.size){route=emptyList();cursor=0}
        val gait=if(pace<.0001f)0f else (.48f+.52f*pace/(dt*topSpeed)).coerceAtMost(1f)
        run=mix(run,gait,ease(if(gait<run)14f else 21f,dt))
        if(pace>.0004f)stride=(stride+pace*(TAU/(CAT_CYCLE*catScale(area)*max(.53f,run))))%TAU
        val near=nearestSite(area,x,z)
        if(near!=lastNear){
            lastNear=near
            val here=area
            if(near!=null&&near.target>=0&&(desired?.target?:-1)<0)screen.landscapes.predict(near.target)
            screen.post{if(pad.pet.scene==here)pad.near=near}
        }
        // A player approaching a gate by hand has no planned route. Estimate
        // half a second ahead from actual travel, never from a blocked stick.
        if(sticks!=0L&&pace>.0004f&&time>=gateCheck&&(near?.target?:-1)<0){
            gateCheck=time+.19f
            val ahead=min(.53f/max(dt,.004f),1.85f/pace)
            val soon=nearestSite(area,x+(x-prevX)*ahead,z+(z-prevZ)*ahead)
            if(soon!=null&&soon.target>=0)screen.landscapes.predict(soon.target)
        }
        val dest=desired
        if(dest!=null){
            if(dest.arrived(x,z,cursor<route.size))activate(dest)
            else if(cursor>=route.size){desired=null;pad.bubble="这条路走不通，试试地图上的其他位置"}
        }
        val lucky=pad.lure
        if(lucky!=null&&lucky!=lastGame&&lucky.distance(x,z)<lucky.reach)activate(lucky)
        if(lucky==null)lastGame=null
        forTime-=dt
        if(forTime<=0)gesture=""
        if(pad.play=="fish"){
            val want=atan2(poolX(area)-x,poolZ(area)-z)
            facing=want
        }
        if((gesture=="love"||gesture=="pose"||gesture=="food"||pad.photograph)&&pace<.001f)facing=angle
        val companion=pad.pet.town.buddy
        if(composing&&aimTogether&&companion>=0&&cast.canChat(companion,x,z)){
            // Keep the sea/house in view when possible. If the two heads line up,
            // use the smallest rotation that puts the friend beside the cat.
            val vx=cast.chatX(companion)-x;val vz=cast.chatZ(companion)-z
            val bearing=atan2(vx,vz)
            val offset=atan2(sin(angle-bearing),cos(angle-bearing))
            val limit=.712f
            val want=abs(offset).coerceIn(limit,PI-limit)*(if(offset<0)-1 else 1)
            orbit.aim(angle+want-offset,pitch,max(zoom,(hypot(vx,vz)+1.29f)/5.16f))
            aimTogether=false
        }
        val conversation=pad.conversation
        val paired=conversation>=0&&cast.canChat(conversation,x,z)
        if(paired){
            dialogueX=cast.chatX(conversation)
            dialogueZ=cast.chatZ(conversation)
            val toward=atan2(dialogueX-x,dialogueZ-z)
            facing=toward
        }
        val before=yaw
        yaw=turnTo(yaw,facing,dt,if(paired||pad.photograph)13f else 18f,if(paired)7.5f else 12.2f)
        bend=mix(bend,((yaw-before)/max(.004f,dt)*.116f).coerceIn(-1f,1f),ease(15f,dt))
        if(abs(yaw)>TAU*2)yaw-=TAU*sign(yaw)*2f
        val f=if(paired)1f else 0f
        framing=if(pad.reduced)f else mix(framing,f,1f-exp(-dt*8.7f))
        if(abs(framing-f)<.004f)framing=f
        val base=floorAt(area,x,z)
        height=max(base,mix(height,base,ease(25f,dt)))
        focusHeight=mix(focusHeight,base,ease(10f,dt))
        val cast=pad.play=="fish"
        val aimX=if(cast)mix(x,poolX(area),.28f)else x
        val aimZ=if(cast)mix(z,poolZ(area),.28f)else z
        cx=mix(cx,aimX,1f-exp(-dt*10f));cz=mix(cz,aimZ,1f-exp(-dt*10f))
        val oldPose=pad.pose
        if(oldPose.x!=x||oldPose.z!=z||oldPose.area!=area||oldPose.yaw!=yaw)pad.pose=Pose(area,x,z,yaw)
        val ticks=SystemClock.elapsedRealtime()
        if(changed&&(ticks-saved>3000||time-lastMoved>.19f)){
            saved=ticks;changed=false
            val snapshot=pad.pose
            screen.post{pad.persist?.invoke(snapshot)}
        }
    }
    private fun draw(b:Pet){
        pad.camera=angle
        if(BuildConfig.DEBUG)pad.cameraZoom=zoom
        val scale=min(w,h).toFloat()
        val halfX=w/scale*.333f;val halfY=h/scale*.333f
        M.frustumM(proj,0,-halfX*.38f,halfX*.38f,-halfY*.38f,halfY*.38f,.38f,65f)
        val wide=w>h*1.22f
        val f=framing
        if(wide)proj[8]=.514f*f else proj[9]=-.568f*f
        val heading=if(f>0f){
            val a=atan2(dialogueX-x,dialogueZ-z)-2.046f
            angle+f*atan2(sin(a-angle),cos(a-angle))
        }else angle
        if(elapsed>0f)cast.advance(pad,elapsed,yaw)
        val guard=cast.clearAngle(pad,x,height,z,heading)
        // Rise promptly in a narrow passage, settle gradually once it opens.
        val rate=if(guard>clearRise)18f else 7.5f
        clearRise=mix(clearRise,guard,1f-exp(-elapsed*rate))
        val low=when(area){1->.46f;4->.356f;5->.303f;else->.244f}
        val rise=mix(max(max(low,pitch),clearRise),.332f,f)
        val dist=mix(8.87f*zoom,if(wide)7.44f else 6.21f,f)
        val friend=if(composing)b.town.buddy else pad.conversation
        val together=friend>=0&&cast.canChat(friend,x,z)
        val bx=if(together)cast.chatX(friend)else Float.NaN
        val bz=if(together)cast.chatZ(friend)else Float.NaN
        val focusX=if(composing&&together)mix(x,bx,.44f)else mix(cx,(x+dialogueX)*.5f,f)
        val focusZ=if(composing&&together)mix(z,bz,.44f)else mix(cz,(z+dialogueZ)*.5f,f)
        val ex=focusX+sin(heading)*cos(rise)*dist;val ez=focusZ+cos(heading)*cos(rise)*dist
        val center=1.088f+focusHeight*.62f-.22f*f
        val ey=center+sin(rise)*dist
        M.setLookAtM(view,0,ex,ey,ez,focusX,center,focusZ,0f,1f,0f)
        M.multiplyMM(matrix,0,proj,0,view,0)
        val ratio=renderScale(w,h,pad.renderLimit)
        val tw=max(1,(w*ratio).roundToInt());val th=max(1,(h*ratio).roundToInt())
        val quality=shadowQuality()
        if(quality>0&&shadowArea!=area){
            terrain?.let{sun.bake(it,area==1);shadowArea=area}
        }
        val filtered=smoothing.start(tw,th,!pad.software&&!pad.modest&&!pad.low&&pad.mode!=1&&!pad.reduced,tw!=w||th!=h)
        pad.smooth=smoothing.smoothing
        val fw=if(filtered)tw else w;val fh=if(filtered)th else h
        pad.targetWidth=fw;pad.targetHeight=fh
        sun.begin(fw,fh,area,heading,time,matrix,ex,ey,ez,x,height+.845f,z,quality,if(pad.photograph)pad.lensLight else pad.lightMode,pad.reduced||pad.minimal,rise,cast.footX(),cast.footZ())
        terrain?.let{
            val block=if(BuildConfig.DEBUG)pad.blockSize else 2
            viewVolume.update(matrix)
            it.blocks?.mark(if(block>0)viewVolume else null,block*LandscapeBlocks.PAGE)
            sun.world(it,x,z,ex,ey,ez,elapsed,bx,bz)
            if(BuildConfig.DEBUG){
                pad.culled=(it.blocks?.skipped?:0)/3
                pad.groups=it.blocks?.calls?:0
            }
        }
        props?.let{sun.world(it,x,z,ex,ey,ez,elapsed,bx,bz)}
        weather?.draw(sun,time,pad)
        moving.background(sun,time,area,pad,heading)
        if(BuildConfig.DEBUG)sun.packed=pad.palette
        sun.actors()
        cast.draw(sun,pad,time,elapsed)
        drawCat(b)
        moving.foreground(sun,time,area,pad,x,height,z,angle,gesture,forTime,route.lastOrNull()?.takeIf{cursor<route.size})
        if(filtered)smoothing.present(w,h)
        if(!pad.photograph&&pad.conversation<0&&!pad.paused)thumbLayer?.draw(pad.thumb)
        if(composing&&pad.photograph){
            val included=together&&inPicture(x,height,z,bx,bz,floorAt(area,bx,bz))
            val guest=if(included)friend else -1
            val current=area
            val ready=++photoFrames>=3
            if(pad.inFrame!=guest||ready&&pad.photoScene!=current)screen.post{
                if(pad.photograph&&pad.pet.scene==current){
                    pad.inFrame=guest
                    if(ready)pad.photoScene=current
                }
            }
        }
        if(pad.lure==null)lastGame=null
    }
    private fun inPicture(x:Float,y:Float,z:Float,bx:Float,bz:Float,by:Float):Boolean{
        fun visible(px:Float,h:Float,pz:Float)=project(px,h,pz)&&q[0] in .062f.. .938f&&q[1] in .04f.. .96f
        if(!visible(x,y+.26f,z)||!visible(bx,by+.22f,bz)||!visible(bx,by+1.16f,bz))return false
        val u=q[0];val v=q[1]
        return visible(x,y+.985f,z)&&hypot((q[0]-u)*w,(q[1]-v)*h)>.109f*min(w,h)
    }
    private fun drawCat(pet:Pet){
        val size=catScale(area)
        cat.pose.animate(area,x,z,yaw,height,size,time,elapsed,stride,run,bend,gesture,forTime,composing,
            pad.reduced,cast.footX(),cast.footZ())
        cat.draw(sun,area,x,height,z,yaw,size,pet,
            !pad.photograph&&(pad.low||pad.reduced||pad.mode==1||pad.software))
    }
}

