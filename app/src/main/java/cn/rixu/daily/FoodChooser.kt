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


import androidx.compose.ui.window.DialogProperties
import java.util.Locale

@Composable fun FullPageDialog(close:()->Unit,content:@Composable ()->Unit){
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)){
        Box(Modifier.fillMaxSize().background(pens.paper).safeDrawingPadding().imePadding(),contentAlignment=Alignment.TopCenter){
            Box(Modifier.widthIn(max=660.dp).fillMaxSize()){
                CompositionLocalProvider(localGoBack provides close,content=content)
            }
        }
    }
}
@Composable fun NutritionPicker(close:()->Unit,choose:(Portion)->Unit,add:(List<Portion>)->Unit){
    val s=ui;val b=book
    var query by rememberSaveable{mutableStateOf("")}
    var category by rememberSaveable{mutableIntStateOf(0)}
    val pantry by produceState<Pantry?>(null){value=withContext(Dispatchers.IO){s.r.pantry()}}
    val recents=remember(b.recipes,b.meals){b.favorites()}
    val result by produceState<List<Dish>?>(null,pantry,query,category){
        val data=pantry?:return@produceState
        value=null
        if(query!="")delay(105)
        value=withContext(Dispatchers.Default){data.find(query,category)}
    }
    val rows=result
    val list=rememberLazyListState()
    LaunchedEffect(category,query){list.scrollToItem(0)}
    FullPageDialog(close){
        Column{
            Top("添加食物",actions={Inline("自己填",icon=R.drawable.ic_pencil){choose(Portion())}})
            Column(Modifier.padding(horizontal=19.dp)){
                Gap()
                Row(verticalAlignment=Alignment.CenterVertically){
                    Field(query,"搜索米饭、鸡蛋、豆腐或英文名",Modifier.weight(1f),limit=88){query=it}
                    if(query.isNotEmpty())Tool(R.drawable.ic_x,"清空搜索"){query=""}
                }
                Gap(10)
                if(query.isBlank())Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    pantry?.categories?.forEachIndexed{i,cat->Pick(cat,category==i){category=i}}
                }
                Gap(8)
                Hint(if(query.isBlank())"克数按可食部分计。选中后能改份量。" else "搜不到时可按包装填入，最多显示前 100 项。")
            }
            LazyColumn(state=list,contentPadding=PaddingValues(19.dp,8.dp,19.dp,22.dp)){
                if(query.isBlank()&&category==0){
                    item{Line("按包装或总热量录入","千焦、千卡或已知的一份热量",R.drawable.ic_calculator){choose(Portion())}}
                    if(b.recipes.isNotEmpty()){
                        item{Label("常吃的一餐","添加后可改")}
                        items(b.recipes.takeLast(6).reversed()){r->
                            Line(r.title,r.items.joinToString("、"){it.title},R.drawable.ic_chef_hat,r.items.sumOf{it.kcal()}.inKcal()+" 千卡"){add(r.items)}
                        }
                    }
                    if(recents.isNotEmpty())item{
                        Label("最近用过")
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            recents.forEach{p->Pick(p.title.take(16)){choose(p)}}
                        }
                        Gap(8)
                    }
                    item{Label("常见食物","千卡 / 100 克")}
                }
                if(rows==null)item{Gap(20);LinearProgressIndicator(Modifier.fillMaxWidth())}
                else{
                    if(rows.isEmpty())item{
                        Empty("没有找到这个名称。试试短一点的关键词，也可直接填包装上的能量值。")
                        Primary("自己填"){choose(Portion(title=query.take(120)))}
                    }
                    items(rows){dish->
                        val p=dish.food
                        Line(p.title,if(dish.group=="餐馆参考")"美国餐馆样本 · 油量可能不同" else if(dish.group!="")
                            "例  1 "+p.unit+" ≈ "+p.label() else p.source,
                            value=p.energy.shortN()+" 千卡 / 100 克"){choose(p)}
                    }
                }
                item{Gap(13);Hint("USDA FoodData Central · SR Legacy。碗、片、勺的份量只是参考，可在下一步修改。")}
            }
        }
    }
}

