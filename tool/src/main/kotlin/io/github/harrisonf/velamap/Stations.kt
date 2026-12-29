package io.github.harrisonf.velamap

import kotlinx.serialization.json.*
import kotlin.math.*
import java.net.URL
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

private fun wrap(x:Double) = ((x+180)%360+360)%360-180

data class Point(val lat:Double,val lon:Double) {
    val eastScale get() = 111320.0*cos(Math.toRadians(lat)).coerceAtLeast(.001)
    fun east(p:Point) = wrap(p.lon-lon)*eastScale
    fun distance(p:Point) = hypot((lat-p.lat)*111100,east(p))
    fun shift(east:Double,north:Double) = Point((lat+north/111100).coerceIn(-90.0,90.0),wrap(lon+east/eastScale))
}
data class Network(val id:String,val name:String,val country:String,val point:Point)
data class Dock(val id:String,val name:String,val point:Point,val at:Long,val electric:Int?,val classic:Int?,val parking:Int?,val total:Int?=null) {
    fun label(now:Long):String? {
        if (now-at !in -60L..300L || (electric==null && total==null && parking==null)) return null
        if(total!=null) return "${total}B  P${parking ?: "–"}"
        return "${electric ?: "–"}E ${classic ?: "–"}C  P${parking ?: "–"}"
    }
}
private fun JsonObject.str(key:String) = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.num(key:String) = str(key)?.toIntOrNull()?.takeIf { it>=0 }
private fun JsonObject.point():Point? {
    val lat=str("latitude")?.toDoubleOrNull() ?: return null
    val lon=str("longitude")?.toDoubleOrNull() ?: return null
    return Point(lat,lon).takeIf { lat in -90.0..90.0 && lon in -180.0..180.0 }
}
private val validId=Regex("[A-Za-z0-9_-]+")
fun directory(text:String) = Json.parseToJsonElement(text).jsonObject.getValue("networks").jsonArray.mapNotNull {
    val n=it.jsonObject
    val id=n.str("id")?.takeIf { validId.matches(it) } ?: return@mapNotNull null
    val loc=n["location"] as? JsonObject ?: return@mapNotNull null
    Network(id,"${loc.str("city") ?: ""} · ${n.str("name") ?: id}",loc.str("country") ?: "–",loc.point() ?: return@mapNotNull null)
}.distinctBy { it.id }.sortedBy { it.name }

private fun timestamp(raw:String?):Long? {
    val value=raw ?: return null
    value.toLongOrNull()?.let { return if(it>100000000000L) it/1000 else it }
    val iso=value.replace("+00:00Z","Z")
    return runCatching { Instant.parse(if(iso.length==19) iso+"Z" else iso).epochSecond }.getOrNull()
}
fun decode(text:String):List<Dock> {
    val network=Json.parseToJsonElement(text).jsonObject.getValue("network").jsonObject
    return listOf("stations","vehicles").flatMap { type ->
        (network[type] as? JsonArray).orEmpty().mapNotNull { item ->
            val row=item as? JsonObject ?: return@mapNotNull null
            val pos=row.point() ?: return@mapNotNull null
            val id=type+ (row.str("id") ?: return@mapNotNull null)
            val extra=row["extra"] as? JsonObject ?: JsonObject(emptyMap())
            fun off(key:String)=extra.str(key) in listOf("0","false")
            if(off("installed") || off("online")) return@mapNotNull null
            val at=timestamp(row.str("timestamp")) ?: 0L
            val reported=minOf(at,timestamp(extra.str("last_updated")) ?: at)
            if(type=="vehicles") {
                val kind=row.str("kind")
                if(kind !in listOf("bike","ebike")) return@mapNotNull null
                val electric=if(kind=="ebike") 1 else 0
                return@mapNotNull Dock(id,if(electric==1) "E-bike" else "Bike",pos,reported,electric,1-electric,null)
            }
            val locked=extra.str("locked") in listOf("true","1")
            val bikes=row.num("free_bikes")?.takeUnless { locked || off("renting") }
            val electric=extra.num("ebikes")?.takeIf { bikes!=null && it<=bikes }
            val parking=row.num("empty_slots")?.takeUnless { locked || off("returning") }
            Dock(id,row.str("name") ?: "Station",pos,reported,electric,electric?.let { bikes!!-it },parking,bikes?.takeIf { electric==null })
        }
    }.distinctBy { it.id }
}
internal fun fetch(id:String?=null):String {
    require(id==null || validId.matches(id))
    val suffix=id?.let { "/$it" } ?: ""
    val c=URL("https://api.citybik.es/v2/networks$suffix").openConnection() as HttpsURLConnection
    c.connectTimeout=10000; c.readTimeout=20000
    try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
}
