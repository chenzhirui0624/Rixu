package cn.rixu.daily

/** Targeted questions on long documents are evaluated on the phone. Only the
 * selected passage may be put in the reviewed model request. No extra network round trips. */
internal data class ReadingFocus(
    val from:Int=0,val to:Int=from,val last:Boolean=false,val term:String="",val overview:Boolean=false
){
    val pages get()=from!=0||last
}
private val pageRange=Regex("""(?:第\s*)?([1-9]\d{0,2})\s*页?\s*(?:[—–～~\-]|到|至)\s*第?\s*([1-9]\d{0,2})\s*页""")
private val pageNumber=Regex("""(?:第|看|在|读|翻到|只要|摘录|^|\s)\s*([1-9]\d{0,2})\s*页""")
private val quoted=Regex("""[「“"]([^"”」\n]{1,60})["”」]""")
internal fun focusOf(q:String,files:List<OfficeFile>):ReadingFocus?{
    if(files.isEmpty())return null
    if(files.any{it.ext in setOf("pdf","pptx")}){
        if(q.hasAny("最后一页","末页","最后1页"))return ReadingFocus(last=true)
        pageRange.find(q)?.destructured?.let{(a,b)->return ReadingFocus(a.toInt(),b.toInt())}
        pageNumber.find(q)?.groupValues?.get(1)?.let{return ReadingFocus(it.toInt())}
    }
    if(q.hasAny("检索","提到","出现","查找","找一下","找出","搜索","有关","关于","原句","有没有")){
        quoted.find(q)?.groupValues?.get(1)?.trim()?.takeIf{it.isNotBlank()}?.let{return ReadingFocus(term=it)}
    }
    if(q.hasAny("全文","全部材料","整份","整篇","通读","整个文档","从头到尾"))return ReadingFocus(overview=true)
    return null
}
private fun String.safeSlice(left:Int,right:Int):String{
    val start=if(getOrNull(left)?.isLowSurrogate()==true)left+1 else left
    return substring(start.coerceAtMost(right),right).trimEnd{it.isHighSurrogate()}
}
internal data class ReadSlice(val text:String,val scope:String="",val issue:String="")
internal fun selectReading(text:String,ext:String,limit:Int,focus:ReadingFocus?,pages:List<String>):ReadSlice{
    if(text.isBlank()||limit<=0)return ReadSlice("")
    if(focus?.pages==true){
        if(ext !in setOf("pdf","pptx"))return ReadSlice("","", "只选择了分页材料，未附上此文件的正文")
        if(pages.isEmpty())return ReadSlice("","","没有可读的页码或正文")
        val from=if(focus.last)pages.size else focus.from
        val to=if(focus.last)from else focus.to
        val label=if(from==to)"第 $from 页"else "第 $from 至 $to 页"
        val items=pages.mapIndexedNotNull{i,item->
            if((i+1) in from..to&&item.isNotBlank())"# 第 ${i+1} 页\n"+item.trim()else null
        }
        if(items.isEmpty())return ReadSlice("","","$label 没有可提取的文字，请核对页码或检查是否为扫描件")
        val raw=items.joinToString("\n\n")
        val more=if(raw.length>limit)"，只取前 $limit 字"else if(items.size<to-from+1)"，仅列出有可读文字的页面"else ""
        return ReadSlice(raw.officeCut(limit),label+more)
    }
    if(text.length<=limit)return ReadSlice(text)
    if(focus!=null&&focus.term.isNotBlank()&&ext !in setOf("csv","xlsx","tsv")){
        val keyword=focus.term
        val windows=mutableListOf<IntRange>()
        val length=minOf(1400,(limit/4).coerceAtLeast(160))
        var i=0
        val cap=(limit/(length+12)).coerceIn(1,16)
        while(i<text.length&&windows.size<cap){
            val at=text.indexOf(keyword,i,ignoreCase=true)
            if(at<0)break
            val start=(at-length/3).coerceAtLeast(0)
            val end=(start+length).coerceAtMost(text.length)
            windows.add(start until end)
            i=end
        }
        if(windows.isEmpty())return ReadSlice("","","全文可读部分未找到“$keyword”")
        val parts=windows.joinToString("\n…\n"){r->text.safeSlice(r.first,r.last+1)}
        return ReadSlice(parts.officeCut(limit),"关键词所在的 ${windows.size} 处上下文")
    }
    if(focus?.overview==true&&ext !in setOf("csv","xlsx","tsv")&&limit>=800){
        val pieces=6;val span=(limit-32)/pieces
        val parts=(0 until pieces).joinToString("\n…\n"){n->
            val start=n*(text.length-span)/(pieces-1)
            text.safeSlice(start,start+span)
        }
        return ReadSlice(parts,"长文节选，按顺序抽取开头、中间和结尾共 $pieces 段")
    }
    return ReadSlice(text.officeCut(limit),"前 $limit 字")
}
