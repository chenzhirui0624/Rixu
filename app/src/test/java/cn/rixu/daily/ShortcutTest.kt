package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test

class ShortcutTest {
    @Test fun destinationFormatWins(){
        val cases=listOf(
            "把 PDF 转成 Word" to OfficeType.DOC,"请将 PPTX 转 Word" to OfficeType.DOC,
            "把 Word 转为可编辑的 PPT" to OfficeType.PPT,"Excel 转 CSV" to OfficeType.CSV,
            "Word -> PDF" to OfficeType.PDF,"演示文稿转为 Markdown" to OfficeType.MD,
            "PDF 转成一份可编辑的 PPT" to OfficeType.PPT,"csv转excel" to OfficeType.XLS,
            "把调研统计报告.pdf另存为纯文本" to OfficeType.TXT,"PPT→docx" to OfficeType.DOC,
            "将 Markdown 排成 Word 文档" to OfficeType.DOC
        )
        cases.forEach{(q,t)->assertEquals(q,t,inferFormat(q));assertEquals(q,WorkKind.TEXT,inferWork(q))}
    }
    @Test fun namedActionsRemainDistinct(){
        assertEquals(WorkKind.COPY,inferWork("复制 Word 文件"))
        assertEquals(WorkKind.UNIQUE,inferWork("合并 Excel 去重并另存为 CSV"))
        assertEquals(WorkKind.ACTION,inferWork("从 PDF 提取待办"))
        assertEquals(WorkKind.STATS,inferWork("统计一下 Excel 的工时"))
        assertEquals(WorkKind.SORT,inferWork("把文件分类"))
        assertEquals(WorkKind.DRAFT,inferWork("新建一份 PPT"))
        assertEquals(OfficeType.PPT,inferFormat("新建一份 PPT"))
        assertEquals(OfficeType.DOC,inferFormat("准备一份文稿"))
    }
    @Test fun keepDefaultUnlessUserSpecifiesOutput(){
        assertEquals(OfficeType.XLS,explicitOutput("合并两份 CSV",OfficeType.XLS))
        assertEquals(OfficeType.CSV,explicitOutput("合并 Excel 去重并另存为 CSV",OfficeType.XLS))
        assertEquals(OfficeType.PPT,explicitOutput("从 Word 提取要点转成 PPT",OfficeType.DOC))
        assertEquals(OfficeType.XLS,explicitOutput("将 CSV 的数据统计后导出为 Excel",OfficeType.DOC))
    }
    @Test fun noCompletedTodos(){
        val doc="# 会议事项\n这里是说明。\n- [ ] 周二复核数据\n- [x] 已交文稿\n☑ 审批\n已完成：发送报告\n[ ] 约访\n- 约访\n☐ 上交回执"
        assertEquals(listOf("周二复核数据","约访","上交回执"),noteActions(doc))
        assertTrue(noteActions("记录\n- [X] 发邮件\n- [x] 交回执").isEmpty())
        assertEquals(listOf("发送会议邀请","整理上次访谈的记录"),noteActions("这是一段试用记录。\n- 发送会议邀请\n- 整理上次访谈的记录"))
    }
}

