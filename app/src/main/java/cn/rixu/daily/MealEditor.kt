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


import androidx.core.content.FileProvider
private val mealSaver=Saver<Meal,String>({codec.encodeToString(it)},{codec.decodeFromString<Meal>(it)})
private val portionSaver=Saver<Portion,String>({codec.encodeToString(it)},{codec.decodeFromString<Portion>(it)})

@Composable fun MealEditor(d:Dest){
    val s=ui;val b=book;val c=LocalContext.current
    val existing=b.meals.byId(d.id)
    val original=rememberSaveable(stateSaver=mealSaver){mutableStateOf(existing?:Meal(day=d.day.ifBlank{dayNow()},period=d.num.coerceIn(0,3),
        items=b.recipes.byId(d.text)?.items.orEmpty()))}.value
    var draft by rememberSaveable(stateSaver=mealSaver){mutableStateOf(original)}
    var panel by rememberSaveable{mutableStateOf("")}
    var index by rememberSaveable{mutableIntStateOf(-1)}
    var selected by rememberSaveable(stateSaver=portionSaver){mutableStateOf(Portion())}
    var previous by remember{mutableStateOf<List<Portion>?>(null)}
    var pending by rememberSaveable{mutableStateOf("")}
    fun edit(p:Portion,i:Int=-1){selected=p;index=i;panel="portion"}
    fun add(p:List<Portion>){
        panel=""
        if(p.size+draft.items.size>100){s.notify("一餐最多可添加 100 项，请先精简");return}
        draft=draft.copy(items=draft.items+p);previous=null
    }
    fun close(){
        if(draft!=original)s.confirm("放弃未保存的餐食？","返回将丢弃本次改动。","放弃",true){s.back()}else s.back()
    }
    fun keepPhoto(u:Uri,tmp:File?=null){
        s.work("正在保存到本机"){
            val m=withContext(Dispatchers.IO){
                try{s.r.files.add(u).also{s.r.files.photo(it,360).recycle()}}finally{tmp?.delete()}
            }
            draft=draft.copy(photo=m)
        }
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){it?.let{u->keepPhoto(u)}}
    fun photoFile(name:String)=File(File(c.cacheDir,"view").apply{mkdirs()},name)
    fun uri(file:File)=FileProvider.getUriForFile(c,c.packageName+".files",file)
    val take=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ok->
        if(pending!=""){
            val f=photoFile(pending);pending=""
            if(ok&&f.isFile&&f.length()>0)keepPhoto(uri(f),f) else{f.delete();if(ok)s.notify("相机没有返回照片，可以从相册选择")}
        }
    }
    GuardBack(::close){
        Pad(if(existing==null)"记一餐" else "这一餐",actions={
            if(existing!=null)Tool(R.drawable.ic_trash,"删除这餐",color=pens.rust){
                s.confirm("删除这条餐食？",draft.names().take(80),"删除",true){
                    s.saveAndBack("这一餐已移除"){it.copy(meals=it.meals.dropId(existing.id))}
                }
            }
        },bottom={
            BottomSave("保存"+mealtime[draft.period]+if(draft.items.isEmpty())"" else "  ·  约 "+draft.value(),draft.filled()){
                val meal=draft.copy(note=draft.note.trim(),modified=now())
                s.saveAndBack(meal.day.asDay().cn()+"的"+mealtime[meal.period]+"已保存"){it.copy(meals=it.meals.put(meal))}
            }
        }){
            Choices(mealtime,draft.period){i->draft=draft.copy(period=i)}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Inline(draft.day,icon=R.drawable.ic_calendar){c.datePicker(draft.day){draft=draft.copy(day=it)}}
                Spacer(Modifier.weight(1f))
                Inline(draft.minute.hm(),icon=R.drawable.ic_clock){c.clockPicker(draft.minute){draft=draft.copy(minute=it)}}
            }
            Rule();Headline("吃了什么"){
                if(draft.items.isNotEmpty())Inline("存为常吃",icon=R.drawable.ic_bookmark){panel="recipe"}
            }
            draft.items.forEachIndexed{i,p->
                Row(Modifier.fillMaxWidth().clickable{edit(p,i)}.padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Txt(p.title,bold=true,size=16);Hint(p.label()+" · "+p.info())
                        if(p.source.startsWith("照片"))Hint("来自照片估算",color=pens.rust)
                    }
                    Space(7);Txt(p.kcal().inKcal()+" 千卡",size=14,color=pens.olive)
                    Tool(R.drawable.ic_x,"移除"+p.title,Modifier.offset(x=6.dp),color=pens.soft,size=17){
                        draft=draft.copy(items=draft.items.filterIndexed{j,_->i!=j});previous=null
                    }
                }
                Rule()
            }
            if(draft.items.isNotEmpty()){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Inline("按比例分餐",icon=R.drawable.ic_scale){panel="divide"}
                    previous?.let{old->Inline("撤销换算"){draft=draft.copy(items=old);previous=null}}
                }
            }
            Gap(9)
            Row{
                Primary("查找食物",Modifier.weight(1f),R.drawable.ic_search){panel="find"}
                Space(9)
                Primary("按标签填",Modifier.weight(1f),R.drawable.ic_calculator,outline=true){edit(Portion())}
            }
            val recent=remember(b.meals,b.recipes,draft.id){
                val last=b.meals.filter{it.id!=draft.id&&it.items.isNotEmpty()}.sortedByDescending{it.modified}
                (b.recipes.reversed().map{it.title to it.items}+last.map{it.names().take(14) to it.items}).distinctBy{it.first}.take(14)
            }
            if(recent.isNotEmpty()){
                Label("常吃与最近","点按添加全部食物")
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    recent.forEach{pair->Pick("+ "+pair.first){add(pair.second)}}
                }
            }
            Gap(14);Rule()
            Headline("餐食照片"){
                if(draft.photo!=null)Inline("移除照片",color=pens.rust){draft=draft.copy(photo=null)}
            }
            draft.photo?.let{m->
                LocalPhoto(m,Modifier.fillMaxWidth().height(192.dp).clip(corner).background(pens.wash).clickable{panel="large"},max=780)
                Gap(7)
                PhotoSuggestion(m){add(it)}
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Inline("拍一张",icon=R.drawable.ic_camera){
                    pending="plate-"+uid()+".jpg"
                    runCatching{take.launch(uri(photoFile(pending)))}.onFailure{pending="";s.notify("手机没有可用的相机应用，请从相册选择")}
                }
                Space(14)
                Inline("从相册选",icon=R.drawable.ic_photo_plus){pick.launch(arrayOf("image/*"))}
            }
            Hint("照片默认只存本机，可随备份恢复。识图需要另行确认。")
            Label("备注","选填")
            Field(draft.note,"口味、饱腹感，或者今天和谁一起吃的",multi=true,minLines=2,limit=3000){draft=draft.copy(note=it)}
            Gap(10)
            Hint("可只记照片或文字。热量只统计已添加的食物。")
        }
    }
    when(panel){
        "find"->NutritionPicker({panel=""},{edit(it)},::add)
        "portion"->PortionDialog(selected,index>=0,{panel=""}){food->
            if(index<0)add(listOf(food))else{
                draft=draft.copy(items=draft.items.mapIndexed{i,p->if(i==index)food else p});panel="";previous=null
            }
        }
        "divide"->DivideMeal(draft.items,{panel=""}){q->previous=draft.items;draft=draft.copy(items=q);panel=""}
        "large"->draft.photo?.let{ref->FullPageDialog({panel=""}){Column{Top("餐食照片");LocalPhoto(ref,Modifier.fillMaxSize(),max=2000)}}}
        "recipe"->{
            var title by rememberSaveable{mutableStateOf(draft.names().take(30))}
            val same=b.recipes.firstOrNull{it.title==title.trim()}
            Question("存为常吃","保存当前食物和份量，方便下次一键复用。",if(same==null)"保存" else "替换",enabled=title.isNotBlank(),close={panel=""},body={
                Field(title,"起个好记的名字",limit=50){title=it}
                if(same!=null)Hint("已经有同名的一餐，确认后替换。",color=pens.rust)
            }){
                val r=Recipe(same?.id?:uid(),title.trim(),draft.items)
                s.update{it.copy(recipes=it.recipes.put(r))};panel="";s.notify("已存为常吃")
            }
        }
    }
}

