package cn.rixu.daily

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

internal const val DIRECTORY_SLOT="modelDirectory-v2"
internal const val RHYTHM_SLOT="visual-planner"
internal const val QUIZ_SLOT="coach-quiz"
internal const val ESSAY_SLOT="coach-writing"
internal const val CAPTURE_SLOT="work-scan"
internal const val SENTENCE_SLOT="coach-english"

internal enum class Purpose(val slot:String,val title:String,val note:String){
    QUIZ(QUIZ_SLOT,"行测讲题","发送当前题目、选项、作答和解析。可就同一道题继续追问。"),
    ESSAY(ESSAY_SLOT,"申论点评","交卷后，可结合给定材料、参考要点和你的作答，查缺补漏。"),
    ENGLISH(SENTENCE_SLOT,"英语答疑","解释当前句子的语气与用法，也可以请它检查你写的替代表达。"),
    CHAT(CHAT_SLOT,"宠物聊天","切到在线模式后才发送消息。日记、餐食、文件和学习记录都不随聊天发送。"),
    WORK(WORK_SLOT,"工作助手","处理你核对过的指令、材料和勾选的待办。执行计划前仍需确认，外部应用单独交接。"),
    AGENDA(RHYTHM_SLOT,"日程编排","只在点「用 AI 编排」并确认后发送这段话、当前时间和所选日期。已有日程在本机避让。"),
    CAPTURE(CAPTURE_SLOT,"截图提取","只发送你确认的裁剪区域，用于提取文字、会议安排或表格。需要支持图片的模型。"),
    PHOTO(PHOTO_SLOT,"餐食识别","需要能读取 image_url 的视觉模型。每张照片都由你确认后才发送。");
    val vision get()=this==PHOTO||this==CAPTURE
    companion object{
        fun from(slot:String)=entries.firstOrNull{it.slot==slot}
    }
}
internal val legacyServices=listOf(Purpose.CHAT,Purpose.PHOTO,Purpose.WORK)
@Serializable internal data class Provider(val id:String=uid(),val label:String,val root:String,val model:String,
        val key:String,val images:Boolean=false){
    override fun toString()="本机模型（私密）"
    fun host()=root.substringAfter("://").substringBefore("/")
    fun checked():Provider{
        need(id.length in 1..100&&label.isNotBlank()&&label.length<=60&&label.none{it.code<32},"给模型填一个简短的名字")
        val link=ApiLink(root,model,key).checked()
        need(!label.contains(key)&&!model.contains(key)&&!root.contains(key),"地址、名称或模型名里不能出现 API Key")
        return copy(root=link.base)
    }
}
@Serializable internal data class Assignment(
    val provider:String="",val enabled:Boolean=true,val model:String="",
    val history:Boolean=false,val tools:Boolean=true,val session:String=""
)
@Serializable internal data class ModelDirectory(
    val items:List<Provider> = emptyList(),val standard:String="",
    val routing:Map<String,Assignment> = emptyMap(),val revision:String=""
){
    override fun toString()="本机模型与分配（私密）"
    fun entry(id:String)=items.firstOrNull{it.id==id}
    fun rule(use:Purpose)=routing[use.slot]?:Assignment(enabled=!use.vision)
    fun chosen(use:Purpose,rule:Assignment=rule(use))=entry(rule.provider.ifBlank{standard})
    fun resolve(use:Purpose):ApiLink?{
        val rule=rule(use)
        val p=chosen(use,rule)?:return null
        if(!rule.enabled||use.vision&&!p.images)return null
        val model=rule.model.ifBlank{p.model}
        need(!model.contains(p.key),"模型名中不能出现 API Key")
        return ApiLink(p.root,model,p.key,true,rule.session.ifBlank{use.slot+"-"+p.id},
            history=use==Purpose.CHAT&&rule.history,tools=use==Purpose.WORK&&rule.tools).checked()
    }
    fun checked():ModelDirectory{
        need(items.size<=50,"已保存 50 份配置，请先移除不再使用的配置")
        need(items.map{it.id}.distinct().size==items.size&&items.all{it.checked()==it},"模型记录不完整")
        need(standard.isBlank()||entry(standard)!=null,"未找到默认模型")
        for((key,r) in routing){
            val task=Purpose.from(key)?:throw UserIssue("模型用途无法识别")
            need(r.provider==""||entry(r.provider)!=null,"请先选择模型")
            need(r.model.length<=180&&r.model.none{it.code<33},"请检查模型名")
            need(r.model.isBlank()||r.provider.isNotBlank(),"指定模型名时，请指定服务")
            resolve(task)
        }
        return this
    }
    /** Pinned services keep their original endpoint. A default change only
     * moves followers, never their chat history or a model name override. */
    private fun revised(now:ModelDirectory):ModelDirectory{
        val updated=now.checked()
        val rules=Purpose.entries.associate{use->
            val before=resolve(use)
            val after=updated.resolve(use)
            val a=updated.rule(use)
            val reset=before?.copy(session="")!=after?.copy(session="")||chosen(use)?.id!=updated.chosen(use)?.id
            use.slot to a.copy(session=if(reset||a.session.isBlank())uid() else rule(use).session.ifBlank{uid()})
        }
        return updated.copy(routing=rules,revision=uid()).checked()
    }
    fun update(provider:Provider,makeDefault:Boolean,assign:Set<Purpose> = emptySet()):ModelDirectory{
        val value=provider.checked()
        val records=if(entry(value.id)==null)items+value else items.map{if(it.id==value.id)value else it}
        val next=copy(items=records,standard=if(makeDefault)value.id else standard)
        val routes=routing.toMutableMap()
        for(use in Purpose.entries){
            val current=rule(use)
            if(use in assign){
                need(!use.vision||value.images,"请先确认此模型支持图片")
                routes[use.slot]=current.copy(enabled=true,provider=if(next.standard==value.id&&!use.vision)"" else value.id,model="")
            }else if(items.isEmpty()||use.vision&&next.chosen(use)?.images!=true)routes[use.slot]=current.copy(enabled=false)
        }
        return revised(next.copy(routing=routes))
    }
    fun choose(use:Purpose,rule:Assignment):ModelDirectory{
        val nxt=copy(routing=routing+(use.slot to rule.copy(session=rule(use).session)))
        if(rule.enabled)need(nxt.resolve(use)!=null,if(use.vision)"请选择支持图片的模型"else "先添加模型或选择默认配置")
        return revised(nxt)
    }
    fun remove(id:String):ModelDirectory{
        val routes=Purpose.entries.associate{use->
            val r=rule(use)
            // Deleting a binding cannot fall through to a different provider.
            use.slot to if(chosen(use)?.id==id)r.copy(provider="",enabled=false,model="")else r
        }
        return revised(copy(items=items.filter{it.id!=id},standard=if(id==standard)"" else standard,routing=routes))
    }
    companion object{
        fun migrate(legacy:Map<Purpose,ApiLink>):ModelDirectory{
            if(legacy.isEmpty())return ModelDirectory()
            val available=mutableListOf<Provider>()
            val routes=mutableMapOf<String,Assignment>()
            for(task in Purpose.entries){
                val cfg=legacy[task]?.checked()
                if(cfg==null){routes[task.slot]=Assignment(enabled=false);continue}
                val existing=available.indexOfFirst{it.root==cfg.base&&it.key==cfg.key&&it.model==cfg.model}
                var p=if(existing<0)Provider(label=task.title,root=cfg.base,model=cfg.model,key=cfg.key,images=task.vision)else available[existing]
                if(existing<0)available.add(p)else{
                    p=p.copy(images=p.images||task.vision)
                    available[existing]=p
                }
                routes[task.slot]=Assignment(p.id,cfg.enabled,"",task==Purpose.CHAT&&cfg.history,cfg.tools,cfg.session)
            }
            return ModelDirectory(available,available.first().id,routes,uid()).checked()
        }
    }
}
internal fun Vault.directory():ModelDirectory=synchronized(this){
    val bytes=get(DIRECTORY_SLOT)
    if(bytes!=null)return@synchronized codec.decodeFromString<ModelDirectory>(bytes.toString(Charsets.UTF_8)).checked()
    val inputs=legacyServices.mapNotNull{u->get(u.slot)?.let{u to codec.decodeFromString<ApiLink>(it.toString(Charsets.UTF_8))}}.toMap()
    val migrated=ModelDirectory.migrate(inputs)
    if(inputs.isNotEmpty())saveDirectoryBytes(codec.encodeToString(migrated).utf())
    migrated
}
internal fun Vault.publish(previous:ModelDirectory,value:ModelDirectory)=synchronized(this){
    need(directory().revision==previous.revision,"设置已经更新，请重新进入再试")
    saveDirectoryBytes(codec.encodeToString(value.checked()).utf())
}
internal fun Vault.matches(slot:String,expected:ApiLink){
    need(link(slot)==expected,"此功能使用的模型已变，请返回重新核对后发送")
}

