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


import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Paint
import android.text.TextPaint
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Ranges are one-based. Plan for 20 columns and no more than 30 rows.
 * Backload a small last remainder into a balanced final two sheets. */
internal fun answerPages(n:Int):List<IntRange>{
    require(n in 1..4000)
    val pages=(n+599)/600
    var used=0
    return List(pages){i->
        val left=pages-i
        val count=if(left==1)n-used else 100*((n-used+left*100-1)/(left*100))
        (used+1..used+count).also{used+=count}
    }
}
internal fun Canvas.printString(value:String,x:Float,y:Float,paint:TextPaint,printOnly:Boolean=true){
    if(!printOnly){drawText(value,x,y,paint);return}
    if(value.isBlank())return
    val outline=Path()
    paint.getTextPath(value,0,value.length,x,y,outline)
    if(!outline.isEmpty)drawPath(outline,paint)else drawText(value,x,y,paint)
}
internal fun Canvas.answerGrid(part:IntRange,total:Int,head:TextPaint,hint:TextPaint,baseRule:Paint){
    val line=Paint(baseRule).apply{color=0xff9ca28e.toInt();strokeWidth=.55f;isAntiAlias=true}
    printString("申论答题纸",52f,53f,head)
    printString("第 ${part.first} 至 ${part.last} 字    /    共 $total 字",52f,75f,hint)
    printString("日期                                用时                  分",332f,53f,hint)
    drawLine(359f,55f,412f,55f,line);drawLine(452f,55f,508f,55f,line)
    val rh=22f;val gap=2.4f;val cell=23f
    val x=52f;val top=94f
    val count=part.last-part.first+1
    val rows=(count+19)/20
    for(i in 0 until rows){
        val cols=minOf(20,count-20*i)
        val y=top+i*rh
        val end=x+cell*cols
        val bottom=y+rh-gap
        drawLine(x,y,end,y,line);drawLine(x,bottom,end,bottom,line)
        for(j in 0..cols)drawLine(x+cell*j,y,x+cell*j,bottom,line)
        val upto=part.first-1+i*20+cols
        if(upto%100==0||upto==part.last)printString(upto.toString(),end+6f,bottom-5f,hint)
    }
    if(rows<=24){
        var y=top+rh*rows+33f
        printString("核对与修改     /     不计入正文",52f,y,hint)
        y+=33
        while(y<760f){drawLine(x,y,543f,y,baseRule);y+=28f}
    }
}

internal fun Writing.printout(e:EssayDraft,practice:Boolean,withMemo:Boolean=false):OfficeDraft{
    val heading=(title+" · "+type).replace(Regex("[\\p{Cntrl}#]")," ").trim().officeCut(89)
    val copy=buildString{
        appendLine((if(id.startsWith("own"))"自备材料"else "原创模拟")+"    /    建议 $mins 分钟    /    $limit 字以内")
        appendLine("# 作答要求")
        appendLine(prompt)
        reading.forEachIndexed{i,body->
            appendLine("# 材料 "+(i+1)+if(!practice&&i in e.marked)"  ·  已标记"else "")
            appendLine(body)
        }
        if(!practice){
            fun section(name:String,body:String){
                if(body.isNotBlank()){appendLine("# "+name);appendLine(body)}
            }
            if(withMemo)section("审题摘记",e.memo)
            if(e.first!=e.body)section("首稿",e.first)
            section("本次作答  ·  ${e.body.written()} 字",e.body)
            section("核对要点",criteria.mapIndexed{i,value->(if(i in e.points)"已核对  "else "待核对  ")+(i+1)+". "+value}.joinToString("\n"))
            section("参考作答",sample)
        }
    }.trim()
    return OfficeDraft(heading+(if(practice)" · 练习"else " · 复盘"),if(practice)OfficeType.PDF else OfficeType.DOC,copy)
}
internal fun Context.stageWriting(w:Writing,e:EssayDraft,practice:Boolean,memo:Boolean=false,printOnly:Boolean=true):StagedOffice{
    val d=w.printout(e,practice,memo)
    if(!practice)return StagedOffice.draft(this,d,emptyList())
    return StagedOffice.prepare(this,d.fileName,d.type.mime,emptyList()){out->
        pdfForOffice(d,out,w.limit,printOnly);"答题纸 ${answerPages(w.limit).size} 页"
    }
}
@Composable internal fun WritingExport(w:Writing,e:EssayDraft,onBegin:()->Unit){
    val s=ui
    var show by rememberSaveable(w.id){mutableStateOf(false)}
    var complete by rememberSaveable(w.id){mutableStateOf(w.id.startsWith("own"))}
    var include by rememberSaveable(w.id){mutableStateOf(false)}
    fun save(uri:Uri?,practice:Boolean){
        if(uri==null)return
        s.work("排版并校验"){
            val name=withContext(Dispatchers.IO){
                s.app.stageWriting(w,e,practice,include,!complete).use{it.save(s.app,uri)}
                s.app.fileName(uri)
            }
            show=false;include=false
            s.notify("已保存并校验 · "+name,"打开"){
                val mime=if(practice)OfficeType.PDF.mime else OfficeType.DOC.mime
                val open=Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching{s.app.startActivity(open)}.onFailure{s.notify("请从文件管理器打开")}
            }
        }
    }
    val pdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(OfficeType.PDF.mime)){save(it,true)}
    val doc=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(OfficeType.DOC.mime)){save(it,false)}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End){
        Inline(if(show)"收起导出"else if(e.submitted)"导出练习或复盘"else "打印练习",icon=R.drawable.ic_file_export){
            show=!show;include=false
        }
    }
    if(show){
        SheetNote{
            Txt("本机排版",bold=true)
            Hint("副本未加密，请选择可信的保存位置。")
            Flag("PDF 保留可选文字",complete,if(complete)"保留材料文字，嵌入字体后文件较大。"else "轻量打印，正文转为图形。"){complete=it}
            Line("方格答题纸","材料和题目，另附 ${answerPages(w.limit).size} 页空白答题纸",R.drawable.ic_file_type_pdf,"PDF"){
                onBegin();pdf.launch(officeSafeName(w.title+"_"+w.type)+"_练习.pdf")
            }
            if(e.submitted){
                if(e.memo.isNotBlank())Flag("复盘时附上审题摘记",include){include=it}
                Line("复盘文稿","材料、作答与核对要点，保留已有首稿",R.drawable.ic_file_text,"Word"){
                    onBegin();doc.launch(officeSafeName(w.title+"_"+w.type)+"_复盘.docx")
                }
            }
        }
    }
}
