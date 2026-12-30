package cn.rixu.daily

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock

/** No stream, focus change or buffer is created until the player opts in. */
internal enum class Cue(val sound:Int,val gain:Float){
    PURR(R.raw.isle_purr,.44f),LEAVES(R.raw.isle_leaves,.73f),SPLASH(R.raw.isle_splash,.63f),
    POP(R.raw.isle_pop,.49f),LATCH(R.raw.isle_latch,.58f)
}

internal class IsleSounds(ctx:Context):AutoCloseable{
    private val player=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids=IntArray(Cue.entries.size)
    private val ready=BooleanArray(ids.size)
    private val last=LongArray(ids.size)
    private val streams=IntArray(ids.size)
    private var stopped=false

    init{
        player.setOnLoadCompleteListener{_,sample,status->
            val i=ids.indexOf(sample)
            if(i>=0&&status==0&&!stopped)ready[i]=true
        }
        for(c in Cue.entries)ids[c.ordinal]=player.load(ctx,c.sound,1)
    }
    fun play(c:Cue){
        val i=c.ordinal
        if(stopped||!ready[i])return
        val now=SystemClock.uptimeMillis()
        if(now-last[i]<if(c==Cue.PURR)1600 else 130)return
        last[i]=now
        if(streams[i]!=0)player.stop(streams[i])
        streams[i]=player.play(ids[i],c.gain,c.gain,1,0,1f)
    }
    override fun close(){
        if(stopped)return
        stopped=true;player.setOnLoadCompleteListener(null);player.release()
    }
}

