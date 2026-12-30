"""Resolution-independent figure exercises. The compact drawing codes are
rendered by the app and have a short text alternative for the study assistant."""
from forge import *
from functools import partial,lru_cache
from collections import deque
def fig(topic,prompt,yes,no,why,trap,shape,cells,cols=3,size=3,option='',legend=''):
    view=dict(type='fig',shape=shape,tiles=list(cells),cols=cols,size=size)
    if option:view['choice']=option
    if legend:view['legend']=legend
    return one(topic,prompt,yes,no,why,trap,visual=code(view))
def toss(r,n,p=.46):return ''.join('1' if r.random()<p else '0' for _ in range(n*n))
def marks(a):return '、'.join(str(j+1) for j,x in enumerate(a) if x=='1')
def tweak(r,s,k=2):
    swaps=r.sample(range(len(s)),k)
    return ''.join(c if i not in swaps else '1' if c=='0' else '0' for i,c in enumerate(s))
def decoy(r,s):
    on=r.choice([i for i,x in enumerate(s) if x=='1']);off=r.choice([i for i,x in enumerate(s) if x=='0'])
    return ''.join('1' if i==off else '0' if i==on else x for i,x in enumerate(s))
def negative(s):return ''.join('1' if t=='0' else '0' for t in s)
def combine(a,b,rule):return ''.join(rule[2*int(i)+int(j)] for i,j in zip(a,b))
operations=dict([('0110','保留恰有一个图涂色的格子，相同的格子变白'),('0111','任一图涂色就保留，重合处仍涂色'),
    ('0001','只保留两图都涂色的格子'),('0010','只保留左图有色、而中图无色的格子'),
    ('0100','只保留中图有色、而左图无色的格子'),('1001','两格颜色相同时涂色，不同时留白')])
def overlay(r,rule):
    n=r.choice([3,3,4]);tiles=[]
    for _ in range(3):
        a,b=toss(r,n),toss(r,n)
        enforce(len(set(zip(a,b)))==4)
        target=combine(a,b,rule)
        enforce(2<=target.count('1')<=n*n-2)
        tiles.extend([a,b,target])
    enforce(len(set(tiles))==9)
    verify={k for k in operations if all(combine(tiles[j],tiles[j+1],k)==tiles[j+2] for j in (0,3))}
    assert verify=={rule}
    bad=[combine(a,b,k) for k in operations if k!=rule]
    r.shuffle(bad)
    return fig('逐格叠加','每行左图与中图逐格运算，且使用同一条规则。问号处是哪一幅？',
        target,[decoy(r,target)]+bad,f'从前两行看，规则是{operations[rule]}。取最后一行，从左到右、从上到下编号，结果应在第 {marks(target)} 格涂色。',
        '各格只与同位置的两格比较，不要对整幅图移动后再叠加。','cells',tiles[:-1]+['?'],size=n)
D4=['保持位置','顺时针旋转 90°','旋转 180°','逆时针旋转 90°','左右镜像','上下镜像','沿左上至右下的对角线翻折','沿右上至左下的对角线翻折']
def turn(s,n,op):
    t=n-1;out=[]
    for y in range(n):
        for x in range(n):
            i,j=[(x,y),(y,t-x),(t-x,t-y),(t-y,x),(t-x,y),(x,t-y),(y,x),(t-y,t-x)][op%8]
            out.append(s[i+j*n])
    a=''.join(out)
    return negative(a) if op>=8 else a
def transform(r,op):
    n=r.choice([3,4]);pairs=[]
    for i in range(3):
        a=toss(r,n)
        enforce(len({turn(a,n,j) for j in range(16)})==16)
        v=turn(a,n,op)
        pairs.extend([a,v])
    enforce(len(set(pairs))==6)
    no=[turn(a,n,j) for j in range(1,16) if j!=op and v!=turn(a,n,j)]
    r.shuffle(no)
    return fig('镜像与旋转','每行右图由左图按同样方式变换得到。变换只涉及旋转、镜像或颜色反转。问号处应填哪一幅？',
      v,no,'前两行都可以用“'+D4[op%8]+('，再将深浅对换' if op>=8 else '')+'”解释。第三行同样处理，从左到右、从上到下编号，有色格应为 '+marks(v)+'。',
      '可先追踪角点，再检查中心和边缘，排除碰巧重合的图案。','cells',pairs[:-1]+['?'],cols=2,size=n)
