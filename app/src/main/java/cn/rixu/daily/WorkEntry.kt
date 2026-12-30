@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package cn.rixu.daily

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*


@Composable internal fun MaterialActions(a:MissionSession){
    val s=ui
    var edit by rememberSaveable{mutableStateOf(false)}
    if(a.material==""&&!edit){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Inline("附上文字",icon=R.drawable.ic_text_plus){edit=true}
            Inline("从截图提取",icon=R.drawable.ic_photo){s.open("captureText")}
        }
    }else{
        SheetNote{
            Row(verticalAlignment=Alignment.CenterVertically){
                Txt("文字材料",Modifier.weight(1f),16,bold=true)
                Inline(if(edit)"收起"else "编辑"){edit=!edit}
                Tool(R.drawable.ic_x,"不带这份材料"){
                    if(a.material=="")edit=false
                    else s.confirm("移除文字材料？","只移除此处的文字，已做的工作不受影响。","移除"){a.material="";edit=false}
                }
            }
            if(edit){
                Field(a.material,"在这里粘贴会议记录、消息或草稿",Modifier.fillMaxWidth().heightIn(max=242.dp),
                    multi=true,minLines=3,limit=CLIP_MAX){a.material=it}
                Gap(6);Hint("${a.material.length} / $CLIP_MAX 字")
            }else Txt(a.material.officeCut(130),size=15,lines=4)
            if(a.material.isNotBlank()){
                Gap(8)
                if(a.online)Hint("材料会进入下一步的发送预览，可在那里删减。")
                else{
                    Hint("选择操作加入指令。按行提取待办，识别到的日期请再核对。")
                    Gap(8)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf("提取待办" to "从材料提取待办","速记" to "材料存为速记","邮件" to "材料写进邮件",
                            "Word" to "材料导出为Word","摘要" to "材料转为摘要","分享" to "分享材料文字").forEach{(label,cmd)->
                            val active=cmd in a.query.split("然后")
                            Pick(label,active){
                                val current=a.query.trim().split("然后").filter{it.isNotBlank()}
                                val value=(if(active)current-cmd else current+cmd).joinToString("然后")
                                if(value.length<=4000)a.query=value
                            }
                        }
                    }
                }
            }
        }
        Gap(7)
    }
}
@Composable internal fun QuickAccess(){
    val s=ui;val c=LocalContext.current
    Pad("手机上的快捷入口"){
        Headline("下拉就能打开")
        SheetNote{
            Txt("日序助手",bold=true)
            Gap(5);Hint("从手机顶部下拉，编辑快捷开关，将「日序助手」拖进常用区。点一下就能回到助手。")
            if(android.os.Build.VERSION.SDK_INT>=33){
                Gap(10);Primary("添加快捷开关",icon=R.drawable.ic_wand){
                    c.installQuickWork{s.notify(it)}
                }
            }
        }
        Label("从其他应用开始")
        Line("选中一段文字","在文本菜单找「日序助手」，有时在更多里。可整理、翻译，也可把修改结果交还给支持替换的输入框。",R.drawable.ic_text_plus,arrow=false)
        Line("接收分享","在系统分享菜单中选日序。文件可批量处理，文字可作为指令的材料或直接另存文稿。",R.drawable.ic_file_text,arrow=false)
        Line("用语音输入","点输入框下方的麦克风。语音转成文字后仍然可以编辑。",R.drawable.ic_mic,arrow=false)
        Gap(11)
        Hint("以上入口由系统和来源应用提供。日序不会在后台读取其他应用、监听剪贴板或自动点按。")
    }
}
