"""Original quantitative aptitude drills. Reverse-generate integral inputs
and compute a second solution or an identity before admitting each item."""
from forge import *
from math import comb, gcd, lcm, isqrt
from itertools import combinations,product,permutations

def jobs(r):return sampleword(r,'核对一批入库单/整理一批档案/扫描一批书稿/完成一项校对任务/加工一批零件/完成一轮设备巡检/录入一批问卷/打包一批订单')
def units(r):return r.choice([('书签','枚'),('帆布袋','个'),('笔记本','本'),('展示架','套'),('标本盒','个'),('纪念章','枚'),('水杯','只'),('台历','本'),('手账','本'),('雨伞','把')])
def logistic(r):return sampleword(r,'仓库/车间/配送站/合作社/工厂/供销社/物流中心/包装厂')
def transport(r):return sampleword(r,'骑行/跑步/步行')
def persons(r):return sampleword(r,'志愿者/工作人员/学员/社员/参观者/队员/读者/同事/员工')
def total(r):
    v=r.randint(4,20);u=r.randint(2,v-1);t=r.randint(3,14);g=math.gcd(v,u)
    x=F(t*v,g);y=F(t*u,g);both=F(x*y,x+y)
    enforce(x<=100 and y<=80 and both.denominator<=13)
    q=jobs(r)
    return one('合作效率',f'{q}，甲独自需要{x}小时，乙独自需要{y}小时。两人从头合作且效率不变，需要多少小时？',frac(both),
         [frac(z) for z in (F(x+y,2),F(x-y,2),F(x*y,x-y),F(y,2),F(x,2))],
         f'每小时合做全任务的 1/{x}＋1/{y}＝{frac(1/both)}。用总量 1 除以效率，可得 {frac(both)} 小时。','相加的是单位时间的完成量，合作用时应小于两人中较短的用时。')
def phased(r):
    a,b=r.sample(range(3,16),2);u=r.randint(2,9);t=r.randint(2,12);v=a*u+(a+b)*t
    return numeric('先单干再合作',f'甲每小时修整{a}册图书，乙每小时修整{b}册。甲先独自工作{u}小时，乙再加入。完成全部{v}册图书，从甲开工算起需几小时？',u+t,
        f'甲先完成 {a}×{u}＝{a*u} 册。剩余 {v-a*u} 册每小时处理 {a+b} 册，还需 {t} 小时。共用 {u+t} 小时。','题目从甲开工计时，要加上甲独自工作的时间。',near=[t,F(v,a),u+F(v,a+b)])
def team_shift(r):
    n=r.randint(5,18);d=r.randint(4,15);x=r.randint(2,8);a=r.randint(1,d-1);b=F(n*(d-a),n+x)
    enforce(b.denominator<=2)
    return numeric('增派人手',f'某队原有{n}人，预计{d}天可{jobs(r)}。全员做满{a}天后又增派{x}人，所有人效率相同。剩余任务需几天？',b,
        f'总量为 {n*d} 人天，剩余 {n*(d-a)} 人天。此时有 {n+x} 人，需 {n*(d-a)}÷{n+x}＝{scalar(b)} 天。','新增人员只参与后半段工作。',near=[b+a,d-a,d],dp=1,delta=F(1,2))
def two_shifts(r):
    m=r.randint(2,10);f=r.randint(2,6);t=r.randint(4,10);z=r.randint(2,8)
    total=(m+f)*t*f;before=m*t*f;after=f*t*f
    unit=sampleword(r,'箱件/传单/快件/包裹/明信片')
    return numeric('效率比',f'甲、乙两组同时分拣{total}份{unit}，效率比为{m}∶{f}。合作完成后，甲组再独立分拣{z}份。甲组共分拣多少份？',before+z,
        f'合作部分甲的份额为 {m}/({m}＋{f})，分到 {before} 份。再加单独完成的 {z} 份，共 {before+z} 份。','追加任务全部归甲，不能一起按比例分。',near=[before,after+z,after])
def pipe(r):
    a=r.randint(11,49);b=r.randint(3,a-2);t=r.randint(3,20);h=r.randint(4,16);n=(a-b)*t+h
    return numeric('注水与排水',f'蓄水池现有{h}立方米水，容量{n}立方米。进水管每分钟进水{a}立方米，出水管每分钟排水{b}立方米。同时开启，几分钟后恰好蓄满？',t,
        f'每分钟净增加 {a}－{b}＝{a-b} 立方米。尚缺 {n-h} 立方米，除以净增量得 {t} 分钟。','先扣除池中的存水，再用进水量减去出水量。',near=[F(n,a-b),F(n,a),F(n-h,a+b)])
def alt(r):
    p,q=r.sample(range(8,37),2);days=r.randint(2,12);first=r.choice([True,False])
    rest=r.randint(1,p if first else q);v=(p+q)*days+(0 if first else p)+rest
    return numeric('轮班协作',f'甲班每天最多整理{p}箱，乙班每天最多整理{q}箱。两班从甲班开始，每天轮换一次，每天只有一班工作。最快能在第几天整理完{v}箱？',days*2+(1 if first else 2),
        f'两天共整理 {p+q} 箱。先做 {days} 个完整周期，余下 {v-(p+q)*days} 箱，'+(f'甲班一天就能完成，所以是第 {days*2+1} 天。' if first else f'甲班一天做不完，还需要乙班接手，故为第 {days*2+2} 天。'),'按两天一组计算后，还要检查最后一个工作日的班次。')
def inverse_job(r):
    q=r.randint(2,9);p=r.randint(1,q-1);k=r.randint(1,6)
    a=q*k*(q-p);b=q*k*p;t=k*p*(q-p);enforce(a!=b and max(a,b)<=128)
    assert F(1,t)-F(1,a)==F(1,b)
    return numeric('由合求单',f'甲、乙合做用{t}天能{jobs(r)}，甲单独做需要{a}天。若乙单独做，需要几天？',b,
         f'乙每天完成任务的 1/{t}－1/{a}＝1/{b}，单独需要 {b} 天。','不能用两个用时之差代替乙的工期。',near=[a-t,a+t,t*2])
