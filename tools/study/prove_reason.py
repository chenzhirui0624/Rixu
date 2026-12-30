"""Regenerate the domain and predicates without any builder-side bit masks.
The saved symbolic premise list must match the actual, displayed lead/options.
'describe' and 'describe_world' are sentence renderers, not truth tests."""
from inspect_study import *
from reason import describe,describe_world
from functools import lru_cache
from itertools import product,permutations,combinations
import re

@lru_cache(None)
def domain(m,n,p):
    if m=='team':
        values=[a for a in product(range(p),repeat=n) if all(a.count(x)==n//p for x in range(p))]
    elif m=='bit':
        values=[a for a in product([0,1],repeat=n) if not p or a.count(1)==p]
    else:
        values=[]
        for ordering in permutations(range(n)):
            if m=='circle' and ordering[0]!=0:continue
            values.append(tuple(ordering.index(i) for i in range(n)))
    return sorted(values)
def test(v,clause):
    code,i,j,x,y=clause;a,b=v[i],v[j];pair=a+b
    if code=='first':return x==a
    if code=='not':return x!=a
    if code=='oneof':return x==a or y==a
    if code=='either':return sum([x==a,y==b])==1
    if code=='impl':return not (x==a and y!=b)
    if code=='before':return b-a>0
    if code=='next':return b==a+1
    if code=='apart':return a==b+x or b==a+x
    if code=='separate':return a>b+1 or b>a+1
    if code=='between':return (a-v[x])*(b-v[x])<0
    if code=='same':return a-b==0
    if code=='diff':return a-b!=0
    if code=='joint':return (a!=b)==(v[x]!=v[y])
    if code=='right':return (a+x)%len(v)==b
    if code=='around':return (a+1)%len(v)==b or (b+1)%len(v)==a
    if code=='far':return (a+1)%len(v)!=b and (b+1)%len(v)!=a
    if code=='double':return [a,b,v[x]].count(1)==y
    if code=='both':return a==1 and b==1
    if code=='some':return a==1 or b==1
    if code=='mutex':return a==0 or b==0
    if code=='then':return a<=b
    if code=='orif':return a<=b+v[x]
    if code=='neither':return max(a,b)==0
    if code=='parity':return (a+1)%2!=x
    if code=='yes':return bool(a)
    if code=='no':return not a
    if code=='pairif':return a+b-v[x]<=1
    raise ValueError(code)

def verify(path):
    tests=json.loads(Path('report/reason-proof.json').read_text())
    count=0;total=0
    for group,items in walk(path):
        if not group['key'].startswith('lg'):continue
        for item in items:
            topic,prompt,*more=item
            opts=more[:4];idx=int(more[4]);why=more[5]
            mode,n,m,names,places,constraints,use,*choices=tests[prompt]
            rows=domain(mode,n,m)
            source=prompt.splitlines()[1:-1]
            assert source==[k+describe(mode,c,names,places)+'。' for k,c in zip('①②③④⑤⑥⑦',constraints)]
            total+=len(rows)
            valid=rows;counts=[]
            for c in constraints:
                valid=[v for v in valid if test(v,c)]
                counts.append(len(valid))
            assert valid and ' → '.join(map(str,counts)) in why
            if use=='count':ok=[x==str(len(valid))+' 种' for x in opts]
            elif use in ('sample','fixed'):
                printed={describe_world(mode,rows[k],names,places):rows[k] in valid for k in choices}
                ok=[printed[x] for x in opts]
            else:
                passed={}
                for choice in choices:
                    t=[test(v,choice) for v in valid]
                    passed[describe(mode,choice,names,places)]={'possible':any(t),'certain':all(t),'impossible':not any(t)}[use]
                ok=[passed[x] for x in opts]
            assert len(set(opts))==4 and ok.count(True)==1 and ok[idx],(prompt,opts,idx,ok)
            count+=1
    assert count>0
    print('Rebuilt',total,'candidate arrangements to verify',count,'shuffled multiple-choice answers.')
if __name__=='__main__':verify(sys.argv[1] if len(sys.argv)>1 else 'packed/reason.rxs')

