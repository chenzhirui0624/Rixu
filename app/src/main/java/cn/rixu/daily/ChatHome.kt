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


import android.app.Activity
import android.speech.RecognizerIntent
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

private enum class ChatPanel{ATTACH,MODEL,OPTIONS,HISTORY,RANGE,TEXT}
private data class ServiceChoice(val model:ApiLink?,val failed:Boolean=false)
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ChatHome(w:Workbench,a:MissionSession){
    val s=ui
    val chat=a.chat
    val keyboard=LocalSoftwareKeyboardController.current
    val focused=LocalFocusManager.current
    val service by produceState<ServiceChoice?>(null,s.externalReturn){
        value=withContext(Dispatchers.IO){
            try{ServiceChoice(s.r.vault.link(WORK_SLOT))}
            catch(e:CancellationException){throw e}
            catch(e:Exception){ServiceChoice(null,true)}
        }
    }
    val target=service?.model?.takeUnless{chat.localOnly}
    val editable=!chat.busy
    var panel by remember{mutableStateOf<ChatPanel?>(null)}
    val input=remember{FocusRequester()}
    val speak=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){response->
        if(response.resultCode==Activity.RESULT_OK){
            val text=response.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if(text.isNullOrBlank())s.notify("没听清，可以再试一次")
            else a.query=(a.query+if(a.query.isEmpty())text else " "+text).officeCut(4000)
        }
    }
    fun voice(){
        s.confirm("使用手机语音输入？","优先使用离线识别。部分系统服务可能联网处理语音，识别结果还可以编辑。","开始说话"){
            runCatching{speak.launch(voiceRequest())}.onFailure{s.notify("当前手机没有语音识别服务，请用键盘输入")}
        }
    }
    fun dismiss(){focused.clearFocus();keyboard?.hide()}
    fun sheet(id:ChatPanel){dismiss();panel=id}
    val hasAttachments=w.files.isNotEmpty()||a.agenda!=AgendaSpan.NONE||a.material.isNotBlank()
    fun submit(){
        if(!editable||service==null)return
        if(service?.failed==true&&!chat.localOnly){s.notify("暂时无法读取模型设置，请重新选择服务");return}
        dismiss();chat.send(target)
    }
    val list=rememberLazyListState()
    val ime=WindowInsets.ime.getBottom(LocalDensity.current)>0
    val compact=LocalConfiguration.current.screenHeightDp<550||ime
    val last=chat.turns.lastOrNull()
    LaunchedEffect(chat.thread,chat.jump,ime,last?.id){
        if(chat.turns.isNotEmpty()){
            withFrameNanos{}
            list.scrollToItem(chat.turns.lastIndex)
        }
    }
    val saveAs=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->
        val file=chat.choosing
        chat.choosing=null
        val uri=r.data?.data
        if(file!=null&&uri!=null&&r.resultCode==Activity.RESULT_OK)chat.save(file,uri)
    }
    fun save(f:ChatFile){
        chat.choosing=f
        try{saveAs.launch(ActivityResultContracts.CreateDocument(f.value.mime).createIntent(s.app,f.value.name))}
        catch(e:Exception){chat.choosing=null;s.notify("找不到系统文件选择器")}
    }
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        val run=chat.folder;chat.folder=null
        if(run!=null&&uri!=null)chat.attachOutput(run,uri)
    }
    WorkLaunchers(w){files,directory->
        Column(Modifier.fillMaxSize()){
            Row(Modifier.fillMaxWidth().heightIn(min=if(compact)45.dp else 57.dp)
                .padding(start=if(s.pages.size==1)20.dp else 3.dp,end=6.dp),verticalAlignment=Alignment.CenterVertically){
                if(s.pages.size>1)Tool(R.drawable.ic_arrow_left,"返回",color=pens.ink){s.back()}
                Txt("工作助手",Modifier.weight(1f),if(compact)19 else 23,serif=true,lines=1)
                Tool(R.drawable.ic_history,"对话记录",color=pens.soft,size=21){sheet(ChatPanel.HISTORY)}
                Tool(R.drawable.ic_edit,"新对话",color=pens.ink,enabled=editable,size=21){dismiss();chat.open()}
                Tool(R.drawable.ic_dots,"更多",color=pens.ink,size=23){sheet(ChatPanel.OPTIONS)}
            }
            Box(Modifier.fillMaxWidth().weight(1f)){
                if(chat.turns.isEmpty()&&!ime){
                    ChatGreeting(hasAttachments,target!=null,files)
                }else if(chat.turns.isNotEmpty()){
                    LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(start=19.dp,end=19.dp,top=10.dp,bottom=14.dp)){
                        items(chat.turns,key={it.id}){turn->
                            ChatBubbles(chat,turn,target,save=::save,choose={run->
                                chat.folder=run;folder.launch(null)
                            },retry={
                                a.query=turn.question
                                input.requestFocus()
                            })
                        }
                    }
                    val jumpDown by remember{derivedStateOf{
                        list.canScrollForward&&(list.layoutInfo.visibleItemsInfo.lastOrNull()?.let{
                            it.index<list.layoutInfo.totalItemsCount-1||it.offset+it.size-list.layoutInfo.viewportEndOffset>620
                        }?:false)
                    }}
                    val scope=rememberCoroutineScope()
                    if(jumpDown)Tool(R.drawable.ic_chevron_down,"回到最新回复",Modifier.align(Alignment.BottomCenter)
                        .padding(bottom=5.dp).size(38.dp).clip(CircleShape).background(pens.white).border(1.dp,pens.rule,CircleShape)){
                        scope.launch{list.animateScrollToItem(chat.turns.lastIndex,Int.MAX_VALUE/8)}
                    }
                }
            }
            if(editable&&chat.turns.isEmpty()&&hasAttachments&&a.query.isBlank()&&!ime){
                val samples=when{
                    a.agenda!=AgendaSpan.NONE->listOf("看看有哪些待办","导出待办清单")
                    w.files.any{it.ext in setOf("xlsx","csv","tsv")}->listOf("分析这份表格","找出重复行","合并表格并去重")
                    else->listOf("概括主要内容","提取要点","整理成 Word")
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=15.dp,vertical=6.dp),
                    horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    for(entry in samples)Box(Modifier.clip(CircleShape).background(pens.wash).clickable{a.query=entry}
                        .padding(horizontal=13.dp,vertical=9.dp)){Txt(entry,size=14,color=pens.olive)}
                }
            }
            val tall=LocalConfiguration.current.screenHeightDp<420
            Column(Modifier.padding(start=13.dp,end=13.dp,top=4.dp,bottom=if(ime)6.dp else 12.dp)
                .fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(pens.white)
                .border(1.dp,pens.rule, RoundedCornerShape(24.dp)).padding(horizontal=8.dp,vertical=6.dp)){
                if(hasAttachments)AttachmentStrip(w,a,{sheet(ChatPanel.TEXT)},{sheet(ChatPanel.RANGE)})
                val placeholder=when{
                    hasAttachments->"想让我怎么处理？"
                    chat.turns.isEmpty()->"发消息，或添加文件…"
                    else->"接着问，或说说怎么改…"
                }
                BasicTextField(value=a.query,onValueChange={
                    if(it.length<=4000)a.query=it
                    else if(it.length<=CLIP_MAX&&a.material.isBlank()&&editable){
                        a.material=it;a.query="";s.notify("长文字已作为材料附上")
                    }else s.notify("输入较长，可以分段发给我")
                },modifier=Modifier.fillMaxWidth().focusRequester(input).padding(start=10.dp,end=9.dp,top=6.dp,bottom=4.dp)
                    .heightIn(min=if(tall)27.dp else 35.dp).semantics{contentDescription="输入消息"},
                    cursorBrush=SolidColor(pens.olive),maxLines=if(tall)2 else if(compact)3 else 5,
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Default),
                    textStyle=TextStyle(fontFamily=readingFont,color=pens.ink,fontSize=17.sp,lineHeight=25.sp),
                    decorationBox={edit->Box{if(a.query.isEmpty())Txt(placeholder,size=16,color=pens.soft,lines=1);edit()}})
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Tool(R.drawable.ic_plus,"更多附件",Modifier.size(41.dp),color=pens.ink,enabled=editable){sheet(ChatPanel.ATTACH)}
                    Inline("文件",color=pens.ink,icon=R.drawable.ic_file_plus,enabled=editable){dismiss();files()}
                    Space(2)
                    Row(Modifier.weight(1f).heightIn(min=42.dp).clip(CircleShape)
                        .clickable(role=Role.Button,enabled=editable){
                            if(service?.model==null&&!chat.localOnly){dismiss();s.open("officeApi")}else sheet(ChatPanel.MODEL)
                        }
                        .padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
                        val title=target?.model?:when{
                            service==null->"读取设置"
                            service?.failed==true->"检查设置"
                            chat.localOnly->"仅本机"
                            else->"接入模型"
                        }
                        Txt(title,Modifier.weight(1f,false),13,color=if(target==null)pens.soft else pens.olive,lines=1)
                        Space(3);Glyph(R.drawable.ic_chevron_down,14,pens.soft)
                    }
                    Tool(R.drawable.ic_mic,"语音输入",Modifier.size(42.dp),color=pens.soft,enabled=editable,click=::voice)
                    val canSend=editable&&service!=null&&(hasAttachments||a.query.isNotBlank())
                    val stopping=chat.preparing
                    Tool(if(stopping)R.drawable.ic_player_stop else R.drawable.ic_arrow_up,if(stopping)"停止回复"else "发送",
                        Modifier.padding(end=1.dp).size(42.dp).background(if(canSend||stopping)pens.olive else pens.wash,CircleShape),
                        color=pens.paper,size=21,enabled=canSend||stopping){
                        if(stopping)chat.stop()else submit()
                    }
                }
            }
        }
        val section=panel
        if(section!=null){
            val state=rememberModalBottomSheetState(skipPartiallyExpanded=true)
            ModalBottomSheet(onDismissRequest={panel=null},sheetState=state,containerColor=pens.paper,contentColor=pens.ink,
                scrimColor=androidx.compose.ui.graphics.Color(0x55271d17),dragHandle={BottomSheetDefaults.DragHandle(color=pens.rule)}){
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start=23.dp,end=23.dp,bottom=23.dp)){
                    ChatMenus(section,a,service?.model,open={to->panel=to},close={panel=null},files=files,directory=directory)
                }
            }
        }
    }
    chat.review?.let{ChatSendReview(chat,it)}
    chat.preview?.let{f->ChatFilePreview(chat,f,::save)}
}

