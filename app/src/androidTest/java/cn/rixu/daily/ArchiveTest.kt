package cn.rixu.daily

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.*
import kotlin.random.Random

fun dataFixture(m:MediaRef):Book {
    val day="2026-12-29"
    val goal=Goal("g1","口语训练","2027-03-15","每周游练两次")
    val entry=Entry("j1",day,"一想起周二，心里就踏实了。\n第二行 \"备忘\",🙂\n","晴","工作","g1",listOf(m))
    val task=Task("a1","准备会议","2026-12-29",1050,30,"2026-12-30",780,15,1,"a,\n\"灵感\"","g1","12345",skips=setOf("2027-01-01"),source="j1")
    return Book(config=Preferences(display=2,diaryLock=true,examDate="2027-01-01",engTime=1200),
        tasks=listOf(task,Task("a2","=不当作公式",notes="'=保持原样")),
        goals=listOf(goal),diary=listOf(entry,Entry(day="2026-12-27",text="回收",deleted=now())),
        notes=listOf(Note(body="便利贴")),focus=listOf(Focus(left=1451,name="工作")),
        practice=listOf(Practice("21",heard=setOf(0,1),line=1,answers=mapOf(1 to "Move the meeting"),rewrite="Friday")),
        words=listOf(Word(text="move",cn="改期",lesson=21,line=1,level=2)),logs=listOf(StudyLog(kind="课",item="21",label="改期")),
        attempts=listOf(Attempt(question="A1",mark=0,correct=false,seconds=51)),
        errors=listOf(Mistake(title="图表比例",reason="基期")),essays=listOf(EssayDraft("1","短文","首稿",true,setOf(1))),
        resources=listOf(Resource(title="记录",file=m,page=18,review=day,annotations=mapOf(12 to "周四第 3 题"),reviewPage=12,year="2027",area="全国")),pet=Pet(name="栗子",scene=3,coins=90,plots=List(6){Crop("萝卜",13,721)}),
        meals=listOf(Meal(day=day,period=1,photo=m,items=listOf(Portion("白米饭",150.0,130.0),Portion("饮料",250.0,180.0,1,true)))),
        recipes=listOf(Recipe(title="早餐",items=listOf(Portion("苹果",200.0,52.0)))),weigh=listOf(Weigh(id=day,kg=64.3)),
        drills=listOf(Drill(title="资料分析",ids=listOf("q51","q52","q53"),step=1,seconds=7,picked=2)),
        conversations=listOf(AssistantLog(lines=listOf(TalkLine("金额最高的是谁？","第三行的业务一组。"),TalkLine("合计呢？","共 150 元。")))),
        messages=listOf(Chat(role="user",text="今天好吗？")),packs=listOf("ecd-v1"))
}
@RunWith(AndroidJUnit4::class)
class ArchiveTest {
    val ctx=InstrumentationRegistry.getInstrumentation().targetContext
    val r=ctx.repo
    fun expectError(block:()->Any){val failure=runCatching(block).exceptionOrNull();assertNotNull("应当拒绝此文件",failure)}
    @Test fun fullCycle()=runBlocking {
        val prior=r.snapshot()
        val bytes=Random(124).nextBytes(655991)
        val media=r.files.put(bytes.inputStream(),"图.png","image/png")
        val book=dataFixture(media)
        val secret="API-KEY-test-should-never-travel"
        r.vault.saveLink("testing",ApiLink(DSHOST,FLASH,secret))
        assertEquals(secret,r.vault.link("testing")?.key)
        val k=Archive.derive("日序备份 test!1")
        val data=ByteArrayOutputStream().also{Archive.save(it,book,r.files,k)}.toByteArray()
        assertFalse(data.toString(Charsets.UTF_8).contains("一想起"))
        assertFalse(codec.encodeToString(book).contains(secret))
        assertEquals(book,Archive.read(data.inputStream(),r.files,null,existing=k).first)
        expectError{Archive.read(data.inputStream(),r.files,null,password="wrong-pw-49")}
        listOf(0,8,18,38,2424,256*1024,558317,data.lastIndex).forEach{index->
            val bad=data.copyOf()
            bad[index]=(bad[index].toInt() xor 1).toByte()
            expectError{Archive.read(bad.inputStream(),r.files,null,existing=k)}
        }
        for(n in listOf(0,8,10,87,100000,524337,data.size-1))expectError{Archive.read(data.copyOf(n).inputStream(),r.files,null,existing=k)}
        expectError{Archive.read((data+byteArrayOf(0)).inputStream(),r.files,null,existing=k)}
        assertEquals(prior,r.snapshot())
        val dir=File(ctx.cacheDir,uid()).apply{mkdir()}
        val v=Archive.read(data.inputStream(),r.files,dir,password="日序备份 test!1").first
        assertEquals(book,v)
        r.replace(v,dir,prior)
        assertEquals(v,r.snapshot())
        assertEquals(v,r.reloadForTest())
        assertEquals(prior,r.reloadForTest(1))
        r.files.read(media).use{assertArrayEquals(bytes,it.readBytes())}
        assertTrue(r.undoAvailable.value)
        r.rollback()
        assertEquals(prior,r.snapshot())
        assertEquals(prior,r.reloadForTest())
        assertFalse(r.undoAvailable.value)
        k.close()
        dir.deleteRecursively()
        r.vault.save("testing",null)
    }
    @Test fun tablesAndDiaries(){
        val media=r.files.put(Random(987).nextBytes(32201).inputStream(),"图.png","image/png")
        val b=dataFixture(media)
        val dir=File(ctx.cacheDir,uid()).apply{mkdir()}
        for(s in Sheet.entries){
            val out=ByteArrayOutputStream()
            if(s==Sheet.DIARY)Exchange.journal(out,b,r.files,"2000-01-01","2099-01-01")
            else Exchange.writeTable(out,b,s)
            val data=out.toByteArray()
            fun preview(book:Book)=Exchange.preview(data.inputStream(),s,book,r.files,dir)
            val first=preview(Book())
            assertTrue(first.add>0);assertEquals(0,first.errorsTotal)
            assertEquals(0,preview(first.after).count)
            when(s){
                Sheet.TASK->{
                    assertEquals(b.tasks,first.after.tasks)
                    val changed=b.copy(tasks=b.tasks.edit("a1"){it.copy(title="改动")})
                    val p=preview(changed);assertEquals(1,p.conflict);assertEquals(0,preview(p.after).count)
                }
                Sheet.WORD->assertEquals(b.words,first.after.words)
                Sheet.MEAL->{
                    assertEquals(b.meals.map{it.copy(photo=null)},first.after.meals)
                    assertEquals(0,preview(b).count)
                    assertEquals(b.meals[0].kcal(),first.after.meals[0].kcal(),.001)
                }
                Sheet.WEIGHT->{
                    assertEquals(b.weigh,first.after.weigh)
                    val other=b.copy(weigh=listOf(b.weigh.first().copy(kg=66.0)))
                    val conflict=preview(other)
                    assertEquals(1,conflict.conflict)
                    assertEquals(0,conflict.count)
                    assertEquals(other,conflict.after)
                }
                Sheet.DIARY->assertEquals(b.diary.take(1),first.after.diary)
                Sheet.ERROR->assertEquals(b.errors,first.after.errors)
            }
        }
        dir.deleteRecursively()
    }
    @Test fun journalWithSeveralAttachmentsRoundTrips(){
        val sizes=listOf(1,511,4096,32201,32768,65535,65536,65537,131073,303906)
        val buffer=sizes.mapIndexed{i,n->Random(n+i*94).nextBytes(n)}
        val photos=buffer.mapIndexed{i,raw->r.files.put(raw.inputStream(),"旅行照 $i.jpg","image/jpeg")}
        val entries=(0..3).map{i->Entry(id="multiphoto$i",day="2026-05-0${i+1}",
            text="潮声\n"+"花溪的风，".repeat(i*500),files=photos.drop(i*3).take(4))}
        val book=Book(diary=entries)
        val dir=File(ctx.cacheDir,"ziptest-"+uid()).apply{mkdirs()}
        try{
            repeat(5){round->
                val out=ByteArrayOutputStream()
                Exchange.journal(out,book,r.files,"2026-05-01","2026-05-04")
                val bytes=out.toByteArray()
                Exchange.preview(bytes.inputStream(),Sheet.DIARY,Book(),r.files,dir).also{t->
                    assertEquals(entries,t.after.diary);assertEquals(4,t.count);assertEquals(0,t.errorsTotal)
                }
                val zip=File(dir,"export$round.zip").apply{writeBytes(bytes)}
                java.util.zip.ZipFile(zip).use{z->
                    assertEquals(entries.size+photos.size,z.size())
                    for((i,m) in photos.withIndex()){
                        val info=checkNotNull(z.getEntry("media/"+m.sha+".jpg"))
                        z.getInputStream(info).use{assertArrayEquals(buffer[i],it.readBytes())}
                    }
                }
                expectError{Exchange.preview(bytes.copyOf(bytes.size/2).inputStream(),Sheet.DIARY,Book(),r.files,dir)}
            }
            android.util.Log.i("RixuQA","Diary ZIP: 5 passes, 4 entries and 10 attachments per pass, stream + random-access validation; truncated archives rejected")
        }finally{dir.deleteRecursively()}
    }
    @Test fun previewFailuresPreserveDatabaseAndPreviousRevision()=runBlocking {
        val before=r.snapshot()
        val dir=File(ctx.cacheDir,"stage-"+uid()).apply{mkdirs()}
        val bytes="备份附件 · 用于检测".utf()
        val media=r.files.put(bytes.inputStream(),"样本.txt","text/plain")
        val b=dataFixture(media)
        val k=Archive.derive("Portable-21-Food")
        try{
            val data=ByteArrayOutputStream().also{Archive.save(it,b,r.files,k)}.toByteArray()
            val future=data.copyOf().apply{this[8]=120}
            val wrongVersion=runCatching{Archive.read(future.inputStream(),r.files,null,existing=k)}.exceptionOrNull()
            assertTrue(explain(wrongVersion!!).contains("升级"))
            val full=object: File(dir,"no_space"){override fun getUsableSpace():Long=16}
            val noRoom=runCatching{Archive.read(data.inputStream(),r.files,full,existing=k)}.exceptionOrNull()
            assertTrue(explain(noRoom!!).contains("空间不足"))
            val recovered=Archive.read(data.inputStream(),r.files,dir,existing=k).first
            val local=r.commit{it.copy(notes=it.notes+Note(body="校验时手机又记了一笔"))}
            val stale=runCatching{r.replace(recovered,dir,before)}.exceptionOrNull()
            assertNotNull(stale)
            assertEquals(local,r.reloadForTest())
            val missing=MediaRef("d".repeat(64),"尚未下载的附件","image/png",330)
            val incomplete=recovered.copy(resources=listOf(Resource(file=missing)))
            assertNotNull(runCatching{r.replace(incomplete,dir,local)}.exceptionOrNull())
            assertEquals(local,r.reloadForTest())
            assertEquals(local,r.snapshot())
            expectError{Archive.save(ByteArrayOutputStream(),incomplete,r.files,k)}
        }finally{
            r.commit{before}
            k.close()
            dir.deleteRecursively()
        }
        assertEquals(before,r.reloadForTest())
    }
    @Test fun foodSheetsKeepWholeMeals() {
        val b=Book(meals=listOf(
            Meal("p",minute=540,note="先拍一下",items=emptyList()),
            Meal("m",minute=640,items=listOf(Portion("苹果",130.0,52.0),Portion("酸奶",1.0,330.0,2,true)),note="第一行，备注\n第二行")))
        val out=ByteArrayOutputStream()
        Exchange.writeTable(out,b,Sheet.MEAL)
        val dir=File(ctx.cacheDir,"stage-"+uid()).apply{mkdirs()}
        try{
            val text=out.toByteArray().toString(Charsets.UTF_8)
            val good=Exchange.preview(text.byteInputStream(),Sheet.MEAL,Book(),r.files,dir)
            assertEquals(2,good.count)
            assertEquals(b.meals,good.after.meals)
            val bad=Exchange.preview(text.replace("酸奶","").byteInputStream(),Sheet.MEAL,Book(),r.files,dir)
            assertEquals(1,bad.errorsTotal)
            assertEquals("p",bad.after.meals.single().id)
        }finally{dir.deleteRecursively()}
    }
    @Test fun protectInvalidRecords(){
        val bad=listOf(Book(tasks=listOf(Task(title="bad",day="2026-02-31"))),
            Book(tasks=listOf(Task(id="x",title="a"),Task(id="x",title="b"))),
            Book(words=listOf(Word(text="test",level=7))),
            Book(diary=listOf(Entry(files=listOf(MediaRef("../../foo","hi","photo",2))))),
            Book(weigh=listOf(Weigh("2026-12-01",-1.0))),
            Book(meals=listOf(Meal(day="2010-12-01",items=listOf(Portion("苹果",100.0,-100.0))))),
            Book(meals=listOf(Meal(day="2010-12-01",period=4,note="hello"))),
            Book(pet=Pet(scene=-1)),Book(pet=Pet(scene=places.size)),Book(pet=Pet(plots=emptyList())),
            Book(pet=Pet(town=Town(stamps=setOf(places.size)))),
            Book(pet=Pet(town=Town(bond=List(6){101}))),
            Book(pet=Pet(town=Town(buddy=locals.size))),
            Book(pet=Pet(town=Town(walks=mapOf("0/1" to 0)))),
            Book(pet=Pet(town=Town(orders=listOf(0,1,1)))),
            Book(config=Preferences(lightMode=4)))
        for(scene in places.indices)Archive.validate(Book(pet=Pet().visit(scene)))
        bad.forEach{expectError{Archive.validate(it)}}
    }
}

