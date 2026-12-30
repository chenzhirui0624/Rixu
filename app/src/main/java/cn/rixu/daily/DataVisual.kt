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

import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.style.TextAlign

@Composable internal fun DataVisual(a:Visual){
    var graph by rememberSaveable(a){mutableStateOf(a.shape in listOf("bar","line","pie")&&a.headers.size==2)}
    var current by rememberSaveable(a){mutableIntStateOf(a.column)}
    val hasChart=a.shape in listOf("bar","line","pie")
    Column(Modifier.fillMaxWidth().background(pens.white,corner).border(.8.dp,pens.rule,corner).padding(12.dp,10.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Txt(a.title,Modifier.weight(1f),16,bold=true)
            if(hasChart)Inline(if(graph)"看原表"else "看图表",icon=if(graph)R.drawable.ic_layout_list else R.drawable.ic_chart_line){graph=!graph}
        }
        Gap(4)
        if(a.shape=="text")SelectionContainer{Txt(a.rows[0][0],size=16)}
        else if(!graph)RawCells(a)
        else{
            if(a.headers.size>2){
                Gap(4);Choices(a.headers.drop(1),current-1){current=it+1}
            }
            val nums=a.rows.map{it[current].toDouble()}
            Gap(9)
            if(a.shape=="pie")PieExhibit(a,nums)else ColumnExhibit(a,current,nums)
        }
        Gap(8);Hint("模拟数据 · 仅供本组练习")
    }
}
@Composable private fun PieExhibit(a:Visual,nums:List<Double>){
    val p=pens
    val shades=listOf(p.olive,p.rust,if(p.dim)Color(0xff9abacf)else Color(0xff487483),
        if(p.dim)Color(0xffefc585)else Color(0xffcd922e),if(p.dim)Color(0xffb3a0c8)else Color(0xff8b7394))
    Row(verticalAlignment=Alignment.CenterVertically){
        Canvas(Modifier.weight(1f).aspectRatio(1f).semantics{contentDescription=a.studyCaption()}){
            var start=-90f
            nums.forEachIndexed{i,x->
                val extent=(x*3.6).toFloat()
                drawArc(shades[i],start,extent,true)
                drawArc(p.white,start,extent,true,style=Stroke(width=1.dp.toPx()))
                start+=extent
            }
        }
        Space(12)
        Column(Modifier.weight(1.35f)){
            a.rows.forEachIndexed{i,v->
                Row(Modifier.padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(10.dp).background(shades[i],CircleShape));Space(7)
                    Txt(v.first(),Modifier.weight(1f),14);Space(5);Txt(v[1]+"%",size=14,bold=true)
                }
            }
        }
    }
}
@Composable private fun ColumnExhibit(a:Visual,col:Int,nums:List<Double>){
    val p=pens;val max=nums.maxOrNull()!!.coerceAtLeast(1.0)
    if(a.shape=="bar"){
        a.rows.forEachIndexed{i,row->
            Row(Modifier.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                Txt(row.first(),Modifier.width(75.dp),14)
                Box(Modifier.weight(1f).height(13.dp).background(p.wash,corner)){
                    Box(Modifier.fillMaxHeight().fillMaxWidth((nums[i]/max).toFloat().coerceIn(.002f,1f)).background(p.olive,corner))
                }
                Space(7);Txt(row[col],Modifier.widthIn(min=52.dp),14,bold=true,align=TextAlign.End)
            }
        }
    }else{
        Hint(a.headers[col])
        BoxWithConstraints{
            val width=maxOf(maxWidth,((nums.map{it.toInt().toString().length}.max()+2)*9*nums.size).dp)
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
                Canvas(Modifier.width(width).height(154.dp).semantics{contentDescription=a.studyCaption()}){
                    val ab=size.width/nums.size
                    val pad=24.dp.toPx()
                    val sizeLabel=12.dp.toPx()
                    val h=size.height-2*pad
                    val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{
                        textSize=sizeLabel;color=p.ink.toArgb();textAlign=android.graphics.Paint.Align.CENTER
                    }
                    for(j in 0..4){
                        val start=Offset(0f,pad+j*h*.25f)
                        drawLine(p.rule,start,start+Offset(size.width,0f),.75.dp.toPx())
                    }
                    val pts=nums.mapIndexed{i,x->Offset(ab*(i+.5f),pad+h*(1f-(x/max).toFloat()))}
                    pts.zipWithNext().forEach{(from,to)->drawLine(p.olive,from,to,2.dp.toPx())}
                    pts.forEachIndexed{i,pt->
                        drawCircle(p.olive,3.5.dp.toPx(),pt)
                        drawContext.canvas.nativeCanvas.drawText(a.rows[i][col],pt.x,pt.y-7.dp.toPx(),paint)
                        drawContext.canvas.nativeCanvas.drawText(a.rows[i][0],pt.x,size.height-5.dp.toPx(),paint)
                    }
                }
            }
        }
    }
}
@Composable private fun RawCells(a:Visual){
    val all=listOf(a.headers)+a.rows
    val density=LocalDensity.current.fontScale.coerceIn(.8f,2f)
    val columns=a.headers.indices.map{j->
        val chars=all.maxOf{row->row[j].fold(0){total,c->total+if(c.code<128)8 else 15}}
        ((chars+19)*density).dp
    }
    val natural=columns.fold(0.dp){z,w->z+w}
    BoxWithConstraints{
        val view=maxWidth
        val width=maxOf(view,natural)
        val room=(width-natural)/columns.size
        Column{
            if(natural>view){Hint("左右滑动查看完整表格");Gap(6)}
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())){
                Column(Modifier.width(width).semantics{contentDescription=a.studyCaption()}){
                    all.forEachIndexed{i,row->
                        Row(Modifier.fillMaxWidth().background(if(i==0)pens.wash else pens.white).padding(vertical=8.dp)){
                            row.forEachIndexed{j,label->
                                Txt(label,Modifier.width(columns[j]+room).padding(horizontal=5.dp),14,
                                    color=if(i==0)pens.olive else pens.ink,bold=i==0,align=if(j==0)TextAlign.Start else TextAlign.End)
                            }
                        }
                        Rule()
                    }
                }
            }
        }
    }
}
