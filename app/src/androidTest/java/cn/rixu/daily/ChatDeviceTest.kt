package cn.rixu.daily

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
class ChatDeviceTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val args=InstrumentationRegistry.getArguments()
    private val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    private val repo get()=ctx.repo
    private val chat get()=rule.activity.desk.board.agent.chat
    private val secure=mutableMapOf<String,ByteArray?>()
    private var prior:Book?=null
    private val packets=Collections.synchronizedList(mutableListOf<String>())
    private val token="fixture-private-no-use"
    private fun desk(f:Desk.()->Unit){rule.activityRule.scenario.onActivity{it.desk.f()};rule.waitForIdle()}
    private fun look(text:String):SemanticsNodeInteraction{
        try{rule.waitUntil(12000){rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()}}
        catch(e:Throwable){
            val v=chat.turns.lastOrNull()
            throw AssertionError("Missing $text, turns ${chat.turns.size} last ${v?.status} ${v?.failure} ${v?.text?.take(84)} review=${chat.review!=null} query=${chat.a.query}",e)
        }
        return rule.onAllNodesWithText(text).onFirst()
    }
    private fun tap(text:String){
        val it=look(text)
        if(hasAnyAncestor(hasScrollAction()).matches(it.fetchSemanticsNode())&&!it.isDisplayed())it.performScrollTo()
        rule.waitUntil(5000){it.isDisplayed()}
        it.assertIsDisplayed().assertIsEnabled().performClick()
        rule.waitForIdle()
    }
    private fun hit(label:String){
        val item=rule.onNodeWithContentDescription(label)
        rule.waitUntil(6500){runCatching{item.isDisplayed()&&item.assertIsEnabled().isDisplayed()}.getOrDefault(false)}
        item.performClick()
        rule.waitForIdle()
    }
    private fun ask(text:String){
        rule.onNodeWithContentDescription("输入消息").performTextReplacement(text)
        rule.waitForIdle()
        hit("发送")
    }
    private fun waitReply(){
        rule.waitUntil(15000){chat.turns.isNotEmpty()&&!chat.busy}
        rule.waitForIdle()
        val tail=chat.turns.last()
        assertTrue("Answer failed: ${tail.failure}, ${tail.info}",tail.finished&&tail.failure.isBlank())
    }
    // Render only these known test fixtures. No keys or real accounts are present.
    private fun shot(name:String){
        if(args.getString("studyShots")!="yes")return
        check(ctx.packageName.endsWith(".testbed"))
        rule.waitForIdle()
        Thread.sleep(170)
        val bitmap=rule.runOnUiThread{
            val root=rule.activity.window.decorView
            Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888).also{root.draw(Canvas(it))}
        }
        try{ctx.openFileOutput("talk_$name.png",0).use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}}finally{bitmap.recycle()}
    }
    @Before fun setUp(){
        check(ctx.packageName.endsWith(".testbed"))
        for(key in listOf(DIRECTORY_SLOT,CHAT_SLOT,PHOTO_SLOT,WORK_SLOT)){
            secure[key]=repo.vault.get(key);repo.vault.save(key,null)
        }
        prior=runBlocking{repo.snapshot()}
        runBlocking{repo.commit{Book(config=Preferences(shownIntro=true),diary=listOf(Entry(text="不许出现在请求里的日记")))}}
        desk{board.clear();tab("home")}
        hit("AI 工作助手")
        look("接入模型")
    }
    @After fun clean(){
        if(prior!=null){
            desk{board.clear();wire=modelWire;tab("home")}
            runBlocking{repo.commit{prior!!}}
            for((key,value)in secure)repo.vault.save(key,value)
        }
    }
    private fun model(handler:(String,Int)->MissionReply){
        val d=repo.vault.directory()
        val p=Provider(label="对话预演",root="https://fixture.invalid/v1",model="mock-office",key=token)
        repo.vault.publish(d,d.update(p,true,setOf(Purpose.WORK)))
        val fake=ModelWire(OkHttpClient.Builder().addInterceptor{chain->
            val req=chain.request()
            check(req.url.host=="fixture.invalid")
            val text=Buffer().also{req.body!!.writeTo(it)}.readUtf8()
            packets.add(text)
            val reply=handler(text,packets.size)
            val out=buildJsonObject{
                putJsonArray("choices"){add(buildJsonObject{put("message",jsonTurn("assistant",codec.encodeToString(reply)))})}
            }
            Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("ok")
                .body(out.toString().toResponseBody("application/json".toMediaType())).build()
        }.build())
        desk{wire=fake;externalReturn++}
        look("mock-office")
    }
    @Test fun localConversationAndRestoredText(){
        rule.onNodeWithText("看步骤").assertDoesNotExist()
        rule.onNodeWithText("模型规划").assertDoesNotExist()
        shot("01_home")
        ask("帮我算一下 80×12.5%");waitReply()
        assertTrue(chat.turns.single().text.endsWith("10"))
        ask("明天下午三点提醒我核对客户清单");waitReply()
        assertTrue(repo.books.value!!.tasks.isEmpty())
        shot("02_confirmation")
        tap("添加待办")
        rule.waitUntil(7000){repo.books.value!!.tasks.size==1}
        val saved=runBlocking{repo.reloadForTest()}.tasks.single()
        assertEquals(900,saved.minute);assertEquals("核对客户清单",saved.title)
        look("撤回")
        hit("更多");tap("保存这段对话");tap("保存")
        rule.waitUntil(8000){repo.books.value!!.conversations.isNotEmpty()}
        val book=runBlocking{repo.reloadForTest()}
        val record=book.conversations.single()
        assertEquals(2,record.lines.size)
        Archive.validate(book)
        desk{board.clear();tab("assistant")}
        hit("对话记录")
        rule.waitForIdle()
        tap(record.heading)
        rule.waitUntil(5000){chat.turns.size==2}
        assertTrue(chat.turns.all{it.restored&&it.run==null&&it.products.isEmpty()})
        assertEquals(1,repo.books.value!!.tasks.size)
        shot("03_history")
        hit("新对话")
        assertTrue(chat.turns.isEmpty())
        assertTrue(packets.isEmpty())
    }
    @Test fun previewWideTableThenMultiPagePdf(){
        val wide=(0..4).joinToString("\n"){row->(1..23).joinToString("\t"){col->if(row==0)"字段$col" else "第${row}条${col}项"}}
        val table="部门\t行数\t销售额\n"+(1..40).joinToString("\n"){"小组$it\t2\t$it.50"}
        model{_,n->when(n){
            1->MissionReply("这里是表格。",listOf(step(Move.DOCUMENT,"各组材料",wide,format="xlsx")))
            else->MissionReply("已按部门汇总。",listOf(step(Move.DOCUMENT,"部门汇总",table,format="pdf")))
        }}
        ask("生成各组材料的 Excel 表格");waitReply()
        tap("各组材料.xlsx")
        look("字段1")
        hit("下一组列")
        look("字段11")
        tap("第1条11项")
        look("第 2 行 · 第 11 列")
        tap("关闭")
        hit("下一组列")
        look("字段23")
        hit("关闭预览")
        ask("汇总后导出 PDF");waitReply()
        tap("部门汇总.pdf")
        look("PDF 预览")
        fun image(i:Int){
            rule.waitUntil(20000){rule.onAllNodesWithContentDescription("PDF 第 $i 页，可双击或双指缩放").fetchSemanticsNodes().size==1}
        }
        image(1)
        hit("下一页")
        image(2)
        tap("查看正文")
        look("正文内容")
        tap("查看排版")
        image(1)
        hit("关闭预览")
        assertEquals(2,chat.turns.size)
        assertTrue(chat.preview==null&&!chat.busy)
        assertEquals("assistant",rule.activity.desk.page.name)
    }
    @Test fun readThenWriteThenAmend(){
        model{_,n->when(n){
            1->MissionReply("周五前要核对新版价目表，确认后再把样张发给客户。")
            2->MissionReply("已经把两项工作按时间顺序写成了交接单。",listOf(
                step(Move.DOCUMENT,"客户交接单","# 周五前\n核对新版价目表。\n# 确认后\n将样张发给客户。",format="docx")))
            else->MissionReply("调整为周四交付，给你留了一天复核。",listOf(
                step(Move.DOCUMENT,"客户交接单（修订）","# 周四前\n复核价目表并提交样张。",format="docx")))
        }}
        val notes="周五前核对新版价目表。确认后把样张发给客户。"
        hit("更多附件");tap("粘贴长文字")
        rule.onAllNodes(hasSetTextAction()).onLast().performTextReplacement(notes)
        tap("放入对话")
        ask("说说我需要做什么");look("把材料发给模型？")
        assertTrue(packets.isEmpty())
        tap("返回修改")
        assertTrue(chat.turns.isEmpty())
        assertTrue(packets.isEmpty())
        hit("发送");tap("发送");waitReply()
        assertEquals(1,packets.size)
        assertTrue(notes in packets[0]&&token !in packets[0]&&"不许出现在请求里的日记" !in packets[0])
        ask("整理成一份 Word 交接单");waitReply()
        assertEquals(2,packets.size)
        assertTrue("说说我需要做什么" in packets[1]&&"周五前要核对" in packets[1])
        val file=chat.turns.last().products.single()
        assertEquals("客户交接单.docx",file.value.name)
        val body=file.value.inspect{file.fileInfo().readOffice(it)}
        assertTrue("核对新版价目表" in body.text)
        assertNull(file.saved);assertTrue(repo.books.value!!.tasks.isEmpty())
        shot("04_file")
        tap(file.value.name);look("编辑")
        hit("关闭预览")
        ask("截止改为周四，再做一版");waitReply()
        val changed=chat.turns.last().products.single()
        assertTrue("周四前" in changed.value.inspect{changed.fileInfo().readOffice(it)}.text)
        assertTrue("客户交接单" in packets.last()&&"将样张发给客户" in packets.last())
        assertTrue(repo.books.value!!.conversations.isEmpty())
        assertEquals("assistant",rule.activity.desk.page.name)
        shot("05_revised")
    }
    @Test fun cancelThenDoNotLeakNewContext(){
        val latch=CountDownLatch(1)
        try{
            model{_,n->if(n==1){latch.await(6,TimeUnit.SECONDS);MissionReply("迟到的回答")}else MissionReply("收到")}
            desk{board.agent.material="本轮有一份独有的原文"}
            ask("请读一下");tap("发送")
            rule.waitUntil(5000){packets.isNotEmpty()}
            hit("停止回复")
            latch.countDown()
            assertEquals("已停止",chat.turns.last().failure)
            val size="本轮有一份独有的原文".length
            hit("移除文字 · $size 字")
            ask("换个话题聊聊");waitReply()
            assertEquals(2,packets.size)
            assertFalse("独有的原文" in packets.last()||"请读一下" in packets.last())
            assertEquals("收到",chat.turns.last().text)
            assertTrue(chat.turns.first().text.isBlank())
        }finally{latch.countDown()}
    }


    private fun picker(label:String,ready:()->Boolean){
        android.util.Log.i("RixuQA","Chat picker "+label)
        val end=SystemClock.elapsedRealtime()+180000L
        while(SystemClock.elapsedRealtime()<end&&!ready())Thread.sleep(250)
        assertTrue(label,ready())
        rule.waitForIdle()
    }
    @Test fun systemPickReadMergeExportAndFollowUp(){
        Assume.assumeTrue(args.getString("chatFiles")=="yes")
        val desk=rule.activity.desk
        tap("添加文件")
        picker("Pick Rixu-Chat-Demo.csv"){desk.board.files.isNotEmpty()&&desk.working.isEmpty()}
        val file=desk.board.files.single()
        assertEquals("Rixu-Chat-Demo.csv",file.name)
        val before=ctx.input(Uri.parse(file.uri)).use{it.readBytes()}
        shot("06_uploaded")
        ask("帮我分析一下，谁的销售额最高，合计多少？");waitReply()
        val answer=chat.turns.last().text
        assertTrue(answer,"合计 477" in answer&&"最大 186" in answer&&"林晓" in answer&&"多余行有 1 行" in answer)
        assertTrue(chat.turns.last().products.isEmpty())
        shot("07_numbers")
        ask("合并表格并去重，然后分列统计，再打包所有成品");waitReply()
        val last=chat.turns.last()
        assertEquals(last.run!!.steps.joinToString{it.issue},3,last.products.size)
        val excel=last.products.first()
        val joined=excel.value.inspect{excel.fileInfo().readOffice(it)}
        assertEquals(5,joined.grids.single().rows.size)
        val stats=last.products[1]
        val sums=stats.value.inspect{stats.fileInfo().readOffice(it)}
        assertTrue(sums.text,"422" in sums.text&&"477" !in sums.text)
        val packed=last.products.last()
        packed.value.inspect{input->
            ZipInputStream(input).use{z->
                for(entry in last.products.take(2)){
                    assertEquals(entry.value.name,z.nextEntry.name)
                    assertArrayEquals(entry.value.inspect{it.readBytes()},z.readBytes())
                }
                assertNull(z.nextEntry)
            }
        }
        shot("08_export")
        tap("保存文件")
        picker("Create output in Download"){excel.saved!=null}
        assertArrayEquals(excel.value.inspect{it.readBytes()},ctx.input(excel.saved!!.uri).use{it.readBytes()})
        assertArrayEquals(before,ctx.input(Uri.parse(file.uri)).use{it.readBytes()})
        assertTrue(desk.board.files.single()==file)
        assertTrue(packets.isEmpty())
        shot("09_saved")
        ask("按组别汇总销售额");waitReply()
        val totals=chat.turns.last().text
        assertTrue(totals,"销售组  296" in totals&&"服务组  181" in totals)
        ask("那去掉重复的呢？");waitReply()
        val once=chat.turns.last().text
        assertTrue(once,"销售组  241" in once&&"120.5" in once)
        shot("10_compare")
        ask("给我一份 Excel");waitReply()
        val result=chat.turns.last().products.single()
        assertTrue(result.value.name,result.value.name.endsWith(".xlsx"))
        result.value.inspect{src->
            val rows=result.fileInfo().readOffice(src).grids.single().rows
            assertEquals(3,rows.size)
            assertEquals("241",rows[1][4])
            assertEquals("181",rows[2][4])
        }
        shot("11_group")
        ask("再转成 PDF");waitReply()
        val asPdf=chat.turns.last().products.single()
        assertTrue(asPdf.value.name,asPdf.value.name.endsWith(".pdf"))
        asPdf.value.inspect{src->
            val body=ctx.pdfWorkText(src).text
            assertTrue(body.take(200),"241" in body&&"181" in body&&"已把这次" !in body)
        }
        shot("12_pdf")
        desk{board.agent.chat.trimContext()}
        model{_,_->MissionReply("销售组的一笔记录重复，需要核对。")}
        ask("这份表有没有异常？");look("把材料发给模型？")
        assertTrue(packets.isEmpty())
        tap("发送");waitReply()
        val payload=packets.single()
        assertTrue(file.name in payload&&"林晓" in payload)
        assertFalse(file.uri in payload||token in payload||"content://" in payload)
        assertFalse("合计 477" in payload)
        assertEquals("assistant",desk.page.name)
        android.util.Log.i("RixuQA","Chat read, merge, linked stats, zip and SAF save passed; original unchanged, consent verified on simulated endpoint")
    }
}

