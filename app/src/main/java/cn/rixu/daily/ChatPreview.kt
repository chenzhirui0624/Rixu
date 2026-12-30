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


import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy

/** Render the exact bytes that will be saved. Close the unlinked, read-only PDF
 * on a worker even when rotation interrupts the initial service connection. */
@Composable internal fun ColumnScope.ChatPdfPreview(file:ChatFile){
    val ctx=LocalContext.current.applicationContext
    var doc by remember(file){mutableStateOf<StudyDocument?>(null)}
    var issue by remember(file){mutableStateOf("")}
    var page by rememberSaveable(file.key){mutableIntStateOf(1)}
    LaunchedEffect(file){
        var acquired:StudyDocument?=null
        try{
            withContext(Dispatchers.IO){acquired=StudyDocument.preview(ctx,file.value)}
            doc=acquired
            awaitCancellation()
        }catch(e:CancellationException){throw e}
        catch(e:Exception){issue=explain(e,"暂时无法预览页面，可以切换至正文")}
        finally{withContext(NonCancellable+Dispatchers.IO){acquired?.close()}}
    }
    val open=doc
    Box(Modifier.fillMaxWidth().weight(1f),Alignment.Center){
        when{
            open!=null->PdfPage(open,page)
            issue.isNotEmpty()->Hint(issue,Modifier.padding(20.dp))
            else->CircularProgressIndicator(color=pens.olive)
        }
    }
    if(open!=null)Row(Modifier.fillMaxWidth().padding(horizontal=9.dp),horizontalArrangement=Arrangement.Center,
        verticalAlignment=Alignment.CenterVertically){
        val several=open.count>1
        if(several)Tool(R.drawable.ic_chevron_left,"上一页",enabled=page>1){page--}
        Hint("第 $page / ${open.count} 页 · 双击或双指缩放")
        if(several)Tool(R.drawable.ic_chevron_right,"下一页",enabled=page<open.count){page++}
    }
}

private data class TablePreview(val rows:List<List<String>>,val widths:List<Int>)

/** When the user opens a wide spreadsheet, only compose a group of 10 columns.
 * Keep column labels pinned; cells can be opened as selectable text. */
@Suppress("DEPRECATION")
@Composable internal fun ColumnScope.ChatSheetPreview(file:ChatFile,content:String){
    val ready by produceState<TablePreview?>(null,file){
        value=withContext(Dispatchers.Default){
            val rows=draftRows(content)
            val cols=rows.maxOf{it.size}
            val widths=List(cols){i->
                val count=rows.asSequence().take(32).maxOf{it.getOrNull(i).orEmpty().take(50).officeWidth()}
                (count*8+31).toInt().coerceIn(66,194)
            }
            TablePreview(rows,widths)
        }
    }
    val model=ready
    if(model==null){
        Box(Modifier.fillMaxWidth().weight(1f),Alignment.Center){CircularProgressIndicator(color=pens.olive)}
        return
    }
    val rows=model.rows
    val cols=model.widths.size
    var block by rememberSaveable(file.key){mutableIntStateOf(0)}
    val first=block*10
    val last=minOf(first+10,cols)
    val indices=first until last
    var detail by remember(file){mutableStateOf<Pair<Int,Int>?>(null)}
    Row(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
        Hint("${rows.size} 行 · $cols 列"+if(cols>10)"   第 ${first+1}–$last 列"else "  ·  点单元格看全文",Modifier.weight(1f))
        if(cols>10){
            Tool(R.drawable.ic_chevron_left,"上一组列",enabled=block>0){block--}
            Tool(R.drawable.ic_chevron_right,"下一组列",enabled=last<cols){block++}
        }
    }
    key(block){
        val total=indices.sumOf{model.widths[it]}+42
        val scroll=rememberScrollState()
        val vertical=rememberLazyListState()
        @Composable fun drawRow(i:Int){
            Row(Modifier.fillMaxWidth().background(if(i==0)pens.wash else if(i%2==0)pens.white else pens.paper)){
                Txt(if(i==0)"#"else (i+1).toString(),Modifier.width(42.dp).padding(start=4.dp,top=11.dp),12,color=pens.soft)
                for(j in indices){
                    val cell=rows[i].getOrNull(j).orEmpty()
                    Txt(cell.officeCut(200),Modifier.width(model.widths[j].dp)
                        .clickable{detail=i to j}.padding(horizontal=7.dp,vertical=10.dp),14,bold=i==0,lines=if(i==0)2 else 4)
                }
            }
            Rule()
        }
        Box(Modifier.weight(1f).fillMaxWidth().horizontalScroll(scroll).padding(horizontal=12.dp)){
            Column(Modifier.width(total.dp)){
                drawRow(0)
                LazyColumn(Modifier.fillMaxWidth().weight(1f),state=vertical){items(rows.size-1){i->drawRow(i+1)}}
            }
        }
    }
    detail?.let{(i,j)->
        val text=rows[i].getOrNull(j).orEmpty()
        val clip=LocalClipboardManager.current
        val dismiss={detail=null}
        Dialog(onDismissRequest=dismiss,properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn)){
            Surface(shape=corner,color=pens.paper){
                Column(Modifier.padding(19.dp)){
                    Txt("第 ${i+1} 行 · 第 ${j+1} 列",size=16,bold=true)
                    Gap(14)
                    SelectionContainer(Modifier.weight(1f,false).verticalScroll(rememberScrollState())){
                        Txt(text.ifEmpty{"空白单元格"},size=16)
                    }
                    Gap(12)
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.End){
                        if(text.isNotBlank())Inline("复制内容",icon=R.drawable.ic_copy){clip.setText(AnnotatedString(text));dismiss()}
                        Space(16);Inline("关闭",click=dismiss)
                    }
                }
            }
        }
    }
}
