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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView

const val announcement27="https://shanghai.chinatax.gov.cn/xxgk/rsxx/202610/t481763.html"
const val guide27="https://shanghai.chinatax.gov.cn/xxgk/rsxx/202610/t481764.html"
@Composable fun Resources(){
    val s=ui;val b=book
    var term by rememberSaveable{mutableStateOf("")}
    var year by rememberSaveable{mutableStateOf("")}
    var region by rememberSaveable{mutableStateOf("")}
    var kind by rememberSaveable{mutableStateOf("")}
    var display by rememberSaveable{mutableIntStateOf(0)}
    var filters by rememberSaveable{mutableStateOf(false)}
    var showLinks by rememberSaveable{mutableStateOf(b.resources.isEmpty())}
    val records=remember(term,year,region,kind,b.resources,display){
        b.resources.filter{a->
            a.matches(term.trim())&&(year==""||a.year==year)&&(region==""||a.area==region)&&(kind==""||a.category==kind)&&
            when(display){1->a.review!=""&&a.review<=dayNow();2->!a.read;3->a.read;else->true}
        }.sortedWith(compareByDescending<Resource>{it.review!=""&&it.review<=dayNow()}.thenByDescending{it.modified})
    }
    val all=b.resources
    BaseList("备考资料夹",actions={
        Tool(R.drawable.ic_filter,"筛选资料"){filters=!filters}
        Tool(R.drawable.ic_plus,"新增资料"){s.open("resourceEdit")}
    }){
        item{
            Field(term,"搜索标题、地区、年度或页边笔记",limit=150){term=it}
            Gap(10);Choices(listOf("全部","到期","未读完","已读"),display){display=it}
            if(filters){
                FilterPicks("年度",all.map{it.year},year){year=it}
                FilterPicks("地区",all.map{it.area},region){region=it}
                FilterPicks("类别",all.map{it.category},kind){kind=it}
                Inline("清空筛选"){year="";region="";kind="";term="";display=0}
            }else if(year+region+kind!=""){
                Inline(listOf(year,region,kind).joinInfo()+"   ×"){year="";region="";kind=""}
            }
            Gap(11)
            Primary("导入资料或保存链接",icon=R.drawable.ic_file_plus){s.open("resourceEdit")}
            Gap(10)
            if(records.isEmpty()){
                if(all.isEmpty())Hint("可添加 PDF、图片、TXT、Markdown 和网页链接。文件会复制进应用，一起加密备份。")
                else Empty("没有符合条件的资料。")
            }
        }
        items(records,key={it.id}){r->
            val icon=when(r.file?.let{runCatching{it.format()}.getOrNull()}){
                MaterialType.PDF->R.drawable.ic_file_type_pdf
                MaterialType.PICTURE->R.drawable.ic_photo
                MaterialType.TEXT->R.drawable.ic_file_text
                else->if(r.link!="")R.drawable.ic_link else R.drawable.ic_notes
            }
            val caption=listOf(r.description(),if(r.read)"读完"else "",if(r.review!="")"复习 "+r.review else "",if(r.annotations.isNotEmpty())"笔记 "+r.annotations.size else "").joinInfo()
            Line(r.title,caption,icon,value="第 ${r.page} 页"){s.open("resource",r.id)}
        }
        item{
            Gap(11);Line("考试公告与公开资料","联网访问原文 · 核对年份和报考地区",R.drawable.ic_external_link,
                value=if(showLinks)"收起"else"查看",arrow=false){showLinks=!showLinks}
            if(showLinks){
                listOf("2027 年度考试录用公务员公告" to announcement27,"2027 年度考试报考指南" to guide27,
                    "2026 年度公共科目笔试大纲" to syllabusURL,"2026 年度考试录用公务员公告" to noticeURL).forEachIndexed{i,(t,url)->
                    Line(t,if(i<2)"国家税务总局上海市税务局"else "国家林业和草原局",R.drawable.ic_external_link){s.link(url)}
                }
                Gap(11);Hint("以上为中央机关及其直属机构考试的公开资料。地方考试请另存当地主管部门的公告。")
            }
        }
    }
}
@Composable private fun FilterPicks(label:String,list:List<String>,choice:String,choose:(String)->Unit){
    Label(label)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
        (listOf("")+list.filter{it!=""}.distinct().sortedDescending()).forEach{v->Pick(v.ifBlank{"全部"},v==choice){choose(v)}}
    }
}
private val resourceSaver=Saver<Resource,String>({codec.encodeToString(it)},{codec.decodeFromString<Resource>(it)})
@Composable fun ResourceEdit(d:Dest){
    val s=ui;val b=book;val prev=b.resources.byId(d.id)
    val original=rememberSaveable(stateSaver=resourceSaver){mutableStateOf(prev?:Resource(category=b.config.exam))}.value
    var r by rememberSaveable(stateSaver=resourceSaver){mutableStateOf(original)}
    var page by rememberSaveable{mutableStateOf(r.page.toString())}
    var length by rememberSaveable{mutableIntStateOf(0)}
    var issue by rememberSaveable{mutableStateOf("")}
    val file=r.file
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){u->
        if(u!=null)s.work("正在检查并加密资料"){
            issue=""
            try{
                val (ref,n)=withContext(Dispatchers.IO){
                    val v=s.r.files.add(u)
                    v to StudyDocument.open(s.r.files,v).use{it.count}
                }
                val same=file!=null&&file.sha==ref.sha
                length=n
                if(!same)page="1"
                r=r.copy(file=ref,title=r.title.ifBlank{ref.name.substringBeforeLast('.')},annotations=if(same)r.annotations else emptyMap())
            }catch(e:Exception){issue=explain(e,"无法导入，请选择可以打开的 PDF、图片或文本。")}
        }
    }
    fun choose(){
        fun select(){picker.launch(arrayOf("application/pdf","image/*","text/*","application/octet-stream","application/markdown"))}
        if(r.annotations.isNotEmpty())s.confirm("更换文档？","保存新文档时，旧文档的页边笔记也会被清除。","选择新文件"){select()}else select()
    }
    val uriOk=r.link.trim().validLink()
    val n=page.toIntOrNull()?:0
    val pageOk=n in 1..1000000&&(length==0||n<=length)
    val ok=r.title.isNotBlank()&&uriOk&&pageOk
    fun back(){
        if(original!=r||page!=original.page.toString())s.confirm("退出编辑？","放弃这次对资料的修改。","放弃",true){s.back()}else s.back()
    }
    GuardBack(::back){
        Pad(if(prev==null)"添加资料"else"编辑资料",actions={
            if(prev!=null)Tool(R.drawable.ic_trash,"删除资料",color=pens.rust){
                s.confirm("移除这份资料？","文档、页边笔记与提醒将从应用中移除，原始文件仍保留。","删除",true){
                    s.work("正在移除"){
                        s.r.commit{it.copy(resources=it.resources.dropId(prev.id))}
                        s.working="";s.back()
                        if(s.page.name=="resource"&&s.page.id==d.id)s.back()
                    }
                }
            }
        },bottom={BottomSave(if(prev==null)"保存并打开"else "保存资料",ok){
            val value=r.copy(title=r.title.trim(),link=r.link.trim(),category=r.category.trim(),area=r.area.trim(),year=r.year.trim(),page=n,reviewPage=when{
                    r.review==""->0
                    r.review==original.review&&r.file==original.file&&n==original.page->original.bookmark()
                    else->n
                },modified=now())
            s.work("正在保存资料"){
                s.r.commit{it.copy(resources=it.resources.put(value))}
                s.working=""
                if(prev==null)s.swap("resource",value.id)else s.back()
            }
        }}){
            if(file==null){
                Primary("从手机选取文件",icon=R.drawable.ic_file_import,outline=true){choose()}
                Gap(8);Hint("PDF、图片或文本。单个附件最多 160 MB，纯文本最多 8 MB。也可只记链接或纸质资料的页码。")
            }else{
                SheetNote{Txt(file.name,bold=true);Hint(sizeText(file.bytes)+if(length>0)" · $length 页"else "")
                    Row{
                        Inline("更换"){choose()}
                        Inline("移除文档",color=pens.rust){
                            s.confirm("移除文档？","保存后将同时清除该文档的页边笔记。","移除",true){
                                r=r.copy(file=null,annotations=emptyMap());length=0;page="1"
                            }
                        }
                    }
                }
            }
            if(issue!=""){Gap(8);Hint(issue,color=pens.rust)}
            Label("标题")
            Field(r.title,"例如 资料分析第三讲"){r=r.copy(title=it)}
            Label("网址","选填")
            Field(r.link,"https://…",english=true,limit=2000){r=r.copy(link=it)}
            if(!uriOk)Hint("请填写完整的 HTTP 或 HTTPS 地址。",color=pens.rust)
            Label("资料分类")
            Field(r.category,"例如 国考 · 行测",limit=70){r=r.copy(category=it)}
            Gap(8)
            Row{
                Field(r.year,"年度",Modifier.weight(.4f),limit=20){r=r.copy(year=it)}
                Space(9);Field(r.area,"地区",Modifier.weight(.6f),limit=50){r=r.copy(area=it)}
            }
            Label("阅读位置","第几页")
            Field(page,"1",numeric=true,limit=7){v->if(v.all{it.isDigit()})page=v}
            if(!pageOk)Hint("请核对页码。",color=pens.rust)
            DayChoice("下次复习",r.review,"不安排"){r=r.copy(review=it,reviewPage=if(it=="")0 else n)}
            if(r.review!=""){
                Hint("列在当天首页，上午 9 点提醒。免打扰时不发通知。")
                if(!s.app.notifyOn())Inline("开启系统通知",icon=R.drawable.ic_bell){s.notifications?.invoke()}
            }
            Flag("已读完",r.read){r=r.copy(read=it)}
            Label("资料笔记")
            Field(r.notes,"来源、重点、下次要做的事",multi=true,minLines=4){r=r.copy(notes=it)}
        }
    }
}


