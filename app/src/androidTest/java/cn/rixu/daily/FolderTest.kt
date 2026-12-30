package cn.rixu.daily

import android.content.Intent
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/**
 * Run only on a disposable emulator, after the app's own folder picker has
 * completed the first backup in a dedicated Documents/RixuSafetyQA tree.
 * The test deliberately releases access to this one tree.
 */
@RunWith(AndroidJUnit4::class)
class FolderTest{
    @Test fun actualPersistedTreeRotation()=runBlocking{
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val r=ctx.repo
        val password=InstrumentationRegistry.getArguments().getString("testTreePassword")
        Assume.assumeTrue(password!=null&&ctx.packageName.endsWith(".testbed"))
        val cr=ctx.contentResolver
        val tree=cr.persistedUriPermissions.single{it.uri.lastPathSegment=="primary:Documents/RixuSafetyQA"}.uri
        val parent=checkNotNull(DocumentFile.fromTreeUri(ctx,tree))
        assertTrue(RegularBackup.enabled(r))
        assertEquals("RixuSafetyQA",parent.name)
        val jobs=WorkManager.getInstance(ctx).getWorkInfosForUniqueWork("regular-backup-v1").get(10,TimeUnit.SECONDS)
        assertTrue(jobs.any{it.state==WorkInfo.State.ENQUEUED})
        // A previously stopped job no longer owns its old files. The test
        // folder can contain successful backups and decoys from earlier runs.
        val initial=parent.listFiles().associateBy{it.uri}
        val rule=Regex("日序自动_[0-9]+_[a-fA-F0-9]{8}[.]rixu")
        val enrolled=checkNotNull(initial.values.filter{rule.matches(it.name.orEmpty())}.maxByOrNull{it.name.orEmpty()})
        val survivors=initial.filterKeys{it!=enrolled.uri}.mapValues{(_,file)->
            ctx.input(file.uri).use{it.readBytes()}
        }
        val decoy="日序自动_保留样本.rixu"
        val unrelated=checkNotNull(parent.createFile("application/octet-stream",decoy))
        ctx.output(unrelated.uri).use{it.write("manual".utf())}
        val old=r.snapshot()
        val note=Note(body="临时测试")
        try{
            repeat(8){i->
                r.commit{it.copy(notes=it.notes.put(note.copy(body="副本 "+i)))}
                RegularBackup.run(r)
            }
            val all=parent.listFiles()
            val auto=all.filter{it.uri !in initial&&it.uri!=unrelated.uri}.sortedBy{it.name}
            assertTrue(auto.all{rule.matches(it.name.orEmpty())})
            val present=all.map{it.uri}.toSet()
            assertFalse("initial enrolled copy should expire",enrolled.uri in present)
            for((uri,content) in survivors){
                assertTrue("must retain unrelated prior files",uri in present)
                assertArrayEquals(content,ctx.input(uri).use{it.readBytes()})
            }
            Log.i("RixuQA","SAF earlier files preserved=${survivors.size}, newly retained=${auto.size}")
            assertEquals(7,auto.size)
            assertEquals("manual",ctx.input(unrelated.uri).use{it.readBytes().toString(Charsets.UTF_8)})
            for((idx,doc) in auto.withIndex()){
                val input=Archive.preview(r,doc.uri,password!!)
                input.use{assertEquals("副本 "+(idx+1),it.book.notes.byId(note.id)?.body)}
            }
            Log.i("RixuQA","SAF persisted, periodic worker scheduled, last 7/9 complete copies open, other manual file untouched")
            cr.releasePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val err=runCatching{RegularBackup.run(r)}.exceptionOrNull()
            assertNotNull("Missing folder grant must not be ignored",err)
            assertFalse(r.local.getString("autoIssue","").isNullOrBlank())
            Log.i("RixuQA","Folder grant lost: "+r.local.getString("autoIssue",""))
        }finally{
            r.commit{old}
            RegularBackup.stop(r)
        }
        assertFalse(RegularBackup.enabled(r))
    }
}
