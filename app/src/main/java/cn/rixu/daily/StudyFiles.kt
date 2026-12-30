package cn.rixu.daily

import android.graphics.Bitmap
import java.io.Closeable
import java.nio.charset.Charset
import java.net.URI

enum class MaterialType{PDF,PICTURE,TEXT}
fun MediaRef.format():MaterialType{
    val ext=name.substringAfterLast('.', "").lowercase()
    return when{
        type=="application/pdf"||ext=="pdf"->MaterialType.PDF
        type.startsWith("image/")||ext in listOf("jpg","jpeg","png","webp","bmp","heic","heif")->MaterialType.PICTURE
        type.startsWith("text/")||ext in listOf("md","txt","csv")->MaterialType.TEXT
        else->throw UserIssue("请选择 PDF、图片、纯文本或 Markdown 文件")
    }
}
fun String.validLink():Boolean = this==""||runCatching{
    val url=URI(this)
    url.scheme?.lowercase() in setOf("http","https")&&!url.host.isNullOrBlank()&&url.userInfo==null
}.getOrDefault(false)
fun Resource.bookmark()=reviewPage.takeIf{it>0}?:page
fun Resource.description()=listOf(year,area,category).joinInfo()
fun Resource.matches(query:String)=query.isBlank()||listOf(title,year,area,category,notes,link,file?.name.orEmpty()).any{it.contains(query,true)}
    ||annotations.values.any{it.contains(query,true)}
fun Resource.annotate(n:Int,text:String)=copy(page=n,annotations=if(text.isBlank())annotations-n else annotations+(n to text),modified=now())

/** Decodes only the current page. A temporary seekable file is unlinked while its descriptor is still open. */
class StudyDocument private constructor(val count:Int,private val pdf:PageLease?=null,val texts:List<String>?=null):Closeable{
    val hasPages get()=pdf!=null
    @Volatile var closed=false;private set
    @Synchronized override fun close(){if(!closed){closed=true;pdf?.close()}}
    @Synchronized fun draw(index:Int,width:Int):Bitmap?{
        if(closed||pdf==null||index !in 0 until count)return null
        return pdf.draw(index,width)
    }
    companion object{
        internal fun preview(c:android.content.Context,f:StagedOffice):StudyDocument{
            val reader=f.inspect{PageLease.open(c,it,outputLimit)}
            return StudyDocument(reader.count,reader)
        }
        fun open(files:Filespace,m:MediaRef):StudyDocument {
            return when(m.format()){
                MaterialType.PICTURE->{files.photo(m,160).recycle();StudyDocument(1)}
                MaterialType.TEXT->{
                    need(m.bytes<=8*1024*1024,"单份文本最多 8 MB，请拆分后导入")
                    val raw=files.read(m).use{it.limited(8*1024*1024)}
                    val initial=raw.toString(Charsets.UTF_8)
                    val text=when{
                        raw.size>=2&&raw[0]==0xff.toByte()&&raw[1]==0xfe.toByte()->raw.toString(Charsets.UTF_16LE)
                        raw.size>=2&&raw[0]==0xfe.toByte()&&raw[1]==0xff.toByte()->raw.toString(Charsets.UTF_16BE)
                        '\ufffd' in initial->raw.toString(Charset.forName("GB18030"))
                        else->initial
                    }.removePrefix("\uFEFF").replace("\r\n","\n")
                    need(text.isNotBlank()&&!text.contains('\u0000'),"文本为空或格式不兼容，请转成 UTF-8 纯文本")
                    val pages=ArrayList<String>()
                    var i=0
                    while(i<text.length){
                        var end=(i+1050).coerceAtMost(text.length)
                        if(end<text.length){
                            val prev=text.lastIndexOf('\n',end-1)
                            if(prev>i+660)end=prev+1
                            if(text[end-1].isHighSurrogate())end--
                        }
                        pages.add(text.substring(i,end));i=end
                    }
                    StudyDocument(pages.size,texts=pages)
                }
                MaterialType.PDF->{
                    val reader=files.read(m).use{PageLease.open(files.c,it)}
                    StudyDocument(reader.count,reader)
                }
            }
        }
    }
}

