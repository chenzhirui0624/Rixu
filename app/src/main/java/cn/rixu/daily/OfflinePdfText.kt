package cn.rixu.daily

import android.content.Context
import android.os.ParcelFileDescriptor
import android.system.Os
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.RandomAccessRead
import com.tom_roush.pdfbox.pdfparser.PDFParser
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.*

/**
 * Only reached in the separate PDF process. Use a consistent reader on all APIs.
 * Certain API 36 builds stop at a decimal when extracting table rows. Opening the reader
 * does not load the extraction engine. Use one position-independent descriptor,
 * a fixed read buffer, and a single traversal for the whole document.
 */
internal class OfflinePdfText(private val ctx:Context,private val descriptor:ParcelFileDescriptor):Closeable{
    private var pages:List<String>?=null
    private var tried=false
    fun words(index:Int,total:Int):String?{
        if(total !in 1..120||index !in 0 until total)return null
        if(!tried){
            tried=true
            pages=try{read(total)}catch(e:Exception){
                if(BuildConfig.DEBUG)android.util.Log.w("PageParse",e.javaClass.simpleName+" @ "+e.stackTrace.take(2).joinToString())
                null
            }catch(_:LinkageError){null}
        }
        return pages?.getOrNull(index)
    }
    override fun close(){pages=null;tried=true;descriptor.close()}
    private fun read(count:Int):List<String>{
        PDFBoxResourceLoader.init(ctx.applicationContext)
        return ReadWindow(ParcelFileDescriptor.dup(descriptor.fileDescriptor)).use{source->
            val parser=PDFParser(source)
            parser.parse()
            parser.pdDocument.use{doc->
                check(!doc.isEncrypted&&doc.currentAccessPermission.canExtractContent()&&doc.numberOfPages==count)
                val sink=PageWriter(count)
                val reader=object:PDFTextStripper(){
                    override fun startPage(page:PDPage){
                        sink.select(currentPageNo-1)
                        super.startPage(page)
                    }
                }
                reader.sortByPosition=true
                reader.writeText(doc,sink)
                sink.done()
            }
        }
    }
    private class PageWriter(count:Int):Writer(){
        private val out=Array(count){StringBuilder()}
        private var cursor=0
        private var left=workCharLimit+1
        fun select(i:Int){check(i in out.indices);cursor=i}
        override fun write(chars:CharArray,offset:Int,len:Int){
            if(len>left)throw IOException("Beyond extract limit")
            out[cursor].append(chars,offset,len)
            left-=len
        }
        override fun flush()=Unit
        override fun close()=Unit
        fun done()=out.map{it.toString().trim()}
    }
}

/** pread leaves PdfRenderer's file position untouched, including on Android O. */
internal class ReadWindow(private val input:ParcelFileDescriptor):RandomAccessRead{
    private val size=input.statSize
    private val buffer=ByteArray(32*1024)
    private var origin=0L
    private var length=0
    private var cursor=0L
    private var closed=false
    override fun length()=size
    override fun getPosition()=cursor
    override fun isEOF()=cursor>=size
    override fun isClosed()=closed
    override fun available()=(size-cursor).coerceIn(0L,Int.MAX_VALUE.toLong()).toInt()
    override fun seek(position:Long){
        if(position !in 0..size||closed)throw IOException("Invalid file position")
        cursor=position
    }
    private fun index():Int{
        if(closed)throw IOException("Already closed")
        if(isEOF)return -1
        if(cursor<origin||cursor>=origin+length){
            origin=cursor-(cursor%buffer.size)
            length=try{Os.pread(input.fileDescriptor,buffer,0,buffer.size,origin)}
                catch(e:android.system.ErrnoException){throw IOException(e)}
            if(cursor>=origin+length)throw EOFException()
        }
        return (cursor-origin).toInt()
    }
    override fun peek():Int{
        val i=index()
        return if(i<0)-1 else buffer[i].toInt() and 255
    }
    override fun read():Int=peek().also{if(it>=0)cursor++}
    override fun rewind(bytes:Int)=seek(cursor-bytes)
    override fun read(data:ByteArray)=read(data,0,data.size)
    override fun read(data:ByteArray,offset:Int,len:Int):Int{
        if(offset<0||len<0||offset>data.size-len)throw IndexOutOfBoundsException()
        if(len==0)return 0
        var n=0
        while(n<len){
            val i=index()
            if(i<0)break
            val part=minOf(length-i,len-n)
            buffer.copyInto(data,offset+n,i,i+part)
            cursor+=part
            n+=part
        }
        return if(n>0)n else -1
    }
    override fun readFully(bytes:Int):ByteArray{
        if(bytes<0||bytes>available()||bytes>16*1024*1024)throw EOFException()
        return ByteArray(bytes).also{if(read(it)!=bytes)throw EOFException()}
    }
    override fun close(){if(!closed){closed=true;input.close()}}
}
