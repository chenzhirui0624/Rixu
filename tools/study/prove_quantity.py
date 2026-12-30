"""Independently read the published wording. Avoid using the generator's
chosen variables. Try exhaustive counts, conservation checks or exact
fractions before comparing with each of the four displayed choices."""
import datetime,math,re,functools
from fractions import Fraction as F
from itertools import product
def close(exact,places):
    step=10**places
    q=F(exact)*step
    return F((2*q.numerator+q.denominator)//(2*q.denominator),step)
def perm(n,k):return math.prod(range(n-k+1,n+1))
def pick(n,k):return perm(n,k)//math.factorial(k) if k>=0 else 0
@functools.lru_cache(None)
def spaced(n,k):
    if k==0:return 1
    if n<1:return 0
    return spaced(n-1,k)+spaced(n-2,k-1)
@functools.lru_cache(None)
def split(n,k):
    if k==1:return 1
    return sum(split(n-i,k-1) for i in range(n+1))
def check(row):
    t,q,*rest=row
    options,key=rest[:4],int(rest[4])
    def val(v):
        if v.endswith('%'):return F(v[:-1])
        if v.startswith('星期'):return '一二三四五六日'.index(v[2])
        return F(v)
    choices=list(map(val,options))
    assert len(set(choices))==4
    nums=[F(x) if '.' in x else int(x) for x in re.findall(r'\d+(?:\.\d+)?',q)]
    a,b,c,d,e,f,g=(nums+[0]*7)[:7]
    if t=='合作效率':v=F(a*b,a+b)
    elif t=='先单干再合作':v=F(d+b*c,a+b)
    elif t=='增派人手':v=F(a*(b-c),a+d)
    elif t=='效率比':v=a-F(a*c,b+c)+d
    elif t=='注水与排水':v=next(k for k in range(1,100) if a+k*c-d*k==b)
    elif t=='轮班协作':v=next(k for k in range(1,80) if a*((k+1)//2)+b*(k//2)>=c)
    elif t=='由合求单':v=next(k for k in range(1,300) if (b+k)*a==b*k)
    elif t=='两种设备':v=sum([a*e]*c+[b*e]*d)
    elif t=='进度追赶':v=next(k for k in range(b) if (a+d)*(b-k)==a*b+c)
    elif t=='效率与时间变化':v=close(100*(F(a,b)-F(a,c))/F(a,b),1)
    elif t=='同向追及':v=next(k for k in range(1,100) if k*b==a+c*k)
    elif t=='异时出发':v=d*next(k for k in range(1,60) if b*(k+c)+k*d==a)
    elif t=='往返平均速度':v=close(2*a/(F(a,b)+F(a,c)),1)
    elif t=='流水行船':v=F(c,2*b-a)
    elif t=='列车过桥':v=next(k*a for k in range(1,200) if k*b==k*a+c)
    elif t=='环形跑道':v=next(k for k in range(1,400) if a*k==b*k+c)
    elif t=='提速节时':v=F(60*a*(c-b),b*c)
    elif t=='分段行驶':v=a*next(k for k in range(d+1) if a*k+(d-k)*b==c)
    elif t=='传送带':v=next(k for k in range(1,160) if (k+a)*c==(k+b)*d)
    elif t=='稀释':v=next(k for k in range(1,2000) if a*b==c*(a+k))
    elif t=='加糖增浓':v=next(k for k in range(1,2000) if a*b+k*100==c*(a+k))
    elif t=='两液混合':v=next(k for k in range(d+1) if k*b+(d-k)*a==d*c)
    elif t=='蒸发减量':v=F(a*b,b-c)
    elif t=='多次等量替换':
        left=F(a*b,100)
        for _ in range(2):left-=c*left/a
        v=close(100*left/a,1)
    elif t=='按比分配':v=F(a*c,b+c)+d
    elif t=='盈亏分配':v=next(k*a+b for k in range(1,100) if k*a+b==k*c-d)
    elif t=='转移改比例':v=next(k*(a+b) for k in range(1,301) if (k*a-c)*e==(k*b+c)*d)
    elif t=='加权平均':v=close(F(sum([b]*a+[d]*c),a+c),1)
    elif t=='移除一人':v=next(k for k in range(101) if c*(a-1)+k==a*b)
    elif t=='定价与折扣':v=close(F(a*(100+b)*c,10000)-a,2)
    elif t=='综合利润率':v=close(F((b*c+d*e)*100,a*(b+d)),1)
    elif t=='同价一盈一亏':v=close(F(2*a*b*b,10000-b*b),2)
    elif t=='阶梯计费':v=a+math.ceil(d-b)*c
    elif t=='优惠比较':v=abs(c-F(a*(100-b),100))
    elif t=='两次购买':v=next(y for y in range(1,31) for x in range(1,31) if a*x+b*y==c and (a+d)*x+b*y==e)
    elif t=='鸡兔同笼':v=next(k for k in range(a+1) if 2*k+3*(a-k)==b)
    elif t=='团体购票':v=next(k for k in range(c+1) if k*a+(c-k)*b==d)
    elif t=='年龄差不变':v=next(k for k in range(100) if (a+b)*c==k+b)
    elif t=='两集合容斥':v=next(k for k in range(a+1) if b-k+c+d==a)
    elif t=='三集合容斥':
        v=next(k for k in range(min(e,f,g)+1) if b-e-f+k+c-e-g+k+d-f-g+k+(e-k)+(f-k)+(g-k)+k==a)
    elif t=='交集下界':v=next(k for k in range(min(b,c)+1) if b+c-k<=a)
    elif t=='按人次计数':v=next(k for k in range(a+1) if k*2+c*3+(a-k-c)==b)
    elif t=='等差数列求和':v=sum(range(b,b+c*a,c))
    elif t=='向上取整':v=next(k for k in range(1,a+1) if k*b>=a)
    elif t=='最不利情形':v=a*(c-1)+1
    elif t=='植树问题':v=len(range(0,a+1,b))*(2 if '两侧' in q else 1)
    elif t=='闭合路线':v=sum(len(range(0,k,c)) for k in [a,a,b,b])
    elif t=='周期重合':v=sum(k%a==0 and k%b==0 for k in range(1,c+1))
    elif t=='余数枚举':v=min(k for k in range(1,a*c+1) if k%a==b and k%c==d)
    elif t=='时钟夹角':v=abs((F(b*11,2)-a*30+180)%360-180)
    elif t=='星期推算':v=(datetime.date(a,b,c).weekday()+e)%7
    elif t=='不放回抽样':v=F(perm(a,c),perm(a+b,c))
    elif t=='正难则反':v=1-F(perm(a-b,c),perm(a,c))
    elif t=='分类分步':v=pick(a,d)*pick(b,c-d)
    elif t=='指定职务':v=pick(a,b)*b*(b-1)-c*pick(a-1,b-1)*(b-1)
    elif t=='不相邻选位':v=spaced(a,b)
    elif t=='隔板法':v=split(a-b*c,b)
    elif t=='必经点路径':
        paths=[0]*(a+1);paths[0]=1
        for y in range(b+1):
            for x in range(a+1):
                if x>0:paths[x]+=paths[x-1]
                if x+y==c+d and x!=c:paths[x]=0
        v=paths[a]
    elif t=='至少一名':v=sum(pick(a,k)*pick(b,c-k) for k in range(1,c+1))
    elif t=='最大整切':v=min((a//i)*(b//i) for i in range(1,min(a,b)+1) if not (a%i or b%i))
    elif t=='环形面积':v=2*c*a+2*c*(b-2*c)
    elif t=='长方体表面积':v=a*(2*b*d+2*c*d+(1 if '无盖' in q else 2)*b*c)
    elif t=='圆柱容积':v=a*b*b*c*d/4
    elif t=='表面涂色':
        k=2 if '两面' in q else 1 if '一面' in q else 0
        v=sum((int(x in [0,b-1])+int(y in [0,c-1])+int(z in [0,d-1]))==k for x,y,z in product(range(b),range(c),range(d)))
    elif t=='相似面积':v=F(c*b*b,a*a)
    else:raise KeyError(t)
    assert sum(o==v for o in choices)==1 and choices[key]==v,(t,q,options,key,str(v))
if __name__=='__main__':
    import sys
    if len(sys.argv)>1:
        from inspect_study import walk
        count=families=0
        for group,items in walk(sys.argv[1]):
            if group["kind"]==0 and group["area"]=="数量关系":
                for row in items:check(row)
                count+=len(items);families+=group["forms"]
        assert count==15380 and families==65,(count,families)
    else:
        from quantity import Bank,build
        bank=Bank();build(bank)
        for row in bank.rows:check(row)
        count,families=len(bank.rows),len(bank.families)
    print('Verified from wording',count,'unique-choice answers for',families,'families.')

