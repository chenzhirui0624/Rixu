package cn.rixu.daily

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.pow

internal enum class QuickFormula(val label:String,val fields:List<String>,val example:List<String>,val how:String){
    CHANGE("增长率",listOf("基期量","现期量"),listOf("80","96"),"增长率 = 增长量 ÷ 基期量。增长量 = 现期量 − 基期量。"),
    BASE("还原基期",listOf("现期量","增长率（%）"),listOf("150","25"),"基期量 = 现期量 ÷（1 + 增长率）。下降时填负增长率。"),
    SHARE("现期比重",listOf("部分量","总体量"),listOf("72","160"),"比重 = 部分量 ÷ 总体量。两个量须先统一单位。"),
    DELTA("两期比重",listOf("现期部分量","现期总体量","部分增长率（%）","总体增长率（%）"),listOf("72","160","20","10"),
        "基期比重 = 现期比重 ×（1 + 总体增长率）÷（1 + 部分增长率）。两期比重之差用百分点表示。"),
    ANNUAL("年均增长",listOf("起始量","末期量","间隔年数"),listOf("100","121","2"),"年均增长率 =（末期量 ÷ 起始量）的 n 次方根 − 1。2022 年到 2025 年有 3 个增长间隔。"),
    AVERAGE("平均数变化",listOf("总量增长率（%）","份数增长率（%）"),listOf("12","5"),
        "平均数增长率 =（总量增长率 − 份数增长率）÷（1 + 份数增长率）。两项都填百分数的数值。"),
    COMPOUND("间隔增长",listOf("第一段增长率（%）","第二段增长率（%）"),listOf("20","-15"),
        "合计增长率 =（1 + 第一段增长率）×（1 + 第二段增长率）− 1。两段时间首尾相接。")
}
internal data class Calculation(val main:String,val lines:List<String>,val steps:String){
    fun describe(type:QuickFormula,entry:List<String>)=listOf(type.label,type.fields.zip(entry).joinToString("　"){it.first+" "+it.second},
        main,lines.joinToString("\n"),type.how,steps).filter{it.isNotBlank()}.joinToString("\n")
}
private val precision=MathContext(28,RoundingMode.HALF_UP)
internal fun BigDecimal.shown(n:Int=4):String{
    val simple=setScale(n,RoundingMode.HALF_UP)
    return if(signum()!=0&&simple.signum()==0)round(MathContext(4,RoundingMode.HALF_UP)).stripTrailingZeros().toEngineeringString()
        else simple.readableDecimal()
}
private fun BigDecimal.pct()=movePointRight(2).shown()+"%"
internal fun QuickFormula.calculate(values:List<String>):Calculation{
    need(values.size==fields.size,"请检查输入项")
    val nums=values.mapIndexed{i,raw->
        var tmp=raw.trim().replace('，',',').replace('−','-').replace('％','%')
        val field=fields[i]
        val rate=field.contains("%")
        if(rate)tmp=tmp.removeSuffix("%").trim()
        val v=tmp.numberOrNull()?:throw UserIssue("请填写有效的"+field)
        if(!rate)need(v.signum()>=0,"本工具按非负总量计算，下降请在增长率前加负号")
        else need(v>=BigDecimal("-100"),"假设数量非负，降幅不能超过 100%")
        if(rate)v.movePointLeft(2)else v
    }
    val one=BigDecimal.ONE
    val x=nums[0];val y=nums[1]
    fun cut(a:BigDecimal,b:BigDecimal):BigDecimal{
        need(b.signum()>0,"分母不能是零，请检查基期量、总体量或降幅")
        return a.divide(b,precision)
    }
    val a=x.readableDecimal();val b=y.readableDecimal()
    fun share(x:BigDecimal,y:BigDecimal):BigDecimal{
        need(x<=y,"作为整体的一部分，部分量不能超过总体量")
        return cut(x,y)
    }
    return when(this){
        QuickFormula.CHANGE->{
            val growth=y-x
            val rate=cut(growth,x)
            Calculation("增长率  "+rate.pct(),listOf("增长量  "+growth.shown(),"现期是基期的 "+cut(y,x).shown()+" 倍"),
                "（$b − $a）÷ $a = "+rate.pct())
        }
        QuickFormula.BASE->{
            val base=cut(x,one+y)
            need(x.signum()>0,"现期量为零时，无法据此确定正的基期量")
            Calculation("基期量  "+base.shown(),listOf("增长量  "+(x-base).shown()),"$a ÷ "+(one+y).shown(8)+" ≈ "+base.shown())
        }
        QuickFormula.SHARE->{
            val v=share(x,y)
            Calculation("比重  "+v.pct(),listOf("其他部分占  "+(one-v).pct()),"$a ÷ $b = "+v.pct())
        }
        QuickFormula.DELTA->{
            val now=share(x,y)
            need(x.signum()>0&&one+nums[3]>BigDecimal.ZERO,"两期比重需要可还原的正基期量")
            val prev=cut(x*(one+nums[3]),y*(one+nums[2]))
            need(prev<=one,"按所填增速倒推后，基期部分量超过了总体量")
            val diff=now-prev
            val caption=if(diff.signum()==0)"比重持平"else (if(diff.signum()>0)"上升 "else "下降 ")+diff.abs().movePointRight(2).shown()+" 个百分点"
            Calculation(caption,listOf("基期比重  "+prev.pct(),"现期比重  "+now.pct()),
                "${now.pct()} × ${(one+nums[3]).shown(8)} ÷ ${(one+nums[2]).shown(8)} ≈ "+prev.pct())
        }
        QuickFormula.ANNUAL->{
            val n=runCatching{nums[2].intValueExact()}.getOrNull()?:throw UserIssue("间隔年数要填整数")
            need(n in 1..200,"间隔年数请填 1 至 200 的整数")
            val v=cut(y,x)
            val rate=v.toDouble().pow(1.0/n)-1.0
            Calculation("年均增长率  ≈ "+BigDecimal.valueOf(rate).pct(),
                listOf("年均增长量  "+cut(y-x,BigDecimal.valueOf(n.toLong())).shown()),
                "$b ÷ $a ≈ ${v.shown()}，再开 $n 次方并减 1。")
        }
        QuickFormula.AVERAGE->Calculation("平均数增长率  "+cut(x-y,one+y).pct(),emptyList(),
            "（${x.pct()} − ${y.pct()}）÷ ${(one+y).shown(8)}")
        QuickFormula.COMPOUND->Calculation("合计增长率  "+((one+x)*(one+y)-one).pct(),emptyList(),
            "${(one+x).shown(8)} × ${(one+y).shown(8)} − 1")
    }
}

