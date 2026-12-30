@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.io.File

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke

data class Pens(val paper:Color,val ink:Color,val soft:Color,val olive:Color,val rust:Color,
                val rule:Color,val wash:Color,val blush:Color,val white:Color,val dim:Boolean)
val dayPens=Pens(Color(0xFFFBF7EF),Color(0xFF3C2D25),Color(0xFF74685D),Color(0xFF586345),Color(0xFFAA4D30),
    Color(0xFFE3D7C6),Color(0xFFF0ECDD),Color(0xFFF9E8DC),Color(0xFFFFFDF8),false)
val nightPens=Pens(Color(0xFF251F1C),Color(0xFFF2E6CF),Color(0xFFC2B3A0),Color(0xFFC6D1A7),Color(0xFFFFAB84),
    Color(0xFF4A4139),Color(0xFF302E26),Color(0xFF412C25),Color(0xFF2A2521),true)
val leaf=FontFamily(Font(R.font.leaf))
val inkFont=FontFamily(Font(R.font.ink))
private val miSans=FontFamily(
    Font(R.font.misans_regular,FontWeight.Normal),
    Font(R.font.misans_demibold,FontWeight.SemiBold)
)
private val fontLocal=staticCompositionLocalOf{miSans}
val readingFont @Composable get()=fontLocal.current
val paperLocal=staticCompositionLocalOf{dayPens}
val appLocal=staticCompositionLocalOf<Desk>{error("No presenter")}
val dataLocal=compositionLocalOf<Book>{error("No notebook")}
val pens @Composable get()=paperLocal.current
val ui @Composable get()=appLocal.current
val book @Composable get()=dataLocal.current
val corner=RoundedCornerShape(12.dp)

