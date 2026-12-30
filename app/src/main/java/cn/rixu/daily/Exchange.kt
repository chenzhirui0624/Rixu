package cn.rixu.daily

import android.net.Uri
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString
import java.io.*
import java.util.zip.*

enum class Sheet(val label:String,val header:String) {
    DIARY("日记",""),
    TASK("待办","标识,标题,日期,时间,分钟,截止日,截止时间,提前提醒分钟,优先级,备注,目标标识,重复,重复到,例外日期,完成,完成时刻,置顶,改期次数,来源,建立时刻,修改时刻,原句标记"),
    WORD("词句","标识,词句,释义,例句,课程,句号序号,分类,复习日期,熟悉程度,修改时刻"),
    ERROR("错题","标识,内置题号,题目,题型,我的笔记,错因,解法,复习日期,掌握,修改时刻"),
    MEAL("餐食","标识,日期,餐次,时间,备注,序号,食物,数量,单位,基准能量,能量单位,参考份量,份量名,来源,估算千卡,有照片,修改时刻"),
    WEIGHT("体重","日期,体重公斤,备注")
}
data class Transfer(val before:Book,val after:Book,val dir:File,val add:Int,val duplicate:Int,val conflict:Int,
                    val errors:List<String>,val count:Int,val errorsTotal:Int):Closeable{
    override fun close(){dir.deleteRecursively()}
}
object Exchange {
    fun writeTable(out:OutputStream,book:Book,kind:Sheet){
        val w=out.bufferedWriter()
        w.write("\uFEFF"+kind.header+"\r\n")
        fun emit(vararg cells:Any){
            w.write(cells.joinToString(","){cell->
                val value=when(cell){is Boolean->if(cell)"1" else "0";else->cell.toString()}
                val safe=if(cell is String&&value.trimStart().firstOrNull()?.let{it in "=+-@'\t\r"}==true)"'$value" else value
                "\""+safe.replace("\"","\"\"")+"\""
            }+"\r\n")
        }
        when(kind){
            Sheet.TASK->book.tasks.forEach{with(it){emit(id,title,day,minute.hm(),duration,due,dueMin.hm(),alert,priority,notes,
                project,repeat,until,skips.joinToString("|"),done,finished,pin,postponed,source,created,modified,origin)}}
            Sheet.WORD->book.words.forEach{with(it){emit(id,text,cn,context,lesson,line,group,due,level,modified)}}
            Sheet.ERROR->book.errors.forEach{with(it){emit(id,question,title,category,detail,reason,solution,due,mastered,modified)}}
            Sheet.WEIGHT->book.weigh.sortedBy{it.id}.forEach{emit(it.id,it.kg,it.note)}
            Sheet.MEAL->book.meals.sortedWith(compareBy<Meal>{it.day}.thenBy{it.minute}).forEach{m->
                val list:List<Portion?> = m.items.ifEmpty{listOf(null)}
                list.forEachIndexed{index,p->
                    emit(m.id,m.day,mealtime[m.period],m.minute.hm(),m.note,index+1,p?.title?:"",p?.amount?:"",
                        p?.let{servingUnits[it.basis]}?:"",p?.energy?:"",if(p==null)"" else if(p.kj)"千焦"else"千卡",
                        p?.serving?:"",p?.unit?:"",p?.source?:"",p?.kcal()?.shortN()?:"",m.photo!=null,m.modified)
                }
            }
            else->throw UserIssue("日记请导出为压缩包")
        }
        w.flush()
    }
    fun csv(text:String):List<List<String>>{
        val result=mutableListOf<List<String>>()
        val row=mutableListOf<String>();val field=StringBuilder()
        var q=false;var i=if(text.startsWith("\uFEFF"))1 else 0
        fun endCell(){row.add(field.toString());field.clear();need(row.size<100,"列数太多，请使用导出的表头")}
        fun endRow(){endCell();if(row.any{it.isNotBlank()})result+=row.toList();row.clear();need(result.size<=50001,"每次最多导入 5 万条记录")}
        while(i<text.length){
            val ch=text[i++]
            if(ch=='"'){
                if(q&&text.getOrNull(i)=='"'){field.append('"');i++}
                else if(q||field.isEmpty())q=!q else field.append(ch)
            }else if(ch==','&&!q)endCell()
            else if(ch=='\n'&&!q)endRow()
            else if(ch!='\r'||q)field.append(ch)
        }
        need(!q,"存在未闭合的双引号，请检查 CSV")
        endRow()
        return result
    }
    private fun parse(kind:Sheet,fields:List<String>):HasId {
        fun f(i:Int)=fields[i].removePrefix("'")
        fun num(i:Int,fallback:Int)=if(f(i)=="")fallback else f(i).toInt()
        fun epoch(i:Int,fallback:Long)=if(f(i)=="")fallback else f(i).toLong()
        fun tm(i:Int,fallback:Int):Int {
            val s=f(i)
            if(s=="")return fallback
            val a=s.split(":");val h=a[0].toInt();val m=a[1].toInt()
            need(a.size==2&&h in 0..23&&m in 0..59,"时间请填 09:30 这样的格式")
            return h*60+m
        }
        fun bool(i:Int)=when(f(i).lowercase()){"","0","false","否"->false;"1","true","是"->true;else->throw UserIssue("布尔列请填 0 或 1")}
        val id=f(0).ifBlank{uid()}
        return when(kind) {
            Sheet.TASK->Task(id,f(1),f(2),tm(3,-1),num(4,25),f(5),tm(6,1080),num(7,-1),num(8,0),
                f(9),f(10),f(11),f(12),f(13).split("|").filter{it!=""}.toSet(),bool(14),epoch(15,0),bool(16),num(17,0),
                f(18),f(21),epoch(19,now()),epoch(20,now()))
            Sheet.WORD->Word(id,f(1),f(2),f(3),num(4,0),num(5,-1),f(6).ifBlank{"单词"},f(7).ifBlank{dayNow()},num(8,0),epoch(9,now()))
            Sheet.ERROR->Mistake(id,f(1),f(2),f(3).ifBlank{"自录"},f(4),f(5),f(6),f(7).ifBlank{dayNow()},bool(8),epoch(9,now()))
                .also{need(it.title.isNotBlank(),"缺少题目")}
            Sheet.WEIGHT->Weigh(f(0),f(1).toDouble(),f(2)).also{need(it.kg in 1.0..1500.0,"体重请填写公斤数")}
            Sheet.MEAL->{
                val period=mealtime.indexOf(f(2));need(period>=0,"餐次请填早餐、午餐、晚餐或加餐")
                val items=if(f(6).isBlank()){
                    need((7..10).all{f(it)==""},"请填写食物名称")
                    emptyList()
                }else{
                    val basis=servingUnits.indexOf(f(8));need(basis>=0,"单位请填克、毫升或份")
                    need(f(10) in listOf("千焦","千卡"),"能量单位请填千焦或千卡")
                    listOf(Portion(f(6),f(7).toDouble(),f(9).toDouble(),basis,f(10)=="千焦",f(13).ifBlank{"自填"},
                        if(f(11)=="")0.0 else f(11).toDouble(),f(12).ifBlank{"份"}).also{need(it.valid(),"请核对份量和基准能量")})
                }
                val note=if(f(4).isBlank()&&items.isEmpty()&&bool(15))photoOnly else f(4)
                Meal(id,f(1),period,tm(3,listOf(480,720,1080,930)[period]),items,note,modified=epoch(16,now()))
            }
            else->error("use diary format")
        }
    }
    private fun textOf(entry:Entry):String=buildString{
        append("# "+entry.day+"\n")
        append("<!-- rixu "+codec.encodeToString(entry.copy(text=""))+" -->\n\n")
        append(entry.text)
        if(entry.files.isNotEmpty()){
            append("\n\n<!-- rixu-files -->\n")
            entry.files.forEach{append("![照片](media/"+filePath(it)+")\n")}
        }
    }
    private fun filePath(ref:MediaRef)=ref.sha+when(ref.type.lowercase()){
        "image/jpeg"->".jpg";"image/webp"->".webp";"image/png"->".png";"image/heic"->".heic";"image/gif"->".gif";else->".img"}
    fun journal(out:OutputStream,book:Book,files:Filespace,from:String,until:String) {
        val entries=book.diary.filter{it.deleted==0L&&it.day in from..until}
        need(entries.isNotEmpty(),"这段时间没有可导出的日记")
        ZipOutputStream(out.buffered(65536)).use{z->
            // Changing compression levels after closeEntry can corrupt the next
            // DEFLATED entry on older Android runtimes. Keep one level throughout.
            z.setLevel(Deflater.BEST_SPEED)
            entries.forEachIndexed{index,e->
                z.putNextEntry(ZipEntry(e.day+"-"+(index+1)+".md"));z.write(textOf(e).utf());z.closeEntry()
            }
            entries.flatMap{it.files}.distinctBy{it.sha}.forEach{m->
                z.putNextEntry(ZipEntry("media/"+filePath(m)));files.read(m).use{it.copyLimited(z,m.bytes)};z.closeEntry()
            }
        }
    }
    private fun readJournal(input:InputStream,files:Filespace,dir:File):List<Entry>{
        val entries=mutableListOf<Entry>()
        val meta=mutableMapOf<String,MediaRef>()
        var size=0L;var total=0L;var count=0
        ZipInputStream(input.buffered()).use{z->
            while(true){
                val part=z.nextEntry?:break
                need(++count<=20000&&!part.name.contains("..")&&!part.name.startsWith('/')&&'\\' !in part.name,"不支持的压缩包结构")
                when{
                    part.isDirectory->{need(z.read()==-1,"文件夹条目异常")}
                    part.name.matches(Regex("media/[a-f0-9]{64}\\.[a-z]+"))->{
                        val m=files.put(z,"照片","image/*",temp=dir)
                        need(m.sha==part.name.substringAfter('/').substringBefore('.'),"照片已损坏")
                        meta[m.sha]=m;size+=m.bytes;need(size<=MAX_TOTAL,"附件过多，请缩小日期范围")
                    }
                    part.name.endsWith(".md")->{
                        val body=z.limited(4000000)
                        total+=body.size;need(total<=32*1024*1024,"日记文字过多，请分批导回")
                        val raw=body.toString(Charsets.UTF_8).replace("\r\n","\n")
                        val lines=raw.split("\n",limit=4)
                        need(lines.size==4&&lines[1].startsWith("<!-- rixu ")&&lines[1].endsWith(" -->"),"找不到日记标记，请保留原来的第二行")
                        val e=codec.decodeFromString<Entry>(lines[1].removePrefix("<!-- rixu ").removeSuffix(" -->"))
                        val txt=if(e.files.isNotEmpty())lines[3].substringBeforeLast("\n\n<!-- rixu-files -->\n") else lines[3]
                        entries+=e.copy(day=lines.first().removePrefix("# ").trim(),text=txt,deleted=0)
                    }
                    else->need(z.limited(65536).size<=65536,"含有额外文件")
                }
                z.closeEntry()
            }
        }
        need(entries.isNotEmpty(),"请使用日序导出的 Markdown 压缩包")
        need(entries.flatMap{it.files}.all{meta[it.sha]?.bytes==it.bytes},"照片缺失或大小不符，未导入日记")
        return entries
    }
    private const val photoOnly="照片记录（照片未随表格导入）"
    private fun HasId.token()=when(this) {
        is Meal->copy(id="",modified=0,photo=null,note=if(items.isEmpty()&&note.isBlank()&&photo!=null)photoOnly else note)
        is Task->copy(id="",modified=0,created=0)
        is Word->copy(id="",modified=0)
        is Mistake->copy(id="",modified=0)
        is Entry->copy(id="",modified=0)
        else->this
    }
    private fun HasId.cloneId()=when(this){
        is Meal->copy(id=uid())
        is Task->copy(id=uid())
        is Word->copy(id=uid())
        is Mistake->copy(id=uid())
        is Entry->copy(id=uid())
        else->this
    }
    private fun pack(b:Book,items:List<HasId>)=b.copy(tasks=b.tasks+items.filterIsInstance<Task>(),words=b.words+items.filterIsInstance<Word>(),
        errors=b.errors+items.filterIsInstance<Mistake>(),diary=b.diary+items.filterIsInstance<Entry>(),
        meals=b.meals+items.filterIsInstance<Meal>(),weigh=b.weigh+items.filterIsInstance<Weigh>())
    fun preview(input:InputStream,kind:Sheet,b:Book,files:Filespace,dir:File):Transfer {
        val prev=when(kind){Sheet.TASK->b.tasks;Sheet.WORD->b.words;Sheet.DIARY->b.diary;Sheet.ERROR->b.errors;Sheet.MEAL->b.meals;Sheet.WEIGHT->b.weigh}
        val known=prev.map{it.token()}.toMutableSet();val ids=prev.map{it.id}.toMutableSet()
        val days=b.diary.filter{it.deleted==0L}.map{it.day}.toMutableSet()
        val items=mutableListOf<HasId>()
        var duplicate=0;var conflicts=0;var fail=0
        val errors=mutableListOf<String>()
        fun accept(item:HasId){
            Archive.validate(pack(Book(),listOf(item)))
            if(!known.add(item.token())){duplicate++;return}
            val conflict=item.id in ids || item is Entry && item.day in days
            if(conflict)conflicts++
            if(conflict&&item is Weigh)return
            val new=if(conflict)item.cloneId()else item
            ids.add(new.id);if(new is Entry)days.add(new.day)
            items+=new
        }
        if(kind==Sheet.DIARY)readJournal(input,files,dir).forEach{accept(it)}
        else{
            val body=input.limited(16*1024*1024).decodeToString(throwOnInvalidSequence=true)
            val rows=csv(body);val header=kind.header.split(",")
            need(rows.firstOrNull()==header,"请使用「"+kind.label+"」导出的 UTF-8 表头，列顺序保持原样")
            val data=rows.drop(1).withIndex()
            val blocks=if(kind==Sheet.MEAL)data.groupBy{it.value.firstOrNull()?.takeIf{v->v.isNotBlank()}?.let{v->"id:"+v}?:"new:"+it.index}.values
                else data.map{listOf(it)}
            for(group in blocks){
                val i=group.first().index
                try{
                    need(group.all{it.value.size==header.size},"列数与表头不一致")
                    if(kind!=Sheet.MEAL)accept(parse(kind,group[0].value))
                    else{
                        need(group.size<=100,"每餐最多 100 项")
                        val first=group.first().value
                        need(group.all{it.value.take(5)==first.take(5)},"同一餐的日期、餐次、时间和备注应保持一致")
                        val ordered=group.mapIndexed{idx,row->
                            val index=row.value[5].ifBlank{(idx+1).toString()}.toInt()
                            index to (parse(kind,row.value) as Meal)
                        }.sortedBy{it.first}
                        need(ordered.map{it.first}==(1..ordered.size).toList(),"同一餐的序号需从 1 连续填写")
                        need(group.size==1||ordered.all{it.second.items.size==1},"同一餐存在空白食物")
                        accept(ordered.first().second.copy(items=ordered.flatMap{it.second.items}))
                    }
                }
                catch(e:Exception){
                    fail++
                    if(errors.size<20)errors.add("第 "+(i+2)+" 行 · "+((e as? UserIssue)?.detail?:"请核对数字、日期和时间"))
                }
            }
        }
        val result=pack(b,items)
        Archive.validate(result)
        return Transfer(b,result,dir,if(kind==Sheet.WEIGHT)items.size else items.size-conflicts,duplicate,conflicts,errors,items.size,fail)
    }
    suspend fun prepare(r:Repo,u:Uri,kind:Sheet)=withContext(Dispatchers.IO){
        val dir=File(r.app.cacheDir,"stage-"+uid())
        need(dir.mkdir(),"无法创建预览，请检查存储空间")
        try{
            val b=r.snapshot()
            r.app.input(u).use{preview(it,kind,b,r.files,dir)}
        }catch(t:Throwable){dir.deleteRecursively();throw t}
    }
    suspend fun import(r:Repo,d:Transfer)=withContext(Dispatchers.IO){
        r.commit{old->
            need(old==d.before,"预览后有新修改，请重新导入")
            r.files.publish(d.dir,d.after)
            d.after
        }
    }
}