internal data class WorkLadder(val goal:Goal,val items:List<Task>,val shifts:Int,val beforeToday:Int,val unavailable:Int){
    fun add(b:Book):Book{
        need(unavailable==0&&items.all{it.minute in 0..1439},"有步骤当天没有足够的时间，未添加")
        need(beforeToday==0,"有步骤需要安排在过去，请修改截止日或缩短间隔")
        need(b.goals.none{it.id==goal.id||it.title==goal.title&&it.target==goal.target},"相同名称和日期的目标已存在，未重复添加")
        need(items.none{it.minute>=0&&b.others(it).clashes(it).isNotEmpty()},"时间表刚有变化，请再次预览后保存")
        need(items.none{t->b.dayTasks(t.day.asDay(),true).any{it.title==t.title&&it.minute==t.minute}},"已有同日同名同时刻的安排，请修改步骤")
        return b.copy(tasks=b.tasks+items,goals=b.goals+goal)
    }
    fun undo(b:Book):Book{
        val current=b.tasks.filter{it.project==goal.id}
        need(b.goals.byId(goal.id)==goal&&current==items&&b.diary.none{it.project==goal.id},"项目已有新的内容，请在计划页手动调整")
        return b.copy(tasks=b.tasks.filterNot{it.project==goal.id},goals=b.goals.dropId(goal.id))
    }
}
internal fun Book.ladder(name:String,deadline:LocalDate,lines:String,gap:Int,weekdays:Boolean,at:Int,duration:Int,remind:Boolean,
                          today:LocalDateTime=LocalDateTime.now()):WorkLadder{
    val parts=lines.lineSequence().map{it.trim()}.filter{it!=""}.toList()
    need(name.trim().length in 1..100,"请给计划起一个简短的名字")
    need(parts.size in 1..24&&parts.all{it.length<=150},"每行一步，最多 24 步，每步不超过 150 字")
    need(deadline>=today.toLocalDate()&&deadline.year<=2200,"请选择今天或之后的截止日期")
    need(gap in 1..90&&duration in 5..480&&at in 0..1439&&at+duration<=1440,"请核对时间和时长，每一步需在当天完成")
    val g=Goal(title=name.trim(),target=deadline.toString(),detail="从截止日倒排，每隔 $gap 天安排一步。"+if(weekdays)"只计算周一至周五。"else "",countdown=2)
    fun LocalDate.fit():LocalDate{
        var date=this
        if(weekdays)while(date.dayOfWeek.value>5)date=date.minusDays(1)
        return date
    }
    var next=deadline.fit()
    var shifts=0;var past=0;var unavailable=0
    val plan=parts.asReversed().map{title->
        val date=next
        repeat(gap){next=next.minusDays(1).fit()}
        val before=date<today.toLocalDate()
        if(before)past++
        val begin=if(date!=today.toLocalDate())at else maxOf(at,today.toLocalTime().toSecondOfDay()/60+1)
        val tasks=dayTasks(date)
        val clock=tasks.firstFree(begin,duration,end=1440)
        if(clock!=null&&clock!=at)shifts++
        if(clock==null)unavailable++
        Task(title=title,day=date.toString(),minute=clock?:-1,duration=duration,project=g.id,alert=if(remind&&clock!=null&& !before)0 else -1,
            due=date.toString(),dueMin=clock?.let{(it+duration).coerceAtMost(1439)}?:1439)
    }.asReversed()
    return WorkLadder(g,plan,shifts,past,unavailable)
}


