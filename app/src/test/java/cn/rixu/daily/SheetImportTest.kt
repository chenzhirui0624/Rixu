package cn.rixu.daily

import java.io.*
import java.util.zip.*
import org.junit.Test
import org.junit.Assert.*
import kotlinx.serialization.*

class SheetImportTest{
    private fun parse(name:String,data:ByteArray,kind:Int=EXERCISE):Pair<SheetPreview,List<List<String>>>{
        val rows=mutableListOf<List<String>>()
        val reader=SheetImport(kind){bytes,i->
            val group=codec.decodeFromString<List<List<String>>>(bytes.decodeToString())
            check(personalBlockValid(kind,group,group.size))
            rows+=group
            MediaRef(bytes.sha(),"set$i","application/octet-stream",bytes.size.toLong())
        }
        reader.consume(name,data.inputStream())
        return reader.finish() to rows
    }
    private fun archive(vararg pairs:Pair<String,String>):ByteArray{
        val out=ByteArrayOutputStream()
        ZipOutputStream(out).use{z->pairs.forEach{
            z.putNextEntry(ZipEntry(it.first));z.write(it.second.utf());z.closeEntry()
        }}
        return out.toByteArray()
    }
    private fun md(i:Int,answer:String="A",mark:String="✅")="""
### 第 $i 题　<sub>qid 123 · 比重</sub>

第 $i 批的占比有多高？

- **A**. 25% $mark
- **B**. 20%
- **C**. 15%
- **D**. 30%

**答案**：$answer

**官方解析**

总数是 20，抽出 5 份。
因此是 25%。
---
"""
    @Test fun markdownPacksKeepSharedContextAndRejectAmbiguity(){
        val body="---\n模块: \"资料分析\"\n---\n# 卷面\n## 材料 1\n每批共 20 份\n"+md(1)+md(2)+md(3,"B")+md(4,"AB","")+
            md(5).replace("20%","25%")+md(6).replace("15%","![[x.jpg]]")+"\n## 材料 2\n![](missing.svg)"+md(7)+md(8)+
            "\n## 材料 3\n改为按季度计算\n"+md(9)
        val (p,rows)=parse("练习.zip",archive("set/测试卷.md" to body,"__MACOSX/old.md" to body,"题图.png" to "xx"))
        assertEquals(3,rows.size);assertEquals(1,p.docs)
        assertEquals(6,p.rejected);assertEquals(3,p.skipped["依赖图片或图表"])
        assertEquals(2,p.skipped["答案不唯一或缺失"])
        assertEquals("每批共 20 份",rows[1][11]);assertEquals("改为按季度计算",rows[2][11])
        val q=rows.first().take(12).asQuiz("x",rows.first()[12])
        assertEquals("资料分析",q.section);assertEquals("比重",q.topic);assertEquals(0,q.key)
        assertEquals("25%",q.answers[0]);assertTrue(q.explanation.endsWith("因此是 25%。"))
        Archive.validate(Book(sheets=listOf(p.deck!!)))
    }
    @Test fun templatesAndQuotedCsvRoundtrip(){
        for(kind in 0..2){
            val (p,rows)=parse("new.csv",sheetTemplate(kind).utf(),kind)
            assertEquals(1,p.deck!!.total);assertTrue(p.deck.authentic());assertEquals(0,p.rejected)
            when(kind){
                0->assertEquals(1,rows.first()[6].toInt())
                1->assertEquals(2,rows.first().asWriting("w").reading.size)
                2->assertTrue(rows.first()[2].contains("minutes"))
            }
        }
        val text="\"Please, \"\"confirm\"\".\",\"请\n确认\",note,topic\r\nGo,去,,\nGo,去,,\n"
        val (p,rows)=parse("z.csv",text.utf(),SENTENCE)
        assertEquals(2,rows.size);assertEquals("Please, \"confirm\".",rows[0][0]);assertEquals("请\n确认",rows[0][1])
        assertEquals("自备句库",rows.last().last());assertEquals(1,p.rejected)
    }
    @Test fun pagedLargerSetsKeepStableReferences(){
        val text=(1..2126).joinToString("\n"){"Choose item $it.\t请选第 $it 项。"}
        val (p,rows)=parse("a.tsv",text.utf(),SENTENCE)
        val d=p.deck!!
        assertEquals(2126,rows.size);assertEquals(107,d.parts.size);assertTrue(d.usable())
        assertEquals(d.id,parse("different.tsv",text.utf(),SENTENCE).first.deck!!.id)
        assertFalse(d.copy(parts=d.parts.reversed()).authentic())
        assertEquals(d,Book(sheets=listOf(d)).personal(d.entry(2125)))
        assertNull(Book(sheets=listOf(d)).personal(d.entry(2126)))
    }
    @Test fun malformedInputDoesNotProduceADeck(){
        assertNull(parse("empty.md","# 团队".utf()).first.deck)
        listOf("x.zip" to archive("../test.csv" to "x"),"x.zip" to archive("file.png" to "a"),
            "bad.csv" to "\"a,b".utf(),"bad.csv" to byteArrayOf(0xff.toByte(),0x9e.toByte())).forEach{(name,bytes)->
            assertTrue(runCatching{parse(name,bytes)}.exceptionOrNull() is UserIssue)
        }
    }
}
