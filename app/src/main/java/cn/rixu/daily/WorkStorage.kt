package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import java.io.*
import java.security.MessageDigest
import java.security.DigestOutputStream
import java.util.Locale
import java.util.zip.*
import kotlinx.coroutines.*

internal const val fileLimit=24
internal const val outputLimit=160L*1024*1024
internal fun sameWorkFile(a:Uri,b:Uri):Boolean {
    if(a==b)return true
    return a.authority==b.authority&&runCatching{DocumentsContract.getDocumentId(a)==DocumentsContract.getDocumentId(b)}.getOrDefault(false)
}
internal fun Context.checkWorkUri(uri:Uri){
    need(uri.scheme=="content"&&!uri.authority.isNullOrBlank()&&!uri.authority.orEmpty().substringAfterLast('@').startsWith("$packageName.",ignoreCase=true),"请在系统文件选择器中选择文档")
}
internal fun Context.workFile(uri:Uri):OfficeFile {
    checkWorkUri(uri)
    val changed=DocumentsContract.Document.COLUMN_LAST_MODIFIED
    val cursor=try{contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE,changed),null,null,null)}
        catch(_:IllegalArgumentException){contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE),null,null,null)}
    return cursor?.use{q->
        if(!q.moveToFirst())return@use null
        val n=q.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val size=q.getColumnIndex(OpenableColumns.SIZE)
        val title=if(n>=0)q.getString(n) else null
        val date=q.getColumnIndex(changed)
        OfficeFile(uri.toString(),title?.take(240)?:"文件",if(size>=0&&!q.isNull(size))q.getLong(size)else -1L,
            if(date>=0&&!q.isNull(date))q.getLong(date)else 0L)
    }?:throw UserIssue("无法读取文件名称，请换一个存储位置")
}
internal fun Context.folderFiles(uri:Uri):List<OfficeFile>{
    checkWorkUri(uri)
    val root=DocumentsContract.getTreeDocumentId(uri)
    val list=DocumentsContract.buildChildDocumentsUriUsingTree(uri,root)
    val columns=arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_LAST_MODIFIED)
    val files=mutableListOf<OfficeFile>()
    val cursor=try{contentResolver.query(list,columns,null,null,null)}catch(_:IllegalArgumentException){
        contentResolver.query(list,columns.dropLast(1).toTypedArray(),null,null,null)
    }
    cursor?.use{q->
        val date=q.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while(q.moveToNext()){
            if(q.getString(3)==DocumentsContract.Document.MIME_TYPE_DIR)continue
            val id=q.getString(0)?:continue
            val name=q.getString(1)?:continue
            if(name.startsWith("."))continue
            val file=DocumentsContract.buildDocumentUriUsingTree(uri,id)
            files+=OfficeFile(file.toString(),name.take(240),if(q.isNull(2))-1L else q.getLong(2),if(date>=0&&!q.isNull(date))q.getLong(date)else 0L)
            need(files.size<=600,"文件夹超过 600 项，请用「添加文件」直接多选")
        }
    }?:throw UserIssue("未能打开文件夹")
    return files.sortedBy{it.name.lowercase(Locale.ROOT)}
}
internal fun Context.officeRead(file:OfficeFile):OfficeBody {
    val uri=Uri.parse(file.uri);checkWorkUri(uri)
    need(file.size<=48L*1024*1024,"读取正文限 48 MB，仍可选择复制或打包")
    return input(uri).use{src->
        if(file.ext=="pdf"){
            pdfWorkText(src)
        }else file.readOffice(src)
    }
}
internal fun Context.pdfWorkText(src:InputStream):OfficeBody {
    try{
        val out=StringBuilder();var count=0
        val pages=mutableListOf<String>()
        PageLease.open(this,src,48L*1024*1024).use{pdf->
            need(pdf.count in 1..120,"请先把 PDF 拆成每份不超过 120 页")
            for(i in 0 until pdf.count){
                val text=pdf.words(i).replace('\u0000','\uFFFD');pages+=text
                if(text.isNotBlank()){
                    out.append("# 第 ${i+1} 页\n").append(text).append("\n\n");count++
                    need(out.length<=workCharLimit,officeLarge)
                }
            }
            need(count>0,"没有找到可选文字，请改用文字版 PDF。扫描件可以在资料夹查看。")
            return OfficeBody(out.toString().trimEnd(),note="从 ${pdf.count} 页中读取 $count 页的文字。未做图片识别，分栏顺序请核对。",pages=pages)
        }
    }catch(t:UserIssue){throw t}catch(t:Exception){throw UserIssue("无法读取这份 PDF，请检查文件权限、密码或格式")}
}
internal fun Context.pdfForOffice(d:OfficeDraft,output:OutputStream,grid:Int=0,printOnly:Boolean=grid>0){
    d.validate()
    val main=resources.getFont(R.font.misans_regular)
    val bold=resources.getFont(R.font.misans_demibold)
    fun paint(size:Float,t:Typeface,col:Int)=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{typeface=t;textSize=size;color=col;fontFeatureSettings=PDF_FEATURES}
    val dark=0xff3c2d25.toInt();val olive=0xff586345.toInt()
    val hint=paint(10f,main,olive)
    val body=paint(12.5f,main,dark)
    val head=paint(16f,bold,olive)
    val title=paint(22f,bold,dark)
    val rule=Paint().apply{color=0xffdfd4c4.toInt();strokeWidth=0.8f}
    val pdf=PdfDocument()
    try{
        var n=0
        fun next():PdfDocument.Page{
            need(++n<=150,"排版超过 150 页，请将正文分成几份")
            val p=pdf.startPage(PdfDocument.PageInfo.Builder(595,842,n).create())
            p.canvas.apply{
                drawColor(Color.WHITE)
                drawLine(52f,783f,543f,783f,rule)
                printString(d.title.officeCut(29),52f,803f,hint,printOnly)
                printString(n.toString(),518f,803f,hint,printOnly)
            }
            return p
        }
        var page=next();var y=55f
        var open=true
        try{
            fun placed(value:String,style:TextPaint){
                if(value.isBlank()){y+=7;return}
                val layout=StaticLayout.Builder.obtain(value,0,value.length,style,491).setIncludePad(false).setLineSpacing(4f,1.17f).build()
                var line=0
                while(line<layout.lineCount){
                    val start=layout.getLineTop(line)
                    val minLines=if(style===body)1 else 2
                    if(y+minLines*style.textSize*1.65f>=756f){
                        pdf.finishPage(page);open=false;page=next();open=true;y=55f
                    }
                    var end=line+1
                    while(end<layout.lineCount&&layout.getLineBottom(end)-start+y<=756f)end++
                    val h=layout.getLineBottom(end-1)-start
                    page.canvas.apply{save();clipRect(52f,y,543f,y+h);translate(52f,y-start)
                        if(printOnly){
                            for(at in line until end){
                                val text=value.substring(layout.getLineStart(at),layout.getLineVisibleEnd(at))
                                printString(text,layout.getLineLeft(at),layout.getLineBaseline(at).toFloat(),style)
                            }
                        }else layout.draw(this)
                        restore()}
                    y+=h+7;line=end
                }
                if(style===title){page.canvas.drawLine(52f,y,543f,y,rule);y+=15}
            }
            placed(d.title,title)
            val table=if(printOnly)null else OfficePdfTable.from(d.text,main,bold)
            if(table!=null){
                val header=table.layout(0)
                for(index in 1 until table.rows.size){
                    val item=table.layout(index)
                    val first=index==1
                    val newPage=y+item.height+(if(first)header.height else 0)>758f
                    if(newPage){
                        pdf.finishPage(page);open=false;page=next();open=true;y=55f
                    }
                    if(first||newPage)y=table.place(page.canvas,header,y)
                    need(y+item.height<=760f,"单元格文字太长，请先另存为 Excel")
                    y=table.place(page.canvas,item,y)
                }
            }else d.text.lineSequence().forEachIndexed{i,l->
                if(i!=0||l.headingText()!=d.title){
                    val heading=l.trimStart().startsWith('#')
                    placed(if(heading)l.headingText()else l.replace("\t","   "),if(heading)head else body)
                }
            }
        }finally{if(open)pdf.finishPage(page)}
        if(grid!=0){
            require(grid in 1..4000)
            for(portion in answerPages(grid)){
                val p=next()
                try{p.canvas.answerGrid(portion,grid,head,hint,rule)}
                finally{pdf.finishPage(p)}
            }
        }
        pdf.writeTo(output)
    }finally{pdf.close()}
}


