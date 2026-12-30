"""Create the phone's seekable, independently compressed practice library.
Run under Python 3.12. Only the resulting rxs file is packaged in the app.
"""
import json,math,zlib,struct,random,hashlib,sys,os,itertools,statistics
from collections import Counter
from fractions import Fraction as F
from decimal import Decimal,ROUND_HALF_UP
from pathlib import Path
HOME=Path(__file__).resolve().parent
SUBJECTS=["政治理论","常识判断","言语理解与表达","数量关系","判断推理","资料分析"]
POL,COMMON,VERB,MATH,LOGIC,DATA=SUBJECTS
SEED="rixu-studio-202612-v1:"
def rng(key):return random.Random(SEED+key)
def code(x):return json.dumps(x,ensure_ascii=False,separators=(',',':'),allow_nan=False)
def scalar(n,d=1,fixed=False):
    n=F(n)
    t=(Decimal(n.numerator)/Decimal(n.denominator)).quantize(Decimal(1).scaleb(-d),ROUND_HALF_UP)
    if fixed or d==0:return f'{t:.{d}f}'
    return f'{t:.{d}f}'.rstrip('0').rstrip('.')
def frac(f):
    q=F(f)
    return str(q.numerator) if q.denominator==1 else f'{q.numerator}/{q.denominator}'
def pct(q,d=1):return scalar(100*F(q),d)+'%'
def zhjoin(v):return '、'.join(map(str,v))
def letters(n):return '甲乙丙丁戊己庚辛壬癸'[:n]
def compact(txt):return ''.join(txt.split())
def digest(t):return hashlib.blake2b(t.encode('utf8'),digest_size=16).digest()
class Again(Exception):pass
def enforce(good):
    if not good:raise Again()
def one(title,lead,answer,wrong,why,trap='',source='',visual='',extra=''):
    return title,lead,str(answer),[str(x) for x in wrong],why,trap,source,visual,extra
def numeric(title,lead,target,why,trap='',unit='',near=(),delta=None,dp=0,minval=0,maxval=1_000_000_000):
    v=F(target)
    if delta is None:delta=max(1,int(abs(v)/12))
    fmt=lambda x:scalar(x,dp)+unit
    values=([F(q) for q in near]+[v+k*F(delta) for k in [-1,1,2,-2,3,-3,4,-4,5,-5,7,-7]]+
       [v*F(k,10) for k in [8,11,12,15,6,14]])
    return one(title,lead,fmt(v),[fmt(x) for x in values if minval<=x<=maxval],why,trap)
def percent(title,lead,v,why,trap='',near=(),step=2,dp=1,low=0,high=100):
    return numeric(title,lead,100*v,why,trap,'%',near=[100*n for n in near],delta=step,dp=dp,minval=low,maxval=high)
def sampleword(r,s):return r.choice(s.split('/'))
class Bank:
    def __init__(self):
        self.groups=[];self.keys=set();self.sigs=set();self.rows=[];self.families=Counter();self.samples=[]
    def add(self,key,kind,area,label,style,rows,forms=0,blurb='',unit='',order=0,level=0):
        assert key not in self.keys and key.isalnum() and key.isascii() and len(key)<16,(key,label)
        assert rows and len(rows)<=20000
        self.keys.add(key)
        start=len(self.rows)
        self.groups.append(dict(key=key,kind=kind,area=area,label=label,style=style,start=start,count=len(rows),forms=forms,blurb=blurb,unit=unit,order=order,level=level))
        self.rows.extend(rows)
    def exercises(self,key,area,label,generators,n,style='变式',level=2,description=''):
        result=[]
        for j,g in enumerate(generators):
            wanted=n[j] if isinstance(n,(tuple,list)) else n
            accepted=0
            r=rng(key+':'+str(j))
            for _ in range(120*wanted+180):
                try:
                    topic,lead,yes,no,why,trap,cite,art,extra=g(r)
                    assert topic and lead and yes and why and len(why)>7 and trap,(topic,lead)
                    opts=list(dict.fromkeys(x for x in no if compact(x)!=compact(yes) and x.strip()))
                    if len(opts)<3:continue
                    sig=digest(compact(lead)+art)
                    if sig in self.sigs:continue
                    self.sigs.add(sig)
                    choices=opts[:3]+[yes];r.shuffle(choices)
                    result.append([topic,lead,*choices,str(choices.index(yes)),why,trap,cite,art,extra])
                    self.families[area+'/'+label+'/'+topic]+=1
                    if not accepted:self.samples.append([area,label,topic,lead,yes,why])
                    accepted+=1
                    if accepted==wanted:break
                except Again:continue
            assert accepted==wanted,(key,label,j,accepted,wanted)
        rng(key+'~shuffle').shuffle(result)
        self.add(key,0,area,label,style,result,len(generators),description,level=level)
    def authored(self,key,area,label,rows,style='精编',level=2,forms=None,shuffle=True,description=''):
        result=[];r=rng(key+'pick')
        for row in rows:
            topic,lead,yes,no,why,trap,cite,art,extra=row
            assert len(why)>=7 and trap and topic and lead and yes and len(no)==3,(key,topic,why)
            opts=[yes]+no
            assert len(set(map(compact,opts)))==4 and all(opts),opts
            if shuffle:r.shuffle(opts)
            sig=digest(compact(lead)+art)
            assert sig not in self.sigs,(key,lead)
            self.sigs.add(sig)
            result.append([topic,lead,*opts,str(opts.index(yes)),why,trap,cite,art,extra])
            self.families[area+'/'+label+'/'+topic]+=1
        if shuffle:r.shuffle(result)
        self.add(key,0,area,label,style,result,len(result) if forms==None else forms,description,level=level)
    def emit(self,path,block=20,graphs=True):
        groups=self.groups
        header=code(groups).encode('utf8')
        data=bytearray();ptr=[0]
        for idx in range(0,len(self.rows),block):
            payload=code(self.rows[idx:idx+block]).encode('utf8')
            assert len(payload)<1_800_000
            data.extend(zlib.compress(payload,9))
            ptr.append(len(data))
        out=struct.pack('<5I',0x31535852,len(header),len(self.rows),block,len(ptr))+header+struct.pack('<%dI'%len(ptr),*ptr)+data
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_bytes(out)
        print(path.name, len(groups),'groups',len(self.rows),'rows',len(out),'bytes',hashlib.sha256(out).hexdigest()[:16])
        if graphs:
            for a in SUBJECTS+['申论','英语']:
                seq=[i for i in groups if i['area']==a or i['kind']==1 and a=='申论' or i['kind']==2 and a=='英语']
                if seq:print(a,len(seq),'groups',sum(x['forms'] for x in seq),'forms',sum(x['count'] for x in seq),'items')
            test=Path('report')
            if test.is_dir():
                (test/(path.stem+'-manifest.json')).write_text(code(groups))
                (test/(path.stem+'-samples.tsv')).write_text('\n'.join('\t'.join(x.replace('\n',' / ') for x in row) for row in self.samples))
                (test/(path.stem+'-families.json')).write_text(code(dict(self.families)))

