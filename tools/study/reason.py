"""Finite-model logic practice. Keep symbolic proofs in the local build
report only. No witnesses or extra keys needed on Android."""
from forge import *
from functools import lru_cache
import functools,operator
NICKS='林 许 郭 陈 周 杨 舒 苏 闻 莫 方 吴 何 袁 彭 薛 蔡 张 蒋 陆 沈 余 陶 谢 唐 夏 高 罗 马 白 宋 孙 邓 蓝'.split()
PLACES='松溪 竹里 云湾 青山 芦庄 蒲港 东河 南屿 西林 北辰 江城 花园 瑞桥 景兰 望海 望峰 红桥 大田 长安 东街 东湖 映雪 兴文'.split()
FIRST='一 二 三 四 五 六 七 八'.split()
def workers(r,n):return ['小'+v for v in r.sample(NICKS,n)]
def places(r,n):return r.sample(PLACES,n)
def title(r,choices):return r.choice(choices.split('|'))
def roles(r,n):
    theme=r.choice((
    ('分别负责一个环节','策划/采访/摄影/校对/编辑/发布/排版/联络'),
    ('分别参加一门选修课','美术/书法/声乐/网球/话剧/插花/烘焙/摄影'),
    ('分别制作一种饮品','红茶/咖啡/拿铁以外的牛奶/果汁/豆浆/酸奶/凉茶/柠檬水'),
    ('分别去一个地方值守','车站/广场/码头/展馆/园区/校门/剧场/公园'),
    ('分别练习一项运动','乒乓球/网球/足球/篮球/排球/羽毛球/游泳/长跑'),
    ('分别保管一种颜色的钥匙卡','白色/绿色/黄色/橙色/蓝色/紫色/红色/灰色'),
    ('分别取一件工具','卷尺/画笔/量杯/算盘/剪刀/小锤/胶带/木梳'),
    ('分别研读一个专题','城市/交通/教育/旅游/能源/农业/文化/环境')))
    return theme[0],r.sample(theme[1].replace('拿铁以外的牛奶','牛奶').split('/'),n)

def options(r,n):
    name,items=r.choice([
        ('开设课程','摄影/油画/雕塑/书法/陶艺/京剧/舞蹈/国画/话剧/素描/古琴/木工/剪纸'),
        ('举办赛事','篮球/田径/网球/射箭/围棋/游泳/长跑/象棋/篮球三人赛/滑冰/攀岩/足球'),
        ('设置摊位','茶饮/点心/鲜花/书籍/文具/玩具/水果/风筝/瓷器/手工/绘画/集邮'),
        ('设立展区','能源/水利/生态/海洋/航天/建筑/交通/人文/农业/地质/通信'),
        ('实地走访','幼儿园/科技馆/社区/中学/车站/工业园/书店/体育馆/茶园/植物园/动物园'),
        ('开通路线','湖畔线/城南线/西站线/滨海线/机场线/南山线/古城线/环城线/大学线/科技线'),
        ('安排活动','诗会/市集/游园/讲座/观影/球赛/戏曲/舞会/灯会/展演/研学'),
        ('采购物资','水壶/雨伞/毛巾/草帽/胶鞋/背包/腰带/手套/风扇/头灯/外套')])
    return name,r.sample(items.replace('篮球三人赛','乒乓球').split('/'),n)

