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


import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

fun Filespace.imageForRequest(ref:MediaRef):ByteArray{
    val bmp=photo(ref,896)
    try{
        val ratio=minOf(896.0/maxOf(bmp.width,bmp.height),1.0)
        val scaled=if(ratio==1.0)bmp else Bitmap.createScaledBitmap(bmp,(bmp.width*ratio).toInt().coerceAtLeast(1),(bmp.height*ratio).toInt().coerceAtLeast(1),true)
        return try{
            val out=ByteArrayOutputStream()
            need(scaled.compress(Bitmap.CompressFormat.JPEG,83,out),"图片压缩失败")
            out.toByteArray()
        }finally{if(scaled!==bmp)scaled.recycle()}
    }finally{bmp.recycle()}
}

@Composable fun PhotoSuggestion(photo:MediaRef,accept:(List<Portion>)->Unit){
    val s=ui;val vault=s.r.vault
    var config by remember{mutableStateOf<ApiLink?>(null)}
    var ready by remember{mutableStateOf(false)}
    var pending by remember(photo.sha){mutableStateOf<Job?>(null)}
    var failure by remember(photo.sha){mutableStateOf("")}
    var review by remember(photo.sha){mutableStateOf<List<Portion>>(emptyList())}
    var editing by remember{mutableIntStateOf(-1)}
    val scope=rememberCoroutineScope()
    DisposableEffect(photo.sha){onDispose{pending?.cancel()}}
    LaunchedEffect(Unit){
        config=withContext(Dispatchers.IO){runCatching{vault.link(PHOTO_SLOT)}.getOrNull()}
        ready=true
    }
    val cfg=config
    fun send(){
        if(cfg==null||!cfg.enabled||pending!=null)return
        failure=""
        pending=scope.launch{
            try{
                val jpeg=withContext(Dispatchers.IO){vault.matches(PHOTO_SLOT,cfg);s.r.files.imageForRequest(photo).b64()}
                ensureActive()
                review=modelWire.scan(cfg,jpeg)
            }catch(e:CancellationException){throw e}
            catch(e:Exception){failure=explain(e,"照片识别未完成，可以手动录入。")}
            finally{pending=null}
        }
    }
    if(pending!=null){
        Row(verticalAlignment=Alignment.CenterVertically){
            CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp);Space()
            Hint("等待识别结果…",Modifier.weight(1f));Inline("取消"){pending?.cancel()}
        }
    }else if(ready){
        if(cfg?.enabled==true){
            Row(verticalAlignment=Alignment.CenterVertically){
                Inline("识别餐食",icon=R.drawable.ic_camera){
                    s.confirm("只发送这张餐食照片？",cfg.base+"\n模型 "+cfg.model+"\n\n将缩小至最长边 896 像素并重新编码，原始位置和拍摄信息不随图发送。服务商可以看到整张图，调用可能计费。","发送这张"){send()}
                }
                Spacer(Modifier.weight(1f));Tool(R.drawable.ic_settings_2,"识图设置"){s.open("visionApi")}
            }
        }else Line("设置照片识别","可选，支持个人视觉模型 API",R.drawable.ic_cloud){s.open("visionApi")}
        if(failure!="")Hint(failure,color=pens.rust)
    }
    if(review.isNotEmpty()){
        FullPageDialog({review=emptyList();editing=-1}){
            Pad("核对识别结果",bottom={
                BottomSave("确认添加 "+review.size+" 项"){
                    accept(review);review=emptyList();editing=-1
                }
            }){
                LocalPhoto(photo,Modifier.fillMaxWidth().height(145.dp).clip(corner),max=630)
                Gap();Hint("照片难以判断真实份量、用油和隐藏配料。逐项点开调整，避免和已记的食物重复。确认后仍需保存这一餐。",color=pens.rust)
                review.forEachIndexed{i,p->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f).clickable{editing=i}.padding(vertical=13.dp)){
                            Txt(p.title,size=17,bold=true);Hint(p.label()+" · "+p.info())
                            Txt("约 "+p.kcal().inKcal()+" 千卡",color=pens.olive)
                        }
                        Tool(R.drawable.ic_edit,"调整"+p.title){editing=i}
                        Tool(R.drawable.ic_x,"不要"+p.title){review=review.filterIndexed{j,_->i!=j}}
                    }
                    Rule()
                }
                Gap();Txt("合计约 "+review.sumOf{it.kcal()}.inKcal()+" 千卡",size=20,serif=true)
            }
            val i=editing
            review.getOrNull(i)?.let{p->PortionDialog(p,true,{editing=-1}){food->
                review=review.mapIndexed{j,a->if(j==i)food else a};editing=-1
            }}
        }
    }
}

