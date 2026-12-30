package cn.rixu.daily

private const val slideNs="http://schemas.openxmlformats.org/presentationml/2006/main"
private const val drawNs="http://schemas.openxmlformats.org/drawingml/2006/main"
private const val ns="""xmlns:p="$slideNs" xmlns:a="$drawNs" xmlns:r="$docNs""""
private const val groupTree="""<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>"""
internal data class DeckPage(val heading:String,val body:List<String>)
internal fun deckPages(title:String,source:String):List<DeckPage>{
    val pages=mutableListOf<DeckPage>()
    var label=title
    val content=mutableListOf<String>()
    var score=0
    var nextHeading=false
    fun finish(){
        if(content.isNotEmpty())pages+=DeckPage(label,content.toList())
        content.clear();score=0
    }
    for(line in source.lineSequence()){
        val value=line.trim()
        if(value.isEmpty())continue
        if(value=="---"){finish();nextHeading=true;continue}
        if(value.startsWith("#")||nextHeading){
            finish();label=value.headingText().ifBlank{title};nextHeading=false
            continue
        }
        var text=value.removePrefix("- ").removePrefix("* ").trim().replace('\t',' ')
        while(text.isNotBlank()){
            val end=if(text.length>66) text.officeCut(66).length else text.length
            val s=text.take(end)
            val weight=if(s.officeWidth()>69)2 else 1
            if(score+weight>6||content.size>=4)finish()
            score+=weight;content+=s;text=text.drop(end)
            need(pages.size<=80,"幻灯片超过 80 页，请精简材料或分批制作")
        }
    }
    finish()
    need(pages.isNotEmpty(),"每个标题下请写一到四行内容，以 # 开头的行用作页标题")
    need(pages.size<=80&&pages.all{it.heading.officeWidth()<=106},"请使用较短的页标题，每份最多 80 页")
    return pages
}
private fun colour(v:String)="""<a:solidFill><a:srgbClr val="$v"/></a:solidFill>"""
private fun officeTheme():String{
    val palette=listOf("dk1" to "342E2A","lt1" to "FFFFFF","dk2" to "48543A","lt2" to "FCF8F0",
        "accent1" to "586345","accent2" to "A85036","accent3" to "AA8354","accent4" to "557779",
        "accent5" to "695F77","accent6" to "9D6759","hlink" to "425D71","folHlink" to "794B4B")
    val colours=palette.joinToString(""){(n,c)->"""<a:$n><a:srgbClr val="$c"/></a:$n>"""}
    val fonts="""<a:latin typeface="Calibri"/><a:ea typeface="Microsoft YaHei"/><a:cs typeface="Arial"/>"""
    val fill="""<a:solidFill><a:schemeClr val="phClr"/></a:solidFill>"""
    val lines=listOf(6350,12700,19050).joinToString(""){"""<a:ln w="$it">$fill<a:prstDash val="solid"/></a:ln>"""}
    val shadow="<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)
    return """<a:theme xmlns:a="$drawNs" name="日序"><a:themeElements><a:clrScheme name="暖纸">$colours</a:clrScheme><a:fontScheme name="正文"><a:majorFont>$fonts</a:majorFont><a:minorFont>$fonts</a:minorFont></a:fontScheme><a:fmtScheme name="简洁"><a:fillStyleLst>${fill.repeat(3)}</a:fillStyleLst><a:lnStyleLst>$lines</a:lnStyleLst><a:effectStyleLst>$shadow</a:effectStyleLst><a:bgFillStyleLst>${fill.repeat(3)}</a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>"""
}

