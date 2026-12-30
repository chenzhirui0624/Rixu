package cn.rixu.daily

/** Reference pages for the embedded exercises. Imported rows never supply an external URL. */
internal val studySources=linkedMapOf(
    "党的二十大报告" to "https://www.news.cn/politics/2022-10/25/c_1129079429.htm",
    "二十届三中全会《决定》" to "https://www.fmprc.gov.cn/web/wjb_673085/zzjg_673183/xws_674681/xgxw_674683/202407/t20240721_11457414.shtml",
    "“十五五”规划《建议》" to "https://www.nppa.gov.cn/xxfb/tt/202510/t20251029_936986.html",
    "2026 年政府工作报告" to "https://www.ln.gov.cn/web/zwgkx/zfgzbg/zyzfgzbg/2026031609022955591/index.shtml",
    "宪法（2018 年修正）" to "https://www.fmprc.gov.cn/ziliao_674904/zt_674979/dnzt_674981/qtzt/twwt/stflgf/202206/t20220606_10698959.html",
    "辩证唯物主义基本原理和方法论" to "https://www.most.gov.cn/szyw/yw/201501/t20150126_117922.html",
    "中共党史简表" to "https://jgsw.guizhou.gov.cn/ztzlx/dsxx/202103/t20210319_67248434.html",
    "中国共产党一百年大事记" to "https://www.ndrc.gov.cn/fggz/fgjh/djzc/202107/t20210702_1285250.html",
    "中国共产党章程（2022 年）" to "https://www.fmprc.gov.cn/ziliao_674904/zt_674979/ywzt_675099/2022/xxgcddesdjs/dhjs/202211/t20221115_10975540.shtml",
    "政府信息公开条例" to "https://www.gc.gov.cn/columns/c366fb5a-39d1-482d-8611-28eda5f83252/202004/04/9e3c8b2f-d421-4a9c-8137-e93afff52a31.html",
    "行政处罚法（2021 年修订）" to "https://scjgj.beijing.gov.cn/cxfw/flfgcxfw/qt/202203/t20220331_2645278.html",
    "党政机关公文处理工作条例" to "https://www.chinatax.gov.cn/chinatax/c103175/c5253477/content.html",
    "中华人民共和国民法典" to "https://fjca.miit.gov.cn/zwgk/zcwj/wjfb/art/2020/art_9f0ef44677164c5eb3a5585bf82a07cb.html",
    "中华人民共和国公务员法" to "https://www.samr.gov.cn/zw/zfxxgk/fdzdgknr/bgt/art/2023/art_6af2e9cf52224593b4dc15258bb34860.html",
    "太阳系的故事" to "https://zrzyt.hlj.gov.cn/zrzyt/C11094/202310/c00_31677231.shtml",
    "中国地理概况" to "https://www.locpg.gov.cn/zggq/2014-01/04/c_125956300.htm",
    "国家版图知识" to "https://henan.tianditu.gov.cn/puyang/static/html/%E5%9B%BD%E5%AE%B6%E7%89%88%E5%9B%BE%E7%9F%A5%E8%AF%86%E9%97%AE%E7%AD%94.htm",
    "中国文学概览" to "https://id.china-embassy.gov.cn/chn/zggk/zgxz/xzwhys/200404/t20040421_2344862.htm",
    "二十四节气" to "https://www.beijing.gov.cn/renwen/zt/essjq/index.html",
    "国家统计局 · 价格指标解释" to "https://www.stats.gov.cn/sj/ndsj/2021/html/zb05.htm"
)
internal fun QuizItem.source():String?=if(id.startsWith("own"))null else studySources.entries.firstOrNull{cite==it.key||cite.startsWith(it.key+" · ")}?.value
