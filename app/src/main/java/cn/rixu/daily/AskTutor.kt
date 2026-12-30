@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package cn.rixu.daily

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*


@Composable internal fun AskTutor(topic:Teaching){
    val s=ui
    key(topic.id,topic.purpose){
        var open by rememberSaveable{mutableStateOf(false)}
        val use=topic.purpose
        val title=when(use){Purpose.ESSAY->"问 AI · 点评作答";Purpose.ENGLISH->"问 AI · 练表达";else->"问 AI · 讲讲这道题"}
        var include by rememberSaveable(topic.id){mutableStateOf(false)}
        var prompt by rememberSaveable(topic.id){mutableStateOf("")}
        val turns=remember(topic,include){mutableStateListOf<LessonTurn>()}
        var session by remember(topic,include){mutableStateOf("")}
        var detail by remember{mutableStateOf(false)}
        Gap(10)
        Column(Modifier.fillMaxWidth().background(pens.wash,corner).padding(horizontal=13.dp)){
            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){open=!open}.padding(vertical=14.dp),
                verticalAlignment=Alignment.CenterVertically){
                Glyph(R.drawable.ic_message_circle,20);Space()
                Txt(title,Modifier.weight(1f),15,pens.olive,bold=true)
                Hint(if(open)"收起" else if(turns.isEmpty())"展开" else "继续问")
            }
            if(open){
                val focus=LocalFocusManager.current
                var loading by remember{mutableStateOf(true)}
                var problem by remember{mutableStateOf("")}
                var link by remember{mutableStateOf<ApiLink?>(null)}
                var busy by remember{mutableStateOf<Job?>(null)}
                val scope=rememberCoroutineScope()
                LaunchedEffect(s.externalReturn,use){
                    loading=true
                    try{
                        val found=withContext(Dispatchers.IO){s.r.vault.link(use.slot)}
                        if(session!=found?.session){turns.clear();session=found?.session.orEmpty()}
                        link=found
                    }catch(e:Exception){if(e is CancellationException)throw e;link=null;problem="无法读取本机模型设置"}
                    finally{loading=false}
                }
                val cfg=link
                if(loading){Hint("正在读取模型配置…");Gap(9)}
                else if(cfg==null){
                    Hint(problem.ifBlank{"在模型中心给「${use.title}」选一个服务，可以沿用已有的密钥。"})
                    Inline("选择模型",icon=R.drawable.ic_settings_2){s.open("binding",use.slot)}
                }else{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Txt(cfg.model,size=15,bold=true,lines=2);Hint(cfg.host())}
                        Inline("切换模型",enabled=busy==null){
                            if(turns.isEmpty())s.open("binding",use.slot) else s.confirm("更换模型？","离开本页会清空临时问答。重要内容可以先存入速记。","去设置"){s.open("binding",use.slot)}
                        }
                    }
                    if(topic.draft.isNotBlank()){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Txt("附上我的作答",Modifier.weight(1f),15)
                            Switch(include,{include=it},enabled=busy==null)
                        }
                        if(turns.isNotEmpty())Hint("更改附带内容会重新开始对话。")
                    }
                    if(turns.isEmpty())Hint("点发送才会联网。仅发送当前材料和问题，追问会带上最近三轮。")
                    else{
                        turns.forEachIndexed{i,t->
                            key(i,t){
                                Gap(10);Txt(t.question,size=16,bold=true,color=pens.olive)
                                Gap(7);SelectionContainer{Txt(t.reply,size=16)}
                                Inline("存入速记",icon=R.drawable.ic_notes){
                                    val n=Note(title="${topic.title} · AI 答疑".officeCut(120),
                                        body=topic.text.officeCut(14000)+"\n\n问　"+t.question+"\n\n答　"+t.reply)
                                    s.update{it.copy(notes=it.notes.put(n))};s.notify("已存入速记","查看"){s.open("note",n.id)}
                                }
                                Rule()
                            }
                        }
                        Hint("回答仅供参考，离开本页不保留问答。")
                        Inline("清空这次对话",enabled=busy==null){turns.clear()}
                    }
                    Gap(8)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        topic.prompts.forEach{(label,question)->Pick(label,prompt==question){if(busy==null)prompt=question}}
                    }
                    Gap(9)
                    Field(prompt,if(turns.isEmpty())"写下你想问的地方…" else "接着问…",multi=true,minLines=2,limit=1200){
                        if(busy==null){prompt=it;problem=""}
                    }
                    Inline(if(detail)"收起发送内容" else "查看会发送的内容"){detail=!detail}
                    if(detail){
                        SelectionContainer{Txt(topic.context(include)+topic.previous(turns).joinToString(""){"\n\n问　"+it.question+"\n答　"+it.reply}+
                            "\n\n本次问题　"+prompt.trim(),size=14)}
                        Gap(10)
                    }
                    if(problem!=""){Hint(problem,color=pens.rust);Gap(8)}
                    if(busy!=null)Primary("正在回答 · 点此停止",outline=true){busy?.cancel()}
                    else Primary(if(turns.isEmpty())"发送问题" else "继续追问",icon=R.drawable.ic_send,enabled=prompt.isNotBlank()){
                        focus.clearFocus()
                        val question=prompt.trim()
                        problem=""
                        busy=scope.launch{
                            try{
                                val history=turns.toList()
                                val answer=withContext(Dispatchers.IO){
                                    s.r.vault.matches(use.slot,cfg)
                                    s.wire.tutor(cfg,topic,include,history,question).also{s.r.vault.matches(use.slot,cfg)}
                                }
                                if(turns.size>=8)turns.removeAt(0)
                                turns.add(LessonTurn(question,answer))
                                prompt=""
                            }catch(e:Exception){
                                if(e is CancellationException)throw e
                                problem=(e as? UserIssue)?.detail?:"回答中断，请重试"
                            }finally{busy=null}
                        }
                    }
                    Gap(13)
                }
            }
        }
        HomeworkActions(topic,turns.lastOrNull())
        Gap(7)
    }
}
