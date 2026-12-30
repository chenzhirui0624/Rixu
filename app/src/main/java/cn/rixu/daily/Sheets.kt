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


private const val publicQuestions="https://github.com/ERRRC/xingcezhenti"
private const val publicWriting="https://github.com/LeonardoTan19/GuoKaoShenLun"
@Composable internal fun MySheets(d:Dest){
    val s=ui;val b=book
    var kind by rememberSaveable{mutableIntStateOf(d.num.coerceIn(0,2))}
    val list=b.sheets.asReversed().filter{it.kind==kind}
    var help by rememberSaveable{mutableStateOf(false)}
    val grab=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->s.scanSheet(kind,uris)}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){uri->
        if(uri!=null)s.work("保存模板"){
            val data=sheetTemplate(kind).utf()
            withContext(Dispatchers.IO){
                s.app.output(uri).use{it.write(data)}
                need(s.app.input(uri).use{it.limited(data.size+1)}.contentEquals(data),"没有完整保存，请检查目标位置")
            }
            s.notify("已保存模板和一条例题")
        }
    }
    BaseList("自备题库"){
        item{
            Choices(sheetLabels,kind){kind=it}
            Gap(16)
            SheetNote{
                Txt("从本机导入"+listOf("单选题","写作题","双语句子")[kind],size=18,bold=true)
                Gap(5);Hint(if(kind==0)"支持 CSV、TSV、分题 Markdown，可多选或直接导入 ZIP。"else "支持 CSV、TSV，可多选或直接导入 ZIP。")
                Gap(10)
                Primary("选择文件",icon=R.drawable.ic_file_import){grab.launch(arrayOf("*/*"))}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Inline("保存示例模板"){save.launch("日序_"+sheetLabels[kind]+"模板.csv")}
                    Inline(if(help)"收起说明"else "格式说明"){help=!help}
                }
                if(help){
                    Txt(sheetHeaders[kind].joinToString("  /  "),size=15)
                    Gap(6)
                    Hint(listOf("答案填写 A 到 D。解析和后面三列可留空。Markdown 需有“## 第 1 题”、四个 A. 至 D. 选项与“答案：A”等标记，兼容下方仓库的分卷。",
                        "多段材料、多条核对要点用 || 隔开，字数填上限。参考答案可空。",
                        "前两列必填。英文请保留原句标点。自备句子用系统语音朗读。")[kind])
                    Gap(7)
                    Hint("请用 UTF-8，先删除示例行。每批上限 20,000 条，先预览再保存。个人题库保存在本机，随完整备份迁移。")
                }
            }
        }
        if(list.isNotEmpty()){
            item{Label("已经导入","共 "+list.sumOf{it.total}.digits()+" 条")}
            items(list,key={it.id}){item->
                Line(item.title,listOf(item.section,item.added.stamp()).filter{it!=""}.joinToString(" · "),R.drawable.ic_book,value=item.total.digits()+" 条"){s.open("sheetBook",item.id)}
            }
        }else item{Gap(13);Hint("只会导入完整记录。你可以在预览页核对第一条内容和跳过原因。")}
        item{
            if(kind!=2){
                Label("备考资料")
                Line("考试大纲","2026 年度公共科目笔试",R.drawable.ic_external_link){s.link(syllabusURL)}
                if(kind==0){
                    Line("行测分卷 · ERRRC","GitHub · 含考生回忆版",R.drawable.ic_external_link){s.link(publicQuestions)}
                    Line("查看行测分卷使用条款","仅供个人学习",R.drawable.ic_file_text){s.link(publicQuestions+"/blob/main/LICENSE")}
                }else Line("申论试卷 · LeonardoTan19","GitHub · 可下载后在资料夹阅读",R.drawable.ic_external_link){s.link(publicWriting)}
                Gap(6)
                Hint("外部试卷请在来源页核对年份、答案和使用范围。仅导入有权使用的文件，请勿二次分发。")
            }
            Line("备考资料夹","PDF、文本与阅读笔记",R.drawable.ic_folder){s.open("resources")}
        }
    }
}
@Composable internal fun SheetReview(){
    val s=ui;val b=book;val review=s.intake
    if(review==null){Pad("导入预览"){Hint("本次预览已结束，请返回重新选取文件。")};return}
    val p=review.result;val deck=p.deck
    val existing=deck?.let{b.sheets.byId(it.id)}
    var title by rememberSaveable{mutableStateOf(deck?.title.orEmpty())}
    Pad("导入预览",bottom={
        Column(Modifier.padding(16.dp,10.dp)){
            if(existing!=null)Primary("打开已导入的题库"){s.clearSheet();s.swap("sheetBook",existing.id)}
            else if(deck!=null)Primary("确认导入 "+deck.total.digits()+" 条",enabled=title.trim().isNotEmpty()){
                s.work("保存题库"){
                    val d=s.r.installSheet(review,title)
                    s.clearSheet();s.working="";s.swap("sheetBook",d.id)
                }
            }else Primary("重新选择"){s.back()}
        }
    }){
        Headline("可导入 "+(deck?.total?:0).digits()+" 条",sheetLabels[review.kind]+" · "+p.docs+" 份文件")
        if(existing!=null)SheetNote{Hint("内容与「"+existing.title+"」完全相同，已保留原来的练习进度。")}
        else if(deck!=null){
            Label("题库名称")
            Field(title,"给这份题库取名",limit=144){title=it}
        }
        if(p.rejected>0){
            Label("跳过 "+p.rejected.digits()+" 条")
            SheetNote{
                p.skipped.forEach{(why,n)->Txt(why+"    "+n,size=16)}
                Gap(9);p.examples.forEach{Hint(it)}
            }
        }
        if(p.first!=""){
            Label("第一条内容")
            SelectionContainer{Txt(p.first)}
            Gap(14);Hint("导入只读取题库文本。练习时，只有主动向 AI 提问才会把对应材料发给所选服务。")
        }else{Gap(12);Hint("没有找到能练习的内容。请检查所选的类别和文件格式。")}
    }
}

