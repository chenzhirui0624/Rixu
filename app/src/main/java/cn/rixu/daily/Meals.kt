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


import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.*
import androidx.compose.ui.window.DialogProperties

fun String.decimalInput()=replace('，','.').replace(',','.').replace('。','.').let{
    if(it.matches(Regex("[0-9]{0,6}(\\.[0-9]{0,2})?")))it else null
}
val mealIcons=listOf(R.drawable.ic_sunrise,R.drawable.ic_sun,R.drawable.ic_moon,R.drawable.ic_apple)

@Composable private fun Bowl(){
    val p=pens
    Canvas(Modifier.size(95.dp,79.dp)){
        val f=size.width/102f
        withTransform({scale(f,f,Offset.Zero)}){
            drawOval(p.ink.copy(.08f),Offset(8f,69f),Size(82f,9f))
            drawRoundRect(p.rust.copy(.75f),Offset(35f,65f),Size(33f,8f),androidx.compose.ui.geometry.CornerRadius(3f))
            val base=if(p.dim)Color(0xffb56547)else Color(0xffbf6947)
            val grain=Color(0xfff9efd6)
            val leaves=if(p.dim)Color(0xffa2ae7e)else Color(0xff7a8859)
            drawOval(base.copy(.94f),Offset(6f,24f),Size(90f,22f))
            drawOval(grain,Offset(11f,21f),Size(80f,25f))
            for(i in 0..5){
                val x=32f+6*i;val y=19f+(i-3).toFloat().pow(2)*.8f
                drawCircle(grain,7f,Offset(x,y));drawLine(Color(0xffddc79e),Offset(x-1,y+1),Offset(x+2,y-1),1.5f,StrokeCap.Round)
            }
            for(i in 0..2){
                val cx=Offset(17f+i*8,25f+(i-1).toFloat().pow(2)*3)
                withTransform({rotate(-51f+35f*i,cx)}){
                    drawOval(if(i%2==0)leaves else Color(0xff9ca878),cx-Offset(7f,15f),Size(14f,30f))
                    drawLine(grain.copy(.65f),cx+Offset(0f,13f),cx-Offset(0f,8f),1.3f)
                }
            }
            drawCircle(Color(0xffdf8355),11f,Offset(79f,29f))
            drawCircle(Color(0xfffff6dc),13f,Offset(58f,30f))
            drawCircle(Color(0xffebab4f),7.7f,Offset(58f,30f))
            drawLine(p.ink,Offset(70f,39f),Offset(89f,3f),2.3f,StrokeCap.Round)
            drawLine(p.ink,Offset(75f,40f),Offset(98f,7f),2.3f,StrokeCap.Round)
            val dish=Path().apply{moveTo(6f,35f);quadraticTo(51f,44f,96f,35f);cubicTo(88f,82f,13f,82f,6f,35f);close()}
            drawPath(dish,base)
            drawPath(Path().apply{moveTo(10f,44f);quadraticTo(51f,53f,92f,44f)},grain.copy(.95f),style=Stroke(1.8f))
            for(i in 0..5){
                val x=26f+i*10f
                drawLine(grain.copy(.85f),Offset(x,54f),Offset(x+2,57f),2f,StrokeCap.Round)
            }
        }
    }
}

