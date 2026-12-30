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

internal fun panelTitle(mode:String):String=when(mode){
    "quests"->"风灯节手记";"friends"->"花溪邻里";"orders"->"集市订单"
    "tools"->"石榴的工具台";"dress"->"猫咪衣柜";"atlas"->"旅行图鉴"
    "photos"->"花溪相册";"print"->"散步留影";"letters"->"小镇信箱";"beacon"->"灯塔日志";"wishing"->"许愿喷泉"
    "homestead"->"我的家园";"badges"->"收藏与勋章";"decor"->"小院展示台"
    "batch"->"菜园总览";"library"->"材料手册";"heart"->"邻里心愿"
    else->when{
        mode.startsWith("local")->locals.getOrNull(mode.last().digitToIntOrNull()?:-1)?.name?:"新邻居"
        mode.startsWith("journey")->"同行手记"
        mode.startsWith("wish")->"委托详情"
        mode in gameSpots.values->gameSpots.entries.first{it.value==mode}.key
        else->"花溪小镇"
    }
}
internal fun Outing.inspect(m:Mission){
    focusMission=m.id;show("wish")
}
internal fun Outing.submit(m:Mission){
    val line=m.line
    val p=pad.pet
    if(!line.done(p)||p.mission(m.id,date)==null)return
    val whenClaimed=date
    pet{it.claim(m.id,whenClaimed)}
    sensor++
    if(menu=="wish")previous()
    say((if(line.tag!="")line.tag else line.title+"完成了")+"  ·  "+line.payment(),"jump")
}
@Composable internal fun QuestStrip(g:Outing,p:Pet,m:Mission?,mod:Modifier){
    val can=m?.line?.done(p)==true
    val goal=m?.line?.next(p)
    val mini=LocalConfiguration.current.screenHeightDp<484
    Row(mod.padding(end=13.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
        HudSurface(shape=RoundedCornerShape(17.dp),click={g.show("quests")}){
            Column(Modifier.padding(horizontal=11.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Glyph(R.drawable.ic_flag,18,if(can)pens.rust else pens.olive)
                if(!mini)Txt("任务",size=12,bold=true)
            }
        }
        if(!mini&&m!=null&&book.config.showQuest){
            HudSurface(Modifier.widthIn(max=221.dp),shape=RoundedCornerShape(16.dp),click={if(can)g.inspect(m)else if(goal!=null)g.walkTo(goal.spot)}){
                Row(Modifier.padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f,false)){
                        Txt(m.line.title,size=14,bold=true,lines=1)
                        Txt(if(can)"可交付 · 查看奖励" else if(goal==null)"" else goal.label+if(goal.goal>1)" "+goal.countText(p)else"",
                            size=12,color=if(can)pens.rust else pens.olive,lines=1)
                    }
                    Space(6);Glyph(if(can)R.drawable.ic_circle_check else R.drawable.ic_arrow_up_right,17,if(can)pens.rust else pens.olive)
                }
            }
        }
    }
}
@Composable internal fun Portrait(id:Int,dp:Int=57,smile:Boolean=false){
    val art=remember{Sketch()}
    val a=locals[id]
    Canvas(Modifier.size(dp.dp).clip(CircleShape).background(Color(mixColor(a.tint,0xffefcf,.81f) or -0x1000000)).semantics{contentDescription=a.animal+a.name}){
        val c=drawContext.canvas.nativeCanvas
        c.save();c.scale(size.width/72,size.height/72)
        art.attach(c);art.portrait(id,36f,37.4f,1.169f,smile);c.restore()
    }
}
@Composable internal fun LevelRow(g:Outing){
    val p=book.pet;val t=p.town;val level=t.level()
    val done=t.xp-levelCost(level)
    val range=levelCost(level+1)-levelCost(level)
    Row(Modifier.fillMaxWidth().clickable{g.show("badges")}.padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Txt("Lv.$level  "+t.title.ifBlank{t.rank()},size=18,bold=true)
            Gap(6)
            LinearProgressIndicator(progress={if(level>=50)1f else done.toFloat()/range},modifier=Modifier.fillMaxWidth().height(5.dp),color=pens.olive,trackColor=pens.rule)
            Gap(4)
            Hint((if(level>=50)"满级"else "下一级还要 ${range-done} 点")+"  ·  勋章 ${t.badges.size} / ${ribbonBook.size}")
        }
        Space(14);Glyph(R.drawable.ic_chevron_right,18)
    }
}
@Composable internal fun WishCard(g:Outing,m:Mission,full:Boolean=true){
    val p=book.pet;val line=m.line
    val can=line.done(p)
    val delivery=line.goods()
    val tracked=p.following(g.date)?.id==m.id
    SheetNote{
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            if(line.owner>=0){Portrait(line.owner,41,can);Space(10)}
            Column(Modifier.weight(1f)){
                Txt(m.header,size=13,color=pens.olive,bold=true)
                Txt(line.title,size=19,serif=true)
            }
            if(tracked)Glyph(R.drawable.ic_flag,19,pens.rust)
        }
        if(full){Gap(9);Txt(line.body,size=15)}
        Gap(8)
        for(goal in line.needs){
            val ready=goal.ok(p)
            Row(Modifier.fillMaxWidth().clickable(enabled=!ready){g.walkTo(goal.spot)}.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
                Glyph(if(ready)R.drawable.ic_circle_check else R.drawable.ic_target,18,if(ready)pens.olive else pens.soft);Space(7)
                Txt(goal.label,Modifier.weight(1f),14)
                Space(4);Txt(goal.countText(p),size=13,color=if(ready)pens.olive else pens.rust,bold=true)
                if(!ready){Space(5);Glyph(R.drawable.ic_arrow_up_right,16,pens.rust)}
            }
        }
        Gap(8);Hint(line.payment(),color=pens.rust)
        if(line.tag!=""){Gap(3);Hint("完成后，"+line.tag)}
        if(can&&delivery.isNotEmpty()){Gap(6);Hint("交付会取走"+delivery.entries.joinToString("、"){it.key+" ×"+it.value})}
        Gap(12)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically){
            if(!can){
                Inline(if(tracked)"跟随中"else"跟随任务",enabled=!tracked){
                    g.pet{it.copy(town=it.town.copy(track=m.id))};g.say("已放在散步界面，点任务可带路")
                }
            }
            val next=line.next(p)
            Primary(if(can)if(delivery.isEmpty())"领取奖励" else "交付并领奖" else "去完成",Modifier.weight(1f)){
                if(can)g.submit(m)else if(next!=null){
                    if(!tracked)g.pet{it.copy(town=it.town.copy(track=m.id))}
                    g.walkTo(next.spot)
                }
            }
        }
    }
}
@Composable private fun TasksPanel(g:Outing){
    val b=book;val p=b.pet;val t=p.town;val d=g.date
    var tab by remember{mutableIntStateOf(0)}
    Choices(listOf("风灯节","邻里","今日","勋章"),tab){tab=it}
    Gap(13)
    when(tab){
        0->{
            val now=p.mainLine()
            if(now!=null)WishCard(g,now)else{
                SheetNote{
                    Txt("灯亮了，信也送到了",size=21,serif=true)
                    Gap(7);Txt("这六章走过的路都留在花溪。广场的风灯以后也会为你亮着，去喷泉边换个愿望吧。",size=15)
                    Gap(9);Primary("回到喷泉"){g.walkTo("wishing")}
                }
            }
            Gap(12);LevelRow(g)
            Label("故事回顾","${t.story} / ${festival.size}")
            var chapter by remember{mutableIntStateOf(-1)}
            chapterTitles.forEachIndexed{i,name->
                val n=(t.story-i*5).coerceIn(0,5)
                Line("${i+1}  ·  "+name,if(n==5)festival[i*5+4].tag else if(t.story/5==i)"正在进行"else"尚未开启",value="$n / 5",arrow=n>0){
                    if(n>0)chapter=if(i==chapter)-1 else i
                }
                if(chapter==i)for(k in 0 until n){
                    val w=festival[5*i+k]
                    SheetNote{Txt(w.title,bold=true);Gap(4);Hint(w.body)}
                    Gap(6)
                }
                Rule()
            }
        }
        1->{
            Hint("每位邻居都有三件心愿。帮忙后好感会增加，最后一件会收到专属摆件。")
            Gap(8)
            for(i in locals.indices)FriendLine(g,i,true)
            Gap(12);Primary("逛逛集市订单"){g.show("orders")}
        }
        2->{
            val today=remember(d){dailyList(d)}
            Hint("每日随机三件小事。没有连签要求，错过也不扣分。")
            Gap(10)
            for(m in today){
                if(m.id in t.collected)Line(m.line.title,icon=R.drawable.ic_circle_check,value="已领取",arrow=false)
                else WishCard(g,m,false)
                Gap(9)
            }
            val day=d.toString()
            Label("小猫带回的小礼物")
            val gift=p.giftDay>=day
            val ok=b.lifeDone(d)
            Hint("今天完成一件待办、英语学习、日记或专注，就能回来拿 4 枚铜币和一罐蜂蜜。")
            Inline(if(gift)"今天已领取" else if(ok)"收下礼物" else "随时可以回来拿",enabled=ok&&!gift){
                g.s.update{if(it.lifeDone(d))it.copy(pet=it.pet.lifeGift(day))else it}
                g.say("今天也辛苦啦，收好蜂蜜和铜币。")
            }
            Label("本周礼物","${min(t.weekScore,85)} / 85")
            Hint("周一更新。攒满 85 点成长可领 28 枚铜币、两块星石和月芽种子。")
            Inline(if(t.weekPaid)"本周已领取" else "领取周礼",enabled=t.weekScore>=85&&!t.weekPaid){g.pet{it.weekGift(t.week)}}
        }
        else->Badges(g)
    }
}
@Composable private fun Badges(g:Outing){
    val p=book.pet;val t=p.town
    var view by remember{mutableIntStateOf(0)}
    val waiting=ribbonBook.count{it.name !in t.badges&&it.goal.ok(p)}
    Hint("$waiting 枚勋章可领，领到的称号可以随时换。")
    Gap(9)
    Choices(listOf("还没拿到","已收藏 ${t.badges.size}"),view){view=it}
    val filtered=ribbonBook.filter{(it.name in t.badges)==(view==1)}.sortedByDescending{it.goal.ok(p)}
    if(filtered.isEmpty())Empty(if(view==1)"还没有勋章，先去探索几处风景吧。"else"所有勋章都已点亮。")
    for(item in filtered){
        val ready=item.goal.ok(p)
        val have=item.name in t.badges
        Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
            Glyph(R.drawable.ic_star,21,if(ready)pens.rust else pens.soft)
            Space(11)
            Column(Modifier.weight(1f)){
                Txt(item.name,bold=true);Hint(item.goal.label+" · "+item.goal.countText(p))
                if(!have)Hint("铜币 ${item.money}"+if(item.item=="")"" else " · "+item.item,color=pens.rust)
            }
            Inline(when{have->if(t.title==item.name)"已佩戴"else"佩戴";ready->"领取";else->"去看看"},enabled=t.title!=item.name||!have){
                when{
                    have->g.pet{it.copy(town=it.town.copy(title=item.name))}
                    ready->{g.pet{it.claimBadge(item.name)};g.say("获得称号「"+item.name+"」")}
                    else->g.walkTo(item.goal.spot)
                }
            }
        };Rule()
    }
    if(view==1&&t.title!="")Inline("使用等级称号"){g.pet{it.copy(town=it.town.copy(title=""))}}
}


