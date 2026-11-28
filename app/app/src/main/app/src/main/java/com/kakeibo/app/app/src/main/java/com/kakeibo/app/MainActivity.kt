
package com.kakeibo.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.*

val Bg = Color(0xFF10172A)
val Panel = Color(0xFF1B2440)
val Ink = Color(0xFFEDEBF5)
val Dim = Color(0xFF9AA3BD)
val Gold = Color(0xFFE3B65B)
val CATS = listOf(
    "Needs" to Color(0xFF8FD3A8), "Wants" to Color(0xFFF2A7B8),
    "Culture" to Color(0xFFE3B65B), "Extra" to Color(0xFF86B8F0)
)
fun catColor(c: String) = CATS.firstOrNull { it.first == c }?.second ?: Dim
fun rs(d: Double) = "₹" + String.format(Locale.US, "%,.0f", d)

class MainActivity : ComponentActivity() {
    private var txns by mutableStateOf(listOf<Txn>())
    private val perm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Parser.scan(this); reload() }
    private fun reload() { txns = Store.load(this) }
    override fun onResume() { super.onResume(); reload() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = 0xFF10172A.toInt()
        window.navigationBarColor = 0xFF10172A.toInt()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Bg, surface = Panel, onSurface = Ink)) {
                Box(Modifier.fillMaxSize().background(Bg)) {
                    App(txns, onChange = { reload() }, onScan = {
                        if (checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) { Parser.scan(this@MainActivity); reload() }
                        else perm.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
                    })
                }
            }
        }
    }
}