@Composable fun EatDay(d:Dest){
    val s=ui;val b=book;val c=LocalContext.current
    var day by rememberSaveable{mutableStateOf(d.day.ifBlank{dayNow()})}
    val date=day.asDay()
    val meals=remember(b.meals,day){b.onPlate(day)}
    val weight=b.weigh.byId(day)
    val t=meals.intake();val goal=b.config.mealGoal
    var weigh by rememberSaveable{mutableStateOf(false)}
    fun add(i:Int)=s.open("meal",day=day,num=i)
    Pad("餐食与体重",actions={
        Tool(R.drawable.ic_chart_line,"饮食和体重趋势"){s.open("trends",day=day)}
        Tool(R.drawable.ic_settings_2,"餐食偏好"){s.open("mealPrefs")}
    }){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Tool(R.drawable.ic_chevron_left,"前一天",Modifier.offset(x=(-10).dp)){day=date.minusDays(1).toString()}
            Row(Modifier.weight(1f).heightIn(min=46.dp).clickable{c.datePicker(day){day=it}},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
                Txt(if(date.year==LocalDate.now().year)date.cn()+"  "+date.weekName() else day,size=17,bold=true)
                Space(6);Glyph(R.drawable.ic_chevron_down,17)
            }
            Tool(R.drawable.ic_chevron_right,"后一天",Modifier.offset(x=10.dp)){day=date.plusDays(1).toString()}
        }
        if(day!=dayNow())Box(Modifier.fillMaxWidth(),Alignment.Center){Inline("回到今天"){day=dayNow()}}
        Gap(6)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(pens.wash).clickable{s.open("trends",day=day)}.padding(17.dp,15.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Hint("饮食记录   /   已记 "+meals.size+" 餐")
                    if(t.recorded==t.unknown)Txt(if(t.recorded==0)"从一餐开始"else "热量未估算",size=23,serif=true)
                    else Row(verticalAlignment=Alignment.CenterVertically){
                        Txt(t.known.inKcal(),size=31,serif=true);Space(6);Hint("千卡 · 估算")
                    }
                    if(t.unknown>0&&t.unknown<t.recorded)Hint("另有 "+t.unknown+" 餐未估算",color=pens.rust)
                    if(goal>0)Hint("个人参考值  $goal 千卡")
                }
                Bowl()
            }
            if(goal>0){
                Gap(10)
                Box(Modifier.fillMaxWidth().height(6.dp).background(pens.rule,CircleShape)){
                    Box(Modifier.fillMaxWidth((t.known/goal).toFloat().coerceIn(0f,1f)).fillMaxHeight().background(pens.olive,CircleShape))
                }
            }
        }
        Gap(10)
        mealtime.forEachIndexed{i,name->
            val slots=meals.filter{it.period==i}
            Row(Modifier.fillMaxWidth().heightIn(min=59.dp).clickable{add(i)},verticalAlignment=Alignment.CenterVertically){
                Glyph(mealIcons[i],22,if(i==0)pens.rust else pens.olive);Space(11)
                Txt(name,Modifier.weight(1f),17,bold=true)
                if(slots.size>1)Hint(slots.intake().caption())
                Tool(R.drawable.ic_plus,"添加"+name,Modifier.offset(x=8.dp),size=21){add(i)}
            }
            slots.forEach{meal->
                Row(Modifier.fillMaxWidth().clickable{s.open("meal",meal.id,day)}.padding(bottom=12.dp),verticalAlignment=Alignment.CenterVertically){
                    meal.photo?.let{LocalPhoto(it,Modifier.size(55.dp).clip(corner),crop=true);Space(10)}
                    Column(Modifier.weight(1f)){
                        Txt(meal.names(),size=15,lines=2)
                        Hint(meal.minute.hm()+(if(meal.items.isNotEmpty()&&meal.note!="")"  "+meal.note.take(38) else ""))
                    }
                    Space(9);Txt(meal.value(),size=14,color=pens.olive);Space(5);Glyph(R.drawable.ic_chevron_right,16)
                }
            }
            Rule()
        }
        Gap(5)
        Line("体重",weight?.note.orEmpty(),R.drawable.ic_scale,value=weight?.let{it.kg.shortN()+" kg"}?:"记录"){weigh=true}
        Line("饮食和体重趋势","看近 7 天、30 天或 90 天",R.drawable.ic_chart_line){s.open("trends",day=day)}
        Line("常吃的一餐",icon=R.drawable.ic_chef_hat,value=b.recipes.size.toString()){s.open("recipes",day=day)}
        Line("设置与数据来源","个人参考值、识图与食物库",R.drawable.ic_info_circle){s.open("mealPrefs")}
        Gap(12);Hint("热量按你记录的食物和份量估算。漏记、食材品种和烹饪方式都会带来误差。")
    }
    if(weigh)WeightDialog(day){weigh=false}
}
@Composable fun WeightDialog(day:String,close:()->Unit){
    val s=ui;val w=book.weigh.byId(day)
    var field by rememberSaveable{mutableStateOf(w?.kg?.shortN().orEmpty())}
    var unit by rememberSaveable{mutableIntStateOf(0)}
    var note by rememberSaveable{mutableStateOf(w?.note.orEmpty())}
    val kg=(field.toDoubleOrNull()?:0.0)/(unit+1)
    Question("记录体重","$day · 每天保留一条，可随时修改",ok="保存",enabled=kg in 1.0..1500.0,close=close,body={
        Choices(listOf("千克 kg","市斤"),unit){n->
            if(n!=unit){if(kg>0.0)field=(kg*(n+1)).shortN();unit=n}
        }
        Gap(10);Field(field,if(unit==0)"体重（千克）"else "体重（斤）",decimal=true){it.decimalInput()?.let{f->field=f}}
        Gap(10);Field(note,"备注，例如早起空腹",limit=120){note=it}
        if(unit==1&&kg>0){Gap(5);Hint("约 "+kg.shortN()+" 千克")}
        if(w!=null)Inline("删除这天的体重",color=pens.rust){
            close();s.confirm("删除体重记录？","$day  "+w.kg.shortN()+" kg","删除",true){s.update{it.copy(weigh=it.weigh.dropId(day))}}
        }
    }){s.update{it.copy(weigh=it.weigh.put(Weigh(day,kg,note.trim())))};close()}
}


