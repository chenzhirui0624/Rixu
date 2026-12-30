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

import android.os.SystemClock
import kotlin.math.*
import kotlin.random.Random

import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.graphics.Path as ArtPath

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Only copy the OpenGL layer. No permission to read the user's screen, device photos
 * or camera. Use a bounded readback once per shutter press, never once per frame. */
private suspend fun GardenSurface.capture():Bitmap=suspendCancellableCoroutine{wait->
    val box=holder.surfaceFrame
    if(!isAttachedToWindow||!holder.surface.isValid||box.width()<2||box.height()<2){
        wait.resumeWithException(UserIssue("画面还没准备好，稍等一下再按快门。"))
        return@suspendCancellableCoroutine
    }
    val scale=min(1f,1680f/max(box.width(),box.height()))
    val bitmap=Bitmap.createBitmap((box.width()*scale).roundToInt(),(box.height()*scale).roundToInt(),Bitmap.Config.ARGB_8888)
    try{
        PixelCopy.request(this,bitmap,{result->
            if(result==PixelCopy.SUCCESS&&wait.isActive)wait.resume(bitmap)else{
                bitmap.recycle()
                if(wait.isActive)wait.resumeWithException(UserIssue("暂时无法取景，等画面稳定后再试试。"))
            }
        },Handler(Looper.getMainLooper()))
    }catch(t:Exception){
        bitmap.recycle();wait.resumeWithException(UserIssue("画面已切换，请重新取景。"))
    }
}

