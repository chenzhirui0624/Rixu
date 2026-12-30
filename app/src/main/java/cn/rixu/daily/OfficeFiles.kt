package cn.rixu.daily

import java.io.*
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.Charset
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.*
import org.xml.sax.helpers.DefaultHandler

/** An ephemeral workbench. No document URI or text is included in the diary database. */
data class OfficeFile(val uri:String,val name:String,val size:Long=-1,val modified:Long=0) {
    val ext get()=name.substringAfterLast('.',"").lowercase(Locale.ROOT)
    val stem get()=name.substringBeforeLast('.').ifBlank{"文档"}
    fun readable()=ext in listOf("docx","xlsx","pptx","txt","md","csv","tsv","pdf")
}
enum class OfficeType(val title:String,val ext:String,val mime:String) {
    DOC("Word","docx","application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLS("Excel","xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PPT("PPT","pptx","application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    PDF("PDF","pdf","application/pdf"),CSV("CSV","csv","text/csv"),MD("Markdown","md","text/markdown"),TXT("TXT","txt","text/plain");
    companion object {
        fun byExt(value:String)=entries.find{it.ext.equals(value,true)}
    }
}
fun officeSafeName(source:String,limit:Int=64):String {
    val flat=source.map{if(it.code<32||it in "\\/:*?\"<>|"||it.code in 0x202a..0x202e||it.code in 0x2066..0x2069)'_' else it}
        .joinToString("").trim(' ','.').take(limit).trimEnd{it.isHighSurrogate()}
    return flat.ifBlank{"新文档"}
}
fun String.officeCut(n:Int)=take(n).trimEnd{it.isHighSurrogate()}
internal const val workCharLimit=200000
internal const val workCells=40000
internal const val officeLarge="内容较多，请先拆成小文件。单次可读 20 万字或 4 万个单元格。"
internal const val invalidOffice="文件结构不完整或已加密。请用 Office 另存为普通文档后重试。"
fun String.workBounded():String {need(length<=workCharLimit,officeLarge);return this}
fun safeCsvCell(s:String):String {
    val value=if(s.trimStart().firstOrNull()?.let{it in "=+-@"}==true&&s.numberOrNull()==null)"'"+s else s
    return "\""+value.replace("\"","\"\"")+"\""
}
fun String.numberOrNull():BigDecimal? {
    val v=trim()
    if(v.length !in 1..35||!v.matches(numberShape))return null
    return v.replace(",","").toBigDecimalOrNull()
}
private val numberShape=Regex("""[+-]?(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d+)?""")
fun BigDecimal.readableDecimal()=stripTrailingZeros().toPlainString()

data class Grid(val name:String,val rows:List<List<String>>){
    fun tsv()=rows.joinToString("\n"){row->row.joinToString("\t"){it.replace('\t',' ').replace(Regex("[\r\n]+")," ")}}
    fun stats():List<List<String>> {
        val output=mutableListOf<List<String>>()
        val header=rows.firstOrNull().orEmpty()
        for(i in 0 until (rows.maxOfOrNull{it.size}?:0)){
            val label=header.getOrNull(i).orEmpty().ifBlank{"第 ${i+1} 列"}
            val values=rows.asSequence().drop(1).mapNotNull{it.getOrNull(i)?.trim()?.takeIf{it.isNotEmpty()}}.toList()
            val nums=values.mapNotNull{it.numberOrNull()}
            fun show(v:BigDecimal?)=v?.readableDecimal().orEmpty()
            val sum=if(nums.isNotEmpty())nums.fold(BigDecimal.ZERO){a,b->a+b} else null
            output+=listOf(name,label,values.size.toString(),nums.size.toString(),
                show(sum),show(sum?.divide(nums.size.toBigDecimal(),4,RoundingMode.HALF_UP)),show(nums.minOrNull()),show(nums.maxOrNull()))
        }
        return output
    }
}
val statHeader=listOf("工作表","列名","非空数","数值数","合计","平均值","最小值","最大值")
data class OfficeBody(val text:String,val grids:List<Grid> = emptyList(),val note:String="",val pages:List<String> = emptyList()){
    init { text.workBounded() }
}
fun officeStats(inputs:List<OfficeBody>):String {
    val sheets=inputs.flatMap{it.grids}
    need(sheets.isNotEmpty(),"请先添加 Excel 或 CSV 表格")
    return Grid("汇总",listOf(statHeader)+sheets.flatMap{it.stats()}).tsv().workBounded()
}
fun mergeGrids(inputs:List<OfficeBody>,distinct:Boolean):String {
    val grids=inputs.flatMap{it.grids}.filter{it.rows.isNotEmpty()}
    need(grids.isNotEmpty(),"请先添加有表头的表格")
    val header=grids.first().rows.first().map{it.trim()}
    need(header.none{it.isEmpty()}&&header.distinct().size==header.size,"首行需要互不重复的完整列名")
    val rows=grids.flatMap{g->
        val keys=g.rows.first().map{it.trim()}
        need(keys.size==header.size&&keys.toSet()==header.toSet(),"表头不一致，请先统一各表的列名")
        val order=header.map{keys.indexOf(it)}
        g.rows.drop(1).map{r->
            need(r.drop(header.size).none{it.isNotBlank()},"发现无列名的内容，请补全表头")
            order.map{r.getOrNull(it).orEmpty()}
        }
    }
    return Grid("合并",listOf(header)+if(distinct)rows.distinct()else rows).tsv().workBounded()
}

internal fun workText(raw:ByteArray):String{
    val cs=when{
        raw.size>=2&&raw[0].toInt()==-1&&raw[1].toInt()==-2->Charsets.UTF_16LE
        raw.size>=2&&raw[0].toInt()==-2&&raw[1].toInt()==-1->Charsets.UTF_16BE
        else->Charsets.UTF_8
    }
    var value=String(raw,cs)
    if('\ufffd' in value&&cs==Charsets.UTF_8)value=String(raw,Charset.forName("GB18030"))
    need('\u0000' !in value,"请选择普通文本、表格或 Office 文档")
    return value.removePrefix("\ufeff").replace("\r\n","\n").replace('\r','\n')
}
internal fun officeXml(raw:ByteArray):String{
    val value=String(raw,Charsets.UTF_8).removePrefix("\ufeff")
    need('\u0000' !in value&&'\ufffd' !in value&&"<!DOCTYPE" !in value&&"<!ENTITY" !in value,invalidOffice)
    return value
}
/** Zip items are consumed directly. Paths from a document never become filesystem paths. */
internal fun walkOffice(input:InputStream,visitor:(String,InputStream)->Unit){
    val seen=HashSet<String>()
    var total=0L
    ZipInputStream(BufferedInputStream(input)).use{z->
        while(true){
            val entry=z.nextEntry?:break
            val name=entry.name
            need(name.length in 1..300&&!name.startsWith("/")&&!name.contains('\\')&&".." !in name.split('/')&&
                seen.add(name)&&seen.size<=2400,invalidOffice)
            val stream=object:FilterInputStream(z){
                override fun close()=Unit
                private fun checkSize(n:Int):Int{
                    if(n>0)total+=n
                    need(total<=96L*1024*1024,"解压内容较大，请先精简图片或拆分文档")
                    return n
                }
                override fun read(b:ByteArray,off:Int,len:Int)=checkSize(z.read(b,off,len))
                override fun read():Int {val a=z.read();if(a>=0)checkSize(1);return a}
            }
            if(!entry.isDirectory)visitor(name,stream)
            stream.copyTo(devNull,32768)
            z.closeEntry()
        }
    }
    need("[Content_Types].xml" in seen,invalidOffice)
}
private val devNull=object:OutputStream(){override fun write(b:Int)=Unit;override fun write(b:ByteArray,off:Int,len:Int)=Unit}

private fun Attributes.getAttr(key:String):String =
    getValue(key)?:((0 until length).firstOrNull{getLocalName(it)==key}?.let{getValue(it)}?:"")
private fun parseXml(xml:String,start:(String,Attributes)->Unit={_,_->},end:(String)->Unit={},chars:(String)->Unit={}){
    val parser=SAXParserFactory.newInstance().apply{isNamespaceAware=true}.newSAXParser()
    var level=0
    val handler=object:DefaultHandler(){
        override fun resolveEntity(publicId:String?,systemId:String?)=throw SAXException("No external entities")
        override fun startElement(uri:String?,localName:String?,qName:String?,a:Attributes){
            need(++level<=96,invalidOffice)
            start(localName?.takeIf{it.isNotEmpty()}?:qName.orEmpty().substringAfter(':'),a)
        }
        override fun endElement(uri:String?,localName:String?,qName:String?){
            level--
            end(localName?.takeIf{it.isNotEmpty()}?:qName.orEmpty().substringAfter(':'))
        }
        override fun characters(ch:CharArray,i:Int,n:Int){chars(String(ch,i,n))}
    }
    parser.parse(InputSource(StringReader(xml)),handler)
}
private fun wordLines(xml:String):String{
    val buf=StringBuilder()
    var text=false
    var cell=false
    parseXml(xml,start={tag,_->
        when(tag){
            "t"->text=true
            "tc"->cell=true
            "tab"->buf.append('\t')
            "br","cr"->buf.append('\n')
        }
    },end={tag->
        when(tag){
            "t"->text=false
            "p"->buf.append(if(cell)" " else "\n")
            "tc"->{cell=false;buf.append('\t')}
            "tr"->buf.append('\n')
        }
        need(buf.length<=workCharLimit,officeLarge)
    },chars={if(text)buf.append(it)})
    return buf.toString().trim()
}
private fun stringTable(xml:String):List<String>{
    val data=mutableListOf<String>();val part=StringBuilder()
    var inText=false;var hints=false
    parseXml(xml,start={tag,_->
        if(tag=="si")part.clear()
        if(tag=="rPh")hints=true
        if(tag=="t"&&!hints)inText=true
    },end={tag->
        if(tag=="t")inText=false
        if(tag=="rPh")hints=false
        if(tag=="si"){data+=part.toString();need(data.size<=workCells,officeLarge)}
    },chars={if(inText)part.append(it)})
    return data
}
private fun dateFormats(xml:String):Set<Int>{
    val results=mutableSetOf<Int>();val localFormats=mutableSetOf<Int>()
    var on=false;var i=0
    parseXml(xml,start={tag,a->
        val num=a.getAttr("numFmtId").toIntOrNull()?:0
        if(tag=="numFmt"){
            val code=a.getAttr("formatCode").lowercase(Locale.ROOT).replace(Regex("\"[^\"]*\""),"")
            if("yy" in code||"dd" in code)localFormats+=num
        }
        if(tag=="cellXfs")on=true
        if(on&&tag=="xf"){if(num in 14..17||num==22||num in 27..36||num in 50..58||num in localFormats)results+=i;i++}
    },end={if(it=="cellXfs")on=false})
    return results
}
private fun sheetLines(xml:String,shared:List<String>,dates:Set<Int>,early:Boolean):List<List<String>>{
    val rows=mutableListOf<List<String>>()
    var row=mutableListOf<String>()
    var cell="";var style=-1;var ix=0;var inText=false;var formula=false
    val text=StringBuilder(); var cells=0;var length=0
    parseXml(xml,start={tag,a->
        when(tag){
            "row"->row=mutableListOf()
            "c"->{
                cell=a.getAttr("t");style=a.getAttr("s").toIntOrNull()?:-1;text.clear();formula=false
                val letters=a.getAttr("r").takeWhile{it in 'A'..'Z'}
                need(letters.length<=3,officeLarge)
                ix=if(letters=="")row.size else letters.fold(0){i,c->i*26+(c-'A'+1)}-1
                need(ix in 0..255&&ix>=row.size,"表格列超出范围或顺序异常，最多支持 256 列")
            }
            "v","t"->inText=true
            "f"->formula=true
        }
    },end={tag->
        when(tag){
            "v","t"->inText=false
            "c"->{
                val v=text.toString()
                val number=v.toDoubleOrNull()
                val value=when {
                    v==""&&formula->"〔公式未缓存〕"
                    v==""->""
                    cell=="s"->shared.getOrNull(v.toIntOrNull()?:-1)?:throw UserIssue(invalidOffice)
                    cell=="b"->if(v=="1")"TRUE" else "FALSE"
                    style in dates&&cell in listOf("","n")&&number!=null&&number in 0.0..2958465.0->{
                        val epoch=if(early)LocalDate.of(1904,1,1) else LocalDate.of(1899,12,if(number<60)31 else 30)
                        val time=epoch.atStartOfDay().plusSeconds(kotlin.math.round(number*86400).toLong())
                        if(time.toLocalTime().toSecondOfDay()==0)time.toLocalDate().toString()else time.toString().replace('T',' ')
                    }
                    cell in listOf("","n")&&v.length<=55&&number!=null&&number.isFinite()&&v.toBigDecimalOrNull()?.scale() in -307..324->
                        if(v.contains('.')||v.contains('e',ignoreCase=true))v.toBigDecimal().round(java.math.MathContext(15,RoundingMode.HALF_UP)).readableDecimal() else v
                    else->v
                }
                length+=value.length
                need(length<=workCharLimit&&cells+ix<workCells,officeLarge)
                while(row.size<ix)row+=""
                row+=value
            }
            "row"->if(row.any{it!=""}){cells+=row.size;rows+=row}
        }
    },chars={if(inText)text.append(it)})
    return rows
}


private fun partsInOrder(parts:Map<String,String>,book:Boolean):List<Pair<String,String>>{
    val root=if(book)"xl"else "ppt";val part=if(book)"workbook"else "presentation"
    val prefix=if(book)"worksheets/sheet"else "slides/slide"
    val paths=linkedMapOf<String,String>()
    val refs=mutableListOf<Pair<String,String>>()
    parts["$root/_rels/$part.xml.rels"]?.let{rel->
        parseXml(rel,start={n,a->
            if(n=="Relationship"&&a.getAttr("TargetMode")!="External"){
                val target=a.getAttr("Target").removePrefix("/").removePrefix("$root/")
                val path="$root/$target"
                if(target.startsWith(prefix)&&path in parts)paths[a.getAttr("Id")]=path
            }
        })
    }
    parts["$root/$part.xml"]?.let{xml->
        parseXml(xml,start={n,a->
            if(n==(if(book)"sheet"else "sldId")){
                val rel=a.getValue("r:id")?:(0 until a.length).firstOrNull{a.getLocalName(it)=="id"&&a.getURI(it).isNotEmpty()}?.let{a.getValue(it)}
                val path=paths[rel]
                if(path!=null){need(refs.none{it.first==path}&&refs.size<500,invalidOffice);refs+=path to a.getAttr("name")}
            }
        })
    }
    if(refs.isNotEmpty())return refs
    return parts.keys.filter{it.startsWith("$root/$prefix")&&it.endsWith(".xml")}
        .sortedBy{it.substringAfter(prefix).substringBefore('.').toIntOrNull()?:0}.map{it to ""}
}
fun OfficeFile.readOffice(stream:InputStream):OfficeBody {
    if(ext in setOf("txt","md","csv","tsv")){
        val value=workText(stream.limited(1024*1024)).workBounded()
        if(ext=="txt"||ext=="md")return OfficeBody(value)
        val rows=if(ext=="csv")Exchange.csv(value) else value.lines().filter{it.isNotBlank()}.map{it.split('\t')}
        need(rows.sumOf{it.size}<=workCells&&rows.all{it.size<=256},officeLarge)
        val grid=Grid(stem,rows)
        return OfficeBody(grid.tsv(),listOf(grid),"首行按表头处理，单元格内的制表符和换行转为空格。")
    }
    need(ext in listOf("docx","xlsx","pptx"),"此格式可以归档或复制，正文请先另存为 DOCX、XLSX、PPTX、CSV 或 TXT。")
    try{
        val parts=mutableMapOf<String,String>()
        var length=0
        walkOffice(stream){part,p->
            val wanted=when(ext){
                "docx"->part=="word/document.xml"
                "pptx"->part.startsWith("ppt/slides/slide")&&part.endsWith(".xml")||part in listOf("ppt/presentation.xml","ppt/_rels/presentation.xml.rels")
                else->part.startsWith("xl/worksheets/sheet")&&part.endsWith(".xml")||part in listOf("xl/workbook.xml","xl/_rels/workbook.xml.rels","xl/sharedStrings.xml","xl/styles.xml")
            }
            if(wanted){
                val raw=p.limited(5*1024*1024)
                length+=raw.size
                need(length<12*1024*1024,officeLarge)
                parts[part]=officeXml(raw)
            }
        }
        need(parts.isNotEmpty(),invalidOffice)
        if(ext=="docx")return OfficeBody(wordLines(parts["word/document.xml"]?:throw UserIssue(invalidOffice)),note="已提取正文和表格文字。图片、页眉和批注未提取。")
        val refs=partsInOrder(parts,ext=="xlsx")
        need(refs.isNotEmpty(),invalidOffice)
        if(ext=="pptx"){
            val slides=refs.map{(path,_)->wordLines(parts.getValue(path))}
            return OfficeBody(slides.mapIndexed{i,t->"# 第 ${i+1} 页\n"+t}.joinToString("\n\n"),
                note="按幻灯片顺序提取文字，未包含讲者备注与图片。",pages=slides)
        }
        val shared=parts["xl/sharedStrings.xml"]?.let(::stringTable)?:emptyList()
        val dates=parts["xl/styles.xml"]?.let(::dateFormats)?:emptySet()
        var early=false
        parts["xl/workbook.xml"]?.let{parseXml(it,start={n,a->if(n=="workbookPr")early=a.getAttr("date1904") in listOf("1","true")})}
        var cells=0;var chars=0
        val grids=refs.mapIndexed{i,(path,title)->
            val rows=sheetLines(parts.getValue(path),shared,dates,early)
            cells+=rows.sumOf{it.size};chars+=rows.sumOf{r->r.sumOf{it.length}}
            need(cells<=workCells&&chars<=workCharLimit,officeLarge)
            Grid((stem+" / "+title.ifBlank{"表 ${i+1}"}).officeCut(96),rows)
        }
        val text=grids.joinToString("\n\n"){(if(grids.size>1)"# "+it.name+"\n"else "")+it.tsv()}
        return OfficeBody(text,grids,"含全部工作表，按首行表头统计。公式只读已保存的值，空行和样式不参与统计。")
    }catch(u:UserIssue){throw u}catch(e:Exception){throw UserIssue(invalidOffice)}
}