private fun slideXml(title:String,page:DeckPage,i:Int,count:Int):String{
    val parts=StringBuilder()
    var n=1
    fun shape(x:Int,y:Int,w:Int,h:Int,fill:String="",message:String="",size:Int=20,ink:String="392F29",bold:Boolean=false,label:String=""){
        n++
        val nid=label.ifBlank{"图形 $n"}.xmlText()
        val props="""<p:nvSpPr><p:cNvPr id="$n" name="$nid"/><p:cNvSpPr txBox="${if(message.isNotEmpty())1 else 0}"/><p:nvPr/></p:nvSpPr>"""
        fun u(value:Int)=value*12700
        val paint=if(fill!="")colour(fill)else "<a:noFill/>"
        val rect="""<p:spPr><a:xfrm><a:off x="${u(x)}" y="${u(y)}"/><a:ext cx="${u(w)}" cy="${u(h)}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>$paint<a:ln><a:noFill/></a:ln></p:spPr>"""
        val options="""<a:bodyPr wrap="square" lIns="0" rIns="0" tIns="0" bIns="0" anchor="ctr"><a:normAutofit/></a:bodyPr>"""
        val type="""<a:rPr lang="zh-CN" sz="${size*100}" b="${if(bold)1 else 0}">${colour(ink)}<a:latin typeface="Calibri"/><a:ea typeface="Microsoft YaHei"/></a:rPr>"""
        val body=if(message.isEmpty())"" else """<p:txBody>$options<a:lstStyle/><a:p><a:pPr algn="l"><a:buNone/></a:pPr><a:r>$type<a:t>${message.xmlText()}</a:t></a:r></a:p></p:txBody>"""
        parts.append("<p:sp>$props$rect$body</p:sp>")
    }
    val heading=page.heading
    val top=when{
        title!=heading->title
        count>1->"${(i+1).toString().padStart(2,'0')}   /   ${count.toString().padStart(2,'0')}"
        else->""
    }
    shape(52,40,24,5,"A45237")
    if(top!="")shape(88,28,730,29,message=if(top.length>38)top.officeCut(36)+"…" else top,size=14,ink="586345",bold=true,label="文稿名称")
    val titleSize=when{heading.officeWidth()>80->24;heading.officeWidth()>49->28;else->34}
    shape(50,65,863,82,message=heading,size=titleSize,bold=true,label="标题")
    shape(52,159,856,1,"D7CDBB")
    val compact=page.body.size>2
    var y=180
    val weights=page.body.map{if(it.officeWidth()>69)2 else 1}
    val unit=minOf(92,285/weights.sum())
    page.body.forEachIndexed{row,s->
        val h=unit*weights[row]
        val sz=if(s.officeWidth()>112)19 else if(!compact&&s.officeWidth()<=59)25 else 21
        shape(53,y+h/2-16,54,32,message=(row+1).toString().padStart(2,'0'),size=15,ink="A04D34",bold=true,label="序号 ${row+1}")
        shape(113,y,788,h,message=s,size=sz,label="要点 ${row+1}")
        y+=h
    }
    shape(52,493,797,2,"DCD4C5");shape(52,493,797*(i+1)/count,2,"586345")
    shape(866,476,62,35,message="${i+1} / $count",size=13,ink="566044",bold=true,label="页码")
    return """<p:sld $ns><p:cSld><p:bg><p:bgPr>${colour("FCF9F2")}<a:effectLst/></p:bgPr></p:bg><p:spTree>$groupTree$parts</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"""
}


internal fun XmlPack.writeDeck(title:String,source:String){
    val pages=deckPages(title,source)
    val main="ppt/presentation.xml";val master="ppt/slideMasters/slideMaster1.xml";val layout="ppt/slideLayouts/slideLayout1.xml"
    relationships("","officeDocument" to main)
    relationships(master,"slideLayout" to "../slideLayouts/slideLayout1.xml","theme" to "../theme/theme1.xml")
    relationships(layout,"slideMaster" to "../slideMasters/slideMaster1.xml")
    val paths=listOf("slideMaster" to "slideMasters/slideMaster1.xml")+pages.indices.map{"slide" to "slides/slide${it+1}.xml"}
    relationships(main,*paths.toTypedArray())
    val ids=pages.indices.joinToString(""){"""<p:sldId id="${it+256}" r:id="rId${it+2}"/>"""}
    val sizes="""<p:sldSz cx="12192000" cy="6858000"/><p:notesSz cx="6858000" cy="9144000"/>"""
    val tree="<p:cSld><p:spTree>$groupTree</p:spTree></p:cSld>"
    part(main,"presentationml.presentation.main+xml","""<p:presentation $ns><p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst><p:sldIdLst>$ids</p:sldIdLst>$sizes</p:presentation>""")
    val map="""<p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>"""
    part(master,"presentationml.slideMaster+xml","""<p:sldMaster $ns>$tree$map<p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst><p:txStyles><p:titleStyle/><p:bodyStyle/><p:otherStyle/></p:txStyles></p:sldMaster>""")
    part(layout,"presentationml.slideLayout+xml","""<p:sldLayout $ns type="blank" preserve="1">$tree<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>""")
    part("ppt/theme/theme1.xml","theme+xml",officeTheme())
    pages.forEachIndexed{i,page->
        val path="ppt/slides/slide${i+1}.xml"
        relationships(path,"slideLayout" to "../slideLayouts/slideLayout1.xml")
        part(path,"presentationml.slide+xml",slideXml(title,page,i,pages.size))
    }
}

