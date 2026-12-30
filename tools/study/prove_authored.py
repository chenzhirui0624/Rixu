"""Recover the selected answer from the raw definitions, dates, source
paragraphs and examples. Detects wrong indices and cross-linked pages. This
does not prove a statement is true, that a translation is idiomatic, or that
a speaker would agree about word usage.
"""
from pathlib import Path
from collections import Counter
from inspect_study import walk
import ast,re,sys,prose
root=Path(__file__).parent
def definitions(name):
    obj=ast.parse((root/(name+'.py')).read_text())
    return {x.targets[0].id:ast.literal_eval(x.value) for x in obj.body if isinstance(x,ast.Assign) and isinstance(x.value,(ast.Constant,ast.List))}
p=definitions('politics');c=definitions('commons');d=definitions('diction');r=vars(prose)
clues={};sources={}
for mod,keys,pre in [(p,'FOUNDATION GOVERN FUTURE YEAR METHOD','pc'),
                     (c,'CONSTITUTION SERVICE PRIVATE COSMOS LANGUAGE STATS','cs')]:
    for ix,k in enumerate(keys.split()):
        for block in mod[k].strip('\n').split('\n@'):
            info,*rows=block.strip().lstrip('@').splitlines()
            label,subject,source=info.split('|')
            chapter=pre+str(ix+1)
            table=clues[(chapter,label)]={}
            sources[(chapter,label)]=source
            for row in rows:
                if not row.strip(): continue
                term,a,b,*details=row.strip().split('|')
                for hint in (a,b):
                    assert hint.rstrip('。') not in table
                    table[hint.rstrip('。')]=term
dictionary={}
for scope in ('WORDS','TERMS','ACTION'):
    for group in d[scope].strip().split('\n@'):
        name,*entries=group.strip().splitlines()
        for entry in entries:
            if not entry.strip():continue
            word,meaning,x,y=entry.strip().split('|')
            for sentence in (x,y):
                stem=sentence.replace('_','______')
                assert stem not in dictionary
                dictionary[stem]=word
events={v:int(k)for k,v in p['EARLY']+p['LATE']}
passages=[s.strip().split('|') for s in r['TEXT'].strip().splitlines()if s.strip()]
seasons='立春 雨水 惊蛰 春分 清明 谷雨 立夏 小满 芒种 夏至 小暑 大暑 立秋 处暑 白露 秋分 寒露 霜降 立冬 小雪 大雪 冬至 小寒 大寒'.split()
links=dict(re.findall(r'"([^"]+)" to "(https://[^"]+)"',(root.parent.parent/'app/src/main/java/cn/rixu/daily/StudySources.kt').read_text()))
def derive(k,i,row):
    heading,prompt,*opts=row[:6];label=heading.split(' · ')[0]
    lines=prompt.splitlines()
    if k=='pctime':
        ordered=sorted(lines[1:],key=lambda t:events[t[1:]])
        tags=''.join(s[0]for s in ordered)
        if '最早' in prompt:return tags[0]
        if '最晚' in prompt:return tags[-1]
        return tags
    if k=='cs7':
        if '不含' in prompt:
            start,direction,skip=re.search(r'从(..)起(向后推|向前倒推) (\d+) 个',prompt).groups()
            return seasons[(seasons.index(start)+int(skip)*(1 if direction=='向后推' else -1))%24]
        return ''.join(t[0]for t in sorted(lines[-1].split(),key=lambda s:seasons.index(s[1:])))
    if k.startswith(('pc','cs')):
        family=(k,heading.rsplit(' · ',1)[0]);table=clues[family]
        cite=sources[family]
        assert row[9]==('' if cite=='-'else cite)
        style=heading.rsplit(' · ',1)[-1]
        if style=='辨识':return table[lines[1].rstrip('。')]
        if style=='反向辨析':
            term=prompt.split('下列与「')[1].split('」对应最准确')[0]
            good=[item for item in opts if table[item.rstrip('。')]==term]
            assert len(good)==1
            return good[0]
        if style=='对应顺序':return '、'.join(table[t[1:].rstrip('。')]for t in lines[1:])
        if style=='综合判断':
            ok=''
            for s in lines[1:]:
                term,hint=s[1:].split('——',1)
                if table[hint.rstrip('。')]==term:ok+=s[0]
            return ok
    if k.startswith('wd'):
        if len(lines)==3:return '　/　'.join(dictionary[s[1:]]for s in lines[1:])
        if len(lines)==2:return dictionary[lines[1]]
        term=prompt.split('「')[1].split('」')[0]
        good=[q for q in opts if dictionary[q]==term]
        assert len(good)==1
        return good[0]
    if k.startswith('rd'):
        theme,a,b,c,main,detail,*_=passages[i]
        if k in ('rd1','rd2'):
            assert lines[0]==a+b+c
            return main if k=='rd1'else detail
        if k=='rd3':
            order={v[1:]:v[0] for v in lines[1:]}
            return ''.join(order[s] for s in [a,b,c])
        assert lines[0]==a+'______。'+c
        return b[:-1]
    raise AssertionError((k,heading))
def prove(path):
    result=Counter();refs=Counter();letters=Counter();seen=set()
    for g,rows in walk(path):
        k=g['key']
        if g['kind']!=0:continue
        for i,row in enumerate(rows):
            assert len(row)==12 and row[6]in ('0','1','2','3') and len(set(row[2:6]))==4 and row[7] and row[8],(k,i)
            symbol=(re.sub(r'\s+','',row[1]),row[10])
            if k=="fg7":symbol+=tuple(sorted(row[2:6])) # drawings live in the choices
            assert symbol not in seen,(k,i)
            seen.add(symbol);letters['ABCD'[int(row[6])]]+=1
            if row[9]:
                targets=[key for key in links if row[9]==key or row[9].startswith(key+' · ')]
                assert len(targets)==1,(row[9],targets)
                refs[targets[0]]+=1
            if not k.startswith(('pc','cs','wd','rd')):continue
            try:ans=derive(k,i,row)
            except:print(k,i,row[0],row[1]);raise
            assert ans==row[2+int(row[6])],(k,i,row,ans)
            result[g['area']]+=1
    print('Unique exercise prompts incl. figure choices:',len(seen),'Answer slots',dict(letters))
    print('Checked against authors’ source tables:',sum(result.values()),dict(result))
    print('Matched named citations:',sum(refs.values()),'references:',len(refs))
    print('Independent units:',len(events),'dated events,',len(dictionary),'language contexts,',len(passages),'passages')
    assert sum(result.values())==1501+1546+720+192 and len(seen)==54909
if __name__=='__main__':prove(sys.argv[1])
