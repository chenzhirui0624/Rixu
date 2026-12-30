package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test

class StepOutputTest{
    private val names=listOf("east.csv","west.xlsx")
    private fun withFiles(prompt:String)=MissionInput(ReviewedWork(prompt,names.mapIndexed{i,n->WorkExcerpt("f"+(i+1),n,"")}),
        names.map{OfficeFile("fixture/$it",it)})
    private fun plan(q:String)=localMission(withFiles(q)).steps
    private val mixed=listOf(
        step(Move.NOTE,"记录","示例"),
        step(Move.DOCUMENT,"表一","地区\t值\n甲\t2",format="xlsx"),
        step(Move.STATS,"结果",format="xlsx").copy(fromSteps=listOf(2)),
        step(Move.ZIP,"打包").copy(fromSteps=listOf(2,3)))
    private fun reject(block:()->Any){
        val r=runCatching{block()}
        assertTrue(r.toString(),r.exceptionOrNull() is UserIssue)
    }
    @Test fun sourcesAreLocalIndicesNotArbitraryFiles(){
        val seq=plan("合并表格并去重，然后分列统计，再打包所有成品")
        assertEquals(listOf(Move.MERGE,Move.STATS,Move.ZIP),seq.map{it.move})
        assertEquals(listOf(emptyList(),listOf(1),listOf(1,2)),seq.map{it.fromSteps})
        assertTrue(seq.last().describe(withFiles("test")).contains("第 1、2 步"))
        assertTrue(plan("合并表格，再统计原表，再打包原文件").all{it.fromSteps.isEmpty()})
        assertEquals(listOf(1),plan("合并表格，然后把第1步的文件转成PDF").last().fromSteps)
        assertEquals(listOf(2),plan("合并表格，然后分列统计，然后打包上一步成品").last().fromSteps)
        assertEquals(listOf(1,2),plan("合并表格，然后分列统计，然后打包第1、2步的结果").last().fromSteps)
        reject{plan("打包第1步文件")}
        reject{plan("合并表格，然后统计第3步的文件")}
        reject{plan("按月整理文件，然后打包上一步的文件")}
        reject{plan("创建待办准备面试，然后打包上一步")}
        for(v in listOf(listOf(1,1),listOf(0),listOf(2),listOf(20),listOf(-1))){
            reject{listOf(mixed[1],mixed.last().copy(fromSteps=v)).checkLinks()}
        }
        reject{listOf(mixed[1],step(Move.SHARE,"","abc").copy(fromSteps=listOf(1))).checkLinks()}
        reject{listOf(step(Move.DOCUMENT,"word","Hi",format="docx"),step(Move.STATS).copy(fromSteps=listOf(1))).checkLinks()}
    }
    @Test fun preserveLinksOnReorderRemovalAndBackup(){
        val empty=MissionInput(ReviewedWork("处理",emptyList()))
        val plan=MissionReply(steps=mixed).checked(empty)
        val run=MissionRun(input=empty,cfg=null)
        run.stage=RunStage.REVIEW;run.steps.addAll(plan.steps.map(::WorkStep))
        reject{run.reorder(listOf(0,2,1,3))}
        reject{run.reorder(listOf(0,2,3))}
        assertEquals(mixed,run.steps.map{it.spec})
        assertNotNull(run.sourceConflict(listOf(run.steps.last())))
        assertNull(run.sourceConflict(run.steps.toList()))
        run.steps[0].enabled=false
        val picks=run.flowSpecs()
        assertEquals(listOf(1,2),picks.last().fromSteps)
        run.reorder(listOf(1,0,2,3))
        assertEquals(listOf(1,3),run.steps.last().spec.fromSteps)
        assertEquals(listOf(1),run.steps[2].spec.fromSteps)
        run.reorder(listOf(0,2,3))
        assertEquals(picks,run.steps.map{it.spec})
        val flow=run.saveAs("自动检查",run.flowSpecs(),true)
        assertFalse(flow.fileSteps())
        assertTrue(flow.validFlow())
        val recovered=codec.decodeFromString<WorkFlow>(codec.encodeToString(WorkFlow.serializer(),flow))
        assertEquals(flow,recovered)
        assertEquals(picks,recovered.expand(empty,empty.day,"","").steps)
        assertFalse(flow.copy(steps=picks.drop(1)).validFlow())
        run.steps[0].enabled=false
        assertTrue(run.flowSpecs().isEmpty())
        assertNotNull(run.sourceConflict(run.steps.filter{it.actionable}))
    }
}
