package cn.rixu.daily

import java.io.*
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal const val docNs="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
internal const val packNs="http://schemas.openxmlformats.org/package/2006/relationships"
internal const val bookNs="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
internal const val wordNs="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
internal const val docMime="application/vnd.openxmlformats-officedocument."
private const val xmlHeader="""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""

internal fun String.xmlText():String=buildString{
    for(c in this@xmlText)when(c){
        '&'->append("&amp;")
        '<'->append("&lt;")
        '>'->append("&gt;")
        '"'->append("&quot;")
        '\''->append("&apos;")
        else->if(c in "\r\n\t"||c.code in 32..65533)append(c)
    }
}
internal class XmlPack(output:OutputStream):Closeable {
    private val zip=ZipOutputStream(BufferedOutputStream(output))
    private val types=linkedMapOf<String,String>()
    fun part(path:String,mime:String,text:String){
        if(mime.isNotEmpty())types[path]=mime
        zip.putNextEntry(ZipEntry(path))
        zip.write(xmlHeader.utf());zip.write(text.utf());zip.closeEntry()
    }
    fun relationships(path:String,vararg names:Pair<String,String>){
        val pos=path.lastIndexOf('/')+1
        val name=path.take(pos)+"_rels/"+path.drop(pos)+".rels"
        val rels=names.mapIndexed{i,r->
            """<Relationship Id="rId${i+1}" Type="$docNs/${r.first}" Target="${r.second.xmlText()}"/>"""
        }.joinToString("")
        part(name,"","""<Relationships xmlns="$packNs">$rels</Relationships>""")
    }
    override fun close(){
        val extra=types.map{(name,mime)->"""<Override PartName="/$name" ContentType="$docMime$mime"/>"""}.joinToString("")
        part("[Content_Types].xml","","""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>$extra</Types>""")
        zip.close()
    }
}
internal fun String.headingText()=trim().trimStart('#').trim()
internal fun String.officeWidth()=codePoints().toArray().sumOf{if(it in 32..126)1L else 2L}.toInt()
internal fun draftRows(text:String):List<List<String>>{
    val lines=text.replace("\r\n","\n").lines().filter{it.isNotBlank()}
    val head=lines.firstOrNull()?:""
    val rows=when{
        '\t' in text->lines.map{it.split('\t')}
        '|' in head->lines.filterNot{it.trim().matches(Regex("""[|:\-\s]+"""))}.map{it.trim().trim('|').split('|').map(String::trim)}
        ',' in head->Exchange.csv(text)
        else->lines.map{listOf(it)}
    }
    need(rows.isNotEmpty()&&rows.size<=20000&&rows.sumOf{it.size}<=workCells&&rows.all{it.size<=256&&it.all{v->v.length<=32767}},officeLarge)
    return rows
}
private fun XmlPack.writeWord(title:String,content:String){
    val main="word/document.xml"
    relationships("","officeDocument" to main)
    relationships(main,"styles" to "styles.xml")
    fun style(id:String,display:String,sz:Int,colour:String,border:Boolean=false,outline:Int=-1):String {
        val normal=id=="Normal"
        val base=if(normal)"" else """<w:basedOn w:val="Normal"/><w:next w:val="Normal"/>"""
        val extra=if(border)"""<w:pBdr><w:bottom w:val="single" w:sz="12" w:space="12" w:color="A86043"/></w:pBdr>""" else ""
        val level=if(outline>=0)"""<w:outlineLvl w:val="$outline"/>""" else ""
        val weight=if(!normal)"""<w:b/>""" else ""
        val keep=if(normal)"" else """<w:keepNext/>"""
        val before=if(normal)0 else if(border)80 else 210
        val after=if(border)450 else if(normal)138 else 120
        return """<w:style w:type="paragraph" w:styleId="$id" w:default="${if(normal)1 else 0}"><w:name w:val="$display"/>$base<w:qFormat/><w:pPr>$keep<w:widowControl/>$extra<w:spacing w:before="$before" w:after="$after" w:line="360" w:lineRule="auto"/>$level</w:pPr><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:eastAsia="Microsoft YaHei"/>$weight<w:color w:val="$colour"/><w:sz w:val="$sz"/><w:lang w:val="en-US" w:eastAsia="zh-CN"/></w:rPr></w:style>"""
    }
    val styles=style("Normal","Normal",23,"352E29")+style("Title","Title",42,"3C2D25",true)+
        style("Heading1","heading 1",31,"535E40",outline=0)+style("Heading2","heading 2",26,"874429",outline=1)
    part("word/styles.xml","wordprocessingml.styles+xml","""<w:styles xmlns:w="$wordNs">$styles</w:styles>""")
    fun p(kind:String,value:String):String {
        val x=value.xmlText().replace("\t","""</w:t><w:tab/><w:t xml:space="preserve">""")
        return """<w:p><w:pPr><w:pStyle w:val="$kind"/></w:pPr><w:r><w:t xml:space="preserve">$x</w:t></w:r></w:p>"""
    }
    val lines=content.replace("\r","").lines()
    need(lines.size<=6000,officeLarge)
    val body=buildString{
        append(p("Title",title))
        var table=false
        fun closeTable(){if(table){append("</w:tbl>");table=false}}
        lines.forEachIndexed{i,line->
            val value=line.trimStart()
            val heading=value.headingText()
            if(i==0&&heading==title)return@forEachIndexed
            if('\t' in line&&line.count{it=='\t'} in 1..9){
                val cells=line.split('\t')
                val header=!table
                if(header){
                    append("""<w:tbl><w:tblPr><w:tblW w:w="5000" w:type="pct"/><w:tblBorders><w:insideH w:val="single" w:sz="5" w:color="DAD1C6"/></w:tblBorders></w:tblPr><w:tblGrid>""")
                    repeat(cells.size){append("""<w:gridCol w:w="${9400/cells.size}"/>""")}
                    append("</w:tblGrid>")
                }
                append("<w:tr>")
                if(header)append("<w:trPr><w:tblHeader/></w:trPr>")
                for(v in cells){
                    append("""<w:tc><w:tcPr><w:tcW w:w="${9400/cells.size}" w:type="dxa"/>""")
                    if(header)append("""<w:shd w:val="clear" w:fill="EBEEDC"/>""")
                    append("</w:tcPr>"+p("Normal",v)+"</w:tc>")
                }
                table=true;append("</w:tr>");return@forEachIndexed
            }
            closeTable()
            when{
                value.startsWith("### ")->append(p("Heading2",heading))
                value.startsWith("# ")||value.startsWith("## ")->append(p("Heading1",heading))
                value.startsWith("- ")||value.startsWith("* ")->append(p("Normal","•  "+value.drop(2)))
                else->append(p("Normal",line))
            }
        }
        closeTable()
    }
    need(body.length<=4700000,officeLarge)
    val page="""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1280" w:right="1253" w:bottom="1290" w:left="1253" w:header="720" w:footer="720" w:gutter="0"/></w:sectPr>"""
    part(main,"wordprocessingml.document.main+xml","""<w:document xmlns:w="$wordNs"><w:body>$body$page</w:body></w:document>""")
}
internal fun colLetters(value:Int):String{
    var i=value+1;var result=""
    while(i>0){i--;result=('A'+(i%26))+result;i/=26}
    return result
}
private fun excelNumber(value:String):String? {
    val clean=value.trim()
    if(clean.length>15||clean.startsWith('+')||clean.removePrefix("-").matches(Regex("""0\d.*""")))return null
    return clean.numberOrNull()?.readableDecimal()
}
private fun XmlPack.writeSheet(title:String,content:String){
    val rows=draftRows(content)
    val width=rows.maxOf{it.size}
    val main="xl/workbook.xml"
    relationships("","officeDocument" to main)
    relationships(main,"worksheet" to "worksheets/sheet1.xml","styles" to "styles.xml")
    val name=title.replace(Regex("""[\\/:*?\[\]']"""),"_").officeCut(31).ifBlank{"工作表"}
    part(main,"spreadsheetml.sheet.main+xml","""<workbook xmlns="$bookNs" xmlns:r="$docNs"><sheets><sheet name="${name.xmlText()}" sheetId="1" r:id="rId1"/></sheets></workbook>""")
    val fonts="""<fonts count="2"><font><sz val="11"/><color rgb="FF352E29"/><name val="Microsoft YaHei"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Microsoft YaHei"/></font></fonts>"""
    val fills="""<fills count="4"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF586345"/><bgColor indexed="64"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF6F3EB"/><bgColor indexed="64"/></patternFill></fill></fills>"""
    fun xf(font:Int,fill:Int)= """<xf numFmtId="0" fontId="$font" fillId="$fill" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment vertical="center" wrapText="1"/></xf>"""
    val style="""<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3">${xf(0,0)}${xf(1,2)}${xf(0,3)}</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>"""
    part("xl/styles.xml","spreadsheetml.styles+xml","""<styleSheet xmlns="$bookNs">$fonts$fills$style</styleSheet>""")
    val widths=IntArray(width){13}
    rows.forEach{row->row.forEachIndexed{c,s->widths[c]=maxOf(widths[c],(s.officeWidth()+5).coerceAtMost(48))}}
    val cols=widths.mapIndexed{idx,w->"""<col min="${idx+1}" max="${idx+1}" width="$w" customWidth="1"/>"""}.joinToString("")
    val table=buildString{
        rows.forEachIndexed{y,row->
            val lines=row.mapIndexed{j,v->v.lines().sumOf{l->1+l.officeWidth()/(widths[j]-2)}}.maxOrNull()?:1
            val height=if(y==0)maxOf(30,lines*18)else maxOf(24,lines*18)
            append("""<row r="${y+1}" ht="${height.coerceAtMost(400)}" customHeight="1">""")
            val style=if(y==0)1 else if(y%2==0)2 else 0
            row.forEachIndexed{x,v->
                val pos=colLetters(x)+(y+1)
                val number=if(y==0)null else excelNumber(v)
                append("""<c r="$pos" s="$style" """)
                if(number!=null)append("""t="n"><v>$number</v></c>""")
                else append("""t="inlineStr"><is><t xml:space="preserve">${v.xmlText()}</t></is></c>""")
            }
            append("</row>")
        }
    }
    val range="A1:"+colLetters(width-1)+rows.size
    val pane="""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>"""
    part("xl/worksheets/sheet1.xml","spreadsheetml.worksheet+xml","""<worksheet xmlns="$bookNs"><sheetPr><pageSetUpPr fitToPage="1"/></sheetPr><dimension ref="$range"/>$pane<cols>$cols</cols><sheetData>$table</sheetData><autoFilter ref="$range"/><pageSetup orientation="landscape" fitToWidth="1" fitToHeight="0"/></worksheet>""")
}
data class OfficeDraft(val title:String,val type:OfficeType,val text:String) {
    val fileName get()=officeSafeName(title)+"."+type.ext
    fun validate(){
        need(title.isNotBlank()&&title.length<=100&&title.none{it.code<32},"请填写 1 到 100 字的标题")
        need(text.isNotBlank(),"请填写要写入的正文")
        text.workBounded()
        if(type in listOf(OfficeType.CSV,OfficeType.XLS))draftRows(text)
        if(type==OfficeType.PPT)deckPages(title,text)
    }
    fun write(out:OutputStream){
        validate()
        when(type){
            OfficeType.DOC->XmlPack(out).use{it.writeWord(title,text)}
            OfficeType.XLS->XmlPack(out).use{it.writeSheet(title,text)}
            OfficeType.PPT->XmlPack(out).use{it.writeDeck(title,text)}
            OfficeType.CSV->out.bufferedWriter().use{w->
                w.write("\ufeff")
                draftRows(text).forEach{row->w.write(row.joinToString(","){safeCsvCell(it)}+"\r\n")}
            }
            OfficeType.MD,OfficeType.TXT->out.use{it.write(text.utf())}
            OfficeType.PDF->throw UserIssue("PDF 需在手机排版")
        }
    }
}

