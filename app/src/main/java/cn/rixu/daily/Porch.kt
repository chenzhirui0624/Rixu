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

// A separate conversation frame leaves room to see the two characters.
// Avoid resizing or re-creating the SurfaceView for the duration of a visit.
@Composable internal fun BoxScope.Conversation(g:Outing,i:Int){
    val npc=locals[i]
    val p=book.pet
    val bond=p.affinity(i)
    BoxWithConstraints(Modifier.fillMaxSize()){
        val landscape=maxWidth>maxHeight*1.22f
        val width=if(landscape)minOf(maxWidth*.51f,408.dp)else minOf(maxWidth-20.dp,545.dp)
        val high=if(landscape)maxHeight-18.dp else (maxHeight*.555f).coerceIn(minOf(330.dp,maxHeight*.61f),542.dp)
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color.Transparent,Color.Transparent,Color(0x45263a31))))
            .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){
                g.previous()
            })
        val shape=RoundedCornerShape(26.dp)
        Column(Modifier.align(if(landscape)Alignment.CenterEnd else Alignment.BottomCenter).padding(end=if(landscape)10.dp else 0.dp,bottom=if(landscape)0.dp else 10.dp)
            .width(width).height(high).shadow(7.dp,shape).clip(shape).background(pens.paper.copy(.988f))
            .pointerInput(i){awaitEachGesture{awaitFirstDown(false);do{val event=awaitPointerEvent()}while(event.changes.any{it.pressed})}}){
            Row(Modifier.fillMaxWidth().padding(13.dp,9.dp,7.dp,8.dp),verticalAlignment=Alignment.CenterVertically){
                if(g.trail.isNotEmpty())Tool(R.drawable.ic_arrow_left,"返回上一页",Modifier.size(36.dp)){g.previous()}
                Portrait(i,if(landscape)44 else 52,bond>=10)
                Space(11)
                Column(Modifier.weight(1f)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Txt(npc.name,size=21,serif=true)
                        Space(9)
                        Txt(npc.animal+npc.job,Modifier.weight(1f),13,pens.soft,lines=1)
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Glyph(R.drawable.ic_heart,14,pens.rust);Space(4)
                        Txt("$bond",size=13,bold=true,color=pens.rust);Space(7)
                        LinearProgressIndicator(progress={bond*.01f},modifier=Modifier.widthIn(max=65.dp).weight(1f,false).height(5.dp),color=pens.rust,trackColor=pens.rule)
                        Space(7)
                        Txt(if(p.town.buddy==i)"同行中"else p.bondName(i),size=13,color=pens.olive,lines=1)
                    }
                }
                Tool(R.drawable.ic_x,"关闭",Modifier.size(44.dp)){g.dismiss()}
            }
            Neighbor(g,i,landscape)
        }
        // A receipt never moves the action being tapped, even while it fades.
        if(g.tip.isNotEmpty()){
            Box(Modifier.align(if(landscape)Alignment.BottomStart else Alignment.TopCenter)
                .width(if(landscape)maxWidth-width-20.dp else minOf(maxWidth,400.dp)).padding(10.dp,10.dp),Alignment.Center){
                Txt(g.tip,Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xd43a312a)).padding(13.dp,8.dp),
                    14,Color(0xfffff7e7),align=TextAlign.Center)
            }
        }
    }
}

