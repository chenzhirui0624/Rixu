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


private val groupTabs=listOf("职场对话","拓展语料","我的句库")
private const val WRONG_SENTENCES="错句订正"
private const val DUE_SENTENCES="到期复习"
private const val RECENT_SENTENCES="最近练习"
private fun StudyShelf.eligible(b:Book)=b.phraseHistory.filter{valid(it.id,b,SENTENCE)}

@Composable internal fun ClipLanding(d:Dest){
    val s=ui;val b=book;val shelf=rememberShelf()?:return
    val state=rememberLazyListState()
    val today=dayNow()
    val history=remember(b.phraseHistory,b.sheets){shelf.eligible(b)}
    val missed=history.count{it.missed()}
    val due=history.count{it.dueOn(today)}
    val recent=history.maxByOrNull{it.last}
    val own=b.sheets.filter{it.kind==SENTENCE}
    val scenes=remember(shelf){shelf.english.filter{it.unit=="scene"}.groupBy{it.area}}
    val extras=remember(shelf){shelf.english.filter{it.unit=="community"}}
    val perTheme=remember(history){history.groupBy{p->shelf.index.chapter(p.id)?.area.orEmpty()}}
    val perKey=remember(history){history.groupBy{p->p.id.substringBefore('.')}}
    var selected by rememberSaveable{mutableIntStateOf(d.num.coerceIn(0,2))}
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize()){
        Top("双语句库",actions={
            Tool(R.drawable.ic_search,"搜索句库"){s.open("clipFind")}
            Tool(R.drawable.ic_bookmark,"句子收藏"){s.open("pins",num=SENTENCE)}
            Tool(R.drawable.ic_headphones,"管理句库语音"){s.open("voiceShelf")}
        })
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=state,contentPadding=PaddingValues(20.dp,15.dp,20.dp,28.dp)){
            item{
                SheetNote{
                    if(recent==null){
                        Hint("职场口语  /  100 个场景")
                        Gap(3);Txt("从一次面试开始",size=23,serif=true);Gap(6)
                        Hint("先听一段，再选一个角色练习回应。")
                        Gap(15)
                        Primary("试听第一组对话",icon=R.drawable.ic_player_play){s.open("clip",scenes.values.first().first().id(0),text="listen")}
                    }else{
                        val head=checkNotNull(shelf.chapterInfo(recent.id,b))
                        val number=recent.id.substringAfter('.').toInt()
                        Hint("上次练到  /  "+head.theme+"  ·  第 ${number+1} 句")
                        Gap(4);Txt(head.title,size=21,serif=true);Gap(10)
                        Primary(if(recent.latestMode>0)"继续上次的"+listOf("","听写","译写","接话")[recent.latestMode]else "接着练习",icon=R.drawable.ic_headphones){
                            s.open("clip",recent.id,num=if(recent.latestMode>0)recent.latestMode else if(recent.missed())1 else 0)
                        }
                    }
                }
                Gap(11)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    listOf(WRONG_SENTENCES to missed,DUE_SENTENCES to due,RECENT_SENTENCES to history.size).forEachIndexed{i,(title,num)->
                        Column(Modifier.weight(1f).clip(corner).clickable{s.open("clipReview",num=i)}.padding(vertical=7.dp),
                            horizontalAlignment=Alignment.CenterHorizontally){
                            Txt(num.digits(),size=21,color=if(i==0&&num>0)pens.rust else pens.olive,bold=true)
                            Hint(title)
                        }
                    }
                }
                Gap(12);Rule();Gap(16)
            }
            item{
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    groupTabs.forEachIndexed{i,v->
                        Pick(v,i==selected,Modifier.weight(1f)){
                            selected=i
                            scope.launch{state.animateScrollToItem(1)}
                        }
                    }
                }
                Gap(14)
            }
            item{
                Hint(when(selected){
                    0->"双人合成朗读 · 每组 10 句，均可离线练习"
                    1->"${extras.sumOf{it.count}.digits()} 句 · 由短到长，每组 10 句"
                    else->"${own.size} 份自备句库 · 支持 CSV、TSV 和 ZIP"
                })
                Gap(3)
            }
            if(selected==0)items(scenes.keys.toList(),key={it}){theme->
                val group=scenes.getValue(theme)
                val finished=perTheme[theme]?.count{it.done}?:0
                Row(Modifier.fillMaxWidth().clickable{s.open("clipTopic",theme)}.padding(vertical=15.dp),verticalAlignment=Alignment.CenterVertically){
                    Txt(group.first().key.substring(3,5),Modifier.width(38.dp),21,color=pens.rust,serif=true)
                    Column(Modifier.weight(1f)){
                        Txt(theme,size=17,bold=true)
                        Gap(2);Txt(group.first().label+"、"+group[4].label+"等",size=14,color=pens.soft,lines=1)
                    }
                    Space()
                    Txt(if(finished>0)"$finished / ${group.sumOf{it.count}} 句"else "${group.size} 组",size=14,color=pens.olive)
                    Space(3);Glyph(R.drawable.ic_chevron_right,18)
                };Rule()
            }
            if(selected==1){
                item{Line("离线语音","安装扩展包或先练已有音频",R.drawable.ic_headphones){s.open("voiceShelf")}}
                items(extras,key={it.key}){g->
                    val progress=perKey[g.key]?.count{it.done}?:0
                    Line(g.label,g.blurb,value=if(progress>0)"$progress / ${g.count.digits()}"else "${g.count.digits()} 句"){s.open("clipTopic",g.key)}
                }
                item{Line("语料署名与许可","Tatoeba · CC BY 2.0 France",R.drawable.ic_link){s.open("clipCredits")}}
            }
            if(selected==2){
                item{Line("导入和管理","查看格式、模板和导入记录",R.drawable.ic_file_import){s.open("sheets",num=SENTENCE)}}
                items(own,key={it.id}){sheet->
                    Line(sheet.title,sheet.section.ifBlank{"本机导入"},value="${sheet.total.digits()} 句"){s.open("clipTopic",sheet.id)}
                }
            }
            item{Gap();Line("播放和听写偏好","语速、句间停顿和大小写",R.drawable.ic_adjustments_horizontal){s.open("speech")}}
        }
    }
}
@Composable internal fun ClipTopic(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    val scenes=remember(bank,d.id){bank.english.filter{it.unit=="scene"&&it.area==d.id}}
    val progress=remember(b.phraseHistory){b.phraseHistory.associateBy{it.id}}
    if(scenes.isNotEmpty()){
        BaseList(d.id,actions={
            Tool(R.drawable.ic_search,"搜索职场对话"){s.open("clipFind",num=1)}
        }){
            item{
                Gap(4);Hint("10 段对话  ·  听写、翻译和角色练习");Gap(8)
            }
            itemsIndexed(scenes,key={_,v->v.key}){i,g->
                val n=(0 until g.count).count{progress[g.id(it)]?.done==true}
                val heard=(0 until g.count).count{progress[g.id(it)]?.heard==true}
                Line((i+1).toString().padStart(2,'0')+"   "+g.label,g.blurb,value=when{n>0->"练过 $n 句";heard>0->"听过 $heard 句";else->""}){
                    s.open("clip",g.id(0))
                }
            }
        }
        return
    }
    val head=bank.chapterInfo(d.id,b)
    if(head==null){MissingClip();return}
    val pack=phoneVoices()?:return
    val more by pack.addon.collectAsState()
    val n=(head.total-1)/CLIP_PAGE+1
    val last=remember(d.id){progress.values.filter{it.id.startsWith(head.id+".")}.maxByOrNull{it.last}?.id?.substringAfter('.')?.toIntOrNull()?.div(CLIP_PAGE)?:0}
    val state=rememberLazyListState(last.coerceIn(0,n-1))
    val scope=rememberCoroutineScope()
    var search by rememberSaveable{mutableStateOf("")}
    val jump=search.toIntOrNull()
    val own=head.id.startsWith("own")
    val clips=remember(head.id){bank.index.map[head.id]?.let{g->g.start-bank.english.first().start}}
    val available=remember(clips,more){
        if(clips==null)emptyList()else List(n){i->
            head.range(i*CLIP_PAGE).count{off->pack.core.at(clips+off)!=null||more?.at(clips+off)!=null}
        }
    }
    var recorded by rememberSaveable{mutableStateOf(false)}
    val pages=remember(n,recorded,available){(0 until n).filter{!recorded||available.getOrNull(it)?.let{n->n>0}==true}}
    Column(Modifier.fillMaxSize()){
        Top(head.title,actions={Tool(R.drawable.ic_search,"搜索句库"){s.open("clipFind",num=if(own)3 else 2)}})
        Column(Modifier.padding(20.dp,10.dp)){
            Hint("共 $n 组  ·  ${head.total.digits()} 句"+(if(own)"  ·  手机语音"else "  ·  ${available.sum().digits()} 句有配套音频"))
            if(n>6){
                Gap(7)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Field(search,"输入组号",Modifier.weight(1f),limit=5){search=it.filter(Char::isDigit)}
                    Inline("跳转",enabled=jump!=null&&jump in 1..n){
                        val i=(jump?:1)-1
                        recorded=false
                        s.open("clip",head.key(i*CLIP_PAGE))
                    }
                    if(!own)Pick("有音频",recorded){
                        recorded=!recorded
                        scope.launch{state.scrollToItem(0)}
                    }
                }
            }
        }
        Rule()
        LazyColumn(Modifier.fillMaxWidth().weight(1f),state=state,contentPadding=PaddingValues(20.dp,5.dp,20.dp,30.dp)){
            items(pages,key={it}){page->
                val range=head.range(page*CLIP_PAGE)
                val completed=range.count{progress[head.key(it)]?.done==true}
                val audio=available.getOrNull(page)
                val first=if(recorded)range.firstOrNull{index->clips!=null&&(pack.core.at(clips+index)!=null||more?.at(clips+index)!=null)}?:range.first else range.first
                Line("第 ${page+1} 组   ·   ${range.first+1}–${range.last+1} 句",
                    (if(audio==null)"手机离线语音"else if(audio==range.count())"整组有音频"else "配套音频 $audio 句")+
                        if(completed>0)"  ·  已练 $completed 句"else "",R.drawable.ic_headphones){
                    s.open("clip",head.key(first),text=if(recorded)"audioOnly"else "")
                }
            }
            if(pages.isEmpty())item{Empty("这组目前没有配套音频，可以导入扩展语音或使用手机语音。")}
        }
    }
}
@Composable internal fun MissingClip(){
    val s=ui
    Pad("句子没有找到"){
        Hint("自备句库被移除后，可重新导入原文件恢复对应关系。")
        Inline("查看自备句库"){s.open("sheets",num=SENTENCE)}
    }
}


