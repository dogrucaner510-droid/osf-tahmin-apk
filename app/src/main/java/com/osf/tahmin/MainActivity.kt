package com.osf.tahmin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private val TR = Locale("tr", "TR")
private val ForecastColor = Color(0xFF1565C0)
private val ActualColor = Color(0xFFEF6C00)
private val GoodColor = Color(0xFF2E7D32)
private val WarnColor = Color(0xFFF9A825)
private val BadColor = Color(0xFFC62828)

fun fmt(v: Double): String = NumberFormat.getNumberInstance(TR).apply { maximumFractionDigits = 0 }.format(v)
fun fmtPct(v: Double?): String = if (v == null) "–" else (if (v > 0) "+" else "") +
    NumberFormat.getNumberInstance(TR).apply { maximumFractionDigits = 1; minimumFractionDigits = 1 }.format(v) + "%"

fun pctColor(v: Double?): Color = when {
    v == null -> Color.Gray
    kotlin.math.abs(v) <= 3 -> GoodColor
    kotlin.math.abs(v) <= 10 -> WarnColor
    else -> BadColor
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = ForecastColor)) {
                Surface(Modifier.fillMaxSize()) { App(settings) }
            }
        }
    }
}

sealed class Screen {
    object Months : Screen()
    data class Month(val item: MonthItem) : Screen()
    data class Day(val month: MonthData, val day: DayItem) : Screen()
    object Settings : Screen()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(settings: Settings) {
    val api = remember { Api(settings) }
    var stack by remember { mutableStateOf(listOf<Screen>(if (settings.isConfigured) Screen.Months else Screen.Settings)) }
    val screen = stack.last()
    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { pop() }

    var reloadTick by remember { mutableIntStateOf(0) }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(
                    when (screen) {
                        is Screen.Months -> "Dağıtım Tahminleri"
                        is Screen.Month -> screen.item.label
                        is Screen.Day -> "${screen.day.day} ${screen.month.label}"
                        is Screen.Settings -> "Ayarlar"
                    }
                )
            },
            navigationIcon = {
                if (stack.size > 1) IconButton(onClick = { pop() }) { Icon(Icons.Filled.ArrowBack, "Geri") }
            },
            actions = {
                if (screen is Screen.Months || screen is Screen.Month) {
                    IconButton(onClick = { reloadTick++ }) { Icon(Icons.Filled.Refresh, "Yenile") }
                }
                if (screen !is Screen.Settings) {
                    IconButton(onClick = { push(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Ayarlar") }
                }
            },
        )
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (screen) {
                is Screen.Months -> MonthsScreen(api, reloadTick) { push(Screen.Month(it)) }
                is Screen.Month -> MonthScreen(api, screen.item, reloadTick) { m, d -> push(Screen.Day(m, d)) }
                is Screen.Day -> DayScreen(screen.day)
                is Screen.Settings -> SettingsScreen(settings) {
                    stack = listOf(Screen.Months)
                }
            }
        }
    }
}

@Composable
fun <T> Loader(key: Any, load: suspend (Boolean) -> T, refreshTick: Int, content: @Composable (T) -> Unit) {
    var data by remember(key) { mutableStateOf<T?>(null) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var loading by remember(key) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var firstTick by remember(key) { mutableIntStateOf(refreshTick) }
    fun run(force: Boolean) {
        loading = true; error = null
        scope.launch {
            try { data = load(force) } catch (e: Exception) { error = e.message ?: e.toString() }
            loading = false
        }
    }
    LaunchedEffect(key) { run(false) }
    LaunchedEffect(refreshTick) { if (refreshTick != firstTick) { firstTick = refreshTick; run(true) } }

    when {
        loading && data == null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Yükleniyor… (ilk açılış 10-20 sn sürebilir)", color = Color.Gray)
            }
        }
        error != null && data == null -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error!!, color = BadColor)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { run(false) }) { Text("Tekrar dene") }
            }
        }
        data != null -> Column {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            content(data!!)
        }
    }
}

