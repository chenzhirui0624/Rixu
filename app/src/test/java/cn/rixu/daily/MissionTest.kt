package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import java.time.*
import kotlinx.serialization.json.*

class MissionTest{
    private val time=LocalDateTime.of(2031,12,30,18,15)
    private val day=time.toLocalDate()
    private val existing=Task(title="复核报告",minute=600,duration=40,day=day.toString())
    private val other=Task(title="跟进",day=day.toString(),minute=720,done=true)
    private val book=Book(tasks=listOf(existing,other,Task(day=day.toString(),title="隐私",source="entry"),
        Task(title="重复项",day=day.toString(),repeat="D")))
    private val files=listOf(OfficeFile("not-provided","报告_2025-06-01.docx",506),OfficeFile("hidden","数据.csv",140))
    private fun env(q:String="试试",copy:Book=book)=MissionInput(
        ReviewedWork(q,listOf(WorkExcerpt("f1",files[0].name,"原文\n财务数据摘要"),WorkExcerpt("f2",files[1].name,"列1\t列2\n分类\t2\n小计\t4"))),
        files,copy.forAssistant(AgendaSpan.WEEK,day),clock=time)
    private fun plan(q:String)=localMission(env(q)).steps
    private fun refused(action:()->Any){val result=runCatching{action()};assertTrue(result.toString(),result.exceptionOrNull() is UserIssue)}
    @Test fun commonChineseDatesAcrossYearAndActualTimes(){
        val first=plan("明早九点提醒我交材料，然后开始二十五分钟专注")
        assertEquals(listOf(Move.TODO,Move.FOCUS),first.map{it.move})
        assertEquals("交材料",first[0].title);assertEquals(25,first[1].minutes)
        assertEquals("2031-12-31",first[0].date);assertEquals("09:00",first[0].time);assertEquals("alert",first[0].option)
        val after=plan("后天下午三点半提醒我发邮件").single()
        assertEquals(Move.TODO,after.move);assertEquals("2032-01-01",after.date)
        assertEquals("15:30",after.time);assertEquals("发邮件",after.title)
        assertEquals("09:15",plan("下周四上午九点一刻提醒我开会").single().time)
        assertEquals("2032-01-08",plan("下周四上午九点一刻提醒我开会").single().date)
        assertEquals(60,plan("开启一小时专注").single().minutes)
        assertEquals("20:00",plan("明晚八点提醒我读书").single().time)
        assertEquals(2,plan("明早九点提醒我核对材料，然后添加明天下午三点的待办准备周会").size)
        assertEquals("准备周会",plan("明早九点提醒我核对材料，然后添加明天下午三点的待办准备周会")[1].title)
        assertEquals("2032-01-01",plan("2032年1月1日早上九点提醒我出门").single().date)
        assertEquals("2032-02-29",plan("2032-02-29上午九点提醒我交表").single().date)
        assertEquals("18:45",plan("半小时后提醒我收快递").single().time)
        assertEquals("19:05",plan("五十分钟后提醒我喝水").single().time)
        assertEquals("09:35",plan("明天九点三十五分提醒我吃早餐").single().time)
        refused{plan("提醒我明天25:18发言")}
        refused{plan("提醒我吃饭")}
        refused{plan("2031年2月30日八点提醒我出门")}
        refused{plan("清空文件然后帮我做工作周报")}
    }
    @Test fun libraryOfOfflineRecipesMapsToWhitelistedActions(){
        assertEquals(listOf(Move.GROUP,Move.INVENTORY),plan("按月份整理所选文件，再做一份 Excel 文件清单").map{it.move})
        assertEquals(listOf(Move.REPORT,Move.REPORT),plan("用待办做一份工作周报，再写一份 Excel 待办清单").map{it.move})
        assertEquals("xlsx",plan("再写一份 Excel 待办清单").first().format)
        assertEquals(listOf(Move.MERGE,Move.STATS,Move.ZIP),plan("合并表格并去重，然后分列统计，再打包原文件").map{it.move})
        val trip=plan("明天十点日历事件参加交流会，然后用地图搜索国家图书馆")
        assertEquals(listOf(Move.CALENDAR,Move.MAP),trip.map{it.move})
        assertEquals("参加交流会",trip[0].title);assertEquals("国家图书馆",trip[1].title)
        assertEquals(Move.OPEN,plan("打开计算器").first().move)
        assertEquals(Move.PAGE,plan("打开算式便笺").first().move)
        assertEquals(Move.SETTINGS,plan("打开无线网络设置").first().move)
        assertEquals(Move.PAGE,plan("打开英语").first().move)
        assertEquals(15,plan("十五分钟倒计时").first().minutes)
        assertEquals("讨论会",plan("起草邮件：讨论会，正文：下午好。").first().title)
        val e=env();val groups=e.copies(step(Move.GROUP,option="month"))
        assertEquals("2025-06",groups.first().dir);assertEquals("日期未知",groups.last().dir)
        assertFalse(e.indexTable().contains("hidden"));assertTrue(e.indexTable().contains("506"))
    }
    @Test fun writeAndUndoAreGuardedAgainstEdits(){
        val e=env()
        val spec=step(Move.TODO,"行测",day="2032-01-01",time="12:00")
        val (saved,receipt)=book.deskChange(spec,e)
        assertTrue(receipt.present(saved));assertEquals(book,receipt.rollback(saved))
        refused{saved.deskChange(spec,e)}
        refused{receipt.rollback(saved.putTask(receipt.task!!.copy(title="后来修改")))}
        val mark=plan("把复核报告标记为完成").single()
        val (done,just)=book.deskChange(mark,e)
        assertTrue(done.tasks.first().done)
        assertEquals(book,just.rollback(done));refused{done.deskChange(mark,e)}
        val move=plan("把复核报告移到明天下午三点").single()
        val changed=book.deskChange(move,e).first.tasks.first()
        assertEquals(900,changed.minute);assertEquals(existing.id,changed.id)
        assertFalse(e.tasks.any{it.task.title=="隐私"})
        val loop=e.tasks.first{it.task.title=="重复项"}
        refused{book.deskChange(step(Move.DONE,target=loop.ref),e)}
        refused{book.deskChange(step(Move.DONE,target="a501"),e)}
        val n=step(Move.NOTE,"主题","备忘内容")
        val (noteBook,note)=book.deskChange(n,e)
        assertEquals(book,note.rollback(noteBook))
        val focus=step(Move.FOCUS,minutes=25)
        val (running,go)=book.deskChange(focus,e)
        assertNotNull(running.activeFocus())
        assertEquals(book,go.rollback(running))
        refused{running.deskChange(focus,e)}
    }
    @Test fun limitedToolsDoNotExposeActualLocations(){
        val e=env()
        val results=e.probe("search_material",buildJsonObject{put("keyword","摘要")})
        assertTrue("财务" in results)
        assertFalse("not-provided" in results||"hidden" in results)
        assertTrue("6" in e.probe("table_stats",buildJsonObject{put("id","f2")}))
        assertTrue("10:40" in e.probe("find_slot",buildJsonObject{
            put("date",day.toString());put("time","09:50");put("minutes",17)
        }))
        assertEquals("2.5",DeskMath("(2+3)×50%").result())
        assertEquals("-2",DeskMath("1 - 6 ÷ 2").result())
        refused{DeskMath("1 ÷ 0").result()}
        refused{DeskMath("http://localhost").result()}
        refused{e.probe("read_material",buildJsonObject{put("id","../other")})}
        refused{e.probe("delete",buildJsonObject{})}
        refused{ActionSpec("execute").checked(e)}
        refused{step(Move.MAIL,"x",target="abc#\r\nother@example.org").checked(e)}
        refused{step(Move.DIAL,target="*#1#").checked(e)}
        refused{step(Move.SETTINGS,"unknown").checked(e)}
        refused{step(Move.PAGE,"officeApi").checked(e)}
        refused{step(Move.GROUP,option="../other").checked(e)}
        refused{MissionReply("x",List(21){step(Move.TODO,"t"+it)}).checked(e)}
        refused{MissionReply("x",listOf(step(Move.TODO,"重复"),step(Move.TODO,"重复"))).checked(e)}
    }
}
