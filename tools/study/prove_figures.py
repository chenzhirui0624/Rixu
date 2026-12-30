"""Independent answer checks using just the rendered information."""
from inspect_study import *
from itertools import product
from collections import Counter
from fractions import Fraction as F
import re
def poses(s,n):
    mat=[list(s[i:i+n]) for i in range(0,len(s),n)]
    out=[]
    for k in range(4):
        out+=[mat,[row[::-1] for row in mat]]
        mat=[list(row) for row in zip(*mat[::-1])]
    opts=[''.join(''.join(row) for row in m) for m in out]
    return opts+[''.join(str(1-int(j)) for j in a) for a in opts]
def cube_test(net):
    # Walk along visible borders in a fixed up/right/down/left order.
    board={s[2]:complex(int(s[0]),int(s[1])) for s in net}
    axes={net[0][2]:(1,2,3)}
    while len(axes)<len(board):
        progress=False
        for face in list(axes):
            e,n,f=axes[face]
            for label,z in board.items():
                d=z-board[face]
                if d in [1j,1,-1j,-1]:
                    next_axes={1j:(e,f,-n),1:(-f,n,e),-1j:(e,-f,n),-1:(f,n,-e)}[d]
                    if label in axes:assert axes[label]==next_axes
                    else:axes[label]=next_axes;progress=True
        assert progress
    views={(1,2,3)}
    for _ in range(7):
        for a,b,c in list(views):
            views.update([(a,c,-b),(-c,b,a),(-b,a,c)])
    assert len(views)==24
    # A view (top, front, right) is an even cyclic reordering of (right, up, out).
    return lambda s:tuple(axes[ch][-1] for ch in s) in views
def strokes(value):
    adj={i:set() for i in value}
    for x,y in zip(value[::2],value[1::2]):
        assert x!=y and y not in adj[x]
        adj[x].add(y);adj[y].add(x)
    openlist=[value[0]];visited=set()
    while openlist:
        x=openlist.pop()
        visited.add(x);openlist.extend(adj[x]-visited)
    assert visited==set(adj)
    return max(1,len([1 for x in adj.values() if len(x) in [1,3,5,7]])//2)
def choose(g,row):
    q=row[1];options=row[2:6];a=json.loads(row[10]);t=a['tiles'];n=a['size']
    if g=='fg1':
        table={}
        for i in (0,3):
            for x,y,z in zip(*t[i:i+3]):
                assert table.setdefault((x,y),z)==z
        assert len(table)==4
        good=''.join(table[v,w] for v,w in zip(t[6],t[7]))
    if g=='fg2':
        works=[i for i in range(16) if all(poses(t[j],n)[i]==t[j+1] for j in (0,2))]
        assert len(works)==1
        good=poses(t[4],n)[works[0]]
    if g=='fg3':
        ids=[[int(c) for c in s]for s in t[:-1]]
        diffs=[[(curr[i]-prev[i])%8 for i in range(2)] for prev,curr in zip(ids,ids[1:])]
        du,dv=[(diffs[1][i]-diffs[0][i])%8 for i in range(2)]
        assert dv==0 and du in (0,1,7)
        assert ('固定方向' in q)==(du==0)
        assert (diffs[2][0]-diffs[1][0])%8==du and (diffs[2][1]-diffs[1][1])%8==0
        good=''.join(str((ids[-1][i]+diffs[-1][i]+[du,dv][i])%8) for i in range(2))
    if g=='fg4':
        pos=t.index('?');col=t[pos%3::3]
        good=''.join(next(iter(set('012')-set(s[i] for s in col if s!='?'))) for i in range(3))
        t[pos]=good
        for k in range(3):
            assert all(len(set(s[q]for s in t[k::3]))==3 for q in range(3))
            assert all(len(set(s[q]for s in t[3*k:3*k+3])) in [1,3] for q in range(3))
    if g=='fg5':
        punched={i for i,c in enumerate(t[1]) if c=='1'}
        if '竖直' in q:punched.update([i//n*n+n-1-i%n for i in punched])
        if '水平' in q:punched.update([(n-1-i//n)*n+i%n for i in punched])
        good=''.join('1' if i in punched else '0' for i in range(n*n))
        assert all(set(x)<=set('01') and x.count('1')==len(punched) for x in options)
    if g=='fg6':
        fn=cube_test(t)
        return [fn(s)==('不可能' not in q)for s in options]
    if g=='fg7':
        num=int(re.search('[123]',q).group())
        return [strokes(x)==num for x in options]
    return [x==good for x in options]
def verify(path):
    count=Counter()
    for group,items in walk(path):
        key=group['key']
        if not key.startswith('fg'):continue
        for i,row in enumerate(items):
            actual=choose(key,row)
            assert len(set(row[2:6]))==4 and actual.count(True)==1 and actual[int(row[6])],(row,actual)
            count[key]+=1
    assert len(count)==7
    print('Checked all four candidate drawings for',sum(count.values()),'items in seven categories.')
if __name__=='__main__':verify(sys.argv[1] if len(sys.argv)>1 else 'packed/figures.rxs')

