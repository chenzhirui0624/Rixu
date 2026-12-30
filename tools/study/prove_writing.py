"""Check the persisted writing corpus, without importing its generator."""
import json,re,sys
from inspect_study import walk
from collections import Counter,defaultdict
def words(s):return len(re.sub(r'\s','',s))
def prove(path):
    cases=set();books={};tasks=set();examples=set();types=Counter();themes=defaultdict(Counter);readout=[];art=[]
    for g,rows in walk(path):
        if g['kind']!=1:continue
        key=g['key'];area=g['area'];unit=g['unit']
        assert len(rows)==(5 if unit=='notebook' else 1),key
        for row in rows:
            title,kind,mins,limit,question,a,b,answer=row
            texts,criteria=map(json.loads,(a,b))
            assert len(criteria)==len(set(criteria))in (4,5) and len(texts)>=2,key
            assert 10<=int(mins)<=70 and 55<=words(answer)<=int(limit)<=1100,key
            assert title==g['label'] and len(question)>22 and not re.search(r'[|{}~]|[。？，]{2}',answer),key
            assert (title,kind)not in tasks and answer not in examples,(title,kind)
            tasks.add((title,kind));examples.add(answer);types[kind]+=1;themes[area][kind]+=1
            if unit=='notebook':
                assert len(texts)==4 and all(v[-1]in '。？！”' for v in texts),key
                if title in books:assert books[title]==texts
                else:
                    assert a not in cases,key
                    cases.add(a);books[title]=texts
                    readout.append(words(''.join(texts)))
            elif unit=='compare':
                assert len(texts)==2 and kind=='比较分析'
                for v in texts:
                    t,rest=v[4:].split('\n',1)
                    assert books[t]==rest.split('\n'),t
            else:
                assert unit=='argument' and kind=='文章写作' and 3<=len(texts)<=6
                assert 800<=words(answer)<=1100 and len(answer.splitlines())>=6 and answer.splitlines()[0]!=title
                for v in texts:
                    t,rest=v.split('\n',1)
                    assert books[t]==rest.split('\n'),t
                art.append(words(answer))
    assert all(sum(c.values())==56 for c in themes.values()),themes
    assert len(tasks)==len(themes)*56 and len(cases)==len(themes)*10
    print('Themes',len(themes),'unique scenarios',len(cases),'unique assignments and examples',len(tasks))
    print('Material length per scenario',min(readout),max(readout),'all',sum(readout),'composition length',min(art),max(art))
    print('Tasks',dict(types))
if __name__=='__main__':prove(sys.argv[1])
