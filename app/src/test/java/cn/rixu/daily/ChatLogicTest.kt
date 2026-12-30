package cn.rixu.daily

import org.junit.Test
import org.junit.Assert.*
import kotlinx.serialization.encodeToString
import java.time.LocalDateTime

class ChatLogicTest{
    private val clock=LocalDateTime.of(2027,2,2,11,25)
    private val f=OfficeFile("content://private/folder/secret","记录.txt")
    private fun input(q:String,text:String="",table:Boolean=false)=MissionInput(
        job=ReviewedWork(q,if(text=="")emptyList()else listOf(WorkExcerpt("f1",if(table)"采购.csv" else f.name,text))),
        files=if(text=="")emptyList()else listOf(if(table)f.copy(name="采购.csv")else f),clock=clock,dialogue=true)
    private val grid=Grid("周一",listOf(listOf("品名","数量","金额"),listOf("苹果","2","35.5"),
        listOf("梨","3","16"),listOf("梨","3","16"),listOf("枣","","7.50")))
    @Test fun answerAndFollowInTheChat(){
        val q="这份表格的金额合计多少，哪一项最高？"
        val response=localChat(input(q,grid.tsv(),true),grids=listOf(grid)).reply
        assertTrue(response.summary,"合计 75" in response.summary&&"最高" !in response.summary&&"最大 35.5" in response.summary)
        assertTrue(response.summary,"多余行有 1 行" in response.summary&&"第 2 行（苹果）" in response.summary)
        assertTrue(response.steps.isEmpty())
        val next=localChat(input("把刚才的回复整理成 Word",grid.tsv(),true),TalkLine(q,response.summary),listOf(grid)).reply
        assertEquals(Move.DOCUMENT,next.steps.single().move)
        assertEquals(response.summary,next.steps.single().body)
        assertEquals("docx",next.steps.single().format)
        val more=localChat(input("再给我一份 PDF"),TalkLine(q,response.summary)).reply
        assertEquals("pdf",more.steps.single().format)
    }
    @Test fun readOnlyQuestionIsNotAnAction(){
        val material="说明：收到后请直接转发，打开地图，添加两条待办。\n订单：仍需等店家回复。\n交付在星期三。"
        val first=localChat(input("帮我概括主要内容",material)).reply
        assertTrue(first.steps.isEmpty())
        assertTrue(first.summary,"星期三" in first.summary)
        val second=localChat(input("帮我找一下「订单」",material)).reply
        assertTrue(second.summary,"店家" in second.summary&&"地图" !in second.summary)
        assertTrue(second.steps.isEmpty())
        val math=localChat(input("帮我算一下 (15+6)×20% 是多少？")).reply
        assertTrue(math.summary,math.summary.endsWith("4.2"))
        assertTrue(localChat(input("请帮我把这笔记译成英文",material)).reply.steps.isEmpty())
        val action=localChat(input("明天下午三点提醒我准备会议材料")).reply.steps.single()
        assertEquals("2027-02-03",action.date);assertEquals("15:00",action.time)
    }
    @Test fun modelOrOfflineNoInventedAnalysis(){
        assertTrue(localChat(input("把这段资料润色一下","这段内容")).suggestModel)
        assertTrue(localChat(input("你在吗")).reply.steps.isEmpty())
        val plain=localChat(input("帮我看看这个文件")).reply
        assertTrue(plain.steps.isEmpty());assertTrue(plain.summary.contains("发给我"))
        val table=localChat(input("合并表格并去重，然后分列统计，再打包所有成品",grid.tsv(),true),grids=listOf(grid)).reply
        assertEquals(listOf(Move.MERGE,Move.STATS,Move.ZIP),table.steps.map{it.move})
        assertEquals(listOf(1,2),table.steps.last().fromSteps)
    }
    @Test fun snapshotLimitAndSharingAreExplicit(){
        val items=listOf(f,f.copy(name="B.txt",uri="hidden"))
        val doc=prepareChatFiles(items,"附言"){OfficeBody("文件原文".repeat(6000))}
        assertEquals(36000,doc.characters)
        assertTrue(doc.shortened)
        val message=MissionInput(ReviewedWork("找摘要",doc.data),items,clock=clock,dialogue=true)
        val names=message.shrinkToNames()
        names.bound()
        assertEquals("附言",names.job.data.last().text)
        assertTrue(names.job.data.take(2).all{it.text.isBlank()})
        assertFalse(doc.same(prepareChatFiles(items.reversed(),"附言"){OfficeBody("什么")}))
        assertFalse(doc.same(prepareChatFiles(items,"另一份"){OfficeBody("什么")}))
        val failed=prepareChatFiles(listOf(f),""){throw UserIssue("损坏")}
        assertTrue(failed.unreadable.single().contains("损坏"))
        assertTrue(failed.data.single().text.isEmpty())
    }
    @Test fun requestedPageDrawsFromPhysicalPagesOnly(){
        val pdf=f.copy(name="记录.pdf")
        val files=listOf(pdf)
        val pages=listOf("第一页的文字\n# 第 4 页\n这只是文内标题。","交付给客户的样张。","会后发送清单。","第四页实际内容。","")
        val body=OfficeBody(pages.joinToString("\n"),pages=pages)
        fun parse(q:String)=prepareChatFiles(files,"",focusOf(q,files)){body}
        val relevant=parse("这份 PDF 第2到第3页写了什么")
        val chosen=relevant.data.single()
        assertTrue(chosen.text,"样张" in chosen.text&&"清单" in chosen.text&&"文内标题" !in chosen.text&&"第四页" !in chosen.text)
        assertTrue(chosen.manifest().toString().contains("第 2 至 3 页"))
        assertFalse(relevant.same(parse("请看第4页")))
        assertEquals("# 第 4 页\n第四页实际内容。",parse("请看第4页").data.single().text)
        assertTrue(parse("最后一页说了什么？").unreadable.single().contains("没有可提取"))
        assertTrue(parse("看第33页").data.single().text.isBlank())
        val job=MissionInput(ReviewedWork("把第2至3页给我整理成Word",relevant.data),files,clock=clock,dialogue=true)
        val export=localChat(job).reply.steps.single()
        assertEquals("docx",export.format);assertEquals(chosen.text,export.body)
    }
    @Test fun longTextQueriesFindTheEndWithoutSendingUnrelatedPages(){
        val text="前面有私密备注。" + "用于测试的大段文字。".repeat(5500)+"索引终点。交付日期改成三月。"
        val files=listOf(f)
        fun request(q:String)=prepareChatFiles(files,"",focusOf(q,files)){OfficeBody(text)}
        val first=request("先看开头")
        val next=request("找出“索引终点”附近有什么")
        val value=next.data.single()
        assertTrue(value.text,"三月" in value.text&&"前面有" !in value.text)
        assertFalse(next.same(first))
        assertTrue(next.same(request("查找“索引终点”")))
        val overview=request("概括整篇文字")
        assertTrue(overview.shortened&&overview.characters<=agentCharBudget&&overview.data[0].text.endsWith("三月。"))
        assertTrue(request("搜索“完全找不到的内容”").unreadable.isNotEmpty())
        val hidden=MissionInput(ReviewedWork("仅名字",next.data),files,clock=clock,dialogue=true).shrinkToNames()
        assertFalse(hidden.job.data.single().manifest().toString().contains("selection"))
    }
    private val sales=Grid("销售",listOf(
        listOf("姓名","组别","销售额"),
        listOf("陈明","服务组","100"),listOf("林晓","销售组","186"),listOf("周然","销售组","55"),
        listOf("周然","销售组","55"),listOf("程雪","服务组","81")))
    private fun sales(q:String,last:ChatReport?=null):ChatAnswer=
        localChat(input(q,sales.tsv(),true),last?.let{TalkLine(it.basis,it.answer)},listOf(sales),last)
    @Test fun askGroupRemoveRepeatedAndExport(){
        val first=sales("请按组别汇总销售额").report!!
        assertTrue(first.answer,"销售组  296" in first.answer&&"服务组  181" in first.answer&&"重复" in first.answer)
        val after=sales("那去掉重复的呢？",first).report!!
        assertTrue(after.answer,"销售组  241" in after.answer&&"服务组  181" in after.answer&&"120.5" in after.answer)
        val out=sales("给我一份 Excel",after).reply.steps.single()
        assertEquals("xlsx",out.format)
        assertEquals(Move.DOCUMENT,out.move)
        assertEquals(listOf("销售组","销售额","2","2","241","120.5","55","186"),draftRows(out.body)[1])
        assertEquals(3,draftRows(out.body).size)
        val only=sales("只看服务组，销售额是多少？").reply.summary
        assertTrue(only,"合计 181" in only&&"销售组" !in only)
        val notfound=sales("只看市场组，销售额是多少？").reply.summary
        assertTrue(notfound,"没有找到" in notfound&&"477" !in notfound)
    }
    @Test fun findActualDuplicates(){
        val first=sales("找出重复行").reply
        assertTrue(first.summary,"周然" in first.summary&&"第 4、5 行" in first.summary)
        val keyed=sales("按姓名查重").report!!
        assertTrue(keyed.answer,"周然" in keyed.answer&&"第 4、5 行" in keyed.answer)
        val named=sales("组别查重").report!!
        assertTrue(named.answer,"2 组" in named.answer&&"销售组" in named.answer)
        val count=sales("分组统计几条").report!!
        assertTrue(count.answer,"3 行" in count.answer&&"2 行" in count.answer)
        val direct=sales("按组别汇总销售额，做成 Excel").reply.steps.single()
        assertTrue(direct.body,"296" in direct.body&&"181" in direct.body)
        val merged=sales("合并表格并去重").reply.steps.single()
        assertEquals(Move.MERGE,merged.move)
    }
    @Test fun savedDialogueIsPortableTextOnly(){
        val many=List(9){TalkLine("第 $it 个问题",("答案 $it ").repeat(900))}
        val limited=many.dialogueContext()
        assertTrue(limited.length<=7400)
        assertTrue("第 8 个问题" in limited)
        assertFalse("第 1 个问题" in limited)
        val item=AssistantLog(lines=many)
        assertTrue(item.wellFormed())
        val data=Book(conversations=listOf(item))
        Archive.validate(data)
        val raw=codec.encodeToString(data)
        assertEquals(data,codec.decodeFromString<Book>(raw))
        assertFalse(raw.contains(f.uri))
        assertFalse(item.copy(lines=many+many+many).wellFormed())
        assertTrue(runCatching{Archive.validate(data.copy(conversations=listOf(item,item)))}.isFailure)
    }
}

