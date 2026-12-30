package cn.rixu.daily

import android.media.*
import android.util.Log
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.*

@RunWith(AndroidJUnit4::class)
class VoiceDeviceTest{
    @Test fun opusSlicesIndividuallyDecodeAndPlayAtDifferentSpeeds(){
        val app=InstrumentationRegistry.getInstrumentation()
        val c=app.targetContext
        assertTrue(c.packageName.endsWith(".testbed"))
        val a=app.context.assets
        val name="voiceTest.rxv"
        val known=intArrayOf(1467,1958,1638,1382,0,1830,1873,1382,1382,1574,2086,2150,1169,1979,1659,1531,1403,1403,1681,1873,1915,1851,2065,1510,1681)
        val f=c.getFileStreamPath(name)
        f.outputStream().use{out->a.open(name).use{it.copyTo(out)}}
        try{
            val built=VoiceIndex.fromAsset(a,name)
            val user=VoiceIndex.fromFile(f)
            assertEquals(known.size,built.total)
            assertEquals(known.size-1,built.count)
            assertNull(built.at(known.size));assertNull(user.at(-13))
            val play=mapOf(2 to 0.75f,9 to 1.35f,12 to 1f,24 to 1.5f)
            for(i in known.indices.shuffled(kotlin.random.Random(177))){
                val p=built.at(i)
                assertEquals(p,user.at(i))
                if(p==null){assertEquals(0,known[i]);continue}
                val done=CountDownLatch(1)
                val player=MediaPlayer()
                try{
                    player.setVolume(0f,0f)
                    player.setOnCompletionListener{done.countDown()}
                    player.openVoice(a,p,if(i%2==0)f else null,name)
                    player.prepare()
                    val d=player.duration
                    assertTrue("voice #$i $d expected ${known[i]}",kotlin.math.abs(d-known[i])<=100)
                    val speed=play[i]?:continue
                    val start=SystemClock.elapsedRealtime()
                    player.start();player.playbackParams=player.playbackParams.setSpeed(speed)
                    assertTrue(done.await(6,TimeUnit.SECONDS))
                    val took=SystemClock.elapsedRealtime()-start
                    Log.i("RixuQA","Opus clip $i duration $d speed $speed took $took")
                    assertTrue(took>300&&took<5000)
                }finally{player.release()}
            }
        }finally{f.delete()}
    }
}
