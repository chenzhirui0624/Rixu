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

internal val writingSkills=listOf("归纳概括","综合分析","提出对策","应用写作","证据辨析")
internal data class WritingTask(val id:String,val title:String,val type:String,val area:String,val note:String)
internal fun StudyShelf.assignments()=buildList{
    for(g in essays)repeat(g.count){i->
        add(WritingTask(g.id(i),g.label,when(g.unit){
            "notebook"->writingSkills[i]
            "compare"->"比较分析"
            else->"文章写作"
        },g.area,if(g.unit=="notebook"&&i==3)g.style else g.blurb))
    }
    base.topics.forEach{w->add(WritingTask(w.id,w.title,if(w.type=="应用文写作")"应用写作"else w.type,"基础短练","${w.mins} 分钟 · ${w.limit} 字以内"))}
}
private fun EssayDraft?.tag()=when{
    this==null->""
    submitted->"已交卷"
    first.isNotEmpty()->"修改中"
    body.isEmpty()&&(memo.isNotEmpty()||marked.isNotEmpty())->"已摘记"
    else->"草稿"
}
private fun WritingTask.keywords()=title+" "+area+" "+type+" "+note
@Composable internal fun WritingList(d:Dest){
    val s=ui;val b=book
    val shelf=rememberShelf()?:return
    val directory=remember(shelf){shelf.assignments()}
    val byId=remember(directory){directory.associateBy{it.id}}
    val typed=remember(directory){directory.groupBy{it.type}}
    val themes=remember(directory){directory.groupBy{it.area}}
    val completed=remember(b.essays){b.essays.associateBy{it.id}}
    val own=remember(b.sheets){b.sheets.filter{it.kind==WRITING}.sumOf{it.total}}
    var tab by rememberSaveable{mutableIntStateOf(0)}
    var status by rememberSaveable{mutableIntStateOf(0)}
    var expanded by rememberSaveable{mutableStateOf(false)}
    var term by rememberSaveable{mutableStateOf("")}
    var type by rememberSaveable{mutableStateOf("")}
    val root=d.id==""
    val name=when(d.id){"area","skill"->d.text;else->"申论练习"}
    val target=when(d.id){"area"->themes[d.text].orEmpty();"skill"->typed[d.text].orEmpty();else->directory}
    val filtered=if(term.isBlank())target else target.filter{it.keywords().contains(term.trim(),true)}
    val results=filtered.filter{a->(type==""||a.type==type)&&when(status){
        1->a.id !in completed
        2->completed[a.id]?.submitted==false
        3->completed[a.id]?.submitted==true
        else->true
    }}
    val sorted=remember(b.essays,b.sheets){b.essays.sortedByDescending{it.modified}}
    val newest=sorted.find{!it.submitted&&shelf.valid(it.id,b,WRITING)}
    val showTree=root&&term.isBlank()&&tab!=2
    val me=root&&term.isBlank()&&tab==2
    fun title(id:String)=byId[id]?.let{it.title+" · "+it.type}?:b.personal(id)?.let{it.title+" · 第 "+((id.substringAfter('.').toIntOrNull()?:0)+1)+" 题"}?:"已移除的材料"
    @Composable fun entry(e:EssayDraft){
        Line(title(e.id),e.body.ifBlank{e.memo.ifBlank{e.modified.stamp()}}.officeCut(46),value=e.tag()){
            if(shelf.valid(e.id,b,WRITING))s.open("essay",e.id)else s.open("oldEssay",e.id)
        }
    }
    BaseList(name,actions={
        Tool(R.drawable.ic_bookmark,"申论收藏"){s.open("pins",num=WRITING)}
        Tool(R.drawable.ic_file_import,"自备申论"){s.open("sheets",num=WRITING)}
    }){
        item{
            if(root){
                Headline("材料与写作","已交 ${directory.count{completed[it.id]?.submitted==true}} / ${directory.size}")
                Hint("${shelf.essays.count{it.unit=="notebook"}} 个专题案例 · ${shelf.essays.count{it.unit=="compare"}} 组对读 · ${shelf.essays.count{it.unit=="argument"}} 篇大作文。内置练习为原创模拟，情境和数字均为虚构。")
                if(newest!=null&&term==""&&tab!=2){
                    Gap(12)
                    SheetNote{
                        Txt("接着写",size=13,color=pens.olive)
                        Line(title(newest.id),"已写 ${newest.body.written()} 字 · "+newest.modified.stamp()){s.open("essay",newest.id)}
                    }
                }
            }else Headline("练习任务","已交 ${target.count{completed[it.id]?.submitted==true}} / ${target.size}")
            Gap(13)
            Field(term,"搜索标题、主题或关键词",limit=64){term=it}
            Gap(12)
            if(root&&term.isBlank())Choices(listOf("按主题","按题型","我的作答"),tab){tab=it;status=0;type="";expanded=false}
            if(!showTree&&!me){
                val text=listOf(type,listOf("","未练","写作中","已交卷")[status]).filter{it!=""}.joinToString(" · ")
                Line("筛选",text,R.drawable.ic_adjustments_horizontal,value="${results.size} 题 · "+if(expanded)"收起"else "展开",arrow=false){expanded=!expanded}
            }
            if(!showTree&&(me||expanded)){
                if(!me&&d.id!="skill"){
                    val filters=listOf("")+target.map{it.type}.distinct()
                    Label("题型")
                    Choices(filters.map{it.ifBlank{"全部"}},filters.indexOf(type)){type=filters[it]}
                }
                Gap(9)
                Choices(listOf("不限","未练","写作中","已交卷").let{if(me)it.filterIndexed{i,_->i!=1}else it},
                    if(me&&status>1)status-1 else if(me)0 else status){status=if(me&&it>0)it+1 else it}
            }
            Gap(7)
        }
        if(showTree){
            val topics=if(tab==0)themes else typed
            items(topics.keys.toList(),key={it}){key->
                val block=topics.getValue(key)
                val k=block.count{completed[it.id]?.submitted==true}
                val names=block.map{it.title}.distinct().take(2).joinToString(" · ")
                Line(key,names,value=if(k>0)"$k / ${block.size}"else "${block.size} 题"){
                    s.open("essays",if(tab==0)"area"else "skill",text=key)
                }
            }
            item{Line("自备材料","按模板导入，原文件留在本机",R.drawable.ic_file_import,"$own 题"){s.open("sheets",num=WRITING)}}
        }else if(me){
            val history=sorted.filter{when(status){2->!it.submitted;3->it.submitted;else->true}}
            if(history.isEmpty())item{Gap();Hint("这里会保留你的摘记、作答和修改稿。")}
            items(history,key={it.id}){entry(it)}
        }else{
            if(results.isEmpty())item{Gap();Hint("没有匹配的任务，请换一个关键词或筛选条件。")}
            val cases=results.groupBy{it.id.substringBefore('.')}
            item{
                if(results.size>1&&term.isBlank()){
                    val n=results.firstOrNull{it.id !in completed}
                    if(n!=null)Line("从未练题开始",n.title+" · "+n.type,R.drawable.ic_player_play,value="${results.size} 题"){s.open("essay",n.id)}
                }
            }
            if(d.id=="area"&&type==""&&status==0&&term.isEmpty()){
                items(cases.keys.toList(),key={it}){key->
                    val chunk=cases.getValue(key)
                    if(chunk.size==1)TaskLine(chunk.first(),completed[chunk.first().id])
                    else Line(chunk.first().title,chunk.first().note,value="${chunk.count{completed[it.id]?.submitted==true}} / ${chunk.size}"){
                        s.open("case",key)
                    }
                }
            }else items(results,key={it.id}){a->TaskLine(a,completed[a.id])}
        }
    }
}
@Composable private fun TaskLine(a:WritingTask,e:EssayDraft?){
    val s=ui
    Line(a.title,a.area+" · "+a.type+(if(a.type=="应用写作")" · "+a.note else ""),value=e.tag()){s.open("essay",a.id)}
}
@Composable internal fun WritingCase(d:Dest){
    val s=ui;val b=book
    val bank=rememberShelf()?:return
    val g=bank.index.map[d.id]?.takeIf{it.kind==WRITING&&it.unit=="notebook"}
    if(g==null){Pad("材料"){Hint("找不到这组练习。")};return}
    val list by produceState<List<Writing>>(emptyList(),g){value=withContext(Dispatchers.IO){List(g.count){bank.writing(g.id(it),b)!!}}}
    Pad("一材多练"){
        Headline(g.label)
        Hint(g.area+"  /  共 "+g.count+" 个任务，可分别动笔")
        Gap(13);SheetNote{Txt("“"+g.blurb+"”",size=20,serif=true)}
        Label("选择任务")
        list.forEach{w->
            val draft=b.essays.byId(w.id)
            Line(w.type+(if(w.type=="应用写作")" · "+g.style else ""),"${w.mins} 分钟 · ${w.limit} 字以内",value=draft.tag()){s.open("essay",w.id)}
        }
        Label("预读材料")
        list.firstOrNull()?.reading?.forEachIndexed{i,line->
            Gap(8);SelectionContainer{Txt("${i+1}    "+line)}
        }
    }
}
@Composable internal fun OldEssay(d:Dest){
    val e=book.essays.byId(d.id)
    Pad("保留的作答"){
        Hint("原题库已移除。再次导入相同的题库，就能回到原题修改。")
        if(e!=null)SelectionContainer{
            Column{listOf("摘记" to e.memo,"作答" to e.body,"首稿" to e.first).forEach{(l,v)->
                if(v.isNotBlank()){Label(l);Txt(v)}
            }}
        }
    }
}