internal fun Outing.takePicture(surface:GardenSurface?){
    val area=pad.pet.scene;val friend=pad.inFrame
    if(menu!="lens"||pad.photoScene!=area||pad.ready!=area||surface==null||taking||!s.active)return
    if(pad.pet.town.photos.size>=PRINTS){say("相册满了。请先另存或移除旧照片。");show("photos");return}
    val folder=s.r
    val token=folder.generation.value
    taking=true
    s.viewModelScope.launch{
        try{
            val shot=withTimeout(4400){surface.capture()}
            effect(Cue.LATCH);sensor++
            val stamp=dayNow()
            val key=uid()
            val ref=try{
                withContext(Dispatchers.IO){
                    val b=ByteArrayOutputStream(262144)
                    need(shot.compress(Bitmap.CompressFormat.JPEG,91,b),"照片没能保存，请再试一次。")
                    need(b.size() in 1..4_194_304,"照片太大，请换个角度试试。")
                    folder.files.put(ByteArrayInputStream(b.toByteArray()),"花溪·"+shortPlaces[area]+"-"+stamp+"-"+key.take(5)+".jpg","image/jpeg")
                }
            }finally{shot.recycle()}
            val picture=TownPhoto(key,area,friend,stamp,ref)
            val result=folder.commit{b->
                if(token==folder.generation.value)b.copy(pet=b.pet.storePhoto(picture))else b
            }
            if(result.pet.town.photos.none{it.id==key})s.notify("已经切换地点，未添加到相册。")
            else if(menu=="lens"){
                cardId=key;tip="";show("print")
            }else s.notify("已收进花溪相册")
        }catch(t:TimeoutCancellationException){s.notify("取景超时，等画面稳定后再试试")}
        catch(t:CancellationException){throw t}
        catch(t:Throwable){s.notify(explain(t,"这次未能留住照片，请检查可用空间。"))}
        finally{taking=false}
    }
}
internal fun Outing.camera(at:Int=pad.pet.scene){
    if(game!=""||taking)return
    pending=null;hint=false;tip=""
    if(pad.pet.scene!=at)changeArea(at)
    dismiss()
    show("lens")
}
@Composable internal fun BoxScope.Lens(g:Outing,surface:GardenSurface?){
    val p=book.pet;val t=p.town
    val ready=g.pad.ready==p.scene&&g.pad.photoScene==p.scene
    val companion=locals.getOrNull(t.buddy)
    val moment=t.nextPage()?.takeIf{it.place==p.scene}
    val details=when{
        !ready->"正在取景…"
        companion!=null&&g.pad.inFrame!=t.buddy->if(p.scene==t.buddy+6)"先拍单人照，走近伙伴可合影"else"单人照 · 点左下角爪印一起看镜头"
        moment!=null->companion!!.name+"想拍「"+moment.title+"」"
        companion!=null->"和"+companion.name+"的合影"
        else->"轻滑转向，双指缩放"
    }
    LaunchedEffect(p.scene,ready){if(ready)g.pad.push("pose",3.2f)}
    val tall=LocalConfiguration.current.screenHeightDp>=480
    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(14.dp,13.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
        Orb(R.drawable.ic_arrow_left,"退出取景"){g.dismiss()}
        Column(Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).background(Color(0xa42a2a23)).padding(12.dp,7.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Txt(places[p.scene].name,size=16,serif=true,color=Color(0xfffff2db))
            if(tall)Txt(details,size=13,color=Color.White,lines=2,align=TextAlign.Center)
        }
        Orb(R.drawable.ic_photo,"看花溪相册"){g.show("photos")}
    }
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom=if(tall)23.dp else 10.dp),horizontalAlignment=Alignment.CenterHorizontally){
        if(tall){
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xa32a2a23)).padding(14.dp,7.dp)){
                Txt(if(t.photos.size>=PRINTS)"相册已满，点右上角整理"else "存入花溪相册  ·  ${t.photos.size} / $PRINTS",color=Color.White,size=13)
            }
            Gap(13)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(19.dp),verticalAlignment=Alignment.CenterVertically){
            Orb(R.drawable.ic_paw,"看镜头"){g.pad.push("pose",4.5f)}
            Orb(R.drawable.ic_heart,"比心"){g.pad.push("love",3.2f)}
            val shutter=if(tall)67.dp else 55.dp
            Box(Modifier.size(shutter).clip(CircleShape).border(2.dp,Color(0xfffff6e6),CircleShape).padding(5.dp)
                .clip(CircleShape).background(pens.paper.copy(alpha=.98f)).clickable(enabled=ready&&!g.taking){g.takePicture(surface)},Alignment.Center){
                if(g.taking)CircularProgressIndicator(Modifier.size(24.dp))else Glyph(R.drawable.ic_camera,27,pens.rust,"按下快门")
            }
            Orb(R.drawable.ic_sun,"切换取景光线"){g.pad.lensLight=(g.pad.lensLight+1)%4;g.pad.active()}
            Orb(R.drawable.ic_compass,"重置取景"){g.pad.push("reset");g.pad.push("pose",3.5f)}
        }
    }
}
@Composable internal fun RouteChoice(g:Outing){
    val p=book.pet;val t=p.town
    val who=t.buddy
    val next=t.nextPage()
    if(who>=0&&next!=null){
        val npc=locals[who]
        SheetNote{
            Row(verticalAlignment=Alignment.CenterVertically){
                Portrait(who,47,true);Space(12)
                Column(Modifier.weight(1f)){
                    Txt(npc.name+"想去"+shortPlaces[next.place],bold=true)
                    Hint(walkNames[who]+"  ·  ${t.pages(who)+1} / 3")
                }
            }
            Gap(10);Txt("「"+next.title+"」",size=18,serif=true)
            Hint("一起拍照后，选一句话，收下"+npc.name+"的回答。")
            Gap(10);Primary("去"+shortPlaces[next.place]+"合影",icon=R.drawable.ic_camera){g.camera(next.place)}
        }
    }else if(who>=0)Line("三站都到过了","随时可以和"+locals[who].name+"再去看看",R.drawable.ic_heart){g.camera()}
    else Line("邀请伙伴同行","好感到 10 后，去邻居家邀请。",R.drawable.ic_heart){g.show("friends")}
}

