package io.github.harrisonf.velamap
import kotlin.test.*
class MapTest {
    private val info = """{"data":{"stations":[{"station_id":"s","name":"Park","capacity":70,"lat":40.73,"lon":-74.07}]}}"""
    private val status = """{"last_updated":1000,"data":{"stations":[{"station_id":"s","is_installed":1,"is_renting":1,"is_returning":1,"num_docks_available":3,"num_bikes_available":8,"num_ebikes_available":2,"last_reported":990}]}}"""
    @Test fun countsNotCapacity() { assertEquals("2E 6C  P3",decode(info,status).single().label(1000)) }
    @Test fun unavailable() {
        assertNull(decode(info,status).single().label(1291))
        assertNull(decode(info,null).single().label(1000))
        assertEquals("2E 6C  P–",decode(info,status.replace("returning\":1","returning\":0")).single().label(1000))
    }
    @Test fun full() { assertEquals("2E 6C  P0",decode(info,status.replace(":3,",":0,")).single().label(1000)) }
    @Test fun liveSnapshot() {
        val folder=System.getenv("VELA_TEST_FEED") ?: return
        val stations=decode(java.io.File(folder,"information.json").readText(),java.io.File(folder,"status.json").readText())
        assertTrue(stations.size>2000);assertTrue(stations.any { it.point.lon < -74.04 });assertTrue(stations.count { it.label(System.currentTimeMillis()/1000)!=null }>500)
    }
}
