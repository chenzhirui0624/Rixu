"""Structured contrasts and original application situations.
d = named concept / clue / second clue / concise boundary.  References are title pointers only.
The assembly independently checks every statement index, avoiding duplicate lead signatures.
"""
from forge import *
def pool(txt):
    sections=[]
    for group in txt.strip().split('\n@'):
        info,*records=[x.strip() for x in group.strip().splitlines() if x.strip()]
        fields=info.lstrip('@').split('|')
        assert len(fields)==3,fields
        data=[]
        for line in records:
            v=line.split('|')
            assert len(v) in (3,4) and min(map(len,v))>=1,(info,line)
            data.append(v)
        assert len(data)>=4 and len(set(x[0] for x in data))==len(data),info
        assert len({v for x in data for v in x[1:3]})==2*len(data),info
        sections.append((*fields,data))
    return sections
def cross(section,part):
    label,subject,source,data=section
    n=len(data)
    r=rng(part+label)
    def draw(num,omit=()):return r.sample([i for i in range(n)if i not in omit],num)
    def key(i):return data[i][0]
    def signal(i,col=None):return data[i][col or r.choice((1,2))]
    def reasons(i):
        return data[i][3] if len(data[i])==4 else data[i][1]+'；另一个判断线索是「'+data[i][2]+'」'
    def stamp(i):return key(i)+'：'+reasons(i)+'。'
    def tip(i,j):return '辨清「'+key(j)+'」。'+reasons(j)+'。' if i!=j else '紧扣问题限定的对象和口径。'
    def cite():return '' if source=='-' else source
    def ask(t,lead,ans,wrong,why,trap):
        return one(label+' · '+t,lead,ans,wrong,why,trap,cite())
    for i,v in enumerate(data):
        for col in (1,2):
            others=draw(3,[i])
            statement=v[col].rstrip('。')
            why='应选「'+key(i)+'」。'+(reasons(i) if len(v)==4 else '可与另一条线索合记：'+v[3-col])+'。'
            yield ask('辨识',f'{subject}，以下描述最直接对应哪一项？\n{statement}。',key(i),[key(j) for j in others],why,tip(i,others[0]))
        others=draw(3,[i])
        yield ask('反向辨析',f'{subject}，下列与「{key(i)}」对应最准确的是：',signal(i,2),[signal(j,2) for j in others],
            stamp(i),'其余描述分别指向'+zhjoin(key(j) for j in others)+'，可分别对照。')
    # The same single clues also appear in multi-concept exercises. No row is created by merely shuffling four choices.
    def terms(ids):return '、'.join(key(j) for j in ids)
    for k in range(n):
        combinations=list(itertools.combinations([j for j in range(n) if j!=k],2))
        r.shuffle(combinations)
        for m,(p,q) in enumerate(combinations[:2]):
            ids=[k,p,q];r.shuffle(ids)
            clues=[signal(j,(j+m+k)%2+1) for j in ids]
            title=f'{subject}，下面三条描述依次对应哪些内容？\n'+'\n'.join(u+v for u,v in zip('①②③',clues))
            if title in getattr(r,'asked',set()):continue
            if not hasattr(r,'asked'):r.asked=set()
            r.asked.add(title)
            choices=[(ids[1],ids[0],ids[2]),(ids[2],ids[1],ids[0]),(ids[0],ids[2],ids[1])]
            yield ask('对应顺序',title,terms(ids),list(map(terms,choices)),
                '\n'.join(i+stamp(x) for i,x in zip('①②③',ids)),
                '每个干扰项都保留一处正确对应。只认出一条线索无法确定答案。')
    # Four cross-checked, independent matches. Correct sets and corruptions are computed before writing the key.
    signs='①②③④'
    for rep in range(n*4):
        ids=draw(4)
        chosen=r.choice([2,2,3,1])
        hit=set(r.sample(range(4),chosen))
        statements=[];solutions=[]
        for j,index in enumerate(ids):
            good=j in hit
            bad=draw(1,[index])[0] if not good else index
            labelNow=key(bad)
            hint=signal(index)
            statements.append(f'{signs[j]}{labelNow}——{hint}')
            solutions.append(signs[j]+('相符。' if good else '应为「'+key(index)+'」。')+reasons(index)+'。')
        correct=''.join(signs[k] for k in sorted(hit))
        options=[''.join(x) for x in itertools.combinations(signs,chosen)]
        assert correct in options
        wrong=r.sample([v for v in options if v!=correct],3)
        assert (sum(i in hit for i in range(4))==chosen and len(set(wrong+[correct]))==4)
        title=f'{subject}，下列对应关系中，正确项的完整组合是：\n'+'\n'.join(statements)
        yield ask('综合判断',title,correct,wrong,'\n'.join(solutions),
            '先判定每条对应的对象，再检查选项是否恰好包含全部正确项。')
def topic(B,key,area,name,content,what='知识与应用',level=2):
    blocks=pool(content)
    data=[]
    for block in blocks:data.extend(cross(block,key))
    count=sum(len(x[-1]) for x in blocks)
    B.authored(key,area,name,data,style=what,level=level,forms=count,description=f'{count} 个辨析点 · 情境题和组合变式')
    print(name,count,len(data))

