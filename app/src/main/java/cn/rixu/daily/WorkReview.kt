@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package cn.rixu.daily

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable internal fun WorkReview(w:Workbench){
    val s=ui;val request=w.review?:return
    val api=w.confirmedModel?:return
    val total=request.data.sumOf{it.text.length}
    val valid=request.valid()
    GuardBack({w.forgetReview();s.back()}){
        BaseList("核对发送内容",bottom={BottomSave("确认发送",valid){
            s.confirm("向 ${api.host()} 发送？",
                "模型 ${api.model}\n本次包含工作要求、${request.data.size} 个名称和最多 $total 个正文字符。"+if(api.tools)
                    "模型按需读取这批材料，最多请求 6 次，服务商可能计费。生成的操作仍由你确认。" else "将一次发送预览中的文字，服务商可能计费。",
                "发送"){w.runOnline()}
        }}){
            item{
                SheetNote{
                    Txt(api.host(),bold=true)
                    Gap(4);Hint(api.model+" · "+if(api.tools)"可分步读取" else "一次发送文字")
                    Gap(4);Hint("只提供下面的文件名和文字。请先删去姓名、联系方式等不需要的内容。")
                }
                Label("工作要求")
                Field(request.question,"写下要求",Modifier.fillMaxWidth().heightIn(max=142.dp),multi=true,minLines=2,limit=4000){w.review=request.copy(question=it)}
                if(request.data.isNotEmpty()){
                    Label("材料","$total / $agentCharBudget 字符")
                    Inline("只发文件名",icon=R.drawable.ic_eraser){w.review=request.copy(data=request.data.map{it.copy(text="")})}
                }
            }
            itemsIndexed(request.data,key={_,r->r.id}){idx,item->
                fun update(new:WorkExcerpt){
                    val rows=request.data.toMutableList()
                    rows[idx]=new;w.review=request.copy(data=rows)
                }
                Gap(9);Rule()
                Label(if(item.id=="draft")"上次文稿" else "材料 ${idx+1}","${item.text.length} 字符")
                Field(item.name,"发送时显示的名称",limit=240){update(item.copy(name=it))}
                Gap(7)
                if(item.info!=""){Hint(item.info);Gap(6)}
                if(item.text.length<item.fullLength&&item.text.isNotEmpty()){Hint("仅会提供框内的节选，原材料共 ${item.fullLength} 字符。",color=pens.rust);Gap(7)}
                if(item.text.isEmpty())Hint("不提供正文",color=pens.olive)
                else{
                    Field(item.text,"正文",Modifier.fillMaxWidth().heightIn(max=260.dp),multi=true,minLines=3,limit=agentCharBudget){update(item.copy(text=it))}
                    Inline("移除正文",color=pens.rust){update(item.copy(text=""))}
                }
            }
            item{
                if(!valid){Gap(8);Hint("请核对任务、材料名与文字总量。",color=pens.rust)}
                Gap(16);Hint("原文件不会上传。与宠物的聊天、日记和待办不会作为工作材料。")
            }
        }
    }
}
@Composable internal fun WorkRun(w:Workbench){
    GuardBack({w.cancelRun()}){
        Pad(if(w.running)"正在处理" else "处理暂停"){
            Gap(10);Txt(w.review?.question.orEmpty(),bold=true)
            Gap(22)
            if(w.running)LinearProgressIndicator(Modifier.fillMaxWidth())
            Gap()
            w.progress.forEachIndexed{i,line->
                Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                    Glyph(if(i==w.progress.lastIndex&&w.running)R.drawable.ic_clock else R.drawable.ic_check,17)
                    Space();Txt(line,size=15)
                }
            }
            Gap()
            if(w.runError!=""){Hint(w.runError,color=pens.rust);Gap()}
            Primary(if(w.running)"停止处理" else "返回核对材料",outline=true){w.cancelRun()}
            Gap(9);Hint("停止后不会继续请求，服务商已经收到的内容无法收回。")
        }
    }
}
@Composable internal fun WorkSaveStatus(c:WorkCard){
    val s=ui
    if(c.status.isNotBlank()){
        Gap(10)
        SheetNote{
            Txt(c.status,bold=true,color=pens.olive)
            c.saved?.let{(location,mime)->
                Inline("用其他应用打开",icon=R.drawable.ic_external_link){
                    val intent=Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(location),mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching{s.app.startActivity(intent)}.onFailure{s.notify("没有找到支持此格式的应用，请在文件管理器中打开")}
                }
            }
        }
    }
}
@Composable internal fun WorkExport(w:Workbench,source:WorkCard?){
    val s=ui;val item=w.result?:return
    val card=source?:return
    val make=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(item.mime)){uri->
        if(uri!=null)s.work("正在写入并重新校验"){
            val name=withContext(Dispatchers.IO){item.save(s.app,uri);s.app.fileName(uri)}
            card.status="已保存并校验 · $name";card.saved=uri.toString() to item.mime
            item.close();w.result=null
            s.working="";s.back();s.notify("已保存并校验","打开"){
                val intent=Intent(Intent.ACTION_VIEW).setDataAndType(uri,item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching{s.app.startActivity(intent)}.onFailure{s.notify("请从文件管理器打开")}
            }
        }
    }
    GuardBack({item.close();w.result=null;s.back()}){
        Pad("另存副本"){
            Gap(15);Glyph(R.drawable.ic_file_check,33);Gap()
            Txt(item.name,size=21,bold=true);Gap(5)
            Hint(item.detail+" · "+sizeText(item.size))
            Gap(24);Primary("选择保存位置",icon=R.drawable.ic_folder){make.launch(item.name)}
            Gap(13);Hint("选择新文件名，保留源文件。导出的文件可以在日序之外打开，请保存在可信的位置。")
        }
    }
}