@Composable fun PortionDialog(seed:Portion,edit:Boolean,close:()->Unit,save:(Portion)->Unit){
    var title by rememberSaveable{mutableStateOf(seed.title)}
    var amount by rememberSaveable{mutableStateOf(seed.amount.shortN())}
    var energy by rememberSaveable{mutableStateOf(if(seed.source=="自填"&&seed.energy==0.0&&!edit)"" else seed.energy.shortN())}
    var basis by rememberSaveable{mutableIntStateOf(seed.basis)}
    var kj by rememberSaveable{mutableStateOf(seed.kj)}
    val food=seed.copy(title=title.trim(),amount=amount.toDoubleOrNull()?:-1.0,energy=energy.toDoubleOrNull()?:-1.0,basis=basis,kj=kj)
    val changed=food.title!=seed.title||food.energy!=seed.energy||basis!=seed.basis||kj!=seed.kj
    val source=if(changed&&seed.source!="自填")"手动调整" else seed.source
    val ok=food.valid()
    val isPreset=seed.serving>0&&seed.basis==basis
    FullPageDialog(close){
        Pad(if(edit)"调整食物" else "份量与热量",bottom={
            BottomSave(if(edit)"更新这一项" else "加到这一餐",ok){
                save(food.copy(source=source,serving=if(isPreset)seed.serving else 0.0))
            }
        }){
            Label("食物名称")
            Field(title,"例如 手工酸奶",limit=350){title=it}
            Label("怎样标注能量")
            Choices(listOf("每 100 克","每 100 毫升","每份"),basis){i->
                if(i!=basis){basis=i;amount=if(i==2)"1" else "100";energy=""}
            }
            Gap(12)
            Row(verticalAlignment=Alignment.CenterVertically){
                Field(energy,"标注值",Modifier.weight(1f),decimal=true){v->v.decimalInput()?.let{energy=it}}
                Space(8)
                Choices(listOf("千卡","千焦"),if(kj)1 else 0){i->kj=i==1}
            }
            Gap(7)
            Hint(if(basis==2)"已知这餐的总热量时，填入总值，下面吃了多少填 1 份。" else servingLabels[basis]+if(kj)"的千焦数（kJ）" else "的千卡数（kcal）")
            Label("实际吃了多少",servingUnits[basis])
            Field(amount,"数量",decimal=true){it.decimalInput()?.let{n->amount=n}}
            Gap(9)
            val unit=if(isPreset)seed.unit else if(basis==2)"份" else servingUnits[basis]
            val example=if(isPreset)seed.serving else if(basis!=2)100.0 else 1.0
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf(.5,1.0,1.5,2.0).forEach{factor->
                    val quantity=(factor*example).shortN()
                    Pick((if(isPreset||basis==2)factor.shortN() else quantity)+" "+unit,amount==quantity){amount=quantity}
                }
            }
            Gap(8)
            if(isPreset)Hint("1 "+unit+" 暂按 "+example.shortN()+" "+servingUnits[basis]+"，有称重结果就按实填。")
            Gap(14)
            SheetNote{
                if(food.amount>0.0&&food.energy>=0.0&&food.kcal()<=100000){
                    Txt("约 "+food.kcal().shortN()+" 千卡",size=24,serif=true)
                    Hint(food.info()+"   ×   "+food.label()+(if(kj)"  ·  千焦 ÷ 4.184" else ""))
                }else Hint("输入能量和实际份量后，显示本项热量。")
            }
            Gap(10)
            if(!ok&&energy!=""&&amount!="")Hint(if(title.isBlank())"还要填上食物名称。"else "请检查能量和数量，实际份量需要大于零。",color=pens.rust)
            if(seed.source.startsWith("USDA")){
                val s=ui
                val id=seed.source.substringAfterLast(" ")
                Line(seed.source,if(source=="手动调整")"原始数据，记录将标为手动调整" else "查看原始食物说明（联网）",R.drawable.ic_external_link){
                    s.link("https://fdc.nal.usda.gov/food-details/$id/nutrients")
                }
            }else if(seed.source.startsWith("照片"))Hint("来自照片估算。请核对实际食材、份量、油和酱料。")
        }
    }
}

@Composable fun DivideMeal(items:List<Portion>,close:()->Unit,accept:(List<Portion>)->Unit){
    var total by rememberSaveable{mutableStateOf("")}
    var ate by rememberSaveable{mutableStateOf("")}
    val parts=splitPlate(items,total.toDoubleOrNull()?:0.0,ate.toDoubleOrNull()?:0.0)
    Question("按比例分餐","把这餐的所有食物按同一比例折算。适合分布均匀的食物。",ok="换算",enabled=parts!=null,close=close,body={
        Field(total,"成品总重（克）",decimal=true){it.decimalInput()?.let{n->total=n}}
        Gap(10)
        Field(ate,"自己吃的重量（克）",decimal=true){it.decimalInput()?.let{n->ate=n}}
        Gap(10)
        if(parts!=null)Txt("你这份约 "+parts.sumOf{it.kcal()}.inKcal()+" 千卡",color=pens.olive)
        else if(ate!="")Hint("检查自己吃的重量是否小于或等于总重。每项折算后至少 0.01 单位。")
    }){parts?.let(accept)}
}

