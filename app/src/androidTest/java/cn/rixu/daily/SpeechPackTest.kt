package cn.rixu.daily

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpeechPackTest{
    @get:Rule val rule=createAndroidComposeRule<MainActivity>()
    private val args=InstrumentationRegistry.getArguments()
    private val instr=InstrumentationRegistry.getInstrumentation()
    private lateinit var prior:Book
    private lateinit var r:Repo
    private fun desk(job:Desk.()->Unit){
        rule.activityRule.scenario.onActivity{it.desk.job()};rule.waitForIdle()
    }
    private fun waitFor(label:String){
        try{rule.waitUntil(12000){rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()}}
        catch(e:Throwable){picture("miss_$label");throw AssertionError("No text $label",e)}
    }
    private fun tap(label:String){
        waitFor(label)
        val it=rule.onAllNodesWithText(label).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(it.fetchSemanticsNode()))it.performScrollTo()
        it.assertIsDisplayed().performClick()
        rule.waitForIdle()
    }
    private fun pick(label:String){
        rule.waitUntil(10000){rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()}
        val found=rule.onAllNodesWithContentDescription(label).onFirst()
        if(hasAnyAncestor(hasScrollAction()).matches(found.fetchSemanticsNode()))found.performScrollTo()
        found.assertIsDisplayed().performClick();rule.waitForIdle()
    }
    private fun picture(tag:String){
        if(args.getString("studyShots")!="yes")return
        rule.waitForIdle()
        Thread.sleep(150)
        val img=instr.uiAutomation.takeScreenshot()?:return
        instr.targetContext.openFileOutput("extra_$tag.png",0).use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        img.recycle()
    }
    /** Run only on a testbed with an empty add-on store. Pick Rixu-Speech-1.rxv. */
    @Test fun acceptCompletePackInPicker(){
        Assume.assumeTrue(args.getString("addon")=="yes")
        check(rule.activity.packageName.endsWith(".testbed"))
        r=rule.activity.application.repo
        prior=runBlocking{r.snapshot()}
        val speech=r.voices
        val manifest=speech.info
        check(speech.addon.value==null)
        check(manifest.added+manifest.built==manifest.slots)
        val sample=Book(config=Preferences(shownIntro=true))
        try{
            runBlocking{r.commit{sample}}
            desk{tab("study");open("voiceShelf")}
            waitFor("导入扩展语音")
            picture("before")
            tap("导入扩展语音")
            Log.i("RixuQA","Select Rixu-Speech-1.rxv in the system picker")
            val deadline=SystemClock.elapsedRealtime()+160000
            while(speech.addon.value==null&&SystemClock.elapsedRealtime()<deadline)Thread.sleep(350)
            assertNotNull(speech.addon.value)
            waitFor("移除扩展语音")
            rule.waitUntil(12000){r.books.value!!.packs.any{it.contains("离线语音")}}
            assertEquals(manifest.slots.digits()+" / "+manifest.slots.digits()+" 句",
                rule.onNodeWithText(manifest.slots.digits()+" / "+manifest.slots.digits()+" 句").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text)
            picture("after")
            val saved=runBlocking{r.reloadForTest()}
            val files=saved.media()
            assertTrue(files.isEmpty())
            val installed=PhoneVoices(instr.targetContext)
            val addon=installed.addon.value!!
            assertEquals(manifest.added,addon.count)
            val ranges=(0 until manifest.slots).filter{addon.at(it)!=null}
            for(i in 0 until manifest.slots)assertTrue((addon.at(i)==null) xor (installed.core.at(i)==null))
            val clips=r.shelf.english
            fun phrase(slot:Int):Phrase{
                var which=slot
                for(ch in clips){
                    if(which<ch.count)return r.shelf.phrase(ch.id(which),sample)!!.also{assertEquals(slot,it.sound.toInt())}
                    which-=ch.count
                }
                error("missing sentence")
            }
            val index=ranges[ranges.size/2]
            val one=phrase(index)
            val latest=saved.gradeClip(one,"检测听写","practice",false)
            val out=java.io.ByteArrayOutputStream()
            Archive.derive(java.util.UUID.randomUUID().toString()).use{key->
                Archive.save(out,latest,r.files,key)
                assertTrue(out.size()<65536)
                assertEquals(latest,Archive.read(out.toByteArray().inputStream(),r.files,null,existing=key).first)
            }
            val ids=listOf(0,9,375,999,ranges.first(),ranges[ranges.size/5],index,ranges.last())
            for(i in ids){
                val row=phrase(i)
                val file=installed.track(row)
                assertEquals(if(i<1000)"内置语音"else "扩展语音",installed.source(row))
                val player=android.media.MediaPlayer()
                try{
                    player.setVolume(0f,0f)
                    val done=java.util.concurrent.CountDownLatch(1)
                    player.setOnCompletionListener{done.countDown()}
                    player.openVoice(instr.targetContext.assets,file.slice!!,file.extra)
                    player.prepare()
                    assertTrue(player.duration in 250..19000)
                    if(i==index||i==ranges.last()){
                        player.start()
                        assertTrue(done.await(22,java.util.concurrent.TimeUnit.SECONDS))
                    }
                }finally{player.release()}
            }
            val old=installed.track(one).extra!!
            val invalid=runCatching{installed.install("wrong-data".byteInputStream())}
            assertTrue(invalid.isFailure)
            val hash=java.security.MessageDigest.getInstance("SHA-256")
            old.inputStream().use{f->f.copyLimited(object:java.io.OutputStream(){
                override fun write(value:Int){}
                override fun write(a:ByteArray,b:Int,c:Int){}
            },manifest.bytes,hash,true)}
            assertEquals(manifest.sha,hash.digest().hex())
            tap("移除扩展语音");tap("移除")
            rule.waitUntil(10000){speech.addon.value==null&&r.books.value!!.packs.none{it.contains("离线语音")}}
            assertTrue(!old.exists())
            assertEquals(one.en,speech.track(one).tts)
            assertEquals("内置语音",speech.source(phrase(0)))
            Log.i("RixuQA","Complete pack through Android picker, ${manifest.built}+${manifest.added} unique slots, streams, damaged replacement, persisted progress, small archive (${out.size()} bytes), removal OK.")
        }finally{
            if(speech.addon.value!=null)speech.uninstall()
            desk{tab("home")}
            runBlocking{r.commit{prior}}
        }
    }
}
