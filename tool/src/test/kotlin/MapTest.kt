package io.github.harrisonf.velamap
import kotlin.test.*
class MapTest {
    private val row="""{"network":{"stations":[{"id":"a","name":"Park","latitude":-33,"longitude":151,"timestamp":"2026-01-01T00:00:00.000+00:00Z","free_bikes":8,"empty_slots":0,"extra":{"slots":70,"ebikes":2}}]}}"""
    @Test fun availability() {
        val d=decode(row).single()
        assertEquals(1767225600L,d.at);assertEquals("2E 6C  P0",d.label(d.at));assertNull(d.label(d.at+301))
        assertEquals("8B  P0",decode(row.replace("ebikes","other")).single().label(d.at))
        assertEquals("2E 6C  P–",decode(row.replace("slots\":70","returning\":0")).single().label(d.at))
    }
    @Test fun roaming() {
        val v=decode(row.replace("stations","vehicles").replace("Park","Bike").replace("\"name\"", "\"kind\"").replace("Bike","ebike")).single()
        assertEquals(1,v.electric);assertNull(v.parking)
    }
    @Test fun geography() {
        val a=Point(0.0,179.999);assertTrue(a.distance(Point(0.0,-179.999))<230)
        assertTrue(a.shift(500.0,0.0).lon<0)
    }
    @Test fun live() {
        if(System.getenv("VELA_NETWORK_TEST")!="yes") return
        val list=directory(fetch());println("${list.size} networks / ${list.map{it.country}.distinct().size} country codes")
        assertTrue(list.size>500)
        for(id in listOf("citi-bike-nyc","velib","santander-cycles","bicing","bixi-montreal","bikesampa","charichari-tokyo").filter { id -> list.any{it.id==id} }) {
            val data=decode(fetch(id));println("$id: ${data.size} points; ${data.count {it.label(System.currentTimeMillis()/1000)!=null}} fresh")
            assertTrue(data.isNotEmpty())
        }
    }
}