@Composable internal fun ClipReview(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    var selected by rememberSaveable{mutableIntStateOf(d.num.coerceIn(0,2))}
    val today=dayNow()
    val records=remember(b.phraseHistory,b.sheets,selected,today){
        val history=bank.eligible(b)
        when(selected){
            0->history.filter{it.missed()}.sortedWith(compareByDescending<PhraseResult>{it.mistakes}.thenByDescending{it.last})
            1->history.filter{it.dueOn(today)}.sortedBy{it.due}
            else->history.sortedByDescending{it.last}
        }
    }
    val state=rememberLazyListState()
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize()){
        Top("句子记录",actions={Tool(R.drawable.ic_bookmark,"句子收藏"){s.open("pins",num=2)}})
        Column(Modifier.padding(20.dp,11.dp)){
            Choices(listOf(WRONG_SENTENCES,DUE_SENTENCES,RECENT_SENTENCES),selected){selected=it;scope.launch{state.scrollToItem(0)}}
            Gap(11);Hint(when(selected){
                0->"听写和译写共 ${records.size} 句待订正。重新写对后移入间隔复习。"
                1->"今天有 ${records.size} 句到期。按 1、3、7、14、30 天逐步拉开复习间隔。"
                else->"保留各句最近一次对照结果和未完成的草稿。"
            })
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=state,contentPadding=PaddingValues(20.dp,8.dp,20.dp,24.dp)){
            if(records.isEmpty())item{
                Gap(35);Hint(if(selected==2)"听完一句或写下答案后，就会出现在这里。"else "这一栏已经清空了。")
                Inline("去双语句库"){s.back()}
            }else if(selected!=2)item{
                Primary("复练前 ${minOf(records.size,10)} 句",icon=R.drawable.ic_headphones){
                    s.open("clip",records.first().id,day=records.take(10).joinToString(","){it.id},text="review",num=1)
                };Gap(12)
            }
            items(records,key={it.id}){result->
                val v by produceState<Phrase?>(null,result.id){
                    value=withContext(Dispatchers.IO){runCatching{bank.phrase(result.id,b)}.getOrNull()}
                }
                val p=v
                val info=when{result.missed()->"累计错 ${result.mistakes} 次";result.done->"下次 ${result.due}";else->""}
                Line(bank.shortTitle(result.id,b)+"  ·  第 "+((result.id.substringAfter('.').toIntOrNull()?:0)+1)+" 句",
                    listOfNotNull(p?.zh,info.takeIf{it.isNotBlank()}).joinToString("   "),value=result.label()){
                    s.open("clip",result.id,num=if(selected==2&&result.latestMode>0)result.latestMode else if(selected!=2||result.missed())1 else 0)
                }
            }
        }
    }
}

