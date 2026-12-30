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


internal const val SPEECH_ADDON="双语句库 · 离线语音 1"

@Composable internal fun phoneVoices():PhoneVoices?{
    val s=ui
    var failed by remember{mutableStateOf(false)}
    val voices by produceState<PhoneVoices?>(null){
        try{value=withContext(Dispatchers.IO){s.r.voices}}
        catch(c:CancellationException){throw c}
        catch(_:Exception){failed=true}
    }
    if(failed)Pad("离线语音"){Hint("无法打开语音目录，请检查应用是否完整。")}
    else if(voices==null)Box(Modifier.fillMaxSize(),Alignment.Center){CircularProgressIndicator()}
    return voices
}

@Composable internal fun VoiceShelf(){
    val s=ui
    val pack=phoneVoices()?:return
    val more by pack.addon.collectAsState()
    val extra=more!=null
    val meta=pack.info
    val remembered=SPEECH_ADDON in book.packs
    val select=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)s.work("正在校验扩展语音"){
            s.audio.stop()
            try{
                withContext(Dispatchers.IO){pack.install(s.app.input(uri))}
                s.update{it.copy(packs=(it.packs+SPEECH_ADDON).distinct())}
                s.notify("扩展语音已就绪")
            }catch(t:CancellationException){throw t}
            catch(t:Exception){s.notify(explain(t,"导入失败，请选择本版配套的 $AUDIO_TITLE 文件"))}
        }
    }
    Pad("句库语音"){
        Label("本机可用")
        val n=meta.built+(more?.count?:0)
        Txt("${n.digits()} / ${meta.slots.digits()} 句",size=25,serif=true)
        Gap()
        LinearProgressIndicator(progress={n.toFloat()/meta.slots},modifier=Modifier.fillMaxWidth(),color=pens.olive,trackColor=pens.rule)
        Gap()
        Hint("职场对话全部内置双人合成朗读。基础课程和词典发音单独提供。")
        Label("扩展语音")
        SheetNote{
            Txt(if(extra)"已安装"else "随安装包另附",size=18,bold=true)
            Gap(6);Hint("${meta.added.digits()} 句  ·  ${sizeText(meta.bytes)}")
            Gap(6)
            SelectionContainer{Txt(AUDIO_TITLE,size=15)}
            Gap(8)
            if(!extra){
                if(remembered)Hint("恢复的学习记录中用过扩展语音，这台手机还未安装。",color=pens.rust)
                Hint("在文件选择器中选取上面的文件，保持原格式，无需解压。")
                Gap(14);Primary("导入扩展语音",icon=R.drawable.ic_file_import){select.launch(arrayOf("*/*"))}
            }else Primary("移除扩展语音",outline=true){
                s.confirm("移除扩展语音？","保留内置音频、学习记录和原始文件，日后还可再次导入。","移除",true){
                    s.work("正在移除"){
                        s.audio.stop()
                        withContext(Dispatchers.IO){pack.uninstall()}
                        s.update{it.copy(packs=it.packs-SPEECH_ADDON)}
                    }
                }
            }
        }
        Gap();Hint("换手机时，学习进度和收藏随加密备份恢复。扩展语音另行导入，建议保留一份原文件。")
        Gap(14)
        Line("手机离线语音","用于自己导入的句子，以及未安装配套音频的拓展句。",R.drawable.ic_volume){s.open("speech")}
        Line("语料和许可","查看双语句子的来源与署名方式",R.drawable.ic_info_circle){s.open("clipCredits")}
    }
}
internal const val COMMUNITY_LICENSE="https://creativecommons.org/licenses/by/2.0/fr/"
@Composable internal fun ClipCredits(){
    val s=ui
    Pad("语料和许可"){
        Label("职场对话")
        Txt("面试、入职、会议、邮件、行政、项目、客户、汇报、反馈和差旅共 100 组练习。人物和场景为虚构，译文是一种自然表达。")
        Label("拓展语料")
        Txt("英汉例句由 Tatoeba 社区贡献，经 ManyThings 整理。每句附英文和中文作者及原句编号，可以回到对应页面查看。")
        Gap()
        Hint("采用 CC BY 2.0 France 许可。日序对内容进行筛选、去重、句式归类和部分简体转换，并为英文提供合成示范。语料可能存在地区用语和译法差异。")
        Inline("查看语料来源",icon=R.drawable.ic_external_link){s.link("https://www.manythings.org/anki/")}
        Inline("Tatoeba 条款",icon=R.drawable.ic_external_link){s.link("https://tatoeba.org/en/terms_of_use")}
        Inline("CC BY 2.0 FR",icon=R.drawable.ic_external_link){s.link(COMMUNITY_LICENSE)}
        Label("朗读方式")
        Txt("内置和扩展音频由 Kokoro 合成，适合模仿和听写。自备句库和未配套的拓展例句使用手机上的离线英语语音。")
        Inline("Kokoro-82M",icon=R.drawable.ic_external_link){s.link("https://huggingface.co/hexgrad/Kokoro-82M")}
    }
}
private val byline=Regex("""#(\d+) \((.+?)\) & #(\d+) \((.+?)\)""")
@Composable internal fun Byline(p:Phrase){
    if(p.source.isBlank())return
    val s=ui
    val links=remember(p.source){byline.matchEntire(p.source.drop(1))?.groupValues}?:return
    Column(Modifier.padding(top=9.dp)){
        Txt("Tatoeba · CC BY 2.0 France"+if(p.source.startsWith("s"))" · 中文已转简体"else "",size=13,color=pens.soft)
        FlowRow{
            for(i in listOf(1,3)){
                Inline((if(i==1)"英 "else "中 ")+links[i+1]+" #"+links[i]){
                    s.link("https://tatoeba.org/en/sentences/show/"+links[i])
                }
            }
            Inline("许可"){s.open("clipCredits")}
        }
    }
}

