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
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.*

private fun Visual.altToken(value:String,kind:String):String{
    if(value=="?")return "待填"
    return when(kind){
        "cells"->value.chunked(size).joinToString(" / ")
        "net"->"横坐标 "+value[0]+"，纵坐标 "+value[1]+" 为 "+value[2]
        "cube"->"上 "+value[0]+" 左 "+value[1]+" 右 "+value[2]
        "orbit"->"实心圆在 "+(value[0].digitToInt()+1)+"，空心圆在 "+(value[1].digitToInt()+1)
        "tokens"->(value[2].digitToInt()+1).toString()+" 个"+listOf("空心","实心","条纹")[value[1].digitToInt()]+
            listOf("圆形","三角形","正方形")[value[0].digitToInt()]
        "paper"->value.chunked(size).joinToString(" / ")
        "strokes"->value.chunked(2).joinToString("，"){(it[0].digitToInt()+1).toString()+" 到 "+(it[1].digitToInt()+1)}
        else->value
    }
}
internal fun Visual.studyCaption():String{
    if(type=="data")return title+"\n"+headers.joinToString("　")+"\n"+rows.joinToString("\n"){it.joinToString("　")}
    val instruction=when(shape){
        "cells"->"按行读图，0 为浅色，1 为深色"
        "net"->"左上角为原点，横向右、纵向下为正，坐标从 0 起"
        "orbit"->"从正上方顺时针将八个位置编号 1 至 8"
        "paper"->"逐行读图，0 是纸面，1 是孔，2 是折走的区域"
        "strokes"->"九宫格中的顶点从左至右、从上至下编号 1 至 9。下面按线段的端点描述"
        else->"每个位置分别说明图案"
    }
    val description=tiles.mapIndexed{i,value->
        (if(shape=="net")""else "第 ${i/cols+1} 行第 ${i%cols+1} 列　")+altToken(value,shape)
    }.joinToString("\n")
    return listOf(instruction,legend,description).filter{it.isNotBlank()}.joinToString("\n")
}
internal fun QuizItem.optionLabel(i:Int):String{
    if(visual.isBlank())return answers[i]
    val a=visuals()!!
    return if(a.type=="fig")a.altToken(answers[i],a.choice.ifBlank{a.shape})else answers[i]
}
private fun DrawScope.caption(text:String,p:Offset,font:Float,c:Color){
    val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{
        textSize=font
        textAlign=android.graphics.Paint.Align.CENTER
        color=c.toArgb()
        typeface=android.graphics.Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(text,p.x,p.y-(paint.ascent()+paint.descent())/2,paint)
}
private fun outline(a:Offset,b:Offset,c:Offset,d:Offset?=null)=Path().apply{
    val pos=listOfNotNull(a,b,c,d)
    moveTo(pos.first().x,pos.first().y)
    for(i in 1 until pos.size)lineTo(pos[i].x,pos[i].y)
    close()
}
private fun DrawScope.paintTile(shape:String,key:String,n:Int,p:Pens){
    val h=size.height;val w=size.width;val len=min(w,h)
    val pen=p.ink;val fill=p.olive
    val thick=(len*.025f).coerceIn(1.2f,5f)
    if(key=="?"){caption("?",center,len*.58f,p.rust);return}
    when(shape){
        "cells","paper"->{
            val cell=len*.93f/n;val ox=(w-cell*n)/2;val oy=(h-cell*n)/2
            val grain=(len*.007f).coerceIn(.9f,2.6f)
            for(i in key.indices){
                val start=Offset(ox+i%n*cell,oy+i/n*cell)
                val s=Size(cell,cell)
                val empty=key[i]=='2'
                val ink=key[i]=='1'
                drawRect(when{empty->p.wash;ink&&shape=="cells"->fill;else->p.white},start,s)
                if(empty)drawLine(p.rule,start+Offset(0f,cell),start+Offset(cell,0f),grain)
                if(ink&&shape=="paper")drawCircle(p.ink,cell*.28f,start+Offset(cell/2,cell/2))
                drawRect(if(empty)p.rule else pen.copy(alpha=.55f),start,s,style=Stroke(grain))
            }
        }
        "orbit"->{
            val radius=len*.39f
            drawCircle(p.soft.copy(alpha=.6f),radius,center,style=Stroke(thick*.55f))
            for(i in 0..7){
                val a=i*PI/4
                val at=center+Offset(sin(a).toFloat(),-cos(a).toFloat())*radius
                val mark=key.indexOf(i.digitToChar())
                when(mark){
                    0->drawCircle(p.ink,len*.088f,at)
                    1->{drawCircle(p.white,len*.088f,at);drawCircle(p.ink,len*.085f,at,style=Stroke(thick))}
                    else->drawCircle(p.soft,len*.021f,at)
                }
            }
        }
        "tokens"->{
            val count=key[2].digitToInt()+1
            val d=min(len*.48f,w*.88f/count)
            for(i in 0 until count){
                val pt=center+Offset((i-(count-1)/2f)*d*1.08f,0f)
                val rad=d*.45f
                val path=when(key[0]){
                    '0'->Path().apply{addOval(androidx.compose.ui.geometry.Rect(pt,rad))}
                    '1'->outline(pt+Offset(0f,-rad),pt+Offset(rad,.78f*rad),pt+Offset(-rad,.78f*rad))
                    else->outline(pt-Offset(rad,rad),pt+Offset(rad,-rad),pt+Offset(rad,rad),pt+Offset(-rad,rad))
                }
                val width=(d*.061f).coerceIn(1.9f,5f)
                if(key[1]=='1')drawPath(path,pen)
                else if(key[1]=='2')clipPath(path){
                    for(j in -4..4)drawLine(pen,pt+Offset(-d,d*j*.32f+d),pt+Offset(d,d*j*.32f-d),width*.75f)
                }
                drawPath(path,pen,style=Stroke(width,join=StrokeJoin.Round))
            }
        }
        "cube"->{
            fun point(x:Float,y:Float)=center+Offset(x*len,y*len)
            val mid=point(0f,-.035f)
            val top=point(0f,-.463f)
            val left=point(-.4f,-.25f);val right=point(.4f,-.25f)
            val lowLeft=point(-.4f,.21f);val lowRight=point(.4f,.21f);val low=point(0f,.445f)
            val faces=listOf(outline(top,right,mid,left),outline(left,mid,low,lowLeft),outline(mid,right,lowRight,low))
            val tints=listOf(p.white,p.wash,p.blush)
            val centers=listOf(point(0f,-.25f),point(-.198f,.096f),point(.198f,.096f))
            faces.forEachIndexed{i,path->
                drawPath(path,tints[i]);drawPath(path,p.ink,style=Stroke(width=thick*.53f,join=StrokeJoin.Round))
                caption(key[i].toString(),centers[i],len*.209f,p.ink)
            }
        }
        "strokes"->{
            fun position(i:Int)=center+Offset((i%3-1)*len*.406f,(i/3-1)*len*.406f)
            for(s in key.chunked(2))drawLine(pen,position(s[0].digitToInt()),position(s[1].digitToInt()),thick*.76f,StrokeCap.Round)
            for(c in key.toSet())drawCircle(p.olive,len*.044f,position(c.digitToInt()))
        }
    }
}
@Composable private fun FigurePart(art:Visual,style:String,code:String,mod:Modifier){
    val palette=pens
    Canvas(mod.semantics{contentDescription=art.altToken(code,style)}){paintTile(style,code,art.size,palette)}
}
@Composable private fun NetDiagram(art:Visual,big:Boolean){
    val p=pens
    val cells=art.tiles
    val nx=cells.maxOf{it[0].digitToInt()}+1
    val ny=cells.maxOf{it[1].digitToInt()}+1
    val shape=if(big)Modifier.aspectRatio((nx+1f)/(ny+.4f))else Modifier.height((LocalConfiguration.current.screenHeightDp*.196f).coerceIn(105f,185f).dp)
    Canvas(Modifier.fillMaxWidth().then(shape).semantics{contentDescription=art.studyCaption()}){
        val a=min(size.height/(ny+.17f),size.width/(nx+.2f))
        for(value in cells){
            val start=Offset((size.width-nx*a)*.5f+a*value[0].digitToInt(),(size.height-ny*a)*.5f+a*value[1].digitToInt())
            drawRect(p.white,start,Size(a,a))
            drawRect(p.ink,start,Size(a,a),style=Stroke((.022f*a).coerceAtLeast(1f)))
            caption(value[2].toString(),start+Offset(a*.5f,a*.5f),a*.51f,p.ink)
        }
    }
}
@Composable private fun FigureMatrix(art:Visual,withAnswers:List<String>?=null){
    if(art.shape=="net")NetDiagram(art,withAnswers!=null)
    else for(line in art.tiles.chunked(art.cols)){
        Row(Modifier.fillMaxWidth().padding(vertical=3.dp),horizontalArrangement=Arrangement.spacedBy(if(art.cols>=5)3.dp else 7.dp)){
            line.forEach{v->
                val ratio=if(withAnswers!=null)1.07f else when(art.shape){"tokens"->1.56f;"cells"->if(art.cols==2)2.30f else 1.43f;else->1f}
                FigurePart(art,art.shape,v,Modifier.weight(1f).aspectRatio(ratio).background(pens.white,corner)
                    .border(.7.dp,pens.rule,corner).padding(if(art.cols==5)2.dp else 5.dp))
            }
        }
    }
    if(art.legend!=""&&(art.shape!="net"||withAnswers!=null)){Gap(5);Hint(art.legend)}
    if(withAnswers!=null){
        Gap(9);Rule()
        for(i in 0..1){
            Row(Modifier.fillMaxWidth()){
                for(j in 0..1){
                    val k=2*i+j
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                        FigurePart(art,art.choice.ifBlank{art.shape},withAnswers[k],Modifier.fillMaxWidth(.94f).aspectRatio(1.35f).padding(5.dp))
                        Txt(choiceLetters[k],size=15,bold=true)
                    }
                }
            }
        }
    }
}