@Composable private fun ChatGreeting(hasFiles:Boolean,linked:Boolean,files:()->Unit){
    val s=ui
    val keyboardSmall=LocalConfiguration.current.screenHeightDp<550
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        if(book.config.cat&&!keyboardSmall){
            Image(painterResource(R.drawable.cat),null,Modifier.width(130.dp).height(72.dp))
            Gap(21)
        }
        Txt(if(hasFiles)"材料放好了"else "今天想让我帮什么忙？",size=22,serif=true,align=TextAlign.Center)
        Gap(8)
        Txt(if(hasFiles)"可以直接提问，也可以继续添加文件。"else if(linked)"发一份文件，或者直接和我聊聊。"else "我能读文件、算表格，也能帮你记事。",size=15,color=pens.soft,align=TextAlign.Center)
        if(!hasFiles){
            Gap(22)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(10.dp,Alignment.CenterHorizontally),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(Modifier.clip(CircleShape).background(pens.wash).clickable(role=Role.Button,onClick=files)
                .padding(horizontal=20.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_file_plus,19);Space(8);Txt("添加文件",size=15,color=pens.olive,bold=true)
            }
            Row(Modifier.clip(CircleShape).border(1.dp,pens.rule,CircleShape).clickable(role=Role.Button){
                s.toSpeech()
            }.padding(horizontal=16.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_calendar,18);Space(7);Txt("排日程",size=15,color=pens.olive,bold=true)
            }
            }
        }
        if(!keyboardSmall)Gap(40)
    }
}