@Composable internal fun SheetBook(d:Dest){
    val s=ui;val b=book
    val deck=b.sheets.byId(d.id)
    if(deck==null){Pad("我的题库"){Hint("找不到题库，请重新导入。")};return}
    val bank=rememberShelf()?:return
    val prefix=deck.id+"."
    val touched=remember(deck.id,b.attempts,b.essays,b.phraseHistory){
        when(deck.kind){
            EXERCISE->b.attempts.map{it.question}
            WRITING->b.essays.map{it.id}
            else->b.phraseHistory.map{it.id}
        }.filter{it.startsWith(prefix)}.toSet()
    }
    val set=remember{SessionSettings(s)}
    var start by rememberSaveable{mutableStateOf("1")}
    var rename by rememberSaveable{mutableStateOf("")}
    var editing by rememberSaveable{mutableStateOf(false)}
    val pos=(start.toIntOrNull()?:0)-1
    val valid=pos in 0 until deck.total
    val first=if(valid)pos else 0
    val count=minOf(24,deck.total-first)
    val question=deck.kind==EXERCISE
    val size=minOf(135,deck.total-first)
    BaseList("我的题库",actions={
        Tool(R.drawable.ic_edit,"更改名称"){rename=deck.title;editing=!editing}
        Tool(R.drawable.ic_trash,"移除题库"){
            if(b.workingOn(deck))s.notify("此题库有未结束的练习或试卷")
            else s.confirm("从学习页移除？","会保留收藏、答题记录和文稿。移除后无法查看相应题目，重新导入内容与顺序相同的题库即可关联。","移除",true){
                s.work("移除题库"){
                    s.r.commit{it.detach(deck)}
                    s.r.releaseStudy();s.working="";s.back()
                }
            }
        }
    }){
        item{
            if(editing){
                Field(rename,"题库名称",limit=144){rename=it}
                Inline("保存名称",enabled=rename.isNotBlank()){
                    val text=rename.trim()
                    s.update{b2->b2.sheets.byId(deck.id)?.let{b2.copy(sheets=b2.sheets.put(it.copy(title=text)))}?:b2}
                    editing=false
                }
            }else{
                Txt(deck.title,size=22,serif=true,bold=true)
                Hint(sheetLabels[deck.kind]+" · 已练 "+touched.size.digits()+" / "+deck.total.digits())
            }
            Gap(9)
            if(question)SessionOptions(set)
            Label("起始编号","1 至 ${deck.total}")
            Field(start,"从哪一条开始",numeric=true,limit=5){start=it.filter{ch->ch.isDigit()}}
            if(question){
                Gap(10)
                Primary("按序练习",enabled=valid){
                    val ids=(first until deck.total).asSequence().map{deck.entry(it)}.filter{!set.fresh||it !in touched}.take(set.num).toList()
                    s.launchDrill(deck.title.officeCut(126),ids,set.limit)
                }
                Gap(9);Primary("随机抽题",outline=true){
                    val pool=(0 until deck.total).map{deck.entry(it)}.filter{!set.fresh||it !in touched}.shuffled().sortedBy{it in touched}
                    s.launchDrill(deck.title.officeCut(126),pool.take(set.num),set.limit)
                }
                if(valid)Line("按原序模拟 · $size 题","第 ${first+1} 至 ${first+size} 题 · "+minOf(size,120)+" 分钟",R.drawable.ic_clock){
                    s.startTrial(deck.title,minOf(size,120)){(first until first+size).map{deck.entry(it)}}
                }
            }else if(deck.kind==SENTENCE){
                Gap(10);Primary("从这里开始听写",enabled=valid){s.open("clip",deck.entry(first))}
            }
            Label("目录","${first+1} 至 ${first+count}")
            if(question)Hint("点题目可直接查答案和解析。")
        }
        items(count,key={deck.entry(first+it)}){n->
            val id=deck.entry(first+n)
            val tip by produceState<String?>(null,id){
                value=withContext(Dispatchers.IO){
                    runCatching{
                        when(deck.kind){
                            EXERCISE->bank.quiz(id,b)?.prompt
                            WRITING->bank.writing(id,b)?.title
                            else->bank.phrase(id,b)?.en
                        }?.officeCut(80)
                    }.getOrNull()
                }
            }
            Line("${first+n+1}    "+(tip?:"…"),value=if(id in touched)"已练"else ""){
                s.open(listOf("pinnedQuiz","essay","clip")[deck.kind],id)
            }
        }
        item{
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Inline("上一页",enabled=first>0){start=maxOf(1,first+1-24).toString()}
                Inline("下一页",enabled=first+count<deck.total){start=(first+1+count).toString()}
            }
            Gap(15);Hint("原文件 · "+deck.origin)
            if(deck.note!="")Hint("导入时已跳过："+deck.note)
        }
    }
}
