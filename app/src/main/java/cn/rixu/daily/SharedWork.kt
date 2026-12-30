package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import androidx.compose.runtime.Composable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An unsolicited share is never executable input. Keep it outside the current job until accepted. */
internal data class IncomingWork(val uris:List<Uri> = emptyList(),val text:String="",val error:String="",val image:Boolean=false)

internal fun isWorkShare(intent:Intent?)=intent?.action==Intent.ACTION_SEND||intent?.action==Intent.ACTION_SEND_MULTIPLE

@Suppress("DEPRECATION")
internal fun Context.readShareIntent(intent:Intent):IncomingWork {
    if(!isWorkShare(intent))return IncomingWork(error="请从系统分享菜单选择日序")
    return try{
        val multi=intent.action==Intent.ACTION_SEND_MULTIPLE
        val streams=when {
            multi->intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else->listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        }
        val clip=intent.clipData
        val tooMany="一次最多接收 $fileLimit 份文件，请分几次分享。"
        need(streams.size<=fileLimit&&(clip?.itemCount?:0)<=fileLimit,tooMany)
        val clipped=if(clip==null)emptyList() else List(clip.itemCount){clip.getItemAt(it)}.mapNotNull{it.uri}
        val uris=(if(streams.isEmpty())clipped else streams).distinct()
        if(uris.isNotEmpty()){
            need(multi||uris.size==1,"请在文件管理器中重新多选文件再分享")
            val denied="没有收到文件的临时读取权限。请返回工作助手，用「添加文件」选择。"
            need((intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0,denied)
            for(uri in uris){
                checkWorkUri(uri)
                need(checkUriPermission(uri,Process.myPid(),Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)==PackageManager.PERMISSION_GRANTED,denied)
            }
            val image=intent.type?.startsWith("image/")==true
            need(!image||uris.size==1,"每次请只选一张截图")
            IncomingWork(uris=uris,image=image)
        }else{
            val text=(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                ?: clip?.takeIf{it.itemCount==1}?.getItemAt(0)?.text)?.toString().orEmpty()
            need(!multi&&intent.type?.startsWith("text/")==true&&text.isNotBlank(),"没有收到可用内容，请使用工作助手的「添加文件」")
            need(text.length<=workCharLimit,officeLarge)
            IncomingWork(text=text.replace("\r\n","\n").replace('\r','\n').replace("\u0000",""))
        }
    }catch(f:UserIssue){IncomingWork(error=f.detail)}
    catch(_:Exception){IncomingWork(error="无法读取这次分享，请用「添加文件」选择原件")}
}

private fun Desk.showLocalWork(){
    board.online=false
    when{
        page.name=="assistant"->Unit
        pages.size==1&&page.name in tabs->tab("assistant")
        else->open("assistant")
    }
}

@Composable internal fun ShareReview(s:Desk,packet:IncomingWork){
    if(!s.active||s.working!=""||s.check!=null||s.authBusy||s.board.running||s.board.agent.chat.busy)return
    val dismiss={s.incoming=null}
    if(packet.error.isNotEmpty()){
        Question("暂时无法接收",packet.error,"知道了",close=dismiss,yes=dismiss)
        return
    }
    if(packet.image){
        Question("从图片提取文字？","只会先在本机预览这张图片。你可以裁剪后，再决定是否发给视觉模型。","预览",
            close=dismiss){
            dismiss()
            s.showLocalWork()
            s.open("captureText")
            s.capturePreview(packet.uris.single())
        }
        return
    }
    val text=packet.text
    val w=s.board
    val files=packet.uris.isNotEmpty()
    val a=w.agent
    val old=w.files.isNotEmpty()||a.material.isNotEmpty()||a.agenda!=AgendaSpan.NONE
    val tooLong=text.length>CLIP_MAX
    val info=if(tooLong)"这段文字较长，先作为一份本地文稿打开。"
        else (if(files)"把文件放到工作助手的输入框。"else "把文字作为材料放到工作助手的输入框。")+
            "不会自动执行或发给模型。"+if(old)"会替换当前附件，保留你输入的消息。"else ""
    fun write(){
        s.showLocalWork()
        w.remember("分享的文字",emptyList(),OfficeProposal.Write(OfficeDraft("分享的文字",OfficeType.DOC,text)))
    }
    fun attach(items:List<OfficeFile>){
        w.files.clear();w.select(items)
        a.chat.trimContext()
        a.agenda=AgendaSpan.NONE;a.carry="";a.useBody=false;a.material=text
        s.showLocalWork()
    }
    Question(if(files)"接收 ${packet.uris.size} 份文件？" else "接收分享的文字？",info,"接收",
        close=dismiss,body={
            if(!files)SheetNote{
                Hint("${text.length} 字");Gap(5)
                Txt(text.officeCut(150)+if(text.length>150)"…"else "",lines=5,size=15)
                if(!tooLong)Inline("打开为 Word 文稿",icon=R.drawable.ic_file_text){dismiss();write()}
            }
        }){
        dismiss()
        if(files){
            s.work("正在核对文件名"){
                // Replace the entire selection only after every document was accepted.
                val items=withContext(Dispatchers.IO){packet.uris.map{s.app.workFile(it)}}
                attach(items)
            }
        }else if(tooLong)write()else attach(emptyList())
    }
}

