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


@Composable internal fun rememberShelf():StudyShelf?{
    val s=ui
    var error by remember{mutableStateOf(false)}
    val shelf by produceState<StudyShelf?>(null){
        try{value=withContext(Dispatchers.IO){s.r.shelf}}
        catch(c:CancellationException){throw c}
        catch(_:Exception){error=true}
    }
    if(error)Pad("学习资料"){Hint("题库目录没有读完，请退出本页后再试。")}
    else if(shelf==null)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
    return shelf
}
@Composable internal fun WithQuiz(id:String,onReady:@Composable (QuizItem)->Unit){
    val s=ui;val b=book
    key(id){
        var missing by remember{mutableStateOf(false)}
        val q by produceState<QuizItem?>(null,id,b.sheets){
            try{value=withContext(Dispatchers.IO){s.r.shelf.quiz(id,b)};missing=value==null}
            catch(e:CancellationException){throw e}
            catch(_:Exception){missing=true}
        }
        val item=q
        if(missing)Pad("原题无法读取"){Hint("这道题可能来自已移除的题库，重新导入相同题库后再查看。")}
        else if(item==null)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator()}
        else onReady(item)
    }
}
@Composable internal fun PinButton(id:String,kind:Int,title:String){
    val s=ui
    val on=book.pins.byId(id)!=null
    Tool(if(on)R.drawable.ic_star else R.drawable.ic_bookmark,if(on)"取消收藏"else "收藏此项",color=if(on)pens.rust else pens.olive){
        s.update{it.togglePin(StudyPin(id,title.officeCut(170),kind))}
    }
}
@Composable internal fun PinQuiz(q:QuizItem)=PinButton(q.id,EXERCISE,q.topic+" · "+q.prompt.replace('\n',' '))
internal class SessionSettings(private val s:Desk){
    private val prefs=s.r.local
    var length by mutableIntStateOf(prefs.getInt("practice-size",1).coerceIn(0,4))
    var timer by mutableIntStateOf(prefs.getInt("practice-seconds",1).coerceIn(0,3))
    var fresh by mutableStateOf(prefs.getBoolean("practice-only-new",false))
    val num get()=listOf(3,5,10,20,30)[length]
    val limit get()=listOf(60,90,120,0)[timer]
    fun persist(){prefs.edit().putInt("practice-size",length).putInt("practice-seconds",timer).putBoolean("practice-only-new",fresh).apply()}
    fun options()="$num 题 · "+if(limit>0)"每题 $limit 秒"else "不限时"
}
@Composable internal fun SessionOptions(set:SessionSettings,grouped:Boolean=false){
    var show by rememberSaveable{mutableStateOf(false)}
    Line("练习设置",set.options()+if(set.fresh)" · 只练新题"else " · 新题优先",R.drawable.ic_adjustments_horizontal,value=if(show)"收起"else "调整"){
        show=!show
    }
    if(show){
        Label("每组题数")
        Choices(listOf("3 题","5 题","10 题","20 题","30 题"),set.length){set.length=it;set.persist()}
        if(grouped){Gap(6);Hint("资料分析的专项按整份抽取，每份五题。")}
        Label("单题限时","离开页面暂停")
        Choices(listOf("60 秒","90 秒","120 秒","不限"),set.timer){set.timer=it;set.persist()}
        Flag("只练新题",set.fresh,"不足时按剩余题量出题"){set.fresh=it;set.persist()}
        Rule()
    }
}
@Composable private fun QuickPath(title:String,sub:String,icon:Int,mod:Modifier,go:()->Unit){
    Row(mod.clip(corner).background(pens.wash).clickable(role=Role.Button){go()}.heightIn(min=72.dp)
        .padding(horizontal=11.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Glyph(icon,22);Space(9)
        Column(Modifier.weight(1f)){Txt(title,bold=true,size=16);Gap(1);Hint(sub)}
    }
}
@Composable private fun ProgressRow(title:String,sub:String,count:Int,seen:Int,go:()->Unit){
    Column(Modifier.fillMaxWidth().clickable(role=Role.Button){go()}.padding(vertical=13.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Txt(title,Modifier.weight(1f),17,bold=true)
            Txt("${seen.digits()} / ${count.digits()}",size=14,color=pens.olive)
            Space(5);Glyph(R.drawable.ic_chevron_right,17,pens.olive)
        }
        if(sub!=""){Gap(3);Hint(sub)}
        Gap(9)
        Box(Modifier.fillMaxWidth().height(3.dp).background(pens.rule,corner)){
            if(seen>0)Box(Modifier.fillMaxHeight().fillMaxWidth((seen.toFloat()/count.coerceAtLeast(1)).coerceIn(.01f,1f)).background(pens.olive,corner))
        }
    }
}
@Composable fun ExamHome(){
    val s=ui;val b=book;val shelf=rememberShelf()?:return
    val now=b.drills.firstOrNull()
    val config=remember{SessionSettings(s)}
    val scope=rememberCoroutineScope()
    val seen=remember(b.attempts){b.attempts.asSequence().map{it.question}.distinct().groupingBy{shelf.section(it)}.eachCount()}
    val wrong=remember(b.errors,b.sheets){b.errors.filter{!it.mastered&&shelf.valid(it.question,b)}
        .sortedBy{it.due}.map{it.question}.distinct()}
    val pins=b.pins.count{it.kind==EXERCISE};val total=areas.sumOf{seen[it]?:0}
    val trial=b.trials.firstOrNull{!it.finished}
    Pad("行测练习",actions={
        Tool(R.drawable.ic_history,"错题本"){s.open("mistakes")}
        Tool(R.drawable.ic_chart_bar,"答题记录"){s.open("attempts")}
    }){
        Headline("分项与整卷","内置 ${shelf.qCount.digits()} 题")
        if(now!=null&&!now.done()){
            SheetNote{
                Txt(now.title,bold=true)
                Hint("第 ${now.step+1} 题，共 ${now.ids.size} 题")
                Gap(8);Primary("继续上次练习"){s.open("drill")}
            }
            Gap(12)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
            QuickPath("整卷模拟",if(trial!=null)"继续 · ${trial.entries} 题已答"else "30 至 135 题",R.drawable.ic_clock,Modifier.weight(1f)){s.open("mockHome")}
            QuickPath("错题重做","${wrong.size} 题待复习",R.drawable.ic_history,Modifier.weight(1f)){
                if(wrong.isEmpty())s.open("mistakes")else s.launchDrill("错题重做",wrong.take(config.num),config.limit)
            }
        }
        Gap(9)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
            QuickPath("我的收藏","$pins 道行测",R.drawable.ic_bookmark,Modifier.weight(1f)){s.open("pins")}
            QuickPath("自备题库","导入与管理",R.drawable.ic_file_import,Modifier.weight(1f)){s.open("sheets")}
        }
        Gap(6);SessionOptions(config)
        Gap(12)
        Primary("六类混合练习 · ${config.num} 题",icon=R.drawable.ic_player_play){
            scope.launch{
                val ids=withContext(Dispatchers.Default){QuestionPicker(shelf,b).mixed(config.num,config.fresh)}
                s.launchDrill("混合练习",ids,config.limit)
            }
        }
        if(now?.done()==true)Inline("上次练习小结",icon=R.drawable.ic_chart_line){s.open("drill")}
        Gap(8);Label("专项练习","已练 ${total.digits()} 题")
        for(section in areas){
            val packs=shelf.exercises.filter{it.area==section}
            val count=packs.sumOf{it.count}+shelf.base.sections[section].orEmpty().size
            val hint=packs.take(3).joinToString(" · "){it.label}
            ProgressRow(section,hint,count,seen[section]?:0){s.open("topics",text=section)}
        }
        Gap(13);Hint("按公开大纲设置类别。内置题含原创例题、不同条件的推理与计算变式、模拟统计资料。可在自备题库导入自己持有的试卷。")
        Line("资料分析计算","练习后核对公式和中间结果",R.drawable.ic_calculator){s.open("quickMath")}
        Line("大纲与资料夹",icon=R.drawable.ic_folder){s.open("resources")}
    }
}
@Composable internal fun TopicPage(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    val scope=rememberCoroutineScope()
    val section=d.text
    val set=remember{SessionSettings(s)}
    val own=bank.base.sections[section].orEmpty()
    val gs=bank.exercises.filter{it.area==section}
    val seen=remember(b.attempts){b.attempts.mapTo(hashSetOf()){it.question}}
    val grouped=section==areas[5]
    fun draw(g:Chapter?,offset:Int?=null){
        val target=if(grouped&&set.num<5)5 else set.num
        scope.launch{
            val ids=withContext(Dispatchers.Default){
                val picker=QuestionPicker(bank,b)
                if(g==null)picker.area(section,target,set.fresh)
                else picker.fromChapter(g,target,set.fresh,offset)
            }
            if(ids.isEmpty())s.notify("没有整组新题了，可以关闭「只练新题」")
            else s.launchDrill(g?.label?:section,ids,set.limit)
        }
    }
    val tally=remember(seen){seen.groupingBy{it.substringBefore('.')}.eachCount()}
    Pad(section,actions={Tool(R.drawable.ic_chart_bar,"答题记录"){s.open("attempts")}}){
        SessionOptions(set,grouped);Gap(13)
        Primary("本类混合抽题"){draw(null)}
        if(gs.isNotEmpty())Label("选择考点","${gs.size} 个专题")
        var detail by rememberSaveable{mutableStateOf("")}
        gs.forEach{g->
            val count=tally[g.key]?:0
            val label=when(g.style){
                "材料组"->"${g.count/5} 份模拟材料，每份 5 题"
                "图形"->"图形推理 · 支持放大"
                "变式","条件推演"->"${g.forms} 种题型 · "+g.style
                else->g.blurb.ifBlank{g.style}
            }
            ProgressRow(g.label,label,g.count,count){detail=if(detail==g.key)""else g.key}
            if(detail==g.key){
                var position by remember(g.key){mutableStateOf("")}
                SheetNote{
                    Primary(if(g.together==5)"随机抽取 ${maxOf(1,set.num/5)} 份材料"else "随机抽题"){draw(g)}
                    Gap(9)
                    val unit=g.together
                    Field(position,if(unit==5)"指定第几份材料（1 至 ${g.count/5}）"else "从第几题开始（1 至 ${g.count}）",numeric=true,limit=6){
                        position=it.filter{ch->ch.isDigit()}
                    }
                    val at=position.toIntOrNull()?:0
                    Inline("按顺序练习",icon=R.drawable.ic_arrow_up_right,enabled=at in 1..(g.count/unit)){draw(g,(at-1)*unit)}
                };Gap(8)
            }
        }
        if(own.isNotEmpty()){
            Label("入门题")
            Line("基础练习","${own.size} 道精选",R.drawable.ic_book,value="已练 ${own.count{it.id in seen}}"){
                val list=own.map{it.id}.filter{!set.fresh||it !in seen}.shuffled().sortedBy{it in seen}
                s.launchDrill(section+" · 基础练习",list.take(set.num),set.limit)
            }
        }
    }
}
@Composable internal fun Favorites(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    var kind by rememberSaveable{mutableIntStateOf(d.num.coerceIn(0,2))}
    val pins=b.pins.asReversed().filter{it.kind==kind}
    BaseList("学习收藏"){
        item{
            Choices(listOf("行测","申论","英语"),kind){kind=it};Gap()
            if(pins.isEmpty())Hint("还没有收藏。练习时点右上角的书签即可。")
            if(kind==EXERCISE&&pins.isNotEmpty())Primary("复练收藏 · 最多 20 题"){
                s.launchDrill("收藏复练",pins.map{it.id}.filter{bank.valid(it,b)}.take(20),0)
            }
        }
        items(pins,key={it.id}){pin->
            Line(pin.title,pin.time.stamp(),R.drawable.ic_star){
                if(!bank.valid(pin.id,b,kind))s.notify("原题库已移除")
                else s.open(listOf("pinnedQuiz","essay","clip")[kind],pin.id)
            }
        }
    }
}
