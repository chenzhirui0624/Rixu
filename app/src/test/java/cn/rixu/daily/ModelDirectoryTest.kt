package cn.rixu.daily

import org.junit.Test
import org.junit.Assert.*
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.*
import kotlinx.serialization.json.*

class ModelDirectoryTest{
    private val one=Provider(label="一号",key="test-value-001",root="https://first.example/v1",model="m1")
    private val two=Provider(label="二号",key="test-value-002",root="https://second.example/v1",model="m2",images=true)
    private val text=Purpose.entries.filterNot{it.vision}.toSet()
    @Test fun rootAndPinAndDelete(){
        val a=ModelDirectory().update(one,true,text)
        assertNull(a.resolve(Purpose.PHOTO))
        for(s in text)assertEquals(one.root,a.resolve(s)?.base)
        val b=a.choose(Purpose.QUIZ,Assignment(one.id,model="fast"))
        val c=b.update(two,true,setOf(Purpose.PHOTO))
        assertEquals(two.model,c.resolve(Purpose.PHOTO)?.model)
        assertEquals("fast",c.resolve(Purpose.QUIZ)?.model)
        assertEquals(b.resolve(Purpose.QUIZ),c.resolve(Purpose.QUIZ))
        for(use in text-Purpose.QUIZ){
            assertNotEquals(c.resolve(use)!!.session,a.resolve(use)!!.session)
            assertEquals(two.root,c.resolve(use)!!.base)
        }
        val d=c.remove(one.id)
        assertNull(d.resolve(Purpose.QUIZ))
        assertEquals(c.resolve(Purpose.ESSAY),d.resolve(Purpose.ESSAY))
        val e=d.remove(two.id)
        assertTrue(Purpose.entries.all{e.resolve(it)==null})
        assertTrue(e.items.isEmpty())
        assertFalse(e.toString().contains(two.key)||two.toString().contains(two.key))
    }
    @Test fun legacyMergesWithoutReusingChat(){
        val old=ApiLink(one.root+"/chat/completions",one.model,one.key,true,history=true)
        val photo=old.copy(base=one.root,session=uid(),enabled=false)
        val work=old.copy(base=two.root,model=two.model,tools=false,session=uid())
        val saved=ModelDirectory.migrate(mapOf(Purpose.CHAT to old,Purpose.PHOTO to photo,Purpose.WORK to work))
        val d=codec.decodeFromString<ModelDirectory>(codec.encodeToString(saved)).checked()
        assertEquals(2,d.items.size);assertEquals(old.checked().copy(tools=false),d.resolve(Purpose.CHAT))
        assertNull(d.resolve(Purpose.QUIZ));assertNull(d.resolve(Purpose.ESSAY))
        assertNull(d.resolve(Purpose.PHOTO));assertTrue(d.chosen(Purpose.PHOTO)!!.images)
        assertFalse(d.resolve(Purpose.WORK)!!.tools);assertFalse(d.resolve(Purpose.WORK)!!.history)
        val next=d.update(d.chosen(Purpose.CHAT)!!.copy(key=two.key),false)
        assertNotEquals(old.session,next.resolve(Purpose.CHAT)?.session)
        assertEquals(d.resolve(Purpose.WORK)!!.session,next.resolve(Purpose.WORK)!!.session)
    }
    @Test fun routingRejectsAccidentalPhotoAndStaleModel(){
        val a=ModelDirectory().update(one,true,text)
        fun refuses(block:()->Any){assertTrue(runCatching{block()}.exceptionOrNull() is UserIssue)}
        refuses{a.choose(Purpose.PHOTO,Assignment(one.id))}
        refuses{a.choose(Purpose.QUIZ,Assignment(two.id))}
        refuses{a.choose(Purpose.ESSAY,Assignment(model="bad"))}
        refuses{a.update(two.copy(key=one.key,model=one.key),false)}
        refuses{a.update(two.copy(root="http://example.org"),false)}
        refuses{a.checked().copy(items=listOf(one,one)).checked()}
        assertNotEquals(a.resolve(Purpose.CHAT)!!.session,a.choose(Purpose.CHAT,Assignment(history=true)).resolve(Purpose.CHAT)!!.session)
    }
    @Test fun tutoringContextIsExplicit(){
        val w=Writing("w","主题","总结",15,300,"概括","要点A 要点B".split(" "),listOf("甲","乙"),"示例")
        val t=w.teach("此处是私人答案")
        val turns=(0..6).map{LessonTurn("第$it 问","答"+it+"答".repeat(3800))}
        val raw=t.messages(false,turns,"继续").toString()
        assertTrue("第4 问" in raw&&"第6 问" in raw&&"第3 问" !in raw)
        assertFalse(t.draft in raw)
        assertTrue(t.draft in t.messages(true,emptyList(),"点评").toString())
        assertTrue(raw.length<9000)
        val q=QuizItem("g","资料分析","同比","哪个为真",choiceLetters,2,"解析","陷阱","",codec.encodeToString(Visual(type="data",title="表格数据")),"事实")
        assertTrue(q.teach(1).text.contains("表格数据"))
        assertTrue(q.teach(1).text.contains("我的选择 B"))
        assertFalse(q.teach(1).toMaterial(false,null).contains("我的选择 B"))
        assertTrue(q.teach(1).toMaterial(true,null).contains("我的选择 B"))
        assertTrue(q.teach(1).text.contains("参考答案 C"))
        assertFalse(q.teach().text.contains("我的选择 B"))
    }
}