@Composable internal fun PhotoAlbum(g:Outing){
    val t=book.pet.town;val clips=t.photos
    var part by remember{mutableIntStateOf(0)}
    var page by remember{mutableIntStateOf(0)}
    val pages=(clips.size+8)/9
    val current=page.coerceIn(0,max(0,pages-1))
    Choices(listOf("相册  ${clips.size}","同行手记  ${t.walks.size}/18"),part){part=it}
    Gap(13)
    if(part==1){
        RouteChoice(g)
        Gap(7)
        locals.forEachIndexed{i,who->
            val n=t.pages(i)
            Line(walkNames[i],who.name+"  ·  "+when{n==3->"全部写完";n==0->"第一站 "+shortPlaces[walkBooks[i][0].place];else->"下一站 "+shortPlaces[t.nextPage(i)!!.place]},icon=areaIcons[6+i],value="$n / 3"){g.show("journey$i")}
        }
        return
    }
    if(clips.isEmpty()){
        Gap(10);Empty("在喜欢的地方按下快门。")
        Gap(11);Primary("去拍一张",icon=R.drawable.ic_camera){g.camera()}
        Gap(12)
    }else{
        for(row in clips.drop(current*9).take(9).chunked(3)){
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                for(c in row)key(c.id){
                    Box(Modifier.weight(1f).aspectRatio(.81f).clip(RoundedCornerShape(11.dp)).clickable{g.cardId=c.id;g.show("print")}){
                        LocalPhoto(c.image,Modifier.fillMaxSize(),300,true)
                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color(0xbc281c10)))).padding(start=7.dp,top=16.dp,bottom=6.dp)){
                            Txt(shortPlaces[c.place],size=12,color=Color.White,lines=1)
                        }
                    }
                }
                repeat(3-row.size){Spacer(Modifier.weight(1f))}
            };Gap(7)
        }
        if(pages>1)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
            Tool(R.drawable.ic_chevron_left,"上一页",enabled=current>0){page=current-1}
            Txt("${current+1} / $pages");Tool(R.drawable.ic_chevron_right,"下一页",enabled=current+1<pages){page=current+1}
        }
        Gap(10)
        if(clips.size<PRINTS)Primary("再去拍照",icon=R.drawable.ic_camera){g.camera()}
    }
    Gap(11);Hint("最多保留 $PRINTS 张。相册随完整备份一起换机。打开照片可以另存，或放进今日日记。")
    Gap(8);RouteChoice(g)
}

