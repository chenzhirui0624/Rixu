package cn.rixu.daily

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.*

// Contextual MiSans alternates such as period.round have no cmap code point.
// Android PDF would emit a NUL where a decimal point should be during copy/extract.
internal const val PDF_FEATURES="'calt' 0, 'liga' 0, 'clig' 0"

/** Table-aware PDF layout used automatically for tabular chat replies and TSV.
 * Long notes with tabs still go through the normal flowing paragraph renderer. */
internal class OfficePdfTable private constructor(
    val rows:List<List<String>>,private val headers:TextPaint,
    private val text:TextPaint,private val widths:IntArray
){
    internal class Row(val cells:List<StaticLayout>,val height:Int,val number:Int)
    private val tint=Paint().apply{color=0xffedf0e5.toInt()}
    private val pale=Paint().apply{color=0xfffaf8f2.toInt()}
    private val rule=Paint().apply{color=0xffdedbcf.toInt();strokeWidth=.6f}
    fun layout(row:Int):Row{
        val cells=rows[row].mapIndexed{i,cell->
            val type=if(row==0)headers else text
            val direction=if(row>0&&cell.numberOrNull()!=null)Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
            StaticLayout.Builder.obtain(cell,0,cell.length,type,widths[i]-10)
                .setAlignment(direction).setIncludePad(false).setLineSpacing(1.2f,1.04f).build()
        }
        val height=12+(cells.maxOfOrNull{it.height}?:15)
        return Row(cells,height,row)
    }
    fun place(canvas:Canvas,row:Row,y:Float):Float{
        val end=y+row.height
        if(row.number%2==0)canvas.drawRect(52f,y,543f,end,if(row.number==0)tint else pale)
        var left=52f
        row.cells.forEachIndexed{i,cell->
            canvas.save()
            canvas.translate(left+5,y+(row.height-cell.height)*.5f)
            cell.draw(canvas)
            canvas.restore()
            left+=widths[i]
        }
        canvas.drawLine(52f,end,543f,end,rule)
        return end
    }
    companion object{
        fun from(raw:String,regular:Typeface,demibold:Typeface):OfficePdfTable?{
            if('\t' !in raw||'\n' !in raw)return null
            val rows=raw.lineSequence().filter{it.isNotBlank()}.map{it.split('\t')}.toList()
            val n=rows.firstOrNull()?.size?:return null
            if(n !in 2..10||rows.size !in 2..3600||rows.any{it.size!=n||it.any{v->v.length>96}})return null
            if(rows.first().all{it.isBlank()})return null
            val size=if(n>7)10f else 11f
            val text=TextPaint(Paint.ANTI_ALIAS_FLAG).apply{typeface=regular;textSize=size;color=0xff3c3027.toInt();fontFeatureSettings=PDF_FEATURES}
            val title=TextPaint(text).apply{typeface=demibold;color=0xff465036.toInt()}
            val request=IntArray(n){i->
                val heading=title.measureText(rows[0][i])
                val data=rows.asSequence().drop(1).maxOf{r->text.measureText(r[i])}
                ceil(max(heading,data)).toInt().coerceIn(22,200)+12
            }
            val room=491-n*34
            val extra=max(1,request.sum()-n*34)
            val widths=IntArray(n){i->34+room*(request[i]-34)/extra}
            repeat(491-widths.sum()){widths[it%n]++}
            // A single huge cell uses the flowing fallback instead of being cut.
            if(rows.any{r->r.indices.any{j->r[j].officeWidth()>(widths[j]-10)/12*32}})return null
            return OfficePdfTable(rows,title,text,widths)
        }
    }
}
