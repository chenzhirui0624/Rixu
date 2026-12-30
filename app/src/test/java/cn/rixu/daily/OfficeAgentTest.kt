package cn.rixu.daily

import org.junit.Assert.*
import org.junit.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.mockwebserver.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

class OfficeAgentTest{
    val server=MockWebServer()
    private lateinit var api:ModelWire
    private lateinit var cfg:ApiLink
    private val job=ReviewedWork("汇总并生成报告",listOf(WorkExcerpt("f1","清单.xlsx","部门\t预算\nA\t15\nB\t32")))
    @Before fun setup(){
        val cert=HeldCertificate.Builder().addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").build()
        val serve=HandshakeCertificates.Builder().heldCertificate(cert).build()
        val trust=HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server.useHttps(serve.sslSocketFactory(),false);server.start()
        api=ModelWire(OkHttpClient.Builder().sslSocketFactory(trust.sslSocketFactory(),trust.trustManager).build())
        cfg=ApiLink(server.url("/v1").toString(),"work","mock-only-agent-key")
    }
    @After fun done(){server.shutdown()}
    private fun response(message:JsonObject)=server.enqueue(MockResponse().setBody(buildJsonObject{
        putJsonArray("choices"){add(buildJsonObject{put("message",message)})}
    }.toString()))
    private fun propose(tool:String,vararg fields:Pair<String,String>){
        val args=buildJsonObject{fields.forEach{put(it.first,it.second)}}
        response(buildJsonObject{
            put("role","assistant")
            putJsonArray("tool_calls"){add(buildJsonObject{
                put("id","call-$tool");put("type","function")
                putJsonObject("function"){put("name",tool);put("arguments",args.toString())}
            })}
        })
    }
    @Test fun realLoopWithStatsAndDocument()=runBlocking{
        propose("read_material","id" to "f1","offset" to "0")
        propose("table_stats","id" to "f1")
        propose("propose_document","title" to "预算","format" to "docx","body" to "两个部门共 47。")
        val log=mutableListOf<String>()
        val answer=api.runOffice(cfg,job){log.add(it)}
        assertEquals(OfficeProposal.Write(OfficeDraft("预算",OfficeType.DOC,"两个部门共 47。")),answer)
        val bodies=List(3){
            val r=server.takeRequest()
            assertEquals("/v1/chat/completions",r.path)
            assertEquals("Bearer "+cfg.key,r.getHeader("Authorization"))
            r.body.readUtf8()
        }
        assertFalse(bodies.first().contains("部门"))
        assertTrue(bodies[1].contains("部门")&&bodies[2].contains("47")&&bodies[2].contains("tool_call_id"))
        assertTrue(log.any{it.contains("本机统计")})
        assertFalse(bodies.any{it.contains(cfg.key)||it.contains("content://")})
    }
    @Test fun limitsDataAndDisallowsArbitraryTools()=runBlocking{
        propose("read_material","id" to "f2")
        propose("propose_files","mode" to "rename","names" to "../../skip")
        propose("unsupported_tool","action" to "unknown")
        propose("propose_tasks","lines" to "核对预算\n安排讨论\n安排讨论")
        val result=api.runOffice(cfg,job)
        assertEquals(OfficeProposal.Tasks(listOf("核对预算","安排讨论")),result)
        val last=List(4){server.takeRequest().body.readUtf8()}.last()
        assertFalse(last.contains("部门"));assertTrue(last.contains("只允许读取")&&last.contains("不含路径")&&last.contains("没有这项工具"))
    }
    @Test fun compatibleSingleTurnAndSecrets()=runBlocking{
        response(jsonTurn("assistant","文档摘要"))
        val result=api.runOffice(cfg.copy(tools=false),job)
        assertEquals(OfficeProposal.Write(OfficeDraft("工作文稿",OfficeType.MD,"文档摘要")),result)
        val payload=server.takeRequest().body.readUtf8()
        assertTrue(payload.contains("部门")&&!payload.contains("\"tools\""))
        assertTrue(runCatching{api.runOffice(cfg,job.copy(question=cfg.key))}.isFailure)
        response(jsonTurn("assistant",cfg.key))
        assertTrue(runCatching{api.runOffice(cfg,job)}.isFailure)
        assertEquals(2,server.requestCount)
    }
    @Test fun loopDoesNotContinueForever()=runBlocking{
        repeat(6){propose("read_material","id" to "f1")}
        assertTrue(runCatching{api.runOffice(cfg,job)}.exceptionOrNull() is UserIssue)
        assertEquals(6,server.requestCount)
    }
}
