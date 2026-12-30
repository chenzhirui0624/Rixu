"""Compile bilingual practice. Community rows use the individual authors & Tatoeba sentence IDs."""
from forge import *
from workplace import keytext,prosets
from voices import digest
import re,os,gzip,struct
from collections import OrderedDict
def grouping(en):
    t=en.lower().rstrip('.?!')
    if t.startswith("how "):return "how","How 起句","留意表示方式、状态与程度的说法。"
    if t.startswith(('when ','where ','why ','who ','whose ','what ','which ')) and en.endswith('?'):return 'ask','特殊疑问','根据疑问词抓住对方要问的重点。'
    if t.startswith(('could ','can ','may ','would ','will ','shall ','should ','might ','must ')) and en.endswith('?'):return 'can','情态动词问句','留意开头的动词，比较语气。'
    if t.startswith(('is ','are ','was ','were ','am ','do ','does ','did ','have ','had ','has ')) and en.endswith('?'):return 'be','一般疑问','从第一个词听出时间和人称。'
    if en.endswith('?'):return 'more','其他问句','留意提问时的语调。'
    if t.startswith(('please ','thanks ','thank ','excuse ','sorry ','congratulations ','pardon ')):return 'polite','礼貌表达','练习简短请求、感谢和致意。'
    if t.startswith(("let's ",'let us ','let me ','let him ','let her ','let them ')):return 'let','Let 起句','试着把主语和动作换成自己的例子。'
    if t.startswith(("there ","there's ","there'd ","there'll ","here ","here's ")):return 'there','Here 与 There','先听地点或存在，再补上名词。'
    if t.startswith(("if ","unless ","when ","after ","before ","as ","while ","although ","even ")) or ' if ' in t:return "if","条件与连接","听清前后两部分怎样衔接。"
    if t.startswith(("i think ","i believe ","i know ","i hope ","i thought ","i wonder ","i wish ","i guess ","i suppose ","i feel ")):return "think","想法与判断","听清开头的说话态度。"
    if re.search(r"\b(?:will|shall|going to|won't)\b|'ll\b",t):return "will","Will 与 Going to","分辨计划、预测和意愿。"
    if re.search(r"\b(?:could|would|can|should|must|might|may|need to|have to|couldn't|wouldn't|shouldn't|can't|cannot)\b",t):return "could","能力与意愿","关注说话者表达的可能性、义务和态度。"
    if re.search(r"\b(?:has|have|had|ever|already|yet|just|never)\b|'ve\b",t):return "have","常见动词与副词","留意 have、had、ever、just 等词的语境。"
    if re.search(r"\b(?:not|no|without|nothing|nobody)\b|n't\b",t):return "negative","否定表达","别漏掉音量很轻的否定词。"
    if re.search(r"\b(?:was|were|did|went|took|came|saw|said|found|knew|gave|bought|made|got|left|lost|yesterday|last)\b",t):return "past","时间与经历","留意时态变化与时间线索。"
    if t.startswith(('i ', "i'",'we ',"we'","my ","our ")):return "first","第一人称起句","用 I、We、My 和 Our 开始的表达。"
    if t.startswith(('he ','she ','they ','his ','her ','their ',"he'","she'","they'")):return "they","人物与代词","听清人称、所有格和动词变化。"
    if en.endswith('!'):return 'emph','感叹与强调','留意重读词与语气。'
    return 'life','综合表达','按长度逐步练习常用句式。'