@Composable internal fun FriendLine(g:Outing,i:Int,wishes:Boolean=false){
    val p=book.pet;val n=locals[i];val m=p.errand(i)
    Row(Modifier.fillMaxWidth().clickable{
        if(wishes&&m!=null)g.inspect(m)else g.walkTo("local$i")
    }.padding(vertical=11.dp),verticalAlignment=Alignment.CenterVertically){
        Portrait(i,48,p.affinity(i)>=22);Space(12)
        Column(Modifier.weight(1f)){
            Txt(n.name+"  ·  "+if(wishes)m?.line?.title?:"心愿已完成"else n.job,size=16,bold=true)
            Gap(3)
            Hint(if(wishes)"好感 ${p.affinity(i)}  ·  已完成 ${p.town.side[i]} / 3" else shortPlaces[i+6]+"  ·  "+p.bondName(i)+" ${p.affinity(i)}")
        }
        if(wishes&&m?.line?.done(p)==true)Txt("可交付",size=13,color=pens.rust)
        else if(i==p.town.buddy)Txt("同行中",size=13,color=pens.olive)
        else if("friend$i" !in p.town.letters&&p.affinity(i)>=16)Glyph(R.drawable.ic_message_circle,19,pens.rust)
        Space(4);Glyph(R.drawable.ic_chevron_right,18)
    }
    Rule()
}
@Composable internal fun ColumnScope.Neighbor(g:Outing,i:Int,compact:Boolean){
    val p=book.pet;val npc=locals[i];val bond=p.affinity(i)
    val step=p.nextTalk(i)
    val m=p.errand(i)
    var tab by remember(i){mutableIntStateOf(0)}
    var reply by remember(i){mutableStateOf("")}
    var press by remember(i){mutableIntStateOf(-1)}
    val ready=step>=0&&bond>=bondSteps[step]
    val joined=i==p.town.buddy
    val gift="friend$i"
    var extra by remember(i){mutableIntStateOf(0)}
    val chatter=npc.chatter[Math.floorMod(g.date.toEpochDay().toInt()+i+extra,npc.chatter.size)]
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=14.dp),
        horizontalArrangement=Arrangement.spacedBy(7.dp)){
        listOf("聊聊天","送礼物","心愿","同行").forEachIndexed{j,label->
            Pick(label,j==tab){if(j!=tab){tab=j;reply=""}}
        }
    }
    // Keep tabs stationary. The old page may have scrolled to a reply several screens down.
    val scroller=key(i,tab,reply!="",extra){rememberScrollState()}
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroller).padding(horizontal=16.dp)){
    Gap(if(compact)8 else 12)
    when(tab){
        0->{
            val question=npc.talks.getOrNull(step)
            val message=when{
                reply!=""->reply
                ready&&question!=null->(if(step==0)npc.hello+"\n"else "")+question.question
                else->chatter
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp,20.dp,20.dp,20.dp))
                .background(if(pens.dim)pens.wash else Color(mixColor(npc.tint,0xfffbeb,.89f) or -0x1000000)).padding(15.dp)){
                Txt(message,size=if(compact)16 else 17)
            }
            Gap(12)
            if(reply!=""){
                Hint("你们又熟悉了一些  ·  好感 +4  ·  铜币 +2")
                Gap(13)
                Primary(if(ready&&step!=press)"接着聊"else"听听近况",outline=true){reply="";g.pad.respond(i,Reply.STORY)}
            }else if(ready&&question!=null){
                listOf(question.left,question.right).forEachIndexed{answer,line->
                    Primary(line,outline=true,enabled=press!=step){
                        if(press!=step){
                            press=step
                            reply=if(answer==0)question.answerA else question.answerB
                            g.pet{it.talk(i,step,answer)};g.sensor++;g.pad.push("nod",1.56f)
                            g.pad.respond(i,Reply.ANSWER)
                        }
                    }
                    Gap(7)
                }
                Hint("你的选择会留在你们的回忆里。")
            }else{
                Inline("再听一件小事"){extra++;g.pad.push("nod",.93f);g.pad.respond(i,Reply.STORY)}
                p.reminisce(i)?.let{Hint(it);Gap(10)}
                if(step>=0)Hint("好感到 ${bondSteps[step]} 会有新话题。每天第一次见面也能增加 2 点好感。")
                else Hint("聊过三个话题了。到信箱可以重温你们的每次选择。")
                Gap(10)
            }
            if(m!=null)Line(npc.name+"的心愿",m.line.title,R.drawable.ic_heart,if(m.line.done(p))"可交付"else"${p.town.side[i]+1} / 3"){tab=2}
            if(bond>=16&&gift !in p.town.letters)Line("有一封寄给你的信",icon=R.drawable.ic_message_circle,value="拆开"){g.show("letters")}
        }
        1->{
            val remaining=p.waitPresent(i,liveClock())
            Hint(if(remaining>0)"${npc.name}正在收好礼物，${remaining} 秒后可以再送。"else "最喜欢"+npc.gifts.first()+"，每次送出一份。")
            Gap()
            npc.gifts.forEachIndexed{j,k->
                val n=p.count(k)
                Row(Modifier.fillMaxWidth().padding(vertical=13.dp),verticalAlignment=Alignment.CenterVertically){
                    Glyph(if(j==0)R.drawable.ic_heart else R.drawable.ic_leaf,20,if(j==0)pens.rust else pens.olive);Space(10)
                    Column(Modifier.weight(1f)){Txt(k,bold=true);Hint("已有 $n  ·  好感 +"+if(j==0)"6"else"4")}
                    if(n==0)Inline("去找"){g.walkTo(sourceOf(k))}
                    else Inline("送一份",enabled=remaining==0&&bond<100){
                        g.pet{it.present(i,k)};g.pad.push("jump",1.14f)
                        g.pad.respond(i,if(j==0)Reply.FAVOURITE else Reply.THANKS)
                        g.say(npc.name+"说「"+if(j==0)"是我最喜欢的"+k+"！谢谢你记得。」" else "刚好用得上，谢谢你。」")
                    }
                }
                Rule()
            }
            if(bond>=100)Hint("你们已经是最亲密的朋友了。")
        }
        2->if(m==null){
            SheetNote{Txt("三件心愿都实现了",size=18,serif=true);Gap(6);Hint(npc.name+"送你的"+friendDecor[i]+"可以放在小院展示台上。")}
            Gap();Primary("去布置"){g.show("decor")}
        }else{
            WishCard(g,m)
            Gap(11);Hint("三件心愿全部完成，可以收到「"+friendDecor[i]+"」。")
        }
        else->{
            Txt("和"+npc.name+"散步",size=19,bold=true)
            Gap(7);Hint("同行时，"+npc.bonus+"。回到"+shortPlaces[6+i]+"，会在熟悉的地方等你。")
            Gap(13)
            val guest=p.town.buddy
            if(guest>=0&&guest!=i){Hint("现在身边是"+locals[guest].name+"，邀请后会更换同伴。");Gap(7)}
            Primary(when{joined->"今天先到这里";bond>=10->"邀请"+npc.name+"同行";else->"好感达到 10 可以邀请"},enabled=bond>=10||joined){
                g.pet{it.invite(if(joined)-1 else i)}
                g.say(if(joined)"下次见！"else"下一站，和"+npc.name+"一起去吧")
                if(!joined)g.show("photos")
            }
            Gap(10)
            if(joined){RouteChoice(g);Gap(9)}
            Line(walkNames[i],"同行手记  ·  ${p.town.pages(i)} / 3",R.drawable.ic_camera){g.show("journey$i")}
            Hint("好感到 16 后会收到回信和"+npc.gift+"。")
            if(bond>=16)Inline(if(gift in p.town.letters)"读一读回信"else"拆开回信"){g.show("letters")}
        }
    }
    Gap(18)
    }
}
@Composable internal fun Mailbox(g:Outing){
    val p=book.pet;val t=p.town
    var open by remember{mutableIntStateOf(locals.indices.firstOrNull{p.affinity(it)>=16&&"friend$it" !in t.letters}?:-1)}
    Hint("好感达到 16，邻居会寄来一封信和一件装扮。聊过的话题也会留在这里。")
    Gap(10)
    for((i,n) in locals.withIndex()){
        val ready=p.affinity(i)>=16
        val read="friend$i" in t.letters
        Line(n.name,n.gift+"  ·  已有 ${n.talks.indices.count{"$i/$it" in t.answers}} 段回忆",R.drawable.ic_message_circle,when{read->"已收下";ready->"待拆封";else->"${p.affinity(i)} / 16"}){open=if(open==i)-1 else i}
        if(i==open){
            SheetNote{
                if(ready){
                    Txt("给"+p.name+"的信",size=18,serif=true);Gap(8);Txt(n.note,size=16)
                    Gap(11)
                    if(!read)Primary("收下"+n.gift+"和 6 枚铜币"){g.pet{it.memento(i)};g.say("礼物已收进衣柜。")}
                    else Inline("去衣柜看看"){g.show("dress")}
                }
                for(j in n.talks.indices){
                    val pick=t.answers["$i/$j"]?:continue
                    val q=n.talks[j];Gap(9);Rule();Gap(9)
                    Hint(q.question)
                    Txt("我说「"+(if(pick==0)q.left else q.right)+"」",size=15,bold=true)
                    Hint(if(pick==0)q.answerA else q.answerB)
                }
                if(!ready)Inline("去找"+n.name){g.walkTo("local$i")}
            }
            Gap(8)
        };Rule()
    }
}