@Composable private fun TrendGraph(values:List<Double?>,bars:Boolean){
    val list=values.filterNotNull()
    if(list.isEmpty()){Gap(9);Hint(if(bars)"有估算热量的记录后会显示柱状图。"else "开始记录后会显示体重变化。");Gap(12);return}
    val high=list.maxOrNull()!!
    val low=if(bars)0.0 else list.minOrNull()!!
    val range=(high-low).coerceAtLeast(0.2)
    val p=pens
    Column{
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            Hint("最高 "+high.shortN());Hint("最低 "+list.minOrNull()!!.shortN())
        }
        Gap(9)
        Canvas(Modifier.height(105.dp).fillMaxWidth().semantics{contentDescription=if(bars)"已估算的每日热量，详见下方列表"else "体重变化，详见下方列表"}){
            val dx=size.width/values.size
            val w=min(dx*.57f,23.dp.toPx())
            for(k in 0..2)drawLine(p.rule,Offset(0f,size.height*k/2f),Offset(size.width,size.height*k/2f),1.dp.toPx())
            var previous:Offset?=null
            values.forEachIndexed{i,v->
                val x=dx*(i+.5f)
                if(v!=null){
                    val y=if(!bars&&high==low)size.height/2 else (size.height*(1.0-(v-low)/range)).toFloat()
                    val point=Offset(x,y)
                    if(bars)drawLine(p.olive,Offset(x,size.height),Offset(x,y.coerceAtMost(size.height-1f)),w,StrokeCap.Butt)
                    else{
                        previous?.let{drawLine(p.rust,it,point,2.dp.toPx(),StrokeCap.Round)}
                        drawCircle(p.rust,min(4.dp.toPx(),dx*.35f).coerceAtLeast(2.dp.toPx()),point)
                        previous=point
                    }
                }
            }
        }
        Gap(4)
    }
}
@Composable fun Trends(d:Dest){
    val s=ui;val b=book;val c=LocalContext.current
    var to by rememberSaveable{mutableStateOf(d.day.ifBlank{dayNow()})}
    var index by rememberSaveable{mutableIntStateOf(0)}
    val n=listOf(7,30,90)[index]
    val days=remember(n,to){List(n){to.asDay().minusDays((n-it-1).toLong()).toString()}}
    val meals=remember(b.meals,days){b.meals.filter{it.day>=days.first()&&it.day<=to}.groupBy{it.day}.mapValues{it.value.intake()}}
    val weights=remember(b.weigh,days){b.weigh.filter{it.id>=days.first()&&it.id<=to}.associateBy{it.id}}
    val kg=days.map{weights[it]?.kg}
    val known=days.map{meals[it]?.takeIf{m->m.unknown<m.recorded}?.known?.roundToLong()?.toDouble()}
    val visible=days.filter{it in weights||it in meals}.reversed()
    BaseList("饮食和体重趋势",actions={Tool(R.drawable.ic_calendar,"选择最后一天"){c.datePicker(to){to=it}}}){
        item{
            Choices(listOf("7 天","30 天","90 天"),index){index=it}
            DayChoice("截止日期",to,clear=false){to=it}
            Rule();Headline("体重","千克")
            val points=kg.filterNotNull()
            if(points.size>=2){
                val diff=points.last()-points.first()
                Hint("共 "+points.size+" 次  ·  首末变化 "+(if(diff>0)"+"else "")+diff.shortN()+" kg")
            }
            Gap(8);TrendGraph(kg,false)
            if(points.isNotEmpty())RangeDates(days)
            Gap(14);Headline("已记热量","千卡")
            val count=known.count{it!=null}
            if(count>0)Hint("有估算的 $count 天，平均每天约 "+known.filterNotNull().average().inKcal()+" 千卡")
            Gap(8);TrendGraph(known,true)
            if(count>0)RangeDates(days)
            Gap(12);Hint("折线连接实际称重日。热量均值只统计有估算值的日期，可能包含只记了一餐的日子。")
            Gap(12);Rule();Headline("逐日查看")
            if(visible.isEmpty())Empty("这段时间还没有饮食或体重记录。")
        }
        items(visible){day->
            Line(day,meals[day]?.caption().orEmpty(),value=weights[day]?.let{it.kg.shortN()+" kg"}.orEmpty()){s.open("meals",day=day)}
        }
    }
}
@Composable private fun RangeDates(days:List<String>){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Hint(days.first().asDay().cn());Hint(days.last().asDay().cn())}
}
@Composable fun MealSettings(){
    val s=ui;val b=book;val p=b.config
    var goal by rememberSaveable{mutableStateOf(p.mealGoal.takeIf{it!=0}?.toString().orEmpty())}
    Pad("餐食偏好"){
        Flag("在首页显示餐食",p.showMeals,"隐藏后仍可从设置进入。"){v->s.config{it.copy(showMeals=v)}}
        Label("每日热量参考值","选填 · 千卡")
        Row(verticalAlignment=Alignment.CenterVertically){
            Field(goal,"留空关闭",Modifier.weight(1f),numeric=true,limit=5){v->if(v.all{it.isDigit()})goal=v}
            Space(9)
            val valid=goal.isBlank()||goal.toIntOrNull() in 1..50000
            Primary("保存",Modifier.widthIn(min=77.dp),enabled=valid){
                s.config{it.copy(mealGoal=goal.toIntOrNull()?:0)}
                s.notify(if(goal=="")"已关闭参考值" else "已保存个人参考值")
            }
        }
        Gap(8);Hint("仅用于与个人计划对照。日序不自动计算减重目标，也不根据餐食给出医疗建议。")
        Gap(12);Line("照片识别","仅在逐张确认后发送到自己配置的服务",R.drawable.ic_camera){s.open("visionApi")}
        Label("怎样记录更准")
        Txt("按实际吃下的可食部分称重。米、肉和蔬菜要区分生熟，去掉骨头、果核等。碗、份、勺是可调整的示例。")
        Gap(9);Txt("分菜时可先把整锅食材逐项录入，点「按比例分餐」，再填成品总重和自己吃的克数。油和调味料若已经包含在成品估值中，就不用再加一次。")
        Gap(9);Txt("有营养成分表时，优先使用包装标注的计量单位。1 千卡等于 4.184 千焦。克和毫升不能直接互换。")
        Gap(11);Rule();Label("食物数据")
        Hint("USDA FoodData Central · SR Legacy，2018 年 4 月版。使用能量项 1008，每 100 克可食部分的千卡数。收录 7,793 项，192 项附中文常用名称。餐馆菜式采自美国餐馆，烹饪与份量仅供参考。可按英文名或 FDC 编号检索。")
        Line("食物库原始数据","fdc.nal.usda.gov",R.drawable.ic_external_link){s.link("https://fdc.nal.usda.gov/download-datasets/")}
        Line("千焦与千卡换算","张掖市卫生健康委员会",R.drawable.ic_external_link){s.link("https://www.zhangye.gov.cn/wjw/ztzl/jkxj/202205/t20220530_854022.html")}
    }
}
@Composable fun Recipes(d:Dest){
    val b=book;val s=ui
    BaseList("常吃的一餐"){
        item{Hint("这里只保存食物和份量，照片和私人的备注留在原来的那一餐。");Gap(7)
            if(b.recipes.isEmpty())Empty("记录一餐时，添加食物后点「存为常吃」，下次就能直接用。")
        }
        items(b.recipes.reversed()){r->
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f).clickable{s.open("meal",day=d.day,text=r.id,num=nowMeal())}.padding(vertical=12.dp)){
                    Txt(r.title,bold=true)
                    Hint(r.items.joinToString("、"){it.title}+" · 约 "+r.items.sumOf{it.kcal()}.inKcal()+" 千卡")
                }
                Tool(R.drawable.ic_trash,"删除常吃餐",color=pens.soft,size=19){
                    s.confirm("移除「"+r.title+"」？","已记的各餐保持原样。","移除",true){s.update{it.copy(recipes=it.recipes.dropId(r.id))}}
                }
            }
            Rule()
        }
        item{Gap(18);Primary("记录新的一餐"){s.open("meal",day=d.day,num=nowMeal())}}
    }
}

