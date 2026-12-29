package io.github.harrisonf.velamap

import android.Manifest
import androidx.compose.foundation.*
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
    var message by remember { mutableStateOf("NY / NJ") }
    var focus by remember { mutableStateOf(midtown) }
    var span by remember { mutableStateOf(1400.0) }
    var docks by remember { mutableStateOf(emptyList<Dock>()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(seconds()) }
    var load by remember { mutableStateOf("Loading stations…") }
    var request by remember { mutableIntStateOf(0) }
    var locate by remember { mutableIntStateOf(0) }
    var asked by remember { mutableIntStateOf(0) }
    var info by remember { mutableStateOf<String?>(null) }
    var infoAt by remember { mutableLongStateOf(0) }
    LaunchedEffect(active) { while(active) { now=seconds();delay(5000) } }
    LaunchedEffect(active,request) {
        while(active) {
            try {
                if(info==null || seconds()-infoAt>3600) {
                    val data=withContext(Dispatchers.IO){fetch("information")}
                    val initial=withContext(Dispatchers.Default){decode(data,null)}
                    check(initial.isNotEmpty());info=data;infoAt=seconds();docks=initial
                }
                val source=info ?: break
                val rows=withContext(Dispatchers.IO){decode(source,fetch("status"))}
                check(rows.isNotEmpty());docks=rows;now=seconds();load=""
            } catch(e:CancellationException) { throw e }
            catch(_:Exception) { load="Offline · tap Retry" }
            delay(60000)
        }
    }
    LaunchedEffect(active,locate) {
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
                        if(lat in 40.51..40.96 && lon in -74.16..-73.70) {
                            val here=Point(lat,lon);gps=here;message="GPS"
                            if(center) { focus=here;selected=null;center=false }
                        } else { gps=null;message="Outside NYC/NJ";return@LaunchedEffect }
                    } else { gps=null;message="No fix" }
                    delay(5000)
                }
            }
        } finally { withContext(NonCancellable){callRemoteServiceMethod(LightServiceMethod.ReleaseLocationUpdates,Unit)} }
    }
    val ink=LightThemeTokens.colors.content
    val paper=LightThemeTokens.colors.background
    val measure=rememberTextMeasurer()
    val closest=remember(focus,docks,selected){docks.find { it.id==selected } ?: docks.minByOrNull { it.point.distance(focus) }}
    Column(Modifier.fillMaxSize().background(paper).padding(horizontal=12.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            LightText("VELA  /  $message",LightTextVariant.Detail)
            LightText(if(load.startsWith("Offline")) "Retry" else "Refresh",LightTextVariant.Detail,Modifier.clickable { request++ }.padding(8.dp))
        }
        Canvas(Modifier.fillMaxWidth().weight(1f).border(1.dp,ink.copy(alpha=.35f))
            .pointerInput(Unit){detectTransformGestures { _,pan,z,_ ->
                val m=span/size.width;focus=focus.shift(-pan.x*m,pan.y*m);span=(span/z).coerceIn(300.0,52000.0);selected=null
            }}.pointerInput(docks){detectTapGestures { pos ->
                val m=span/size.width;val target=focus.shift((pos.x-size.width/2)*m,(size.height/2-pos.y)*m)
                val pick=docks.minByOrNull { it.point.distance(target) }
                if(pick!=null && pick.point.distance(target)<m*32.dp.toPx()){selected=pick.id;focus=pick.point}
            }}) {
            val px=size.width/span
            fun xy(p:Point)=center+Offset(((p.lon-focus.lon)*84400*px).toFloat(),((focus.lat-p.lat)*111100*px).toFloat())
            val scale=when {span<800 -> 100;span<2500 -> 250;span<8000 -> 1000;else -> 5000}
            val step=(scale*px).toFloat()
            val grid=ink.copy(alpha=.13f)
            for(i in -10..10){drawLine(grid,Offset(center.x+i*step,0f),Offset(center.x+i*step,size.height));drawLine(grid,Offset(0f,center.y+i*step),Offset(size.width,center.y+i*step))}
            val occupied=mutableListOf<Offset>()
            val text=TextStyle(color=ink,fontSize=12.sp)
            val visible=docks.filter { val v=xy(it.point); v.x in 0f..size.width && v.y in 0f..size.height }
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
            drawText(measure,"N ↑   $scale m / grid",Offset(5.dp.toPx(),4.dp.toPx()),text.copy(background=paper))
        }
        val d=closest
        val age=d?.let { ((now-it.at)/60).coerceAtLeast(0) }
        LightText(d?.name ?: load,LightTextVariant.Subheading,Modifier.fillMaxWidth().padding(top=6.dp),align=TextAlign.Center,maxLines=2)
        val report=when {load.isNotEmpty()->load;d==null || d.label(now)==null->"Counts unavailable";else->"${d.electric?:"–"} electric · ${d.classic?:"–"} classic · ${d.parking?:"–"} docks"}
        LightText(report,LightTextVariant.Detail,Modifier.fillMaxWidth(),align=TextAlign.Center)
        val distance=if(d==null) "" else "${d.point.distance(gps?:focus).roundToInt()} m from ${if(gps==null) "center" else "you"}"
        LightText(distance+if(d?.label(now)!=null) " · ${age}m ago" else "",LightTextVariant.Fine,Modifier.fillMaxWidth(),align=TextAlign.Center)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            @Composable fun control(title:String,press:()->Unit) { Box(Modifier.weight(1f).height(50.dp).clickable(onClick=press),contentAlignment=Alignment.Center){LightText(title,LightTextVariant.Detail)} }
            control("−"){span=(span*2).coerceAtMost(52000.0)}
            control("NYC"){focus=midtown;span=1400.0;selected=null}
            control("Locate"){ locate++ }
            control("+"){span=(span/2).coerceAtLeast(300.0)}
        }
    }
}