@Composable private fun ScaledFigures(a:Visual,answers:List<String>,close:()->Unit){
    var zoom by remember{mutableIntStateOf(1)}
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Column(Modifier.fillMaxSize().background(pens.paper).safeDrawingPadding().padding(12.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Txt("查看图形",Modifier.weight(1f),18,bold=true)
                Tool(R.drawable.ic_minus,"缩小"){zoom=(zoom-1).coerceAtLeast(0)}
                Hint("${100+zoom*40}%")
                Tool(R.drawable.ic_plus,"放大"){zoom=(zoom+1).coerceAtMost(5)}
                Tool(R.drawable.ic_x,"关闭"){close()}
            }
            Hint("放大后可按住图片上下左右拖动。")
            Gap(10)
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)){
                val dim=maxWidth*(1f+zoom*.4f)
                Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).verticalScroll(rememberScrollState())){
                    Column(Modifier.width(dim)){FigureMatrix(a,answers);Gap(10)}
                }
            }
        }
    }
}

@Composable internal fun ExercisePrompt(q:QuizItem){
    val art=remember(q.visual){q.visuals()}
    var full by remember{mutableStateOf(false)}
    if(q.extra!=""){SheetNote{Txt(q.extra,size=16)};Gap(13)}
    if(art?.type=="data"){DataVisual(art);Gap(12)}
    SelectionContainer{Txt(q.prompt,size=18)}
    if(art?.type=="fig"){
        var read by remember{mutableStateOf(false)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Inline(if(read)"收起说明"else "图形说明",icon=R.drawable.ic_eye){read=!read}
            Inline("放大图和选项",icon=R.drawable.ic_search){full=true}
        }
        if(read){SheetNote{Hint(art.studyCaption())};Gap(9)}
        Column(Modifier.clickable{full=true}){FigureMatrix(art)}
        if(full)ScaledFigures(art,q.answers){full=false}
    }
}
@Composable internal fun AnswerBoard(q:QuizItem,pick:Int,review:Boolean=false,select:(Int)->Unit={}){
    val art=remember(q.visual){q.visuals()}
    val shape=art?.takeIf{it.type=="fig"}
    val columns=if(shape==null)1 else 2
    val figureDp=(LocalConfiguration.current.screenHeightDp*(if(shape?.shape=="paper").145f else .119f)).coerceIn(73f,138f).dp
    for(r in 0 until 4/columns){
        Row(Modifier.fillMaxWidth().padding(bottom=9.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            for(j in 0 until columns){
                val i=r*columns+j;val chosen=pick==i;val answer=review&&i==q.key
                val color=when{answer->pens.olive;review&&chosen->pens.rust;chosen->pens.olive;else->pens.rule}
                val bg=when{answer->pens.wash;review&&chosen->pens.blush;chosen->pens.wash;else->pens.white}
                val name=choiceLetters[i]
                Column(Modifier.weight(1f).clip(corner).background(bg)
                    .border(if(chosen||answer)1.6.dp else .8.dp,color,corner)
                    .semantics(mergeDescendants=true){selected=chosen;contentDescription="选项 $name"}
                    .then(if(review)Modifier else Modifier.clickable(role=Role.RadioButton){select(i)})
                    .padding(horizontal=if(shape==null)12.dp else 7.dp,vertical=if(shape==null)13.dp else 6.dp)){
                    Box(Modifier.fillMaxWidth()){
                    if(shape!=null)FigurePart(shape,shape.choice.ifBlank{shape.shape},q.answers[i],Modifier.fillMaxWidth().height(figureDp).padding(horizontal=14.dp,vertical=1.dp))
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Txt(name,Modifier.width(27.dp),17,if(chosen||answer)color else pens.olive,true)
                        if(shape==null)Txt(q.answers[i],Modifier.weight(1f),17)
                        else Spacer(Modifier.weight(1f))
                        if(chosen||answer){Space(4);Glyph(if(review&&!answer)R.drawable.ic_x else R.drawable.ic_circle_check,18,color)}
                    }
                    }
                }
            }
        }
    }
}
