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

@Composable internal fun WorkOutput(w:Workbench,c:WorkCard,d:OfficeDraft){
    val s=ui
    var editing by remember{mutableStateOf(d.text.length<=32000&&d.text.lineSequence().take(450).count()<450&&
        (d.text.isEmpty()||d.type !in listOf(OfficeType.XLS,OfficeType.CSV)))}
    val short=d.text.length<=32000&&d.text.lineSequence().take(450).count()<450
    fun update(next:OfficeDraft){c.offer=OfficeProposal.Write(next);c.status="";c.saved=null}
    val grid=d.type in listOf(OfficeType.XLS,OfficeType.CSV)
    val ready=d.title.isNotBlank()&&d.text.isNotBlank()
    Pad("文稿",actions={
        Tool(R.drawable.ic_copy,"复制正文",enabled=d.text.isNotBlank()){
            val manager=s.app.getSystemService(android.content.ClipboardManager::class.java)
            manager.setPrimaryClip(android.content.ClipData.newPlainText(d.title,d.text))
            s.notify("已复制正文")
        }
    },bottom={BottomSave("另存为 "+d.type.title,ready){w.stage{StagedOffice.draft(s.app,d,c.files)}}}){
        WorkSaveStatus(c)
        if(c.note.isNotBlank()){Gap(5);Hint(c.note);Gap(4)}
        Label("标题","另存为 ."+d.type.ext)
        Field(d.title,"文件标题",limit=100){update(d.copy(title=it))}
        Gap()
        Choices(OfficeType.entries.map{it.title},d.type.ordinal){n->update(d.copy(type=OfficeType.entries[n]))}
        Gap(9)
        Hint(when(d.type){
            OfficeType.PPT->"每页用 # 加一个小标题，下面每行一个要点。长内容自动分页。"
            OfficeType.XLS,OfficeType.CSV->"首行填列名，制表符或英文逗号分列。导出为数值与文本，不运行公式。"
            OfficeType.DOC->"以 # 开头的行作为标题，制表符分隔的内容会排成表格。"
            OfficeType.PDF->"按 A4 纸重排文字，复杂的表格建议另存为 Excel。"
            else->"按原文保存，采用 UTF-8 编码。"
        })
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Txt("正文",Modifier.weight(1f),bold=true)
            if(short||editing)Inline(if(editing)"预览" else "编辑",icon=if(editing)R.drawable.ic_eye else R.drawable.ic_edit){editing=!editing}
        }
        if(editing)Field(d.text,"在这里写正文",Modifier.fillMaxWidth().heightIn(max=390.dp),multi=true,minLines=7,limit=workCharLimit){update(d.copy(text=it))}
        else if(grid&&d.text.isNotBlank()){
            val rows=remember(d.text){runCatching{draftRows(d.text)}.getOrNull()}
            if(rows==null)Hint("无法识别行列，请检查引号和分隔符",color=pens.rust)
            else{
                Hint("共 ${rows.size} 行 · 左右滑动看全部列"+if(rows.size>80)"，预览前 80 行" else "")
                Gap()
                val visible=rows.take(80)
                val columns=visible.maxOf{it.size}.coerceAtMost(15)
                val widths=remember(visible){List(columns){j->(visible.maxOf{it.getOrNull(j)?.officeWidth()?:0}*8+24).coerceIn(72,182)}}
                Column(Modifier.horizontalScroll(rememberScrollState())){
                    visible.forEachIndexed{i,row->
                        Row(Modifier.background(if(i==0)pens.olive else if(i%2==1)pens.white else pens.wash)){
                            repeat(columns){j->
                                Txt(row.getOrNull(j).orEmpty(),Modifier.width(widths[j].dp).padding(8.dp),14,
                                    color=if(i==0)pens.paper else pens.ink,bold=i==0,lines=3)
                            }
                        }
                    }
                }
                if(visible.any{it.size>columns})Hint("预览前 15 列，保存时保留全部列。")
            }
        }else if(d.type==OfficeType.PPT&&d.text.isNotBlank()){
            val pages=remember(d){runCatching{deckPages(d.title,d.text)}.getOrNull()}
            if(pages==null)Hint("请检查每页是否有要点，标题是否过长")
            else pages.forEachIndexed{i,page->
                SheetNote{
                    Hint("${i+1} / ${pages.size}",color=pens.rust)
                    Gap(4);Txt(page.heading,bold=true,size=18)
                    Gap(6);page.body.forEach{Txt("•  "+it,size=15)}
                };Gap()
            }
        }else{
            val segments=remember(d.text){d.text.chunked(1800).ifEmpty{listOf("")}}
            var index by remember(d.text){mutableIntStateOf(0)}
            if(segments.size>1)Row(verticalAlignment=Alignment.CenterVertically){
                Tool(R.drawable.ic_chevron_left,"上一段",enabled=index>0){index--}
                Hint("${index+1} / ${segments.size}")
                Tool(R.drawable.ic_chevron_right,"下一段",enabled=index<segments.lastIndex){index++}
            }
            SheetNote{SelectionContainer{Txt(segments[index])}}
        }
        if(!short&&!editing){Gap();Hint("长文稿已改用分页预览。保存后可用办公软件继续编辑。")}
        Gap();Hint("共 ${d.text.length} 个字符 · 退出应用前请另存")
        Inline("交给助手继续改",icon=R.drawable.ic_message_circle,enabled=d.text.isNotBlank()){w.revise(d)}
        Rule()
        if(d.text.length<=30000&&d.text.isNotBlank()){
            Line("存到速记","保留一份文字草稿，随整机备份迁移",R.drawable.ic_notes){
                s.confirm("将这份文稿存到速记？","会保留标题和正文，能够从日序中搜索到。原文件、附件、模型设置不会复制到速记。","保存"){
                    s.work("保存草稿"){
                        val note=Note(title=d.title.ifBlank{"工作文稿"},body=d.text)
                        val after=s.r.commit{b->
                            if(b.notes.any{it.title==note.title&&it.body==note.body&&it.kind=="速记"})b
                            else b.copy(notes=b.notes.put(note))
                        }
                        s.notify(if(after.notes.byId(note.id)!=null)"已保存到速记" else "速记里已有相同内容","查看"){s.open("notes")}
                    }
                }
            }
        }
        Line("转成待办","选择要排进日程的句子",R.drawable.ic_list_check){
            val tasks=noteActions(d.text)
            if(tasks.isEmpty())s.notify("请先用短句列出要做的事")
            else w.remember("转成待办",emptyList(),OfficeProposal.Tasks(tasks))
        }
    }
}
@Composable internal fun WorkTasks(w:Workbench,c:WorkCard,offer:OfficeProposal.Tasks){
    val s=ui
    var day by remember{mutableStateOf(dayNow())}
    var raw by remember{mutableStateOf(offer.items.joinToString("\n"))}
    val titles=actionLines(raw)
    val valid=runCatching{titles.checkedActions()}.isSuccess
    Pad("确认待办",bottom={
        if(c.added<0)BottomSave("添加 ${titles.size} 项待办",valid){
            s.confirm("排入"+day.ifBlank{"待安排"}+"？","会在日序清单中新建，跳过同一天的同名任务。标题可能显示在桌面小组件。","添加"){
                s.work("添加中"){
                    var count=0
                    s.r.commit{old->
                        val existing=if(day=="")old.tasks.filter{it.day==""} else old.dayTasks(day.asDay())
                        val names=existing.map{it.title}.toSet()
                        val next=titles.filterNot{it in names}.map{Task(title=it,day=day)}
                        count=next.size
                        old.copy(tasks=old.tasks+next)
                    }
                    c.added=count;c.status="已添加 $count 项，跳过 ${titles.size-count} 项重复待办"
                }
            }
        }else BottomSave("查看计划"){s.tab("plans")}
    }){
        WorkSaveStatus(c)
        if(c.added<0){
            Hint(c.note.ifBlank{"每行一项，删去不需要的内容。"})
            DayChoice("安排到",day,"待安排"){day=it}
            Gap(13)
            Field(raw,"每行一条待办",Modifier.fillMaxWidth().heightIn(max=370.dp),multi=true,minLines=5,limit=6000){
                raw=it;c.offer=OfficeProposal.Tasks(actionLines(it))
            }
            Gap(10);Hint("每项最多 160 字，一次不超过 30 项。相同标题自动合并。",color=if(valid)pens.soft else pens.rust)
        }else offer.items.forEach{Line(it,arrow=false)}
    }
}


