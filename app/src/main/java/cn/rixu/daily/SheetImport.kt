package cn.rixu.daily

import java.io.*
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.serialization.*

internal val sheetLabels=listOf("行测","申论","英语")
internal val sheetHeaders=listOf(
    listOf("科目","考点","题目","A","B","C","D","答案","解析","易错点","出处","材料"),
    listOf("标题","类型","分钟","字数","要求","材料","核对要点","参考答案"),
    listOf("英文","中文","用法","主题")
)
internal fun sheetTemplate(kind:Int):String{
    val example=when(kind){
        EXERCISE->listOf("数量关系","平均数","两个工作日每天平均接待多少人？","22","23","24","25","B",
            "总人数为 46，除以 2 得 23。","计算平均数要除以天数。","自编","周四接待 18 人，周五接待 28 人。")
        WRITING->listOf("借书的最后一公里","提出对策","12","150","结合材料，为街道提出两条建议。",
            "居民下班时书屋已关闭。||书柜在二楼，楼梯狭窄。","时间安排契合需求||考虑上下楼不便人群",
            "一、设置每周两次延时开放时段，提前公告并轮流值守。二、在一层设借还点，提供预约取书和大字版指引。")
        else->listOf("Could you share the minutes after the meeting?","开完会能把会议纪要发给我吗？","minutes 在这里指会议纪要。","会后跟进")
    }
    return "\uFEFF"+listOf(sheetHeaders[kind],example).joinToString("\r\n",postfix="\r\n"){row->
        row.joinToString(","){"\""+it.replace("\"","\"\"")+"\""}
    }
}
internal data class SheetPreview(val deck:PersonalSheet?,val skipped:Map<String,Int>,val examples:List<String>,val docs:Int,val first:String){
    val rejected get()=skipped.values.sum()
}
private const val IMPORT_MAX=20000
private const val IMPORT_STREAM_MAX=224L*1024*1024
private const val IMAGE="依赖图片或图表"
private const val ANSWER="答案不唯一或缺失"
private const val OPTIONS="缺题干或四个不同选项"
private const val SIZE="单题内容过长"
private const val LAYOUT="栏位或格式不符"
private val imageToken=Regex("""!\[|!\[\[|(?i)<\s*(?:img|svg|image|object|iframe|picture|table|canvas|math)\b|\[\s*(?:图|图片|表格|img)\s*\d*\s*]|(?:\.(?:png|gif|svg|webp|jpeg|jpg)\b)|\[公式]|<图>|【图片】""")
private val formatToken=Regex("""(?i)<\s*script\b|\\(?:begin\{|includegraphics)""")
private val choiceLine=Regex("""^\s*(?:[-+*]\s*)?(?:\*\*)?([A-D])(?:\*\*)?\s*[.、．:：]\s*(.*)$""")
private val answerLine=Regex("""^\s*(?:参考|正确)?答案\s*(?:为)?\s*[：:]\s*(.*)$""")
private val heading=Regex("""^#{2,5}\s*第\s*(\d+)\s*题(.*)$""")
private val shared=Regex("""^#{2,5}\s*(?:给定|阅读)?材料\s*\d*.*$""")
private val meta=Regex("""^模块\s*[:：]\s*["']?([^"']+)""")
private val removeTags=Regex("""(?i)</?(?:p|br|strong|sup|em|b|span|i|sub)\s*/?>""")
private val isBreak=Regex("""(?i)<(?:br\s*/?|/p)>""")
private fun String.unstyle():String{
    return replace("<sup>","^(").replace("</sup>",")").replace("<sub>","_(").replace("</sub>",")").replace(isBreak,"\n").replace(removeTags,"").replace("&nbsp;"," ").replace("&amp;","&")
        .replace("&lt;","<").replace("&gt;",">").replace("**","").trim()
}
private fun String.unsupported():Boolean=imageToken.containsMatchIn(this)||formatToken.containsMatchIn(this)
private fun String.sections():List<String> = if(startsWith("["))runCatching{codec.decodeFromString<List<String>>(this)}.getOrNull()
    ?.map{it.trim()}?.filter{it!=""}?:emptyList() else split("||").map{it.trim()}.filter{it!=""}