def worlds(mode,n,m):
    if mode=='team':return sorted(set(itertools.permutations([i for i in range(m) for _ in range(n//m)])))
    if mode=='bit':return [v for v in itertools.product(range(2),repeat=n) if m==0 or sum(v)==m]
    if mode=='circle':return [(0,)+p for p in itertools.permutations(range(1,n))]
    return list(itertools.permutations(range(n)))

def holds(c,v):
    op,i,j,k,t=c; a=v[i];b=v[j]
    return {
        'first':lambda: a==k,'not':lambda: a!=k,'oneof':lambda: a in [k,t],
        'either':lambda: (a==k)^(b==t),'impl':lambda: a!=k or b==t,
        'before':lambda: a<b,'next':lambda: a+1==b,'apart':lambda: abs(b-a)==k,
        'separate':lambda: abs(b-a)>1,'between':lambda:min(a,b)<v[k]<max(a,b),
        'same':lambda: a==b,'diff':lambda: a!=b,'joint':lambda:(a==b)==(v[k]==v[t]),
        'right':lambda: (b-a)%len(v)==k,'around':lambda:(a-b)%len(v) in [1,len(v)-1],
        'far':lambda:(a-b)%len(v) not in [1,len(v)-1],
        'double':lambda: a+b+v[k]==t,'both':lambda:a+b==2,
        'some':lambda:a+b>0,'mutex':lambda:a+b<2,'then':lambda:not a or b,
        'orif':lambda: not a or b or v[k],'neither':lambda:a+b==0,
        'parity':lambda:a%2==k,'yes':lambda:a==1,'no':lambda:a==0,
        'pairif':lambda:not(a and b) or v[k]}[op]()

@lru_cache(maxsize=80)
def pool(mode,n,m):
    v=worlds(mode,n,m)
    patterns=[]
    def ask(key,i,j=0,k=0,t=0):patterns.append((key,i,j,k,t))
    for i in range(n):
        if mode=='bit':
            ask('yes',i);ask('no',i)
        if mode in ('rank','pair','team'):
            lim=m if mode=='team' else n
            for k in range(lim):
                ask('first',i,0,k);ask('not',i,0,k)
                if mode!='team':
                    for t in range(k+1,n):ask('oneof',i,0,k,t)
            if mode=='rank':ask('parity',i);ask('parity',i,0,1)
        for j in range(n):
            if i==j:continue
            if mode=='rank':
                ask('before',i,j);ask('next',i,j)
                if i<j:
                    for k in range(1,n-1):ask('apart',i,j,k)
                    ask('separate',i,j)
                    for k in set(range(n))-{i,j}:ask('between',i,j,k)
            if mode=='circle':
                ask('right',i,j,1)
                if i<j:
                    ask('right',i,j,n//2);ask('around',i,j);ask('far',i,j)
            if mode=='pair':
                for k in range(n):
                    for t in range(n):
                        if i<j:ask('either',i,j,k,t)
                        if k!=t:ask('impl',i,j,k,t)
            if mode=='team' and i<j:
                ask('same',i,j);ask('diff',i,j)
                for k,t in itertools.combinations([h for h in range(i+1,n) if h!=j],2):ask('joint',i,j,k,t)
            if mode=='bit':
                ask('then',i,j)
                if i<j:
                    for x in ['same','diff','some','mutex','neither','both']:ask(x,i,j)
                for k in set(range(n))-{i,j}:
                    if j<k:ask('orif',i,j,k)
                    if i<j:ask('pairif',i,j,k)
                    if i<j<k:
                        ask('double',i,j,k,1);ask('double',i,j,k,2)
    full=(1<<len(v))-1
    rules={}
    for c in patterns:
        mask=sum(1<<i for i,w in enumerate(v) if holds(c,w))
        if mask not in (0,full):rules[mask]=c
    return v,full,rules
def describe(mode,c,labels,places):
    op,i,j,k,t=c
    a,b=labels[i],labels[j]
    pos=lambda k: f'第 {k+1} 位' if mode=='rank' else places[k]
    verb='排在' if mode=='rank' else ('分到' if mode=='team' else '对应')
    bit=mode=='bit'
    return {
    'first':lambda:a+verb+pos(k),'not':lambda:a+'不'+verb+pos(k),
    'oneof':lambda:a+verb+pos(k)+'或'+pos(t),
    'either':lambda:f'“{a}对应{pos(k)}”和“{b}对应{pos(t)}”恰有一句为真',
    'impl':lambda:f'若{a}对应{pos(k)}，则{b}对应{pos(t)}',
    'before':lambda:f'{a}排在{b}之前',
    'next':lambda:f'{a}紧挨着排在{b}之前',
    'apart':lambda:f'{a}和{b}相邻' if k==1 else f'{a}和{b}之间恰好隔 {k-1} 位',
    'separate':lambda:f'{a}和{b}不相邻',
    'between':lambda:f'{labels[k]}排在{a}和{b}之间，不要求相邻',
    'same':lambda:f'{a}和{b}要么都选，要么都不选' if bit else f'{a}与{b}同组',
    'diff':lambda:f'{a}和{b}中恰选其一' if bit else f'{a}与{b}不同组',
    'joint':lambda:f'“{a}和{b}同组”与“{labels[k]}和{labels[t]}同组”真假相同',
    'right':lambda:f'从{a}顺时针紧接着是{b}' if k==1 else f'{a}和{b}相对而坐',
    'around':lambda:f'{a}和{b}相邻','far':lambda:f'{a}和{b}不相邻',
    'double':lambda:f'{a}、{b}和{labels[k]}里恰选 {t} 项',
    'both':lambda:f'{a}和{b}都选','some':lambda:f'{a}和{b}中至少选一个','mutex':lambda:f'{a}和{b}不能同时选',
    'then':lambda:f'只有选了{b}，才能选{a}',
    'orif':lambda:f'如果选{a}，那么{b}和{labels[k]}中至少选一个',
    'neither':lambda:f'{a}和{b}都不选',
    'parity':lambda:f'{a}排在'+('偶数位' if k else '奇数位'),
    'yes':lambda:f'选{a}','no':lambda:f'不选{a}',
    'pairif':lambda:f'若同时选{a}和{b}，则必须选{labels[k]}'}[op]()

def describe_world(mode,w,labels,places):
    if mode=='team':return '，'.join(g+'：'+zhjoin(labels[i] for i,v in enumerate(w) if v==j) for j,g in enumerate(places))
    if mode=='pair':return '，'.join(f'{s}配{places[w[i]]}' for i,s in enumerate(labels))
    if mode=='bit':return '选 '+zhjoin(s for s,v in zip(labels,w) if v) if any(w) else '全不选'
    return '→'.join(labels[w.index(i)] for i in range(len(w)))

def cases(mask):
    while mask:
        part=mask&-mask
        yield part.bit_length()-1
        mask^=part

def choose_rules(r,domain,pool,target,minleft,maxleft,desired):
    chosen=[];survivors=domain;counts=[]
    for _ in range(10):
        accepted=[]
        now=survivors.bit_count()
        if minleft<=now<=maxleft and len(chosen)>=desired:break
        if now<=minleft:raise Again()
        for k in r.sample(pool,min(len(pool),32)):
            if not k&target:continue
            test=(survivors&k).bit_count()
            if test<minleft or test>=now:continue
            if any((k&old) in (k,old) for old in chosen):continue
            accepted.append((k,test))
        enforce(accepted)
        ratio=r.uniform(.32,.70)
        accepted.sort(key=lambda pair:abs(pair[1]/now-ratio))
        pick,count=r.choice(accepted[:min(len(accepted),5)])
        chosen.append(pick);survivors&=pick;counts.append(count)
    enforce(minleft<=survivors.bit_count()<=maxleft and desired<=len(chosen)<=7)
    # Remove redundant statements and verify each remaining one narrows the result.
    for old in list(reversed(chosen)):
        if functools.reduce(operator.and_,(x for x in chosen if x!=old),domain)==survivors:chosen.remove(old)
    enforce(len(chosen)>=max(3,desired-1))
    r.shuffle(chosen);counts=[];current=domain
    for k in chosen:
        current&=k;counts.append(current.bit_count())
    assert len(counts)==len(set(counts))
    return chosen,survivors,counts


def start(r,mode,n,m):
    people=workers(r,n)
    places_=[x+'组' for x in letters(m)]
    basic='、'.join(people)+f'共 {n} 人'
    if mode=='rank':
        kind=title(r,'依次发言|排队入场|按先后顺序到达会场|依次领奖|逐一进行面试|依次做分享|轮流上台展示|先后交卷')
        if r.randrange(3)==1:
            people=[v+'队' for v in places(r,n)]
            basic=zhjoin(people)+f'共 {n} 支队伍'
            kind=title(r,'依次入场|依次抽签|先后经过终点线|依次进行路演|依次展示成果')
        lead=f'{basic}{kind}，无并列，最先的记为第 1 位。'
    if mode=='team':
        kind=title(r,'值班|参加培训|开展调研|完成参访|接待访客|整理图书|协助布展|现场答疑')
        lead=f'{basic}分到{zhjoin(places_)}，各组 {n//m} 人，每人只加入一组，共同{kind}。'
    if mode=='circle':
        kind=title(r,'参加读书会|参加讨论|商议活动|分享经验|进行圆桌访谈|参加座谈')
        lead=f'{basic}围坐在一张有 {n} 个等距座位的圆桌旁{kind}，每人一个座位。'
    if mode=='pair':
        what,places_=roles(r,n)
        lead=f'{basic}{what}，每人一项，与{zhjoin(places_)}一一对应。'
    if mode=='bit':
        what,people=options(r,n)
        lead=f'某单位准备{what}，候选项为{zhjoin(people)}。'+(f'在以上 {n} 项中恰好选出 {m} 项。' if m else '选择数量不限。')
    return lead,people,places_

def logic(r,mode,use,record):
    n,m=r.choice(dict(rank=[(5,0),(6,0)],pair=[(4,0),(5,0)],circle=[(6,0)],team=[(6,3),(6,2)],bit=[(6,3),(7,3),(7,4),(6,0)])[mode])
    allv,full,statements=pool(mode,n,m)
    lead,names,slots=start(r,mode,n,m)
    target=1<<r.randrange(len(allv))
    minimum=1 if use in ('certain','fixed') else 2
    constraints,valid,counts=choose_rules(r,full,list(statements),target,minimum,1 if use=='fixed' else 6 if use=='count' else 4,4)
    def text(mask):return describe(mode,statements[mask],names,slots)
    def show(i):return describe_world(mode,allv[i],names,slots)
    ids=list(cases(valid))
    lead+='已知：\n'+'\n'.join('①②③④⑤⑥⑦⑧'[i]+text(k)+'。' for i,k in enumerate(constraints))
    if mode=='circle':
        first='将'+names[0]+'固定在起点，以顺时针方向列出其余座次。'
        tip='圆桌允许整体旋转，顺时针和逆时针不能随意互换。'
    elif mode=='team':
        first='按组名分别列出成员，组内不计次序。'
        tip='先核对同组关系，再查每组人数是否符合限制。'
    elif mode=='bit':
        first='先按总数要求列出选择组合，不考虑先后。'
        tip='“只有选甲才选乙”表示选乙必选甲，不能倒推。' if '只有选' in lead else '分清“恰选其一”“至少选一个”和“不能同时选”的取值范围。'
    elif mode=='pair':
        first='按人员名单依次分配项目，每个项目仅用一次。'
        tip='假设条件不成立时，不能据此否定结论。' if '若' in lead else '某人对应一项，其他人就不能再与这一项对应。'
    else:
        first='从第 1 位起按顺序排列所有对象。'
        tip='严格区分先后和紧挨，只有明确相邻时才能连成一组。'
    why=first+f'初始有 {len(allv)} 种，依次应用条件后剩余方案数为 '+ ' → '.join(map(str,counts))+'。'
    prove=[mode,n,m,names,slots,[statements[k] for k in constraints],use]
    if use=='count':
        ask={'circle':'按顺时针方向排列，整体旋转视为相同、镜像视为不同，共有多少种符合条件的座次？',
            'team':'组名不同视为不同分法，组内顺序不计，共有多少种分法？',
            'bit':'不考虑先后顺序，一共有多少种选择方案？',
            'rank':'有多少种不同的先后顺序符合要求？','pair':'一共有多少种符合要求的对应方案？'}[mode]
        why+='例如：'+show(ids[0])+'；'+show(ids[-1])+f'。逐项筛选可得共 {len(ids)} 种。'
        out=val_count('方案计数',lead+'\n'+ask,len(ids),why,tip)
    elif use in ('fixed','sample'):
        task=title(r,'哪一项安排符合全部条件？|以下哪项有可能是实际方案？|下列方案中，可以成立的是哪一项？')
        if mode=='circle':task='从'+names[0]+'开始按顺时针书写，'+task
        if mode=='bit':task='选项写出全部入选项目。'+task
        match=r.choice(ids);wrong=[]
        for j in range(3):
            invalid=list(cases(full^valid))
            for f in r.sample(invalid,min(len(invalid),14)):
                failed=[z for z,q in enumerate(constraints) if not q&(1<<f)]
                if f in wrong:continue
                if len(failed)>2 and len(invalid)>45:continue
                wrong.append(f);break
        enforce(len(wrong)==3)
        why+='把每项代入，只有「'+show(match)+'」满足全部条件。'
        for k in wrong:
            first_bad=next(j for j,l in enumerate(constraints) if not (1<<k)&l)
            why+='\n「'+show(k)+'」不满足条件'+'①②③④⑤⑥⑦⑧'[first_bad]+'。'
        out=one('完整方案',lead+'\n'+task,show(match),[show(k) for k in wrong],why,tip)
        prove.extend([match,*wrong])
    else:
        # Avoid restating a premise or using mutually paraphrased choices.
        tests=[k for k in statements if k not in constraints and (full^k) not in constraints]
        forced=[k for k in tests if (k&valid)==valid]
        possible=[k for k in tests if 0<(k&valid)<valid]
        impossible=[k for k in tests if (k&valid)==0]
        if use=='certain':
            bank,rest=forced,possible+impossible
            topic,question='必然成立','以下哪一项一定成立？'
        elif use=='possible':
            bank,rest=possible,impossible
            topic,question='可能成立','以下哪一项可能成立？'
        else:
            bank,rest=impossible,forced+possible
            topic,question='不能成立','以下哪一项不可能成立？'
        enforce(bank and len(rest)>=3)
        right=r.choice(bank);false=r.sample(rest,3);answers=[right]+false
        enforce(len(set(map(text,answers)))==4)
        why+='符合条件的方案为：\n'+'\n'.join(f'{j+1}. {show(k)}' for j,k in enumerate(ids))
        if use=='certain':
            why+='\n每种方案都满足「'+text(right)+'」，其他说法至少有一个反例。'
        elif use=='possible':
            why+=f'\n方案 {next(i+1 for i,j in enumerate(ids) if (1<<j)&right)} 可以满足「{text(right)}」。其余选项在这些方案中均不成立。'
        else:why+='\n没有一种方案能满足「'+text(right)+'」。'
        out=one(topic,lead+'\n'+question,text(right),list(map(text,false)),why,tip)
        prove.extend(statements[k] for k in answers)
    record[out[1]]=prove
    return out
def val_count(topic,lead,n,why,tip):
    return numeric(topic,lead,n,why,tip,' 种',delta=1,minval=1,maxval=24)
def build(B,n=420):
    book={}
    for key,mode,label in [('or','rank','队列与名次'),('pa','pair','人物与分工'),('te','team','分组与调配'),('se','bit','条件选择'),('ci','circle','圆桌座次')]:
        count=n if mode!='circle' else int(n*.8)
        kinds=['certain','possible','impossible','sample','count']
        funcs=[functools.partial(logic,mode=mode,use=kind,record=book) for kind in kinds]
        B.exercises('lg'+key,LOGIC,label,funcs,count,'条件推演',2,'在有限种方案中核对每一条条件。')
    if Path("report").is_dir():
        Path("report/reason-proof.json").write_text(code(book))

