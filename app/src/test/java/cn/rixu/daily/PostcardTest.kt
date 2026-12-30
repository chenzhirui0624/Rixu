package cn.rixu.daily

import org.junit.Assert.*
import org.junit.Test

class PostcardTest{
    private fun photo(n:Int,a:Int=0,i:Int=-1)=TownPhoto("c$n",a,i,"2026-08-11",MediaRef(n.toString().padStart(64,'0'),"a.jpg","image/jpeg",51L))

    @Test fun allVisitorsAndEveryChoice(){
        assertEquals(locals.size,walkBooks.size)
        for(option in 0..1){
            var p=Pet()
            for((i,stops) in walkBooks.withIndex()){
                assertEquals(3,stops.size)
                assertEquals(3,stops.distinctBy{it.place}.size)
                assertFalse(stops.any{it.place==6+i})
                p=p.withBond(i,10).invite(i)
                val prior=p.coins
                for((j,walk) in stops.withIndex()){
                    assertEquals(walk,p.town.nextPage())
                    assertEquals(j,p.town.pages(i))
                    p=p.visit(walk.place)
                    val c=photo(i*3+j,walk.place,i)
                    val q=p.storePhoto(c)
                    assertEquals(q,q.storePhoto(c))
                    assertEquals(q,q.inscribe(c.id,2))
                    p=q.inscribe(c.id,option)
                    assertEquals(option,p.town.walks["$i/$j"])
                    assertEquals(p,p.inscribe(c.id,1-option))
                    assertTrue(p.sensibleTown())
                    assertNotEquals(walk.reply(0),walk.reply(1))
                    assertNotEquals(walk.choice(0),walk.choice(1))
                }
                assertTrue(p.coins-prior>=22)
                assertNull(p.town.nextPage());assertEquals(28,p.affinity(i))
            }
            assertEquals(18,p.town.walks.size)
            assertEquals(18,p.town.photos.size)
            for(k in 0 until 18)p=p.removePhoto("c$k")
            assertTrue(p.town.photos.isEmpty());assertEquals(18,p.town.walks.size)
            assertEquals(18,p.stat("同行手记"));assertTrue(p.sensibleTown())
        }
    }
    @Test fun capacityAttachmentAndRecoveryGuards(){
        var p=Pet()
        for(k in 0 until PRINTS)p=p.storePhoto(photo(k))
        assertEquals(PRINTS,p.town.photos.size)
        assertEquals(p,p.storePhoto(photo(PRINTS)))
        val day="2026-08-11"
        val entry=Entry(id="a",day=day,text="保留这句话",draft=false)
        val start=Book(pet=p,diary=listOf(entry))
        val b=start.keepPhoto("c2",day)
        assertEquals(b,b.keepPhoto("c2",day));assertEquals(PRINTS,b.media().size)
        assertFalse(b.diary.first().draft);assertEquals(entry.text,b.diary.first().text)
        val after=b.copy(pet=p.removePhoto("c2"))
        assertEquals(PRINTS,after.media().size)
        assertEquals(PRINTS-1,after.pet.town.photos.size)
        assertEquals(PRINTS,after.pet.storePhoto(photo(PRINTS)).town.photos.size)
        Archive.validate(b);Archive.validate(after)
        for(t in listOf(p.town.copy(photos=p.town.photos+photo(PRINTS+1)),p.town.copy(walks=mapOf("1/1" to 0)),
            p.town.copy(photos=listOf(photo(0,30))),p.town.copy(photos=listOf(photo(1),photo(1))),
            p.town.copy(photos=listOf(photo(2).copy(day="800"))),p.town.copy(walks=mapOf("4/0" to 3)))){
            assertFalse(t.holidayValid())
        }
    }
}