@Composable
fun MonthsScreen(api: Api, tick: Int, onOpen: (MonthItem) -> Unit) {
    Loader("months", { api.months() }, tick) { months ->
        if (months.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Henüz dosya yok.") }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(months) { m ->
                    Card(Modifier.fillMaxWidth().clickable { onOpen(m) }) {
                        Column(Modifier.padding(16.dp)) {
                            Text(m.label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                            Text("Güncelleme: ${m.updated.take(10)}", color = Color.Gray, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthScreen(api: Api, item: MonthItem, tick: Int, onDay: (MonthData, DayItem) -> Unit) {
    Loader(item.id, { force -> api.month(item.id, force) }, tick) { m ->
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Ay özeti", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "${m.forecastDays} gün tahmin · ${m.comparableDays} gün gerçekleşen",
                            color = Color.Gray, fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row {
                            Stat("Toplam tahmin", "${fmt(m.forecastAllDays)} kWh", Modifier.weight(1f))
                            Stat("Genel toplam", "${fmt(m.lotAllDays.toDouble())} Lot", Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Gerçekleşen günlerde karşılaştırma", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        CompanyHeader()
                        m.companies.forEach { CompanyRow(it) }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        CompanyRow(m.total, bold = true)
                    }
                }
            }
            item {
                Text("Günler", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
            }
            items(m.days.reversed()) { d -> DayCard(d) { onDay(m, d) } }
        }
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = Color.Gray, fontSize = 12.sp)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun CompanyHeader() {
    Row(Modifier.fillMaxWidth()) {
        listOf("Şirket" to 1.1f, "Tahmin" to 1f, "Gerçek." to 1f, "Fark" to 0.8f).forEach { (t, w) ->
            Text(t, Modifier.weight(w), color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
fun CompanyRow(c: CompanySummary, bold: Boolean = false) {
    val fw = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(c.name, Modifier.weight(1.1f), fontWeight = fw, fontSize = 14.sp)
        Text(fmt(c.forecast), Modifier.weight(1f), fontWeight = fw, fontSize = 14.sp)
        Text(fmt(c.actual), Modifier.weight(1f), fontWeight = fw, fontSize = 14.sp)
        Text(fmtPct(c.diffPct), Modifier.weight(0.8f), fontWeight = FontWeight.Bold, color = pctColor(c.diffPct), fontSize = 14.sp)
    }
}

@Composable
fun DayCard(d: DayItem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).background(pctColor(d.diffPct).copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                Alignment.Center,
            ) { Text("${d.day}", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Tahmin: ${fmt(d.forecast.total)} kWh", fontSize = 14.sp)
                Text(
                    if (d.actual != null) "Gerçekleşen: ${fmt(d.actual.total)} kWh" else "Gerçekleşen: henüz yok",
                    fontSize = 14.sp, color = if (d.actual != null) Color.Unspecified else Color.Gray,
                )
                Text("${d.lot} Lot", fontSize = 12.sp, color = Color.Gray)
            }
            Text(fmtPct(d.diffPct), fontWeight = FontWeight.Bold, color = pctColor(d.diffPct), fontSize = 16.sp)
        }
    }
}

@Composable
fun DayScreen(d: DayItem) {
    var company by remember { mutableIntStateOf(0) }
    val names = listOf("Toplam", "Bedaş", "Ayedaş", "Toroslar")
    val series: List<Pair<Double, Double>> = d.hours.map {
        when (company) {
            1 -> it.bedasT to it.bedasG
            2 -> it.ayedasT to it.ayedasG
            3 -> it.torosT to it.torosG
            else -> it.totalT to it.totalG
        }
    }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEachIndexed { i, n ->
                    FilterChip(selected = company == i, onClick = { company = i }, label = { Text(n) })
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Legend(ForecastColor, "Tahmin"); Spacer(Modifier.width(16.dp)); Legend(ActualColor, "Gerçekleşen")
                    }
                    Spacer(Modifier.height(8.dp))
                    HourChart(series, hasActual = d.actual != null)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("00", "06", "12", "18", "24").forEach { Text(it, fontSize = 11.sp, color = Color.Gray) }
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                listOf("Saat" to 0.8f, "Tahmin" to 1f, "Gerçek." to 1f, "Fark" to 0.8f).forEach { (t, w) ->
                    Text(t, Modifier.weight(w), color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
        items(d.hours.indices.toList()) { i ->
            val h = d.hours[i]
            val (t, g) = series[i]
            val pct = if (d.actual != null && g > 0) (t - g) / g * 100 else null
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(h.hour, Modifier.weight(0.8f), fontSize = 14.sp)
                Text(fmt(t), Modifier.weight(1f), fontSize = 14.sp)
                Text(if (d.actual != null) fmt(g) else "–", Modifier.weight(1f), fontSize = 14.sp)
                Text(fmtPct(pct), Modifier.weight(0.8f), fontSize = 14.sp, color = pctColor(pct), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(4.dp)); Text(label, fontSize = 13.sp)
    }
}

@Composable
fun HourChart(series: List<Pair<Double, Double>>, hasActual: Boolean) {
    val max = series.maxOfOrNull { maxOf(it.first, if (hasActual) it.second else 0.0) }?.takeIf { it > 0 } ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        val n = series.size.coerceAtLeast(2)
        fun x(i: Int) = size.width * i / (n - 1)
        fun y(v: Double) = (size.height * (1 - v / (max * 1.05))).toFloat()
        for (k in 0..4) {
            val yy = size.height * k / 4
            drawLine(Color(0xFFE0E0E0), Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1f)
        }
        fun line(sel: (Pair<Double, Double>) -> Double, color: Color) {
            val p = Path()
            series.forEachIndexed { i, s -> if (i == 0) p.moveTo(x(i), y(sel(s))) else p.lineTo(x(i), y(sel(s))) }
            drawPath(p, color, style = Stroke(width = 5f))
        }
        line({ it.first }, ForecastColor)
        if (hasActual) line({ it.second }, ActualColor)
    }
}

@Composable
fun SettingsScreen(settings: Settings, onSaved: () -> Unit) {
    var url by remember { mutableStateOf(settings.url) }
    var key by remember { mutableStateOf(settings.key) }
    Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Servis bağlantısı", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        OutlinedTextField(url, { url = it }, label = { Text("Servis adresi (https://script.google.com/...)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(key, { key = it }, label = { Text("Şifre") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Button(
            onClick = { settings.url = url; settings.key = key; onSaved() },
            enabled = url.trim().startsWith("https://"),
        ) { Text("Kaydet") }
        Text("Uygulama sürümü ${BuildConfig.VERSION_NAME}", color = Color.Gray, fontSize = 12.sp)
    }
}