@Composable internal fun ClipSearch(d:Dest){
    val s=ui;val b=book;val bank=rememberShelf()?:return
    var input by rememberSaveable{mutableStateOf("")}
    var which by rememberSaveable{mutableIntStateOf(d.num.coerceIn(0,3))}
    var page by rememberSaveable{mutableIntStateOf(0)}
    val key=input.trim().replace('’','\'')
    val view=LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize()){
        Top("搜索句库")
        Column(Modifier.padding(20.dp,12.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Field(input,"输入中文、英文或场景",Modifier.weight(1f),limit=80){input=it;page=0}
                if(input.isNotEmpty())Tool(R.drawable.ic_eraser,"清空搜索"){input="";page=0}
            }
            Gap(11)
            Choices(listOf("全部","职场","拓展","自备"),which){which=it;page=0}
        }
        if(key.isBlank()){
            Column(Modifier.padding(20.dp,12.dp)){
                Hint("试试这些表达")
                Gap(10);Choices(listOf("改期","how about","follow up","面试","合同","消息"),-1){input=listOf("改期","how about","follow up","面试","合同","消息")[it]}
            }
            return@Column
        }
        key(key,which,page,b.sheets){
            val state=rememberLazyListState()
            var failure by remember{mutableStateOf(false)}
            val results by produceState<TermResults?>(null){
                delay(165)
                try{
                    val batch=withContext(Dispatchers.IO){bank.findClips(b,key,which,page*36)}
                    value=batch
                }catch(c:CancellationException){throw c}
                catch(_:Exception){failure=true}
            }
            val found=results
            when{
                failure->Hint("句库读取未完成，请重试。",Modifier.padding(20.dp))
                found==null->Box(Modifier.fillMaxWidth().padding(20.dp),Alignment.Center){Hint("正在本机查找…")}
                else->LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=state,contentPadding=PaddingValues(20.dp,6.dp,20.dp,25.dp)){
                    if(found.skipped>0)item{Hint("有 ${found.skipped} 份自备句库读取失败。")}
                    if(found.hits.isEmpty())item{Empty("没有匹配的句子，试试缩短关键词。")}
                    items(found.hits,key={it.phrase.id}){hit->
                        val p=hit.phrase
                        Column(Modifier.fillMaxWidth().clickable{view?.hide();s.open("clip",p.id)}.padding(vertical=14.dp)){
                            Hint(hit.chapter+"  /  第 ${p.at()+1} 句",color=pens.olive);Gap(4)
                            Txt(p.en,size=17,lines=3);Gap(2);Txt(p.zh,size=15,color=pens.soft,lines=3)
                            if(p.source.isNotBlank())Txt("Tatoeba  ·  "+p.source.drop(1)+"  ·  CC BY 2.0 FR",size=12,color=pens.soft)
                        };Rule()
                    }
                    if(page>0||found.more)item{
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                            Inline("上一页",enabled=page>0){page--}
                            Hint("第 ${page+1} 页")
                            Inline("下一页",enabled=found.more){page++}
                        }
                    }
                }
            }
        }
    }
}

