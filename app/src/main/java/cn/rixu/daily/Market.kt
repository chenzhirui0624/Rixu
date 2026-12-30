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

import android.os.SystemClock
import kotlin.math.*
import kotlin.random.Random

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.graphics.Path as ArtPath

@Composable private fun Materials(g:Outing,goods:Map<String,Int>){
    val p=book.pet
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
        for((k,n) in goods){
            val enough=p.count(k)>=n
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(if(enough)pens.wash else pens.blush)
                .clickable{g.walkTo(sourceOf(k))}.padding(11.dp,9.dp),verticalAlignment=Alignment.CenterVertically){
                Txt(k+" "+p.count(k)+"/"+n,size=14,color=if(enough)pens.olive else pens.rust,bold=true)
                Space(4);Glyph(if(enough)R.drawable.ic_check else R.drawable.ic_arrow_up_right,14,if(enough)pens.olive else pens.rust)
            }
        }
    }
}
@Composable internal fun Orders(g:Outing){
    val p=book.pet;val stage=p.town.home
    var tab by remember{mutableIntStateOf(0)}
    Choices(listOf("订单簿","经营摊位"),tab){tab=it}
    Gap()
    val bonus=p.gigBonus()
    if(tab==0){
        Hint("送出 ${p.stat("交货")} 单。缺什么就点材料去找。换单免费，不会消耗物品。")
        Gap()
        for(id in p.town.orders){
            val order=townOrder(id)
            val who=locals[order.person]
            val ok=order.goods.all{(k,n)->p.count(k)>=n}
            key(id){
                SheetNote{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Portrait(order.person,45);Space()
                        Column(Modifier.weight(1f)){
                            Txt(order.note,bold=true)
                            Hint(who.name+" · 好感 +3  ·  铜币 +${order.price+bonus}")
                        }
                    }
                    Gap(10);Materials(g,order.goods);Gap(12)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
                        Inline("换一单"){g.pet{it.skipGig(id)}}
                        Primary(if(ok)"交付材料"else"去找材料",Modifier.weight(1f),outline=!ok){
                            if(ok){g.pet{it.doGig(id)};g.say(who.name+"收到啦，铜币 +${order.price+bonus}，好感 +3");g.sensor++}
                            else order.goods.entries.firstOrNull{p.count(it.key)<it.value}?.let{g.walkTo(sourceOf(it.key))}
                        }
                    }
                }
                Gap(11)
            }
        }
    }else{
        SheetNote{
            Txt(listOf("街角小摊","遮阳摊位","招牌小店","花溪老字号")[stage],size=21,serif=true)
            Hint("累计交货 ${p.stat("交货")} 单  ·  每单额外 $bonus 枚铜币")
            Gap(9)
            if(stage<3){
                val req=stallNeeds[stage];val fee=stallCosts[stage];val supplies=stallMaterials[stage]
                Txt("下一阶段每单再加 2 枚铜币，店顶会多一面小旗。",size=15)
                Gap(9);Hint("需要完成 $req 单、支付 $fee 枚铜币和以下材料。")
                Gap(9);Materials(g,supplies)
                Gap(16)
                Primary("扩建摊位",enabled=p.stat("交货")>=req&&p.coins>=fee&&supplies.all{(k,n)->p.count(k)>=n}){
                    g.pet{it.enlarge(stage)};g.say("新招牌已经挂上了")
                }
            }else Txt("三个阶段都已完成，邮差阿棕同行时还能再加 3 枚铜币。",size=15)
        }
        Line("去广场看摊位",icon=R.drawable.ic_shopping_bag){g.walkTo("market")}
        Line("材料手册",icon=R.drawable.ic_book){g.show("library")}
    }
}
@Composable internal fun ToolBench(g:Outing){
    val p=book.pet
    Hint("满级为三级。点材料可以查看去哪里找，升级后永久生效。")
    Gap(12)
    townTools.forEachIndexed{i,tool->
        val n=p.skill(tool.name)
        SheetNote{
            Row(verticalAlignment=Alignment.CenterVertically){
                Glyph(listOf(R.drawable.ic_droplet,R.drawable.ic_fish_hook,R.drawable.ic_backpack,R.drawable.ic_target)[i],21)
                Space(8);Txt(tool.name,Modifier.weight(1f),18,bold=true)
                Txt("Lv.$n",size=16,color=pens.olive,bold=true)
            }
            if(n>0){Gap(6);Hint("当前"+tool.result[n-1])}
            if(n<3){
                val (k,needed)=tool.cost[n]
                val price=toolPrice[n]
                Gap(6);Txt("升级后"+tool.result[n],size=15)
                Gap(10);Materials(g,mapOf(k to needed))
                Gap(11);Primary("用 $price 枚铜币和材料升级",enabled=p.count(k)>=needed&&p.coins>=price){
                    g.pet{it.upgrade(tool.name,n)};g.say(tool.name+"升到 ${n+1} 级");g.sensor++
                }
            }else{Gap(6);Hint("已升到最高级",color=pens.olive)}
        }
        Gap(12)
    }
}
@Composable internal fun Supplies(g:Outing){
    val p=book.pet;val t=liveClock()
    Hint("点物品前往采集点。材料过一会儿会再长出来，收获和采集也会留下图鉴记录。")
    Label("野外收集")
    for((key,item) in collectables){
        val at=p.spot(key)?:continue
        val left=p.waitCollect(key,t)
        Line(item,shortPlaces[at.first]+" · "+if(left>0)"$left 秒后再来"else "可以采集",R.drawable.ic_leaf,"已有 "+p.count(item)){g.walkTo(key)}
    }
    Label("菜园收成")
    for(s in seeds)Line(s.name,if(p.has(s.name))"种过了"else"尚未收获",R.drawable.ic_plant,"已有 "+p.count(s.name)){g.walkTo("plot")}
    Line("手作配方",icon=R.drawable.ic_notebook){g.show("recipes")}
}
@Composable internal fun AllPlots(g:Outing){
    val p=book.pet;val t=liveClock()
    val dry=p.plots.count{it.phase(t)==1}
    val full=p.plots.count{it.phase(t)==4}
    val empty=p.plots.count{it.kind==""}
    val qty=p.yieldPerPlot()
    Hint("$full 块成熟  ·  $dry 块待浇水  ·  $empty 块空地")
    Gap(13)
    for(row in 0..2){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
            for(k in 0..1){
                val i=row*2+k;val c=p.plots[i];val stage=c.phase(t)
                Column(Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).background(if(stage==4)pens.blush else pens.wash).clickable{
                    g.walkTo("plot$i")
                }.padding(12.dp)){
                    Txt("${i+1}  "+c.kind.ifEmpty{"空地"},size=16,bold=true)
                    Hint(when(stage){0->"等你播种";1->"等待浇水";4->"可收 $qty 份";else->"还剩 ${c.left(t)} 秒"})
                    Gap(6)
                    LinearProgressIndicator(progress={if(stage<=1)0f else 1f-c.left(t).toFloat()/c.seed().time},modifier=Modifier.fillMaxWidth().height(4.dp))
                }
            }
        }
        Gap(8)
    }
    Gap(6)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        Primary("浇水 $dry 块",Modifier.weight(1f),enabled=dry>0){g.pet{it.waterAll(now())};g.say("浇好水了，离线也会生长",sound=Cue.SPLASH)}
        Primary("收菜 $full 块",Modifier.weight(1f),enabled=full>0){g.pet{it.pickAll(now())};g.say("收好果实和种子了","jump",Cue.LEAVES)}
    }
    if(empty>0){
        Label("把空地种满")
        for(seed in seeds){
            val n=p.count(seed.name+"种子")
            Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                Txt(seed.name+" ×$n",Modifier.weight(1f),16,bold=true)
                Inline(if(n>0)"播种 ${min(n,empty)} 块"else"去买种子"){
                    if(n>0)g.pet{it.sowAll(seed.name,now())}else g.show("shop")
                }
            }
        }
    }
    Line("去杂货铺",icon=R.drawable.ic_shopping_bag){g.show("shop")}
}


