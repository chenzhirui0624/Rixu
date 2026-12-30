"""Independent solutions from the actual visible grids and question wording.
Not imported by the builders. Supply a complete study.rxs or tables.rxs."""
from inspect_study import *
from collections import Counter
import re
from fractions import Fraction as F
from decimal import Decimal,getcontext
getcontext().prec=36
def approx(q,d):
    x=F(q)*10**d
    s=1 if x>=0 else -1
    return s*F(int(abs(x)+F(1,2)),10**d)
def growth(new,old):return F(new-old,old)*100
def prod(a,b):return [x*y for x,y in zip(a,b)]
def change(new,old):return [v-u for u,v in zip(old,new)]
def ratios(new,old):return [F(v,u) for u,v in zip(old,new)]
def increments(seq):return change(seq[1:],seq[:-1])
def solve(key,row,art):
    topic,q=row[:2];grid=art['rows']
    def peak(vals,labels,top=True):
        v=(max if top else min)(vals)
        assert vals.count(v)==1
        return labels[vals.index(v)]
    def ask(names):
        indices=sorted([i for i,n in enumerate(names) if n in q],key=lambda i:q.index(names[i]))
        return (indices+[0,0,0])[:3]
    if key=='dg10':
        lead,second=grid[0][0].split('\n')
        names=second.split('，')[1].split('的同一指标')[0].split('、')
        assert len(names)==4
        total=int(re.search('合计 (\\d+)',lead).group(1))
        part=list(map(int,re.findall(r'为 (\d+)',lead)))
        assert len(part)==3
        part.append(total-sum(part))
        base=list(map(int,re.findall(r'\d+',second.split('依次为 ')[1])))
        assert len(base)==4
        i,j,k=ask(names)
        return {'文字材料补项':part[-1],'文字材料增速':(growth(part[i],base[i]),1),
            '综合·文字增量':total-sum(base),'合并份额':(100*F(part[i]+part[j],total),1),
            '文字材料现期排序':peak(part,names,False),'文字材料变动率':peak(ratios(part,base),names,False),
            '综合·文字比较':sum(p*4>total for p in part)}[topic]
    names=[x[0] for x in grid];i,j,k=ask(names)
    a,*rest=map(list,zip(*[[int(x) for x in line[1:]] for line in grid]))
    if key=='dg1':
        b,=rest;d=change(b,a);A=sum(a);B=sum(b)
        return {'整体增长率':(growth(B,A),1),'个体增长率':(growth(b[i],a[i]),1),
            '增量合计':b[i]+b[j]-a[i]-a[j],'增速排序':peak(ratios(b,a),names),
            '增量排序':peak(d,names),'现期比重':(F(b[i]*100,B),1),
            '综合·跑赢平均':sum(z*A>w*B for z,w in zip(b,a)),'增量贡献率':(F(d[i]*100,B-A),1)}[topic]
    if key=='dg2':
        x,b,z=rest
        diff=[100*F(s*t-y*w,w*t) for s,t,y,w in zip(z,a,x,b)]
        return {'比重变化':(diff[i],1),'整体内部构成':(F(100*sum(z),sum(b)),1),
            '构成比较':peak(ratios(z,b),names),'比重升降排序':peak(diff,names),
            '补集数量':b[i]-z[i],'部分增速':(growth(z[i],x[i]),1),'综合·趋势判断':sum(v>0 for v in diff)}[topic]
    if key=='dg3':
        rates,=rest
        base=[F(m*100,100+g) for m,g in zip(a,rates)]
        assert all(x.denominator==1 for x in base)
        return {'还原基期':base[i],'同比增减量':a[i]-base[i],'合计基期':sum(base),'基期数量差':abs(base[i]-base[j]),
            '基期排序':peak(base,names),'增长量比较':peak(change(a,base),names),
            '综合·混合增速':(growth(sum(a),sum(base)),1),'复合预测':F(a[i]**2,base[i])}[topic]
    if key=='dg4':
        b,=rest
        rates=ratios(a,b)
        return {'单项平均':(rates[i],1),'加权平均':(F(a[i]+a[j],b[i]+b[j]),1),'总体平均':(F(sum(a),sum(b)),1),
            '剔除一组':(F(sum(a)-a[i],sum(b)-b[i]),1),'均值相对差':(growth(rates[j],rates[i]),1),
            '效率排序':peak(rates,names,False),'综合·均值比较':sum(x*sum(b)>y*sum(a) for x,y in zip(a,b))}[topic]
    if key=='dg5':
        now=a[-1];old=a[0];intervals=len(a)-1
        pct=((Decimal(now)/Decimal(old))**(Decimal(1)/intervals)-1)*100
        return {'年均增量':(F(now-old,intervals),1),
            '累计增长率':(growth(now,old),1),'年均增速':(pct,1),'极差':max(a)-min(a),
            '隔年增长':(growth(a[i],a[j]),1),'年度增速比较':peak(ratios(a[1:],a[:-1]),names[1:]),
            '年度增量比较':peak(increments(a),names[1:]),'综合·逐年变化':sum(x<0 for x in increments(a))}[topic]
    if key=='dg6':
        b,=rest
        months=increments([0]+b);prev=increments([0]+a)
        return {'单月值':months[i],'单月同比':(growth(months[i],prev[i]),1),
            '季度同比':(growth(sum(months[3:]),sum(prev[3:])),1),
            '季度环比':(growth(sum(months[3:]),sum(months[:3])),1),
            '月均水平':(F(sum(months),len(months)),1),'单月排序':peak(months,names),
            '单月增速排序':peak(ratios(months,prev),names),'综合·单月比较':sum(x<y for x,y in zip(months,prev))}[topic]
    if key=='dg7':
        assert sum(a)==100
        total=int(re.search('共 (\\d+) ',row[-1]).group(1))
        values=[F(x*total,100) for x in a]
        if topic=='高于阈值':return sum(t>int(re.search(r'\d+',q).group()) for t in values)
        return {'扇区数量':values[i],'扇区合计':(F((values[j]+values[k])*100,total-values[i]),1),
            '构成数量差':abs(values[i]-values[j]),'扇区倍数':(values[i]/values[j],2),
            '前两位集中度':sum(sorted(a,reverse=True)[:2]),'综合·份额联动':total+values[i]}[topic]
    if key=='dg8':
        old,b,new=rest;x=prod(a,old);y=prod(b,new)
        return {'量价乘积':y[i],'量价增速':(growth(y[i],x[i]),1),'销售额增量':peak(change(y,x),names),
            '综合·平均成交价':(F(sum(y),sum(b)),2),'销售集中度':(F(y[i]*100,sum(y)),1),
            '控制变量':b[i]*old[i]-x[i],
            '综合·量价同升':sum(q2>q1 and p2>p1 for q1,p1,q2,p2 in zip(a,old,b,new))}[topic]
    if key=='dg9':
        b,c=rest
        return {'合计完成率':(F(sum(c)*100,sum(a)),1),'进度排序':peak(ratios(c,a),names),
            '季度推进速度':peak(change(c,b),names),'各自达标':sum(x for x in change(a,c) if x>0),
            '最低月度任务':(a[i]-c[i]+2)//3,'综合·时间进度':sum(x*4>=y*3 for x,y in zip(c,a)),
            '完成率增量':(F((c[i]-b[i])*100,a[i]),1)}[topic]
    raise AssertionError(key)