private fun isoFingerprint(kind:Int,parts:List<MediaRef>):String{
    val sum=MessageDigest.getInstance("SHA-256")
    sum.update(kind.toByte())
    parts.forEach{sum.update(it.sha.utf())}
    return "own"+sum.digest().hex().take(24)
}
internal fun PersonalSheet.authentic()=id==isoFingerprint(kind,parts)
internal fun personalBlockValid(kind:Int,rows:List<List<String>>,count:Int):Boolean{
    if(rows.size!=count||count !in 1..PERSONAL_CHUNK)return false
    return rows.all{row->
        if(row.any{it.length>32000||it.contains('\u0000')}||row.sumOf{it.length}>36500)return@all false
        runCatching{
            when(kind){
                EXERCISE->row.size==13&&row[10]==""&&row[12].length in 1..64&&row.take(12).asQuiz("row",row[12]).let{
                    it.prompt.length<=8000&&it.answers.all{choice->choice.length<=1400}&&it.topic.length<=120&&it.explanation.isNotBlank()
                }
                WRITING->row.size==8&&row.asWriting("row").let{
                    it.title.isNotBlank()&&it.title.length<=160&&it.type.length in 1..60&&it.mins in 1..360&&it.limit in 10..4000&&
                        it.prompt.isNotBlank()&&it.criteria.size in 1..50&&it.reading.size in 1..48&&it.criteria.all{p->p.isNotBlank()}&&it.reading.all{p->p.isNotBlank()}
                }
                SENTENCE->row.size==4&&row[0].length in 1..850&&row[1].length in 1..1300&&row[2].length<=2500&&row[3].length in 1..60&&
                    row[0].any{it in 'a'..'z'||it in 'A'..'Z'}&&row[1].isNotBlank()
                else->false
            }
        }.getOrDefault(false)
    }
}

