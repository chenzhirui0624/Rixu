package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.util.zip.*

class OfficeTest {
    private fun file(name:String)=OfficeFile("",name)
    private fun original(name:String)=requireNotNull(javaClass.getResourceAsStream("/fixtures/$name"))
    private fun inspect(name:String)=original(name).use{file(name).readOffice(it)}
    @Test fun independentFiles(){
        val brief=inspect("Weekly.docx").text
        assertTrue(brief,brief.contains("第一小组完成 6 次访谈"))
        assertTrue(brief.contains("60%"))
        val deck=inspect("Recap.pptx").text
        assertTrue(deck,deck.indexOf("调研进度")<deck.indexOf("下周计划")&&deck.indexOf("下周计划")<deck.indexOf("本周回顾"))
        val cash=inspect("Budget.xlsx")
        assertEquals(2,cash.grids.size)
        assertTrue(cash.text,cash.text.contains("2026-12-21"))
        assertTrue(cash.text,cash.text.contains("〔公式未缓存〕"))
        assertTrue(cash.text,cash.text.contains("项目明细")&&cash.text.contains("费用"))
        val stats=officeStats(listOf(cash))
        assertTrue(stats,stats.contains("工时\t3\t3\t17.25\t5.75")&&stats.contains("金额\t3\t2\t121.6"))
    }
    @Test fun mergeByNameAndRemoveDuplicates(){
        val inputs=listOf(inspect("Hours.xlsx"),inspect("More.csv"))
        val all=mergeGrids(inputs,false)
        val distinct=mergeGrids(inputs,true)
        assertEquals(6,all.lines().size);assertEquals(5,distinct.lines().size)
        assertTrue(distinct,distinct.contains("第四小组\t10\t7\t2026-12-23"))
        assertThrows(UserIssue::class.java){mergeGrids(listOf(inspect("Budget.xlsx")),false)}
    }
    @Test fun roundtripAndFiles(){
        val output=File("build/outputs/officeQA").apply{mkdirs()}
        val drafts=listOf(
            OfficeDraft("访谈项目周报",OfficeType.DOC,"# 本周进展\n三个小组已完成 23 次访谈，共用时 17.25 小时。\n# 访谈清单\n"+inspect("Hours.xlsx").text+"\n# 下周安排\n- 整理录音，核对名单\n- 确认样本补充安排，预留复盘时间"),
            OfficeDraft("分组统计",OfficeType.XLS,officeStats(listOf(inspect("Budget.xlsx")))),
            OfficeDraft("调研汇报",OfficeType.PPT,"# 访谈进行到哪里了\n三个小组已经完成 23 次访谈\n第二小组完成 8 次，第三小组完成 9 次\n# 下一周的安排\n整理访谈录音和现场笔记\n核对每份访谈中涉及的关键时间与名称\n周五一起复盘"),
            OfficeDraft("清单",OfficeType.CSV,"名称\t数量\n外出\t23\n=1+1\t5")
        )
        drafts.forEach{d->
            val f=File(output,d.fileName)
            f.outputStream().use{d.write(it)}
            val out=f.inputStream().use{file(f.name).readOffice(it)}
            when(d.type){
                OfficeType.XLS->assertTrue(out.text,out.text.contains("17.25"))
                OfficeType.PPT->assertTrue(out.text,out.text.contains("周五一起复盘")&&out.text.contains("# 第 2 页"))
                OfficeType.DOC->assertTrue(out.text,out.text.contains("核对名单")&&out.text.contains("第三小组"))
                else->assertTrue(out.text,out.text.contains("'=1+1"))
            }
        }
    }
    @Test fun replaceAcrossRunsAndRetainTables(){
        val folder=File("build/outputs/officeQA").apply{mkdirs()}
        listOf("Weekly.docx","Budget.xlsx","Recap.pptx").forEach{name->
            val f=File(folder,"copy_"+name)
            val hits=original(name).use{src->f.outputStream().use{out->file(name).patchText(src,out,TextChange("第一小组","团队 A & B"))}}
            assertEquals(if(name=="Weekly.docx")2 else 1,hits)
            val result=f.inputStream().use{file(name).readOffice(it)}
            assertTrue(result.text,result.text.contains("团队 A & B"))
            assertFalse(result.text.contains("第一小组"))
            if(name=="Weekly.docx")assertTrue(result.text.contains("团队 A & B完成 6 次访谈"))
            if(name=="Budget.xlsx")assertTrue(result.text.contains("2026-12-21"))
        }
        assertThrows(UserIssue::class.java){original("Weekly.docx").use{file("Weekly.docx").patchText(it,ByteArrayOutputStream(),TextChange("不匹配",""))}}
    }
    @Test fun refuseBrokenOrUnboundedInput(){
        val name=file("wrong.docx")
        assertThrows(UserIssue::class.java){name.readOffice("invalid".byteInputStream())}
        fun broken(part:String,data:String):ByteArray=ByteArrayOutputStream().also{out->
            ZipOutputStream(out).use{z->
                z.putNextEntry(ZipEntry("[Content_Types].xml"));z.closeEntry()
                z.putNextEntry(ZipEntry(part));z.write(data.utf());z.closeEntry()
            }
        }.toByteArray()
        assertThrows(UserIssue::class.java){name.readOffice(broken("../part","invalid").inputStream())}
        assertThrows(UserIssue::class.java){name.readOffice(broken("word/document.xml","<!DOCTYPE doc><doc/>").inputStream())}
        assertThrows(UserIssue::class.java){name.readOffice(broken("word/document.xml","<p><t>"+"字".repeat(workCharLimit+1)+"</t></p>").inputStream())}
    }
}
