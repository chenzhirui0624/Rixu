@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package cn.rixu.daily

import android.content.Intent
import android.net.Uri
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

@Composable internal fun OfficePage(d:Dest){
    val s=ui;val w=s.board
    val card=if(d.id=="")w.current else w.cards.find{it.id==d.id}
    when(d.name){
        "workStudio"->WorkHome(w)
        "workTools"->WorkTools(w)
        "workReport"->WorkReport(w)
        "workReview"->WorkReview(w)
        "workRun"->WorkRun(w)
        "workRead"->WorkRead(w,d.text)
        "workFolder"->WorkFolder(w)
        "workExport"->WorkExport(w,card)
        else->when(val offer=card?.offer){
            is OfficeProposal.Write->WorkOutput(w,card,offer.output)
            is OfficeProposal.Tasks->WorkTasks(w,card,offer)
            is OfficeProposal.Files->WorkFiles(w,card,offer)
            is OfficeProposal.Replace->WorkPatch(w,card,offer)
            null->LaunchedEffect(Unit){s.tab("assistant")}
        }
    }
}
@Composable internal fun WorkLaunchers(w:Workbench,content:@Composable (()->Unit,()->Unit)->Unit){
    val s=ui
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->
        if(uris.isNotEmpty())s.work("添加文件"){
            need(uris.size<=fileLimit,"每次最多选择 $fileLimit 份文件")
            w.select(withContext(Dispatchers.IO){uris.map{s.app.workFile(it)}})
        }
    }
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null)s.work("读取这一层的文件名"){
            val items=withContext(Dispatchers.IO){s.app.folderFiles(uri)}
            need(items.isNotEmpty(),"这个文件夹下没有可选文件，请进入子目录选择")
            w.folder=items
            s.open("workFolder")
        }
    }
    content({pick.launch(arrayOf("*/*"))},{folder.launch(null)})
}
@Composable internal fun WorkList(w:Workbench,open:()->Unit,folder:()->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Inline("添加文件",icon=R.drawable.ic_file_plus,click=open)
        Inline("选文件夹",icon=R.drawable.ic_folder,click=folder)
    }
    if(w.files.isEmpty()){
        Hint("可多选 Word、Excel、PPT、CSV、文本及文字版 PDF")
    }else{
        w.files.forEach{f->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Row(Modifier.weight(1f).clickable{w.viewFile(f)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                    Glyph(R.drawable.ic_file_text,19);Space(9)
                    Column(Modifier.weight(1f)){
                        Txt(f.name,lines=2,size=15)
                        Hint(listOf(if(f.size>=0)sizeText(f.size)else "",if(f.readable())"点开看文字" else "可复制或打包").joinInfo())
                    }
                }
                Tool(R.drawable.ic_x,"移除"+f.name,color=pens.soft,size=18){w.files.remove(f)}
            }
            Rule()
        }
        if(w.files.size>1)Inline("移除所选的 ${w.files.size} 份文件",color=pens.soft){w.files.clear()}
    }
}
@Composable private fun WorkHome(w:Workbench){
    val s=ui;val focus=LocalFocusManager.current
    val hasKey by produceState(false,s.externalReturn,s.page.key){
        value=withContext(Dispatchers.IO){runCatching{s.r.vault.link(WORK_SLOT)!=null}.getOrDefault(false)}
    }
    val keyboard=WindowInsets.ime.getBottom(LocalDensity.current)>0
    WorkLaunchers(w){open,folder->
        Pad("文件工坊",s.pages.size>1,actions={
            if(w.cards.isNotEmpty()||w.prompt!=""||w.files.isNotEmpty()||w.carry!=null)
                Tool(R.drawable.ic_eraser,"清空本次工作"){s.confirm("清空本次工作？","会移除本次文件选择和未保存的草稿，已另存的文件不受影响。","清空",true){w.clear()}}
            Tool(R.drawable.ic_settings_2,"工作助手设置"){s.open("officeApi")}
        }){
            if(!keyboard)Gap(5)
            Row(verticalAlignment=Alignment.CenterVertically){
                listOf("本机工具","在线助手").forEachIndexed{i,v->
                    val yes=w.online==(i==1)
                    Column(Modifier.clickable(role=Role.Tab){w.online=i==1}.semantics{selected=yes}.padding(end=22.dp,top=5.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Txt(v,size=16,bold=yes,color=if(yes)pens.ink else pens.soft)
                        Gap(6);Box(Modifier.height(2.dp).width(22.dp).background(if(yes)pens.rust else pens.paper,corner))
                    }
                }
                Spacer(Modifier.weight(1f))
                if(w.online&&!hasKey)Inline("设置 API",icon=R.drawable.ic_key){s.open("officeApi")}
            }
            Gap(if(keyboard)5 else 13)
            Column(Modifier.fillMaxWidth().background(pens.white,corner).border(1.dp,pens.rule,corner).padding(horizontal=14.dp,vertical=10.dp)){
                if(w.online)w.carry?.let{d->
                    Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.background(pens.wash,corner)){
                        Space();Glyph(R.drawable.ic_file_text,19);Space()
                        Txt(d.fileName,Modifier.weight(1f),14,lines=2)
                        Tool(R.drawable.ic_x,"不带上文稿",size=18){w.carry=null}
                    };Gap(9)
                }
                val placeholder=if(w.online)"把这份会议记录整理成纪要，列出责任人和下次要确认的事。" else "合并表格并去重，或从文档提取待办"
                BasicTextField(w.prompt,{if(it.length<=4000)w.prompt=it},Modifier.fillMaxWidth().heightIn(min=if(keyboard)55.dp else 78.dp,max=158.dp)
                    .padding(top=3.dp).semantics{contentDescription="工作要求"},
                    textStyle=TextStyle(fontFamily=readingFont,color=pens.ink,fontSize=17.sp,lineHeight=26.sp),cursorBrush=SolidColor(pens.olive),
                    decorationBox={inner->Box{if(w.prompt=="")Txt(placeholder,color=pens.soft);inner()}})
                Gap(5)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    val n=w.files.size
                    Hint(if(n>0)"已选 $n 份" else if(w.online)"发送前核对" else "离线可用",Modifier.weight(1f))
                    val ready=w.prompt.isNotBlank()
                    Primary(if(w.online)"核对材料" else "开始",Modifier.widthIn(min=94.dp),icon=R.drawable.ic_arrow_up_right,enabled=ready){
                        focus.clearFocus()
                        if(w.online)w.prepareOnline()
                        else{
                            val kind=inferWork(w.prompt)
                            if(kind==null)s.confirm("这项工作需要模型","也可以用下面的本机工具做文档转换、表格统计和文件整理。切换后仍需核对材料才会发送。","切换在线"){w.online=true}
                            else w.local(kind,w.prompt)
                        }
                    }
                }
            }
            Gap(5);WorkList(w,open,folder);Gap(15)
            if(w.online){
                Label("试试这些写法")
                listOf("根据材料写一份 Word 周报，区分进展和风险。","把这份材料整理成 5 页 PPT，保留关键数字。","从会议记录提取行动项，列成待办。").forEach{q->
                    Row(Modifier.fillMaxWidth().clickable{w.prompt=q}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                        Txt(q,Modifier.weight(1f),15);Space();Glyph(R.drawable.ic_arrow_up_right,18)
                    };Rule()
                }
            }else{
                Headline("常用工具",trail={Inline("全部",icon=R.drawable.ic_chevron_right){s.open("workTools")}})
                val quick=listOf(WorkKind.DRAFT,WorkKind.STATS,WorkKind.PATCH,WorkKind.SORT)
                val icons=listOf(R.drawable.ic_writing,R.drawable.ic_chart_line,R.drawable.ic_text_plus,R.drawable.ic_folder)
                for(n in 0..1){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        for(i in 0..1){
                            val k=n*2+i
                            Row(Modifier.weight(1f).heightIn(min=53.dp).clip(corner).background(pens.wash).clickable{
                                if(k==0)s.open("workTools")else w.local(quick[k])
                            }.padding(vertical=10.dp,horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                                Glyph(icons[k],21);Space(8);Txt(quick[k].title,size=15,bold=true)
                            }
                        }
                    }
                    Gap(9)
                }
            }
            if(!w.online)Line("用清单写工作报告","选择要写进日报或周报的事项",R.drawable.ic_notebook){s.open("workReport")}
            if(w.cards.isNotEmpty()){
                Label("本次工作")
                w.cards.forEach{c->Line(c.caption,c.status.ifBlank{c.label},if(c.ai)R.drawable.ic_cloud else R.drawable.ic_file_text){w.see(c)}}
            }
            Gap(15)
            Hint(if(w.online)"只发送核对过的文件名和文字。每次提交都可以调整范围。" else "可离线使用。草稿请及时另存，或存到速记，方便下次接着写。")
        }
    }
}


