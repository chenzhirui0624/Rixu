package cn.rixu.daily

import org.junit.Assert.*
import org.junit.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.mockwebserver.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.util.concurrent.TimeUnit

class NetworkTest {
    private val server=MockWebServer()
    private lateinit var api:ModelWire
    private lateinit var cfg:ApiLink
    private val key="local-test-key-only"
    private val answer="""[{"name":"米饭","grams":150,"kcalPer100g":130},{"name":"黄瓜","grams":80,"kcalPer100g":15}]"""
    @Before fun setup(){
        val cert=HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serve=HandshakeCertificates.Builder().heldCertificate(cert).build()
        val trust=HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server.useHttps(serve.sslSocketFactory(),false);server.start()
        api=ModelWire(OkHttpClient.Builder().sslSocketFactory(trust.sslSocketFactory(),trust.trustManager).build())
        cfg=ApiLink(server.url("/v1").toString(),"demo",key,history=true)
    }
    @After fun done(){server.shutdown()}
    private fun respond(content:String)=MockResponse().setBody(buildJsonObject{
        putJsonArray("choices"){add(buildJsonObject{put("message",jsonTurn("assistant",content))})}
    }.toString())
    @Test fun coachOnlySendsReviewedFieldsAndAcceptsFollowUps()=runBlocking{
        val request=Writing("sample","标题","对策",20,350,"根据A提出建议",listOf("材料A","材料B"),listOf("部分可行"),"示例").teach("私人作文")
        server.enqueue(MockResponse().setBody("""{"data":[{"id":"pro"},{"id":"lite"},{"id":"pro"},{"id":"a b"}]}"""))
        assertEquals(listOf("lite","pro"),api.available(cfg))
        assertEquals("/v1/models",server.takeRequest().path)
        server.enqueue(respond("选择依据"))
        assertEquals("选择依据",api.tutor(cfg,request,false,emptyList(),"这个要点在哪里？"))
        val data=server.takeRequest().body.readUtf8()
        assertTrue("这个要点在哪里" in data&&"材料A" in data&&"材料B" in data)
        assertFalse("私人作文" in data||"tools" in data||key in data)
        server.enqueue(respond("先写第二段"))
        val last=listOf(LessonTurn("这个要点在哪里？","选择依据"))
        assertEquals("先写第二段",api.tutor(cfg,request,true,last,"怎么改？"))
        val again=server.takeRequest().body.readUtf8()
        assertTrue("这个要点" in again&&"选择依据" in again&&"怎么改" in again&&"私人作文" in again)
        assertTrue(runCatching{api.tutor(cfg,request,false,last,key)}.exceptionOrNull() is UserIssue)
        assertEquals(3,server.requestCount)
    }
    @Test fun chatAndPhotoSendOnlyWhatWeExpect()=runBlocking{
        server.enqueue(MockResponse().setBody("""{"data":[{"id":"demo"}]}"""))
        assertTrue(api.test(cfg).contains("连接成功"))
        val get=server.takeRequest()
        assertEquals("GET",get.method)
        assertEquals("/v1/models",get.path)
        assertEquals(0L,get.bodySize)
        val hidden="PRIVATE_DIARY_X"
        val b=Book(diary=listOf(Entry(text=hidden)),messages=listOf(
            Chat(role="user",text="LOCAL"),Chat(role="assistant",text="DIFFERENT",mode="irrelevant"),
            Chat(role="user",text="今天好",mode=cfg.session),Chat(role="assistant",text="晚上好",mode=cfg.session)))
        server.enqueue(respond("小猫在窗边等你。"))
        assertEquals("小猫在窗边等你。",api.chat(cfg,b.pet.name,b.messages,"今天去哪？"))
        val chat=server.takeRequest()
        assertEquals("POST",chat.method)
        assertEquals("/v1/chat/completions",chat.path)
        assertEquals("Bearer "+key,chat.getHeader("Authorization"))
        val raw=chat.body.readUtf8()
        assertTrue(listOf("今天好","晚上好","今天去哪？",b.pet.name).all{it in raw})
        assertFalse(listOf(hidden,"LOCAL","DIFFERENT",key,"image_url").any{it in raw})
        assertEquals(2,textMessages(cfg.copy(history=false),b.pet.name,b.messages,"test").size)
        assertEquals(2,textMessages(cfg,b.pet.name,b.messages+Chat(role="user",text="local"),"test").size)
        server.enqueue(respond(answer))
        val rows=api.scan(cfg,"/9jAAA==")
        assertEquals(207.0,rows.sumOf{it.kcal()},.001)
        val req=server.takeRequest()
        val payload=req.body.readUtf8()
        val blocks=Json.parseToJsonElement(payload).jsonObject["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonArray
        assertEquals(2,blocks.size)
        assertEquals("data:image/jpeg;base64,/9jAAA==",blocks.last().jsonObject.getValue("image_url").jsonObject.getValue("url").jsonPrimitive.content)
        assertFalse(listOf(key,"今天好","晚上好",b.pet.name,hidden,"EXIF","LOCAL","DIFFERENT").any{it in payload})
        assertTrue(req.getHeader("Authorization")=="Bearer "+key)
    }
    @Test fun rejectsUnexpectedPhoto(){
        val bad=listOf("no food","{}", "[]",answer.replace("150","-1"),answer.replace("130","9780"),answer.replace("130","NaN"),
            answer.replace("grams","gram"),answer.replace("米饭","https://bad.invalid"),"[$answer]")
        for(item in bad)assertThrows(UserIssue::class.java){recommendations(item)}
        assertEquals(2,recommendations("\u0060\u0060\u0060json\n"+answer+"\n\u0060\u0060\u0060").size)
    }
    @Test fun endpointAndRedirect()=runBlocking{
        listOf("http://a.test","https://a.test/u?q=1","https://abc:@host.test/","https://a.test#x",
            "https://user:pass@a.test","https://a.test/../v1","https://","file:///tmp/x").forEach{
            assertThrows(UserIssue::class.java){baseUrl(it)}
        }
        assertEquals(DSHOST,baseUrl(DSHOST+"/chat/completions/"))
        assertEquals("https://aa.test/v1",baseUrl("https://aa.test/v1/"))
        assertFalse(cfg.toString().contains(key))
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location",server.url("/new")))
        val err=runCatching{api.test(cfg)}.exceptionOrNull()!!
        assertTrue(err is UserIssue&&err.message!!.contains("重定向"))
        assertEquals(1,server.requestCount)
        server.enqueue(MockResponse().setResponseCode(401).setBody(key))
        val denied=runCatching{api.test(cfg)}.exceptionOrNull()!!
        assertTrue(denied is UserIssue&&denied.message!!.contains("密钥")&&!denied.message!!.contains(key))
        server.enqueue(respond("echo="+key))
        assertTrue(runCatching{api.chat(cfg,"栗子", emptyList(),"hello")}.isFailure)
        assertTrue(runCatching{api.chat(cfg.copy(enabled=false),"栗子",emptyList(),"hello")}.isFailure)
        assertEquals(3,server.requestCount)
    }
    @Test fun cancelSlowResult()=runBlocking{
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val job=async(Dispatchers.IO){api.chat(cfg,"栗子",emptyList(),"hi")}
        assertNotNull(server.takeRequest(3,TimeUnit.SECONDS))
        withTimeout(1900){job.cancelAndJoin()}
        assertTrue(job.isCancelled)
    }
}
