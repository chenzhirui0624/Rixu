"""A simulated exhibit shared by five questions. No real-world statistics.
Every value used in the reasoning is either printed in the exhibit or derived
from printed values. Each question is verified from those printed cells."""
from forge import *

def val(title,lead,value,why,trap,unit='',near=(),dp=0,delta=None,low=0,high=10**11):
    return numeric(title,lead,value,why,trap,unit,near,delta,dp,low,high)
def rate(title,lead,value,why,trap,near=(),limited=False):
    return percent(title,lead,value,why,trap,near,step=F(24,10),low=0 if limited else -300,high=100 if limited else 600)
def points(title,lead,value,why,trap,near=()):
    return val(title,lead,100*value,why,trap,' 个百分点',[100*n for n in near]+[-100*value],dp=1,delta=F(15,10),low=-100,high=100)
def extreme(r,topic,question,names,vals,method,trap,fmt=str,high=True):
    ordered=sorted(range(len(names)),key=lambda i:vals[i],reverse=high)
    enforce(len(ordered)>=4 and fmt(vals[ordered[0]])!=fmt(vals[ordered[1]]))
    winner=ordered[0]
    wrongs=r.sample([names[j] for j in ordered[1:]],3)
    detail='，'.join(f'{x} {fmt(v)}' for x,v in zip(names,vals))
    return one(topic,question,names[winner],wrongs,method+'。'+detail+f'。因此选{names[winner]}。',trap)
def howmany(topic,question,names,tests,rule,trap):
    picked=[k for k,ok in zip(names,tests) if ok]
    ans=len(picked)
    return val(topic,question,ans,rule+'。'+('符合条件的有'+zhjoin(picked)+f'，共 {ans} 个。' if picked else '逐项核对，没有一项符合。'),trap,' 个',delta=1,high=len(names))
def choose(r,items):
    values=list(items)
    return r.choice(values)
def sheet(r,title,head,rows,pool,style='table',column=1,info=''):
    assert len(pool)>=5
    view=code(dict(type='data',shape=style,title=title,headers=head,rows=[[str(v) for v in row] for row in rows],column=column))
    out=[]
    # Mix a retrieval question, a comparison and a multi-step computation.
    for topic,lead,yes,no,why,trap,_,_,_ in sorted(r.sample(pool,5),key=lambda q:q[0].startswith('综合')):
        opts=[w for w in dict.fromkeys(no) if w!=yes]
        enforce(len(opts)>=3)
        choices=opts[:3]+[yes];r.shuffle(choices)
        out.append([topic,lead,*choices,str(choices.index(yes)),why,trap,"",view,info])
    return out
# metric, unit, plausible entities, order of magnitude
series=[
('新办借阅证','张','图书馆','城南馆/城北馆/滨河馆/西街馆/江湾馆/新城馆/山海馆',1),
('受理维修工单','件','服务站','湖畔站/清远站/朝阳站/福安站/开元站/平乐站/友邻站',1),
('入库包裹','件','中转场','城东场/城西场/湾区场/港口场/北站场/空港场/南站场',10),
('充电服务','次','充电站','城东站/南桥站/西路站/北港站/新区站/新城站/文苑站',10),
('接待游客','人次','景区','松溪/云湖/竹海/东山/莲湾/北峰/望江',100),
('提供托管服务','人次','中心','第一中心/第二中心/第三中心/第四中心/第五中心/第六中心/第七中心',1),
('完成志愿服务','小时','街道','临川街道/春和街道/秋实街道/新港街道/东关街道/文昌街道/永安街道',1),
('完成货运','吨','港区','甲港区/乙港区/丙港区/丁港区/戊港区/己港区',10),
('技术服务收入','万元','园区','甲园区/乙园区/丙园区/丁园区/戊园区/己园区',1),
('加工鲜果','吨','合作社','翠湖社/澄江社/金秋社/清溪社/丰收社/绿野社/新民社',1),
('科普活动参与','人次','区县','江北区/古城区/平原县/田湾区/清河区/松岭县/海港区',10),
('完成配送订单','单','配送点','甲点/乙点/丙点/丁点/戊点/己点',10),
('新增植树','株','片区','南湖片区/北山片区/西溪片区/东桥片区/新城片区/滨海片区',1),
('公交运送乘客','人次','线路','1 号线/2 号线/3 号线/4 号线/5 号线/6 号线/7 号线',100),
('调解纠纷','件','工作室','甲工作室/乙工作室/丙工作室/丁工作室/戊工作室/己工作室',1),
('水产品产量','吨','基地','甲基地/乙基地/丙基地/丁基地/戊基地/己基地',1),
]
def meta(r,n=5):
    m,u,k,ns,f=r.choice(series)
    return m,u,k,r.sample(ns.split('/'),n),f