@Composable
fun App(txns: List<Txn>, onChange: () -> Unit, onScan: () -> Unit) {
    val ctx = LocalContext.current
    var cfg by remember { mutableStateOf(Store.cfg(ctx)) }
    var showAdd by remember { mutableStateOf(false) }
    var showCfg by remember { mutableStateOf(false) }
    val cal = Calendar.getInstance()
    val ym = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    val month = txns.filter { val c = Calendar.getInstance().apply { timeInMillis = it.ts }; c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH) == ym }
    val spent = month.sumOf { it.amount }
    val budget = cfg.income - cfg.fixed - cfg.save
    val left = budget - spent
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val perDay = maxOf(left, 0.0) / (days - day + 1)
    val byCat = CATS.map { (n, c) -> Triple(n, c, month.filter { it.cat == n }.sumOf { it.amount }) }
    val pending = month.filter { it.cat == "New" }
    val top = byCat.filter { it.first != "Needs" }.maxByOrNull { it.third }
    val status = when {
        left < 0 -> "Over budget by ${rs(-left)}. Pause Wants and Extra for the rest of the month."
        spent > budget * day / days * 1.1 -> "Spending is ahead of pace. Aim for ${rs(perDay)} a day."
        else -> "On pace. You can spend ${rs(perDay)} a day."
    }
    val tip = if (top != null && top.third > 0) "Your biggest optional spend is ${top.first} at ${rs(top.third)}. Trimming 10% saves ${rs(top.third * 0.1)} next month."
              else "Log each spend the same day so next month's plan is based on real numbers."

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(cal.time), color = Dim, fontSize = 14.sp)
                    Text("Kakeibo", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Light)
                }
                TextButton(onClick = { showCfg = true }) { Text("Monthly plan", color = Gold) }
            }
        }
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2B3A67), Color(0xFF4A2C5A)))).padding(22.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Left to spend this month", color = Dim, fontSize = 14.sp)
                    Text(rs(left), color = if (left < 0) Color(0xFFFF8A80) else Ink, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(
                        progress = { if (budget > 0) (spent / budget).toFloat().coerceIn(0f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = Gold, trackColor = Color(0x33FFFFFF)
                    )
                    Text("${rs(spent)} spent of ${rs(budget)}", color = Ink, fontSize = 13.sp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { showAdd = true }, Modifier.weight(1f)) { Text("Add expense") }
                OutlinedButton(onClick = onScan, Modifier.weight(1f)) { Text("Import UPI SMS", color = Gold) }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Donut(byCat.map { it.third.toFloat() to it.second }, Modifier.size(140.dp))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(rs(spent), color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("spent", color = Dim, fontSize = 12.sp)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        byCat.forEach { (n, c, v) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(c))
                                Spacer(Modifier.width(8.dp))
                                Text("$n  ${rs(v)}", color = Ink, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
        if (pending.isNotEmpty()) {
            item { Text("Sort these ${pending.size} new payments into a category", color = Gold, fontSize = 15.sp) }
            items(pending) { t ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(t.note, color = Ink, fontSize = 15.sp)
                            Text(rs(t.amount), color = Ink, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth()) {
                            CATS.forEach { (n, c) ->
                                TextButton(onClick = { Store.setCat(ctx, t.id, n); onChange() }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text(n, color = c, fontSize = 13.sp) }
                            }
                            TextButton(onClick = { Store.remove(ctx, t.id); onChange() }, contentPadding = PaddingValues(8.dp)) { Text("Ignore", color = Dim, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Month review", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("1. Money in: ${rs(cfg.income)}", color = Ink)
                    Text("2. Set aside to save: ${rs(cfg.save)}", color = Ink)
                    Text("3. Spent so far: ${rs(spent)}", color = Ink)
                    Text("4. How to improve: $tip", color = Ink)
                    Text(status, color = Dim, fontSize = 13.sp)
                }
            }
        }
        item { Text("Recent", color = Dim, fontSize = 14.sp) }
        items(month.filter { it.cat != "New" }.take(10)) { t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(catColor(t.cat)))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(t.note, color = Ink, fontSize = 15.sp)
                        Text(SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(t.ts)) + if (t.auto) ", from SMS" else "", color = Dim, fontSize = 12.sp)
                    }
                }
                Text(rs(t.amount), color = Ink, fontWeight = FontWeight.Medium)
            }
        }
    }
    if (showAdd) AddDialog { t -> showAdd = false; if (t != null) { Store.add(ctx, t); onChange() } }
    if (showCfg) CfgDialog(cfg) { g -> showCfg = false; if (g != null) { Store.setCfg(ctx, g); cfg = g } }
}

@Composable
fun Donut(parts: List<Pair<Float, Color>>, modifier: Modifier) {
    Canvas(modifier) {
        val w = 22.dp.toPx(); val d = size.minDimension - w
        val tl = Offset(w / 2, w / 2)
        drawArc(Color(0xFF2A3350), 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
        val total = parts.sumOf { it.first.toDouble() }.toFloat()
        if (total > 0f) {
            var s = -90f
            parts.forEach { (v, c) ->
                val sw = 360f * v / total
                if (sw > 0f) drawArc(c, s, maxOf(sw - 2f, 0.5f), false, tl, Size(d, d), style = Stroke(w))
                s += sw
            }
        }
    }
}

@Composable
fun AddDialog(onDone: (Txn?) -> Unit) {
    var a by remember { mutableStateOf("") }
    var n by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("Needs") }
    AlertDialog(
        onDismissRequest = { onDone(null) }, title = { Text("Add expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it }, label = { Text("Amount") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(n, { n = it }, label = { Text("What for") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CATS.forEach { (k, _) -> FilterChip(selected = c == k, onClick = { c = k }, label = { Text(k, fontSize = 11.sp) }) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = a.toDoubleOrNull()
                if (v != null && v > 0) { val now = System.currentTimeMillis(); onDone(Txn(now, v, c, n.ifBlank { c }, now, false)) }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } }
    )
}

@Composable
fun CfgDialog(cfg: Cfg, onDone: (Cfg?) -> Unit) {
    var i by remember { mutableStateOf(cfg.income.toLong().toString()) }
    var f by remember { mutableStateOf(cfg.fixed.toLong().toString()) }
    var s by remember { mutableStateOf(cfg.save.toLong().toString()) }
    val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = { onDone(null) }, title = { Text("Monthly plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(i, { i = it }, label = { Text("Income") }, keyboardOptions = kb, singleLine = true)
                OutlinedTextField(f, { f = it }, label = { Text("Fixed costs (EMI, rent, bills)") }, keyboardOptions = kb, singleLine = true)
                OutlinedTextField(s, { s = it }, label = { Text("Savings (SIP, insurance)") }, keyboardOptions = kb, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(Cfg(i.toDoubleOrNull() ?: cfg.income, f.toDoubleOrNull() ?: cfg.fixed, s.toDoubleOrNull() ?: cfg.save)) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } }
    )
}