/** Rows are streamed, never extracted to a path supplied by the archive. */
internal class SheetImport(private val kind:Int, private val store:(ByteArray,Int)->MediaRef){
    private val pending=ArrayList<List<String>>(PERSONAL_CHUNK)
    private val seen=HashSet<String>()
    private val parts=ArrayList<MediaRef>()
    private val skipped=linkedMapOf<String,Int>()
    private val examples=mutableListOf<String>()
    private val categories=linkedSetOf<String>()
    private var accepted=0
    private var first=""
    private var document=""
    private var index=0
    private var total=0L
    private var entries=0
    private var docs=0
    private val sources=mutableListOf<String>()
    private fun skip(reason:String){
        skipped[reason]=1+(skipped[reason]?:0)
        if(examples.size<6)examples+=document.takeLast(40)+" · 第 $index 条 · "+reason
    }
    private fun flush(){
        if(pending.isEmpty())return
        val raw=codec.encodeToString(pending.toList()).utf()
        need(raw.size<=PERSONAL_BYTES,"这组题的文本太长，请将材料缩短再导入")
        parts+=store(raw,parts.size)
        pending.clear()
    }
    private fun accept(row:List<String>,key:String,label:String,prompt:String){
        need(accepted<IMPORT_MAX,"一批最多导入 20,000 条，请分批选择文件")
        if(!personalBlockValid(kind,listOf(row),1))return skip(LAYOUT)
        if(!seen.add(key.utf().sha().take(28)))return skip("同批重复")
        pending+=row
        if(first=="")first=prompt.take(170)
        if(categories.size<3)categories+=label
        ++accepted
        if(pending.size==PERSONAL_CHUNK)flush()
    }
    private fun fact(cols:List<String>){
        val topic=cols[1].ifBlank{"自备练习"};val lead=cols[2]
        val label=cols[0].ifBlank{"自备题库"}
        val options=cols.subList(3,7)
        val answer=choiceLetters.indexOf(cols[7].uppercase())
        if(cols.any{it.unsupported()}||lead.contains("如下图")||lead.contains("下图所示"))return skip(IMAGE)
        if(answer<0)return skip(ANSWER)
        if(lead==""||options.distinct().size!=4||options.any{it==""})return skip(OPTIONS)
        if(cols.sumOf{it.length}>35500||lead.length>8000||options.any{it.length>1400})return skip(SIZE)
        val row=listOf(topic,lead)+options+listOf(answer.toString(),cols[8].ifBlank{"原文件只提供了答案，未附解析。"},
            cols[9],cols[10].ifBlank{"自备题库"},"",cols[11],label)
        accept(row,listOf(lead,options.joinToString("\u0001"),cols[11]).joinToString("\u0002"),label,lead)
    }
    private fun table(input:List<String>){
        ++index
        val cols=input.map{it.trim()}
        if(cols.all{it==""})return
        if(index==1&&cols.take(2)==sheetHeaders[kind].take(2))return
        if(cols.sumOf{it.length}>36500)return skip(SIZE)
        if(cols.any{it.unsupported()})return skip(IMAGE)
        when(kind){
            EXERCISE->if(cols.size in 8..12)fact(cols+List(12-cols.size){""})else skip(LAYOUT)
            WRITING->{
                if(cols.size !in 7..8)return skip(LAYOUT)
                val items=cols[5].sections();val rubric=cols[6].sections()
                val row=cols.take(5)+listOf(codec.encodeToString(items),codec.encodeToString(rubric),cols.getOrNull(7).orEmpty())
                accept(row,cols[4]+"\u0001"+row[5],row[1],row[0]+" · "+row[4])
            }
            SENTENCE->{
                if(cols.size !in 2..4)return skip(LAYOUT)
                val area=cols.getOrNull(3)?.ifBlank{null}?:"自备句库"
                accept(listOf(cols[0],cols[1],cols.getOrNull(2).orEmpty(),area),cols[0].lowercase(),area,cols[0]+"\n"+cols[1])
            }
        }
    }
    private class Mark(val n:Int,val topic:String){
        val lead=StringBuilder()
        val answers=Array(4){StringBuilder()}
        val marked=mutableListOf<Int>()
        var official=""
        var ambiguous=false
        val explanation=StringBuilder()
        var explaining=false
        var last=-1
        var badImage=false
        var oversized=false
        var bytes=0
        fun push(raw:String){
            bytes+=raw.length+1
            if(bytes>40000){oversized=true;return}
            val line=raw.unstyle().removePrefix("> ").trim()
            if(line==""||line=="---")return
            if(raw.unsupported())badImage=true
            val answer=answerLine.matchEntire(line)?.groupValues?.get(1)
            if(answer!=null){
                val value=answer.trim().uppercase()
                if(official.isNotEmpty()&&value!=official)ambiguous=true
                official=value
            }else if(line.startsWith("官方解析")||line.startsWith("解析")||line.startsWith("答案解析")||line.startsWith("参考解析")){
                explaining=true
                explanation.appendLine(line.substringAfter('：',line.substringAfter(':',"")))
            }else if(explaining)explanation.appendLine(line)
            else{
                val m=choiceLine.matchEntire(raw)?:choiceLine.matchEntire(line)
                if(m!=null){
                    val k=m.groupValues[1].first()-'A'
                    if(answers[k].isNotEmpty())ambiguous=true
                    last=k
                    val option=m.groupValues[2].unstyle()
                    if("✅" in option)marked+=k
                    answers[k].appendLine(option.replace("✅","").trim())
                }else if(last>=0)answers[last].appendLine(line)
                else lead.appendLine(line)
            }
        }
    }
    private fun markdown(reader:BufferedReader){
        var area="自备题库"
        var question:Mark?=null
        var material:StringBuilder?=null
        var reading=false
        var large=false
        var image=false
        var found=0
        fun finish(){
            val q=question?:return
            index=q.n
            question=null
            val answer=q.official.ifEmpty{q.marked.singleOrNull()?.let{choiceLetters[it]}.orEmpty()}
            when{
                image||q.badImage->skip(IMAGE)
                large||q.oversized->skip(SIZE)
                q.ambiguous||q.marked.size>1||q.marked.singleOrNull()?.let{choiceLetters[it]!=answer}==true->skip(ANSWER)
                else->fact(listOf(area,q.topic,q.lead.toString().trim())+q.answers.map{it.toString().trim()}+
                    listOf(answer,q.explanation.toString().trim(),"",document.take(165)+" · 第 $index 题",material?.toString()?.trim().orEmpty()))
            }
        }
        while(true){
            val line=reader.readLine()?.trim()?:break
            if(line=="")continue
            val h=if(line.startsWith("#"))heading.matchEntire(line)else null
            when{
                h!=null->{
                    finish()
                    reading=false
                    ++found
                    val topic=h.groupValues[2].replace("<sub>","").replace("</sub>","").unstyle().substringAfterLast("·").trim().ifEmpty{area}
                    question=Mark(h.groupValues[1].toIntOrNull()?:found,topic.take(120))
                }
                shared.matches(line)->{
                    finish()
                    material=StringBuilder()
                    reading=true;large=false;image=false
                    line.substringAfter('：',"").takeIf{it.isNotEmpty()}?.let{material.appendLine(it)}
                }
                question!=null->question!!.push(line)
                reading->{
                    if(line!="---"){
                        if(line.unsupported())image=true
                        if(material!!.length+line.length<=21000)material.appendLine(line.unstyle().removePrefix("> "))else large=true
                    }
                }
                else->meta.find(line)?.groupValues?.get(1)?.let{area=it.trim().take(64)}
            }
        }
        finish()
        if(found==0)skip("未识别到单选题")
    }
    private fun delimited(reader:BufferedReader,separator:Char){
        var row=mutableListOf<String>()
        val field=StringBuilder()
        var quoted=false;var previous=false;var pendingCR=false;var length=0
        fun finish(){
            need(row.size<72,"表格的列数过多，请选用对应模板")
            row+=field.toString();field.setLength(0)
        }
        fun emit(){
            finish()
            table(row)
            row=mutableListOf();length=0
        }
        while(true){
            val n=reader.read();if(n<0)break
            val c=n.toChar()
            need(++length<=120000,"表格单行过长，请检查引号或拆分长材料")
            if(pendingCR&&c=='\n'){pendingCR=false;continue}
            pendingCR=false
            if(quoted){
                if(c=='"'){quoted=false;previous=true}else field.append(c)
            }else if(previous&&c=='"'){
                quoted=true;previous=false;field.append(c)
            }else{
                need(!previous||c==separator||c=='\n'||c=='\r'||c.isWhitespace(),"表格引号不完整，请检查第 ${index+1} 行")
                if(previous&&c!=separator&&c!='\n'&&c!='\r')continue
                previous=false
                when(c){
                    '"'->if(field.isEmpty())quoted=true else field.append(c)
                    separator->finish()
                    '\n','\r'->{emit();pendingCR=c=='\r'}
                    else->field.append(c)
                }
            }
        }
        need(!quoted,"表格存在未闭合的引号，请检查第 ${index+1} 行")
        if(row.isNotEmpty()||field.isNotEmpty()||previous)emit()
    }
    private inner class Capped(input:InputStream,val allowed:Long):FilterInputStream(input){
        private var read=0L
        private fun count(n:Int):Int{
            if(n>0){
                read+=n;total+=n
                need(read<=allowed&&total<=IMPORT_STREAM_MAX,"文件解压后过大，请分批导入，优先选择不含图片的分卷")
            }
            return n
        }
        override fun read()=super.read().also{if(it>=0)count(1)}
        override fun read(b:ByteArray,off:Int,len:Int)=count(super.read(b,off,len))
        override fun close()=Unit
    }
    private fun file(name:String,input:InputStream){
        val suffix=name.substringAfterLast('.',"").lowercase()
        val markdown=kind==EXERCISE&&suffix in listOf("md","markdown")
        if(!markdown&&suffix!="csv"&&suffix!="tsv"){
            val buf=ByteArray(16384)
            val limited=Capped(input,IMPORT_STREAM_MAX)
            while(limited.read(buf)>=0){}
            return
        }
        document=name.substringAfterLast('/').substringAfterLast('\\').take(220)
        index=0
        ++docs;need(docs<=2500,"文件数量过多，请分批选择")
        if(sources.size<3)sources+=document
        val src=Capped(input,if(markdown)1640000L else 76000000L)
        val reader=BufferedReader(InputStreamReader(src,Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)))
        reader.mark(1)
        if(reader.read()!=0xfeff)reader.reset()
        if(markdown)markdown(reader)else delimited(reader,if(suffix=="csv")',' else '\t')
    }
    fun consume(name:String,input:InputStream){
        try{
            if(name.endsWith(".zip",true)){
                ZipInputStream(input.buffered()).use{zip->
                    while(true){
                        val entry=zip.nextEntry?:break
                        need(++entries<=9000,"压缩包文件数量过多，请用分卷导入")
                        val path=entry.name.replace('\\','/')
                        need(!path.startsWith("/")&&".." !in path.split('/')&&'\u0000' !in path,"压缩包中含异常路径，未读取")
                        file(if(entry.isDirectory||path.startsWith("__MACOSX/")||path.substringAfterLast('/').startsWith('.'))""else path,zip)
                        zip.closeEntry()
                    }
                }
            }else file(name,input)
        }catch(e:java.nio.charset.CharacterCodingException){throw UserIssue("无法读出文字，请另存为 UTF-8 编码")}
        catch(e:java.util.zip.ZipException){throw UserIssue("压缩包无法读取，请换成完整、未加密的 ZIP")}
    }
    fun finish():SheetPreview{
        flush()
        need(docs>0,if(kind==EXERCISE)"请选 Markdown、CSV、TSV 或包含这些文件的 ZIP"else "请选 UTF-8 的 CSV、TSV 或其 ZIP 压缩包")
        val title=sources.first().substringBeforeLast('.').take(108).trim().ifBlank{"自备"+sheetLabels[kind]}+if(docs>1)" 等 $docs 份"else ""
        val summary=skipped.entries.joinToString(" · "){it.key+" "+it.value}
        val deck=if(accepted==0)null else PersonalSheet(isoFingerprint(kind,parts),title,accepted,parts.toList(),kind,
            section=categories.singleOrNull().orEmpty(),origin=sources.joinToString("、").take(520),note=summary)
        return SheetPreview(deck,skipped,examples,docs,first)
    }
}