internal val commonZones=linkedMapOf(
    "北京" to "Asia/Shanghai", "东京" to "Asia/Tokyo", "新加坡" to "Asia/Singapore","香港" to "Asia/Hong_Kong",
    "首尔" to "Asia/Seoul","曼谷" to "Asia/Bangkok","新德里" to "Asia/Kolkata","迪拜" to "Asia/Dubai",
    "伦敦" to "Europe/London","巴黎" to "Europe/Paris","柏林" to "Europe/Berlin","莫斯科" to "Europe/Moscow",
    "纽约" to "America/New_York","芝加哥" to "America/Chicago","洛杉矶" to "America/Los_Angeles",
    "多伦多" to "America/Toronto","温哥华" to "America/Vancouver","圣保罗" to "America/Sao_Paulo",
    "悉尼" to "Australia/Sydney","奥克兰" to "Pacific/Auckland","UTC" to "UTC"
)
internal val meetingLabel=DateTimeFormatter.ofPattern("M 月 d 日 E HH:mm",Locale.CHINA)
internal data class ZonedMeeting(val start:ZonedDateTime,val finish:ZonedDateTime,val repeated:Boolean){
    fun inZone(zone:ZoneId):String{
        val a=start.withZoneSameInstant(zone)
        val b=finish.withZoneSameInstant(zone)
        val end=if(a.toLocalDate()==b.toLocalDate())b.toLocalTime().toString()else b.format(meetingLabel)
        fun offset(s:ZonedDateTime)=s.offset.id.replace("Z","+00:00")
        return a.format(meetingLabel)+"–"+end+"  UTC"+offset(a)+if(a.offset==b.offset)""else " → UTC"+offset(b)
    }
    fun calendarTask(name:String,details:String,zone:ZoneId):Task{
        val a=start.withZoneSameInstant(zone)
        val b=finish.withZoneSameInstant(zone)
        val length=Duration.between(start.toInstant(),finish.toInstant()).toMinutes().toInt()
        val time=a.hour*60+a.minute
        need(zone.rules.getValidOffsets(a.toLocalDateTime()).first()==a.offset&&a.offset==b.offset,
            "本机时区在此时段切换，请按实际时间在系统日历确认")
        need(time+length<=1440,"跨过本机午夜，请分两天安排或使用系统日历")
        return Task(title=name.trim().ifBlank{"跨时区会议"},day=a.toLocalDate().toString(),minute=time,duration=length,notes=details)
    }
}
internal fun ZonedDateTime.isLateOccurrence():Boolean{
    val options=zone.rules.getValidOffsets(toLocalDateTime())
    return options.size>1&&offset==options.last()
}
internal fun meetingAt(date:LocalDate,minute:Int,duration:Int,zone:ZoneId,later:Boolean):ZonedMeeting{
    need(minute in 0..1439&&duration in 1..720,"请核对会议时间与时长")
    val whenAt=date.atStartOfDay().plusMinutes(minute.toLong())
    val offsets=zone.rules.getValidOffsets(whenAt)
    need(offsets.isNotEmpty(),"这个时刻因切换夏令时而跳过了，请选其他时间")
    val t=ZonedDateTime.ofLocal(whenAt,zone,if(later)offsets.last()else offsets.first())
    return ZonedMeeting(t,t.plusMinutes(duration.toLong()),offsets.size>1)
}

