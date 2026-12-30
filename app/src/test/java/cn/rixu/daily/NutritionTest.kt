package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlinx.serialization.json.*

class NutritionTest {
    @Test fun pantryOffline(){
        val lib=Pantry(File("src/main/assets/foods.tsv").inputStream())
        assertEquals(7793,lib.size);assertEquals(192,lib.local.size)
        val rice=lib.find("白米饭",0).first().food
        assertTrue(lib.local.all{it.food.valid()})
        assertEquals("USDA · FDC 168930",rice.source)
        assertEquals(130.0,rice.energy,.001)
        assertEquals(195.0,rice.kcal(),.001)
        assertTrue(lib.find("西红柿",0).any{it.food.title.contains("番茄")})
        assertTrue(lib.find("171477",0).any{it.food.title.contains("鸡胸肉")})
        assertTrue(lib.find("corn sweet",0).isNotEmpty())
        assertNotEquals(lib.find("中粒大米",0).first().food.energy,rice.energy,.001)
    }
    @Test fun packageLabels(){
        assertEquals(100.0,kcal(418.4,100.0,0,true),.0001)
        assertEquals(200.0,kcal(80.0,250.0,1,false),.0001)
        assertEquals(50.0,kcal(418.4,.5,2,true),.0001)
        assertEquals(427.5,kcal(285.0,1.5,2,false),.0001)
        val rice=Portion("白米饭",150.0,130.0)
        val juice=Portion("饮料",250.0,180.0,basis=1,kj=true)
        val lunch=Meal(items=listOf(rice,juice))
        assertEquals(302.55258,lunch.kcal(),.001)
        assertEquals("303 千卡",lunch.value())
        val t=listOf(lunch,Meal(note="点心")).intake()
        assertEquals(1,t.unknown)
        assertEquals("约 303 千卡 · 另 1 餐未估",t.caption())
        assertFalse(rice.copy(amount=-2.0).valid())
        assertFalse(rice.copy(amount=Double.NaN).valid())
        assertFalse(rice.copy(energy=Double.POSITIVE_INFINITY).valid())
        assertTrue(Portion("水",200.0,0.0).valid())
    }
    @Test fun sharesAndCarry(){
        val plate=listOf(Portion("土豆",400.0,86.0),Portion("油",24.0,884.0))
        val mine=splitPlate(plate,800.0,250.0)!!
        assertEquals(125.0,mine.first().amount,.001)
        assertEquals(7.5,mine.last().amount,.001)
        assertEquals(173.8,mine.sumOf{it.kcal()},.001)
        assertNull(splitPlate(plate,2.0,3.0))
        assertNull(splitPlate(plate,0.0,0.0))
        val old=Json.parseToJsonElement(codec.encodeToString(Book())).jsonObject
        val prior=JsonObject(old.filterKeys{it !in setOf("meals","recipes","weigh")}+
            ("config" to JsonObject(old["config"]!!.jsonObject.filterKeys{it !in setOf("mealGoal","showMeals")})))
        val restored=codec.decodeFromString<Book>(prior.toString())
        assertTrue(restored.meals.isEmpty()&&restored.config.showMeals)
        val b=restored.copy(meals=listOf(Meal(items=mine)),recipes=listOf(Recipe(title="测试",items=plate)),weigh=listOf(Weigh(kg=72.5)))
        assertEquals(b,codec.decodeFromString<Book>(codec.encodeToString(b)))
        assertFalse(runCatching{Archive.validate(b.copy(meals=listOf(Meal(items=mine,period=-3))))}.isSuccess)
    }
    @Test fun movedRepeatsRespectUserChoice(){
        val b=Book(tasks=listOf(Task("work","安排","2026-12-01",repeat="D",until="2027-01-01")))
        val n=b.task("work@2026-12-13")!!
        val end=b.putTask(n.copy(repeat="D",until="2026-12-15"),future=true)
        assertEquals(1,end.dayTasks("2026-12-15".asDay()).size)
        assertTrue(end.dayTasks("2026-12-16".asDay()).isEmpty())
    }
}