def cycle(r,kind):
    vals=[i for i in range(-3,4) if i!=0]
    u,v=r.sample(vals,2);a,b=r.sample(range(8),2)
    inc=(r.choice([-1,1]) if kind else 0)
    def at(k):return str((a+u*k+inc*k*(k-1)//2)%8)+str((b+v*k)%8)
    tiles=[at(i) for i in range(5)]
    enforce(all(t[0]!=t[1] for t in tiles) and len(set(tiles))==5)
    target=tiles[-1]
    changes=[(1,0),(-1,0),(0,1),(0,-1),(0,2),(2,0),(-2,0),(0,-2)]
    r.shuffle(changes)
    bad=[str((int(target[0])+p)%8)+str((int(target[1])+q)%8)for p,q in changes]
    def shift(x):return ('顺时针' if x>0 else '逆时针')+str(abs(x))+' 格'
    reason='实心圆每步'+shift(u) if kind==0 else '以顺时针为正，实心圆每一步的位移依次为 '+zhjoin(u+inc*i for i in range(4))+' 格，形成等差变化'
    prompt='八个点位等距排列。'+('实心圆和空心圆各自沿固定方向等步移动。' if kind==0 else '实心圆的有向步长每次固定增加或减少一格，空心圆做匀速移动。')+'问号处是哪一幅？'
    return fig('点位移动',prompt,target,[t for t in bad if t[0]!=t[1]],
       reason+'，空心圆每步'+shift(v)+'。以正上方为 1，顺时针编号，下一幅实心圆在第 '+str(int(target[0])+1)+' 位，空心圆在第 '+str(int(target[1])+1)+' 位。',
       '分别跟踪实心与空心圆，经过起点时继续循环计数。','orbit',tiles[:-1]+['?'],cols=5,size=8)
def latin(r,mode):
    def table():
        x=r.sample(range(3),3);y=r.sample(range(3),3);z=r.sample(range(3),3)
        return [str(z[(x[i]+y[j])%3])for i in range(3) for j in range(3)]
    tables=[]
    for k in range(3):
        if mode==k:
            v=r.sample('012',3);tables.append([a for a in v for j in range(3)])
        else:tables.append(table())
    tiles=[''.join(t) for t in zip(*tables)]
    enforce(len(set(tiles))==9)
    i=r.randrange(3,9);target=tiles[i];tiles[i]='?'
    no=[target[:j]+str((int(target[j])+d)%3)+target[j+1:] for j in range(3) for d in [1,2]]
    r.shuffle(no)
    art=['圆形','三角形','正方形'][int(target[0])]
    fill=['空心','实心','条纹'][int(target[1])]
    qty=str(int(target[2])+1)
    info='每行和每列中的形状、填充和数量都各自不重复' if mode==3 else f'每行的{["形状","填充","数量"][mode]}相同，但其余两个属性各自不重复。每列的三个属性也各自不重复'
    return fig('属性组合','同一行和同一列均有规律。请分别观察形状、填充和个数，找出问号处应填的图案。',
       target,no,info+f'。补全问号所在行列，图案应是 {qty} 个{fill}{art}。','三种属性分开找规律，最后再组合核对。','tokens',tiles)
def fold(r,mode):
    n=6 if mode==0 else 8
    direction=r.choice([0,1]);yway=r.choice([0,1])
    flip=r.choice([True,False])
    if mode==0:
        xs=range(direction*3,direction*3+3);ys=range(yway*3,yway*3+3)
    elif mode==1:
        xs=range(direction*4,direction*4+4);ys=range(8)
    else:
        xs=range(8);ys=range(yway*4,yway*4+4)
    hole=r.sample(list(itertools.product(xs,ys)),r.randint(2,3 if mode==0 else 5))
    def draw(fn):
        return ''.join(fn(x,y) for y in range(n) for x in range(n))
    def reflect(x,y):
        return ((n-1-x if x not in xs else x),(n-1-y if y not in ys else y))
    initial=draw(lambda x,y:'0')
    folded=draw(lambda x,y:'1' if (x,y) in hole else '0' if x in xs and y in ys else '2')
    out=draw(lambda x,y:'1' if reflect(x,y) in hole else '0')
    others=[]
    def variant(holes):return draw(lambda x,y:'1' if reflect(x,y) in holes else '0')
    for _ in range(9):
        v=r.sample(list(itertools.product(xs,ys)),len(hole))
        others.append(variant(v))
    vertical='沿竖直中线向'+('右' if direction else '左')+'对折'
    horizontal='沿水平中线向'+('下' if yway else '上')+'对折'
    seq=([vertical,horizontal] if mode==0 else [vertical if mode==1 else horizontal])
    if flip:seq.reverse()
    prompt='一张正方形纸'+'，再'.join(seq)+'，在图示实心圆点处打穿所有纸层。展开后是哪一幅？'
    loc=zhjoin(f'第{j+1}行第{i+1}列' for i,j in hole)
    why='最后的孔位是'+loc+'。按照相反顺序展开：'+('、'.join('左右对称补孔' if '竖直' in q else '上下对称补孔' for q in seq[::-1]))+f'。每孔还原成 {2**len(seq)} 个，合计 {out.count("1")} 个。'
    return fig('折纸打孔',prompt,out,others,why,'翻开时沿折线作镜像，不能平移复制。','paper',[initial,folded],cols=2,size=n,legend='左为原纸，右为打孔位置。斜纹表示已折走的区域。')

def minus(v):return tuple(-a for a in v)
def cross(a,b):return tuple(a[i-2]*b[i-1]-a[i-1]*b[i-2] for i in range(3))
def cube_axes(net):
    q=deque([(net[0],((1,0,0),(0,1,0),(0,0,1)))])
    visited={}
    while q:
        cell,axes=q.popleft()
        if cell in visited:
            if axes!=visited[cell]:return {}
            continue
        visited[cell]=axes
        u,v,w=axes;x,y=cell
        for dx,dy,new in [(1,0,(minus(w),v,u)),(-1,0,(w,v,minus(u))),(0,-1,(u,minus(w),v)),(0,1,(u,w,minus(v)))]:
            joint=(x+dx,y+dy)
            if joint in net:q.append((joint,new))
    if len(set(f[2] for f in visited.values()))!=6:return {}
    return {cell:axes[2]for cell,axes in visited.items()}
def norm(net):
    h=min(x for x,y in net);v=min(y for x,y in net)
    return tuple(sorted((x-h,y-v) for x,y in net))
def largest(cells):return max(x for x,y in cells)+1,max(y for x,y in cells)+1
@lru_cache(None)
def nets():
    shapes={((0,0),)}
    for _ in range(5):
        shapes={norm(pts+((x+dx,y+dy),)) for pts in shapes for x,y in pts for dx,dy in [(1,0),(0,1),(-1,0),(0,-1)] if (x+dx,y+dy) not in pts}
    clean=[s for s in sorted(shapes) if cube_axes(s) and largest(s)[0]>=largest(s)[1]]
    return clean
def cube(r,mode):
    net=r.choice(nets());normals=cube_axes(net)
    letters=r.sample('ABCDEF',6)
    labels=dict(zip(net,letters))
    n={labels[k]:v for k,v in normals.items()}
    adjacent=[a+b+c for a,b,c in itertools.permutations('ABCDEF',3) if cross(n[a],n[b])==n[c]]
    assert len(adjacent)==24
    all_sides=r.sample(adjacent,4)
    valid=all_sides[0]
    def opposite(l):return next(k for k in n if n[k]==minus(n[l]))
    if mode==0:
        yes=valid
        wrong=[valid[0]+valid[2]+valid[1],valid[0]+opposite(valid[0])+valid[2],opposite(valid[0])+valid[1:]]
    else:
        yes=valid[1]+valid[0]+valid[2] if r.choice([True,False]) else valid[0]+opposite(valid[0])+valid[2]
        wrong=all_sides[1:]
    assert len({yes,*wrong})==4
    cells=[str(x)+str(y)+labels[x,y] for x,y in net]
    why='沿公共边折起，相对的三组面为 '+zhjoin(l+' 与 '+opposite(l) for l in sorted(letters) if l<opposite(l))+'。'
    if mode==0:
        why+=f'把 {yes[0]} 放在顶部、{yes[1]} 放在左侧可见面，右侧可见面应为 {yes[2]}。相对面不相邻，换序也不能靠旋转实现。'
    elif opposite(yes[0])==yes[1]:
        why+=f'{yes[0]} 和 {yes[1]} 正好相对，不可能同时出现在一个顶点旁。'
    else:why+=f'若 {yes[0]} 在上、{yes[1]} 在左侧可见面，右侧应当出现 {opposite(yes[2])}，不能是 {yes[2]}。'
    prompt='图中为正方体外表面的展开图，忽略字母本身的朝向。' + ('哪一个正方体可以由它折成？' if not mode else '哪一个正方体不可能由它折成？')
    return fig('立体折叠',prompt,yes,wrong,why,'相对面不能相邻。对相邻的三个面，还要检查环绕顺序。','net',cells,cols=1,size=largest(net)[0],option='cube',legend='立体图中三个字母依次标注顶面、左侧可见面、右侧可见面。')

def graph(r,count):
    for _ in range(115):
        links=[(v,v+3) for v in range(6)]+[(v,v+1) for v in range(9) if v%3<2]
        for v in [0,1,3,4]:
            links.append(r.choice([(v,v+4),(v+1,v+3)]))
        links=sorted(r.sample(links,r.randint(7,12)))
        degrees=Counter(itertools.chain.from_iterable(links))
        if len(degrees)<7:continue
        odd=sum(v%2 for v in degrees.values())
        if max(1,odd//2)!=count:continue
        visited={links[0][0]}
        for i in range(9):
            for x,y in links:
                if x in visited or y in visited:visited.update([x,y])
        if set(degrees)!=visited:continue
        return ''.join(str(a)+str(b) for a,b in links),odd
    raise Again()
def strokes(r,count):
    counts=[count]+[r.choice([i for i in range(1,4)if i!=count])for _ in range(3)]
    answers=[graph(r,v) for v in counts]
    odd=answers[0][1]
    prompt=f'以下哪幅图最少需要 {count} 笔画完？每条线段都要经过且只能经过一次。'
    why=f'正确图的奇数度顶点有 {odd} 个。图是连通的，最少笔数是奇数度顶点数的一半（若为零，仍需一笔），因此最少 {count} 笔。'
    result=fig('一笔画',prompt,answers[0][0],[p[0]for p in answers[1:]],why,
        '数一个点连出几条线段，不要只看图形的封闭区域。','strokes',[],cols=1,size=3,legend='实点为顶点。允许经过同一顶点多次。')
    return result
def build(B):
    B.exercises('fg1',LOGIC,'叠加与去同',[partial(overlay,rule=t) for t in operations],360,style='图形',description='三行图形，判断颜色的合成规则。')
    B.exercises('fg2',LOGIC,'旋转与翻折',[partial(transform,op=i) for i in range(1,16)],128,style='图形')
    B.exercises('fg3',LOGIC,'位置与周期',[partial(cycle,kind=i) for i in [0,1]],[365,485],style='图形')
    B.exercises('fg4',LOGIC,'形状与属性',[partial(latin,mode=i) for i in range(4)],360,style='图形')
    B.exercises('fg5',LOGIC,'折纸与还原',[partial(fold,mode=i) for i in range(3)],420,style='图形')
    B.exercises('fg6',LOGIC,'立体展开图',[partial(cube,mode=i) for i in range(2)],800,style='图形',level=3)
    # Stroke identity resides in the choices themselves.
    rows=[];r=rng('strokes')
    for i in range(1260):
        while True:
            try:
                topic,lead,yes,no,why,trap,cite,art,extra=strokes(r,1+i%3)
                a=[yes]+no
                if len(set(a))!=4:continue
                sig=digest(lead+''.join(sorted(a)))
                if sig in B.sigs:continue
                B.sigs.add(sig)
                r.shuffle(a)
                rows.append([topic,lead,*a,str(a.index(yes)),why,trap,cite,art,extra]);break
            except Again:continue
    B.add('fg7',0,LOGIC,'一笔画','图形',rows,3,level=2)