@Composable fun PaperTheme(dark:Boolean,systemFont:Boolean=false,content:@Composable ()->Unit){
    val p=if(dark)nightPens else dayPens
    val colors=(if(dark)darkColorScheme()else lightColorScheme()).copy(
        primary=p.olive,onPrimary=p.paper,secondary=p.rust,onSecondary=p.paper,
        background=p.paper,onBackground=p.ink,surface=p.paper,onSurface=p.ink,
        surfaceContainer=p.white,surfaceContainerHigh=p.wash,surfaceContainerHighest=p.wash,
        primaryContainer=p.wash,onPrimaryContainer=p.ink,secondaryContainer=p.blush,onSecondaryContainer=p.rust,
        onSurfaceVariant=p.soft,surfaceVariant=p.wash,outline=p.rule,outlineVariant=p.rule,error=p.rust
    )
    val bodyFont=if(systemFont)FontFamily.Default else miSans
    CompositionLocalProvider(paperLocal provides p,fontLocal provides bodyFont){
        MaterialTheme(colorScheme=colors,typography=Typography(bodyLarge=TextStyle(fontFamily=bodyFont,fontSize=16.sp,lineHeight=25.sp,letterSpacing=0.sp,color=p.ink)),
            content=content)
    }
}
@Composable fun Txt(text:String,mod:Modifier=Modifier,size:Int=16,color:Color=pens.ink,bold:Boolean=false,
                    serif:Boolean=false,lines:Int=Int.MAX_VALUE,align:TextAlign=TextAlign.Start,through:Boolean=false){
    Text(text,mod,color=color,fontSize=size.sp,lineHeight=(size*1.5f).sp,fontFamily=if(serif)leaf else readingFont,
        fontWeight=if(bold&&!serif)FontWeight.SemiBold else FontWeight.Normal,maxLines=lines,
        overflow=TextOverflow.Ellipsis,textAlign=align,letterSpacing=0.sp,textDecoration=if(through)TextDecoration.LineThrough else null)
}
@Composable fun Hint(text:String,mod:Modifier=Modifier,color:Color=pens.soft)=Txt(text,mod,14,color)
@Composable fun Glyph(icon:Int,size:Int=22,color:Color=pens.olive,what:String?=null){
    Icon(painterResource(icon),contentDescription=what,modifier=Modifier.size(size.dp),tint=color)
}
@Composable fun Tool(icon:Int,label:String,mod:Modifier=Modifier,color:Color=pens.olive,size:Int=23,
                     enabled:Boolean=true,click:()->Unit){
    Box(mod.size(46.dp).clip(CircleShape).clickable(enabled=enabled,role=Role.Button,onClick=click),
        contentAlignment=Alignment.Center){Glyph(icon,size,if(enabled)color else pens.rule,label)}
}
@Composable fun Gap(height:Int=12)=Spacer(Modifier.height(height.dp))
@Composable fun Space(width:Int=10)=Spacer(Modifier.width(width.dp))
@Composable fun Rule(mod:Modifier=Modifier)=HorizontalDivider(mod,thickness=0.8.dp,color=pens.rule)
@Composable fun Inline(label:String,mod:Modifier=Modifier,color:Color=pens.olive,icon:Int=0,enabled:Boolean=true,click:()->Unit){
    Row(mod.heightIn(min=43.dp).clip(corner).clickable(enabled=enabled,role=Role.Button,onClick=click).padding(horizontal=7.dp,vertical=5.dp),
        verticalAlignment=Alignment.CenterVertically){
        if(icon!=0){Glyph(icon,18,color);Space(5)}
        Txt(label,size=15,color=if(enabled)color else pens.soft.copy(alpha=.55f),bold=true,lines=2)
    }
}
@Composable fun Primary(label:String,mod:Modifier=Modifier.fillMaxWidth(),icon:Int=0,
                        enabled:Boolean=true,outline:Boolean=false,hot:Boolean=false,click:()->Unit){
    val f=if(hot)pens.rust else pens.olive
    val text=if(outline)f else pens.paper
    val bg=if(outline)Modifier.border(1.dp,if(enabled)pens.rule else pens.wash,corner) else Modifier.background(f)
    Row(mod.heightIn(min=48.dp).alpha(if(enabled)1f else .5f).clip(corner).then(bg).clickable(enabled=enabled,role=Role.Button,onClick=click)
        .padding(vertical=11.dp,horizontal=13.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
        if(icon!=0){Glyph(icon,20,text);Space(8)}
        Txt(label,size=16,color=text,bold=true,align=TextAlign.Center)
    }
}
@Composable fun Pick(label:String,chosen:Boolean=false,mod:Modifier=Modifier,click:()->Unit){
    Box(mod.heightIn(min=39.dp).clip(RoundedCornerShape(10.dp))
        .then(if(chosen)Modifier.background(pens.olive)else Modifier.border(1.dp,pens.rule,RoundedCornerShape(10.dp)))
        .semantics{selected=chosen}.clickable(role=Role.Button,onClick=click).padding(horizontal=13.dp,vertical=7.dp),Alignment.Center){
        Txt(label,size=14,color=if(chosen)pens.paper else pens.ink,bold=chosen,align=TextAlign.Center)
    }
}
@Composable fun ChoiceGrid(labels:List<String>,index:Int,click:(Int)->Unit){
    val count=if(LocalDensity.current.fontScale>1.4f)2 else 3
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        labels.chunked(count).forEachIndexed{row,items->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                items.forEachIndexed{column,label->
                    val i=row*count+column
                    Pick(label,index==i,Modifier.weight(1f)){click(i)}
                }
                repeat(count-items.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}
@Composable fun Choices(labels:List<String>,index:Int,click:(Int)->Unit){
    FlowRow(horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        labels.forEachIndexed{i,l->Pick(l,index==i){click(i)}}
    }
}
@Composable fun Headline(label:String,sub:String="",mod:Modifier=Modifier,trail:@Composable RowScope.()->Unit={}){
    Row(mod.fillMaxWidth().heightIn(min=51.dp),verticalAlignment=Alignment.CenterVertically){
        FlowRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(9.dp),itemVerticalAlignment=Alignment.CenterVertically){
            Txt(label,size=22,serif=true)
            if(sub!="")Txt(sub,size=15,color=pens.soft)
        }
        trail()
    }
}
@Composable fun Label(label:String,end:String=""){
    Row(Modifier.fillMaxWidth().padding(top=17.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
        Txt(label,Modifier.weight(1f),16,bold=true)
        if(end!="")Txt(end,size=13,color=pens.soft)
    }
}
val localGoBack=compositionLocalOf<(() -> Unit)?>{null}
@Composable fun GuardBack(go:()->Unit,content:@Composable ()->Unit){
    BackHandler{go()}
    CompositionLocalProvider(localGoBack provides go,content=content)
}
@Composable fun Top(title:String,back:Boolean=true,actions:@Composable RowScope.()->Unit={}){
    val s=ui;val go=localGoBack.current
    Row(Modifier.fillMaxWidth().heightIn(min=58.dp).padding(start=if(back)4.dp else 21.dp,end=7.dp),verticalAlignment=Alignment.CenterVertically){
        if(back)Tool(R.drawable.ic_arrow_left,"返回",color=pens.ink){if(go==null)s.back()else go()}
        Txt(title,Modifier.weight(1f),if(back)21 else 26,serif=true,lines=if(back)2 else 1)
        actions()
    }
    Rule(Modifier.padding(horizontal=19.dp))
}
@Composable fun Pad(title:String,back:Boolean=true,actions:@Composable RowScope.()->Unit={},bottom:@Composable ()->Unit={},content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxSize()){
        Top(title,back,actions)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp)){
            Gap(12);content();Gap(32)
        }
        bottom()
    }
}
@Composable fun BaseList(title:String,back:Boolean=true,actions:@Composable RowScope.()->Unit={},
                         top:@Composable ()->Unit={},bottom:@Composable ()->Unit={},content:LazyListScope.()->Unit){
    Column(Modifier.fillMaxSize()){
        Top(title,back,actions);top()
        LazyColumn(modifier=Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(20.dp,10.dp,20.dp,32.dp),content=content)
        bottom()
    }
}
@Composable fun Line(title:String,desc:String="",icon:Int=0,value:String="",arrow:Boolean=true,accent:Boolean=false,
                     mod:Modifier=Modifier,click:(()->Unit)?=null){
    Row(mod.fillMaxWidth().heightIn(min=54.dp).then(if(click!=null)Modifier.clickable(role=Role.Button,onClick=click) else Modifier)
        .padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
        if(icon!=0){Glyph(icon,23);Space(13)}
        Column(Modifier.weight(1f)){
            Txt(title,color=if(accent)pens.rust else pens.ink,bold=true)
            if(desc!=""){Gap(2);Txt(desc,size=14,color=pens.soft,lines=4)}
        }
        if(value!=""){Space(8);Txt(value,Modifier.widthIn(max=130.dp),15,pens.olive,lines=2)}
        if(arrow&&click!=null){Space(4);Glyph(R.drawable.ic_chevron_right,18)}
    }
    Rule()
}
@Composable fun Flag(label:String,on:Boolean,desc:String="",toggle:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp).clickable(role=Role.Switch){toggle(!on)}.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Txt(label,bold=true)
            if(desc!=""){Gap(3);Hint(desc)}
        }
        Space(8);Switch(on,null,Modifier.scale(.86f),colors=SwitchDefaults.colors(checkedTrackColor=pens.olive,checkedThumbColor=pens.paper,
            uncheckedTrackColor=pens.rule,uncheckedBorderColor=pens.rule,uncheckedThumbColor=pens.white))
    }
    Rule()
}
@Composable fun SheetNote(content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth().background(pens.wash,corner).padding(15.dp,13.dp)){content()}
}
@Composable fun Field(value:String,hint:String,mod:Modifier=Modifier.fillMaxWidth(),multi:Boolean=false,minLines:Int=1,secret:Boolean=false,
                      numeric:Boolean=false,english:Boolean=false,limit:Int=if(multi)30000 else 300,decimal:Boolean=false,onChange:(String)->Unit){
    val type=when{secret->KeyboardType.Password;decimal->KeyboardType.Decimal;numeric->KeyboardType.Number;english->KeyboardType.Ascii;else->KeyboardType.Text}
    BasicTextField(value,{if(it.length<=limit)onChange(it)},mod.heightIn(min=51.dp).clip(corner)
        .background(pens.white).border(1.dp,pens.rule,corner).padding(14.dp,12.dp),
        textStyle=TextStyle(fontFamily=readingFont,color=pens.ink,fontSize=17.sp,lineHeight=26.sp),
        cursorBrush=SolidColor(pens.olive),singleLine=!multi,minLines=if(multi)minLines else 1,
        visualTransformation=if(secret)PasswordVisualTransformation()else VisualTransformation.None,
        keyboardOptions=KeyboardOptions(keyboardType=type,autoCorrectEnabled=if(secret||english)false else null,
            imeAction=if(multi)ImeAction.Default else ImeAction.Done),
        decorationBox={inner->Box{if(value=="")Txt(hint,size=16,color=pens.soft);inner()}})
}
@Composable fun Question(title:String,details:String="",ok:String="确定",cancel:String="取消",
                         enabled:Boolean=true,negative:Boolean=false,
                         close:()->Unit,body:@Composable ColumnScope.()->Unit={},yes:()->Unit){
    Dialog(onDismissRequest=close){
        Surface(Modifier.widthIn(max=450.dp).fillMaxWidth(),shape=RoundedCornerShape(20.dp),color=pens.paper){
            Column(Modifier.padding(21.dp,20.dp,21.dp,14.dp)){
                Txt(title,size=21,serif=true)
                Gap(10)
                Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState())){
                    if(details!=""){Txt(details,size=15);Gap(9)}
                    body()
                }
                Gap(12)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically){
                    Inline(cancel,color=pens.soft,click=close)
                    Space(12)
                    Primary(ok,Modifier.widthIn(min=80.dp),enabled=enabled,hot=negative,click=yes)
                }
            }
        }
    }
}
fun Context.datePicker(initial:String="",onPick:(String)->Unit){
    val d=runCatching{initial.asDay()}.getOrDefault(LocalDate.now())
    DatePickerDialog(this,{_,y,m,k->onPick(LocalDate.of(y,m+1,k).toString())},d.year,d.monthValue-1,d.dayOfMonth).show()
}
fun Context.clockPicker(initial:Int,onPick:(Int)->Unit){
    val m=if(initial<0)540 else initial
    TimePickerDialog(this,{_,hour,min->onPick(hour*60+min)},m/60,m%60,true).show()
}
@Composable fun DayChoice(label:String,value:String,empty:String="选择日期",clear:Boolean=true,choose:(String)->Unit){
    val c=LocalContext.current
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).heightIn(min=52.dp).clickable{c.datePicker(value,choose)},verticalAlignment=Alignment.CenterVertically){
            Glyph(R.drawable.ic_calendar,20);Space()
            Txt(label,Modifier.weight(1f));Space(4);Txt(value.ifBlank{empty},size=15,color=if(value=="")pens.soft else pens.olive)
        }
        if(clear&&value!="")Tool(R.drawable.ic_x,"清除"+label,Modifier.size(39.dp),size=16){choose("")}
    }
    Rule()
}
@Composable fun TimeChoice(label:String,value:Int,empty:String="不提醒",clear:Boolean=true,choose:(Int)->Unit){
    val c=LocalContext.current
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Row(Modifier.weight(1f).heightIn(min=52.dp).clickable{c.clockPicker(value,choose)},verticalAlignment=Alignment.CenterVertically){
            Glyph(R.drawable.ic_clock,20);Space()
            Txt(label,Modifier.weight(1f));Txt(value.hm().ifBlank{empty},size=15,color=if(value<0)pens.soft else pens.olive)
        }
        if(clear&&value>=0)Tool(R.drawable.ic_x,"清除"+label,Modifier.size(39.dp),size=16){choose(-1)}
    }
    Rule()
}
@Composable fun WeekPick(days:String,change:(String)->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        "一二三四五六日".forEachIndexed{i,c->
            val n=(i+1).toString();val yes=days.contains(n)
            Box(Modifier.weight(1f).heightIn(min=42.dp).clip(corner).background(if(yes)pens.olive else pens.wash)
                .semantics{selected=yes}.clickable{change(if(yes)days.replace(n,"")else (days+n).toList().sorted().joinToString(""))},Alignment.Center){
                Txt(c.toString(),color=if(yes)pens.paper else pens.ink)
            }
        }
    }
}
@Composable fun ProjectChoice(id:String,select:(String)->Unit) {
    val items=book.goals
    if(items.isNotEmpty()){
        Label("关联目标")
        Choices(listOf("无")+items.map{it.title},items.indexOfFirst{it.id==id}+1){select(items.getOrNull(it-1)?.id?:"")}
    }
}
fun LocalDate.label(today:LocalDate=LocalDate.now())=when(this){today->"今天";today.plusDays(1)->"明天";today.minusDays(1)->"昨天"
    else->if(year==today.year)cn() else toString()}
fun durationText(min:Int)=when{min<60->"$min 分钟";min%60==0->"${min/60} 小时";else->"${min/60} 小时 ${min%60} 分钟"}
fun secText(sec:Int)="%02d:%02d".format(java.util.Locale.ROOT,sec.coerceAtLeast(0)/60,sec.coerceAtLeast(0)%60)
@Composable fun Buttons(primary:String,second:String,first:()->Unit,other:()->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Primary(primary,Modifier.weight(1f),click=first)
        Primary(second,Modifier.weight(1f),outline=true,click=other)
    }
}
@Composable fun BottomSave(title:String,enabled:Boolean=true,click:()->Unit){
    Column(Modifier.fillMaxWidth()){Rule();Box(Modifier.padding(horizontal=20.dp,vertical=12.dp)){Primary(title,enabled=enabled,click=click)}}
}
@Composable fun Empty(message:String){
    Hint(message,Modifier.fillMaxWidth().padding(vertical=27.dp))
}
@Composable fun liveClock(step:Long=1000):Long{
    val instant by produceState(now(),step){while(true){value=now();delay(step-now()%step+6)}}
    return instant
}
fun List<String>.joinInfo()=filter{it.isNotBlank()}.joinToString(" · ")

