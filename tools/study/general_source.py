from pathlib import Path
from zipfile import ZipFile
import re,hashlib,json,collections,opencc
cc=opencc.OpenCC('t2s')
F=Path('ingest/cmn.zip')
assert hashlib.sha256(F.read_bytes()).hexdigest()=='d606361aa7312dcdfb15ef4fc51cb1e7ed8bc2dc608a7b192626cd36e8403106'
topics="""会议与协作|meet meeting conference agenda session seminar colleague coworker assistant co-worker team department discussion discuss suggestion suggest negotiate proposal schedule appointment attend arrange presentation present workshop colleague responsibility cooperate cooperation project participant feedback brief committee minutes agreement
求职与发展|interview resign apply hire salary career occupation position promotion promote retire raise earn pay cut skilled qualifications unemployed resume job wage employee employer staff boss manager worker director experience profession graduate applicant
公司与客户|business firm company office corporation corporate colleague secretary partner service client customer market enterprise trade sales advertisement advertise product industry factory import export manufacture commercial industry store contract brand sell stock partnership service contract order shipment reputation staff
写作与沟通|mail email e-mail letter message send write report draft document proposal reply inform presentation receive request explain describe statement information fact data file document fax address invitation remind attach include enclosed summary forward confirm translate
电脑与设备|computer software online device screen phone telephone mobile smartphone text web internet call website printer download upload programming program keyboard video machine password digital network data technology photo camera battery digital laptop smart
时间与约定|tomorrow tomorrow's yesterday today tonight minute second hour morning evening afternoon week weekend monday tuesday wednesday thursday friday saturday sunday month year before after later late early midnight clock noon time o'clock monday hurry soon date
出行与住宿|train bus plane fly flight station airport hotel taxi car travel trip subway vacation ticket luggage passport driver bridge bike downtown park transport journey road traffic city country platform abroad street drive walk guide bicycle bicycle railway ship tour
购物与收支|money cost price cheap expensive affordable budget sale dollar cent pay shop credit bank cash change card buy spend order purchase borrow refund exchange save payment bill coin rent fee discount return bought account
餐食与日常|food breakfast lunch dinner eat drink coffee bread water restaurant kitchen table meal meat fruit apple sweet milk cake cup tea fish egg vegetable wine beer salad cook hungry thirsty chocolate pizza snack rice sugar cheese chicken
语言与学习|school college university student study learn class lesson teacher library english chinese french german japanese education teach math science homework exam language read word sentence question answer textbook dictionary grammar test speak exam understand write pronunciation meaning course training research
兴趣与休闲|music song sport game play concert garden beach animal hobby book story baseball soccer tennis swim movie film baseball guitar piano museum party football draw dance picture art run favorite favourite enjoy exercise sing dog cat
家庭与居住|family home house room live father mother sister brother parent son daughter child children baby kid wife husband apartment dog cat born window friend garden door clothes village grandma grandpa home floor neighborhood neighborhood bed television
自然与天气|snow cloud rain sun wind weather hot cold cool warm climate sky moon tree flower ocean river lake forest air mountain world season nature spring summer autumn fall winter star outside
请求与礼貌|please thank thanks sorry excuse apologize may could would mind help welcome appreciate glad forgive kindly pardon happy congratulate pleasure luck wish hope nice congratulations invite request
观点与推理|think know believe idea agree opinion reason true false fact truth explain understand sure whether why mistake possible doubt problem different decide change advice important decision difference correct assume advice seems probably decide plan problem rather prefer possible
感受与表达|feel love like mind happy worry care afraid remember excited surprise proud nervous tired believe tired lonely afraid sad disappointed angry easy difficult easy afraid proud trouble sorry interested wish glad bored miss funny smart busy lucky feeling happen enjoy quiet surprised amazing good
""".strip().splitlines()
sections={line.split('|')[0]:set(line.split('|')[1].split()) for line in topics}
def category(en):
    words=set(re.findall("[a-z]+(?:[-'][a-z]+)?",en.lower()))
    stem=set(words)
    for t in words:
        for end in ('ed','ing','s','es',"'s"):
            if t.endswith(end) and len(t)>len(end)+2:stem.update([t[:-len(end)],t[:-len(end)]+'e'])
    for name,group in list(sections.items())[:5]:
        if stem&group:return name
    for name,group in list(sections.items())[5:]:
        if stem&group:return name
    if en.endswith('?'):return '日常提问'
    return '生活短句' if len(en.split())<7 else '综合表达'