@Composable internal fun WorkTools(w:Workbench){
    val s=ui
    WorkLaunchers(w){open,folder->
        Pad("全部工具"){
            Label("新建文稿")
            Choices(OfficeType.entries.map{it.title},-1){i->w.draft(OfficeType.entries[i],"")}
            Gap(8)
            Line("打开速记和模板","选择一条速记，再点「用工作助手排版」",R.drawable.ic_notes){s.open("notes")}
            Line("会议纪要模板","讨论事项、决定和后续安排",R.drawable.ic_writing){
                w.draft(OfficeType.DOC,"会议纪要","时间　${dayNow()}\n参会人　\n# 讨论事项\n- \n# 会议决定\n- \n# 下一步\n事项\t负责人\t完成时间\n待补充\t待确认\t待确认")
            }
            Line("项目进度表","可继续填写的 Excel",R.drawable.ic_calendar_week){
                w.draft(OfficeType.XLS,"项目进度","事项\t负责人\t计划日期\t状态\t备注\n待补充\t待确认\t${dayNow()}\t未开始\t")
            }
            Line("阶段汇报提纲","每个标题生成一页演示",R.drawable.ic_books){
                w.draft(OfficeType.PPT,"阶段汇报","# 本周进展\n完成了哪些工作\n# 需要协调的事\n需要谁在何时确认\n# 下周计划\n下一步安排和时间")
            }
            Gap(14);Headline("处理已有文件")
            WorkList(w,open,folder);Gap(10)
            val tools=listOf(WorkKind.TEXT to "按选择顺序合并，可转为文稿或 PDF",WorkKind.KEY to "摘录原文中的关键句",
                WorkKind.ACTION to "筛选后加入日序清单",WorkKind.PATCH to "对单个文件另存修改版",
                WorkKind.STATS to "数值个数、合计、平均值和范围",WorkKind.MERGE to "按相同列名对齐多张表",
                WorkKind.UNIQUE to "合并并去掉完全相同的行")
            tools.forEach{(action,desc)->Line(action.title,desc){w.local(action)}}
            Gap(10);Label("整理文件")
            listOf(WorkKind.LIST,WorkKind.NAME,WorkKind.SORT,WorkKind.COPY,WorkKind.ZIP).forEach{act->Line(act.title){w.local(act)}}
            Gap(12);Hint("文件操作仅新建副本。另存新文稿会按提取的文字重新排版，要保留原文件排版可选「替换文字」。")
        }
    }
}
@Composable internal fun WorkFolder(w:Workbench){
    val s=ui
    val chosen=remember{mutableStateListOf<OfficeFile>()}
    var filter by remember{mutableStateOf("")}
    val visible=w.folder.filter{it.name.contains(filter,true)}
    val maximum=fileLimit-w.files.size
    BaseList("选择文件",top={
        Column(Modifier.padding(horizontal=20.dp)){
            Gap(10);Field(filter,"按文件名筛选"){filter=it}
            Row(verticalAlignment=Alignment.CenterVertically){
                Hint("已选 ${chosen.size} / $maximum",Modifier.weight(1f))
                Inline("清空"){chosen.clear()}
                Inline("选中当前",enabled=maximum>0){chosen.clear();chosen.addAll(visible.filter{f->w.files.none{it.uri==f.uri}}.take(maximum))}
            }
        }
    },bottom={BottomSave("添加所选文件",chosen.isNotEmpty()){w.select(chosen);w.folder=emptyList();s.back()}}){
        items(visible,key={it.uri}){f->
            val selected=f in chosen
            val existing=w.files.any{it.uri==f.uri}
            Line(f.name,if(f.size<0)f.bucket()else sizeText(f.size),if(selected||existing)R.drawable.ic_square_check else R.drawable.ic_square_rounded,
                value=if(existing)"已添加" else "",arrow=false){
                    if(!existing){
                        if(selected)chosen.remove(f)else if(chosen.size<maximum)chosen.add(f)else s.notify("本次最多 $fileLimit 份")
                    }
                }
        }
    }
}
@Composable internal fun WorkRead(w:Workbench,name:String){
    val body=w.readBody?:return
    val pages=remember(body){body.text.chunked(3000)}
    BaseList("查看文字",bottom={BottomSave("另存为新文稿",body.text.isNotBlank()){
        val title=name.substringBeforeLast('.').officeCut(80)
        w.draft(if(body.grids.size==1)OfficeType.XLS else OfficeType.DOC,title,body.text)
    }}){
        item{Label(name);Hint(body.note.ifBlank{"共 ${body.text.length} 个字符"});Gap();Rule();Gap()}
        if(pages.isEmpty())item{Empty("文件中未提取到正文。")}
        items(pages){s->SelectionContainer{Txt(s)}}
    }
}


