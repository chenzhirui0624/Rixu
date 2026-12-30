@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class,androidx.compose.foundation.ExperimentalFoundationApi::class)
package cn.rixu.daily

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.io.File

import java.io.Closeable

@Composable fun Backups(){
    val s=ui;val b=book;val r=s.r
    val undo by r.undoAvailable.collectAsState()
    val last=remember(s.externalReturn,s.working){r.local.getLong("lastGood",0)}
    val auto=remember(s.externalReturn,s.working){RegularBackup.enabled(r)}
    val issue=remember(s.externalReturn,s.working){r.local.getString("autoIssue","").orEmpty()}
    val autoTime=remember(s.externalReturn,s.working){r.local.getLong("autoTime",0)}
    var details by rememberSaveable{mutableStateOf(false)}
    Pad("备份与恢复"){
        Gap()
        Txt(if(last==0L)"还没有备份"else "已创建并校验",size=24,serif=true)
        Gap(4)
        Hint(if(last==0L)"换手机前，先把记录存到手机之外。"else "最近一次校验于 "+last.stamp()+"。请妥善保存文件。")
        Gap(22)
        Primary("创建加密备份",icon=R.drawable.ic_database_export){s.open("backupKey")}
        Gap(11);Primary("从备份恢复",icon=R.drawable.ic_restore,outline=true){s.open("restore")}
        Gap(21);Rule()
        Line("备份内容",listOf("日记 ${b.diary.size} 篇","附件 "+sizeText(b.media().sumOf{it.bytes})).joinInfo(),
            R.drawable.ic_file_check,value=if(details)"收起" else "详情",arrow=false){details=!details}
        if(details){Gap();Hint(b.summary());Gap();ScopeText(b);Gap();Rule()}
        Line("每日自动备份",if(!auto)"只在你授权的文件夹保存" else if(issue!="")issue else "上次成功 "+autoTime.stamp()+" · 保留 7 份",
            R.drawable.ic_history,value=if(auto)"已开启"else "未开启",accent=issue!=""){s.open("auto")}
        if(undo){
            Gap(16);SheetNote{
                Txt("有恢复前的本机副本",bold=true)
                Hint("回退会清除恢复后的新改动。需要保留的内容请先备份。下次整机恢复时会替换此副本。")
                Inline("回退到恢复前",icon=R.drawable.ic_arrow_back){
                    s.confirm("回退本机记录？","当前记录会被恢复前的版本替换，新改动将丢失。需要保留时，请先创建备份。","确认回退",true){
                        fun roll(){s.work("正在回退"){r.rollback();s.afterRestore();s.notify("已回到恢复前的记录")}}
                        if(b.config.diaryLock||r.undoLocked.value)s.verify(true){roll()}else roll()
                    }
                }
                Inline("删除回退副本",color=pens.rust){
                    s.confirm("永久删除回退副本？","不会影响现在使用的记录及已导出的备份文件。","删除",true){
                        if(b.config.diaryLock||r.undoLocked.value)s.verify(true){s.work("整理存储"){r.discardUndo()}}else s.work("整理存储"){r.discardUndo()}
                    }
                }
            }
        }
        Gap(14);Line("单项导入与导出","日记与附件、待办、词句、错题、餐食及体重",R.drawable.ic_arrows_exchange){s.open("exchange")}
        Gap(20);Hint("备份文件使用独立密码。没有找回密码的服务器。旧机还能用时可以重新创建备份。")
    }
}
@Composable private fun ScopeText(b:Book){
    Hint("包含提醒规则、日记和回收站、学习记录和自备题库、餐食照片、体重、宠物聊天、家园进度、同伴关系和花溪相册。")
    Hint("工作助手只备份已保存的对话文字和快捷流程。另存的文件请单独带走。模型配置与密钥、系统权限和自动备份目录不会导出。")
    if(b.resources.any{it.link!=""})Hint("${b.resources.count{it.link!=""}} 个外部链接只保存网址与笔记。")
    if(PACK in b.packs)Hint("扩展词典可在新手机的设置里离线启用。")
    if(SPEECH_ADDON in b.packs)Hint("扩展语音不占用备份空间，请保留 $AUDIO_TITLE 文件，到新手机的双语句库重新导入。")
}
@Composable private fun Password(value:String,repeat:String,set:(String)->Unit,again:((String)->Unit)?=null){
    var show by remember{mutableStateOf(false)}
    Label("备份密码",if(again==null)"" else "至少 8 个字符")
    Row(verticalAlignment=Alignment.CenterVertically){
        Field(value,if(again!=null)"请设置独立密码" else "输入创建这份备份时的密码",
            Modifier.weight(1f),secret=!show,limit=256,onChange=set)
        Tool(if(show)R.drawable.ic_eye_off else R.drawable.ic_eye,if(show)"隐藏密码"else"查看密码"){show=!show}
    }
    if(again!=null){
        Gap(9);Field(repeat,"再输入一次",secret=!show,limit=256,onChange=again)
        if(repeat.isNotEmpty()&&repeat!=value){Gap(6);Hint("两次输入的密码不相同",color=pens.rust)}
    }
}
@Composable fun WriteBackup(auto:Boolean){
    val s=ui;val b=book;val r=s.r;val c=LocalContext.current
    var pwd by remember{mutableStateOf("")}
    var again by remember{mutableStateOf("")}
    var result by remember{mutableStateOf("")}
    var problem by remember{mutableStateOf("")}
    var created by remember{mutableStateOf<Uri?>(null)}
    val enabled=remember(s.working,s.externalReturn){RegularBackup.enabled(r)}
    val config=remember(s.working,s.externalReturn){r.local.getLong("autoTime",0) to r.local.getString("autoIssue","").orEmpty()}
    val out=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null)s.work("正在生成加密密钥"){
            problem="";result=""
            try{
                val secret=pwd
                val report=withContext(Dispatchers.IO){
                    Archive.derive(secret).use{Archive.create(r,uri,it,s::status)}
                    c.fileName(uri)
                }
                created=uri
                pwd="";again="";result="校验通过 · $report"
                s.externalReturn++
            }catch(e:Exception){problem=explain(e,"文件写入或重读失败。请换一个位置，重新生成备份。")}
        }
    }
    val tree=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null)s.work("正在创建第一份自动备份"){
            try{
                c.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                RegularBackup.start(r,uri,pwd)
                problem="";result="已完成首次备份和校验";pwd="";again="";s.externalReturn++
            }catch(e:Exception){problem=explain(e,"未能保存，请重新选择可写入的文件夹")}
        }
    }
    val missing by produceState<Int?>(null,b.diary,b.resources,b.meals){
        value=withContext(Dispatchers.IO){b.media().count{!r.files.contains(it)}}
    }
    Pad(if(auto)"每日自动备份"else"创建加密备份"){
        if(auto){
            Gap(6)
            Txt(if(enabled)"自动备份已开启"else "每一天，留一份副本",size=22,serif=true)
            Gap(8);Hint("开启时先备份一次。以后约每 24 小时备份，系统省电策略可能推迟执行。重读成功后只轮换本应用在该目录创建的最近 7 份。")
            Gap(10)
            if(enabled){
                SheetNote{
                    Hint("最近成功 · "+config.first.stamp())
                    if(config.second!="")Hint(config.second,color=pens.rust)
                    Inline("立即备份",icon=R.drawable.ic_refresh){
                        s.work("正在备份与校验"){
                            try{RegularBackup.run(r);result="新的自动备份已校验";problem=""}
                            catch(t:Throwable){problem=explain(t)}
                            s.externalReturn++
                        }
                    }
                    Inline("停用自动备份",color=pens.rust){
                        s.confirm("停用每日备份？","会删除设备保存的自动备份密钥，已有备份文件仍可用原密码打开。","停用",true){
                            s.work("停用中"){RegularBackup.stop(r);s.externalReturn++;result=""}
                        }
                    }
                }
                Label("更换目录或密码")
            }
        }else {
            SheetNote{Txt(b.summary(),size=15);Gap(8);ScopeText(b)}
        }
        if(missing!=null&&missing!!>0)Hint("本机缺少 $missing 个附件，无法创建完整备份。请先检查存储空间或旧副本。",color=pens.rust)
        if(result!=""){
            Gap(17);Txt(result,color=pens.olive,bold=true);Gap(6)
            if(!auto){
                Hint("请将文件复制到电脑或可信网盘。密码另存，确认新机完整恢复后再处理旧机。")
                Inline("打开恢复预览",icon=R.drawable.ic_file_check){s.open("restore",text=created.toString())}
            }
        }
        if(problem!=""){Gap(12);Txt(problem,color=pens.rust)}
        Password(pwd,again,{pwd=it},{again=it})
        Gap(10)
        Hint(if(auto)"密码用于换机。本机会用安卓密钥库保护自动备份的加密密钥。更换密码前的文件仍需旧密码。"
            else "换机时使用这串密码解密。日序不保存手动备份密码，也无法找回。")
        Gap(16)
        Primary(if(auto)"授权文件夹并备份"else "选择保存位置",enabled=pwd.length>=8&&pwd.isNotBlank()&&pwd==again&&missing==0){
            s.secureIfLocked{
                if(auto)tree.launch(null)else out.launch("日序_"+dayNow()+"_"+now().toString().takeLast(6)+".rixu")
            }
        }
        Gap(18);Hint("建议使用系统文件管理器。选择可信的本地文件夹或外接存储，手机丢失时仅存在本机的文件无法找回。")
    }
}
@Composable fun Restore(d:Dest){
    val s=ui;val r=s.r;val c=LocalContext.current
    var uri by rememberSaveable{mutableStateOf(d.text)}
    var pwd by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var loaded by remember{mutableStateOf<Opened?>(null)}
    val preview=loaded
    val name by produceState("",uri){value=if(uri=="")"" else withContext(Dispatchers.IO){c.fileName(Uri.parse(uri))}}
    val launch=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){u->
        if(u!=null){uri=u.toString();pwd="";error="";loaded=null}
    }
    DisposableEffect(preview){onDispose{if(preview!=null)r.scope.launch{preview.close()}}}
    Pad("从备份恢复"){
        if(preview==null){
            Gap(8);Txt("先检查文件，再决定是否恢复",size=21,serif=true)
            Gap(9);Hint("选择旧机导出的 .rixu 文件。验证期间不会修改这台手机的记录。")
            Gap(20)
            Primary(if(uri=="")"选择备份文件"else "换一份文件",icon=R.drawable.ic_folder_open,outline=uri!=""){launch.launch(arrayOf("*/*"))}
            if(uri!=""){
                Gap(10);Txt(name,color=pens.olive)
                Password(pwd,"",{pwd=it})
                Gap(19)
                Primary("校验并预览",enabled=pwd.isNotEmpty()){
                    s.work("校验密码与文件"){
                        error=""
                        try{
                            loaded=Archive.preview(r,Uri.parse(uri),pwd,s::status)
                            pwd=""
                        }catch(t:Throwable){error=explain(t,"读取备份失败，请检查文件。")}
                    }
                }
            }
        }else{
            Gap();Txt("文件校验通过",size=24,serif=true);Gap(6)
            Hint("备份时间 · "+preview.time.stamp())
            Gap(13);SheetNote{Txt(preview.book.summary(),size=15)}
            Gap(9);Hint("版本兼容，已验证全部附件，无缺失项。",color=pens.olive)
            ScopeText(preview.book)
            Label("将被替换的本机记录")
            Hint(preview.prior.summary())
            Gap(14)
            Hint("将先留一份本机回退副本，再整体替换。不会合并两边的数据。请在新手机重新设置提醒权限和模型服务。",color=pens.rust)
            if(preview.book.config.diaryLock)Hint("这份日记已上锁。恢复后需要本机的屏幕锁验证。")
            Gap(19)
            Primary("确认恢复"){
                s.confirm("用这份备份替换本机记录？","上一次恢复前的回退副本将由当前内容替代。","恢复",true){
                    s.secureIfLocked{
                        s.work("恢复记录与附件"){
                            try{
                                r.replace(preview.book,preview.dir,preview.prior)
                                s.afterRestore()
                                s.notify("恢复成功，已重新计算未来提醒","查看设置"){s.open("remind")}
                            }catch(t:Throwable){error=explain(t,"恢复未完成，原数据仍在")}
                        }
                    }
                }
            }
            Inline("取消并换一份备份"){loaded=null;uri="";pwd="";error=""}
        }
        if(error!=""){Gap(13);Txt(error,color=pens.rust)}
    }
}
@Composable fun Imports(){
    val s=ui;val r=s.r;val c=LocalContext.current;val b=book
    var choice by rememberSaveable{mutableIntStateOf(0)}
    val kind=Sheet.entries[choice]
    var from by rememberSaveable{mutableStateOf("")}
    var to by rememberSaveable{mutableStateOf("")}
    var result by remember{mutableStateOf("")}
    var problem by remember{mutableStateOf("")}
    var pending by remember{mutableStateOf<Transfer?>(null)}
    val pack=pending
    val csv=kind!=Sheet.DIARY
    val out=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(if(csv)"text/csv"else"application/zip")){u->
        if(u!=null)s.work("正在导出"){
            try{
                withContext(Dispatchers.IO){
                    val copy=r.snapshot()
                    c.output(u).use{stream->
                        if(csv)Exchange.writeTable(stream,copy,kind)
                        else Exchange.journal(stream,copy,r.files,from.ifBlank{"0001-01-01"},to.ifBlank{"9999-12-31"})
                    }
                }
                result="已导出"+kind.label;problem=""
            }catch(t:Throwable){problem=explain(t)}
        }
    }
    val read=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){u->
        if(u!=null)s.work("正在检查导入文件"){
            try{problem="";result="";pending=Exchange.prepare(r,u,kind)}
            catch(t:Throwable){problem=explain(t,"格式不正确，请使用原来的表头或日记压缩包")}
        }
    }
    DisposableEffect(pack){onDispose{if(pack!=null)r.scope.launch{pack.close()}}}
    Pad("导入与导出"){
        if(pack==null){
            Gap(7);ChoiceGrid(Sheet.entries.map{it.label},choice){choice=it;problem="";result=""}
            Gap(20)
            Txt(if(csv)"CSV 表格"else "Markdown 和照片",size=20,serif=true)
            Gap(7)
            Hint(when(kind){
                Sheet.WEIGHT->"每天一条，日期如 2026-12-29，体重以公斤计。日期冲突时保留手机已有数值。"
                Sheet.MEAL->"每项食物一行，同餐用同一标识、序号从 1 排起。数量单位为克或毫升时，填每 100 克或 100 毫升的能量，按份时填每份能量。导入会重新计算千卡。照片仅随完整备份迁移。"
                Sheet.DIARY->"每篇日记保存一份 .md 文件和对应照片，合在一个 ZIP 里。可按原格式导入。回收站内容不在其中。"
                else->"先导出一份 UTF-8 表格作为模板。新增时标识可留空。日期请用 2026-12-29，时间请用 09:30。"
            })
            if(!csv){
                DayChoice("从",from,"最早一篇"){from=it}
                DayChoice("到",to,"最新一篇"){to=it}
            }
            Gap(21)
            SheetNote{Txt("导出的文件没有加密",bold=true,color=pens.rust);Gap(6);Hint("任何拿到文件的人都能阅读。换手机请优先使用加密备份。")}
            Gap(16)
            Primary("导出"+kind.label,icon=R.drawable.ic_file_export,enabled=csv||from==""||to==""||from<=to){
                s.confirm("导出明文文件？","请保存在只有你可访问的位置。","继续"){
                    fun start(){out.launch("日序_"+kind.label+"_"+dayNow()+if(csv)".csv"else".zip")}
                    if(!csv)s.secureIfLocked{start()} else start()
                }
            }
            Gap(10);Primary("选择文件并预览",icon=R.drawable.ic_file_import,outline=true){
                fun start(){read.launch(arrayOf("*/*"))}
                if(!csv)s.secureIfLocked{start()}else start()
            }
            Gap(13);Hint(if(kind==Sheet.WEIGHT)"跳过重复日期与冲突项。可在餐食页修改已有体重。"else "重复项自动跳过。同一标识的记录若有改动，会另外保存一份。表格错误行可修正后重新导入。")
        }else{
            Txt(kind.label+"导入预览",size=21,serif=true);Gap(12)
            SheetNote{
                Txt("新增 ${pack.add} · 重复 ${pack.duplicate} · 冲突 ${pack.conflict}")
                Hint(if(kind==Sheet.WEIGHT)"保留已有体重，跳过冲突项和 ${pack.errorsTotal} 个错误。"else "保留冲突的两版，跳过 ${pack.errorsTotal} 个错误。")
                pack.errors.forEach{Hint(it,color=pens.rust)}
            }
            Gap(16)
            Primary("导入 ${pack.count} 条记录",enabled=pack.count>0){
                s.work("保存导入记录"){
                    try{Exchange.import(r,pack);result="已导入 ${pack.count} 条，原记录未被覆盖";pending=null}
                    catch(t:Throwable){problem=explain(t)}
                }
            }
            Inline("放弃导入"){pending=null;problem=""}
        }
        if(problem!=""){Gap();Txt(problem,color=pens.rust)}
        if(result!=""){Gap();Txt(result,color=pens.olive)}
    }
}