@Composable internal fun WorkPatch(w:Workbench,c:WorkCard,p:OfficeProposal.Replace){
    val s=ui;val doc=c.files.getOrNull(p.index)?:return
    val valid=runCatching{p.change.check()}.isSuccess
    Pad("替换文字",bottom={BottomSave("生成修改副本",valid){w.stage{StagedOffice.patched(s.app,doc,p.change)}}}){
        WorkSaveStatus(c)
        if(c.note.isNotBlank())Hint(c.note)
        Line(doc.name,"打开核对文字",R.drawable.ic_file_text){w.viewFile(doc)}
        Label("查找","区分大小写")
        Field(p.change.before,"一段连续的文字",limit=200){c.offer=p.copy(change=p.change.copy(before=it))}
        Label("替换为","留空表示删除该段文字")
        Field(p.change.after,"新内容",limit=360){c.offer=p.copy(change=p.change.copy(after=it))}
        Gap(15)
        Hint("将处理此文件全部正文，原件保留。替换内容沿用匹配开头处的样式。仅替换单个段落或单元格中的文字，不改表格的数值、公式和图片。")
        if(doc.ext=="xlsx"){Gap(9);Hint("若多个单元格共用同一文字，替换数按一次计。")}
        if(p.change.before.isNotBlank()){
            Gap(13)
            SheetNote{
                Txt(p.change.before,through=true,color=pens.soft)
                Gap(5);Txt(p.change.after.ifEmpty{"移除此段"},color=pens.olive,bold=true)
            }
        }
    }
}
@Composable internal fun WorkFiles(w:Workbench,c:WorkCard,p:OfficeProposal.Files){
    val s=ui
    val mode=p.filing;val files=c.files
    val plan=remember(files,p,c.prefix){workCopies(files,mode,c.prefix,p.stems)}
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null){
            val list=plan.toList()
            s.confirm("复制 ${list.size} 份到所选目录？","保留原件，已存在的同名文件会跳过。复制后逐份读取校验。","复制"){
                s.work("正在复制并校验"){
                    c.report=withContext(Dispatchers.IO){s.app.copyWork(list,uri)}
                    val saved=c.report.count{it.startsWith("已校验")}
                    c.status="已校验 $saved 份，跳过 ${c.report.count{it.startsWith("同名跳过")}} 份，未完成 ${c.report.count{it.startsWith("未完成")}} 份"
                }
            }
        }
    }
    Pad(mode.label,bottom={BottomSave(if(mode==Filing.ZIP)"生成压缩包" else "选择副本目录"){
        if(mode==Filing.ZIP)w.stage{StagedOffice.archive(s.app,plan,c.prefix)}
        else folder.launch(null)
    }}){
        WorkSaveStatus(c)
        if(c.note.isNotEmpty()){Gap(7);Hint(c.note)}
        if(c.report.isNotEmpty()){
            Gap(10)
            c.report.forEach{Hint(it,color=if(it.startsWith("未完成"))pens.rust else pens.olive)}
            Gap();Rule()
        }
        if(mode==Filing.RENAME){
            if(p.stems==null){
                Label("统一前缀","自动编号")
                Field(c.prefix,"资料",limit=44){c.prefix=it}
                Inline("分别填写文件名",icon=R.drawable.ic_edit){c.offer=p.copy(stems=plan.map{it.name.substringBeforeLast('.')})}
            }else Inline("统一前缀与编号",icon=R.drawable.ic_list_check){c.offer=p.copy(stems=null)}
        }
        if(mode==Filing.ZIP){
            Label("压缩包名称",".zip");Field(c.prefix,"资料",limit=60){c.prefix=it}
        }
        Label("即将生成","${files.size} 份")
        Hint(when(mode){
            Filing.RENAME->"在新位置保存改名副本，保留原扩展名和原件。"
            Filing.SORT->"在你选择的位置按类型分文件夹复制。原件不变。"
            Filing.ZIP->"未加密 ZIP，包含完整原件。合计上限 160 MB。"
            else->"不移动或删除源文件，遇到同名文件跳过。"
        })
        Gap()
        plan.forEachIndexed{i,row->
            Gap(10)
            if(mode in listOf(Filing.RENAME,Filing.SORT)){Hint(row.src.name);Gap(4)}
            if(mode==Filing.RENAME&&p.stems!=null){
                Field(p.stems[i],"文件名，不含后缀",limit=64){v->
                    c.offer=p.copy(stems=p.stems.toMutableList().also{it[i]=v})
                }
                Gap(5)
            }
            Txt(row.destination,bold=true,size=15)
            Gap();Rule()
        }
    }
}