def verify(path):
    topics=Counter();sheets=set()
    for group,items in walk(path):
        if not group['key'].startswith('dg'):continue
        assert len(items)%5==0
        for i,row in enumerate(items):
            topic,q=row[:2];a=row[2:6];key=int(row[6])
            art=json.loads(row[10])
            if not i%5:
                assert row[10] not in sheets and len(set(t[0] for t in items[i:i+5]))==5
                sheets.add(row[10])
            else:assert items[i-i%5][10:]==row[10:]
            assert len(a)==len(set(a))==4 and all(a) and 0<=key<4
            wanted=solve(group['key'],row,art)
            if isinstance(wanted,str):
                ok=[v==wanted for v in a]
            else:
                exact=approx(*wanted) if isinstance(wanted,tuple) else approx(wanted,0)
                choices=[F(re.match(r'-?[0-9.]+',v).group()) for v in a]
                ok=[value==exact for value in choices]
            assert sum(ok)==1 and ok[key],(group['key'],i,row,wanted,ok)
            topics[topic]+=1
    assert len(topics)==74
    print('Verified',sum(topics.values()),'items from',len(sheets),'sets;',len(topics),'distinct computations.')
if __name__=='__main__':verify(sys.argv[1] if len(sys.argv)>1 else 'packed/tables.rxs')