@Composable private fun AttachmentStrip(w:Workbench,a:MissionSession,edit:()->Unit,range:()->Unit){
    val chat=a.chat
    val state=rememberScrollState()
    LaunchedEffect(w.files.size,a.material,a.agenda){state.scrollTo(state.maxValue)}
    Row(Modifier.fillMaxWidth().horizontalScroll(state).padding(top=2.dp,bottom=3.dp),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        @Composable fun chip(title:String,icon:Int,tap:()->Unit,remove:()->Unit){
            Row(Modifier.clip(corner).background(pens.wash),verticalAlignment=Alignment.CenterVertically){
                Row(Modifier.clickable(enabled=!chat.busy,onClick=tap).padding(start=10.dp,top=9.dp,bottom=9.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    Glyph(icon,18);Space(6)
                    Txt(title,Modifier.widthIn(max=182.dp),14,lines=1)
                }
                Tool(R.drawable.ic_x,"移除"+title,Modifier.size(36.dp),size=16,color=pens.soft,enabled=!chat.busy,click=remove)
            }
        }
        for(f in w.files)key(f.uri){chip(f.name,R.drawable.ic_file_text,{w.viewFile(f)}){chat.remove(f)}}
        if(a.material.isNotEmpty())chip("文字 · ${a.material.length} 字",R.drawable.ic_notes,edit){
            a.material="";chat.trimContext()
        }
        if(a.agenda!=AgendaSpan.NONE)chip(a.agenda.label+"的待办",R.drawable.ic_calendar,range){
            a.agenda=AgendaSpan.NONE;chat.trimContext()
        }
    }
}
@Composable private fun ChatMenus(section:ChatPanel,a:MissionSession,target:ApiLink?,open:(ChatPanel)->Unit,
                                  close:()->Unit,files:()->Unit,directory:()->Unit){
    val s=ui;val chat=a.chat;val w=s.board
    fun go(name:String){close();s.open(name)}
    fun setAgenda(span:AgendaSpan){
        if(span!=a.agenda){a.agenda=span;chat.trimContext()};close()
    }
    when(section){
        ChatPanel.ATTACH->{
            Txt("添加材料",size=21,serif=true);Gap(8)
            Line("添加文件","可多选 Word、表格、PPT、文字版 PDF 和文本",R.drawable.ic_file_plus){close();files()}
            Line("从截图提取","识别图片里的文字或表格",R.drawable.ic_photo){go("captureText")}
            Line("粘贴长文字","最多 ${CLIP_MAX.digits()} 字",R.drawable.ic_text_plus){open(ChatPanel.TEXT)}
            Line("选择待办",icon=R.drawable.ic_calendar){open(ChatPanel.RANGE)}
            Line("选文件夹",icon=R.drawable.ic_folder){close();directory()}
        }
        ChatPanel.MODEL->{
            Txt("对话方式",size=21,serif=true);Gap()
            if(target!=null)Line(target.model,target.host(),R.drawable.ic_cloud,value=if(chat.localOnly)""else "使用中",arrow=false){
                if(chat.localOnly)chat.toggleLocal();close()
            }
            Line("仅在本机处理","摘录、查找、统计、合并文件和待办",R.drawable.ic_lock,
                value=if(chat.localOnly||target==null)"使用中"else "",arrow=false){
                if(!chat.localOnly)chat.toggleLocal();close()
            }
            Rule()
            Line(if(target==null)"接入模型"else "更换模型","使用模型中心里分给工作助手的服务",R.drawable.ic_settings_2){
                if(chat.localOnly)chat.toggleLocal()
                go("officeApi")
            }
            Hint("接入后可以连续提问、分析材料、翻译和改写。附带文件时，首次发送前会告诉你具体发送什么。")
        }
        ChatPanel.OPTIONS->{
            Txt("工作助手",size=21,serif=true);Gap(9)
            Line("保存这段对话",icon=R.drawable.ic_bookmark){close();chat.keep()}
            Line("一句话安排","用输入框里的文字排日程",R.drawable.ic_calendar){close();s.toSpeech()}
            Line("常用指令",icon=R.drawable.ic_pin){go("assistantRecipes")}
            Line("快捷流程",icon=R.drawable.ic_layout_list){go("flows")}
            Line("文件工坊",icon=R.drawable.ic_file_text){go("workStudio")}
            Line("模型中心",icon=R.drawable.ic_settings_2){go("models")}
            Line("更多工具","手动编排步骤、文件整理和手机操作",R.drawable.ic_wand){go("assistantTools")}
            if(chat.dirty||a.material.isNotEmpty()||w.files.isNotEmpty()||a.query.isNotBlank()){
                Rule()
                Inline("清理临时对话",color=pens.rust,icon=R.drawable.ic_eraser,enabled=!chat.busy&&a.history.none{it.active}){
                    close()
                    s.confirm("清理临时对话？","会关闭未另存的文稿并清空当前附件。已保存的对话、文件和待办不受影响。","清理",true){
                        chat.clear();a.empty();w.files.clear()
                    }
                }
            }
        }
        ChatPanel.TEXT->{
            var text by remember{mutableStateOf(a.material)}
            Txt("文字材料",size=21,serif=true);Gap()
            Field(text,"粘贴文稿、会议记录或消息",Modifier.fillMaxWidth().heightIn(max=240.dp),multi=true,minLines=4,limit=CLIP_MAX){text=it}
            Gap(6);Hint("${text.length.digits()} / ${CLIP_MAX.digits()} 字");Gap()
            Primary("放入对话",enabled=text.isNotBlank()){
                if(a.material!=text){a.material=text;chat.trimContext()};close()
            }
        }
        ChatPanel.RANGE->{
            Txt("选择待办",size=21,serif=true);Gap(6)
            Hint("只带上日期、时间、时长、标题和完成状态。关联日记的事项会隐藏。");Gap()
            for(item in AgendaSpan.entries){
                Line(item.label,icon=if(item==a.agenda)R.drawable.ic_circle_check else R.drawable.ic_calendar,arrow=false){
                    setAgenda(item)
                }
            }
        }
        ChatPanel.HISTORY->{
            val saved=book.conversations
            val items=(chat.recent+saved).sortedByDescending{it.modified}.distinctBy{it.id}
            Row(verticalAlignment=Alignment.CenterVertically){
                Txt("对话记录",Modifier.weight(1f),21,serif=true)
                Inline("新对话",icon=R.drawable.ic_plus,enabled=!chat.busy){close();chat.open()}
            }
            Gap(8)
            if(chat.turns.isNotEmpty()){
                Line("保存这段对话","在手机上保留文字，随备份迁移",R.drawable.ic_bookmark){
                    close();chat.keep()
                }
            }
            if(items.isEmpty())Hint("新开对话后，最近的问答会留在这里。想下次打开应用时还能找到，请先保存这段对话。")
            for(entry in items){
                val stored=saved.any{it.id==entry.id}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f).clickable(role=Role.Button,enabled=!chat.busy){
                        close();chat.open(entry)
                    }.padding(vertical=12.dp)){
                        Txt(entry.heading,bold=true,lines=2)
                        Gap(3)
                        Hint(entry.modified.stamp()+if(stored)" · 已保存"else " · 临时")
                    }
                    Tool(R.drawable.ic_trash,"删除这段对话",color=pens.soft,size=19,enabled=!chat.busy){
                        close();chat.forget(entry.id)
                    }
                }
                Rule()
            }
            if(items.isNotEmpty())Hint("只保留问答文字。临时记录会在进程结束后清除，生成的文件请单独另存。")
        }
    }
}