internal data class TextStats(val count:Int,val han:Int,val english:Int,val paragraphs:Int,val unique:Int)
internal fun String.textCount()=TextStats(written(),codePoints().filter{n->Character.UnicodeScript.of(n)==Character.UnicodeScript.HAN}.count().toInt(),
    Regex("[a-zA-Z]+(?:['’-][a-zA-Z]+)*").findAll(this).count(),
    lineSequence().count{it.isNotBlank()},lineSequence().map{it.trim()}.filter{it!=""}.distinct().count())
internal enum class DeskEdit(val title:String){
    CLEAN("收拾空格"), UNIQUE("逐行去重"), JOIN("合并断行"), LIST("待办清单"), COVER("遮盖号码"), ORIGINAL("仅统计")
}
private val mailLine=Regex("""(?i)(?<![A-Z0-9._%+\-])[A-Z0-9][A-Z0-9._%+\-]{0,74}@[A-Z0-9.\-]{1,165}\.[A-Z]{2,24}(?![A-Z0-9_])""")
private val residentLine=Regex("""(?<![0-9])[1-9][0-9]{16}[0-9Xx](?![0-9])""")
private val mobileLine=Regex("""(?<!\d)(?:\+?86[ -]?)?1[3-9][0-9][ -]?\d{4}[ -]?\d{4}(?!\d)""")
internal fun DeskEdit.edited(text:String):String=when(this){
    DeskEdit.CLEAN->text.cleanParagraphs()
    DeskEdit.UNIQUE->text.lineSequence().map{it.trim()}.filter{it!=""}.distinct().joinToString("\n")
    DeskEdit.JOIN->text.cleanParagraphs().split("\n\n").joinToString("\n\n"){paragraph->
        buildString{
            paragraph.lineSequence().filter{it.isNotBlank()}.forEach{line->
                val prior=lastOrNull()
                if(prior!=null&&prior.code<128&&line.first().code<128&&prior!='-')append(" ")
                append(line)
            }
        }
    }
    DeskEdit.LIST->text.linesToPlan()
    DeskEdit.COVER->text.replace(mailLine,"[邮箱]").replace(residentLine,"[证件号]").replace(mobileLine,"[手机号]")
    DeskEdit.ORIGINAL->text
}