def keep(text,zh):
    # The community material is not a reliable technical, legal or health source.
    # Exclude orphan fragments, little-known proper names and avoid ambiguous TTS.
    if re.search(r"(?i)\b(?:slav\w*|racist|idiot|dr[.]|st[.]|doctor|dumb|disaster|nonsense|rifle|pills?|vaccine\w*|viol\w*|jerk|abortion|nuisance|bribe|virgin|breast\w*|cocaine|bull\w*|cemetery|explosion|assault|overweight|insane|sexy|bastard|addict\w*|bikini|hate|politic\w*|blind|cure|medicine|patient|suicid\w*|kilos?|stealing|hangover|bugger|boobs?|chest|terror\w*|slave\w*|idiotic|addiction|deaf|sword|beer|toilet|nonsense|psycho\w*|genocide|bullets?|drunk|tobacco|satan|belly|climate change|breathless|liver|stomach|communism|disabl\w*)\b",text):return False
    if re.search('[傻脏毒裸杀癌淫娼屎赌骂痴贱蠢丑丧肿]|(色情|种族|混球|性爱|白痴|性取向|喝酒|闭嘴|你娘|烦你|婊子|笨蛋|歧视|黑鬼|性命|滚开|妓女|腹泻|粪便|屠杀|贵国|贩毒|性骚扰|炸药|艾滋|捏造|晕倒|处女|救命|猥亵|自虐|天安门|偷窥)',zh):return False
    if re.search(r'[A-Za-z]\.[A-Za-z]|[A-Z]{3,}|[\t;:]|\b(?:Tatoeba|Yahoo|Facebook|Google|Twitter|YouTube|Betty|Hawaii)\b',text):return False
    if any(x in zh for x in ('最年轻的兄弟','高低起伏','@@')):return False
    return True
def build(B):
    base=HOME.parent.parent/'app/src/main/assets/course.tsv'
    used={keytext(x) for line in base.read_text().splitlines()if line for x in line.split('\t')if x and re.search(r'[a-zA-Z]{3}',x)and not re.search('[一-龥]',x)}
    catalog=[];repeated=[];lookup=[]
    def record(rows):
        for en,zh,note,*_ in rows:
            raw='\t'.join((en,zh,note.replace('\n','\t'))).replace('’',"'").lower()
            assert not any(x in raw for x in '\n\r')
            lookup.append(raw+'\n')
    for key,theme,title,goal,lines in prosets():
        rows=[]
        for tag,en,zh,note,role in lines:
            if keytext(en) in used:repeated.append([key,en])
            used.add(keytext(en))
            slot=len(catalog);catalog.append([key,en,digest(en),1,role])
            rows.append([en,zh,note,"",str(slot)])
        record(rows)
        B.add(key,2,theme,title,'双人对话',rows,1,goal,'scene',int(key[3:]),1)
    print('Overlaps with class',len(repeated),repeated[:4])
    total=len(catalog)
    source=Path(os.environ.get("RX_BILINGUAL","data/tatoeba.json"))
    values=OrderedDict()
    for topic,en,zh,by,adapted in json.loads(source.read_text()):
        if not keep(en,zh)or keytext(en)in used:continue
        assert re.fullmatch(r'#\d+ \(.+?\) & #\d+ \(.+?\)',by)
        used.add(keytext(en))
        tag,label,note=grouping(en)
        values.setdefault(tag,[label,note,[]])[-1].append([en,zh,by,int(adapted)])
    for ix,(tag,(label,note,lines)) in enumerate(values.items()):
        key='en'+tag
        lines.sort(key=lambda y:(len(y[0].split()),len(y[0]),digest(y[0])))
        rows=[]
        for en,zh,by,adapted in lines:
            slot=len(catalog);catalog.append([key,en,digest(en),0,-1])
            src=('s'if adapted else 'o')+by
            rows.append([en,zh,"",src,str(slot)])
        record(rows)
        B.add(key,2,'拓展语料',label,'双语句库',rows,len(rows),note,'community',ix,1)
    print('Workplace',total,'community',len(catalog)-total,'combined',len(catalog))
    assert len({v[2]for v in catalog})==len(catalog)
    Path('report/voices.json').write_text(code(catalog))
    dest=Path('report/sentences.rxi')
    with dest.open('wb')as file:
        with gzip.GzipFile(filename='', mode='wb',fileobj=file,compresslevel=7,mtime=0)as z:
            z.write((str(len(lookup))+'\n').encode('ascii'))
            for raw in lookup:z.write(raw.encode('utf8'))

