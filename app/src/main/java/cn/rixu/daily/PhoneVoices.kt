package cn.rixu.daily

import android.content.Context
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString

@Serializable internal data class VoiceManifest(val version:Int,val slots:Int,val built:Int,val added:Int,
    val core:String,val sha:String,val bytes:Long)

internal const val AUDIO_TITLE="Rixu-Speech-1.rxv"

/** Assets in the signed APK are trusted. The extra file has a version-specific
 * digest and is committed in one rename after the entire file and table pass. */
internal class PhoneVoices internal constructor(val core:VoiceIndex,val info:VoiceManifest,private val home:File){
    constructor(app:Context):this(VoiceIndex.fromAsset(app.assets),
        app.assets.open("voice.json").bufferedReader().use{codec.decodeFromString<VoiceManifest>(it.readText())},
        File(app.noBackupFilesDir,"spoken-packs"))
    init{
        require(info.version==1&&info.slots==core.total&&info.built==core.count&&info.added+info.built<=info.slots)
        require(info.sha.matches(Regex("[0-9a-f]{64}"))&&info.bytes in 400L..160000000)
    }
    private val file=File(home,info.sha+".rxv")
    private val scratch=File(home,info.sha+".import")
    private fun read(f:File):VoiceIndex{
        val index=VoiceIndex.fromFile(f)
        require(index.total==info.slots&&index.count==info.added)
        for(id in 0 until info.slots)require(index.at(id)==null||core.at(id)==null)
        return index
    }
    private val loaded=MutableStateFlow(if(file.isFile&&file.length()==info.bytes)runCatching{read(file)}.getOrNull()else null)
    val addon=loaded.asStateFlow()
    @Synchronized fun install(source:InputStream){
        val warning="语音包不完整或与本版日序不匹配，请选择和安装包一起提供的 $AUDIO_TITLE"
        source.use{input->
            need(home.isDirectory||home.mkdirs(),"无法打开手机语音目录")
            need(home.usableSpace>info.bytes+1000000,"可用空间不足，请至少留出 ${sizeText(info.bytes+1000000)}")
            scratch.delete()
            try{
                val hash=MessageDigest.getInstance("SHA-256")
                scratch.outputStream().use{output->
                    input.copyLimited(output,info.bytes,hash,true)
                    need(input.read()==-1&&hash.digest().hex()==info.sha,warning)
                    output.fd.sync()
                }
                val next=read(scratch)
                need(scratch.renameTo(file),"保存失败，原有语音没有改变")
                loaded.value=next
            }finally{scratch.delete()}
        }
    }
    @Synchronized fun uninstall(){
        need(!file.exists()||file.delete(),"语音包仍在使用，请稍后重试")
        loaded.value=null
    }
    fun track(phrase:Phrase):Track{
        val slot=phrase.sound.toIntOrNull()?:-1
        val built=core.at(slot)
        val slice=built?:loaded.value?.at(slot)
        return if(slice!=null)Track(clipId=phrase.id,slice=slice,extra=if(built==null)file else null)
            else Track(clipId=phrase.id,tts=phrase.en)
    }
    fun source(phrase:Phrase):String{
        val id=phrase.sound.toIntOrNull()?:return "手机语音"
        return when{core.at(id)!=null->"内置语音";loaded.value?.at(id)!=null->"扩展语音";else->"手机语音"}
    }
}

