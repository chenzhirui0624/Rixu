package cn.rixu.daily

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.view.View
import android.view.ViewGroup
import android.graphics.Bitmap
import android.util.Log
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TownFlowTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private lateinit var r:Repo
    private lateinit var prior:Book
    private val itest=InstrumentationRegistry.getInstrumentation()
    private fun wait(label:String,cond:()->Boolean){
        try{rule.waitUntil(19000){cond()}}catch(t:Throwable){
            val current=r.books.value?.pet
            Log.e("RixuTown","$label scene="+current?.scene+" pages="+current?.town?.walks+" last="+current?.town?.photos?.firstOrNull()?.let{"${it.place},${it.guest}"})
            runCatching{rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach{n->
                Log.e("RixuTown","clickable "+n.boundsInWindow+" "+n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text){ emptyList() }.joinToString().take(60))
            }}
            shot("failed")
            throw t
        }
    }
    private fun appear(text:String){
        wait("wait $text"){rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()}
    }
    private fun tap(value:String){
        appear(value)
        val item=rule.onAllNodesWithText(value).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(item.fetchSemanticsNode()))item.performScrollTo()
        // The sheet enters a second Android window. On API 26 its semantics
        // can become visible a frame before that window receives touch events.
        rule.waitForIdle()
        Thread.sleep(90)
        val at=item.assertIsDisplayed().fetchSemanticsNode().boundsInWindow
        item.performClick()
        Log.i("RixuTown","tap "+value+" at "+at)
    }
    private fun shot(tag:String){
        if(tag!="failed"&&InstrumentationRegistry.getArguments().getString("gallery")!="yes")return
        rule.waitForIdle();Thread.sleep(440)
        val ctx=itest.targetContext
        val image=itest.uiAutomation.takeScreenshot()?:return
        ctx.openFileOutput("ui_$tag.png",0).use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
        image.recycle()
    }
    private fun find(v:View):GardenSurface?{
        if(v is GardenSurface)return v
        if(v is ViewGroup)for(i in 0 until v.childCount)find(v.getChildAt(i))?.let{return it}
        return null
    }
    private fun pad():Controls{
        var view:GardenSurface?=null
        wait("render surface"){rule.activityRule.scenario.onActivity{view=find(it.window.decorView)};view!=null}
        return view!!.pad
    }
    private fun enter(p:Pet=Pet()){
        runBlocking{r.commit{Book(config=Preferences(shownIntro=true),pet=p)}}
        rule.activityRule.scenario.onActivity{it.desk.open("world")}
        val controls=pad()
        wait("first frame"){controls.ready==p.scene||controls.issue!=""}
        assertEquals("",controls.issue)
    }
    @Before fun start(){
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        check(rule.activity.packageName.endsWith(".testbed"))
    }
    @After fun stop(){
        if(!::prior.isInitialized)return
        rule.activityRule.scenario.onActivity{it.desk.back()}
        rule.waitForIdle()
        runBlocking{r.commit{prior}}
    }
    @Test fun routeWhenParentStillShowsThePreviousScene(){
        // Simulate a sheet returning before the surrounding screen receives a
        // new snapshot. Never let that old title block the route to a friend.
        val before=runBlocking{r.commit{Book(config=Preferences(shownIntro=true),pet=Pet())}}
        rule.activityRule.scenario.onActivity{a->
            a.setContent{
                PaperTheme(false,false){
                    CompositionLocalProvider(appLocal provides a.desk,dataLocal provides before){
                        World()
                    }
                }
            }
        }
        try{
            val controls=pad()
            wait("old root ready"){controls.ready==0}
            tap("花溪小院");appear("花溪全图")
            tap("查看任务地点");tap("出发")
            wait("first destination"){controls.ready==6}
            tap("一个想回家的人")
            wait("question answered"){r.books.value?.pet?.town?.answers?.get("0/0")==0}
            rule.onNodeWithContentDescription("关闭").performClick()
            appear("风铃广场")
            assertEquals(0,before.pet.scene)
            assertEquals(6,controls.pose.area)
            assertEquals(0,controls.glFaults)
            Log.i("RixuQA","old parent scene=0, visible title and conversation scene=6, first answer recorded")
        }finally{
            rule.activityRule.scenario.onActivity{a->a.setContent{Root(a,a.desk)}}
            rule.waitForIdle()
        }
    }
    @Test fun letterWalkMapAndDelivery(){
        enter()
        tap("花溪小院");appear("花溪全图")
        shot("map")
        tap("查看任务地点");appear("出发")
        shot("local")
        tap("出发")
        tap("一个想回家的人")
        wait("first conversation"){r.books.value?.pet?.town?.answers?.get("0/0")==0}
        shot("letter")
        rule.onNodeWithContentDescription("关闭").performClick()
        tap("一封蜡封信");tap("领取奖励")
        wait("first reward"){r.books.value?.pet?.town?.story==1}
        tap("邮差的早餐")
        wait("apple collected"){r.books.value?.pet?.count("苹果")==1}
        tap("邮差的早餐");tap("交付并领奖")
        wait("apple delivered"){r.books.value?.pet?.town?.story==2}
        assertEquals(0,r.books.value!!.pet.count("苹果"))
        tap("褪色的邮戳")
        wait("stamp"){6 in r.books.value!!.pet.town.stamps}
        tap("褪色的邮戳");tap("领取奖励")
        tap("试亮第一盏灯")
        tap("开始慢游")
        appear("帮我转一格")
        shot("wire")
        repeat(10){
            val hint=rule.onAllNodesWithText("帮我转一格")
            if(hint.fetchSemanticsNodes().isNotEmpty())hint.onFirst().performClick()
        }
        tap("回到小镇")
        wait("one win only"){r.books.value!!.pet.stat("完成风灯连线")==1}
        val disk=runBlocking{r.reloadForTest()}.pet
        assertEquals(3,disk.town.story)
        assertEquals(1,disk.stat("完成风灯连线"))
        assertTrue("邮票胸针" in disk.unlocked)
        assertEquals(0,disk.town.answers["0/0"])
        assertTrue(disk.coins>30)
    }
    @Test fun stallsClothesLettersAndStamps(){
        var p=Pet(coins=500).inc("苹果",4).inc("木枝",4).inc("贝壳",3).visit(7)
        p=p.greet(1).talk(1,0,0).withBond(1,22).invite(1)
        enter(p)
        tap("小屋");tap("小镇信箱");tap("收下水手领巾和 6 枚铜币")
        wait("letter saved"){"friend1" in r.books.value!!.pet.town.letters}
        tap("去衣柜看看");tap("水手领巾")
        wait("accessory"){r.books.value!!.pet.town.neck=="水手领巾"}
        tap("回去看看")
        tap("小屋");tap("集市订单");tap("交付材料")
        wait("apple charged"){r.books.value!!.pet.stat("交货")==1}
        assertEquals(3,r.books.value!!.pet.count("苹果"))
        tap("经营摊位")
        rule.onNodeWithContentDescription("返回上一页").performClick()
        tap("工具升级")
        tap("用 8 枚铜币和材料升级")
        wait("tool saved"){r.books.value!!.pet.skill("花洒")==1}
        assertEquals(3,r.books.value!!.pet.count("木枝"))
        rule.onNodeWithContentDescription("关闭").performClick()
        tap("小屋");tap("旅行图鉴");tap("蝴蝶");tap("鱼册");tap("材料")
        rule.onNodeWithContentDescription("关闭").performClick()
        tap("小屋");tap("菜园总览");tap("播种 4 块");tap("浇水 4 块")
        wait("four crops"){r.books.value!!.pet.plots.count{it.water>0L}==4}
        val after=runBlocking{r.reloadForTest()}.pet
        assertEquals(1,after.stat("交货"));assertEquals(1,after.skill("花洒"));assertEquals(1,after.town.buddy)
        assertEquals("水手领巾",after.town.neck)
        assertEquals(4,after.plots.count{it.water>0L})
    }
    @Test fun sixResidentConversations(){
        val wide=InstrumentationRegistry.getArguments().getString("wide")=="yes"
        val start=if(wide)android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        val orig=rule.activity.requestedOrientation
        try{
            rule.activityRule.scenario.onActivity{it.requestedOrientation=start}
            Thread.sleep(620)
            var player=Pet()
            for(n in locals)player=player.inc(n.gifts[0],2)
            enter(player.visit(6))
            val controls=pad()
            for(i in locals.indices){
                val a=i+6
                if(i>0)runBlocking{r.commit{it.copy(pet=it.pet.visit(a))}}
                wait("area $a"){controls.ready==a&&!controls.paused}
                val local=sites[a].first{it.key=="local$i"}
                controls.push("walk",local.x,local.z)
                val chat=locals[i].talks.first()
                val first=if(i%2==0)chat.left else chat.right
                appear(first)
                wait("greet $i"){controls.pet.affinity(i)==2}
                Thread.sleep(740);shot(if(wide)"wide$i"else"pal$i")
                tap(first)
                wait("answer $i"){controls.pet.town.answers["$i/0"]==i%2}
                wait("affinity $i"){controls.pet.affinity(i)==6}
                tap("送礼物");tap("送一份")
                wait("gift $i"){controls.pet.affinity(i)==12}
                if(i==0){
                    shot("presents");tap("心愿");appear("少一枚邮票");shot("quests")
                    tap("同行");appear("邀请阿棕同行");shot("journeys")
                }
                rule.onNodeWithContentDescription("关闭").performClick()
                wait("back to play"){controls.conversation==-1}
                Log.i("RixuQA","talk id=$i area=$a affinity=${controls.pet.affinity(i)}")
            }
            assertEquals(0,controls.glFaults)
            assertEquals(6,runBlocking{r.reloadForTest().pet.town.answers.size})
        }finally{
            rule.activityRule.scenario.onActivity{it.requestedOrientation=orig}
        }
    }
    // These windows contain a SurfaceView and a separate modal sheet. Send
    // real down/up input to the *focused* Android window so the GPU and the
    // system transition use the same clock as the test. No repeat on miss.
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class,androidx.compose.ui.ExperimentalComposeUiApi::class)
    private fun devicePress(label:String,description:Boolean=false){
        val item=if(description)rule.onNodeWithContentDescription(label) else rule.onAllNodesWithText(label).onFirst()
        val robot=itest.uiAutomation
        if(!description){
            appear(label)
            if(hasAnyAncestor(hasScrollAction()).matches(item.fetchSemanticsNode()))item.performScrollTo()
        }
        rule.waitForIdle()
        item.assertIsDisplayed().assertIsEnabled()
        // The Android 8 accessibility cache can retain the old modal after
        // the sheet changes height. Use the live layout of the matching
        // Compose view, including its dialog's on-screen origin and clipping.
        fun bounds():android.graphics.Rect?{
            val node=item.fetchSemanticsNode()
            return rule.runOnUiThread {
                val owner=(node.root as? androidx.compose.ui.platform.ViewRootForTest)?.view
                    ?:return@runOnUiThread null
                if(!owner.isAttachedToWindow||!owner.isShown||!owner.hasWindowFocus())return@runOnUiThread null
                val b=node.boundsInRoot
                val xy=IntArray(2)
                owner.getLocationOnScreen(xy)
                val rect=android.graphics.Rect(b.left.toInt(),b.top.toInt(),b.right.toInt(),b.bottom.toInt())
                val live=android.graphics.Rect()
                if(rect.isEmpty||!owner.getLocalVisibleRect(live)||!rect.intersect(live))return@runOnUiThread null
                rect.offset(xy[0],xy[1]);rect
            }
        }
        fun time()=android.os.SystemClock.uptimeMillis()
        val start=time()
        var previous:android.graphics.Rect?=null
        var stable=start
        val target:android.graphics.Rect
        while(true){
            val current=bounds()
            if(current!=previous){previous=current;stable=time()}
            if(current!=null&&time()-stable>105){target=current;break}
            if(time()-start>5500){shot("failed");fail("No stable control $label")}
            Thread.sleep(35)
        }
        val down=time()
        for(action in 0..1){
            val e=android.view.MotionEvent.obtain(down,time(),action,target.exactCenterX(),target.exactCenterY(),0)
            e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
            try{assertTrue(robot.injectInputEvent(e,true))}finally{e.recycle()}
            if(action==0)Thread.sleep(65)
        }
        Log.i("RixuTown","single device tap $label $target")
    }
    @Test fun eachCompanionInPhotographs(){
        enter(Pet().withBond(0,10).invite(0).visit(6))
        val controls=pad()
        val ctx=itest.targetContext
        fun frame(spot:Int,guest:Int){
            devicePress("家园相机",true)
            wait("compose shot $spot $guest"){
                controls.ready==spot&&controls.photograph&&controls.photoScene==spot&&controls.inFrame==guest
            }
            rule.waitForIdle()
            Thread.sleep(685)
            val old=controls.pet.town.photos.size
            devicePress("按下快门",true)
            wait("write shot $spot $guest"){controls.pet.town.photos.size==old+1}
            appear("再拍一张")
            rule.waitForIdle()
            Thread.sleep(182)
            val shot=controls.pet.town.photos.first()
            assertEquals(spot,shot.place);assertEquals(guest,shot.guest)
            if(InstrumentationRegistry.getArguments().getString("gallery")=="yes"){
                ctx.openFileOutput("pair_${guest}_$spot.jpg",0).use{out->r.files.read(shot.image).use{it.copyTo(out)}}
            }
        }
        fun close(){
            appear("再拍一张")
            devicePress("关闭",true)
            wait("return to world"){!controls.photograph&&!controls.paused}
            rule.waitForIdle()
        }
        frame(6,-1);close()
        assertEquals(0,controls.pet.town.pages(0))
        for(i in locals.indices){
            for((j,page) in walkBooks[i].withIndex()){
                runBlocking{r.commit{it.copy(pet=it.pet.withBond(i,10).invite(i).visit(page.place))}}
                wait("arrive $i $j"){controls.ready==page.place&&controls.pet.scene==page.place&&!controls.paused}
                frame(page.place,i)
                appear(page.question)
                val choice=(i+j)%2
                devicePress(page.choice(choice))
                wait("commit $i $j"){r.books.value?.pet?.town?.walks?.get("$i/$j")==choice}
                appear(page.reply(choice))
                rule.onAllNodesWithText(page.choice(choice)).assertCountEquals(0)
                wait("mark $i $j"){controls.pet.town.pages(i)==j+1}
                close()
            }
            Log.i("RixuQA","friend $i: 3 camera stops, 3 replies")
        }
        val full=runBlocking{r.reloadForTest()}
        assertEquals(19,full.pet.town.photos.size)
        assertEquals(18,full.pet.town.walks.size)
        for(i in locals.indices)for(j in 0..2)
            assertEquals("saved answer $i/$j",(i+j)%2,full.pet.town.walks["$i/$j"])
        assertEquals(0,controls.glFaults)
        Archive.validate(full)
    }
    @Test fun postcardsToDiaryAndTransfer(){
        val i=0
        enter(Pet().withBond(i,10).invite(i))
        val pad=pad()
        val desk=rule.activity.desk
        val synthetic=InstrumentationRegistry.getArguments().getString("synthetic")=="yes"
        fun photoKey(value:String){
            if(synthetic)rule.onNodeWithContentDescription(value).performClick() else devicePress(value,true)
        }
        fun choice(value:String){if(synthetic)tap(value)else devicePress(value)}
        photoKey("家园相机")
        for((j,stop) in walkBooks[i].withIndex()){
            wait("camera ready $j"){pad.photograph&&pad.ready==stop.place&&pad.photoScene==stop.place&&pad.pet.scene==stop.place&&pad.inFrame==i}
            rule.waitForIdle();Thread.sleep(780)
            shot("lens$j")
            photoKey("按下快门")
            wait("photo saved"){
                desk.snacks.currentSnackbarData?.visuals?.message?.let{fail("Camera: $it")}
                r.books.value!!.pet.town.photos.size==j+1
            }
            appear(stop.question)
            rule.waitForIdle();Thread.sleep(182)
            shot("card$j")
            choice(stop.choice(j%2))
            wait("signed"){r.books.value!!.pet.town.pages(0)==j+1}
            appear(stop.reply(j%2))
            if(j==0){
                choice("放入今日日记")
                wait("in diary"){r.books.value!!.dayEntry(dayNow())?.files?.size==1}
            }
            if(j<2)choice("下一站  "+places[walkBooks[0][j+1].place].name)
        }
        choice("花溪相册")
        appear("相册  3");shot("myPhotos")
        choice("同行手记  3/18")
        choice(walkNames[0])
        appear(walkBooks[0][2].reply(0))
        shot("myTrip")
        val a=runBlocking{r.reloadForTest()}
        assertEquals(3,a.media().size)
        val refs=a.pet.town.photos
        assertEquals(refs.last().image,a.diary.single().files.single())
        val ctx=itest.targetContext
        for((j,c)in refs.withIndex()){
            assertTrue(r.files.contains(c.image))
            val jpg=r.files.read(c.image).use{it.readBytes()}
            assertEquals(c.image.sha,jpg.sha())
            val raw=android.graphics.BitmapFactory.decodeByteArray(jpg,0,jpg.size)
            val w=raw.width;val h=raw.height
            assertTrue("$w x $h",minOf(w,h)>=300)
            val colors=HashSet<Int>()
            for(x in 0 until w step 20)for(y in 0 until h step 20)colors.add(raw.getPixel(x,y))
            raw.recycle()
            assertTrue("blank frame",colors.size>60)
            if(InstrumentationRegistry.getArguments().getString("gallery")=="yes")
                ctx.openFileOutput("print_$j.jpg",0).use{it.write(jpg)}
        }
        val bytes=ByteArrayOutputStream()
        Archive.derive("gallery-demo-abc").use{k->Archive.save(bytes,a,r.files,k)}
        val stage=java.io.File(ctx.cacheDir,"stage-"+uid()).apply{mkdirs()}
        try{
            val b=Archive.read(bytes.toByteArray().inputStream(),r.files,stage,password="gallery-demo-abc").first
            assertEquals(a,b)
            for(m in b.media())assertTrue(java.io.File(stage,m.sha).length()>m.bytes)
            val after=b.copy(pet=b.pet.removePhoto(refs.last().id))
            assertEquals(3,after.media().size)
            assertEquals(2,after.pet.town.photos.size)
            assertEquals(3,after.pet.town.walks.size)
            Log.i("RixuQA","gallery backed up ${b.media().size} photos, ${bytes.size()} archive bytes, ${b.pet.town.walks.size} stops")
        }finally{stage.deleteRecursively()}
    }
    @Test fun newSaveEncryptedAndBackAgain(){
        var p=Pet(coins=390).visit(7).takeStamp(7).recordFish(9,56).inc("木枝").upgrade("花洒",0)
        p=p.inc("苹果",3).doGig(0).greet(0).talk(0,0,1).claim("story:0").claim("story:1").withBond(0,27).invite(0).memento(0)
        p=p.recognise("小喷泉").placeDecor(1,"小喷泉").completeGame("橘帆送信",417,false,mapOf("海玻璃" to 2))
        p=p.copy(town=p.town.copy(neck="邮差挎包",seen=p.town.seen+butterflies.take(4)))
        val source=Book(pet=p,diary=listOf(Entry(text="换机存档")),config=Preferences(lightMode=3,calmPlay=false),tasks=listOf(Task(title="拿到月光鳐")))
        val bytes=ByteArrayOutputStream()
        Archive.derive("fixture-only_12").use{k->Archive.save(bytes,source,r.files,k)}
        val pending=Archive.read(bytes.toByteArray().inputStream(),r.files,null,password="fixture-only_12").first
        assertEquals(source,pending)
        runBlocking{
            r.commit{pending}
            assertEquals(pending,r.reloadForTest())
        }
        val broken=source.copy(pet=p.copy(town=p.town.copy(orders=listOf(1,1,0))))
        assertTrue(runCatching{Archive.validate(broken)}.isFailure)
        assertEquals(source,runBlocking{r.snapshot()})
    }
}