internal data class FileCopy(val src:OfficeFile,val name:String,val dir:String=""){
    val destination get()=if(dir.isEmpty())name else "$dir/$name"
    val mime get()=OfficeType.byExt(src.ext)?.mime?:MimeTypeMap.getSingleton().getMimeTypeFromExtension(src.ext)?:"application/octet-stream"
}
internal enum class Filing(val label:String){COPY("复制"),SORT("分类复制"),RENAME("批量改名"),ZIP("打包 ZIP")}
internal fun OfficeFile.bucket()=when(ext){
    "doc","docx","odt","rtf"->"文档"
    "xls","xlsx","csv","tsv","ods"->"表格"
    "ppt","pptx","odp"->"演示"
    "pdf"->"PDF"
    "jpg","jpeg","png","gif","heic","webp"->"图片"
    "md","txt"->"笔记"
    "mp3","m4a","mp4","mov","wav"->"音视频"
    "zip","7z","rar"->"压缩包"
    else->"其他"
}
internal fun workCopies(files:List<OfficeFile>,mode:Filing,prefix:String="",names:List<String>?=null):List<FileCopy>{
    need(files.isNotEmpty()&&files.size<=fileLimit,"请先选择 1 至 $fileLimit 份文件")
    need(names==null||names.size==files.size,"文件名数量与文件不符")
    val assigned=mutableSetOf<String>()
    return files.mapIndexed{i,f->
        val dir=if(mode==Filing.SORT)f.bucket()else ""
        val suffix=if(f.ext.isNotBlank())"."+officeSafeName(f.name.substringAfterLast('.'),14)else ""
        val proposed=names?.get(i)?:when(mode){
            Filing.RENAME->prefix.ifBlank{"资料"}+"_"+(i+1).toString().padStart(2,'0')
            else->f.stem
        }
        val base=officeSafeName(proposed)
        var result=base+suffix
        var j=1
        while(!assigned.add("$dir/$result".lowercase(Locale.ROOT))){j++;result="$base ($j)$suffix"}
        FileCopy(f,result,dir)
    }
}
private const val saveError="未能完整保存，请检查所选目录和剩余空间。原件不受影响。"
private val blackHole=object:OutputStream(){override fun write(b:Int)=Unit;override fun write(b:ByteArray,off:Int,len:Int)=Unit}
internal fun Context.verifyResult(uri:Uri,count:Long,digest:ByteArray) {
    val hash=MessageDigest.getInstance("SHA-256")
    val n=input(uri).use{it.copyLimited(blackHole,outputLimit+1024*1024,hash)}
    need(count==n&&MessageDigest.isEqual(digest,hash.digest()),saveError)
}
internal fun Context.zipWork(plan:List<FileCopy>,out:OutputStream){
    need(plan.isNotEmpty(),"没有可打包的文件")
    var total=0L
    ZipOutputStream(BufferedOutputStream(out)).use{zip->
        for(item in plan){
            val uri=Uri.parse(item.src.uri);checkWorkUri(uri)
            zip.putNextEntry(ZipEntry(item.destination))
            val n=input(uri).use{it.copyLimited(zip,outputLimit-total)}
            need(item.src.size<0L||item.src.size==n,"源文件已变化，请重新选择")
            total+=n
            zip.closeEntry()
        }
    }
}
/** Only create new children. Refuse collisions and verify the bytes re-opened from the provider. */
internal suspend fun Context.copyWork(plan:List<FileCopy>,into:Uri):List<String>{
    checkWorkUri(into)
    val root=DocumentFile.fromTreeUri(this,into)?:throw UserIssue("请选择目标文件夹")
    need(root.isDirectory&&root.canWrite(),"请授权一个可写的文件夹")
    val cache=hashMapOf("" to root)
    val messages=mutableListOf<String>()
    for(item in plan){
        currentCoroutineContext().ensureActive()
        var created:DocumentFile?=null
        try{
            val src=Uri.parse(item.src.uri);checkWorkUri(src)
            need(item.name!="."&&item.name!=".."&&item.name.none{it in "\\/"}&&item.dir.none{it in "\\/."},"请选用简单文件名")
            val dest=cache.getOrPut(item.dir){(root.findFile(item.dir)?:root.createDirectory(item.dir))?.takeIf{it.isDirectory}?:throw UserIssue("无法创建分类目录")}
            if(dest.findFile(item.name)!=null){
                messages+="同名跳过 · "+item.destination;continue
            }
            need(item.src.size<=outputLimit,"单份文件超过 160 MB")
            val copy=dest.createFile(item.mime,item.name)?:throw UserIssue("目录不允许新建文件")
            need(plan.none{sameWorkFile(Uri.parse(it.src.uri),copy.uri)},"请另选存放副本的目录")
            created=copy
            val hash=MessageDigest.getInstance("SHA-256")
            val n=input(src).use{f->output(copy.uri).use{f.copyLimited(it,outputLimit,hash)}}
            need(item.src.size<0L||item.src.size==n,"源文件已变化")
            verifyResult(copy.uri,n,hash.digest())
            messages+="已校验 · "+(if(item.dir.isBlank())"" else item.dir+"/")+(copy.name?:item.name)
        }catch(e:Exception){
            if(e is CancellationException)throw e
            val removed=created?.let{runCatching{it.delete()}.getOrNull()}
            messages+="未完成 · "+item.destination+"\n"+explain(e,saveError)+if(removed==false)" 请检查目标文件。" else ""
        }
    }
    return messages
}


