package cn.rixu.daily

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.*
import java.util.zip.*

@RunWith(AndroidJUnit4::class)
class OfficeDeviceTest{
    private val inst=InstrumentationRegistry.getInstrumentation()
    private val c=inst.targetContext
    private val output get()=File(c.cacheDir,"workbench-test").apply{mkdirs()}
    private fun raw(file:String)=inst.context.assets.open("fixtures/"+file)
    private fun sample(name:String)=raw(name).use{OfficeFile("",name).readOffice(it)}
    @Before fun guard(){assertTrue(c.packageName.endsWith(".testbed"))}
    @Test fun readAndModifyOnAndroid(){
        val table=sample("Budget.xlsx")
        assertEquals(2,table.grids.size)
        assertTrue(table.text,table.text.contains("2026-12-21"))
        val stats=officeStats(listOf(table))
        assertTrue(stats.contains("17.25")&&stats.contains("121.6"))
        for(name in listOf("Weekly.docx","Budget.xlsx","Recap.pptx")){
            val f=OfficeFile("",name)
            val out=File(output,"copy_"+name)
            val count=raw(name).use{src->out.outputStream().use{f.patchText(src,it,TextChange("第一小组","调查 A & B"))}}
            assertEquals(if(name=="Weekly.docx")2 else 1,count)
            val content=out.inputStream().use{f.readOffice(it)}.text
            assertTrue(name+content,content.contains("调查 A & B")&&!content.contains("第一小组"))
        }
    }
    @Test fun outputFormatsOnAndroid(){
        val doc=OfficeDraft("访谈记录",OfficeType.DOC,"# 项目进度\n已经访谈 23 人。\n# 交付时间\n周三完成。")
        val sheet=OfficeDraft("分组统计",OfficeType.XLS,officeStats(listOf(sample("Hours.xlsx"))))
        for(data in listOf(doc,doc.copy(type=OfficeType.PPT),doc.copy(type=OfficeType.PDF),sheet,sheet.copy(type=OfficeType.CSV))){
            val out=File(output,"export."+data.type.ext)
            out.outputStream().use{if(data.type==OfficeType.PDF)c.pdfForOffice(data,it)else data.write(it)}
            assertTrue(out.length()>60)
            if(data.type!=OfficeType.PDF){
                val read=out.inputStream().use{OfficeFile("",out.name).readOffice(it)}
                assertTrue(read.text,read.text.contains(if(data.type in listOf(OfficeType.XLS,OfficeType.CSV))"17.25" else "周三完成"))
            }else assertEquals("%PDF",out.inputStream().use{it.readBytes().take(4).toByteArray().toString(Charsets.UTF_8)})
        }
    }
    @Test fun multiplePdfTablesKeepDecimalsAndBottomRow(){
        val rows=(1..68).map{i->listOf("小组$i","销售额","2","2",(180+i).toString(),"${90+i}.5","55","186")}
        val t=Grid("分组",listOf(listOf("组别","数据列","行数","数值数","合计","平均","最小","最大"))+rows).tsv()
        val draft=OfficeDraft("分组汇总",OfficeType.PDF,t)
        val out=ByteArrayOutputStream()
        c.pdfForOffice(draft,out)
        val bytes=out.toByteArray()
        if(InstrumentationRegistry.getArguments().getString("studyShots")=="yes"){
            c.openFileOutput("table-check.pdf",0).use{it.write(bytes)}
        }
        val data=c.pdfWorkText(bytes.inputStream()).text
        val flat=data.replace(Regex("\\s+"),"")
        assertTrue(flat.takeLast(350),"第3页" in flat)
        for(i in 1..68){
            assertTrue("row $i "+flat.takeLast(150),"小组${i}销售额22${180+i}${90+i}.555186" in flat)
        }
        if(InstrumentationRegistry.getArguments().getString("studyShots")=="yes"){
            c.openFileOutput("officedemo.pdf",0).use{it.write(bytes)}
        }
    }
    @Test fun isolatedPdfTextAndRoundTrip(){
        val ref=raw("Press.pdf").use{c.pdfWorkText(it)}
        assertTrue(ref.text,ref.text.contains("Interview")&&ref.text.contains("第 2 页"))
        val draft=OfficeDraft("会议纪要",OfficeType.PDF,"# 交付时间\n周三完成 23 项任务。费用为 15.75 元，含 1.50 元的运费。\n"+"Weekly planning.\n".repeat(71)+"Last agenda item.")
        val out=ByteArrayOutputStream()
        c.pdfForOffice(draft,out)
        val original=out.toByteArray()
        val body=c.pdfWorkText(original.inputStream())
        val flat=body.text.replace(Regex("\\s+"),"")
        assertTrue(flat.take(340),flat.contains("周三完成23项任务")&&flat.contains("15.75")&&flat.contains("1.50")&&flat.contains("Lastagendaitem")&&flat.contains("第2页"))
        val pdfDoc=android.graphics.pdf.PdfDocument()
        val img=ByteArrayOutputStream()
        pdfDoc.finishPage(pdfDoc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(612,792,1).create()))
        pdfDoc.writeTo(img)
        pdfDoc.close()
        val ex=runCatching{c.pdfWorkText(img.toByteArray().inputStream())}.exceptionOrNull()
        assertTrue((ex as? UserIssue)?.detail.orEmpty(),ex is UserIssue&&ex.detail.contains("可选文字"))
        PageLease.open(c,original.inputStream()).use{book->
            assertTrue(book.words(1).isNotBlank())
            book.draw(0,900)!!.recycle()
            assertEquals(book.words(0),book.words(0))
        }
    }
    @Test fun verifiedSaveWithoutOverwrite(){
        if(Build.VERSION.SDK_INT<29){
            val file=OfficeDraft("离线测试",OfficeType.DOC,"只写入缓存")
            val item=StagedOffice.draft(c,file,emptyList())
            assertTrue(item.size>100);item.close()
            return
        }
        val cr=c.contentResolver
        val temp=mutableListOf<android.net.Uri>()
        fun newFile(name:String):android.net.Uri{
            val values=ContentValues().apply{
                put(MediaStore.Downloads.DISPLAY_NAME,"agent-qa-"+uid().take(7)+"-"+name)
                put(MediaStore.Downloads.IS_PENDING,1)
            }
            val uri=requireNotNull(cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
            temp+=uri
            return uri
        }
        try{
            fun add(name:String):OfficeFile{
                val uri=newFile(name)
                raw(name).use{input->c.output(uri).use{input.copyTo(it)}}
                return OfficeFile(uri.toString(),name)
            }
            val files=listOf(add("Weekly.docx"),add("Note.txt"))
            val merge=workCopies(files,Filing.ZIP)
            StagedOffice.archive(c,merge,"归档").use{box->
                val to=newFile(box.name)
                box.save(c,to)
                val got=mutableListOf<String>()
                c.input(to).use{input->ZipInputStream(input).use{z->
                    while(true){
                        val item=z.nextEntry?:break;got+=item.name
                        assertArrayEquals(raw(item.name).use{it.readBytes()},z.readBytes())
                    }
                }}
                assertEquals(files.map{it.name},got)
                assertThrows(UserIssue::class.java){box.save(c,android.net.Uri.parse(files.first().uri))}
            }
            val source=files.first()
            StagedOffice.patched(c,source,TextChange("第一小组","访谈团队")).use{box->
                val uri=newFile(box.name);box.save(c,uri)
                assertTrue(c.officeRead(OfficeFile(uri.toString(),box.name)).text.contains("访谈团队"))
                assertTrue(c.officeRead(source).text.contains("第一小组"))
            }
            run{
                val pdf=c.officeRead(add("Press.pdf"))
                assertTrue(pdf.text,pdf.text.contains("Interview")&&pdf.text.contains("第 2 页"))
            }
        }finally{
            temp.forEach{cr.delete(it,null,null)}
        }
    }
}