@Composable fun StudyReader(d:Dest){
    val s=ui;val b=book;val r=b.resources.byId(d.id)
    if(r==null){Pad("资料"){Hint("资料已移除。")};return}
    val file=r.file
    var doc by remember(file?.sha){mutableStateOf<StudyDocument?>(null)}
    var failure by remember(file?.sha){mutableStateOf("")}
    var dialog by rememberSaveable{mutableStateOf("")}
    var jump by rememberSaveable(r.id){mutableStateOf(d.text=="review")}
    var page by rememberSaveable(r.id){mutableIntStateOf(if(jump)r.bookmark()else r.page)}
    var size by rememberSaveable{mutableIntStateOf(17)}
    val max=doc?.count?:1000000
    fun go(n:Int){
        val target=n.coerceIn(1,doc?.count?:1000000)
        page=target
        s.update{b->b.copy(resources=b.resources.edit(r.id){it.copy(page=target,modified=now())})}
    }
    LaunchedEffect(r.page){
        if(jump){jump=false;if(r.bookmark()!=r.page)go(r.bookmark())}
        else if(r.page!=page)page=r.page.coerceIn(1,max)
    }
    LaunchedEffect(file?.sha){
        if(file==null)return@LaunchedEffect
        var opened:StudyDocument?=null
        try{
            withContext(Dispatchers.IO){opened=StudyDocument.open(s.r.files,file)}
            doc=opened
            val count=opened?.count?:1
            if(page>count){go(count);s.notify("页码超过文件总页数，已回到末页")}
            awaitCancellation()
        }catch(e:CancellationException){throw e}
        catch(e:Exception){failure=explain(e,"资料未能打开。可以编辑资料，重新选择原文件。")}
        finally{withContext(NonCancellable+Dispatchers.IO){opened?.close()}}
    }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(file?.type?:"application/octet-stream")){u->
        if(file!=null&&u!=null)s.work("正在另存文件"){
            withContext(Dispatchers.IO){s.r.files.read(file).use{input->s.app.output(u).use{input.copyLimited(it,MAX_FILE)}}}
            s.notify("原文件已另存")
        }
    }
    fun review(date:String){
        s.update{b->b.copy(resources=b.resources.edit(r.id){it.copy(review=date,reviewPage=if(date=="")0 else page,modified=now())})}
    }
    val opened=doc
    Column(Modifier.fillMaxSize()){
        Top(r.title,actions={
            if(file!=null)Tool(R.drawable.ic_file_export,"另存文件"){s.confirm("另存未加密文件？","导出的原文件可以直接查看，请选择可信的保存位置。","另存"){export.launch(file.name)}}
            Tool(R.drawable.ic_edit,"编辑资料"){s.open("resourceEdit",r.id)}
        })
        if(file!=null&&(r.review!=""||page in r.annotations)){
            Row(Modifier.fillMaxWidth().background(pens.wash).clickable{dialog="notes"}.padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_bookmark,19);Space(9)
                Txt(listOf(if(r.review!="")"复习 "+r.review+" · 第 "+r.bookmark()+" 页" else "",r.annotations[page].orEmpty()).joinInfo(),Modifier.weight(1f),14,pens.ink,lines=2)
                Glyph(R.drawable.ic_chevron_right,18)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(),Alignment.Center){
            when{
                file==null->Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)){
                    Txt(r.description(),color=pens.soft)
                    if(r.link!="")Line("在浏览器打开原文",r.link,R.drawable.ic_external_link){s.link(r.link)}
                    Label("当前阅读位置");Txt("第 $page 页",size=23,serif=true)
                    if(r.review!=""){Gap();Hint("下次复习 "+r.review)}
                    Label("资料笔记");SelectionContainer{Txt(r.notes.ifBlank{"暂无资料笔记，点右上角编辑。"})}
                    Label("本页笔记")
                    SheetNote{
                        SelectionContainer{Txt(r.annotations[page]?:"记录这页的题号、重点或错因。")}
                        Inline("记在这页",icon=R.drawable.ic_pencil){dialog="page"}
                    }
                }
                failure!=""->Hint(failure,Modifier.padding(22.dp),pens.rust)
                opened==null->CircularProgressIndicator()
                opened.hasPages->PdfPage(opened,page)
                opened.texts!=null->key(page){
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Hint("正文字号");Space(8);Tool(R.drawable.ic_minus,"减小字号",enabled=size>15){size-=2}
                            Tool(R.drawable.ic_plus,"增大字号",enabled=size<31){size+=2}
                        }
                        SelectionContainer{Txt(opened.texts.getOrNull(page-1).orEmpty(),size=size)}
                    }
                }
                else->Viewer(file)
            }
        }
        Rule()
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceAround){
            Tool(R.drawable.ic_chevron_left,"上一页",enabled=page>1){go(page-1)}
            Inline(if(opened!=null)"$page / ${opened.count}"else "第 $page 页"){dialog="jump"}
            Tool(R.drawable.ic_chevron_right,"下一页",enabled=page<max){go(page+1)}
            Tool(R.drawable.ic_pencil,"写页边笔记"){dialog="page"}
            Inline("笔记",icon=R.drawable.ic_bookmark){dialog="notes"}
        }
    }
    when(dialog){
        "jump"->{
            var field by rememberSaveable{mutableStateOf("")}
            val valid=field.toIntOrNull() in 1..max
            Question("跳转到指定页",if(opened==null)"当前在第 $page 页" else "全书共 ${opened.count} 页","跳转",enabled=valid,close={dialog=""},body={
                Field(field,"输入页码",numeric=true,limit=7){field=it}
            }){go(field.toInt());dialog=""}
        }
        "page"->{
            var text by rememberSaveable{mutableStateOf(r.annotations[page].orEmpty())}
            var date by rememberSaveable{mutableStateOf(r.review)}
            Question("第 $page 页","设置复习日后，点首页的复习提示可直接回到这一页。","保存",close={dialog=""},body={
                Field(text,"例如 周四重做第 3 题",multi=true,minLines=4,limit=5000){text=it}
                DayChoice("复习日",date,"不安排"){date=it}
                if(date!="")Hint(if(s.app.notifyOn())"当天上午 9 点提醒，免打扰时静音。"else "可在当日首页查看，系统通知尚未开启。")
            }){
                val i=page
                s.update{b->b.copy(resources=b.resources.edit(r.id){it.annotate(i,text).copy(review=date,reviewPage=if(date=="")0 else i)})}
                dialog=""
            }
        }
        "notes"->FullPageDialog({dialog=""}){
            BaseList("资料笔记",actions={Inline("编辑资料"){dialog="";s.open("resourceEdit",r.id)}}){
                item{
                    Txt(r.title,size=20,serif=true);Hint(r.description());Gap(10)
                    if(r.link!="")Line("访问链接",r.link,R.drawable.ic_external_link){s.link(r.link)}
                    DayChoice("复习日",r.review,"不安排"){review(it)}
                    if(r.review!=""){
                        Inline("查看复习页 · 第 "+r.bookmark()+" 页",icon=R.drawable.ic_bookmark){go(r.bookmark());dialog=""}
                        Inline("已复习，清除提醒",icon=R.drawable.ic_circle_check){review("")}
                        if(!s.app.notifyOn())Inline("开启系统通知",icon=R.drawable.ic_bell){s.notifications?.invoke()}
                    }
                    Flag("已读完",r.read){v->s.update{b->b.copy(resources=b.resources.edit(r.id){it.copy(read=v,modified=now())})}}
                    Label("整份资料")
                    SelectionContainer{Txt(r.notes.ifBlank{"还没有整份资料的笔记。"})}
                    Gap(14);Rule()
                    Headline("页边笔记"){Inline("记在第 $page 页",icon=R.drawable.ic_pencil){dialog="page"}}
                    if(r.annotations.isEmpty())Hint("阅读时点下方的笔，可以把笔记记到当前页。")
                }
                items(r.annotations.toSortedMap().entries.toList()){(n,note)->
                    Line("第 $n 页",note,R.drawable.ic_bookmark){go(n);dialog=""}
                }
            }
        }
    }
}
@Composable internal fun PdfPage(doc:StudyDocument,page:Int){
    val width=LocalView.current.width.coerceAtLeast(700)
    var scale by remember(page){mutableFloatStateOf(1f)}
    var delta by remember(page){mutableStateOf(Offset.Zero)}
    val result by produceState<Result<Bitmap?>?>(null,doc,page,width){
        value=null
        value=withContext(Dispatchers.Default){runCatching{doc.draw(page-1,(width*1.65f).toInt())}}
    }
    val bitmap=result?.getOrNull()
    Box(Modifier.fillMaxSize().clipToBounds().background(pens.wash).pointerInput(page){
        detectTransformGestures{centroid,pan,zoom,_->
            val old=scale
            scale=(old*zoom).coerceIn(1f,5f)
            val toward=centroid-Offset(size.width/2f,size.height/2f)
            val pos=toward+(delta-toward)*(scale/old)+pan
            val x=size.width*(scale-1f)/2;val y=size.height*(scale-1f)/2
            delta=Offset(pos.x.coerceIn(-x,x),pos.y.coerceIn(-y,y))
        }
    }.pointerInput(page){detectTapGestures(onDoubleTap={scale=if(scale>1f)1f else 2.2f;delta=Offset.Zero})},Alignment.Center){
        if(bitmap!=null)Image(bitmap.asImageBitmap(),"PDF 第 $page 页，可双击或双指缩放",Modifier.fillMaxSize().graphicsLayer{
            scaleX=scale;scaleY=scale;translationX=delta.x;translationY=delta.y
        },contentScale=ContentScale.Fit)
        else if(result==null)CircularProgressIndicator()
        else Hint("这一页未能显示，请检查原文件。")
    }
}

