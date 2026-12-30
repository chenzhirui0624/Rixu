package cn.rixu.daily

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/** Search across styled text runs but never across paragraphs, cells or breaks. */
data class TextChange(val before:String,val after:String) {
    fun check(){
        need(before.isNotBlank()&&before.length<=200&&after.length<=360,"查找文字限 1 至 200 个字，替换内容最多 360 字")
        need(before!=after&&listOf(before,after).none{s->s.any{it.code<32}},"请填写同一行中需要替换的文字")
    }
}
private fun Node.tag()=localName?:nodeName.substringAfter(':')
private class RunPatch(val edit:TextChange){
    var hits=0
    private val group=mutableListOf<Element>()
    var added=0
    private fun flush(){
        if(group.isEmpty())return
        val texts=group.map{it.textContent.orEmpty()}
        val old=texts.joinToString("")
        if(edit.before !in old){group.clear();return}
        val ranges=mutableListOf<Pair<Int,Int>>()
        var at=old.indexOf(edit.before)
        while(at>=0){
            val end=at+edit.before.length
            ranges+=at to end
            hits++;added+=maxOf(edit.after.length-edit.before.length,0)
            need(hits<=20000&&added<=workCharLimit,officeLarge)
            at=old.indexOf(edit.before,end)
        }
        var base=0;var j=0
        group.forEachIndexed{i,node->
            val t=texts[i];val end=base+t.length
            val next=buildString{
                var pos=base
                while(j<ranges.size&&ranges[j].first<end){
                    val (start,until)=ranges[j]
                    if(pos<start)append(old,pos,start)
                    if(start>=base)append(edit.after)
                    pos=until
                    if(until>end)break
                    j++
                }
                if(pos<end)append(old,pos,end)
            }
            if(t!=next){
                node.textContent=next
                if(next.isNotEmpty()&&(next.first().isWhitespace()||next.last().isWhitespace()))
                    node.setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve")
            }
            base=end
        }
        group.clear()
    }
    private fun visit(node:Node,depth:Int){
        need(depth<=96,invalidOffice)
        val tag=node.tag()
        if(tag in setOf("br","tab","cr","p","is","si","tc","c","tr","fldChar","rPh","instrText","fld","del","drawing","txbxContent"))flush()
        if(tag=="rPh"||tag=="del"||tag=="instrText")return
        if(tag=="t"&&node is Element){group+=node;return}
        var child=node.firstChild
        while(child!=null){
            if(child.nodeType==Node.ELEMENT_NODE)visit(child,depth+1)
            child=child.nextSibling
        }
        if(tag in setOf("p","is","si","tc","c","drawing","txbxContent"))flush()
    }
    fun part(bytes:ByteArray):ByteArray{
        val xml=officeXml(bytes)
        need(xml.count{it=='<'}<=85000,"这个文档的排版过于复杂，请缩小文件后重试")
        val before=hits
        val parser=DocumentBuilderFactory.newInstance().apply{isNamespaceAware=true;isExpandEntityReferences=false}
            .newDocumentBuilder().apply{setEntityResolver{_,_->throw SAXException("No external entities")}}
        val doc=parser.parse(InputSource(StringReader(xml)))
        visit(doc.documentElement,0);flush()
        if(before==hits)return bytes
        val result=ByteArrayOutputStream()
        TransformerFactory.newInstance().newTransformer().apply{
            setOutputProperty(OutputKeys.ENCODING,"UTF-8")
            setOutputProperty(OutputKeys.INDENT,"no")
        }.transform(DOMSource(doc),StreamResult(result))
        return result.toByteArray()
    }
}
internal fun OfficeFile.patchText(source:InputStream,out:OutputStream,change:TextChange):Int{
    change.check()
    need(ext in listOf("docx","xlsx","pptx","txt","md"),"支持 DOCX、PPTX、XLSX 文字和 TXT、MD 的替换")
    if(ext=="txt"||ext=="md"){
        val base=workText(source.limited(1024*1024)).workBounded()
        var cursor=0;var total=0
        while(true){
            val i=base.indexOf(change.before,cursor)
            if(i<0)break
            total++;cursor=i+change.before.length
        }
        need(total>0,"没找到要替换的文字，请核对空格和大小写")
        need(base.length+total.toLong()*(change.after.length-change.before.length)<=workCharLimit,officeLarge)
        val text=base.replace(change.before,change.after).workBounded()
        out.use{it.write(text.utf())}
        return total
    }
    val editor=RunPatch(change)
    try{
        ZipOutputStream(BufferedOutputStream(out)).use{z->
            walkOffice(source){path,part->
                need(!path.endsWith("vbaProject.bin",true)&&!path.startsWith("_xmlsignatures/"),"请先去除宏或电子签名，再另存文档")
                z.putNextEntry(ZipEntry(path))
                val patch=when(ext){
                    "docx"->path=="word/document.xml"
                    "xlsx"->path=="xl/sharedStrings.xml"||path.startsWith("xl/worksheets/sheet")&&path.endsWith(".xml")
                    else->path.startsWith("ppt/slides/slide")&&path.endsWith(".xml")
                }
                if(patch)z.write(editor.part(part.limited(5*1024*1024)))else part.copyTo(z)
                z.closeEntry()
            }
        }
    }catch(u:UserIssue){throw u}catch(e:Exception){throw UserIssue("无法保留这份文档的格式，请先确认文件未加密或损坏")}
    need(editor.hits>0,"没有找到可替换的正文文字，注意检查空格和大小写。Excel 数值和公式不变。")
    return editor.hits
}