def two_years(r):
    m,u,k,names,f=meta(r)
    y=r.randint(2019,2025);yr=[str(y-1)+' 年',str(y)+' 年']
    a=[r.randint(510,5400)*f for _ in names]
    b=[x+(r.randint(-270,1275)*f) for x in a]
    A=sum(a);B=sum(b);D=B-A;enforce(D>1200*f)
    v=[b[j]-a[j] for j in range(5)]
    g=[F(v[j],a[j]) for j in range(5)]
    i,j=r.sample(range(5),2);name=names[i];s,t=a[i],b[i]
    q=[
    rate('整体增长率',f'所列{k}合计，本年比上年增长约多少？',F(D,A),f'本年合计为 {B}，上年合计为 {A}，相差 {D}。合计增长率为 {D} ÷ {A} ≈ {pct(F(D,A))}。','先合后比，各单位的增长率不能直接求算术平均。',[F(D,B),sum(g)/5]),
    rate('个体增长率',f'{name}本年同比增长约多少？',g[i],f'本年 {t}，上年 {s}。以 {s} 为基数，({t} − {s}) ÷ {s} ≈ {pct(g[i])}。','负增长表示减少。分母应为上年数值。',[F(t-s,t),-g[i]]),
    val('增量合计',f'{name}和{names[j]}合计，本年比上年增加了多少？减少记负数。',v[i]+v[j],f'先作差，再相加。({t} − {s}) + ({b[j]} − {a[j]}) = {v[i]+v[j]}（{u}）。','问的是增量，不是本年合计。',' '+u,[v[i]-v[j],abs(v[i])+abs(v[j])],low=-10**9),
    extreme(r,'增速排序','本年同比增长率最高的是哪个？',names,g,'分别用增量除以上年数值','基数不等，增量大未必增速快。',pct),
    extreme(r,'增量排序','本年比上年增加最多的是哪个？',names,v,'取本年数减去上年数','考查绝对增量，不需要计算增速。'),
    rate('现期比重',f'本年{name}占所列{k}合计的比重约是多少？',F(t,B),f'本年合计 {B}，其中{name}为 {t}，比重约为 {t} ÷ {B} ≈ {pct(F(t,B))}。','分子分母对应同一时间。',[F(s,A),F(t,A)],True),
    howmany('综合·跑赢平均',f'本年增长率高于所列{k}合计增长率的有几个？',names,[x>F(D,A) for x in g],f'总增量为 {D}，总基数为 {A}。逐个比较“个体增量 × {A}”与“个体上年值 × {D}”','按未取整的增长率比较，不能先四舍五入。')]
    if v[i]>0:
        q+=[rate('增量贡献率',f'{name}对所有列示{k}本年总增量的贡献率约为多少？',F(v[i],D),f'该项增加 {v[i]}，合计增加 {D}。贡献率为 {v[i]} ÷ {D} ≈ {pct(F(v[i],D))}。','分母为总增量，不能用本年总量。',[F(t,B),g[i]])]
    return sheet(r,m+'情况（'+u+'）',[k,*yr],list(zip(names,a,b)),q,r.choice(['bar','table']),2,'上年、本年分别为表中较早、较晚的年份。各行统计范围互不重叠。')

def shares(r):
    total,part,unit=r.choice([
    ('文旅消费','住宿消费','万元'),('货运量','水运量','吨'),('办件数','在线办件','件'),('访问量','移动端','万次'),
    ('图书入藏','少儿读物','册'),('服务收入','技术服务','万元'),('销售额','线上销售','万元'),('机动车登记','新能源车','辆'),
    ('投递量','同城投递','件'),('培训规模','线上参与','人次'),('餐饮订单','外卖订单','单'),('用电量','居民用电','万千瓦时')])
    names=[x+'地' for x in letters(4)]
    rows=[]
    for name in names:
        a=r.randint(1800,8750);b=a+r.randint(-540,1500)
        x=int(a*r.uniform(.11,.79));z=int(b*r.uniform(.10,.82))
        rows.append([name,a,x,b,z])
    v=[F(x,a) for _,a,x,b,z in rows];w=[F(z,b) for _,a,x,b,z in rows]
    d=[j-k for k,j in zip(v,w)]
    i=r.randrange(4);name,a,x,b,z=rows[i]
    A,X,B,Z=(sum(t[col] for t in rows) for col in range(1,5))
    q=[
    points('比重变化',f'{name}的{part}占当地{total}的比重，本年比上年变动约多少？下降记负数。',d[i],f'本年比重 {z}/{b}，上年 {x}/{a}。计算 ({z}/{b} − {x}/{a}) × 100 ≈ {scalar(100*d[i],1)}，单位为百分点。','两期比重相减，用百分点表示。',[F(z-x,b),F(z-x,a)]),
    rate('整体内部构成',f'本年四地{part}合计占四地{total}合计的比重约为多少？',F(Z,B),f'先按列汇总，{part}共 {Z}，{total}共 {B}。比重 {Z}/{B} ≈ {pct(F(Z,B))}。','各地总量不同，四个比重不能直接平均。',[sum(w)/4,F(X,A)],True),
    extreme(r,'构成比较',f'本年{part}在当地{total}中占比最高的是哪一地？',names,w,'按“本年部分 ÷ 本年全体”计算','分母取当地总量，不取四地合计。',pct),
    extreme(r,'比重升降排序',f'按百分点计算，哪一地的{part}比重变化值（本年减上年）最大？',names,d,'本年比重减上年比重，比较带符号的结果','不是比较变化幅度的绝对值。',lambda a:scalar(a*100,1)+' 个百分点'),
    val('补集数量',f'本年{name}的{total}中，扣除{part}后还剩多少？',b-z,f'本年总量为 {b}，扣除 {z}，剩余 {b-z}（{unit}）。','部分已经包含在全体中，不能重复相加。',' '+unit,[a-x,x,z]),
    rate('部分增速',f'{name}本年的{part}比上年增长约多少？',F(z-x,x),f'两期部分分别为 {z} 与 {x}，增长率 ({z}−{x})/{x} ≈ {pct(F(z-x,x))}。','问部分的同比，不涉及总量。',[F(b-a,a),d[i]]),
    howmany('综合·趋势判断',f'本年{part}在当地{total}中的比重上升的地区有几个？',names,[v>0 for v in d],'本年部分 × 上年总量大于上年部分 × 本年总量，就说明比重上升','部分增长并不必然带来比重上升。')]
    enforce(F(z-x,x)<5)
    return sheet(r,f'{total}和{part}（{unit}）',['区域','上年全体','上年部分','本年全体','本年部分'],rows,q,info=f'全体指{total}，部分指其中的{part}。四地统计口径一致，地区之间不重叠。')

