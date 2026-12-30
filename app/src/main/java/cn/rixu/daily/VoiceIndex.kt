package cn.rixu.daily

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.DataInputStream
import java.io.File
import android.content.res.AssetManager
import android.media.MediaPlayer

internal const val VOICE_FILE="talk.rxv"
data class VoiceSlice(val from:Long,val bytes:Long)

internal class VoiceIndex(source:InputStream,length:Long){
    val total:Int
    val count:Int
    private val start:Int
    private val offsets:IntArray
    init{
        val input=DataInputStream(source)
        val header=ByteArray(20)
        input.readFully(header)
        val buf=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.int==0x31565852)
        total=buf.int;count=buf.int;start=buf.int
        require(total in 1..300000&&count in 1..total&&start==24+4*total&&buf.int==0)
        val blocks=ByteArray(4*(total+1))
        input.readFully(blocks)
        offsets=IntArray(total+1)
        ByteBuffer.wrap(blocks).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(offsets)
        require(offsets.first()==0&&offsets.last().toLong()+start==length)
        var actual=0
        for(i in 0 until total){
            val size=offsets[i+1].toLong()-offsets[i]
            require(size==0L||size in 250L..150000L)
            if(size!=0L)actual++
        }
        require(count==actual)
    }
    fun at(n:Int):VoiceSlice?{
        if(n !in 0 until total||offsets[n]==offsets[n+1])return null
        return VoiceSlice(offsets[n].toLong()+start,offsets[n+1].toLong()-offsets[n])
    }
    companion object{
        fun fromFile(file:File)=file.inputStream().buffered().use{VoiceIndex(it,file.length())}
        fun fromAsset(a:AssetManager,name:String=VOICE_FILE)=a.openFd(name).use{fd->
            fd.createInputStream().buffered().use{VoiceIndex(it,fd.length)}
        }
    }
}
internal fun MediaPlayer.openVoice(assets:AssetManager,part:VoiceSlice,file:File?=null,name:String=VOICE_FILE){
    if(file!=null)file.inputStream().use{setDataSource(it.fd,part.from,part.bytes)}
    else assets.openFd(name).use{setDataSource(it.fileDescriptor,it.startOffset+part.from,part.bytes)}
}
