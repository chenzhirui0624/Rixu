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

import android.speech.RecognizerIntent
import android.app.Activity
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor

@Composable internal fun MissionPage(d:Dest){
    val s=ui;val w=s.board;val a=w.agent
    val run=a.history.firstOrNull{it.id==d.id}
    when{
        d.name=="assistant"->ChatHome(w,a)
        d.name=="assistantTools"->AgentHome(w,a)
        d.name=="assistantRecipes"->Recipes(a)
        run==null->Pad("工作助手"){Hint("这次工作的临时内容已清理。");Inline("回到工作助手"){s.tab("assistant")}}
        d.name=="missionEdit"->EditMove(a,run,d.num)
        d.name=="flowAdd"->EditMove(a,run,d.num,d.text)
        d.name=="flowEdit"->EditRun(run)
        d.name=="flowSave"->SaveFlow(run)
        else->MissionPanel(a,run)
    }
}
private data class JobExample(val label:String,val prompt:String,val icon:Int,val range:AgendaSpan=AgendaSpan.NONE,
                              val model:Boolean=false,val body:Boolean=false,val attach:Boolean=false)
private val examples=listOf(
    JobExample("文件归档","按月份整理所选文件，再做一份 Excel 文件清单",R.drawable.ic_folder,attach=true),
    JobExample("安排明天","明早九点提醒我核对材料，然后添加明天下午三点的待办准备周会",R.drawable.ic_sunrise),
    JobExample("写工作周报","用待办做一份工作周报，再写一份 Excel 待办清单",R.drawable.ic_calendar_week,AgendaSpan.PREVIOUS),
    JobExample("专心一会儿","开始二十五分钟专注，然后打开英语",R.drawable.ic_focus_2),
    JobExample("表格合并","合并表格并去重，然后分列统计，再打包所有成品",R.drawable.ic_chart_bar,attach=true),
    JobExample("出门前","明天十点日历事件参加交流会，然后用地图搜索国家图书馆",R.drawable.ic_map),
    JobExample("起草邮件","起草邮件：确认会议时间，正文：你好，想和你确认一下明天的会议时间，谢谢。",R.drawable.ic_send),
    JobExample("英语晨练","明天八点提醒我背单词，然后打开英语",R.drawable.ic_headphones),
    JobExample("从会议到行动","阅读会议记录，先拟一份含结论、分歧和后续安排的 Word 纪要，再把我负责的行动逐条转成待办，日期不明确就先问我。",R.drawable.ic_file_check,model=true,body=true,attach=true),
    JobExample("日程留白","查看今天的待办，找一段至少 40 分钟的空档安排整理笔记。先检查时间冲突，必要时问我。",R.drawable.ic_clock,AgendaSpan.TODAY,true),
    JobExample("把数据讲清楚","比较两张表的关键变化，先核对口径，再生成 Excel 对比表和三页 PPT 汇报，标注材料不全的地方。",R.drawable.ic_chart_line,model=true,body=true,attach=true),
    JobExample("整理工作交接","把最近七天的待办按进度和下一步整理成一封交接邮件草稿，收件人留空，另存一份速记。",R.drawable.ic_notes,AgendaSpan.PREVIOUS,true)
)
private const val jobPrefix="助手指令 · "
private fun MissionSession.example(x:JobExample){
    template(x.prompt,x.range,x.model,x.body)
    if(s.page.name=="assistant"){chat.trimContext();chat.localOnly=!x.model}
    if(x.attach&&s.board.files.isEmpty())s.notify("请再选择要处理的文件")
}
@Composable private fun Recipes(a:MissionSession){
    val s=ui
    val personal=book.notes.filter{it.kind=="模板"&&it.title.startsWith(jobPrefix)}
    Pad("常用指令"){
        if(personal.isNotEmpty()){
            Label("我保存的指令")
            personal.asReversed().forEach{n->
                Line(n.title.removePrefix(jobPrefix),n.body,R.drawable.ic_pin){
                    a.template(n.body);s.back()
                }
            }
            Inline("管理速记和模板",icon=R.drawable.ic_notes){s.open("notes")};Gap()
        }
        for(mode in listOf(false,true)){
            Label(if(mode)"让模型一起做"else "本机就能做")
            examples.filter{it.model==mode}.forEach{x->
                Line(x.label,x.prompt,x.icon){s.back();a.example(x)}
            }
            Gap()
        }
        SheetNote{
            Txt("怎么组合",bold=true);Gap(7)
            Hint("用「然后」或分号隔开各步。可以先定日程、整理文件，再把草稿交给其他应用。点选指令后可改字和日期。")
            Gap(10)
            Hint("可以打开的设置\n"+systemPanels.joinToString("、"))
            Gap(10)
            Hint("可以直达的页面\n"+agentPages.keys.joinToString("、"))
        }
    }
}
@Composable private fun AgentHome(w:Workbench,a:MissionSession){
    val s=ui;val focus=LocalFocusManager.current
    val cfg by produceState<ApiLink?>(null,s.externalReturn){
        value=withContext(Dispatchers.IO){runCatching{s.r.vault.link(WORK_SLOT)}.getOrNull()}
    }
    var agendaOpen by rememberSaveable{mutableStateOf(false)}
    var more by rememberSaveable{mutableStateOf(false)}
    val keyboard=WindowInsets.ime.getBottom(LocalDensity.current)>0
    val speak=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){response->
        if(response.resultCode==Activity.RESULT_OK){
            val text=response.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if(!text.isNullOrBlank())a.query=(a.query+if(a.query=="")text else " "+text).officeCut(4000)
            else s.notify("没有听清，请再试一次")
        }
    }
    WorkLaunchers(w){open,folder->
        Pad("更多工具",s.pages.size>1,actions={
            if(a.history.isNotEmpty()||a.query.isNotBlank()||w.files.isNotEmpty()||a.carry!=""||a.material!="")Tool(R.drawable.ic_eraser,"清理本次工作"){
                if(a.history.any{it.active})s.notify("请先暂停正在进行的工作")
                else s.confirm("清理本次工作？","清理这次的临时步骤和所选文件。已保存的文件和记录不变。","清理",true){a.clear();w.files.clear()}
            }
            Tool(R.drawable.ic_layout_list,"快捷流程"){s.open("flows")}
            Tool(R.drawable.ic_settings_2,"工作助手设置"){s.open("officeApi")}
        }){
            val working=a.history.firstOrNull{it.active}
            if(working!=null)Line(working.elapsedTitle,working.input.question,R.drawable.ic_hourglass){s.open("mission",working.id)}
            Row(verticalAlignment=Alignment.CenterVertically){
                for((i,t) in listOf("本机执行","模型规划").withIndex()){
                    val selectedNow=a.online==(i==1)
                    Column(Modifier.clickable(role=Role.Tab){a.online=i==1}.semantics{selected=selectedNow}
                        .padding(end=20.dp,top=2.dp,bottom=5.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Txt(t,size=16,color=if(selectedNow)pens.ink else pens.soft,bold=selectedNow)
                        Gap(5);Box(Modifier.width(23.dp).height(2.dp).background(if(selectedNow)pens.rust else pens.paper,corner))
                    }
                }
                Spacer(Modifier.weight(1f))
                if(a.online)Inline(if(cfg==null)"配置"else "切换",icon=R.drawable.ic_key){s.open("officeApi")}
            }
            if(a.online){
                val model=cfg
                Hint(if(model==null)"用你在模型中心配置的服务"else model.model+" · "+model.host())
            }
            Gap(10)
            Column(Modifier.fillMaxWidth().background(pens.white,corner).border(1.dp,pens.rule,corner).padding(14.dp,12.dp)){
                if(a.carry!=""){
                    Row(Modifier.fillMaxWidth().background(pens.wash,corner),verticalAlignment=Alignment.CenterVertically){
                        Space();Txt("附有上次要求和结果",Modifier.weight(1f),14)
                        Tool(R.drawable.ic_x,"不带上次内容",size=17){a.carry=""}
                    };Gap(8)
                }
                val place=when{
                    a.carry!=""->"补充要求，或说说哪些步骤需要改…"
                    a.online->"把记录整理成会议纪要，建好后续待办，再起草一封邮件…"
                    else->"明早九点提醒我交材料，然后开始二十五分钟专注"
                }
                BasicTextField(a.query,{if(it.length<=4000)a.query=it},
                    modifier=Modifier.fillMaxWidth().heightIn(min=if(keyboard)48.dp else 78.dp,max=168.dp)
                        .semantics{contentDescription="工作要求"},
                    cursorBrush=SolidColor(pens.olive),
                    textStyle=TextStyle(fontSize=17.sp,lineHeight=27.sp,fontFamily=readingFont,color=pens.ink),
                    decorationBox={edit->Box{if(a.query.isEmpty())Txt(place,size=16,color=pens.soft);edit()}})
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Tool(R.drawable.ic_mic,"语音输入"){
                        s.confirm("使用手机语音输入？","将调用系统语音识别服务，优先使用离线识别。部分服务会联网处理声音，识别后仍可编辑。","开始说话"){
                            runCatching{speak.launch(voiceRequest())}.onFailure{s.notify("当前手机没有可用的语音识别服务，可用键盘输入")}
                        }
                    }
                    Tool(R.drawable.ic_folder,"选文件夹"){folder()}
                    Tool(R.drawable.ic_file_plus,"添加文件"){open()}
                    Spacer(Modifier.weight(1f))
                    Primary(if(!a.online)"看步骤"else if(cfg==null)"选模型" else "核对",Modifier.widthIn(min=84.dp),
                        icon=R.drawable.ic_arrow_up_right,enabled=working==null&&(a.query.isNotBlank()||a.online&&cfg==null)){
                        focus.clearFocus()
                        if(a.online&&cfg==null)s.open("officeApi")else a.prepare()
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Inline(if(a.agenda==AgendaSpan.NONE)"选择待办范围"else a.agenda.label+"的待办",icon=R.drawable.ic_calendar){agendaOpen=!agendaOpen}
                Spacer(Modifier.weight(1f))
                if(a.query.isNotBlank())Inline("存为指令",icon=R.drawable.ic_pin){
                    val text=a.query.trim()
                    s.confirm("保存为常用指令？","只把指令文字存为速记模板，随个人备份一起导出。下次手动选择日期范围、附件和模型。","保存"){
                        s.update{b->if(b.notes.any{it.title.startsWith(jobPrefix)&&it.body==text})b else b.copy(notes=b.notes+Note(
                            title=jobPrefix+text.lineSequence().first().officeCut(32),body=text,kind="模板"))}
                        s.notify("已存到常用指令")
                    }
                }
            }
            if(agendaOpen){
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    AgendaSpan.entries.forEach{item->Pick(item.label,item==a.agenda){a.agenda=item;agendaOpen=false}}
                }
                Gap(9);Hint("只查看所选日期里普通待办的标题、时间和状态，隐藏关联日记的条目。")
                Gap(5)
            }
            MaterialActions(a)
            if(w.files.isNotEmpty()){
                if(a.online)Flag("附上文件文字",a.useBody,"关闭时只提供名称，下一步可逐份核对"){a.useBody=it}
                Line("已选 ${w.files.size} 份文件",w.files.take(3).joinToString("、"){it.name},R.drawable.ic_folder,value=if(more)"收起"else "查看"){
                    more=!more
                }
                if(more)WorkList(w,open,folder)
            }
            if(a.query.isNotBlank()||a.carry.isNotBlank()||a.material.isNotBlank())Inline("开始新任务",icon=R.drawable.ic_plus){a.empty();w.files.clear();focus.clearFocus()}
            if(!keyboard){
                if(a.history.isNotEmpty()){
                    Label("最近工作","仅本次打开期间")
                    for(run in a.history.filter{it!==working}){
                        Line(run.input.question.officeCut(44),run.elapsedTitle,if(run.local)R.drawable.ic_list_check else R.drawable.ic_cloud){
                            s.open("mission",run.id)
                        }
                    }
                }
                Line("快捷流程","编辑顺序、添加操作，下次复用",R.drawable.ic_layout_list,value=if(book.flows.isEmpty())"7 个示例"else "我的 ${book.flows.size} 套"){s.open("flows")}
                Headline("常用指令",trail={Inline("全部",icon=R.drawable.ic_chevron_right){s.open("assistantRecipes")}})
                val quick=if(a.online)examples.takeLast(4) else examples.take(4)
                quick.chunked(2).forEach{pair->
                    Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        for(x in pair){
                            Row(Modifier.weight(1f).heightIn(min=53.dp).clip(corner).background(pens.wash)
                                .clickable{a.example(x)}.padding(horizontal=11.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                                Glyph(x.icon,20);Space(8);Txt(x.label,size=15,bold=true)
                            }
                        }
                    }
                    Gap(9)
                }
                Line("随手工具","倒排计划、跨时区会议、计算和文字整理",R.drawable.ic_calculator){s.open("kit")}
                Line("手机上的快捷入口","下拉面板、选中文字、从其他应用分享",R.drawable.ic_wand){s.open("quickAccess")}
                Line("文件工坊","编辑、转换、整理 Office 文档",R.drawable.ic_file_text){s.open("workStudio")}
                Line("新建文稿","Word、Excel、PPT 和格式模板",R.drawable.ic_writing){s.open("workTools")}
                Line("用清单写工作报告","自己勾选要写进报告的事项",R.drawable.ic_notebook){s.open("workReport")}
                w.cards.forEach{c->Line(c.caption,c.status.ifBlank{c.label},if(c.ai)R.drawable.ic_cloud else R.drawable.ic_file_text){w.see(c)}}
                Gap(13)
                Hint(if(a.online)"核对后才发送到你选的模型。结果需要你确认，外部操作逐项打开。"else
                    "用「然后」连接多步。本机解析不调用模型，点「看步骤」后还能调整。")
            }
        }
    }
}