def restore(r):
    m,u,k,names,f=meta(r)
    a=[r.randint(9,130)*100*f for _ in names]
    g=r.sample([t for t in range(-26,43) if t],len(names))
    b=[x*(100+v)//100 for x,v in zip(a,g)]
    A=sum(a);B=sum(b);i,j=r.sample(range(5),2)
    base,now,rate_i=a[i],b[i],g[i];name=names[i]
    d=[t-s for s,t in zip(a,b)]
    text='上年值为本年值除以（1＋同比增长率）'
    add='、'.join(str(x) for x in a)
    q=[
    val('还原基期',f'{name}上年数值是多少？',base,f'{text}，即 {now} ÷ {scalar(F(100+rate_i,100),2)} = {base}（{u}）。','现期减少时，基期数会大于现期数。',' '+u,[F(now*(100-rate_i),100),now,base+abs(d[i])]),
    val('同比增减量',f'{name}本年同比的变化量为多少？减少记负数。',d[i],f'由同比 {rate_i}%，还原上年值为 {now} ÷ {scalar(F(100+rate_i,100),2)} = {base}。本年减上年为 {d[i]}。','现期量不能直接乘同比增速求增量。',' '+u,[F(now*rate_i,100),-d[i]],low=-10**10),
    val('合计基期',f'上年这 {len(a)} 个{k}合计是多少？',A,f'{text}。依次还原为 {add}，合计为 {A}。','增长率不同，先还原再相加。',' '+u,[B,F(B*500,500+sum(g))]),
    val('基期数量差',f'上年{name}和{names[j]}的数值相差多少？',abs(a[i]-a[j]),f'{text}。两者分别为 {base} 和 {a[j]}，作差取绝对值，得 {abs(a[i]-a[j])}（{u}）。','要比较上年，不能直接将表内两数相减。',' '+u,[abs(b[i]-b[j]),a[i]+a[j]]),
    extreme(r,'基期排序','上年数值最高的是哪个？',names,a,text,'同比大不代表上年数量高。'),
    extreme(r,'增长量比较','本年同比变化量（本年减上年）最大的是哪个？',names,d,'用本年值乘以增长率，再除以（1＋增长率）','若有下降，下降量要记负数。'),
    rate('综合·混合增速',f'所列{k}本年合计比上年合计增长约多少？',F(B-A,A),f'{text}，依次为 {add}。总量从 {A} 变为 {B}，同比约 {pct(F(B-A,A))}。','合计增长率按各自基期数加权。',[F(sum(g),500),F(B-A,B)]),
    val('复合预测',f'若{name}下一年的同比增长率与本年相同，下一年数值约为多少？',F(now*(100+rate_i),100),f'下一期以本年为基数，{now} × {scalar(F(100+rate_i,100),2)} ≈ {scalar(F(now*(100+rate_i),100),0)}。','不变的是增长率，增量不一定相同。',' '+u,[now+d[i],base])]
    return sheet(r,f'本年{m}与增速',[k,f'本年（{u}）','同比（%）'],list(zip(names,b,g)),q,'table',1,'同比增长率为准确值，负数表示同比下降。')

def efficiency(r):
    metric,top,bottom,out=r.choice([
    ('上门服务','服务次数','在岗人数','次/人'),('图书借阅','借阅册次','读者人数','册次/人'),
    ('订单配送','订单数','配送员数','单/人'),('工单处理','处理件数','坐席数','件/席'),
    ('志愿工作','服务小时数','志愿者人数','小时/人'),('课程学习','学习课时','学员人数','课时/人'),
    ('客运服务','载客人次','班次数','人次/班'),('课堂教学','参与人次','场次数','人次/场'),
    ('产线运行','产品件数','设备台数','件/台'),('办件服务','办件总量','窗口数','件/个窗口')])
    names=[k+'组' for k in letters(5)]
    b=r.sample(range(28,390),5)
    a=[r.randint(15,164)*x+r.randrange(x) for x in b]
    k=[F(x,y) for x,y in zip(a,b)]
    i,j=r.sample(range(5),2);n=names[i];v=names[j]
    A=sum(a);B=sum(b)
    rule=f'效率 = {top} ÷ {bottom}'
    unit=' '+out
    compare=F(A-a[i],B-b[i])
    q=[
    val('单项平均',f'{n}的效率约为多少？',k[i],f'{n}用 {a[i]} 除以 {b[i]}，约为 {scalar(k[i],1)} {out}。','注意分子与分母顺序。',unit,[F(A,B),k[j]],dp=1),
    val('加权平均',f'{n}和{v}合并计算，效率约为多少？',F(a[i]+a[j],b[i]+b[j]),f'{top}合计 {a[i]+a[j]}，{bottom}合计 {b[i]+b[j]}。相除约为 {scalar(F(a[i]+a[j],b[i]+b[j]),1)} {out}。','不能直接对组均值求平均。',unit,[(k[i]+k[j])/2,k[i],k[j]],dp=1),
    val('总体平均','五组合起来看，整体效率约为多少？',F(A,B),f'五组总{top}为 {A}，总{bottom}为 {B}，相除得到 {scalar(F(A,B),1)} {out}。','求总计之比，再按要求取近似值。',unit,[sum(k)/5,compare],dp=1),
    val('剔除一组',f'不计{n}，其余四组合起来的效率约为多少？',compare,f'同时扣除分子与分母：({A} − {a[i]}) ÷ ({B} − {b[i]}) ≈ {scalar(compare,1)} {out}。','不能只从分子中剔除该组。',unit,[F(A,B),(sum(k)-k[i])/4,F(A-a[i],B)],dp=1),
    rate('均值相对差',f'以{v}效率为基准，{n}的效率比它高约百分之几？较低记负数。',k[i]/k[j]-1,f'两组效率之比为 ({a[i]} × {b[j]}) ÷ ({b[i]} × {a[j]})，再减 1，约为 {pct(k[i]/k[j]-1)}。','问高百分之几，先取倍数，再减 1。',[k[j]/k[i]-1,F(a[i],a[j])-1]),
    extreme(r,'效率排序','五组中效率最低的是哪一组？',names,k,rule,'总量最少的组不一定效率最低。',lambda x:scalar(x,2),False),
    howmany('综合·均值比较','效率高于整体效率的组有几个？',names,[x>F(A,B) for x in k],f'总量比为 {A}/{B}。将各组的{top}乘以 {B}，与其{bottom}乘以 {A} 比较','用整体效率作比较，不能用五个组效率的简单平均。')]
    enforce(k[i]/k[j]<=6)
    return sheet(r,metric+'情况',['组别',top,bottom],list(zip(names,a,b)),q,info=f'各组之间没有交叉。本题约定，{rule}，单位为{out}。')

def trend(r):
    m,u,k,names,f=meta(r)
    n=6
    first=r.randint(2011,2020)
    a=[r.randint(1800,7100)*f]
    for t in range(n-1):a.append(a[-1]+r.randint(-530,1510)*f)
    enforce(min(a)>0 and a[-1]>a[0])
    d=[b-x for x,b in zip(a,a[1:])];g=[F(v,b) for v,b in zip(d,a)]
    names=[str(first+i)+'年' for i in range(n)]
    cagr=F(str((a[-1]/a[0])**(1/(n-1))-1))
    avg=F(sum(d),n-1)
    least,most=min(a),max(a)
    i=r.randint(1,3)
    q=[
    val('年均增量','末年与首年之间，平均每年增加多少？',avg,f'首尾跨 {n-1} 个年度间隔，年均增量 = ({a[-1]} − {a[0]}) ÷ {n-1} = {scalar(avg,1)}（{u}）。','有 6 个年份，只有 5 段变化。',' '+u,[F(sum(d),n),sum(d)],dp=1),
    rate('累计增长率','末年与首年相比，一共增长约多少？',F(sum(d),a[0]),f'首年为 {a[0]}，末年为 {a[-1]}，总增量为 {sum(d)}。总增量 ÷ 首年值 ≈ {pct(F(sum(d),a[0]))}。','累计增速不必除以间隔年数。',[sum(g),F(sum(d),a[-1])]),
    rate('年均增速','从首年到末年，按复合增长计算，年均增长率约为多少？',cagr,f'令年均增速为 r，有 (1+r) 的 5 次方 = {a[-1]} ÷ {a[0]}。由备选项代入或求五次方根，得 r ≈ {pct(cagr)}。','不能将累计增速直接除以 5。',[F(sum(d),5*a[0]),sum(g)/5,F(str((a[-1]/a[0])**(1/6)-1))],True),
    val('极差','所列年份中，最高值比最低值多多少？',most-least,f'最高值 {most}，最低值 {least}，相差 {most-least}（{u}）。','最高值和最低值未必出现在末年和首年。',' '+u,[sum(d),max(d)]),
    rate('隔年增长',f'{names[i+2]}比{names[i]}增长约多少？',F(a[i+2]-a[i],a[i]),f'隔年比较以 {names[i]} 为基期。{a[i+2]} ÷ {a[i]} − 1 ≈ {pct(F(a[i+2]-a[i],a[i]))}。','相邻两年增速不能直接相加。',[g[i]+g[i+1],g[i+1]]),
    extreme(r,'年度增速比较','从第二年起，哪一年的同比增速最高？',names[1:],g,'用各年相对上一年的增量除以上一年值','增速要考虑上一年的基数。',pct),
    extreme(r,'年度增量比较','从第二年起，哪一年比上一年增加最多？',names[1:],d,'依次用后一年值减前一年值','只看绝对量的增减，不用求百分比。'),
    howmany('综合·逐年变化','从第二年起，数值比上一年下降的年份有几个？',names[1:],[x<0 for x in d],'逐年作差得 '+zhjoin(d)+'，负值表示下降','第一年没有上年资料，不能纳入判断。')]
    return sheet(r,'某市历年'+m,['年份',f'数值（{u}）'],list(zip(names,a)),q,'line')

def cumulative(r):
    m,u,k,_,f=meta(r)
    names=[str(i)+'月' for i in range(1,7)]
    x=[r.randint(160,1400)*f for _ in names]
    y=[t+r.randint(-120,320)*f for t in x]
    a=list(itertools.accumulate(x));b=list(itertools.accumulate(y))
    c=[F(v,u)-1 for u,v in zip(x,y)]
    i,j=r.sample(range(1,6),2)
    s,t=sum(x[3:]),sum(y[3:]);v=b[2]
    q=[
    val('单月值',f'本年{names[i]}当月数值为多少？',y[i],f'{names[i]}末累计 {b[i]}，上月末累计 {b[i-1]}，相减为 {y[i]}（{u}）。','当月值是相邻两个累计值的差。',' '+u,[b[i],x[i],y[i-1]]),
    rate('单月同比',f'本年{names[j]}当月同比增长约多少？',c[j],f'本年同月 {b[j]}−{b[j-1]}={y[j]}，上年同月 {a[j]}−{a[j-1]}={x[j]}。两者相比，增幅约 {pct(c[j])}。','应先分别还原单月值。',[F(b[j],a[j])-1,F(y[j],y[j-1])-1]),
    rate('季度同比','本年第二季度合计比上年同期增长约多少？',F(t,s)-1,f'本年第二季度为 {b[5]}−{b[2]}={t}，上年同期为 {a[5]}−{a[2]}={s}。相除减 1 得 {pct(F(t,s)-1)}。','第二季度是四至六月，不含三月。',[F(b[5],a[5])-1,F(t,v)-1]),
    rate('季度环比','本年第二季度合计比第一季度增长约多少？',F(t,v)-1,f'本年第一季度为 {v}，第二季度为 {b[5]}−{v}={t}。以第一季度为基期，约增长 {pct(F(t,v)-1)}。','环比要与相邻的上一个统计期相比。',[F(t,s)-1,F(v,t)-1]),
    val('月均水平','本年上半年的月均值约为多少？',F(b[5],6),f'六月末累计值 {b[5]} 已是半年总量，除以 6 得 {scalar(F(b[5],6),1)}（{u}）。','把六个累计值相加会重复计算。',' '+u,[F(sum(b),6),F(a[5],6)],dp=1),
    extreme(r,'单月排序','本年当月数值最高的是哪个月份？',names,y,'一月为累计值本身，其他月份用相邻累计值相减','逐月累加与单月高低是两个概念。'),
    extreme(r,'单月增速排序','本年当月同比增速最高的是哪个月份？',names,c,'先将两年累计值各自还原成当月值，再算同比','本年单月值最高的月份不一定同比最快。',pct),
    howmany('综合·单月比较','本年当月数值同比下降的月份有几个？',names,[j<k for j,k in zip(y,x)],'两年单月数值分别为 '+zhjoin(x)+' 和 '+zhjoin(y),'比较对应单月，不能用累计增速代替。')]
    enforce(max(F(t,v),F(v,t))<6)
    return sheet(r,'某地上半年累计'+m+'（'+u+'）',['截至','上年累计','本年累计'],list(zip(names,a,b)),q,'line',2,'表内每项均指当年 1 月起截至该月末的累计量，统计范围不变。')

def shares_whole(r):
    item,unit,pieces=r.choice([
    ('读者借阅量','册次','文学/艺术/科技/历史/其他'),('网购订单量','单','家居/服饰/生鲜/数码/其他'),('出行量','人次','公交/地铁/步行/骑行/其他'),
    ('日均用水量','立方米','生活/工业/农业/生态/其他'),('营业额','万元','粮油/蔬果/肉类/水产/其他'),
    ('入园参观量','人次','亲子游/研学游/团队游/散客游/其他'),('货物发送量','吨','公路/水路/铁路/航空/其他'),
    ('课程报名量','人次','绘画/书法/声乐/摄影/其他'),('五类展览观众数','人次','文物展/科技展/绘画展/摄影展/其他'),
    ('调研问卷回收量','份','东区/南区/西区/北区/中区')])
    names=pieces.split('/')
    p=r.sample(range(8,32),4)
    p.append(100-sum(p))
    enforce(9<=p[-1]<=36 and len(set(p))==5)
    scale=r.randint(22,580);total=scale*100
    amount=[v*scale for v in p]
    i,j,k=r.sample(range(5),3);s,t,w=names[i],names[j],names[k]
    cutoff=r.choice([15,18,20,22])
    rule='每一个百分点对应 '+str(scale)+' '+unit
    q=[
    val('扇区数量',f'{s}类的数量为多少？',amount[i],f'总数为 {total}，{s}占 {p[i]}%。两者相乘得 {amount[i]}（{unit}）。','图中给出的是占比，不是数量。',' '+unit,[amount[j],amount[k]]),
    rate('扇区合计',f'去掉{s}类后，{t}和{w}两类合计占剩余部分约多少？',F(p[j]+p[k],100-p[i]),f'原占比之和 {p[j]+p[k]}%，去掉{s}后还剩 {100-p[i]}%。重新归一，即 {p[j]+p[k]}/{100-p[i]} ≈ {pct(F(p[j]+p[k],100-p[i]))}。','剔除一类后，比较的总体也变小。',[F(p[j]+p[k],100),F(p[j]+p[k],p[i]+p[j]+p[k])],True),
    val('构成数量差',f'{s}和{t}的数量相差多少？',abs(amount[i]-amount[j]),f'两类相差 {abs(p[i]-p[j])} 个百分点。{rule}，相差 {abs(amount[i]-amount[j])}（{unit}）。','百分点之差需要换算成实际数量。',' '+unit,[amount[i]+amount[j],amount[k]]),
    val('扇区倍数',f'{s}的数量为{t}的多少倍？',F(p[i],p[j]),f'同一总量下，数量比等于占比之比。{p[i]} ÷ {p[j]} ≈ {scalar(F(p[i],p[j]),2)} 倍。','“为多少倍”无需减 1。',' 倍',[F(p[j],p[i]),F(p[i],p[j])-1],dp=2,delta=F(24,100)),
    rate('前两位集中度','数量最大的两类合计占比为多少？',F(sum(sorted(p)[-2:]),100),'将份额从大到小排列为 '+zhjoin(str(v)+'%' for v in sorted(p,reverse=True))+'。前两项相加为 '+str(sum(sorted(p)[-2:]))+'%。','只要先找最大两项，再相加即可。',limited=True),
    howmany('高于阈值',f'按题中列示的类别，数量严格大于 {scale*cutoff} {unit}的有几个？',names,[t>cutoff for t in p],f'{scale*cutoff}/{total}={cutoff}%，所以只数占比大于 {cutoff}% 的项','严格大于时，应排除恰好相等的类别。'),
    val('综合·份额联动',f'若{s}的数量翻倍，其他四类数量保持不变，新的总量为多少？',total+amount[i],f'该类原有 {total} × {p[i]}% = {amount[i]}。翻倍意味着增加一份原数量，因此合计为 {total+amount[i]}（{unit}）。','只把增加的部分加到原总量上。',' '+unit,[2*total,total+amount[i]*2])]
    return sheet(r,item+'的构成',['类别','占比（%）'],list(zip(names,p)),q,'pie',1,f'某地这一统计期的{item}共 {total} {unit}，按主类别划分，每条记录只计入一类，份额均为准确值。')

def prices(r):
    volume=r.choice(['瓶装饮料','果蔬礼盒','文创产品','节能灯具','图书套装','茶叶礼盒','手工玩具','运动水杯','竹制文具','鲜花礼盒','咖啡豆'])
    names=['甲店','乙店','丙店','丁店']
    rows=[]
    for name in names:
        a=r.randint(55,610);u=r.randint(12,125)
        b=r.randint(int(a*.78),int(a*1.40))
        v=r.randint(int(u*.81),int(u*1.38))
        rows.append([name,a,u,b,v])
    x=[a*u for n,a,u,b,v in rows];z=[b*v for n,a,u,b,v in rows]
    d=[v-t for v,t in zip(z,x)]
    i=r.randrange(4);s,a,u,b,v=rows[i]
    enforce(a!=b and u!=v)
    A=sum(x);B=sum(z);C=sum(row[3] for row in rows)
    q=[
    val('量价乘积',f'{s}本月的销售额是多少？',z[i],f'销售额 = 销量 × 单价。本月为 {b} × {v} = {z[i]} 元。','本月的数量与单价要一一对应。',' 元',[a*u,b*u,a*v]),
    rate('量价增速',f'{s}本月销售额比上月增长约多少？',F(d[i],x[i]),f'上月为 {a}×{u}={x[i]} 元，本月为 {b}×{v}={z[i]} 元。相除减 1 得 {pct(F(d[i],x[i]))}。','两项增长率直接相加会漏掉交叉项。',[F(v,u)+F(b,a)-2,F(v,u)-1,F(b,a)-1]),
    extreme(r,'销售额增量','销售额的变化量（本月减上月）最大的是哪家店？',names,d,'用本月销量乘本月单价，减去上月销量与单价的乘积','对两个月要分别求乘积。'),
    val('综合·平均成交价','本月四家店合计，每件平均售出价格约为多少？',F(B,C),f'总销售额为 {B} 元，总销量为 {C} 件。相除得到约 {scalar(F(B,C),2)} 元/件。','需要按销量加权。',' 元/件',[F(sum(t[4] for t in rows),4),F(A,C)],dp=2),
    rate('销售集中度',f'本月{s}销售额占四家店销售总额的比重约为多少？',F(z[i],B),f'各店销售额为 '+zhjoin(z)+f' 元。{s}占比 {z[i]} ÷ {B} ≈ {pct(F(z[i],B))}。','销售额占比不同于销量占比。',[F(b,C),F(x[i],A)],True),
    val('控制变量',f'若{s}本月单价保持在上月水平、销量仍取本月实际值，销售额比上月多多少元？减少记负数。',(b-a)*u,f'保持单价 {u} 元，销量变化 {b-a} 件。销售额变化为 ({b}−{a})×{u} = {(b-a)*u} 元。','固定的是上月单价。',' 元',[(b-a)*v,d[i],(v-u)*a],low=-10**9),
    howmany('综合·量价同升','本月销量和单价都高于上月的店有几家？',names,[a<b and u<v for n,a,u,b,v in rows],'需要同时满足本月销量大于上月销量、单价也大于上月单价','注意“都”要求两项同时成立。')]
    return sheet(r,volume+'销售记录',['店铺','上月销量','上月单价','本月销量','本月单价'],rows,q,info='销量以件计，单价为元/件。店铺每月按表中价格销售同类产品，不另计折扣与退货。')

def projects(r):
    typ,un=r.choice([('改造楼栋','栋'),('修复路灯','盏'),('新增车位','个'),('建设驿站','个'),('新增床位','张'),('培训学员','人'),('安装监测点','个'),('改造站点','处'),('排查设备','台')])
    names=[n+'区' for n in letters(5)]
    p=[r.randint(140,970) for _ in names]
    a=[r.randint(int(.26*x),int(.58*x)) for x in p]
    b=[r.randint(int(.62*x),int(1.09*x)) for x in p]
    v=[F(t,x) for t,x in zip(b,p)]
    A,B,P=map(sum,[a,b,p])
    lack=[max(0,x-t) for x,t in zip(p,b)]
    speed=[F(t-x,3) for t,x in zip(b,a)]
    i=r.choice([j for j in range(5) if lack[j]>0] or [0]);enforce(lack[i]>0)
    q=[
    rate('合计完成率','截至 9 月底，五区的合计完成率约为多少？',F(B,P),f'计划总数为 {P}，实际完成 {B}。完成率为 {B} ÷ {P} ≈ {pct(F(B,P))}。','计划数是分母。',[sum(v)/5,F(A,P)]),
    extreme(r,'进度排序','截至 9 月底，完成率最高的是哪个区？',names,v,'完成率等于 9 月底累计量与年度计划量之比','分母并不相同，应求比值。',pct),
    extreme(r,'季度推进速度','第三季度月均完成量最高的是哪个区？',names,speed,'将 9 月末累计完成量减去 6 月末累计完成量，再除以 3','9 月末给的是累计量。',lambda x:scalar(x,1)),
    val('各自达标','各区独立考核，超出部分不能调剂。五区全部达标还至少要完成多少？',sum(lack),'分区计算缺口，已达标的记 0。缺口分别为 '+zhjoin(lack)+f'，合计 {sum(lack)}（{un}）。','不能让一个区超额完成的数量抵消另一个区的缺口。',' '+un,[P-B,P-A,B-A]),
    val('最低月度任务',f'若{names[i]}要在年底达标，且第四季度各月完成量相同，每月至少需完成多少？',math.ceil(lack[i]/3),f'尚缺 {p[i]}−{b[i]}={lack[i]}（{un}），平均分到 3 个月。为保证达标且数量是整数，应向上取整为 {math.ceil(lack[i]/3)}。','问“至少”，不能直接四舍五入。',' '+un,[lack[i]//3,lack[i]]),
    howmany('综合·时间进度','以 75% 为 9 月底的进度线，完成率不低于进度线的区有几个？',names,[x>=F(3,4) for x in v],'比较 9 月底完成量的 4 倍与年计划的 3 倍，前者不小于后者即达线','“不低于”包含相等。'),
    points('完成率增量',f'{names[i]}截至 9 月底的完成率比截至 6 月底提高约多少个百分点？',F(b[i]-a[i],p[i]),f'同一计划数不变，新增完成 {b[i]-a[i]}。除以 {p[i]} 后乘 100，得 {scalar(100*F(b[i]-a[i],p[i]),1)} 个百分点。','分母固定为全年的目标量。',[F(b[i]-a[i],a[i])])]
    return sheet(r,'年度任务 · '+typ+'（'+un+'）',['地区','全年计划','6月底累计','9月底累计'],list(zip(names,p,a,b)),q,'bar',3,'累计量从年初起算，完成率为累计完成量与全年计划之比。')

def series_report(r):
    m,u,k,names,f=meta(r,4)
    part=[r.randint(560,3650)*f for _ in range(4)]
    base=[x+r.randint(-380,640)*f for x in part]
    y=r.randint(2018,2025)
    i,j=r.sample(range(4),2)
    total=sum(part);last=sum(base);a,b,c,d=part
    v=[F(t,x)-1 for t,x in zip(part,base)]
    q=[
    val('文字材料补项',f'本年{names[3]}为多少{u}？',d,f'由合计减去三个已知项。{total}−{a}−{b}−{c} = {d}（{u}）。','先核实列示范围是否穷尽。',' '+u,[total-a-b,total-a-c,base[3]]),
    rate('文字材料增速',f'{names[i]}本年同比增长约多少？',v[i],f'本年{names[i]}为 {part[i]}，上年为 {base[i]}。{part[i]} ÷ {base[i]} − 1 ≈ {pct(v[i])}。','先补上未列出的部分，再计算增速。',[F(total,last)-1,-v[i]]),
    val('综合·文字增量',f'四个{k}本年合计比上年增加多少？减少记负数。',total-last,f'上年四项相加为 {last}。本年合计 {total}，相减得到 {total-last}（{u}）。','只取合计和，不能把其中的部分重复加入。',' '+u,[last-total,part[j]-base[j]],low=-10**11),
    rate('合并份额',f'本年{names[i]}与{names[j]}合计占四个{k}合计的比重约为多少？',F(part[i]+part[j],total),f'先加这两项。({part[i]}+{part[j]})/{total} ≈ {pct(F(part[i]+part[j],total))}。','同一全体下，可以先相加绝对量。',[F(part[i],total),F(base[i]+base[j],last)],True),
    extreme(r,'文字材料现期排序','本年数值最低的是哪个？',names,part,'先用总量减去前面三项，补全最后一项','没被单列的部分也要纳入比较。',str,False),
    extreme(r,'文字材料变动率','本年同比增长率最低的是哪个？',names,v,'先补齐本年四个数值，再除以上年量并减 1','比较的是增速的代数值。',pct,False),
    howmany('综合·文字比较',f'四个{k}中，本年数量超过四个{k}平均值的有几个？',names,[x*4>total for x in part],f'本年平均值为 {total} ÷ 4，将各项乘以 4 后和 {total} 比较','相等不算超过。')]
    lines=f'{y} 年，某地四个{k}的{m}合计 {total} {u}。其中，{names[0]}为 {a} {u}，{names[1]}为 {b} {u}，{names[2]}为 {c} {u}，其余来自{names[3]}。'
    lines+=f'\n上年，{zhjoin(names)}的同一指标依次为 {zhjoin(base)} {u}。本次统计范围、单位与上年一致。'
    return sheet(r,m+'简报',['材料'],[[lines]],q,'text',0)

designs=[
('dg1','总量与增长',two_years,8),('dg2','两期比重',shares,7),('dg3','还原基期',restore,8),
('dg4','平均数与效率',efficiency,7),('dg5','年度趋势',trend,8),('dg6','累计与当期',cumulative,8),
('dg7','扇形图与构成',shares_whole,7),('dg8','量价关系',prices,7),('dg9','项目进度',projects,7),
('dg10','文字资料',series_report,7)]
def build(B,n=300):
    for key,label,gen,forms in designs:
        r=rng(key);rows=[];exhibits=set()
        for _ in range(n*40):
            try:
                group=gen(r)
                art=group[0][10]
                if art in exhibits:continue
                exhibits.add(art)
                for item in group:
                    sig=digest(compact(item[1])+art)
                    assert sig not in B.sigs
                    B.sigs.add(sig)
                    B.families[DATA+'/'+label+'/'+item[0]]+=1
                    if not rows:B.samples.append([DATA,label,item[0],item[1],item[2+int(item[6])],item[7]])
                rows+=group
                if len(rows)==n*5:break
            except Again:continue
        assert len(rows)==5*n
        B.add(key,0,DATA,label,'材料组',rows,forms,f'{n} 份模拟资料，每份配 5 题。','5',level=2)