@Composable internal fun Homestead(g:Outing){
    val p=book.pet;val t=p.town
    LevelRow(g)
    Gap(12)
    SheetNote{
        Txt("家里的事",size=19,serif=true);Gap(5)
        Line("花溪小院","展示台摆了 ${t.decor.count{it!=""}} 件纪念品",R.drawable.ic_sun){g.changeArea(0)}
        Line("窗边木屋","布置了 ${p.active.size} 件家具",R.drawable.ic_building_cottage){g.changeArea(1)}
        Line("菜园总览","${p.plots.count{it.phase(now())==4}} 块可以收获",R.drawable.ic_plant){g.show("batch")}
        Line("小院展示台",icon=R.drawable.ic_sofa){g.show("decor")}
        Line("布置木屋",icon=R.drawable.ic_sofa){g.show("furnish")}
        Line("猫咪衣柜","已收集 ${p.unlocked.count{it in outfits}} / ${outfits.size} 件",R.drawable.ic_cat){g.show("dress")}
    }
    Label("邻里与收藏")
    Line("花溪邻里","同行 · "+if(t.buddy<0)"一个人散步"else locals[t.buddy].name,R.drawable.ic_heart){g.show("friends")}
    Line("小镇信箱","${locals.indices.count{p.affinity(it)>=16&&"friend$it" !in t.letters}} 封新信",R.drawable.ic_message_circle){g.show("letters")}
    Line("花溪相册","合影 ${t.photos.size} 张  ·  同行手记 ${t.walks.size}/18",R.drawable.ic_photo){g.show("photos")}
    Line("旅行图鉴","风景章、鱼、蝴蝶和材料",R.drawable.ic_book){g.show("atlas")}
    Line("勋章与称号",icon=R.drawable.ic_star){g.show("badges")}
    Label("手艺与经营")
    Line("集市订单",icon=R.drawable.ic_shopping_bag){g.show("orders")}
    Line("工具升级",icon=R.drawable.ic_adjustments_horizontal){g.show("tools")}
    Line("烹饪与手作",icon=R.drawable.ic_chef_hat){g.show("recipes")}
}
private fun keepsakeSource(k:String):String=when(k){
    "星辰帽"->"在学院喝下星辉药水"
    else->{
        val letter=locals.firstOrNull{it.gift==k}
        val chapter=festival.indexOfFirst{it.prize==k}
        val badge=ribbonBook.firstOrNull{it.item==k}
        val friend=friendDecor.indexOf(k)
        when{
            letter!=null->letter.name+"的回信"
            chapter>=0->"风灯节第 ${chapter/5+1} 章"
            badge!=null->"勋章 · "+badge.name
            friend>=0->locals[friend].name+"的第三件心愿"
            else->"在花溪探索"
        }
    }
}
internal fun Outing.findKeepsake(k:String){
    val friend=friendDecor.indexOf(k)
    when{
        k=="星辰帽"->walkTo("cauldron")
        friend>=0->walkTo("local$friend")
        locals.any{it.gift==k}->show("letters")
        ribbonBook.any{it.item==k}->show("badges")
        else->show("quests")
    }
}
@Composable internal fun Closet(g:Outing){
    val p=book.pet
    Hint("可以各戴一件帽饰和颈饰。进入星灯学院时，没戴帽子的小猫会自动戴上学院帽。")
    for((j,group) in listOf(hats,scarves).withIndex()){
        Label(if(j==0)"帽子" else "领巾与配饰")
        for(k in group){
            val have=k in p.unlocked
            val equipped=(if(j==0)p.coat else p.town.neck)==k
            Line(k,if(have)if(equipped)"正在穿戴"else"已收藏"else keepsakeSource(k),
                if(equipped)R.drawable.ic_circle_check else R.drawable.ic_cat,when{equipped->"取下";have->"戴上";else->"去看看"}){
                if(!have)g.findKeepsake(k)
                else{
                    val next=if(equipped)""else k
                    g.pet{if(j==0)it.copy(coat=next)else it.copy(town=it.town.copy(neck=next))}
                    g.say(if(equipped)"收好啦"else"戴好啦，回到小镇看看吧","pose")
                }
            }
        }
    }
    Primary("回去看看"){g.dismiss();g.pad.push("pose")}
}
@Composable internal fun CourtyardDress(g:Outing){
    val p=book.pet
    var slot by remember{mutableIntStateOf(0)}
    Hint("小院南边有三座木台。选位置，再选想摆出的物品。已有的摆件可以移到另一座木台。")
    Gap(12)
    Choices(listOf("左侧","中间","右侧"),slot){slot=it}
    val current=p.town.decor[slot]
    Gap()
    Txt("正在展示  ·  "+current.ifBlank{"空位"},size=18,bold=true)
    if(current!="")Inline("收起摆件"){
        val i=slot;g.pet{it.placeDecor(i,"")}
    }
    Primary("回小院查看"){g.changeArea(0);g.pad.push("look",PI/4.2f,0f)}
    Label("纪念品","${decorItems.count{it in p.unlocked}} / ${decorItems.size}")
    for(k in decorItems.sortedByDescending{it in p.unlocked}){
        val index=p.town.decor.indexOf(k)
        val own=k in p.unlocked
        Line(k,if(!own)keepsakeSource(k)else if(index==-1)"已收藏"else "第 ${index+1} 座木台",if(index==slot)R.drawable.ic_circle_check else R.drawable.ic_sofa,
            if(index==slot)"已摆好"else if(own)"摆上"else"去看看",arrow=index!=slot){
            val i=slot
            if(own)g.pet{it.placeDecor(i,k)}else g.findKeepsake(k)
        }
    }
}
@Composable internal fun Album(g:Outing){
    val p=book.pet;val t=p.town
    var tab by remember{mutableIntStateOf(0)}
    Choices(listOf("风景章","蝴蝶","鱼册","材料"),tab){tab=it}
    Gap()
    when(tab){
        0->{
            Hint("收集 ${t.stamps.size} / 12 枚  ·  点地点走到小旗旁，盖一枚当地的章。")
            Gap(9)
            val art=remember{MapArt(null)}
            for(row in 0..3){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    for(k in 0..2){
                        val i=row*3+k;val have=i in t.stamps
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if(have)pens.blush else pens.wash)
                            .clickable{if(have)g.changeArea(i)else g.walkTo("stamp$i")}.padding(5.dp,12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Canvas(Modifier.size(61.dp).alpha(if(have)1f else .51f)){
                                val c=drawContext.canvas.nativeCanvas
                                c.save();c.scale(size.width/65,size.width/65);art.attach(c)
                                art.dot(32.5f,32.5f,31f,0xbc7844,1.7f)
                                art.dot(32.5f,32.5f,28.5f,0xc99568,.97f)
                                art.marker(i,32.5f,36.5f,.89f);c.restore()
                            }
                            Gap(5);Txt(shortPlaces[i],size=14,bold=true);Txt(if(have)"已盖章"else"去盖章",size=12,color=if(have)pens.rust else pens.olive)
                        }
                    }
                }
                Gap(8)
            }
        }
        1->{
            Hint("在花田记下 ${butterflies.count{p.has(it)}} / 12 种蝴蝶，观察后都会放回花丛。")
            Gap(10);Primary("去花间寻蝶"){g.walkTo("net")}
            val art=remember{Sketch()}
            for(i in butterflies.indices){
                val seen=p.has(butterflies[i])
                Row(Modifier.fillMaxWidth().padding(7.dp,6.dp),verticalAlignment=Alignment.CenterVertically){
                    Canvas(Modifier.size(48.dp).alpha(if(seen)1f else .25f)){
                        val c=drawContext.canvas.nativeCanvas
                        c.save();c.scale(size.width/48,size.width/48)
                        art.attach(c);art.butterfly(i,24f,24f,1f);c.restore()
                    }
                    Space(10);Txt(if(seen)butterflies[i]else "未知花纹 ${i+1}",Modifier.weight(1f),bold=seen)
                    if(seen)Glyph(R.drawable.ic_circle_check,21)
                }
                Rule()
            }
        }
        2->FishAlbum(g)
        else->Supplies(g)
    }
}
@Composable internal fun FishAlbum(g:Outing){
    val p=book.pet
    var pond by remember{mutableIntStateOf(when(p.scene){7->1;11->2;else->0})}
    Hint("已钓到 ${p.stat("钓鱼")} 条，收集 ${species.count{p.stat(it)>0}} / ${species.size} 种。")
    Gap(11)
    Choices(listOf("睡莲湖","橘帆海湾","初雪驿站"),pond){pond=it}
    Gap(9)
    for(i in pond*5 until pond*5+5){
        val k=species[i];val n=p.stat(k)
        Row(Modifier.fillMaxWidth().padding(vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
            val color=if(n>0)Color(fishHues[i] or -0x1000000)else pens.soft.copy(.4f)
            Canvas(Modifier.size(47.dp,36.dp)){
                val w=size.width;val h=size.height
                val tail=ArtPath().apply{moveTo(w*.33f,h*.5f);lineTo(w*.03f,h*.21f);lineTo(w*.07f,h*.48f);lineTo(0f,h*.81f);close()}
                drawPath(tail,color)
                drawOval(color,Offset(w*.21f,h*.227f),Size(w*.77f,h*.54f))
                if(n>0){
                    drawCircle(Color.White,w*.064f,Offset(w*.803f,h*.431f))
                    drawCircle(Color(0xff352a26),w*.036f,Offset(w*.817f,h*.436f))
                    for(j in 0 until i%5)drawCircle(Color.White.copy(.56f),w*.023f,Offset(w*(.373f+j*.079f),h*(.45f+.108f*(j%2))))
                }
            }
            Space(13)
            Column(Modifier.weight(1f)){
                Txt(if(n==0)"尚未遇见"else k,bold=true)
                Hint(if(n==0)if(i%5>=3)"可以试试虾饵"else"多抛几次竿"else"$n 条 · 最长 ${p.stat("最长"+k)} 厘米")
            }
            if(n>0)Inline(if(p.town.favoriteFish==k)"已喜欢" else "喜欢"){
                g.pet{it.copy(town=it.town.copy(favoriteFish=if(it.town.favoriteFish==k)""else k))}
            }
        }
        Rule()
    }
    Gap(12);Primary("去这里钓鱼"){g.walkTo(listOf("fish","seaFish","iceFish")[pond])}
}

