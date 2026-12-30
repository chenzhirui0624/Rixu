package cn.rixu.daily

import android.app.Service
import android.content.*
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.*
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.*

/**
 * Parse the supplied PDF in a non-exported, isolated process. The only input
 * is a read-only descriptor, never a user URI or a database key. In particular,
 * on Android O a bad document can leave Pdfium's process-wide error set for
 * subsequent unrelated documents. Releasing the binding retires that process.
 */
class PageService:Service(){
    private class Pages(private val pdf:PdfRenderer,private val text:OfflinePdfText):IPageBook.Stub(){
        private var closed=false
        @Synchronized override fun count()=if(closed)0 else pdf.pageCount
        @Synchronized override fun page(index:Int,requestedWidth:Int):Bitmap?{
            if(index !in 0 until count())return null
            return try{
                pdf.openPage(index).use{p->
                    val w=p.width.toFloat().coerceAtLeast(1f);val h=p.height.toFloat().coerceAtLeast(1f)
                    val f=minOf(requestedWidth.coerceIn(880,2000)/w,2450f/h,sqrt(3400000f/w/h))
                    val image=Bitmap.createBitmap(max(1,(w*f).roundToInt()),max(1,(h*f).roundToInt()),Bitmap.Config.ARGB_8888)
                    image.eraseColor(Color.WHITE)
                    p.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    image
                }
            }catch(_:Exception){null}
        }
        @Synchronized override fun words(index:Int):String?{
            if(index !in 0 until count())return null
            return text.words(index,count())
        }
        @Synchronized override fun close(){
            if(!closed){closed=true;runCatching{text.close()};runCatching{pdf.close()}}
        }
    }
    private val host=object:IPageHost.Stub(){
        override fun open(source:ParcelFileDescriptor):IPageBook?{
            return try{
                check(Binder.getCallingUid()!=android.os.Process.myUid())
                check(source.statSize in 1..MAX_FILE)
                // On recent Android versions PdfRenderer may take ownership of
                // the raw FD at construction. Retain our separate reader first.
                val text=OfflinePdfText(this@PageService,ParcelFileDescriptor.dup(source.fileDescriptor))
                try{Pages(PdfRenderer(source),text)}
                catch(e:Exception){text.close();throw e}
            }catch(_:Exception){runCatching{source.close()};null}
        }
    }
    override fun onBind(intent:Intent):IBinder=host
}

/** All calls, including unbind, are made from the caller's worker thread. */
internal class PageLease private constructor(private val ctx:Context):ServiceConnection,Closeable{
    private val ready=CountDownLatch(1)
    @Volatile private var host:IPageHost?=null
    private var doc:IPageBook?=null
    private var bound=false
    var count=0;private set
    override fun onServiceConnected(name:ComponentName,service:IBinder){
        host=IPageHost.Stub.asInterface(service);ready.countDown()
    }
    override fun onServiceDisconnected(name:ComponentName){host=null;ready.countDown()}
    override fun onBindingDied(name:ComponentName)=onServiceDisconnected(name)
    override fun onNullBinding(name:ComponentName)=onServiceDisconnected(name)

    private fun connect(source:ParcelFileDescriptor){
        val intent=Intent(ctx,PageService::class.java)
        bound=if(Build.VERSION.SDK_INT>=29){
            ctx.bindIsolatedService(intent,Context.BIND_AUTO_CREATE,"p"+serial.incrementAndGet(),ctx.mainExecutor,this)
        }else ctx.bindService(intent,this,Context.BIND_AUTO_CREATE)
        need(bound&&ready.await(12,TimeUnit.SECONDS)&&host!=null,"阅读器暂时没有启动，请重新打开这份资料")
        val book=host?.open(source)?:throw UserIssue(unreadable)
        doc=book
        count=book.count()
        need(count>0,"PDF 没有可阅读的页面")
    }
    @Synchronized fun draw(index:Int,width:Int):Bitmap?=doc?.page(index,width)
    @Synchronized fun words(index:Int):String=doc?.words(index)?:throw UserIssue("第 ${index+1} 页无法读取，请检查文件或先另存为 PDF")
    @Synchronized override fun close(){
        try{runCatching{doc?.close()}}finally{
            doc=null
            if(bound){bound=false;runCatching{ctx.unbindService(this)}}
            host=null
        }
    }
    companion object{
        private const val unreadable="无法打开 PDF，请检查文件是否加密或损坏"
        private val serial=AtomicLong()
        fun open(c:Context,src:InputStream,limit:Long=MAX_FILE):PageLease{
            check(Looper.myLooper()!=Looper.getMainLooper())
            val fdFile=File.createTempFile("reader-",".tmp",c.cacheDir)
            val lease=PageLease(c.applicationContext)
            var complete=false
            try{
                ParcelFileDescriptor.open(fdFile,ParcelFileDescriptor.MODE_READ_ONLY).use{fd->
                    FileOutputStream(fdFile).use{sink->
                        need(fdFile.delete(),"无法创建临时页面，请检查手机存储")
                        src.copyLimited(sink,limit)
                    }
                    try{lease.connect(fd)}
                    catch(e:RemoteException){throw UserIssue("文档读取中断，请关闭后重新打开")}
                }
                complete=true
                return lease
            }finally{
                if(!complete)lease.close()
                fdFile.delete()
            }
        }
    }
}
