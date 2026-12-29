package io.github.harrisonf.velamap

import kotlinx.serialization.json.*
import kotlin.math.hypot
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class Point(val lat:Double,val lon:Double) {
    fun distance(p:Point) = hypot((lat-p.lat)*111100,(lon-p.lon)*84400)
    fun shift(east:Double,north:Double) = Point((lat+north/111100).coerceIn(40.51,40.96),(lon+east/84400).coerceIn(-74.16,-73.70))
}
data class Dock(val id:String,val name:String,val point:Point,val at:Long,val electric:Int?,val classic:Int?,val parking:Int?) {
    fun label(now:Long):String? {
        if (now-at !in -60L..300L || (electric==null && parking==null)) return null
        return "${electric ?: "–"}E ${classic ?: "–"}C  P${parking ?: "–"}"
    }
}
private fun JsonObject.str(key:String) = get(key)?.jsonPrimitive?.contentOrNull
private fun JsonObject.num(key:String) = str(key)?.toIntOrNull() ?: -1
private fun JsonObject.rows() = getValue("data").jsonObject.getValue("stations").jsonArray.map { it.jsonObject }
fun decode(info:String,status:String?):List<Dock> {
    val feed=status?.let { Json.parseToJsonElement(it).jsonObject }
    val time=feed?.str("last_updated")?.toLongOrNull() ?: 0
    val states=feed?.rows()?.associateBy { it.str("station_id") }.orEmpty()
    return Json.parseToJsonElement(info).jsonObject.rows().mapNotNull { i ->
        val id=i.str("station_id") ?: return@mapNotNull null
        val name=i.str("name") ?: return@mapNotNull null
        val lat=i.str("lat")?.toDoubleOrNull() ?: return@mapNotNull null
        val lon=i.str("lon")?.toDoubleOrNull() ?: return@mapNotNull null
        if (lat !in 40.51..40.96 || lon !in -74.16..-73.70) return@mapNotNull null
        val s=states[id] ?: JsonObject(emptyMap())
        val installed=s.num("is_installed")==1
        val bikes=s.num("num_bikes_available")
        val electric=s.num("num_ebikes_available").takeIf { installed && s.num("is_renting")==1 && it in 0..bikes }
        val parking=s.num("num_docks_available").takeIf { installed && s.num("is_returning")==1 && it>=0 }
        Dock(id,name,Point(lat,lon),minOf(time,s.str("last_reported")?.toLongOrNull() ?: 0),electric,electric?.let { bikes-it },parking)
    }.distinctBy { it.id }
}
internal fun fetch(kind:String):String {
    val c=URL("https://gbfs.lyft.com/gbfs/1.1/bkn/en/station_$kind.json").openConnection() as HttpsURLConnection
    c.connectTimeout=10000; c.readTimeout=15000
    try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}
