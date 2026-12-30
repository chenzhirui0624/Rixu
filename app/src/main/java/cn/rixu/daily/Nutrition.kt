package cn.rixu.daily

import java.util.Locale
import java.time.LocalTime
import java.io.InputStream
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

val mealtime=listOf("早餐","午餐","晚餐","加餐")
fun nowMeal()=when(LocalTime.now().hour){in 5..10->0;in 11..14->1;in 17..20->2;else->3}
fun clockMinute()=LocalTime.now().toSecondOfDay()/60
val servingLabels=listOf("每 100 克","每 100 毫升","每份")
val servingUnits=listOf("克","毫升","份")
fun Double.shortN():String=String.format(Locale.ROOT,"%.2f",this).trimEnd('0').trimEnd('.')
fun Double.inKcal()=if(this>0.0&&this<0.5)"<1" else roundToLong().toString()
fun kcal(energy:Double,amount:Double,basis:Int,fromKj:Boolean)=energy*amount/(if(basis==2)1.0 else 100.0)/(if(fromKj)4.184 else 1.0)
@Serializable data class Portion(
    val title:String="",val amount:Double=100.0,val energy:Double=0.0,val basis:Int=0,val kj:Boolean=false,
    val source:String="自填",val serving:Double=0.0,val unit:String="份"
){
    fun kcal()=kcal(energy,amount,basis,kj)
    fun label()=amount.shortN()+" "+servingUnits[basis]
    fun info()=servingLabels[basis]+" "+energy.shortN()+(if(kj)" 千焦" else " 千卡")
    fun valid()=title.isNotBlank()&&title.length<=350&&basis in 0..2&&amount in 0.01..50000.0&&
        energy in 0.0..100000.0&&kcal()<=100000.0&&source.length<=600&&unit.length<30&&serving in 0.0..50000.0
}
@Serializable data class Meal(override val id:String=uid(),val day:String=dayNow(),val period:Int=nowMeal(),val minute:Int=clockMinute(),
    val items:List<Portion> = emptyList(),val note:String="",val photo:MediaRef?=null,val modified:Long=now()):HasId {
    fun kcal()=items.sumOf{it.kcal()}
    fun names()=items.joinToString("、"){it.title}.ifBlank{note.ifBlank{"照片记录"}}
    fun value()=if(items.isEmpty())"未估算" else kcal().inKcal()+" 千卡"
    fun filled()=items.isNotEmpty()||photo!=null||note.isNotBlank()
}
@Serializable data class Recipe(override val id:String=uid(),val title:String,val items:List<Portion>):HasId
@Serializable data class Weigh(override val id:String=dayNow(),val kg:Double,val note:String=""):HasId
data class Dish(val food:Portion,val group:String,val tags:String,val english:String)
class Pantry(input:InputStream){
    private val all=input.bufferedReader().useLines{lines->lines.map{row->
        val a=row.split('\t',limit=8)
        Dish(Portion(a[2].ifBlank{a[7].take(300)},a[4].toDouble(),a[1].toDouble(),source="USDA · FDC "+a[0],
            serving=a[4].toDouble(),unit=a[5]),a[3],a[6],a[7])
    }.toList()}
    val local=all.takeWhile{it.group.isNotEmpty()}
    val categories=listOf("常用")+local.map{it.group}.distinct()
    val size=all.size
    fun find(query:String,category:Int):List<Dish>{
        val parts=query.lowercase().trim().split(Regex("\\s+")).filter{it.isNotEmpty()}
        if(parts.isEmpty())return if(category==0)local else local.filter{it.group==categories[category]}
        val range=if(query.any{it.isLetter()&&it.code<128||it.isDigit()})all else local
        return range.asSequence().filter{d->parts.all{p-> d.food.title.contains(p,true)||d.tags.contains(p)||
            d.english.contains(p,true)||d.food.source.contains(p,true)}}.take(100).toList()
    }
}
data class Intake(val known:Double,val recorded:Int,val unknown:Int){
    fun caption()=if(recorded==0)"还没记录"else if(unknown==recorded)"未估算" else "约 "+known.inKcal()+" 千卡"+if(unknown>0)" · 另 $unknown 餐未估" else ""
}
fun List<Meal>.intake()=Intake(sumOf{it.kcal()},size,count{it.items.isEmpty()})
fun Book.onPlate(day:String)=meals.filter{it.day==day}.sortedBy{it.minute}
fun Book.favorites()=(recipes.flatMap{it.items}+meals.sortedByDescending{it.modified}.take(48).flatMap{it.items}).distinctBy{it.title}.take(32)


fun splitPlate(items:List<Portion>,whole:Double,mine:Double):List<Portion>? {
    if(whole !in 0.01..100000.0||mine !in 0.01..whole)return null
    return items.map{it.copy(amount=kotlin.math.round(100.0*it.amount*mine/whole)/100.0)}.takeIf{it.all{p->p.valid()}}
}
