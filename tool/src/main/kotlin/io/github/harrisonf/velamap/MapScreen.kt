package io.github.harrisonf.velamap

import android.Manifest
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import java.util.Locale
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.thelightphone.sdk.*
import com.thelightphone.sdk.shared.LightServiceMethod
import com.thelightphone.sdk.shared.getOrNull
import com.thelightphone.sdk.ui.*
import kotlinx.coroutines.*
import kotlin.math.*

@EntryPoint object VelaEntry : LightEntryPoint
private val midtown = Point(40.754,-73.985)
private fun seconds() = System.currentTimeMillis()/1000

@InitialScreen
class MapScreen(activity: SealedLightActivity) : SimpleLightScreen<Unit>(activity) {
    private var visible by mutableStateOf(true)
    override fun willShow() { visible=true }
    override fun willHide() { visible=false }
    override fun onAppPause() { visible=false }

    @Composable override fun Content() {
        val theme by LightThemeController.colors.collectAsState()
        LightTheme(colors=theme) { MapBody(visible) }
    }
}

@Composable private fun MapBody(active:Boolean) {
    val permission=rememberPermissionRequestLauncher(Manifest.permission.ACCESS_FINE_LOCATION)
    var gps by remember { mutableStateOf<Point?>(null) }
    var message by remember { mutableStateOf("") }
    var focus by remember { mutableStateOf(midtown) }
    var networks by remember { mutableStateOf(emptyList<Network>()) }
    var network by remember { mutableStateOf<Network?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var country by remember { mutableStateOf<String?>(null) }
    var auto by remember { mutableStateOf(true) }
    val region=network?.id
    var span by remember { mutableStateOf(1400.0) }
    var docks by remember(region) { mutableStateOf(emptyList<Dock>()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(seconds()) }
    var load by remember(region) { mutableStateOf("Loading stations…") }
    var request by remember { mutableIntStateOf(0) }
    var locate by remember { mutableIntStateOf(0) }
    var asked by remember { mutableIntStateOf(0) }
    fun select(n:Network,p:Point=n.point) {
        network=n;focus=p;selected=null;span=1400.0;choosing=false;country=null
    }
    LaunchedEffect(active) { while(active) { now=seconds();delay(5000) } }
    LaunchedEffect(active,request) {
        if(active && networks.isEmpty()) {
            try {
                networks=withContext(Dispatchers.IO){directory(fetch())}.also { check(it.isNotEmpty()) }
                if(network==null) networks.find { it.id=="citi-bike-nyc" }?.let { select(it,midtown) } ?: select(networks.first())
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { load="Offline · tap Retry" }
        }
    }
    LaunchedEffect(active,request,region) {
        if(region==null) return@LaunchedEffect
        while(active) {
            try {
                val rows=withContext(Dispatchers.IO){decode(fetch(region))}
                if(docks.isEmpty() && rows.isNotEmpty() && focus==network?.point) {
                    focus=rows.minBy { focus.distance(it.point) }.point
                }
                docks=rows;now=seconds();load=if(rows.isEmpty()) "No stations · try Cities" else ""
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { load="Offline · tap Retry" }
            delay(60000)
        }
    }
    LaunchedEffect(active,locate,auto,networks) {
        if(!auto || networks.isEmpty()) return@LaunchedEffect
        if(!active) return@LaunchedEffect
        val granted=checkPermission(Manifest.permission.ACCESS_FINE_LOCATION).getOrNull()?.permissionResult==LightServiceMethod.GetPermission.Result.Granted
        if(!granted){
            gps=null
            if(locate>0) message="GPS off"
            if(locate>asked){ asked=locate; permission?.launch() }
            return@LaunchedEffect
        }
        asked=locate
        var center=true
        message="Finding…"
        try {
            while(isActive) {
                callRemoteServiceMethod(LightServiceMethod.RequestLocationUpdates,Unit)
                repeat(4) {
                    val fix=callRemoteServiceMethod(LightServiceMethod.GetCurrentLocation,Unit).getOrNull()
                    val lat=fix?.latitude;val lon=fix?.longitude;val time=fix?.timestampMs
                    if(lat!=null && lon!=null && time!=null && System.currentTimeMillis()-time in 0L..90000L) {
                        val here=Point(lat,lon);gps=here;message="GPS"
                        if(center) {
                            val near=networks.minBy { here.distance(it.point) }
                            if(here.distance(near.point)>80000) { message="No network nearby";gps=null;return@LaunchedEffect }
                            select(near,here);center=false
                        }
                    } else { gps=null;message="No fix" }
                    delay(5000)
                }
            }
        } finally { withContext(NonCancellable){callRemoteServiceMethod(LightServiceMethod.ReleaseLocationUpdates,Unit)} }
    }
    val ink=LightThemeTokens.colors.content
    val paper=LightThemeTokens.colors.background
    val measure=rememberTextMeasurer()
    if(choosing) {
        val countries=remember(networks) { networks.map { it.country }.distinct().associateWith { Locale.forLanguageTag("und-$it").getDisplayCountry(Locale.ENGLISH).ifBlank { it } }.toList().sortedBy { it.second } }
        Column(Modifier.fillMaxSize().background(paper).padding(horizontal=14.dp)) {
            LightText(if(country==null) "‹ Map" else "‹ Countries",LightTextVariant.Subheading,Modifier.fillMaxWidth().clickable { if(country==null) choosing=false else country=null }.padding(vertical=10.dp))
            key(country) {
                LazyColumn(Modifier.weight(1f)) {
                    if(country==null) items(countries) { (code,name) ->
                        LightText(name,LightTextVariant.Detail,Modifier.fillMaxWidth().clickable { country=code }.padding(vertical=13.dp))
                    } else items(networks.filter { it.country==country }) { n ->
                        LightText(n.name,LightTextVariant.Detail,Modifier.fillMaxWidth().clickable { auto=false;gps=null;message="";select(n) }.padding(vertical=12.dp),maxLines=3)
                    }
                }
            }
            LightText("Data: CityBikes · citybik.es",LightTextVariant.Fine,Modifier.padding(vertical=6.dp))
        }
        return
    }
    val points=remember(docks,now){ docks.filter { !it.id.startsWith("vehicles") || it.label(now)!=null } }
    val closest=remember(focus,points,selected){points.find { it.id==selected } ?: points.minByOrNull { it.point.distance(focus) }}
    Column(Modifier.fillMaxSize().background(paper).padding(horizontal=12.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            LightText(message.ifEmpty { network?.name ?: "Bike Share" },LightTextVariant.Detail,Modifier.weight(1f).clickable { choosing=networks.isNotEmpty() },maxLines=2)
            LightText(if(load.startsWith("Offline")) "Retry" else "Refresh",LightTextVariant.Detail,Modifier.clickable { request++ }.padding(8.dp))
        }
        Canvas(Modifier.fillMaxWidth().weight(1f).border(1.dp,ink.copy(alpha=.35f))
            .pointerInput(Unit){detectTransformGestures { _,pan,z,_ ->
                val m=span/size.width;focus=focus.shift(-pan.x*m,pan.y*m);span=(span/z).coerceIn(300.0,52000.0);selected=null
            }}.pointerInput(points){detectTapGestures { pos ->
                val m=span/size.width;val target=focus.shift((pos.x-size.width/2)*m,(size.height/2-pos.y)*m)
                val pick=points.minByOrNull { it.point.distance(target) }
                if(pick!=null && pick.point.distance(target)<m*32.dp.toPx()){selected=pick.id;focus=pick.point}
            }}) {
            val px=size.width/span
            fun xy(p:Point)=center+Offset((focus.east(p)*px).toFloat(),((focus.lat-p.lat)*111100*px).toFloat())
            val scale=when {span<800 -> 100;span<2500 -> 250;span<8000 -> 1000;else -> 5000}
            val step=(scale*px).toFloat()
            val grid=ink.copy(alpha=.13f)
            for(i in -10..10){drawLine(grid,Offset(center.x+i*step,0f),Offset(center.x+i*step,size.height));drawLine(grid,Offset(0f,center.y+i*step),Offset(size.width,center.y+i*step))}
            val occupied=mutableListOf<Offset>()
            val text=TextStyle(color=ink,fontSize=12.sp)
            val visible=points.filter { val v=xy(it.point); v.x in 0f..size.width && v.y in 0f..size.height }
            for(d in visible.sortedBy { if(it.id==closest?.id) -1.0 else it.point.distance(focus) }) {
                val v=xy(d.point);if(v.x !in 0f..size.width || v.y !in 0f..size.height) continue
                val label=d.label(now)
                val chosen=d.id==closest?.id
                drawCircle(ink,if(chosen) 9.dp.toPx() else 4.dp.toPx(),v,style=Stroke(1.5.dp.toPx()))
                if(label!=null) drawCircle(ink,3.dp.toPx(),v)
                if(span<2200 && label!=null && v.y>52.dp.toPx() && v.x in 46.dp.toPx()..size.width-46.dp.toPx() && occupied.none { abs(it.x-v.x)<96.dp.toPx() && abs(it.y-v.y)<40.dp.toPx() } && visible.none { val u=xy(it.point);abs(u.x-v.x)<48.dp.toPx() && v.y-u.y in 6.dp.toPx()..34.dp.toPx() }) {
                    val layout=measure.measure(label,text.copy(color=paper));val top=v-Offset(layout.size.width/2f,layout.size.height+11.dp.toPx())
                    drawRect(ink,top-Offset(4.dp.toPx(),2.dp.toPx()),androidx.compose.ui.geometry.Size(layout.size.width+8.dp.toPx(),layout.size.height+4.dp.toPx()));drawText(layout,topLeft=top);occupied.add(v)
                }
            }
            gps?.let { val p=xy(it);val a=9.dp.toPx();drawCircle(paper,a,p);drawLine(ink,p-Offset(a,0f),p+Offset(a,0f),3.dp.toPx());drawLine(ink,p-Offset(0f,a),p+Offset(0f,a),3.dp.toPx()) }
            drawText(measure,"N ↑  $scale m  ·  citybik.es",Offset(5.dp.toPx(),4.dp.toPx()),text.copy(background=paper))
        }
        val d=closest
        val age=d?.let { ((now-it.at)/60).coerceAtLeast(0) }
        LightText(d?.name ?: load,LightTextVariant.Subheading,Modifier.fillMaxWidth().padding(top=6.dp),align=TextAlign.Center,maxLines=2)
        val report=when {load.isNotEmpty()->load;d==null || d.label(now)==null->"Counts unavailable";d.total!=null->"${d.total} bikes · ${d.parking?:"–"} docks";else->"${d.electric?:"–"} electric · ${d.classic?:"–"} classic · ${d.parking?:"–"} docks"}
        LightText(report,LightTextVariant.Detail,Modifier.fillMaxWidth(),align=TextAlign.Center)
        val distance=if(d==null) "" else "${d.point.distance(gps?:focus).roundToInt()} m from ${if(gps==null) "center" else "you"}"
        LightText(distance+if(d?.label(now)!=null) " · ${age}m ago" else "",LightTextVariant.Fine,Modifier.fillMaxWidth(),align=TextAlign.Center)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            @Composable fun control(title:String,press:()->Unit) { Box(Modifier.weight(1f).height(50.dp).clickable(onClick=press),contentAlignment=Alignment.Center){LightText(title,LightTextVariant.Detail)} }
            control("−"){span=(span*2).coerceAtMost(52000.0)}
            control("Cities"){choosing=networks.isNotEmpty()}
            control("Locate"){ auto=true;locate++ }
            control("+"){span=(span/2).coerceAtLeast(300.0)}
        }
    }
}