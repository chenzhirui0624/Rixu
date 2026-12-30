package cn.rixu.daily

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlin.math.*

/**
 * Uses real touch injection at the bounds exposed by the UI. The board is read
 * for planning the next gesture. No calls to score(), advance(), or game input
 * methods. Keep the user's application and any data outside the sandbox alone.
 */
@RunWith(AndroidJUnit4::class)
class TownTouchTest{
    private val instr=InstrumentationRegistry.getInstrumentation()
    private val ctx=instr.targetContext
    private val args=InstrumentationRegistry.getArguments()
    private val robot=instr.uiAutomation
    private val originalFlags=robot.serviceInfo.flags
    private val repo=ctx.repo
    private lateinit var scenario:ActivityScenario<MainActivity>
    private lateinit var pad:Controls
    private lateinit var prior:Book
    private var board=Rect()
    private fun boardWidth()=ctx.resources.displayMetrics.widthPixels
    private fun boardHeight()=ctx.resources.displayMetrics.heightPixels
    private var pressed=0L
    private var xx=0f;private var yy=0f
    private fun tick()=SystemClock.elapsedRealtime()
    private fun <T> read(block:()->T):T {
        val job=java.util.concurrent.FutureTask<T>{block()}
        instr.runOnMainSync(job);return job.get()
    }
    private fun waitFor(label:String,timeout:Long=13000L,cond:()->Boolean){
        val end=tick()+timeout
        while(!cond()){
            if(tick()>end){shot("failed");fail("timeout $label")}
            Thread.sleep(24)
        }
    }
    private fun surface(view:View):GardenSurface?{
        if(view is GardenSurface)return view
        if(view is ViewGroup)for(j in 0 until view.childCount)surface(view.getChildAt(j))?.let{return it}
        return null
    }
    private fun shot(name:String){
        if(args.getString("gallery")!="yes")return
        val img=robot.takeScreenshot()?:return
        ctx.openFileOutput("touch_$name.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)};img.recycle()
    }
    private fun bounds(text:String,node:AccessibilityNodeInfo?):Rect?{
        node?:return null
        if(node.text?.toString()==text||node.contentDescription?.toString()==text){
            val box=Rect()
            node.getBoundsInScreen(box)
            if(!box.isEmpty)return box
        }
        for(i in 0 until node.childCount)bounds(text,node.getChild(i))?.let{return it}
        return null
    }
    private fun box(text:String):Rect{
        var result:Rect?=null
        var lastClear=tick()
        waitFor(text,18800){
            if(android.os.Build.VERSION.SDK_INT>=33&&tick()-lastClear>=510){
                robot.clearCache();lastClear=tick()
            }
            result=bounds(text,robot.rootInActiveWindow);result!=null
        }
        return result!!
    }
    private fun send(kind:Int,x:Float=xx,y:Float=yy){
        val now=SystemClock.uptimeMillis()
        if(kind==MotionEvent.ACTION_DOWN)pressed=now
        xx=x;yy=y
        val e=MotionEvent.obtain(pressed,now,kind,x,y,0);e.source=InputDevice.SOURCE_TOUCHSCREEN
        try{assertTrue(robot.injectInputEvent(e,true))}finally{e.recycle()}
        if(kind==MotionEvent.ACTION_UP)pressed=0L
    }
    private fun settled(text:String):Rect{
        var last=box(text)
        var since=tick()
        val start=since
        // This runs before the input timestamp. A slow device can still be
        // sliding the sheet when its text first becomes visible to TalkBack.
        while(true){
            Thread.sleep(74)
            if(android.os.Build.VERSION.SDK_INT>=33)robot.clearCache()
            val next=box(text)
            if(next!=last){last=next;since=tick()}
            if(tick()-since>=140)return last
            if(tick()-start>5500){shot("failed");fail("moving control $text")}
        }
    }
    private fun tap(text:String){
        val r=settled(text)
        if(args.getString("gallery")=="yes")Log.d("TouchBounds","$text $r")
        send(0,r.exactCenterX(),r.exactCenterY());Thread.sleep(37);send(1)
        Thread.sleep(100)
    }
    private fun onBoard(x:Float,y:Float,kind:Int=0){
        send(kind,board.left+x/360*board.width(),board.top+y/360*board.height())
    }
    private fun click(x:Float,y:Float){
        onBoard(x,y);Thread.sleep(24);send(1);Thread.sleep(73)
    }
    @Before fun open(){
        check(ctx.packageName.endsWith(".testbed"))
        robot.serviceInfo=robot.serviceInfo.apply{
            flags=flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        prior=runBlocking{repo.snapshot()}
        runBlocking{repo.commit{it.copy(pet=Pet().visit(6),config=it.config.copy(shownIntro=true,energyMode=0,haptic=false,showQuest=false,calmPlay=true,gameSounds=false))}}
        scenario=ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity{it.desk.open("world")}
        var view:GardenSurface?=null
        waitFor("3D"){scenario.onActivity{view=surface(it.window.decorView)};view!=null}
        pad=view!!.pad
        waitFor("ready"){pad.ready==6&&pad.pet.scene==6}
    }
    @After fun stop(){
        if(pressed!=0L)send(1)
        if(::scenario.isInitialized)scenario.close()
        robot.serviceInfo=robot.serviceInfo.apply{flags=originalFlags}
        if(::prior.isInitialized)runBlocking{repo.commit{it.copy(pet=prior.pet,config=prior.config)}}
    }
    /** Exercise the same hit-test tree, travel sheet and menu lifecycle as a
     * user. The set of destinations includes three immediate return trips. */
    @Test fun touchCatAndTour(){
        Assume.assumeTrue(args.getString("tour")=="yes")
        waitFor("initial movement"){!pad.paused&&pad.entered}
        Thread.sleep(420)
        lateinit var view:GardenSurface
        scenario.onActivity{view=surface(it.window.decorView)!!}
        val field=read{
            val xy=IntArray(2);view.getLocationOnScreen(xy)
            Rect(xy[0],xy[1],xy[0]+view.width,xy[1]+view.height)
        }
        val original=pad.pet.lastPet
        send(0,field.exactCenterX(),field.exactCenterY())
        Thread.sleep(41);send(1)
        waitFor("tap the 3D cat",3000){pad.pet.lastPet>original}
        assertEquals(0L,pad.stick)
        val visited=mutableSetOf(pad.pet.scene)
        for(i in listOf(7,6,0,1,2,7,2,3,8,9,4,5,10,11,10,6)){
            tap(places[pad.pet.scene].name)
            waitFor("world map"){pad.paused}
            val travel="花溪十二处旅行地图"
            box(travel);Thread.sleep(550)
            if(android.os.Build.VERSION.SDK_INT>=33)robot.clearCache()
            val frame=box(travel)
            Log.d("TouchBounds","world map $frame target=$i")
            val (x,y)=worldPins[i]
            send(0,frame.left+x*frame.width()/360f,frame.top+(y+8f)*frame.width()/360f)
            Thread.sleep(35);send(1)
            box("前往");Thread.sleep(112)
            val target=box("前往")
            send(0,target.exactCenterX(),target.exactCenterY())
            Thread.sleep(37)
            val start=tick()
            send(1)
            waitFor("map to $i",6000){pad.pet.scene==i&&pad.ready==i&&!pad.paused}
            val duration=tick()-start
            visited+=i
            Log.i("RixuQA","UI tour area=$i ms=$duration wait=${pad.waitFrames} cached=${pad.terrainHit} sceneLoadUs=${pad.lastLoad/1000L}")
            assertTrue(pad.entered)
            assertEquals("",pad.issue)
            assertEquals(0,pad.glFaults)
            assertEquals(0L,pad.stick)
            Thread.sleep(216)
        }
        assertEquals(places.indices.toSet(),visited)
        assertTrue(pad.pet.visited.containsAll(visited))
    }
    @Test fun cancelPinsThenRefreshCrops(){
        Assume.assumeTrue(args.getString("pins")=="yes")
        fun map(anchor:Rect?=null):Rect{
            if(anchor==null)tap(places[pad.pet.scene].name)else{
                // Re-open the very same control by touch after cancelling.
                // API 26 may cache the now-closed sheet in its accessibility
                // tree until the underlying location text actually changes.
                send(0,anchor.exactCenterX(),anchor.exactCenterY())
                Thread.sleep(55);send(1)
            }
            waitFor("sheet"){pad.paused}
            val travel="花溪十二处旅行地图"
            box(travel);Thread.sleep(590)
            if(android.os.Build.VERSION.SDK_INT>=33)robot.clearCache()
            return box(travel)
        }
        fun pin(frame:Rect,i:Int){
            val (x,y)=worldPins[i]
            send(0,frame.left+frame.width()*x/360f,frame.top+frame.width()*(y+8f)/360f)
            Thread.sleep(23);send(1);Thread.sleep(29)
        }
        waitFor("settle"){pad.entered&&!pad.paused}
        Thread.sleep(315)
        val here=pad.pet
        val origin=pad.pose
        val mapButton=box(places[pad.pet.scene].name)
        val first=map()
        for(i in listOf(3,8,9,7,6,11,7,0,3,7))pin(first,i)
        waitFor("final pin prepared"){pad.preparedPin==7}
        val frames=pad.frameCount
        Thread.sleep(165)
        assertEquals("map preview rendered a hidden frame",frames,pad.frameCount)
        tap("关闭")
        waitFor("return"){!pad.paused&&pad.frameCount>frames+3}
        assertEquals(origin,pad.pose)
        assertEquals(here.visited,pad.pet.visited)
        assertEquals(here.coins,pad.pet.coins)
        assertEquals(6,pad.pet.scene)
        val next=map(mapButton)
        pin(next,3)
        waitFor("empty garden preview"){pad.preparedPin==3}
        val empty=pad.previewTriangles
        val moment=now()-3_600_000L
        val grown=List(6){i->Crop(seeds[i%seeds.size].name,moment,moment)}
        runBlocking{repo.commit{it.copy(pet=it.pet.copy(plots=grown))}}
        waitFor("plant state"){pad.pet.plots==grown}
        tap("前往")
        waitFor("loaded farm"){pad.pet.scene==3&&pad.ready==3&&!pad.paused}
        val nowFull=pad.detailTriangles
        assertTrue("stale farm $empty -> $nowFull",nowFull>empty+200)
        assertTrue(pad.terrainHit)
        val populated=pad.pet
        val opened=map()
        pin(opened,8)
        waitFor("cached meadow"){pad.preparedPin==8}
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        Thread.sleep(335)
        val stowed=pad.frameCount
        Thread.sleep(382)
        assertEquals(stowed,pad.frameCount)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        // The activity resumes before its modal becomes the actual touch
        // target. Inspect the active, focused Android window, then wait for
        // the map & close icon to be laid out in consecutive frames.
        var stableSince=tick()
        var priorClose:Rect?=null
        waitFor("foreground travel sheet"){
            if(android.os.Build.VERSION.SDK_INT>=33)robot.clearCache()
            val active=robot.windows.firstOrNull{it.isActive&&it.isFocused}
            val root=active?.root
            val close=if(root!=null&&root.packageName==ctx.packageName&&root.refresh()&&
                bounds("花溪十二处旅行地图",root)!=null)bounds("关闭",root)else null
            if(close==null||close!=priorClose){stableSince=tick();priorClose=close}
            close!=null&&tick()-stableSince>=260&&scenario.state==androidx.lifecycle.Lifecycle.State.RESUMED
        }
        tap("关闭")
        waitFor("resume farm"){pad.pet.scene==3&&pad.ready==3&&!pad.paused&&pad.frameCount>stowed+3}
        assertEquals(populated.visited,pad.pet.visited)
        assertEquals(nowFull,pad.detailTriangles)
        assertEquals("",pad.issue);assertEquals(0,pad.glFaults)
        Log.i("RixuQA","pins cancel=ok fresh=$empty->$nowFull resume=${pad.detailTriangles}")
    }

    private fun approach(key:String){
        val (i,site)=pad.pet.spot(key)?:error(key)
        if(i!=pad.pet.scene)runBlocking{repo.commit{it.copy(pet=it.pet.visit(i))}}
        waitFor("loading $key"){pad.ready==i&&pad.pet.scene==i&&!pad.paused}
        pad.push("walk",site.x,site.z)
    }
    private fun play(key:String,name:String){
        approach(key)
        box("开始慢游");Thread.sleep(340);tap("开始慢游")
        val label=name+"游戏区"
        board=box(label);Thread.sleep(283)
        if(key=="wires"||key=="sail"){
            tap("暂停游戏")
            box("继续玩");Thread.sleep(245)
            val stamp=read{pad.board!!.time}
            Thread.sleep(425)
            assertEquals(stamp,read{pad.board!!.time},.0001f)
            tap("继续玩");board=box(label);Thread.sleep(90)
        }
        if(key=="sail"){
            scenario.moveToState(Lifecycle.State.CREATED)
            Thread.sleep(315);val stamp=read{pad.board!!.time};Thread.sleep(580)
            assertEquals(stamp,read{pad.board!!.time},.0001f)
            scenario.moveToState(Lifecycle.State.RESUMED)
            Thread.sleep(450)
            if(android.os.Build.VERSION.SDK_INT>=33)robot.clearCache()
            box("继续玩")
            assertEquals(stamp,read{pad.board!!.time},.0001f)
            tap("继续玩");board=box(label)
        }
        shot(key)
        val game=read{pad.board}?:error("board")
        val coin=pad.pet.coins
        val start=tick()
        var moves=0
        while(read{game.state==0}){
            if(tick()-start>37500||++moves>550){shot("failed");fail("$key ${game.goal()} $board $moves")}
            when(game){
                is WireRun->{
                    val j=read{game.tiles.indices.firstOrNull{game.tiles[it]!=game.solution[it]}}?:break
                    click(12f+(j%game.n+.5f)*336/game.n,12f+(j/game.n+.5f)*336/game.n)
                }
                is MineRun->{
                    if(read{game.time-game.lastDrop<.21f}){Thread.sleep(105);continue}
                    val j=read{game.best()}
                    click(40f+(j%6)*56,40f+(j/6)*56)
                }
                is ButterflyRun->{
                    val b=read{game.bugs.firstOrNull{it.sleep<=0f&&it.species==game.wanted}?.let{it.x to it.y}}
                    if(b!=null)click(b.first,b.second)else Thread.sleep(70)
                }
                is TeaRun->{
                    click(62f+112f*read{game.base},207f)
                    click(62f+112f*read{game.extra},264f)
                    onBoard(165f,325f)
                    waitFor("tea",3400){read{game.pouring&&game.amount>=game.target-2f}}
                    send(1);Thread.sleep(155)
                }
                is SailRun->{
                    val x=read{game.pieces.filter{it.live&&it.kind!=1&&it.y<game.y+5f}.maxByOrNull{it.y}?.x}
                    if(x!=null)onBoard(x,277f,if(pressed==0L)0 else 2)
                    Thread.sleep(54)
                }
                is CurlRun->{
                    waitFor("settled",6200){read{!game.gliding&&game.arrived<=0f||game.state!=0}}
                    if(read{game.state!=0})break
                    val (dx,dy)=read{
                        val d=hypot(game.cx-game.sx,game.cy-game.sy)
                        val size=sqrt(2*game.drag*d)/5/d
                        (game.sx-game.cx)*size to (game.sy-game.cy)*size
                    }
                    onBoard(game.sx,game.sy)
                    for(i in 1..5){Thread.sleep(34);onBoard(game.sx+dx*i/5,game.sy+dy*i/5,2)}
                    Thread.sleep(63);send(1);Thread.sleep(170)
                }
            }
        }
        if(pressed!=0L)send(1)
        assertEquals("$name ${game.goal()}",1,read{game.state})
        waitFor("record $name"){pad.pet.stat("完成"+name)==1}
        assertEquals(game.points,pad.pet.town.best[game.recordKey])
        assertEquals(coin+4+game.bonus,pad.pet.coins)
        tap("回到小镇")
        waitFor("close $key"){read{pad.board==null}&&!pad.paused}
        Log.i("RixuQA","touch $key points=${game.points} moves=$moves ms=${tick()-start} award=${pad.pet.coins-coin}")
    }
    private fun turn(sideways:Boolean){
        scenario.onActivity{
            it.requestedOrientation=if(sideways)android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        waitFor("rotate $sideways"){
            val surface=read{pad.targetWidth to pad.targetHeight}
            surface.first>0&&surface.second>0&&(surface.first>surface.second)==sideways&&
                (boardWidth()>boardHeight())==sideways
        }
        Thread.sleep(410)
        scenario.onActivity{assertSame("Keep the live session on rotation",pad,surface(it.window.decorView)!!.pad)}
    }
    @Test fun rotateInPlay(){
        var original=-1;scenario.onActivity{original=it.requestedOrientation}
        try{
            turn(false)
            val label=gameSpots.entries.first{it.value=="wires"}.key+"游戏区"
            approach("wires");box("开始慢游");Thread.sleep(385);tap("开始慢游")
            board=box(label);Thread.sleep(250)
            val game=read{pad.board as WireRun}
            val before=read{game.tiles.copyOf()}
            click(12f+168f/game.n,12f+168f/game.n)
            waitFor("rotated tile"){read{before[0]!=game.tiles[0]}}
            val saved=read{game.tiles.copyOf()}
            for(side in listOf(true,false,true)){
                turn(side)
                assertSame(game,read{pad.board})
                assertArrayEquals(saved,read{game.tiles})
                board=box(label)
                assertTrue("square: $board",abs(board.height()-board.width())<=3)
                shot(if(side)"wireWide"else"wirePortrait")
            }
            for(turn in 0..game.tiles.size*4){
                val j=read{game.tiles.indices.firstOrNull{game.tiles[it]!=game.solution[it]}}?:break
                if(read{game.state!=0})break
                click(12f+(j%game.n+.5f)*336/game.n,12f+(j/game.n+.5f)*336/game.n)
            }
            waitFor("single reward"){pad.pet.stat("完成"+gameSpots.entries.first{it.value=="wires"}.key)==1}
            tap("回到小镇")
            waitFor("3D resumes"){read{pad.board==null}&&!pad.paused}
            for(side in listOf(false,true,false)){
                turn(side);val first=pad.frameCount
                waitFor("frames after resize"){pad.frameCount>first+5&&pad.ready==6}
                shot(if(side)"townWide"else"townPortrait")
            }
            assertEquals("",pad.issue);assertEquals(0,pad.glFaults)
            Log.i("RixuQA","rotate preserved game, 1 award, 3D surface and controls")
        }finally{
            scenario.onActivity{it.requestedOrientation=original}
        }
    }
    @Test fun sixBoards(){
        for((name,key) in gameSpots)
            if(args.getString("board")?.split(",")?.contains(key)!=false)play(key,name)
        assertEquals("",pad.issue);assertEquals(0,pad.glFaults)
        if(args.getString("board")==null){
            val saved=runBlocking{repo.snapshot()}
            for(name in gameSpots.keys)assertEquals(1,saved.pet.stat("完成"+name))
        }
    }
    @Test fun threeWaters(){
        for((i,key) in listOf("fish","seaFish","iceFish").withIndex()){
            approach(key);box("抛竿");Thread.sleep(240);tap("抛竿")
            Thread.sleep(575);shot(key)
            val start=pad.pose
            send(0,boardWidth()*.26f,boardHeight()*.53f);Thread.sleep(45);send(1)
            Thread.sleep(170);assertEquals(start.x,pad.pose.x,.001f);assertEquals(start.z,pad.pose.z,.001f)
            box("咬钩了，快提竿！");tap("提竿")
            val a=box("按住收线，松开放线")
            repeat(3){
                Thread.sleep(400)
                if(bounds("按住收线，松开放线",robot.rootInActiveWindow)==null)return@repeat
                val r=bounds("按住收线，松开放线",robot.rootInActiveWindow)?:a
                send(0,r.exactCenterX(),r.exactCenterY());Thread.sleep(435);send(1)
                Thread.sleep(170)
            }
            box("钓到了！")
            waitFor("fish saved"){pad.pet.stat("钓鱼")==i+1}
            assertTrue((5*i until 5*i+5).any{pad.pet.count(species[it])>0})
            Thread.sleep(570);shot(key+"Caught")
            if(android.os.Build.VERSION.SDK_INT>=33)robot.clearCache()
            Log.i("RixuQA","fish $key caught=${pad.pet.stat("钓鱼")}")
            tap("收起鱼竿")
            waitFor("close fish"){pad.play==""&&!pad.paused}
        }
        assertEquals("",pad.issue);assertEquals(0,pad.glFaults)
    }
}