@Composable internal fun TownPlayList(g:Outing){
    val p=book.pet
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Inline("任务",Modifier.weight(1f),icon=R.drawable.ic_flag){g.show("quests")}
        Inline("邻里",Modifier.weight(1f),icon=R.drawable.ic_heart){g.show("friends")}
        Inline("图鉴",Modifier.weight(1f),icon=R.drawable.ic_book){g.show("atlas")}
    }
    Label("小镇游乐","可选慢游或挑战")
    for((i,entry) in gameSpots.entries.withIndex()){
        val (name,key)=entry
        val n=p.stat("完成"+name)
        Line(name,shortPlaces[i+6]+"  ·  "+arcadeCopy[i].first,areaIcons[i+6],value=if(n>0)"$n 次"else""){g.walkTo(key)}
        Rule()
    }
    Label("闲逛与收集")
    Line("花溪相册","和伙伴去旅行，留下合影和手记",R.drawable.ic_camera){g.show("photos")}
    Line("去海边赶海","找海玻璃、捡贝壳、看灯塔",R.drawable.ic_sun){g.changeArea(7)}
    Line("在栈桥海钓","橘帆海湾的五种鱼",R.drawable.ic_fish_hook){g.walkTo("seaFish")}
    Line("到雪地冰钓","初雪驿站的五种鱼",R.drawable.ic_fish_hook){g.walkTo("iceFish")}
    Line("风景章与蝴蝶","看看还没去过的地方",R.drawable.ic_bookmark){g.show("atlas")}
    Line("集市订单","用口袋里的材料换铜币和好感",R.drawable.ic_shopping_bag){g.show("orders")}
}
@Composable internal fun VillagePanel(g:Outing,mode:String){
    val p=book.pet
    when(mode){
        "photos"->PhotoAlbum(g)
        "print"->BoundPhoto(g)
        "quests"->TasksPanel(g)
        "badges"->Badges(g)
        "wish"->{
            val m=p.mission(g.focusMission,g.date)
            if(m==null){Hint("这件事已经办好了。");Gap();Primary("看看其他委托"){g.show("quests")}}
            else WishCard(g,m)
        }
        "friends"->{
            Hint("点居民就能去见面。聊新话题、送礼、完成心愿，都能增进感情。")
            Gap(5)
            if(p.town.buddy>=0){
                val i=p.town.buddy
                SheetNote{
                    Txt(locals[i].name+"在身边",size=18,serif=true)
                    Hint(locals[i].bonus)
                    Inline("聊聊近况"){g.pet{it.greet(i)};g.show("local$i")}
                }
            }
            for(i in locals.indices)FriendLine(g,i)
            Gap(9);Primary("打开信箱"){g.show("letters")}
        }
        "letters"->Mailbox(g)
        "orders"->Orders(g)
        "tools"->ToolBench(g)
        "atlas"->Album(g)
        "dress"->Closet(g)
        "decor"->CourtyardDress(g)
        "homestead"->Homestead(g)
        "batch"->AllPlots(g)
        "library"->Supplies(g)
        "wishing"->{
            val t=p.town
            if(t.story<29){
                Txt("喷泉边的铜牌",size=19,serif=true)
                Gap();Txt("六盏风灯亮起的那天，把你的愿望说给喷泉听。")
                Gap(12);Hint("风灯节已完成 ${t.story} / 30 件事。最后一件会带你回来。")
                Gap(14);Primary("查看风灯节手记"){g.show("quests")}
            }else{
                Hint("许下的心愿会改变广场夜灯的颜色，随时可以再来。")
                listOf("每天都有点小惊喜" to "暖金","想去更多地方" to "湖绿","想和朋友一起看灯" to "珊瑚红").forEachIndexed{i,option->
                    Line(option.first,option.second+"的灯",if(t.landmark==i+1)R.drawable.ic_circle_check else R.drawable.ic_moon){
                        g.pet{it.wishFor(i+1)};g.dismiss();g.say("今晚，广场亮起"+option.second+"的灯","jump")
                    }
                }
            }
        }
        "beacon"->{
            Txt(if(p.town.story>=10)"灯塔又亮了"else"旧灯塔还在等一枚透镜",size=20,serif=true)
            Gap(8);Hint(if(p.town.story>=10)"航标重新照亮海面，渔船不怕找不到回家的路了。"else "完成风灯节第二章后，可以修好这盏灯。")
            Gap(13)
            Line("和泡芙聊聊",icon=R.drawable.ic_message_circle){g.walkTo("local1")}
            Line("到栈桥海钓","海钓 ${p.stat("海钓")} 次",R.drawable.ic_fish_hook){g.walkTo("seaFish")}
            Line("去海上送信",icon=R.drawable.ic_compass){g.walkTo("sail")}
            Line("风灯节手记",icon=R.drawable.ic_flag){g.show("quests")}
        }
        in gameSpots.values->RoundCard(g,mode)
        else->if(mode.startsWith("journey"))WalkJournal(g,mode.last().digitToInt())
    }
}