@Composable internal fun WorkReport(w:Workbench){
    val b=book
    var d by remember{mutableStateOf(dayNow())}
    var week by remember{mutableStateOf(false)}
    var spreadsheet by remember{mutableStateOf(false)}
    val dates=remember(d,week){
        val selected=d.asDay()
        val start=if(week)selected.minusDays(selected.dayOfWeek.value-1L)else selected
        List(if(week)7 else 1){start.plusDays(it.toLong())}
    }
    val period=if(week)dates.first().toString()+" 至 "+dates.last() else d
    val title=if(week)"工作周报" else "工作日报"
    val tasks=remember(dates,b.tasks,b.goals){
        dates.flatMap{day->b.dayTasks(day,true)}.filter{it.source.isBlank()}
    }
    val keys=remember(tasks){mutableStateListOf<String>().apply{addAll(tasks.filter{it.done}.map{it.id})}}
    val items=tasks.filter{it.id in keys}
    fun make(){
        val lines=buildString{
            if(spreadsheet){
                append("日期\t事项\t状态\t目标")
                fun flat(text:String)=text.replace(Regex("[\t\r\n]")," ")
                for(t in items)append("\n"+t.day+"\t"+flat(t.title)+"\t"+(if(t.done)"已完成" else "待跟进")+"\t"+flat(b.goals.byId(t.project)?.title.orEmpty()))
            }else{
                append(period+"\n")
                for(done in listOf(true,false)){
                    val group=items.filter{it.done==done}
                    if(group.isEmpty())continue
                    append(if(done)"# 已完成\n" else "# 待跟进\n")
                    group.forEach{t->append("- "+(if(week)t.day.asDay().cn()+"  " else "")+t.title+"\n")}
                }
            }
        }
        val type=if(spreadsheet)OfficeType.XLS else OfficeType.DOC
        w.remember(title,emptyList(),OfficeProposal.Write(OfficeDraft(title+" "+d,type,lines.trimEnd('\n'))),"只按所选事项生成，可在本机修改后另存。")
    }
    BaseList("清单转工作报告",bottom={
        BottomSave("生成"+(if(spreadsheet)"表格" else "文稿")+" · ${items.size} 项",items.isNotEmpty()){make()}
    }){
        item{
            Choices(listOf("日报","周报"),if(week)1 else 0){week=it==1}
            DayChoice(if(week)"选择所在周" else "日期",d,clear=false){d=it}
            if(week){Gap(7);Hint(period)}
            Gap(7);Choices(listOf("Word","Excel"),if(spreadsheet)1 else 0){spreadsheet=it==1}
            Gap();Hint("仅使用勾选的待办标题和状态。表格另列关联目标。不会读取日记或添加任务备注。")
            Row(verticalAlignment=Alignment.CenterVertically){
                Txt("选择事项",Modifier.weight(1f),bold=true)
                Inline("全选"){keys.clear();keys.addAll(tasks.map{it.id})}
                Inline("清空"){keys.clear()}
            };Rule()
            if(tasks.isEmpty())Empty("这个时段还没有普通待办。可换一个日期，来自日记的待办不会出现在这里。")
        }
        items(tasks,key={it.id}){t->
            val yes=t.id in keys
            Line(t.title,t.day+" · "+if(t.done)"已完成" else "待跟进",if(yes)R.drawable.ic_square_check else R.drawable.ic_square_rounded,arrow=false){
                if(yes)keys.remove(t.id)else keys.add(t.id)
            }
        }
    }
}

