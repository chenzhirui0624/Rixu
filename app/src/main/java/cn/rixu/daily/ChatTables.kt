package cn.rixu.daily

import java.math.BigDecimal
import java.math.RoundingMode

/** The local spreadsheet reply remains available for a follow-up like "导出 Excel".
 * None of this table state is serialized into saved conversation history. */
internal data class ChatReport(val title:String,val answer:String,val tsv:String?,val basis:String="")
internal fun List<List<String>>.groupableFields()=firstOrNull().orEmpty().map{it.trim()}

internal fun duplicateDetails(rows:List<List<String>>,key:Int?=null):String{
    if(rows.isEmpty())return ""
    val matches=linkedMapOf<Any,MutableList<Int>>()
    rows.forEachIndexed{i,r->
        val k=if(key==null)r else r.getOrNull(key)?.trim()?.takeIf{it.isNotEmpty()}?:return@forEachIndexed
        matches.getOrPut(k){mutableListOf()}.add(i+2)
    }
    val groups=matches.values.filter{it.size>1}
    return buildString{
        for(ids in groups.take(4)){
            val row=rows[ids.first()-2]
            val v=if(key==null)row.filter{it.isNotBlank()}.take(3).joinToString(" · ")else row[key]
            append("\n第 ").append(ids.take(7).joinToString("、"))
            if(ids.size>7)append(" 等 ").append(ids.size).append(" 个")
            append(" 行").append(if(v.isBlank())"（空行）"else "  "+v.officeCut(66))
        }
        if(groups.size>4)append("\n另有 ").append(groups.size-4).append(" 组重复。")
    }
}
private val ignoredNumbers=setOf("编号","id","序号","电话","手机号","学号","账号","年份","年度","月份","工号","订单号","身份证号","编码","邮编")
internal fun String.isIdColumn()=trim().lowercase() in ignoredNumbers
private fun keyFor(q:String,header:List<String>):Int?{
    return header.indices.filter{header[it].isNotBlank()}.sortedByDescending{header[it].length}.firstOrNull{i->
        val h=Regex.escape(header[i])
        Regex("(?:按(?:照)?|各(?:个)?|分|每(?:个|位|种)?)\\s*[「“]?"+h+"|"+h+"[」”]?\\s*(?:分别|分组|各自|各有|各是|维度|分类|查重)").containsMatchIn(q)
    }?:when{
        q.hasAny("按人","每个人","按员工","各人","每人","按名字")->header.indexOfFirst{it in setOf("姓名","名字","员工","员工姓名","人员","成员","销售员","负责人","业务员")}
        q.hasAny("按组","各组","每组","按小组","分组统计")->header.indexOfFirst{it in setOf("组别","组","小组","部门","团队","组名")}
        q.hasAny("按部门","各部门")->header.indexOfFirst{it in setOf("部门名称","部门名","所属部门","部门")}
        else->-1
    }.takeIf{it>=0}
}
private fun externalTable(rows:List<List<String>>):String?{
    if(rows.size>20000||rows.sumOf{it.size}>workCells||rows.sumOf{r->r.sumOf{it.length+1}}>30001)return null
    return Grid("结果",rows).tsv().takeIf{it.length<=30000}
}
internal fun generalSheetReport(q:String,grids:List<Grid>,answer:String):ChatReport{
    val rows=grids.flatMap{it.stats()}
    return ChatReport("数据汇总",answer,externalTable(listOf(statHeader)+rows),q)
}
private data class Ledger(val group:String){
    var n=0
    var numbers=0
    var sum=BigDecimal.ZERO
    var low:BigDecimal?=null
    var high:BigDecimal?=null
    fun add(value:BigDecimal?){
        n++
        if(value==null)return
        numbers++;sum+=value
        if(low==null||value<checkNotNull(low))low=value
        if(high==null||value>checkNotNull(high))high=value
    }
    fun fields()=listOf(group,n.toString(),numbers.toString(),if(numbers==0)""else sum.readableDecimal(),
        if(numbers==0)""else sum.divide(numbers.toBigDecimal(),4,RoundingMode.HALF_UP).readableDecimal(),
        low?.readableDecimal().orEmpty(),high?.readableDecimal().orEmpty())
}
private fun List<String>.longestIn(q:String,skip:Int?=null)=indices.filter{it!=skip&&this[it].isNotBlank()&&this[it] in q}.maxByOrNull{this[it].length}
private val simpleFilter=Regex("""(?:只看|仅看|仅统计|只统计|只算|筛选出?|帮我查一下|只要)\s*[「“"]?([^”」，。？?\s]{1,32})""")
internal fun breakdown(q:String,grids:List<Grid>,prior:ChatReport?):ChatReport?{
    if(grids.isEmpty()||q.hasAny("打包","压缩","合并","替换","复制","重命名","归档","分列统计","整理文件","分类到","导出待办"))return null
    val drop="不去重" !in q&&q.hasAny("去重","去掉重复","不算重复","不计重复","排除重复","删除重复","剔除重复")
    val audit=q.hasAny("查重","重复","重了","重名")&&!drop
    val qualifier=q.hasAny("几条","几行","合计","平均","总额","总和","汇总","统计","最低","最高","多少","最大","最小","总计","求和","各有","分别","加起来","分组","计数","算一下")
    val filterHint=simpleFilter.find(q)
    val was=prior?.basis.orEmpty()
    val more=was.isNotBlank()&&(q.hasAny("那","呢","继续","去掉重复","不算重复","再算","再按","这次","改为","换成","还是","只看","去重后")||q.startsWith("按"))
    val pool=grids.filter{it.name.isNotBlank()&&it.name in q}.ifEmpty{grids}
    val sheet=pool.first()
    val cols=sheet.rows.groupableFields()
    if(cols.isEmpty())return null
    val explicit=keyFor(q,cols)
    val key=explicit?:if(more&&!q.hasAny("不分组","全部","整体","总体","所有人","合起来")&&!audit)keyFor(was,cols)else null
    val scanCol=if(audit&&!qualifier)explicit?:cols.longestIn(q)else null
    if(!qualifier&&!audit&&!more&&filterHint==null&&key==null)return null
    if(!qualifier&&!audit&&!more&&drop)return null
    if(drop&&!qualifier&&!more&&key==null&&filterHint==null)return null
    val records=sheet.rows.drop(1)
    // Match a complete categorical cell. Never interpret a partial string as a data filter.
    val candidates=if(filterHint!=null||qualifier&&key==null&&q.contains("的"))cols.indices.mapNotNull{col->
        if(col==key)return@mapNotNull null
        val found=records.asSequence().mapNotNull{it.getOrNull(col)?.trim()}.filter{v->
            v.length in 2..32&&v !in cols&&v.numberOrNull()==null&&
                (filterHint?.groupValues?.get(1)?.startsWith(v)==true||q.contains("${v}的")||q.contains("“$v”"))
        }.maxByOrNull{it.length}
        found?.let{col to it}
    }else emptyList()
    val filter=candidates.maxByOrNull{it.second.length}
    if(key==null&&filter==null&&scanCol==null&&!drop&&filterHint==null){
        if(q.hasAny("分组统计","按部门","按组别","分组汇总","按类别","每组","按人统计","按姓名")){
            return ChatReport("选择列","想按哪一列来分组？可用的列有 "+cols.take(12).joinToString("、")+"。",null)
        }
        return null
    }
    if(pool.size>1)return ChatReport("选择工作表","这里有 ${pool.size} 张表。请带上要统计的表名，例如“${sheet.name} 按${cols.first()}汇总”。",null)
    if(filter==null&&filterHint!=null&&key==null)return ChatReport("筛选","没有找到与筛选值完全相符的记录。可以试试用单元格里的完整名称。",null)
    if(scanCol!=null){
        val duplicates=duplicateDetails(records,scanCol)
        val matching=records.mapIndexedNotNull{i,row->row.getOrNull(scanCol)?.trim()?.takeIf{it.isNotEmpty()}?.let{it to i+2}}
            .groupBy({it.first},{it.second}).filterValues{it.size>1}
        val name=cols[scanCol]
        val text=if(matching.isEmpty())"$name 没有重复值，已略过空白项。"else "$name 有 ${matching.size} 组重复值（不计空白）。"+duplicates
        val rows=listOf(listOf(name,"出现次数","原表行号"))+matching.map{(k,ids)->listOf(k,ids.size.toString(),ids.joinToString("、"))}
        return ChatReport("查重明细",text,externalTable(rows),q)
    }
    val subset=if(filter==null)records else records.filter{it.getOrNull(filter.first)?.trim()==filter.second}
    val dedup=drop||more&&was.hasAny("去重","去掉重复","不算重复","不计重复","排除重复","剔除重复")&&!q.hasAny("算上重复","包含重复","不去重","用原表")
    val rows=if(dedup)subset.distinct()else subset
    val numbers=cols.indices.filter{i->i!=key&&!cols[i].isIdColumn()&&rows.any{it.getOrNull(i)?.numberOrNull()!=null}}
    val specified=numbers.filter{cols[it].isNotBlank()&&cols[it] in q}
    val fields=specified.ifEmpty{if(more)numbers.filter{cols[it].isNotBlank()&&cols[it] in was}else emptyList()}.ifEmpty{numbers}
    val onlyCount=fields.isEmpty()||q.hasAny("几行","多少条","几条","行数","几个人","计数","条数")&&specified.isEmpty()
    val indexName=if(key==null)"范围"else cols[key]
    val title=if(key==null)"数据汇总"else "按${indexName}汇总"
    val view=mutableListOf<List<String>>()
    view+=if(onlyCount)listOf(indexName,"行数")else listOf(indexName,"数据列","行数","数值数","合计","平均","最小","最大")
    val display=buildString{
        append(sheet.name.ifBlank{"表格"}).append(" · ")
        if(filter!=null)append(cols[filter.first]).append("为“").append(filter.second).append("”，")
        append("共 ${rows.size} 行数据。")
        if(dedup)append("已排除 ${subset.size-rows.size} 行完全重复的记录。")
        else if(subset.size>subset.distinct().size)append("含 ${subset.size-subset.distinct().size} 行重复记录。")
        if(fields.size>5&&!onlyCount)append("这里只统计前 5 个数值列，可以指定列名。")
        for(metric in if(onlyCount)listOf(-1)else fields.take(5)){
            val groups=linkedMapOf<String,Ledger>()
            rows.forEach{row->
                val group=if(key==null)"全部"else row.getOrNull(key)?.trim().orEmpty().ifBlank{"（空白）"}
                groups.getOrPut(group){Ledger(group)}.add(row.getOrNull(metric)?.numberOrNull())
            }
            val ascending=q.hasAny("最低","最小","从低到高","最少","升序")
            val order=compareBy<Ledger>{if(onlyCount)it.n.toBigDecimal()else it.sum}
            val sorted=groups.values.sortedWith(if(ascending)order else order.reversed())
            if(key!=null||!onlyCount)append("\n\n").append(if(key==null)""else "按$indexName").append(if(onlyCount)"计数"else "汇总"+cols[metric])
            for((idx,g)in sorted.withIndex()){
                val r=g.fields()
                view+=if(onlyCount)r.take(2)else listOf(g.group,cols[metric])+r.drop(1)
                if(idx<10&&length<6100){
                    append("\n").append(g.group.officeCut(52)).append("  ")
                    when{
                        onlyCount->append("${g.n} 行")
                        g.numbers==0->append("没有数值")
                        else->{
                            append(if(key==null)"合计 "else "").append(r[3]).append("，平均 ").append(r[4])
                            if(q.hasAny("最低","最高","最小","最大"))append("，最小 ${r[5]}，最大 ${r[6]}")
                            append("（${g.numbers} 个数值）")
                        }
                    }
                }
            }
            if(sorted.size>10)append("\n共 ${sorted.size} 组，这里列出按${if(onlyCount)"行数"else "合计"}排在前面的 10 组。")
        }
    }
    val basis=if(key==null)q else ("按"+cols[key]+"汇总"+fields.take(5).joinToString("、"){cols[it]})+if(dedup)"，去重"else ""
    return ChatReport(title,display.officeCut(7800),externalTable(view),basis)
}

internal fun ChatReport.fileReply(q:String,env:MissionInput):ChatAnswer{
    val kind=inferFormat(q,OfficeType.XLS)
    val body=if(kind in setOf(OfficeType.XLS,OfficeType.CSV))tsv else answer
    if(body==null)throw UserIssue("结果表超过了当前的导出范围。请指定要统计的列，或分批整理数据。")
    val spec=step(Move.DOCUMENT,title,body,format=kind.ext)
    return ChatAnswer(MissionReply("已把这次统计整理成文件。",listOf(spec)).checked(env),report=this)
}
