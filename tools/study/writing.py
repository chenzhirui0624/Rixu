"""Original fictional field notebooks. All observations and figures are invented for practice.
A case has five assignments. Assignment IDs, theme IDs and case numbers are fixed.
Ink/ folders are text sources packaged only in the seekable index.
"""
from forge import *
from dataclasses import dataclass
import re
def size(text):return len(re.sub(r'\s','',text))
def read(path,n):
    groups=[]
    for ln in path.read_text().splitlines():
        if not ln.strip() or ln.startswith('#'):continue
        parts=ln.strip().split('|')
        assert len(parts)==n and all(p==p.strip() and p for p in parts),(path.name,len(parts),parts[:2])
        groups.append(parts)
    return groups
def assignment(title,category,minutes,limit,task,material,check,sample):
    assert 2<=len(check)<=10 and all(c.strip() for c in check)
    sample=sample.replace('~','\n')
    assert 60<=size(sample)<=limit,(title,category,limit,size(sample),sample)
    return [title,category,str(minutes),str(limit),task,code(material),code(check),sample]
@dataclass
class Journal:
    title:str
    agency:str
    story:str
    survey:str
    change:str
    voice:str
    quote:str
    issue:str
    reason:str
    lever:str
    benefit:str
    risk:str
    action:str
    metric:str
    idea:str
    def __post_init__(self):
        for f in [self.story,self.survey,self.change,self.voice]:
            assert f[-1] in '。？”！',f
        assert all(f[-1] not in '。！？，；：' for f in [self.quote,self.issue,self.reason,self.lever,self.benefit,self.risk,self.action,self.metric,self.idea]),self.title
        assert len(self.story+self.survey+self.change+self.voice)>142 and min(len(f) for f in [self.issue,self.lever,self.action,self.idea])>=7,self.title
    def texts(self):return [self.story,self.survey,self.change,self.voice]
    def make(self,n,claim):
        t,a,l,i,r,h,b,v,m,k,z=self.title,self.agency,self.quote,self.issue,self.reason,self.lever,self.benefit,self.risk,self.action,self.metric,self.idea
        rows=[]
        def put(kind,minutes,limit,task,check,sample):
            rows.append(assignment(t,kind,minutes,limit,task,self.texts(),check,sample))
        sub=n%3
        if sub==0:
            put('归纳概括',15,180,'根据给定资料，概括试点启动的原因、主要举措及仍需关注的问题。要求分层准确，表述简洁。',
                ['点明问题及其直接表现，写到'+i,'解释原因，涉及'+r,'抓住措施的关键环节，写到'+h,'保留尚待解决的具体问题，涉及'+v],
                f'起因是{i}，症结在于{r}。当地尝试{h}，{b}。仍需注意{v}。')
        elif sub==1:
            put('归纳概括',12,150,'请为调研手册摘写一个短条目，说明当地改了什么、带来什么变化、还存在哪些不足。无需介绍过程中的人物。',
                ['说清要改变的具体状况，涉及'+i,'提炼做法，写到'+h,'说清初步变化，涉及'+b,'指出局限，写到'+v],
                f'针对{i}的问题，{a}尝试{h}。调整后，{b}。从回访看，{v}。')
        else:
            put('归纳概括',15,180,'结合试点前后的情况，归纳影响工作成效的主要因素。既写原来的制约，也写现在的新条件和新难题。',
                ['提炼原有制约，写到'+r,'说明原有影响，写到'+i,'交代新做法及变化，写到'+h,'指出新难题，涉及'+v],
                f'过去，{r}，导致{i}。试点中，{h}，{b}。目前，{v}，仍会影响后续成效。')
        analysis=['联系具体情境，谈谈你对这句话的理解。先解释其中的含义，再结合事实说明。','结合材料，说明这句话针对什么问题、试点如何回应、这一观点有何启示。','有人用这句话评价本次尝试。请结合改变前后的情况，说明这一评价的依据和适用条件。'][n%3]
        put('综合分析',22,260,f'座谈会上有人说，“{l}”。{analysis}',
            ['用自己的话解释这句话，中心应涉及'+z,'说明原先为什么会遇到困难，涉及'+r,'联系变化，分析'+h+'的作用','注意结论的边界，回应'+v,'给出有针对性的启示或落实条件'],
            f'{z}。原先，{r}，于是{i}。通过{h}，{b}。但{v}。要让改变持续下去，建议{m}，并跟踪{k}。')
        task=['你是试点联络员，请围绕资料反映的困难，提出下一步巩固和改进工作的具体建议。','有关部门准备把试点经验推广到相邻片区。请结合材料，提出推广前应做的准备与后续检查办法。','回访提出的问题将列入下轮整改。请拟一份办理建议，写明需要保留的做法、补充措施和检验方法。'][n%3]
        put('提出对策',22,260,task+' 可合理推演，建议须有针对性和可操作性。',
            ['结合原有问题安排摸排或核实，涉及'+i,'保留已有办法中的有效环节，涉及'+h,'回应后续风险，涉及'+v,'写出能执行的措施，如'+m,'提出核查办法，具体到'+k],
            f'一、请{a}牵头，{claim[2]}，核实“{i}”的影响范围。\n二、在条件相近处继续试行原有办法，即{h}。针对“{v}”的反馈，建议{m}。\n三、安排专人按月核查{k}，抽取异常个案回访，据此修订操作办法。')
        label,form,header,body=[
            ('简报','起草一则内部工作简报，用于向上级汇报试点进展。','工作简报',f'{t}\n原来，{i}。经摸排，{r}。为此，{a}尝试{h}，{b}。回访发现，{v}。建议下阶段{m}，持续跟踪{k}。'),
            ('发言提纲','参加同行经验交流会，拟一份面向其他片区业务骨干的发言提纲。','经验交流发言提纲',f'各位同事，今天分享“{t}”的尝试。\n一、问题从何而来。{r}，造成{i}。\n二、我们怎么改。{h}，{b}。\n三、复制前要考虑什么。{v}。建议{m}。我们的体会是，{z}。'),
            ('建议书','给负责试点的工作小组写一份改进建议书，供下次例会讨论。','关于完善试点工作的建议书',f'试点工作小组：\n来访者谈到，{i}。试点尝试{h}，{b}。考虑到{v}，建议采取以下措施。\n一是{m}。二是由{a}按月汇总{k}，选取仍有困难的个案复盘，并向参与者反馈处理情况。\n调研组'),
            ('编者按','为一篇拟刊发的案例报道写一段编者按，提示读者关注做法的价值和推广条件。','编者按',f'“{l}。”这句话点出了一个容易忽略的问题。原先，{r}，导致{i}。{a}尝试{h}，{b}。这给我们一个启发，{z}。鉴于{v}，其他地方借鉴时还应考虑如何{m}。'),
            ('回复稿','撰写一份致试点参与者的公开回复稿，回应回访中提出的疑问，说明下一步打算。','给试点参与者的回复',f'各位参与者：\n谢谢大家直言。过去，{i}。我们尝试{h}，{b}。大家指出，{v}。针对这一点，我们计划{m}，定期了解{k}。欢迎继续向我们反映执行中遇到的问题。\n{a}'),
            ('宣传栏短文','为街道宣传栏拟一篇介绍本次尝试的短文，写出改变与不足，鼓励大家提供意见。',t,f'过去，{i}，背后有个原因，{r}。这次，{a}尝试{h}，{b}。改变还在路上。有人提醒，{v}。我们建议{m}。如果您也有相似经历，欢迎把遇到的困难和改进的主意告诉{a}。'),
            ('调研提纲','为试点后续调研拟一份工作提纲，列明调研目的、走访对象、主要问题和方法。','回访调研提纲',f'一、目的。查明“{i}”的问题缓解到何种程度。\n二、对象。走访{a}经办人员、参与者及未能参与者。\n三、内容。了解如何{h}，核实“{b}”的具体表现。就“{v}”追问原因，征求对“{m}”的意见。\n四、方法。先查记录，统计{k}，再分组访谈，现场核验有分歧的事项。'),
            ('情况说明','为未参加座谈的同事写一份情况说明，交代事情经过及下一步要核查的事项。','关于试点工作的情况说明',f'{a}注意到，{i}。了解后发现，{r}。为改变这一状况，当地尝试{h}，{b}。目前反映较集中的是“{v}”。下一步应了解受影响的范围，并核实能否{m}，同步查验{k}。')
        ][n%8]
        put('应用写作',25,320,'请以调研组成员或承办人员的身份，'+form+' 注意使用场合和受众，可省略日期。',
            ['符合'+label+'的使用场合，称谓、语气和结构恰当','交代原有问题，涉及'+i,'选取有价值的做法及变化，写到'+h,'回应反馈，交代'+v,'有符合文种目的的建议、提示或安排，如'+m],header+'\n'+body)
        opinion,facts,check=claim
        put('证据辨析',18,250,f'一份工作小结中写道，“{opinion}”。请结合给定资料判断这句话是否严谨。说明理由，并给出核实办法和可跟踪的指标。',
            ['明确说明工作小结中的判断是否充分','核对原文的统计或事例，涉及'+facts.split('。')[0],'解释推论的边界，注意'+facts.split('。')[1],'提出核实办法，如'+check,'写出可以跟踪的指标，如'+k],f'{facts}建议{check}。可跟踪{k}。')
        return rows