def machines(r):
    p,q=r.sample(range(4,18),2);u,v=r.sample(range(2,8),2);t=r.randint(2,10);n=t*(u*p+v*q)
    return numeric('两种设备',f'甲设备每台每小时打包{p}箱，乙设备每台每小时打包{q}箱。启用甲{u}台、乙{v}台，连续{t}小时可打包多少箱？',n,
        f'合计每小时 {u}×{p}＋{v}×{q}＝{u*p+v*q} 箱，乘以 {t} 得 {n} 箱。','两类设备台数不同，应分开计算总效率。',near=[(p+q)*t,(q*u+p*v)*t,n//2])
def plan(r):
    u=r.randint(20,80);a=r.randint(2,12);b=r.randint(1,6);d=r.randint(b+3,25)
    total=(u+a)*(d-b);rem=total-u*d;enforce(rem>0)
    return numeric('进度追赶',f'每天按计划装配{u}台，做{d}天后仍会剩{rem}台。若每天比计划多装配{a}台，完成全部任务比{d}天少几天？',b,
        f'总任务 {u}×{d}＋{rem}＝{total} 台。实际每天完成 {u+a} 台，用时 {d-b} 天，提前 {b} 天。','题目问提前天数，不能直接填实际工期。',near=[d-b,d,a])
def progress(r):
    d=r.randint(5,22);p=r.randint(2,7);a=r.randint(4,16)
    n=d*p*a;m=(d+1)*a
    return percent('效率与时间变化',f'一批共{n}件的产品，原来每小时能做{d*a}件。改进后每小时做{m}件，所需时间比原来约减少百分之几？结果保留一位小数。',F(1,d+1),
        f'总量固定，工期比为 {d*a}/{m}＝{d}/{d+1}，减少比例为 1/{d+1}≈{pct(F(1,d+1))}。','效率的增长率和工期的降幅使用的分母不同。',near=[F(1,d),F(1,d+2),F(1,d-1)],step=1)

def chase(r):
    slow=r.randint(3,15);gap=r.randint(1,7);t=r.randint(2,21);extra=gap*t
    return numeric('同向追及',f'直线路段上，甲、乙沿同一直线同向前进。乙在甲前方{extra}千米，甲每小时行{slow+gap}千米，乙每小时行{slow}千米。两人保持速度，甲几小时后追上乙？',t,
        f'每小时的追近距离是 {slow+gap}－{slow}＝{gap} 千米，用 {extra} 除以 {gap} 得 {t} 小时。','同向追及用速度差，相向相遇用速度和。',near=[F(extra,slow),F(extra,slow+gap),F(extra,2*slow+gap)])
def meet(r):
    x,y=r.sample(range(12,71),2);a=r.randint(1,6);t=r.randint(1,6)
    d=a*x+(x+y)*t
    return numeric('异时出发',f'两地相距{d}千米。甲车先出发，速度为{x}千米/小时。{a}小时后乙车从另一地迎面驶来，速度为{y}千米/小时。两车相遇时，乙车走了多少千米？',y*t,
        f'甲先走 {a*x} 千米，此后相距 {d-a*x} 千米。两车经过 {d-a*x}÷{x+y}＝{t} 小时相遇，乙走 {y*t} 千米。','共同用时从乙车出发算起。',near=[x*(a+t),y*(a+t),x*t])
def avg_trip(r):
    a,b=r.sample(range(11,52),2);d=r.randint(3,43);v=F(2*a*b,a+b)
    enforce(scalar(v)!=scalar(F(a+b,2)))
    return numeric('往返平均速度',f'两地相距{d}千米，往返沿同一路线，不计停留。去程平均速度为{a}千米/小时，回程为{b}千米/小时。全程平均速度约为多少千米/小时？保留一位小数。',v,
         f'总路程为 {2*d} 千米，用时为 {d}/{a}＋{d}/{b} 小时。相除得到 2×{a}×{b}÷{a+b}≈{scalar(v)}。','两段路程相同，用时通常不同，不能取速度的算术平均数。',dp=1,near=[F(a+b,2),min(a,b),F(a+b+1,2)])
def boat(r):
    v=r.randint(10,48);u=r.randint(1,v//3);h=r.randint(2,7);d=(v-u)*h
    return numeric('流水行船',f'客船顺流每小时行{v+u}千米，静水速度为{v}千米/小时，水流速度恒定。逆流行驶{d}千米需要几小时？',h,
        f'流速为 {v+u}－{v}＝{u}，逆流速度为 {v-u} 千米/小时。所以用时为 {d}÷{v-u}＝{h} 小时。','逆流速度应在静水速度上再减一次水流速度。',near=[F(d,v+u),F(d,v),h+1])
def bridge(r):
    speed=r.randint(12,40);a=r.randint(5,14);b=r.randint(10,41);l=speed*a;d=speed*b
    return numeric('列车过桥',f'匀速列车通过一根路旁电线杆用{a}秒，从车头上桥至车尾下桥用{a+b}秒。桥长{d}米，列车长多少米？',l,
        f'过桥路程比过杆多一座桥的长度。速度为 {d}÷({a+b}－{a})＝{speed} 米/秒，车长 {speed}×{a}＝{l} 米。','过桥包含一个车身的长度，不能用桥长直接除以过桥时间。',near=[d,F(d*a,a+b),l+d])
def track(r):
    s=r.randint(2,9);a=r.randint(2,6);sec=r.randrange(30,181,5);distance=a*sec
    return numeric('环形跑道',f'甲、乙从同一点同向匀速出发，速度分别为每秒{s+a}米和{s}米。跑道一圈{distance}米，甲首次套乙一圈需要多少秒？',sec,
        f'套圈时甲多跑一整圈，每秒多跑 {a} 米，追上一圈需 {distance}÷{a}＝{sec} 秒。','比较两人路程之差，不能把甲单独跑一圈视为套圈。',near=[F(distance,2*s+a),F(distance,s+a),F(distance,s)])
def delay(r):
    x=r.randint(30,63);y=x+r.randint(6,30);a=r.randint(1,6);d=x*y//gcd(x,y)*a;enforce(d<750)
    t=F(d,x)-F(d,y)
    return numeric('提速节时',f'班车全程{d}千米。若平均速度由每小时{x}千米提高到每小时{y}千米，行程能缩短多少分钟？',t*60,
        f'原用 {frac(F(d,x))} 小时，现用 {frac(F(d,y))} 小时。节省的 {frac(t)} 小时相当于 {frac(t*60)} 分钟。','最后要将时间差从小时换成分钟。',near=[t,60*F(d,y),60*F(d,x)],delta=30)
def split(r):
    x,y=r.sample(range(18,69),2);t=r.randint(1,4);s=r.randint(1,6);d=t*x+s*y
    return numeric('分段行驶',f'配送车先在市区按每小时{x}千米行驶，再按每小时{y}千米行驶，合计走了{d}千米，共用{t+s}小时。第一段路长多少千米？',t*x,
        f'设第一段走了 t 小时。{x}t＋{y}({t+s}－t)＝{d}，解得 t＝{t}，第一段长 {t*x} 千米。','求的是第一段路程，注意不要误选第二段路程。',near=[s*y,t*y,x*s])
def escalator(r):
    x,y=r.sample(range(3,12),2);x,y=min(x,y),max(x,y);u=r.randint(1,5);t=r.randint(1,6)
    n=(x+u)*(y+u)*t
    return numeric('传送带',f'甲、乙先后沿同一条匀速前行的传送带向前走，相对带面的步速分别为每分钟{x*5}米和{y*5}米，走完全程分别用{(y+u)*t}分钟和{(x+u)*t}分钟。传送带每分钟前进多少米？',5*u,
         f'设带速为 v，两次路程相同，有 ({x*5}＋v)×{(y+u)*t}＝({y*5}＋v)×{(x+u)*t}。解得 v＝{5*u}，两式均得 {n*5} 米。','步速是相对带面的速度，同向时地面速度要加上带速。',near=[5*x,5*y,(y-x)*5],delta=5)


def salt_add(r):
    a,b=sorted(r.sample(range(5,26),2));t=r.randint(4,41);n=a*t;m=b*t
    return numeric('稀释',f'现有{n}克、质量分数为{b}%的盐水。若只加清水，使盐的质量分数降为{a}%，要加多少克水？',m-n,
        f'盐的质量不变，稀释后的总质量为 {n}×{b}%÷{a}%＝{m} 克。扣掉原来的 {n} 克，需要 {m-n} 克水。','稀释后的总质量还要减去原始质量。',near=[m,n,(b-a)*n//100])
def salt_add_grain(r):
    a,b=sorted(r.sample(range(5,34),2));t=r.randint(2,31);n=(100-b)*t;m=(100-a)*t
    return numeric('加糖增浓',f'将纯糖加入{n}克浓度为{a}%的糖水，充分搅拌且无损耗，使浓度达到{b}%。需加入多少克糖？',m-n,
        f'水的质量未变。最后总质量为 {n}×{100-a}%÷{100-b}%＝{m} 克，故加入 {m-n} 克糖。','加入糖后总质量也发生了变化。',near=[F(n*(b-a),100),F(n*(b-a),100-a),m])
def mix(r):
    a,b=sorted(r.sample(range(3,40),2));enforce(b-a>=3)
    c=r.randint(a+1,b-1);k=r.randint(3,30);x=(b-c)*k;y=(c-a)*k
    return numeric('两液混合',f'现有{a}%和{b}%两种糖水，需配成浓度为{c}%的糖水{x+y}克，应取{b}%糖水多少克？',y,
        f'全用低浓度糖水会少糖 {(x+y)}×({c}%－{a}%) 克。每克换成高浓度糖水多糖 {b-a}%，故需高浓度糖水 {x+y}×{c-a}÷{b-a}＝{y} 克。','两种溶液的配比与到混合浓度的差距成反比。',near=[x,F(x+y,2),k])
def evaporation(r):
    a,b=sorted(r.sample(range(3,28),2));t=r.randint(3,42)
    return percent('蒸发减量',f'质量分数为{a}%的糖水原有{t*b}克。蒸发掉{(b-a)*t}克水，无糖析出或损失，剩余糖水的质量分数是多少？',F(b,100),
        f'剩余糖水质量为 {a*t} 克。原有糖 {t*b}×{a}% 克，除以 {a*t} 克后为 {b}%。','蒸发的是水，分子保持不变。',near=[F(a,100),F(b-a,100),F(b+a,100)])
def exchange_salt(r):
    a=r.choice([10,12,15,16,18,20,21,22,24,25,30]);f=r.choice([2,3,4,5,6,8,10]);n=f*r.randint(20,150)
    p=F(f-1,f);c=F(a,100)*p*p
    return percent('多次等量替换',f'现有{n}克浓度为{a}%的糖水。搅匀后倒出{n//f}克，补等质量清水再搅匀。上述操作共做两次，最后的含糖率约为多少？保留一位小数。',c,
        f'每次保留原来糖量的 {f-1}/{f}，总质量始终不变。两次后浓度为 {a}%×({f-1}/{f})²≈{pct(c)}。','第二次倒出的糖水已被稀释，不能把第一次损失简单乘二。',near=[F(a,100)*p,F(a,100)*p**3,F(a,100)*(2*p-1)],step=1)
def ratio(r):
    p,q=r.sample(range(2,15),2);t=r.randint(5,49);x=r.randint(2,t);a=p*t;b=q*t
    return numeric('按比分配',f'甲、乙两站共领取{a+b}份手册，数量比为{p}∶{q}。后来甲转给乙{x}份，乙现在有多少份？',b+x,
        f'乙原有 {a+b}×{q}÷{p+q}＝{b} 份。收到 {x} 份后有 {b+x} 份。','分清转出的一方和接收的一方。',near=[a-x,b,b-x])
def surplus(r):
    k=r.randint(8,65);s=r.randint(2,12);diff=r.randint(1,4);excess=r.randint(2,k-1);n=k*s+excess
    lack=diff*k-excess;o,u=units(r)
    return numeric('盈亏分配',f'把一批{o}分给若干小组。每组分{s}{u}，还剩{excess}{u}。每组分{s+diff}{u}，则缺{lack}{u}。这批{o}有多少{u}？',n,
        f'两种方案相差 {excess+lack} {u}，每组相差 {diff} {u}，共有 {k} 组。总数为 {k}×{s}＋{excess}＝{n} {u}。','盈余和短缺方向相反，两者的绝对值要相加。',near=[k,k*s-excess,k*s,k*(s+diff)])
def ratio_change(r):
    k=r.randint(4,30);x,y=r.sample(range(2,11),2)
    d=r.randint(2,k);sub=F(x*k-d,y*k+d)
    return numeric('转移改比例',f'甲柜与乙柜原有文件数量之比为{x}∶{y}。从甲柜移{d}份到乙柜后，数量比为{sub.numerator}∶{sub.denominator}。两柜共有文件多少份？',(x+y)*k,
        f'设原来各有 {x}t、{y}t 份。({x}t－{d})/({y}t＋{d})＝{frac(sub)}，得 t＝{k}。合计 {x+y}×{k}＝{(x+y)*k} 份。','两柜间转移，文件总量不变。',near=[x*k,y*k,k*(x+y)-d,k*(x+y)+d])
def average(r):
    n=r.randint(8,56);a=r.randint(21,65);k=r.randint(2,14);b=r.randint(a+1,a+24);ans=F(n*a+b*k,n+k)
    return numeric('加权平均',f'一组{n}名{persons(r)}平均年龄{a}岁，新增{k}人平均年龄{b}岁。合并后平均年龄约为多少岁？保留一位小数。',ans,
        f'总年龄为 {n}×{a}＋{k}×{b}＝{n*a+b*k} 岁。除以总人数 {n+k}，平均约为 {scalar(ans)} 岁。','以各组人数作权重，平均值应更接近人数较多组的平均数。',near=[F(a+b,2),a,b],dp=1,delta=F(1,2))
def average_remove(r):
    n=r.randint(4,23);a=r.randint(56,94);d=r.choice([-2,-1,1,2]);v=a-(n-1)*d;enforce(0<v<=100)
    return numeric('移除一人',f'某次百分制测验，{n}人的平均分为{a}分。去掉一人成绩后，其余人的平均分为{a+d}分。去掉的成绩是多少分？',v,
        f'原总分 {n*a} 分，余下 {n-1} 人共 {(n-1)*(a+d)} 分，差为 {v} 分。','先还原两次总分，被去掉的分数不等于平均分之差。',near=[a+n*d,a-n*d,a+d,a],maxval=100)
def price_profit(r):
    p=r.randint(18,96)*5;b=r.choice([20,25,30,35,40,50,60,80]);d=r.choice([70,75,80,85,90,95])
    g=F(100+b,100)*F(d,100)-1;enforce(g>0);item,_=units(r)
    return numeric('定价与折扣',f'一件商品进价{p}元，按进价加价{b}%标价。促销时按标价的{d}%出售，忽略其他成本。每件可盈利多少元？保留两位小数。',g*p,
        f'成交价为 {p}×{100+b}%×{d}%＝{scalar((1+g)*p,2)} 元，减去进价后盈利 {scalar(g*p,2)} 元。','加价和打折的基数不同，变化系数相乘。',dp=2,near=[F(p*b,100),F(p*(b+d-100),100),g*p+p])
def margin(r):
    p,q=r.sample(range(3,22),2);a=r.randint(10,58);m=r.randint(2,20);n=r.randint(3,18)
    c=m*(a+p)+n*(a+q)
    return percent('综合利润率',f'两批货物成本均为每件{a}元，第一批{m}件每件盈利{p}元，第二批{n}件每件盈利{q}元。两批合计利润占总成本的比例约为多少？保留一位小数。',F(m*p+n*q,a*(m+n)),
        f'利润合计 {m*p+n*q} 元，成本共 {a*(m+n)} 元。前者除以后者，得到 {pct(F(m*p+n*q,a*(m+n)))}。','利润率的分母在题干中指定为成本，不是销售收入。',near=[F(m*p+n*q,c),F(p+q,2*a),F(p,a),F(q,a)],high=250)
def equal_sale(r):
    a=r.choice([10,20,25,30,40,50]);v=r.randint(1,36);m,n=100-a,100+a
    target=lcm(m,n)*v//10 if lcm(m,n)%10==0 else lcm(m,n)*v
    c1=F(100*target,n);c2=F(100*target,m);diff=c1+c2-2*target
    return numeric('同价一盈一亏',f'两件商品都卖{target}元，一件比其成本高{a}%，另一件比其成本低{a}%。两件合计亏损多少元？若恰好持平则选0。',diff,
        f'两件成本分别为 {target}÷{n}%＝{frac(c1)} 元和 {target}÷{m}%＝{frac(c2)} 元。成本和减去收入 {2*target} 元，亏 {frac(diff)} 元。','售价相同，进价却不同，百分比相同也不能抵消。',dp=2,near=[0,F(target*a,100),diff/2])
def route_fee(r):
    x=r.randint(2,6);y=r.randint(2,6);fee=r.randint(9,25);dist=r.randint(x+1,x+30);t=r.randint(1,9)
    return numeric('阶梯计费',f'同城配送起步价{fee}元，含前{x}千米。超出部分每千米{y}元，不足一千米按一千米算。运送{dist}.{t}千米，应付多少元？',fee+(dist-x+1)*y,
       f'超出 {dist-x}.{t} 千米，向上取整为 {dist-x+1} 千米。费用 {fee}＋{dist-x+1}×{y}＝{fee+(dist-x+1)*y} 元。','只对超过起步里程的部分向上取整。',near=[fee+(dist-x)*y,fee+dist*y,(dist-x+1)*y])
def coupon(r):
    n=r.randint(16,66)*10;a=r.choice([75,80,85,90,95]);off=r.randint(2,8)*10
    b=F(n*a,100);c=n-off;enforce(abs(b-c)>0)
    return numeric('优惠比较',f'购物满{n}元，可任选一种优惠。甲券按原价的{a}%结算，乙券立减{off}元，两券不叠加。原价正好{n}元，用较优惠的一张能比另一张少付多少元？',abs(b-c),
        f'用甲券实付 {scalar(b)} 元，用乙券实付 {c} 元。两者相差 {scalar(abs(b-c))} 元。','比较两种方案的付款额，不能只报某张券的优惠额。',near=[off,n-b,off+n-b],dp=1)


def lemon(r):
    things=r.sample(['桃子','橙子','苹果','柚子','梨','猕猴桃','柠檬','石榴'],2)
    x=r.randint(1,9);z=r.randint(2,7);a,b=r.sample(range(1,11),2)
    return numeric('两次购买',f'同一摊位上，{x}个{things[0]}和{z}个{things[1]}共{x*a+z*b}元。若{things[0]}再多买{z}个，其余不变，共需{(x+z)*a+z*b}元。一个{things[1]}多少钱？',b,
       f'多买 {z} 个{things[0]}多付 {z*a} 元，故其单价为 {a} 元。扣去 {x*a} 元，余下 {z*b} 元对应 {z} 个{things[1]}，每个 {b} 元。','差额先给出的是第一种水果的单价，还需要代回。',near=[a,b+x,F(x*a+z*b,x+z)])
def chicken(r):
    n=r.randint(12,160);x=r.randint(1,n-1)
    return numeric('鸡兔同笼',f'停车区有两轮车和三轮车共{n}辆，车轮总数为{2*n+x}，不计备用轮。两轮车有多少辆？',n-x,
        f'假设全为三轮车，共有 {3*n} 个轮子。实际少 {n-x} 个，每辆两轮车使总数少一个，故有 {n-x} 辆。','从全是两轮车开始算，会先得到三轮车数量。',near=[x,n-2*x,2*x],maxval=n)
def tickets(r):
    a,b=sorted(r.sample(range(2,11),2));x=r.randint(8,46);y=r.randint(8,42)
    return numeric('团体购票',f'某展成人票{b*5}元，学生票{a*5}元。{x+y}人各买一张，正好花费{(x*b+y*a)*5}元。成人票买了几张？',x,
        f'若全买学生票，费用为 {(x+y)*a*5} 元。实际多 {x*(b-a)*5} 元，每张成人票多 {(b-a)*5} 元，相除得 {x} 张。','票款增加额除以两种票的差价，得到的是高价票张数。',near=[y,x+y,F(x*b+y*a,b)],maxval=x+y)
def age(r):
    x=r.randint(6,26);u=r.randint(1,15);k=r.choice([2,3,4]);v=(x+u)*k-u;enforce(18<=v-x<=48 and v<=67)
    return numeric('年龄差不变',f'姐姐的孩子今年{x}岁。{u}年后，姐姐的年龄是孩子当时年龄的{k}倍。姐姐今年多大？',v,
        f'{u}年后孩子 {x+u} 岁，姐姐为 {k}×{x+u}＝{v+u} 岁。往回推 {u} 年，姐姐今年 {v} 岁。','要把两个人的年龄都移到同一个时间点。',near=[v+u,x*k,k*x+u,v-x])
def two_sets(r):
    both=r.randint(2,22);a=r.randint(7,52);b=r.randint(5,48);none=r.randint(1,15);x,y=r.sample(['游泳','跑步','书法','摄影','舞蹈','骑行','围棋','剪纸','陶艺'],2)
    return numeric('两集合容斥',f'在{both+a+b+none}名学员中，报名{x}的有{a+both}人，报名{y}的有{b+both}人，两项都没报的有{none}人。两项都报的有几人？',both,
        f'至少报一项的有 {a+b+both} 人。两项人数相加后，重叠的计了两次，故两项都报的有 {a+both}＋{b+both}－{a+b+both}＝{both} 人。','求并集时要先扣除两项都未报名的学员。',near=[both-none,both+none,a+b,none])
def three_sets(r):
    a,b,c,d,e,f,t=(r.randint(2,22) for _ in range(7));n=a+b+c+d+e+f+t
    k=a+d+e+t;l=b+d+f+t;m=c+e+f+t
    return numeric('三集合容斥',f'{n}人都至少参加了甲、乙、丙三类活动中的一类。参加甲、乙、丙的人数依次为{k}、{l}、{m}。同时参加甲乙、甲丙、乙丙的人数分别为{d+t}、{e+t}、{f+t}，均包含三类都参加者。三类都参加的有多少人？',t,
        f'根据容斥关系，三类都参加的人数为 {n}－({k}＋{l}＋{m})＋({d+t}＋{e+t}＋{f+t})＝{t}。','两两重叠都包括三类共同的部分，减去三对后需要再加一次。',near=[d+e+f,d+t,e+t,f+t])
def at_least(r):
    n=r.randint(37,120);a=r.randint(4,n//3);b=r.randint(4,n//3);ca,cb=r.sample(['英语','法语','日语','德语','西班牙语','俄语'],2)
    return numeric('交集下界',f'{n}名译员中，有{n-a}人能用{ca}工作，有{n-b}人能用{cb}工作。能同时使用这两门语言工作的至少有多少人？',n-a-b,
        f'尽量让两群人覆盖全部 {n} 人，重叠人数最少为 {n-a}＋{n-b}－{n}＝{n-a-b} 人。','求最少重合，不能直接取人数较少的一组。',near=[min(n-a,n-b),a+b,abs(a-b)],maxval=n)
def only_two(r):
    a,b,c=r.randint(7,26),r.randint(8,39),r.randint(3,16);p=a+b+c
    what=sampleword(r,'比赛/科目/培训/项目/课程')
    return numeric('按人次计数',f'每人从三项{what}中至少选一项，共{p}人报名，累计{a+2*b+3*c}人次。其中{c}人三项都选。恰好选两项的有几人？',b,
        f'每人先计一次，多出 {b+2*c} 人次。三项都选者各多计两次，再扣 {2*c} 人次，余下 {b} 人各多计一次。','三项都选者在总人数以外多贡献两个人次。',near=[b+2*c,b+c,b-c,a])
def row_seats(r):
    n=r.randint(4,16);first=r.randint(8,32);step=r.randint(1,5);s=n*(2*first+(n-1)*step)//2
    assert s==sum(first+i*step for i in range(n))
    return numeric('等差数列求和',f'小剧场共有{n}排座位。第一排{first}个座位，以后每一排都比前一排多{step}个。共有多少个座位？',s,
        f'末排有 {first}＋{n-1}×{step}＝{first+(n-1)*step} 个。用首末两排的和乘排数再除以 2，得到 {s} 个。','从第一排到最后一排共增加排数减一次。',near=[n*(first+step),s+n*step,s-n*step])
def batch(r):
    n=r.randint(50,430);k=r.randint(4,21);enforce(n%k>0)
    return numeric('向上取整',f'把{n}名{persons(r)}分批送入展厅，每批最多{k}人。任何人都只进入一次，至少需要分几批？',math.ceil(n/k),
        f'{n}÷{k}＝{n//k} 余 {n%k}，余下的人仍需一批，所以最少 {n//k+1} 批。','商有余数就必须再开一批。',near=[n//k,n//k+2,n%k])
def draw_socks(r):
    n=r.randint(3,15);m=r.randint(2,14);u=r.randint(m,29)
    return numeric('最不利情形',f'袋中有{n}种颜色的签，每种各{u}支。每次任意抽取一支且不放回。要保证至少有{m}支同色，最少需抽多少支？',n*(m-1)+1,
        f'最不利时每种颜色各抽到 {m-1} 支，共 {n*(m-1)} 支，仍未达标。再抽 1 支必有一种达到 {m} 支。','“保证”要求检查最不利情况，不能按平均运气估计。',near=[n*m,n*(m-1),n+m-1])
def tree_line(r):
    k=r.randint(3,13);n=r.randint(8,57);l=n*k;two=r.choice([True,False])
    return numeric('植树问题',f'一条长{l}米的直路，沿路的{"两侧" if two else "一侧"}每隔{k}米栽一棵树，起点和终点均栽树。共需多少棵树？',(n+1)*(2 if two else 1),
        f'每侧有 {l}÷{k}＝{n} 个间隔，两端都栽，每侧 {n+1} 棵。'+(f'两侧合计 {2*(n+1)} 棵。' if two else '只计题目指定的一侧。'),'直线上两端都有树，棵数比间隔数多一。',near=[n,n+1,2*n,2*(n-1)])
def closed(r):
    a=r.randint(5,17);b=r.randint(7,26);step=r.randint(3,11);u=r.choice(['彩旗','路灯','花盆','反光标记'])
    return numeric('闭合路线',f'在长{a*step}米、宽{b*step}米的矩形场地边界上，每隔{step}米布置一处{u}，四角都要布置。共布置多少处？',2*(a+b),
        f'周长为 {2*(a+b)*step} 米，是间距的 {2*(a+b)} 倍。闭合一圈，起点也是终点，布置 {2*(a+b)} 处。','相邻两边共用一个角，不能把各边端点重复相加。',near=[2*(a+b)+4,2*(a+b)+1,a+b])
def periodic(r):
    a,b=r.sample(range(3,22),2);t=r.randint(51,201);n=lcm(a,b);enforce(n<=t and t//n<=18)
    return numeric('周期重合',f'两台设备分别每隔{a}分钟和{b}分钟提示一次。现在同时提示。从现在之后的{t}分钟内，包含第{t}分钟末，但不含此刻，还会同时提示几次？',t//n,
        f'两个周期的最小公倍数是 {n} 分钟。正整数倍中不超过 {t} 分钟的有 {t//n} 个。','不要把此刻的提示也算进去。',near=[t//n+1,t//n-1,t//(a+b)])
def rem(r):
    m,n=r.sample(range(3,15),2);enforce(gcd(m,n)==1);v=r.randint(max(m,n)+1,m*n-1)
    a=v%m;b=v%n;enforce(a*b>0 and a!=b)
    answer=next(i for i in range(1,m*n) if i%m==a and i%n==b)
    assert v==answer
    return numeric('余数枚举',f'一批卡片，每{m}张一摞余{a}张，每{n}张一摞余{b}张。这批卡片最少有多少张？',v,
        f'从 {a} 开始每次加 {m}，依次检验除以 {n} 的余数。第一次满足的是 {v}，它等于 {m}×{v//m}＋{a}，也等于 {n}×{v//n}＋{b}。','符合条件的总数可能不止一个，需取正整数中的最小值。',near=[v+m*n,v+n,v+m,v-m])


def probability(r):
    a,b=r.sample(range(2,23),2);k=r.choice([2,3]);enforce(a>=k)
    n=a+b;v=F(comb(a,k),comb(n,k))
    return one('不放回抽样',f'不透明盒中有{a}个红球和{b}个蓝球，除颜色外完全相同。等可能地不放回抽取{k}个球，全部为红球的概率是多少？',frac(v),
        [frac(x) for x in (F(a,n)**k,F(a,n),1-v,F(comb(b,k),comb(n,k)),F(a-1,n-1),F(b,n)) if 0<x<1],
        f'全部组合数为 {comb(n,k)}，从 {a} 个红球中抽 {k} 个的组合数为 {comb(a,k)}，两者相除并约分得 {frac(v)}。','不放回抽样时，每次抽取后的总数和红球数都会改变。')
def prob_any(r):
    a,b=r.sample(range(3,23),2);k=r.choice([2,3,4]);enforce(b>=k)
    n=a+b;v=1-F(comb(b,k),comb(n,k))
    return one('正难则反',f'一箱{n}件样品中有{a}件贴了蓝标，其余无标签。等可能地一次抽出{k}件，至少有一件带蓝标的概率是多少？',frac(v),
        [frac(x) for x in (1-v,F(a*comb(b,k-1),comb(n,k)),F(a,n),1-F(b,n)**k,F(comb(a,k),comb(n,k)),F(b,n)) if 0<x<1],
        f'反面是抽出的 {k} 件全无标签。其概率为 {comb(b,k)}/{comb(n,k)}，用 1 减去这个概率得 {frac(v)}。','“至少一个”的反面是“一个也没有”。')
def choose(r):
    m=r.randint(4,12);n=r.randint(4,16);a=r.randint(1,3);b=r.randint(1,3);k=comb(m,a)*comb(n,b);enforce(k<6000)
    return numeric('分类分步',f'从{m}名编辑和{n}名记者中选{a+b}人组成采编小组，两类人员互不重叠，要求恰有{a}名编辑。组内不分职务，共有多少种选法？',k,
        f'{m}名编辑中选 {a} 名有 {comb(m,a)} 种，{n}名记者中选 {b} 名有 {comb(n,b)} 种。相乘得 {k} 种。','两步都要执行，用乘法。组内不分职务，不额外排列。',near=[comb(m,a)+comb(n,b),k*2,comb(m+n,a+b)])
def leaders(r):
    m=r.randint(5,24);w=r.randint(2,6);f=r.randint(1,min(5,m-2));v=(m-f)*(m-1)*comb(m-2,w-2);enforce(w<=m-1 and v<180000)
    return numeric('指定职务',f'从{m}人中选{w}人，设组长、副组长各一名，其他成员不区分职务。已知{f}人不能担任组长，其余职务均无限制。共有多少种结果？',v,
        f'先选组长有 {m-f} 种，副组长有 {m-1} 种。再从余下 {m-2} 人中任选 {w-2} 名，共 {m-f}×{m-1}×{comb(m-2,w-2)}＝{v} 种。','不能当组长的人仍可当副组长。',near=[m*(m-1)*comb(m-2,w-2),v//2,comb(m,w)])
def spaced(r):
    n=r.randint(8,36);k=r.randint(2,min(n//2,6));v=comb(n-k+1,k);enforce(v<24000)
    return numeric('不相邻选位',f'一排有{n}个连续编号的车位，从中选{k}个设为充电车位，任意两个都不得相邻。共有多少种选择？',v,
         f'将选中的位置从小到大排列，第 i 个位置减去 i－1，恰好对应从前 {n-k+1} 个位置任选 {k} 个，因此有 {v} 种。','先为相邻的两个入选位置之间各预留一个空位。',near=[comb(n,k),comb(n-k,k),comb(n-k+2,k)])
def distribute(r):
    k=r.randint(3,7);m=r.randint(1,6);n=k*m+r.randint(2,17);left=n-k*m;v=comb(left+k-1,k-1)
    return numeric('隔板法',f'{n}张完全相同的票分给{k}个不同的小组，每组至少{m}张，全部分完。不同的分配方案有多少种？',v,
        f'先给每组 {m-1} 张，剩余 {left+k} 张，每组至少再得 1 张。在 {left+k-1} 个空隙中选 {k-1} 个放隔板，得到 {v} 种。','使用正整数隔板法时，先把每组下限变成 1，而不是 0。',near=[comb(left+k,k),comb(left+k-2,k-1),comb(n-1,k-1)])
def grid(r):
    a,b=r.randint(3,9),r.randint(3,10);x=r.randint(1,a-1);y=r.randint(1,b-1)
    p=comb(x+y,x);q=comb(a+b-x-y,a-x);v=p*q
    return numeric('必经点路径',f'沿方格线从西南角到东北角，只能向东或向北走。共须向东{a}格、向北{b}格。若必须经过起点以东{x}格、以北{y}格的交点，共有多少种走法？',v,
        f'到指定点的前段有 {p} 种走法，后段有 {q} 种走法。两段自由搭配，共 {p}×{q}＝{v} 种。','在必经点拆成两段，各段按东移步数选择位置。',near=[comb(a+b,a),p+q,comb(a+b,a)-v])
def subset(r):
    m,n=r.sample(range(3,18),2);k=r.randint(2,5);v=comb(m+n,k)-comb(n,k);enforce(k<=n and v<40000)
    return numeric('至少一名',f'从{m}名有经验的志愿者与{n}名新志愿者中选{k}人值班，不分岗位。至少包含一名有经验者的选法有多少种？',v,
        f'所有组合有 {comb(m+n,k)} 种，从新人中选 {k} 名有 {comb(n,k)} 种。二者相减得 {v} 种。','不能先选一名有经验者再随意补人，那样会重复计数。',near=[comb(m+n,k),m*comb(m+n-1,k-1),m*comb(n,k-1)])
def square_cut(r):
    k=r.randint(2,17);a,b=r.sample(range(2,21),2);enforce(gcd(a,b)==1)
    return numeric('最大整切',f'将长{max(a,b)*k}厘米、宽{min(a,b)*k}厘米的长方形纸板裁成若干大小相同的正方形，边与纸板平行，且无剩余。最少能裁成几块？',a*b,
        f'正方形最大边长是两边的最大公因数 {k} 厘米。沿两边分别裁成 {max(a,b)} 和 {min(a,b)} 段，共 {a*b} 块。','最大公因数是小正方形的边长，题目要的是数量。',near=[k,a+b,2*(a+b),a*b*k])
def border(r):
    x=r.randint(12,55);y=r.randint(17,64);p=r.randint(1,4);v=x*y-(x-2*p)*(y-2*p)
    return numeric('环形面积',f'长{x}米、宽{y}米的长方形场地，沿内部四边铺设等宽{p}米的步道。步道总面积是多少平方米？',v,
         f'中间未铺的区域长宽分别为 {x-2*p} 米和 {y-2*p} 米。用外框面积减去内框面积，得到 {x*y}－{(x-2*p)*(y-2*p)}＝{v} 平方米。','直接用周长乘宽会把四个角各重复算一次。',near=[2*(x+y)*p,v-4*p*p,(x-2*p)*(y-2*p)])
def box(r):
    a,b,h=r.sample(range(5,29),3);x=r.randint(1,5);v=2*a*b+2*(a+b)*h;openbox=r.choice([0,1]);v-=a*b*openbox
    return numeric('长方体表面积',f'制作{x}个相同的{"无盖" if openbox else "封闭"}长方体纸盒，底面长{a}厘米、宽{b}厘米，高{h}厘米。不计黏合和损耗，至少需要多少平方厘米纸板？',x*v,
         f'每个盒子包含 {2-openbox} 个底面大小的面，另有四个侧面。单个面积为 {2-openbox}×{a*b}＋2×{a+b}×{h}＝{v}，合计 {x*v} 平方厘米。','先看是否有上盖，再分清表面积与体积。',near=[x*(v+a*b),x*(v-a*b),v,a*b*h*x])
def cylinder(r):
    a=r.randint(2,14);h=r.randint(3,36);copies=r.randint(1,7);v=F(314*a*a*h*copies,100)
    return numeric('圆柱容积',f'{copies}个相同圆柱形容器，内直径{a*2}厘米，内高{h}厘米。全部装满水，共能装多少毫升？π取3.14。',v,
        f'半径为 {a} 厘米。总体积为 {copies}×3.14×{a}²×{h}＝{scalar(v,2)} 立方厘米，即 {scalar(v,2)} 毫升。','给出的是直径，底面积要用半径的平方计算。',dp=2,near=[4*v,2*v,v/copies,v/2])
def painted(r):
    a,b,c=r.sample(range(4,22),3);kind=r.choice([1,2,0]);v=[(a-2)*(b-2)*(c-2),2*((a-2)*(b-2)+(b-2)*(c-2)+(c-2)*(a-2)),4*(a+b+c-6)][kind]
    name=['没有面涂色','恰好一面涂色','恰好两面涂色'][kind]
    why=[f'去掉六个外表面的表层，内部剩下 {a-2}×{b-2}×{c-2}',f'每个面去掉四周棱上的小块，再把三组相对面的数量相加，得 2×({(a-2)*(b-2)}＋{(b-2)*(c-2)}＋{(c-2)*(a-2)})',f'每条棱去掉两个端点，每种长度的棱有四条，得 4×({a-2}＋{b-2}＋{c-2})'][kind]
    return numeric('表面涂色',f'用棱长1厘米的小正方体无缝拼成长宽高分别为{a}、{b}、{c}厘米的长方体，将大长方体六个面都涂色。拆开后，{name}的小正方体有多少个？',v,
         why+f'＝{v} 个。','角上的小正方体有三个面涂色，棱上去掉角的有两个面涂色。',near=[a*b*c,4*(a+b+c),2*(a*b+b*c+c*a),8],maxval=a*b*c)
def similar(r):
    x,y=sorted(r.sample(range(2,12),2));n=r.randint(3,50);v=y*y*n
    return numeric('相似面积',f'两块形状相似的三角形展板，对应边长之比为{x}∶{y}。小展板面积为{x*x*n}平方厘米，大展板面积是多少平方厘米？',v,
        f'对应边长扩大为原来的 {y}/{x}，面积比是边长比的平方。因此大展板面积为 {x*x*n}×{y*y}÷{x*x}＝{v}。','相似图形的面积比要对长度比平方。',near=[x*y*n,n*y**3//x,v+x*x*n])
def clock(r):
    a=r.randint(1,12);b=r.randint(1,59);d=abs(F(30*a)+F(b,2)-6*b);v=min(d,360-d)
    return numeric('时钟夹角',f'标准指针钟显示{a}点{b:02d}分。此时分针和时针之间的较小夹角是多少度？',v,
        f'从12点方向顺时针计，分针转到 {6*b}°，时针转到 {scalar(F(30*a)+F(b,2))}°。取差的绝对值和它相对360°的补足量中较小者，得到 {scalar(v)}°。','时针每分钟还向前走0.5度。',dp=1,near=[abs(30*a-6*b),abs(v-15),v+30,180-v],maxval=180)
def dates(r):
    import datetime
    d=datetime.date(2025,1,1)+datetime.timedelta(days=r.randint(0,1800));m=r.randint(18,350)
    names=list('一二三四五六日');k=d.weekday();v=(k+m)%7
    assert v==(d+datetime.timedelta(days=m)).weekday()
    return one('星期推算',f'已知{d.year}年{d.month}月{d.day}日是星期{names[k]}。以这一天为第0天，过{m}天是星期几？','星期'+names[v],
        ['星期'+names[(v+i)%7] for i in (1,-1,2)],
        f'星期按7天循环，{m}÷7 的余数为 {m%7}。从星期{names[k]}顺延 {m%7} 天，得到星期{names[v]}。','指定日期是第0天，不把当天算作已过去一天。')
def build(B):
    B.exercises('hours',MATH,'工程与效率',[total,phased,team_shift,two_shifts,pipe,alt,inverse_job,machines,plan,progress],240)
    B.exercises('travel',MATH,'行程与速度',[chase,meet,avg_trip,boat,bridge,track,delay,split,escalator],240)
    B.exercises('sugar',MATH,'浓度与混合',[salt_add,salt_add_grain,mix,evaporation,exchange_salt],240)
    B.exercises('ratio',MATH,'比例与平均',[ratio,surplus,ratio_change,average,average_remove],240,level=1)
    B.exercises('cost',MATH,'价格与利润',[price_profit,margin,equal_sale,route_fee,coupon],[240,240,160,240,240])
    B.exercises('eq',MATH,'方程与年龄',[lemon,chicken,tickets,age],240,level=1)
    B.exercises('union',MATH,'集合与容斥',[two_sets,three_sets,at_least,only_two],240)
    B.exercises('limit',MATH,'数列与最值',[row_seats,batch,draw_socks,tree_line,closed],240,level=1)
    B.exercises('times',MATH,'周期与余数',[periodic,rem,clock,dates],240)
    B.exercises('select',MATH,'概率与组合',[probability,prob_any,choose,leaders,spaced,distribute,grid,subset],[240,240,240,240,100,240,240,240],level=3)
    B.exercises('solid',MATH,'几何与空间',[square_cut,border,box,cylinder,painted,similar],240)

