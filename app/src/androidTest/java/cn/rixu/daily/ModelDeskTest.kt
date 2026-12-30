package cn.rixu.daily

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.util.Collections

@RunWith(AndroidJUnit4::class)
class ModelDeskTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private lateinit var prior:Book
    private lateinit var r:Repo
    private val token="mock-stays-device-only"
    private val saves=mutableMapOf<String,ByteArray?>()
    private val wireLog=Collections.synchronizedList(mutableListOf<String>())
    private val mock=ModelWire(OkHttpClient.Builder().addInterceptor{chain->
        val req=chain.request()
        val raw=Buffer().also{req.body?.writeTo(it)}.readUtf8()
        wireLog.add(raw)
        val out=if(req.method=="GET")"""{"data":[{"id":"mockmodel"}]}""" else
            """{"choices":[{"message":{"role":"assistant","content":"模拟讲解 ${wireLog.size}"}}]}"""
        Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("local")
            .body(out.toResponseBody("application/json".toMediaType())).build()
    }.build())
    private fun desk(op:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.op()}
        rule.waitForIdle()
    }
    private fun shown(t:String){
        rule.waitUntil(8000){rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()}
    }
    private fun tap(t:String){
        shown(t)
        val item=rule.onAllNodesWithText(t).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(item.fetchSemanticsNode()))item.performScrollTo()
        item.assertIsDisplayed().performClick()
    }
    @Before fun setup(){
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        for(key in listOf(DIRECTORY_SLOT,CHAT_SLOT,PHOTO_SLOT,WORK_SLOT)){
            saves[key]=r.vault.get(key);r.vault.save(key,null)
        }
        val b=Book(attempts=listOf(Attempt(id="review",question="q1",mark=1,correct=false,seconds=56)),
            config=Preferences(shownIntro=true),diary=listOf(Entry(text="私密日记ABC")))
        runBlocking{r.commit{b}}
        desk{tab("home");wire=mock}
    }
    @After fun restore(){
        if(::prior.isInitialized){
            desk{tab("home");wire=modelWire}
            for((key,value) in saves)r.vault.save(key,value)
            runBlocking{r.commit{prior}}
        }
    }
    @Test fun workCaptureMakesOneMaskedImageRequestAndNothingElse(){
        val v=r.vault
        val raw=android.graphics.Bitmap.createBitmap(420,600,android.graphics.Bitmap.Config.ARGB_8888)
        raw.eraseColor(android.graphics.Color.RED)
        val brush=android.graphics.Paint().apply{color=android.graphics.Color.rgb(10,190,40)}
        android.graphics.Canvas(raw).drawRect(102f,117f,318f,483f,brush)
        val old=v.directory()
        val p=Provider(label="截图演练",root="https://local.example/v1",model="image-mock",key=token,images=true)
        v.publish(old,old.update(p,true,setOf(Purpose.CAPTURE)))
        assertNull(v.link(PHOTO_SLOT));assertNull(v.link(WORK_SLOT))
        desk{
            tab("assistant");board.agent.query="不要发送这句话"
            open("captureText")
            capture=WorkCapture(raw).apply{x=.25f..0.75f;y=.2f..0.8f}
        }
        tap("识别选中区域")
        shown("发送选中区域？")
        assertTrue(wireLog.isEmpty())
        tap("发送识别")
        shown("作为文字材料");tap("作为文字材料")
        val packet=wireLog.single()
        assertFalse(packet.contains(token));assertFalse(packet.contains("私密日记"));assertFalse(packet.contains("不要发送这句话"))
        assertTrue(packet.contains("image-mock"))
        val data=packet.substringAfter("data:image/jpeg;base64,").substringBefore('"')
        val bytes=android.util.Base64.decode(data,android.util.Base64.DEFAULT)
        val result=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.size)
        assertEquals(210,result.width);assertEquals(360,result.height)
        for(x in 0 until result.width)for(y in 0 until result.height){
            val pix=result.getPixel(x,y)
            assertTrue(android.graphics.Color.green(pix)>173)
            assertTrue(android.graphics.Color.red(pix)<32)
        }
        desk{
            assertEquals("模拟讲解 1",board.agent.material);assertEquals("不要发送这句话",board.agent.query)
            assertTrue(board.agent.history.isEmpty())
            assertNull(capture)
        }
        raw.recycle();result.recycle()
    }
    @Test fun launchFromQuickAccessKeepsPlanningDraft(){
        desk{
            board.agent.query="计算明天的空档"
            ring(app.workIntent())
        }
        shown("工作助手")
        desk{assertEquals("assistant",page.name);assertEquals("计算明天的空档",board.agent.query)}
        val launch=android.content.ComponentName(rule.activity,QuickWork::class.java)
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE",rule.activity.packageManager.getServiceInfo(launch,0).permission)
    }
    @Test fun migrationDoesNotStoreCredentialsInBookOrCleartext(){
        val v=r.vault
        val legacy=ApiLink("https://alpha.example/v1","mockmodel",token,history=true)
        v.saveLink(CHAT_SLOT,legacy)
        v.saveLink(WORK_SLOT,legacy.copy(enabled=false))
        v.saveLink(PHOTO_SLOT,legacy.copy(session=uid()))
        val d=v.directory()
        assertEquals(1,d.items.size)
        assertEquals(legacy.session,v.link(CHAT_SLOT)?.session)
        assertNull(v.link(QUIZ_SLOT));assertNull(v.link(WORK_SLOT))
        assertEquals(token,v.link(PHOTO_SLOT)!!.key)
        assertTrue(legacyServices.none{v.contains(it.slot)})
        assertEquals(d,v.directory())
        val next=d.choose(Purpose.QUIZ,Assignment())
        v.publish(d,next)
        assertTrue(runCatching{v.publish(d,d)}.exceptionOrNull() is UserIssue)
        assertFalse(token in rule.activity.getSharedPreferences("seals",Context.MODE_PRIVATE).all.values.joinToString())
        assertFalse(token in codec.encodeToString(runBlocking{r.reloadForTest()}))
        desk{open("models")}
        shown("模型与服务");tap("英语答疑");tap("启用在线服务");tap("保存分配")
        rule.waitUntil(6000){v.link(SENTENCE_SLOT)!=null}
        assertEquals(token,v.link(SENTENCE_SLOT)!!.key)
        assertTrue(wireLog.isEmpty())
    }
    @Test fun askAndFollowUpFromReviewWithoutExternalTraffic(){
        val v=r.vault
        val p=Provider(label="本地拦截测试",root="https://alpha.example/v1",model="mockmodel",key=token)
        val empty=v.directory()
        v.publish(empty,empty.update(p,true,setOf(Purpose.QUIZ)))
        desk{open("explain","review")}
        tap("问 AI · 讲讲这道题");tap("换个解法")
        assertTrue(wireLog.isEmpty())
        tap("发送问题");shown("模拟讲解 1")
        tap("举一反三");tap("继续追问");shown("模拟讲解 2")
        assertEquals(2,wireLog.size)
        assertTrue("模拟讲解 1" in wireLog[1])
        assertTrue(wireLog.all{"我的选择 B" in it&&"参考答案" in it&&"私密日记ABC" !in it&&token !in it})
        tap("存入速记")
        rule.waitUntil(6000){r.books.value!!.notes.isNotEmpty()}
        assertTrue("模拟讲解 1" in r.books.value!!.notes.first().body)
        tap("清空这次对话")
        rule.onNodeWithText("模拟讲解 1").assertDoesNotExist()
    }
}