omit=re.compile(r"(?i)\b(?:porn\w*|sexual\w*|sex|screw\w*|damn\w*|fuck\w*|idiot\w*|stupid\w*|hate\w*|drug\w*|war|killed|enemy|police|fight\w*|criminal\w*|murder\w*|weapon\w*|kill\w*|terror\w*|attack\w*|abuse\w*|die|dies|dead|died|death\w*|suicid\w*|boyfriend|girlfriend|rape\w*|crap\w*|violence|nude\w*|naked\w*|bitch\w*|shit\w*|bloody|gun\w*|pistol\w*|shot|shoot\w*|bomb\w*|god|jesus|allah|religion\w*|hell|church|bible|demon|arrest\w*|prison\w*|jail|soldier\w*|cancer|pregnant|pregnancy|medicine\w*|pain|disease|symptom\w*|illness|sick|fat|drunk|beer|alcohol\w*|cigarette\w*|smok\w*|nuclear|politic\w*|racis\w*|diet|drugs|marijuana|strangle\w*|depression|alcoholic|stole|steal\w*|shut up|idiot|fool\w*|knife|sex\w*|hurt\w*|ugly|silly|gay|ass|asshole\w*|dumb|retard\w*|suicide|divorce\w*|marriage|marry|married|kiss\w*|nobody loves|homeless|illegal\w*|religious|communist\w*|alcohol|prayer\w*|nazi\w*|christian\w*|president|poison\w*)\b|[\d@^&%{}#$*_\\\u3000]|https?",re.I)
omitzh=re.compile("死|妈的|狗屁|战争|婊|蠢|笨蛋|毒|自杀|谋杀|贱|抢劫|上帝|约炮|性别|爱滋|强奸|讨厌|太胖|白痴|混蛋|裸体|自残|武器|共产党|妓|枪|色狼|傻|床上|色情|做爱|药|脏话|宗教|恐怖|被杀|人渣|废物|恶心|老子|他妈|心脏病|打死|脱衣|酒精|受伤|娘们|病人|该死|该滚|闭嘴|去你的|战场|吸烟|炸弹|暴力|高血压|台湾|言论自由|专政|大屠杀|欠揍|非法|操你|滚开|政府|政治|殖民|癌症|虐待|强制|杀|不治|残疾|盗窃|入狱|逮捕|绑架|欺诈|枪支|炸药|性欲|下流")
norm=lambda t:re.sub('[^a-z]','',t.casefold())
def gen():
 selected={}
 for line in ZipFile(F).read('cmn.txt').decode().splitlines():
    en,original,by=line.strip().split('\t')
    if omit.search(en) or not (3<=len(en.split())<=14 and 8<=len(en)<=90) or '..' in en or not re.fullmatch(r"[A-Z][\w ,.'’\-:;?!]*[.?!]",en) or en.lower().count("tom")+en.lower().count("mary")>=2:continue
    if not re.search('[\u4e00-\u9fff]',original):continue
    zh=cc.convert(original)
    if omitzh.search(zh) or not 3<=len(zh)<=55 or len(zh)>len(en)*1.42 or len(zh)<len(en)*.139 or re.search('[a-z]{4}|[{}@<>\t]',zh,re.I):continue
    if re.search(r"\b(tom|mary)\b",en,re.I) and hashlib.md5(en.encode()).digest()[0]>=90:continue
    key=norm(en)
    assert by.startswith('CC-BY 2.0 (France) Attribution: tatoeba.org #')
    score=(zh==original,zh[-1] in '。！？',not re.search('[a-zA-Z]',zh),-len(zh))
    if key in selected and selected[key][0]>=score:continue
    selected[key]=(score,[category(en),en,zh,by.split('tatoeba.org ')[1],int(zh!=original)])
 return [x[1] for x in selected.values()]
if __name__=="__main__":
 values=gen()
 print(len(values),collections.Counter(v[0] for v in values))
 print('words',sum(len(v[1].split()) for v in values))
 Path('data/tatoeba.json').write_text(json.dumps(values,ensure_ascii=False,indent=1))