def build(B):
    root=HOME/'ink'
    for folder in sorted(root.glob('[0-9][0-9]-*.txt')):
        number,area=folder.stem.split('-',1)
        group=[]
        claims=read(root/(number+".claims"),3)
        assert len(claims)==10
        for j,line in enumerate(read(folder,15)):
            book=Journal(*line)
            key=f'wr{number}{j+1:02}'
            style=''.join([('简报','发言提纲','建议书','编者按','回复稿','宣传栏短文','调研提纲','情况说明')[((int(number)-1)*10+j)%8]])
            B.add(key,1,area,book.title,style,book.make((int(number)-1)*10+j,claims[j]),5,book.quote,'notebook',j,2)
            group.append(book)
        pairs=root/(number+'.pairs')
        if pairs.exists():
            for j,(theme,shared,diff,apply)in enumerate(read(pairs,4)):
                a,b=group[2*j:2*j+2]
                row=assignment(theme,'比较分析',30,400,'请比较两地做法，归纳共同的工作思路，指出各自的侧重点，并就两地怎样互相借鉴提出建议。要求有比较、有依据，不简单并列堆砌。',
                    [f'甲 · {a.title}\n'+'\n'.join(a.texts()),f'乙 · {b.title}\n'+'\n'.join(b.texts())],
                    [shared,'甲的具体做法，涉及'+a.lever,'乙的具体做法，涉及'+b.lever,diff,'结合两地约束提出建议，如'+apply],
                    f'{shared}。甲地尝试{a.lever}，{a.benefit}。乙地则{b.lever}，{b.benefit}。\n差别在于，{diff}。还要看到，甲地{a.risk}，乙地{b.risk}。据此可考虑{apply}。')
                B.add(f'wc{number}{j+1:02}',1,area,theme,'对照阅读',[row],1,a.title+' × '+b.title,'compare',j,3)
        long=root/(number+'.long')
        if long.exists():
            for j,(title,ids,task,check,sample)in enumerate(read(long,5)):
                subset=[group[int(n)-1]for n in ids.split(',')]
                row=assignment(title,'文章写作',65,1100,task+' 自拟标题，自选角度，立意明确，论证充分，联系实际。建议 800 至 1100 字。',
                    [v.title+'\n'+'\n'.join(v.texts())for v in subset],check.split('/'),sample)
                assert 800<=size(row[-1])<=1100,(title,size(row[-1]))
                B.add(f'wl{number}{j+1:02}',1,area,title,'整篇论证',[row],1,task,'argument',j,3)

