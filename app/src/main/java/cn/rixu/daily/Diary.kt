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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.text.selection.SelectionContainer

fun Filespace.photo(ref:MediaRef,max:Int,dir:File=folder):Bitmap {
    val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    readTemp(ref,dir).use{BitmapFactory.decodeStream(it,null,options)}
    need(options.outWidth>0&&options.outHeight>0,"图片格式无法显示，请换一张照片")
    val w=options.outWidth;val h=options.outHeight
    var scale=1
    while(maxOf(w,h)/scale>max*1.25&&scale<65536)scale*=2
    options.inJustDecodeBounds=false;options.inSampleSize=scale
    val raw=readTemp(ref,dir).use{BitmapFactory.decodeStream(it,null,options)}?:throw UserIssue("无法读取照片")
    val orientation=runCatching{readTemp(ref,dir).use{ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)}}.getOrDefault(1)
    if(orientation==1)return raw
    val m=Matrix()
    when(orientation){2,4,5,7->m.setScale(-1f,1f)}
    when(orientation){3,4->m.postRotate(180f);5,8->m.postRotate(270f);6,7->m.postRotate(90f)}
    return Bitmap.createBitmap(raw,0,0,raw.width,raw.height,m,true)
}
@Composable fun LocalPhoto(m:MediaRef,mod:Modifier=Modifier,max:Int=450,crop:Boolean=false){
    val s=ui
    val load by produceState<Result<Bitmap>?>(null,m.sha,max){
        value=withContext(Dispatchers.IO){runCatching{s.r.files.photo(m,max)}}
    }
    Box(mod.background(pens.wash),Alignment.Center){
        val image=load?.getOrNull()
        if(image!=null)Image(image.asImageBitmap(),m.name,Modifier.fillMaxSize(),contentScale=if(crop)ContentScale.Crop else ContentScale.Fit)
        else if(load==null)CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)
        else Hint("无法读取图片")
    }
}
@Composable fun Viewer(m:MediaRef){
    var scale by remember{mutableFloatStateOf(1f)}
    var pos by remember{mutableStateOf(Offset.Zero)}
    Box(Modifier.fillMaxSize().clipToBounds().pointerInput(m.sha){
        detectTransformGestures{_,pan,zoom,_->
            scale=(scale*zoom).coerceIn(1f,5f)
            val x=size.width*(scale-1f)/2;val y=size.height*(scale-1f)/2
            pos=Offset((pos.x+pan.x).coerceIn(-x,x),(pos.y+pan.y).coerceIn(-y,y))
        }
    }.pointerInput(m.sha){detectTapGestures(onDoubleTap={scale=if(scale>1f)1f else 2.3f;pos=Offset.Zero})}){
        LocalPhoto(m,Modifier.fillMaxSize().graphicsLayer{scaleX=scale;scaleY=scale;translationX=pos.x;translationY=pos.y},max=2300)
    }
}
@Composable fun DiaryList(trash:Boolean=false){
    val s=ui;val b=book;val ctx=LocalContext.current
    var term by rememberSaveable{mutableStateOf("")}
    var topic by rememberSaveable{mutableStateOf("")}
    var month by rememberSaveable{mutableStateOf("")}
    var filters by rememberSaveable{mutableStateOf(false)}
    val list=remember(b.diary,term,topic,month,trash){
        b.diary.asSequence().filter{(it.deleted!=0L)==trash&&(topic==""||it.project==topic)&&it.day.startsWith(month)}
            .filter{e->term==""||listOf(e.text,e.day,e.mood,e.tags).any{it.contains(term,true)}}
            .sortedWith(compareByDescending<Entry>{if(trash)it.deleted else it.day.asDay().toEpochDay()}.thenByDescending{it.modified}).toList()
    }
    val trashCount=b.diary.count{it.deleted!=0L}
    BaseList(if(trash)"回收站"else "日记",trash,actions={
        if(trash&&trashCount>0)Inline("清空",color=pens.rust){
            s.confirm("永久清空回收站？","将清除 $trashCount 篇日记，关联待办仍保留。","清空",true){
                s.update{it.purge(it.diary.filter{e->e.deleted!=0L}.map{e->e.id}.toSet())}
            }
        }
        if(!trash){
            if(b.config.diaryLock)Tool(R.drawable.ic_lock,"立即上锁"){s.unlock=false}
            Tool(R.drawable.ic_filter,"筛选日记"){filters=!filters}
            Tool(R.drawable.ic_calendar_plus,"按日期补写"){ctx.datePicker{day->s.open("entry",b.dayEntry(day)?.id.orEmpty(),day)}}
            Tool(R.drawable.ic_plus,"写今日日记"){s.open("entry",b.dayEntry(dayNow())?.id.orEmpty(),dayNow())}
        }
    }){
        item{
            if(trash){Hint("在回收站保留 30 天。恢复遇到同日记录时会保留两份。");Gap()}
            Field(term,"搜索日期、正文、心情或标签",limit=100){term=it}
            if(filters){
                if(b.goals.isNotEmpty())ProjectChoice(topic){topic=it}
                Label("月份")
                val months=b.diary.filter{it.deleted==0L}.map{it.day.take(7)}.distinct().sortedDescending()
                Choices(listOf("全部")+months,months.indexOf(month)+1){month=months.getOrNull(it-1)?:""}
            }
            if(!trash){
                Gap(7)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Hint("${list.size} 篇",Modifier.weight(1f))
                    Inline("回收站"+if(trashCount>0)" $trashCount"else "",icon=R.drawable.ic_trash){s.open("trash")}
                }
            }
            if(list.isEmpty()){
                if(!trash&&term==""&&month==""){
                    Gap(28);Txt("今天，${LocalDate.now().cn()}",size=24,serif=true);Gap(7)
                    Hint("日记没有固定格式，写一句也可以。");Gap(22)
                    Primary("记一笔",icon=R.drawable.ic_pencil){s.open("entry",day=dayNow())}
                }else Empty(if(trash)"回收站里没有日记。" else "没找到匹配的日记。")
            }
        }
        items(list,key={it.id}){e->
            Column(Modifier.fillMaxWidth().then(if(!trash)Modifier.clickable{s.open("entry",e.id,e.day)}else Modifier).padding(vertical=14.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    val d=e.day.asDay()
                    Txt((if(d.year!=LocalDate.now().year)"${d.year} 年 " else "")+d.cn(),size=21,serif=true)
                    Space();Hint(d.weekName());Spacer(Modifier.weight(1f))
                    if(e.draft)Hint("草稿",color=pens.olive)
                }
                Gap(7)
                if(e.text.isNotBlank())Txt(e.text.trim().replace("\n","  "),lines=3)
                val meta=listOf(e.mood,e.tags,b.goals.byId(e.project)?.title.orEmpty(),if(e.files.isNotEmpty())"${e.files.size} 张照片"else"").joinInfo()
                if(meta!=""){Gap(6);Hint(meta)}
                if(trash){
                    Hint("剩余 "+(30-(now()-e.deleted)/DAY).coerceAtLeast(0)+" 天")
                    Row{
                        Inline("恢复",icon=R.drawable.ic_restore){s.update{it.copy(diary=it.diary.put(e.copy(deleted=0,modified=now())))};s.notify("已恢复日记")}
                        Space(14)
                        Inline("永久删除",color=pens.rust){
                            s.confirm("永久删除这篇日记？","无法再从回收站找回。","删除",true){s.update{it.purge(setOf(e.id))}}
                        }
                    }
                }
            }
            Rule()
        }
    }
}
fun Book.purge(ids:Set<String>)=copy(diary=diary.filterNot{it.id in ids},tasks=tasks.map{if(it.source in ids)it.copy(source="",origin="")else it})
fun Book.withEntry(e:Entry):Book{
    val old=diary.byId(e.id)
    if(old!=null&&old.deleted!=0L)return this
    return copy(diary=diary.put(e))
}
fun Book.citations(day:String):List<String>{
    val tasks=dayTasks(day.asDay(),true).filter{it.done}.map{"完成了"+it.title}
    val course=logs.filter{it.day==day}.map{it.kind+" · "+it.label}
    val total=focus.filter{it.completed!=0L&&it.completed.local().toLocalDate().toString()==day}.sumOf{it.spent()}
    return tasks+course+if(total<=0)emptyList()else listOf("专注了 "+durationText((total+59)/60))
}
@Composable fun DiaryEdit(d:Dest){
    val s=ui;val b=book
    val key=rememberSaveable{d.id.ifBlank{b.dayEntry(d.day)?.id?:uid()}}
    val saved=b.diary.byId(key)
    val e=saved?:remember(key){Entry(key,d.day.ifBlank{dayNow()})}
    var mode by rememberSaveable{mutableStateOf("")}
    var meta by rememberSaveable{mutableStateOf(false)}
    var value by rememberSaveable(stateSaver=TextFieldValue.Saver){mutableStateOf(TextFieldValue(e.text,TextRange(e.text.length)))}
    var tags by rememberSaveable{mutableStateOf(e.tags)}
    val focus=remember{FocusRequester()}
    val quotes=remember(b.tasks,b.focus,b.logs,e.day){b.citations(e.day)}
    fun draft(block:(Entry)->Entry){
        s.update{old->
            val before=old.diary.byId(key)?:e
            old.withEntry(block(before).copy(draft=true,modified=now()))
        }
    }
    fun setText(v:TextFieldValue){
        if(v.text.length>120000){s.notify("单日正文最多 12 万字");return}
        val changed=value.text!=v.text
        value=v
        if(changed)draft{it.copy(text=v.text)}
    }
    fun addLine(t:String){
        val text=value.text+(if(value.text.isNotEmpty()&&!value.text.endsWith("\n"))"\n" else "")+t
        setText(TextFieldValue(text,TextRange(text.length)))
        mode=""
    }
    fun toTask(text:String){
        val part=text.trim();if(part=="")return
        val mark=part.utf().sha()
        val link=b.tasks.firstOrNull{it.source==key&&it.origin==mark}
        if(link!=null){s.open("task",link.id);return}
        fun create(){s.open("edit",task=Task(title=part.take(280),day=LocalDate.now().plusDays(1).toString(),minute=540,source=key,origin=mark))}
        if(b.config.diaryLock)s.confirm("待办标题会出现在清单里","保存前可以改成简短的代称，原文不会跟着改动。","继续"){create()}else create()
    }
    val image=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->
        if(uris.isNotEmpty())s.work("正在保存照片"){
            val items=withContext(Dispatchers.IO){
                need(uris.size<=12,"一次最多选择 12 张照片")
                uris.map{u->s.r.files.add(u).also{s.r.files.photo(it,260).recycle()}}
            }
            draft{it.copy(files=(it.files+items).distinctBy{m->m.sha})}
        }
    }
    LaunchedEffect(key){
        if(d.text!=""&&s.memory.put("prefill-"+d.key,"1")==null)addLine(d.text)
        if(e.text.isBlank()){delay(120);runCatching{focus.requestFocus()}}
    }
    val selected=if(value.selection.collapsed)""else value.getSelectedText().text
    val content=value.text.isNotBlank()||tags.isNotBlank()||e.mood!=""||e.files.isNotEmpty()
    val date=e.day.asDay()
    Column(Modifier.fillMaxSize()){
        Top(date.cn()+"  "+date.weekName(),actions={
            if(saved!=null)Tool(R.drawable.ic_trash,"移至回收站",size=21){
                s.confirm("移至回收站？","30 天内可从日记页恢复。由此生成的待办仍保留。","移入",true){
                    s.saveAndBack{it.copy(diary=it.diary.edit(key){a->a.copy(deleted=now())})}
                }
            }
            Inline("写好了",color=pens.rust,enabled=content){
                val current=value.text
                s.saveAndBack("日记已保存"){old->old.withEntry((old.diary.byId(key)?:e).copy(text=current,tags=tags,draft=false,modified=now()))}
            }
        })
        Row(Modifier.fillMaxWidth().padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
            Inline("引用当天",icon=R.drawable.ic_text_plus){mode="quote"}
            Inline("模板"){mode="templates"}
            Inline("转待办",icon=R.drawable.ic_corner_down_right,enabled=value.text.isNotBlank()){
                if(selected.isNotBlank())toTask(selected)else mode="tasks"
            }
            Spacer(Modifier.weight(1f))
            Tool(R.drawable.ic_photo_plus,"添加照片"){image.launch(arrayOf("image/*"))}
        }
        Rule(Modifier.padding(horizontal=18.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=21.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Inline(if(e.mood==""&&e.tags==""&&e.project=="")"心情、标签和目标" else listOf(e.mood,e.tags,b.goals.byId(e.project)?.title.orEmpty()).joinInfo(),
                    Modifier.weight(1f),icon=R.drawable.ic_mood_smile){meta=!meta}
                Txt(when{saved==null->"$date";saved.text!=value.text||saved.tags!=tags->"保存中";saved.draft->"草稿已存";else->"已保存"},size=13,color=pens.soft)
            }
            if(meta){
                val emotions=listOf("","平静","开心","期待","疲惫","失落","焦虑")
                Choices(listOf("不选")+emotions.drop(1),emotions.indexOf(e.mood)){i->draft{it.copy(mood=emotions[i])}}
                Gap(10);Field(tags,"标签，用空格分隔"){new->tags=new;draft{it.copy(tags=new)}}
                ProjectChoice(e.project){id->draft{it.copy(project=id)}}
                Inline("收起"){meta=false}
            }
            Gap(9)
            BasicTextField(value,::setText,Modifier.fillMaxWidth().heightIn(min=260.dp).focusRequester(focus)
                .semantics{contentDescription="日记正文"},
                textStyle=TextStyle(fontFamily=readingFont,fontSize=18.sp,lineHeight=32.sp,color=pens.ink),cursorBrush=SolidColor(pens.olive),
                decorationBox={inner->Box{if(value.text=="")Txt("今天想记下什么？",color=pens.soft,size=18);inner()}})
            if(e.files.isNotEmpty()){
                Gap(7)
                LazyRow(horizontalArrangement=Arrangement.spacedBy(9.dp)){
                    items(e.files,key={it.sha}){m->
                        Box{
                            LocalPhoto(m,Modifier.size(130.dp).clip(corner).clickable{s.open("photo",e.id,text=m.sha)},crop=true)
                            Tool(R.drawable.ic_x,"移除照片",Modifier.align(Alignment.TopEnd).size(34.dp).background(pens.white,CircleShape),size=17){
                                s.confirm("从日记移除这张照片？","手机相册中的原件不受影响。","移除",true){draft{it.copy(files=it.files-m)}}
                            }
                        }
                    }
                }
            }
            Gap(12);Hint("${value.text.count{!it.isWhitespace()}} 字 · 长按选中一句可转为待办")
            if(date.year!=LocalDate.now().year)Hint(e.day)
            Gap(24)
        }
    }
    when(mode){
        "quote"->{
            var chosen by remember{mutableStateOf(setOf<Int>())}
            Question("引用当天记录",if(quotes.isEmpty())"这一天还没有完成事项、专注或学习记录。" else "只插入勾选的内容，之后的修改不会影响日记。","插入",enabled=chosen.isNotEmpty(),close={mode=""},body={
                quotes.forEachIndexed{i,t->
                    Row(Modifier.fillMaxWidth().clickable{chosen=if(i in chosen)chosen-i else chosen+i}.padding(vertical=10.dp)){
                        Glyph(if(i in chosen)R.drawable.ic_square_check else R.drawable.ic_square);Space();Txt(t)
                    }
                }
            }){addLine(chosen.sorted().joinToString("\n"){quotes[it]})}
        }
        "tasks","templates"->{
            val template=mode=="templates"
            val sentences=if(template)b.notes.filter{it.kind=="模板"}.map{it.body}.filter{it.isNotBlank()}+listOf("今天完成了什么？\n\n遇到的难题\n\n明天先做的事\n","值得留住的一刻\n\n想感谢的人\n")
                else value.text.split(Regex("(?<=[。！？!?])|\\n+")).map{it.trim()}.filter{it.isNotBlank()}
            Question(if(template)"插入模板" else "选一句转为待办",ok=if(template)"自建模板" else "返回",cancel="取消",close={mode=""},body={
                sentences.take(100).forEach{txt->Line(txt.take(170)){mode="";if(template)addLine(txt)else toTask(txt)}}
            }){mode="";if(template)s.open("note",num=1)}
        }
    }
}
@Composable fun PhotoPage(d:Dest){
    val m=book.diary.byId(d.id)?.files?.firstOrNull{it.sha==d.text}
    Column{Top("日记照片");if(m!=null)Viewer(m)else Empty("未找到这张图片。")}
}

