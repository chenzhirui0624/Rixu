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

private val Purpose.icon get()=when(this){
    Purpose.QUIZ->R.drawable.ic_list_check
    Purpose.ESSAY->R.drawable.ic_notebook
    Purpose.ENGLISH->R.drawable.ic_headphones
    Purpose.CHAT->R.drawable.ic_paw
    Purpose.WORK->R.drawable.ic_file_text
    Purpose.AGENDA->R.drawable.ic_calendar_week
    Purpose.CAPTURE->R.drawable.ic_photo
    Purpose.PHOTO->R.drawable.ic_bowl_chopsticks
}
private fun Desk.publishModels(old:ModelDirectory,nxt:ModelDirectory,note:String,back:Boolean=true){
    work("保存模型"){
        withContext(Dispatchers.IO){r.vault.publish(old,nxt)}
        working=""
        externalReturn++
        if(back)back()
        notify(note)
    }
}
@Composable internal fun ModelsHome(d:Dest){
    val s=ui
    var directory by remember{mutableStateOf<ModelDirectory?>(null)}
    var problem by remember{mutableStateOf("")}
    var serial by remember{mutableIntStateOf(0)}
    val use=when(d.name){
        "visionApi"->Purpose.PHOTO
        "chatApi"->Purpose.CHAT
        "officeApi"->Purpose.WORK
        "binding"->Purpose.from(d.id)
        else->null
    }
    LaunchedEffect(s.externalReturn,serial){
        problem=""
        try{directory=withContext(Dispatchers.IO){s.r.vault.directory()}}
        catch(c:CancellationException){throw c}
        catch(e:Throwable){problem=explain(e,"模型配置未能读取，旧配置没有被覆盖。请检查设备锁后重试。")}
    }
    val a=directory
    if(a==null){
        Pad("模型与服务"){
            if(problem=="")LinearProgressIndicator()else{
                Txt(problem);Gap(12);Primary("重新读取"){serial++}
            }
        }
        return
    }
    key(a.revision){
        if(d.name=="provider")ProviderPage(a,d)
        else if(use!=null&&a.items.isNotEmpty())ChooseModel(a,use)
        else DirectoryPage(a,use)
    }
}
@Composable private fun DirectoryPage(a:ModelDirectory,hint:Purpose?){
    val s=ui
    val main=a.entry(a.standard)
    fun add(){s.open("provider",text=hint?.slot.orEmpty())}
    Pad("模型与服务",actions={Tool(R.drawable.ic_plus,"新增模型"){add()}}){
        if(a.items.isEmpty()){
            Headline(if(hint!=null)"为"+hint.title+"添加模型"else "只需配置一次")
            SheetNote{
                Txt("用自己的 API",size=20,bold=true,serif=true)
                Gap(6)
                Hint("添加一个兼容 Chat Completions 的服务，让几个功能共用。以后可以单独更换模型，或只关闭其中一项。")
                Gap(14)
                Primary("添加模型",icon=R.drawable.ic_key){add()}
            }
        }else{
            SheetNote{
                Hint("默认文字模型")
                Gap(4)
                Txt(main?.label?:"尚未指定",bold=true,size=20,serif=true)
                if(main!=null){Gap(5);Hint(main.host()+" · "+main.model)}
                Gap(9)
                val followers=Purpose.entries.filter{a.rule(it).provider==""&&a.resolve(it)!=null}
                Hint(if(followers.isEmpty())"在下方设置每个功能的模型。"else "随默认切换  "+followers.joinToString("、"){it.title})
                Row(Modifier.horizontalScroll(rememberScrollState())){
                    Inline("切换默认",icon=R.drawable.ic_adjustments_horizontal){s.open("provider",id="_choose")}
                    if(main!=null)Inline("共用文字模型",icon=R.drawable.ic_link){
                        s.confirm("五项文字服务都用「"+main.label+"」？","会替换行测、申论、英语、聊天和工作助手的单独指定。截图和餐食识别保持原设置。不会发送内容。","共用"){
                            s.publishModels(a,a.update(main,true,Purpose.entries.filter{!it.vision}.toSet()),"文字服务已共用默认模型",false)
                        }
                    }
                }
            }
        }
        Gap(10)
        Label("分配给各个功能")
        for(u in Purpose.entries){
            val c=a.resolve(u);val link=a.rule(u)
            val label=when{
                a.items.isEmpty()->if(u.vision)"需支持图片输入"else "可跟随默认模型"
                c==null->"仅使用本机功能"
                else->a.chosen(u)!!.label+" · "+c.model
            }
            Line(u.title,label,u.icon,value=when{a.items.isEmpty()->"";c==null->"未启用";link.provider==""->"跟随默认";else->"单独指定"}){
                if(a.items.isEmpty())s.open("provider",text=u.slot)else s.open("binding",u.slot)
            }
        }
        if(a.items.isNotEmpty()){
            Gap(10);Rule()
            Label("已保存的模型",a.items.size.toString()+" 个")
            a.items.forEach{p->
                Line(p.label,p.host()+" · "+p.model+if(p.images)" · 可识图"else "",R.drawable.ic_key,value=if(p.id==a.standard)"默认" else "编辑"){
                    s.open("provider",p.id)
                }
            }
            Gap(8);Primary("添加模型",icon=R.drawable.ic_plus,outline=true){add()}
        }
        Gap(13)
        Hint("密钥和分配设置加密保存在本机，不随备份导出。在线请求可能计费。换手机后请重新配置。")
    }
}
@Composable private fun ChooseModel(a:ModelDirectory,u:Purpose){
    val s=ui
    val old=a.rule(u)
    var enabled by rememberSaveable{mutableStateOf(old.enabled)}
    var id by rememberSaveable{mutableStateOf(old.provider)}
    var model by rememberSaveable{mutableStateOf(old.model)}
    var history by rememberSaveable{mutableStateOf(old.history)}
    var tools by rememberSaveable{mutableStateOf(old.tools)}
    var problem by remember{mutableStateOf("")}
    val selected=a.entry(id.ifBlank{a.standard})
    val supported=selected!=null&&(!u.vision||selected.images)
    fun select(p:String){id=p;model=if(p==old.provider)old.model else "";enabled=true;problem=""}
    fun save(){
        try{
            val rule=Assignment(id,enabled,if(id=="")""else model.trim(),history,tools)
            val updated=a.choose(u,rule)
            val applied=updated.resolve(u)
            val info=if(applied==null)"已停用"+u.title else u.title+"已使用"+updated.chosen(u)!!.label
            s.publishModels(a,updated,info)
        }catch(e:Exception){problem=explain(e,"请选择可用模型")}
    }
    Pad(u.title,actions={Tool(R.drawable.ic_key,"模型与服务"){s.open("models")}},
        bottom={BottomSave("保存分配",!enabled||supported){save()}}){
        SheetNote{Txt(u.title+"使用的模型",bold=true);Gap(5);Hint(u.note)}
        Flag("启用在线服务",enabled,"只在你使用该功能时请求"){enabled=it}
        Label("选择模型")
        if(!u.vision){
            val main=a.entry(a.standard)
            Line("跟随默认模型",main?.let{it.label+" · "+it.model}?:"请先设置默认模型",
                if(id=="")R.drawable.ic_circle_check else R.drawable.ic_link,accent=id==""){select("")}
        }
        for(p in a.items){
            val available=!u.vision||p.images
            Line(p.label,p.host()+" · "+p.model,if(id==p.id)R.drawable.ic_circle_check else R.drawable.ic_key,
                value=if(!available)"设置识图"else "",accent=id==p.id){
                if(available)select(p.id)else s.open("provider",p.id,text=u.slot)
            }
        }
        if(enabled&&!supported)Hint("请先选用"+if(u.vision)"已确认支持图片的模型。"else "一个可用模型。",color=pens.rust)
        if(id!=""&&selected!=null){
            Label("单独指定模型名","可选")
            Field(model,selected.model,limit=180,english=true){model=it;problem=""}
            Gap(5);Hint("共用这份地址和密钥。留空使用该配置里的模型名。")
        }
        if(u==Purpose.CHAT)Flag("发送最近对话",history,"最多八条连续且来自同一配置的在线消息。切换模型后重新开始。"){history=it}
        if(u==Purpose.WORK)Flag("允许工具调用",tools,"需要支持 Tool Calls。关闭后，模型根据你已核对的文字一次性拟稿。"){tools=it}
        Gap(12)
        Inline("添加另一份配置",icon=R.drawable.ic_plus){s.open("provider",text=u.slot)}
        if(problem.isNotBlank())Txt(problem,color=pens.rust)
        if(s.pages.dropLast(1).lastOrNull()?.name!="models")Line("管理全部模型和分配",icon=R.drawable.ic_key){s.open("models")}
    }
}
@Composable private fun ProviderPage(a:ModelDirectory,d:Dest){
    val s=ui
    if(d.id=="_choose"){
        Pad("默认文字模型"){
            Hint("切换后，单独指定的功能继续使用各自的模型。聊天记录不会转给新服务。")
            a.items.forEach{p->
                Line(p.label,p.host()+" · "+p.model,if(p.id==a.standard)R.drawable.ic_circle_check else R.drawable.ic_key,
                    value=if(p.id==a.standard)"当前"else ""){
                    if(p.id==a.standard)s.back()else{
                        val affected=Purpose.entries.filter{a.rule(it).enabled&&a.rule(it).provider==""}.joinToString("、"){it.title}
                        s.confirm("切换默认模型？",p.label+" · "+p.host()+"\n"+if(affected.isNotBlank())"同时更新 "+affected else "没有开启跟随默认的功能。","切换"){
                            s.publishModels(a,a.update(p,true),"默认模型已更新")
                        }
                    }
                }
            }
        }
        return
    }
    val saved=a.entry(d.id)
    if(d.id!=""&&saved==null){Pad("编辑模型"){Hint("这份配置已移除。")};return}
    val wish=Purpose.from(d.text)
    var name by remember{mutableStateOf(saved?.label?:"")}
    var base by remember{mutableStateOf(saved?.root?:DSHOST)}
    var model by remember{mutableStateOf(saved?.model?:FLASH)}
    var secret by remember{mutableStateOf("")}
    var images by remember{mutableStateOf(saved?.images?:false)}
    var makeDefault by remember{mutableStateOf(saved?.id==a.standard||a.standard.isBlank())}
    var use by remember{mutableStateOf<Set<Purpose>>(when{
        a.items.isEmpty()->Purpose.entries.filter{!it.vision}.toSet()
        saved==null&&wish!=null&&!wish.vision->setOf(wish)
        else->emptySet()
    })}
    var result by remember{mutableStateOf("")}
    var found by remember{mutableStateOf<List<String>>(emptyList())}
    var filter by remember{mutableStateOf("")}
    var extra by remember{mutableStateOf(false)}
    val endpoint=remember(base){runCatching{baseUrl(base)}.getOrNull()}
    val retain=saved!=null&&endpoint==saved.root&&secret.isEmpty()
    val used=if(saved==null)emptyList()else Purpose.entries.filter{a.chosen(it)?.id==saved.id&&a.rule(it).enabled}
    fun clear(){found=emptyList();result="";filter=""}
    fun input(test:Boolean=false):Provider?{
        val label=name.trim().ifBlank{if(endpoint==DSHOST)"DeepSeek"else endpoint?.substringAfter("://")?.substringBefore("/")?.take(60)?:"自定义"}
        return try{
            Provider(saved?.id?:uid(),label,base.trim(),model.trim().ifBlank{if(test)"list"else ""},
                if(retain)saved!!.key else secret.trim(),images).checked()
        }catch(e:Exception){result=explain(e,"请检查模型信息");null}
    }
    fun save(){
        val p=input()?:return
        try{
            val next=a.update(p,makeDefault,use)
            val changed=Purpose.entries.filter{next.resolve(it)!=a.resolve(it)}
            val desc=if(changed.isEmpty())"各功能的现有分配保持不变。"else changed.joinToString("\n"){u->
                u.title+"  →  "+(next.resolve(u)?.let{it.host()+" · "+it.model}?:"关闭")
            }
            s.confirm("保存「"+p.label+"」？",p.root+"\n"+p.model+"\n\n"+desc+"\n\n设置仅保存在本机，不会发送学习内容或文件。","保存"){
                s.publishModels(a,next,"模型与分配已保存")
            }
        }catch(e:Exception){result=explain(e,"请检查选择")}
    }
    Pad(if(saved==null)"添加模型"else "编辑模型",bottom={BottomSave("保存模型"){save()}}){
        Row(Modifier.horizontalScroll(rememberScrollState())){
            Inline("DeepSeek",icon=R.drawable.ic_stars){if(base!=DSHOST)secret="";base=DSHOST;model=FLASH;clear()}
            Inline("其他兼容接口"){base="";model="";secret="";clear()}
        }
        Label("配置名称","可选")
        Field(name,"例如  工作主力",limit=60){name=it;result=""}
        Label("服务地址","HTTPS")
        Field(base,"https://…/v1",english=true,limit=500){if(it!=base)secret="";base=it;clear()}
        Gap(5);Hint("保留服务商要求的路径，例如 /v1。可粘贴完整的 /chat/completions 地址。")
        Label("API Key",if(retain)"沿用本机密钥" else "只存本机")
        Field(secret,if(retain)"留空继续用原密钥"else "粘贴密钥，不含 Bearer",secret=true,limit=4096){secret=it;clear()}
        if(saved!=null&&saved.root!=endpoint)Hint("地址已改变，请重新输入密钥。",color=pens.rust)
        Label("模型名")
        Field(model,"填写完整模型名",limit=180,english=true){model=it;result=""}
        Inline("测试连接并读取模型",icon=R.drawable.ic_cloud){
            val p=input(true)?:return@Inline
            s.confirm("连接这个地址？",p.root+"/models\n\n会携带密钥请求模型列表，不发送个人内容。","测试"){
                s.work("正在获取模型"){
                    try{
                        found=modelWire.available(ApiLink(p.root,p.model,p.key));result="已连接。可从列表中选择，也可继续手动输入。"
                    }catch(c:CancellationException){throw c}
                    catch(e:Exception){result=explain(e,"没有读取到模型列表，请检查服务或手填模型名。")}
                }
            }
        }
        if(result!=""){Gap(4);Txt(result,size=15,color=pens.rust)}
        if(found.isNotEmpty()){
            if(found.size>8)Field(filter,"筛选模型",limit=100){filter=it}
            val names=found.filter{it.contains(filter.trim(),true)}
            names.take(10).forEach{n->Line(n,icon=if(model==n)R.drawable.ic_check else R.drawable.ic_link){model=n;clear()}}
            if(names.size>10)Hint("已列出前十项，输入名称可继续筛选。")
        }
        Flag("支持图片输入",images,"确认模型支持 image_url 后，才能用于餐食识别和截图提取。"){
            images=it
            if(!it)use=use.filterNot{v->v.vision}.toSet() else if(wish!=null&&wish.vision)use=use+wish
        }
        if(saved?.id!=a.standard)Flag("设为默认文字模型",makeDefault,"单独指定的功能不受影响。"){makeDefault=it}
        if(used.isNotEmpty())Hint("正在使用  "+used.joinToString("、"){it.title})
        Gap(12);Rule()
        Line(if(saved==null)"同时分配给"else "再分配给其他功能",if(use.isEmpty())"保存后也可逐项选择"else use.joinToString("、"){it.title},
            R.drawable.ic_link,value=if(extra)"收起"else "选择"){extra=!extra}
        if(extra){
            for(u in Purpose.entries){
                if(u.vision&&!images)continue
                Flag(u.title,u in use,""){use=if(it)use+u else use-u}
            }
            Hint("勾选后会替换该功能原有分配。未勾选项保留原有的跟随、指定或关闭设置。")
        }
        if(saved==null&&a.items.isEmpty()&&use.count{!it.vision}<5){
            Hint("首次添加时，未勾选的功能将保持关闭。")
        }
        Gap(8)
        Hint("只使用信任的接口。服务商能处理发送的内容，可能收取费用。读取模型列表不代表已验证工具或图像能力。")
        if(saved!=null){
            Gap(14)
            Inline("删除这份配置和密钥",color=pens.rust,icon=R.drawable.ic_trash){
                s.confirm("移除「"+saved.label+"」？","绑定这份配置的功能将关闭，不会转给其他模型。已保存的学习记录和文件不受影响。","删除",true){
                    s.publishModels(a,a.remove(saved.id),"已移除本机配置")
                }
            }
        }
        Line("DeepSeek 接口说明",icon=R.drawable.ic_external_link){s.link("https://api-docs.deepseek.com/zh-cn/")}
    }
}