/** The temporary export is encrypted under a throwaway key. Only a verified export is reported as saved. */
internal class StagedOffice private constructor(
    val name:String,val mime:String,val size:Long,val detail:String,
    private val cache:File,private val secret:ByteArray,private val sha:ByteArray,
    private val originals:List<OfficeFile>
):Closeable {
    fun checksum()=sha.copyOf()
    private fun open()=streamingKey(secret).newDecryptingStream(cache.inputStream().buffered(),"work-v1".utf())
    internal fun <T> inspect(block:(InputStream)->T):T=open().use(block)
    fun save(c:Context,uri:Uri){
        c.checkWorkUri(uri)
        need(originals.none{sameWorkFile(Uri.parse(it.uri),uri)},"请更换文件名，保留原件")
        val existing=runCatching{c.workFile(uri)}.getOrNull()
        need(existing==null||existing.size<=0,"所选文件已有内容，请另存一个新文件")
        open().use{src->c.output(uri).use{out->need(src.copyLimited(out,outputLimit+1024*1024)==size,saveError)}}
        c.verifyResult(uri,size,sha)
    }
    override fun close(){cache.delete();secret.fill(0)}
    companion object{
        fun cleanup(c:Context){
            c.cacheDir.listFiles()?.filter{it.name.startsWith("workbox-")&&it.name.endsWith(".secured")&&it.lastModified()<now()-86400000L}?.forEach{it.delete()}
        }
        fun prepare(c:Context,name:String,mime:String,originals:List<OfficeFile>,writer:(OutputStream)->String):StagedOffice{
            cleanup(c)
            val tmp=File.createTempFile("workbox-",".secured",c.cacheDir)
            val secret=randomBytes(32)
            try{
                val md=MessageDigest.getInstance("SHA-256")
                var count=0L
                val stream=streamingKey(secret).newEncryptingStream(tmp.outputStream().buffered(),"work-v1".utf())
                val details=DigestOutputStream(stream,md).use{target->
                    val wrapper=object:FilterOutputStream(target){
                        override fun write(b:Int){target.write(b);count++}
                        override fun write(b:ByteArray,off:Int,len:Int){target.write(b,off,len);count+=len;need(count<=outputLimit+1024*1024,saveError)}
                        override fun close(){flush()}
                    }
                    writer(wrapper)
                }
                need(count>0L,saveError)
                return StagedOffice(name,mime,count,details,tmp,secret,md.digest(),originals)
            }catch(t:Throwable){tmp.delete();secret.fill(0);throw t}
        }
        fun draft(c:Context,d:OfficeDraft,files:List<OfficeFile>)=prepare(c,d.fileName,d.type.mime,files){out->
            if(d.type==OfficeType.PDF)c.pdfForOffice(d,out)else d.write(out)
            if(d.type==OfficeType.PPT)"共 ${deckPages(d.title,d.text).size} 页" else if(d.type in listOf(OfficeType.XLS,OfficeType.CSV))"共 ${draftRows(d.text).size} 行" else "正文 ${d.text.length} 个字符"
        }
        fun archive(c:Context,plan:List<FileCopy>,title:String)=prepare(c,officeSafeName(title.ifBlank{"资料"})+".zip","application/zip",plan.map{it.src}){out->
            c.zipWork(plan,out);"共 ${plan.size} 份文件"
        }
        fun patched(c:Context,f:OfficeFile,e:TextChange)=prepare(c,officeSafeName(f.stem)+"_修改."+f.ext,OfficeType.byExt(f.ext)?.mime?:"text/plain",listOf(f)){out->
            val uri=Uri.parse(f.uri);c.checkWorkUri(uri)
            val hits=c.input(uri).use{f.patchText(it,out,e)}
            "已替换 $hits 处文字，保留原件"
        }
    }
}