@Composable internal fun BoundPhoto(g:Outing){
    val s=ui;val b=book;val t=b.pet.town
    val card=t.photos.firstOrNull{it.id==g.cardId}
    if(card==null){Hint("相册正在更新");return}
    val guest=card.guest
    val neighbour=locals.getOrNull(guest)
    val index=walkBooks.getOrNull(guest)?.indexOfFirst{it.place==card.place}?:-1
    val moment=walkBooks.getOrNull(guest)?.getOrNull(index)
    val answerKey="$guest/$index"
    var saving by remember(card.id){mutableStateOf(false)}
    var confirmed by remember(card.id){mutableStateOf<Int?>(null)}
    val caption=t.walks[answerKey]?:confirmed
    val canSign=moment!=null&&caption==null&&t.pages(guest)==index&&b.pet.affinity(guest)>=10
    val temporary=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")){uri->
        if(uri!=null)s.work("正在另存照片"){
            withContext(Dispatchers.IO){s.r.files.read(card.image).use{src->s.app.output(uri).use{out->src.copyTo(out)}}}
            g.say("照片已另存到所选位置")
        }
    }
    var remove by remember(card.id){mutableStateOf(false)}
    if(remove)AlertDialog(onDismissRequest={remove=false},title={Txt("从花溪相册移除？",size=20,serif=true)},
        text={Txt("同行手记、已经加入日记的照片和另存的文件都会保留。")},
        confirmButton={TextButton(onClick={
            remove=false;g.pet{it.removePhoto(card.id)};g.show("photos")
        }){Txt("移除",color=pens.rust)}},
        dismissButton={TextButton(onClick={remove=false}){Txt("保留")}})
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Txt(places[card.place].name,serif=true,size=20)
            Hint(card.day+if(neighbour==null)"" else "   和"+neighbour.name)
        }
        Tool(R.drawable.ic_trash,"移除合影"){remove=true}
    }
    var big by remember(card.id){mutableStateOf(false)}
    Gap(10)
    if(big)Dialog(onDismissRequest={big=false},properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)){
        Box(Modifier.fillMaxSize().background(Color.Black)){
            Viewer(card.image)
            Box(Modifier.align(Alignment.TopEnd).padding(17.dp)){Orb(R.drawable.ic_x,"收起大图"){big=false}}
        }
    }
    LocalPhoto(card.image,Modifier.fillMaxWidth().heightIn(max=if(canSign||caption!=null)238.dp else 350.dp)
        .height((LocalConfiguration.current.screenHeightDp*.38f).dp).clip(corner).clickable{big=true},940)
    if(moment!=null&&neighbour!=null&&(canSign||caption!=null)){
        Gap(12)
        Txt(neighbour.name+"  ·  "+moment.title,bold=true)
        Gap(6);Txt(moment.question)
        if(caption!=null){
            Gap(10)
            SheetNote{
                Hint("你说「"+moment.choice(caption)+"」");Gap(8);Txt(moment.reply(caption),size=16)
            }
            if(index<2&&t.buddy==guest&&(t.pages(guest)==index+1||confirmed!=null)){
                val next=walkBooks[guest][index+1]
                Line("下一站  "+places[next.place].name,next.title,R.drawable.ic_camera){g.camera(next.place)}
            }else Line(walkNames[guest],"回看同行手记",R.drawable.ic_book){g.show("journey$guest")}
        }else if(canSign){
            Gap(10)
            for(c in 0..1){
                Primary(moment.choice(c),enabled=!saving,outline=true){
                    if(!saving){
                        saving=true
                        val stamp=s.r.generation.value
                        s.viewModelScope.launch{
                            try{
                                val result=s.r.commit{before->
                                    if(stamp!=s.r.generation.value)before
                                    else before.copy(pet=before.pet.refreshed().onDate().inscribe(card.id,c))
                                }
                                if(stamp==s.r.generation.value&&g.cardId==card.id&&g.menu=="print"){
                                    val choice=result.pet.town.walks[answerKey]
                                    if(choice==null)g.say("这张照片还不能写入手记，请再检查一下同行路线。")
                                    else{
                                        confirmed=choice
                                        g.effect(Cue.POP);g.sensor++
                                    }
                                }
                            }catch(e:CancellationException){throw e}
                            catch(e:Exception){g.say(explain(e,"保存回答失败，请重试。"))}
                            finally{saving=false}
                        }
                    }
                }
                Gap(7)
            }
            Hint(if(saving)"正在写入手记…" else "选一句写入同行手记，增加 6 点好感。")
        }
    }
    Gap(13)
    Buttons("放入今日日记","另存照片",{
        s.verify{
            s.work("添加到日记"){
                val today=dayNow()
                val fresh=s.r.commit{it.keepPhoto(card.id,today)}
                need(fresh.dayEntry(today)?.files?.any{it.sha==card.image.sha}==true,"没有找到这张照片。")
                g.say("已放进今日日记，原有文字会保留。")
            }
        }
    },{temporary.launch(card.image.name)})
    Gap(9)
    Buttons("再拍一张","花溪相册",{g.camera()},{g.show("photos")})
}
@Composable internal fun WalkJournal(g:Outing,i:Int){
    val t=book.pet.town;val who=locals[i]
    Row(verticalAlignment=Alignment.CenterVertically){
        Portrait(i,57,true);Space()
        Column{Txt(walkNames[i],size=19,serif=true);Hint(who.name+"  ·  "+t.pages(i)+" / 3")}
    }
    Gap(10)
    for((j,stop) in walkBooks[i].withIndex()){
        Label("第 ${j+1} 站  ·  "+shortPlaces[stop.place])
        val answer=t.walks["$i/$j"]
        if(answer!=null){
            val photo=t.photos.firstOrNull{it.guest==i&&it.place==stop.place}
            SheetNote{
                Txt(stop.title,size=17,bold=true)
                Gap(6);Txt(stop.question);Gap(7)
                Hint("你说「"+stop.choice(answer)+"」")
                Gap(7);Txt(stop.reply(answer))
                if(photo!=null)Inline("翻看合影"){g.cardId=photo.id;g.show("print")}
            }
        }else{
            Txt(stop.title)
            if(t.pages(i)==j){
                Gap(8)
                val pic=t.photos.firstOrNull{it.guest==i&&it.place==stop.place}
                when{
                    pic!=null->Primary("回答"+who.name){g.cardId=pic.id;g.show("print")}
                    t.buddy==i->Primary("去"+shortPlaces[stop.place]+"合影"){g.camera(stop.place)}
                    else->Primary("去找"+who.name){g.walkTo("local$i")}
                }
            }else{Gap(6);Hint("前一站拍完再来。")}
        }
    }
}
