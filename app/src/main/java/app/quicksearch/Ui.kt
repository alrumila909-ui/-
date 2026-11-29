@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package app.quicksearch

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Typography
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

class Accent(val name: String, val light: Long, val dark: Long, val softL: Long, val softD: Long)

val ACCENTS = listOf(
    Accent("زمردي", 0xFF0F766E, 0xFF2DD4BF, 0xFFE0F2F1, 0xFF16312F),
    Accent("أزرق", 0xFF1D4ED8, 0xFF60A5FA, 0xFFDBEAFE, 0xFF172554),
    Accent("بنفسجي", 0xFF7C3AED, 0xFFA78BFA, 0xFFEDE9FE, 0xFF2E1065),
    Accent("برتقالي", 0xFFC2410C, 0xFFFB923C, 0xFFFFEDD5, 0xFF431407),
    Accent("وردي", 0xFFBE123C, 0xFFFB7185, 0xFFFFE4E6, 0xFF4C0519),
    Accent("أخضر", 0xFF15803D, 0xFF4ADE80, 0xFFDCFCE7, 0xFF052E16),
)

private val FONT_KEYS = listOf("default", "sans", "serif", "mono", "cursive", "custom")
private val FONT_LABELS = listOf(
    "الافتراضي", "Sans Serif", "Serif", "Monospace", "خط كتابة (Cursive)", "📁 خط من الجهاز (ttf / otf)"
)

private fun Typography.withFont(f: FontFamily?): Typography = if (f == null) this else Typography(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f), headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f), bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f),
)

@Composable
fun AppTheme(vm: MainVM, content: @Composable () -> Unit) {
    val dark = when (vm.themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val a = ACCENTS[vm.accent.coerceIn(0, ACCENTS.size - 1)]
    val scheme = if (dark) darkColorScheme(
        primary = Color(a.dark), onPrimary = Color(0xFF12161C),
        background = Color(0xFF12161C), onBackground = Color(0xFFE8EDF3),
        surface = Color(0xFF1B222B), onSurface = Color(0xFFE8EDF3),
        surfaceVariant = Color(a.softD), onSurfaceVariant = Color(0xFF97A3B3),
        outline = Color(0xFF2B3542), error = Color(0xFFF87171),
        primaryContainer = Color(a.softD), onPrimaryContainer = Color(a.dark),
        secondaryContainer = Color(a.softD), onSecondaryContainer = Color(a.dark),
    ) else lightColorScheme(
        primary = Color(a.light), onPrimary = Color.White,
        background = Color(0xFFF6F7F9), onBackground = Color(0xFF1C2430),
        surface = Color.White, onSurface = Color(0xFF1C2430),
        surfaceVariant = Color(a.softL), onSurfaceVariant = Color(0xFF6B7686),
        outline = Color(0xFFE2E6EC), error = Color(0xFFB91C1C),
        primaryContainer = Color(a.softL), onPrimaryContainer = Color(a.light),
        secondaryContainer = Color(a.softL), onSecondaryContainer = Color(a.light),
    )
    val act = LocalContext.current as? ComponentActivity
    SideEffect {
        val transparent = android.graphics.Color.TRANSPARENT
        val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
        act?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
    val typo = remember(vm.fontFamily) { Typography().withFont(vm.fontFamily) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}

private val warnColor: Color
    @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFFBBF24) else Color(0xFFB45309)

@Composable
fun App(vm: MainVM) {
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFile(uri)
    }
    var pending by remember { mutableStateOf<List<List<String>>?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        val rows = pending
        pending = null
        if (uri != null && rows != null) vm.export(uri, rows)
    }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
            vm.message = null
        }
    }
    val pick = { picker.launch(arrayOf("*/*")) }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        when {
            !vm.ready -> {}
            vm.data.rows.isEmpty() -> Loader(onClick = { pick() })
            else -> Main(vm, onPick = { pick() }, onExport = { name, rows ->
                pending = rows
                saver.launch(name)
            })
        }
    }
}

@Composable
fun Loader(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
        Text("🔎 بحث سريع في الجدول", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Box(
            Modifier
                .padding(top = 24.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(cs.surface)
                .border(2.dp, cs.outline, RoundedCornerShape(24.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 52.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("اضغط لاختيار ملف Excel أو CSV", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("xlsx أو csv", color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun Main(vm: MainVM, onPick: () -> Unit, onExport: (String, List<List<String>>) -> Unit) {
    val d = vm.data
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    var panel by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Rec?>(null) }
    var stock by remember { mutableStateOf<Rec?>(null) }
    var cartOpen by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(setOf<Int>()) }
    val pcols = remember(d.head, d.map) { priceCols(d.head, d.map) }

    val words = remember(vm.query) { norm(vm.query).split(" ").filter { it.isNotEmpty() } }
    val shown = remember(vm.items, words, vm.filter) {
        val f = vm.filter
        vm.items.filter { o -> (f == null || o.status == f) && words.all { o.text.contains(it) } }
    }

    val scan: () -> Unit = {
        GmsBarcodeScanning.getClient(ctx).startScan()
            .addOnSuccessListener { b -> b.rawValue?.let { vm.query = it } }
            .addOnFailureListener { vm.message = "تعذّر مسح الباركود (يتطلب خدمات Google Play)" }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text(
                "🔎 بحث سريع في الجدول", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
            )
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = vm.query,
                    onValueChange = { vm.query = it },
                    placeholder = { Text("اسم المادة أو الكود…") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f),
                    trailingIcon = {
                        if (vm.query.isNotEmpty()) Text("✕", Modifier.clickable { vm.query = "" }.padding(12.dp))
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                )
                Button(onClick = scan, shape = RoundedCornerShape(18.dp)) { Text("📷", fontSize = 20.sp) }
            }
            if (d.map.q >= 0) {
                val low = remember(vm.items) { vm.items.count { it.status == Status.LOW } }
                val zero = remember(vm.items) { vm.items.count { it.status == Status.ZERO } }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(vm.filter == null, { vm.filter = null }, { Text("الكل") })
                    FilterChip(vm.filter == Status.LOW, { vm.filter = Status.LOW }, { Text("⚠️ نواقص ($low)") })
                    FilterChip(vm.filter == Status.ZERO, { vm.filter = Status.ZERO }, { Text("❌ نافد ($zero)") })
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (words.isNotEmpty() || vm.filter != null) "${shown.size} نتيجة" else "${d.rows.size} مادة في الجدول",
                    fontSize = 13.sp, color = cs.onSurfaceVariant
                )
                TextButton(onClick = { panel = !panel }) { Text("⚙️ الإعدادات") }
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp, top = 4.dp, end = 16.dp,
                    bottom = if (vm.cart.isNotEmpty()) 88.dp else 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (panel) item { SettingsPanel(vm, onPick, onExport) }
                if (shown.isEmpty()) item {
                    Text(
                        "لا توجد نتائج مطابقة", color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)
                    )
                }
                items(shown, key = { it.row.id }) { o ->
                    ItemCard(
                        o, d, pcols, o.row.id in open,
                        onToggle = { open = if (o.row.id in open) open - o.row.id else open + o.row.id },
                        onAdd = { vm.addToCart(o.row.id) },
                        onStock = { if (d.map.q < 0) vm.message = "اختر عمود الرصيد من الإعدادات أولاً" else stock = o.row },
                        onEdit = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); edit = o.row }
                    )
                }
            }
        }
        if (vm.cart.isNotEmpty()) {
            Button(
                onClick = { cartOpen = true },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp)
            ) { Text("🧾 الفاتورة (${vm.cart.size}) — ${fmtN(vm.cartTotal())}", fontSize = 16.sp) }
        }
    }

    edit?.let { EditDialog(vm, it) { edit = null } }
    stock?.let { StockDialog(vm, it) { stock = null } }
    if (cartOpen) CartDialog(vm) { cartOpen = false }
}

@Composable
fun ItemCard(
    o: Item, d: AppData, pcols: List<Int>, open: Boolean,
    onToggle: () -> Unit, onAdd: () -> Unit, onStock: () -> Unit, onEdit: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val r = o.row.c
    val shape = RoundedCornerShape(20.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = shape,
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth().clip(shape).combinedClickable(onClick = onToggle, onLongClick = onEdit)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onAdd) { Text("＋", fontSize = 22.sp, color = cs.primary) }
                Text(
                    cell(r, d.map.n).ifBlank { "—" }, fontWeight = FontWeight.SemiBold, fontSize = 17.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onStock, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("📦 رصيد", fontSize = 13.sp) }
            }
            FlowRow(
                Modifier.padding(start = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (d.map.u >= 0 && cell(r, d.map.u).isNotBlank())
                    Stat(cell(r, d.map.u), d.head.getOrElse(d.map.u) { "" }, cs.onSurface)
                if (d.map.q >= 0)
                    Stat(
                        fmt(cell(r, d.map.q)), d.head.getOrElse(d.map.q) { "" },
                        when (o.status) { Status.ZERO -> cs.error; Status.LOW -> warnColor; else -> cs.onSurface }
                    )
                pcols.forEach { k -> Stat(fmt(cell(r, k)), d.head.getOrElse(k) { "" }, cs.primary) }
                if (d.map.t >= 0 && d.map.t != d.map.q)
                    Stat(fmt(cell(r, d.map.t)), d.head.getOrElse(d.map.t) { "" }, cs.onSurface)
            }
            if (open) {
                val skip = setOf(d.map.n, d.map.q, d.map.t, d.map.u) + pcols
                val extra = d.head.indices.filter { it !in skip && cell(r, it).isNotBlank() }
                if (extra.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = cs.outline)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        extra.forEach { k ->
                            val h = d.head[k]
                            val v = cell(r, k)
                            Stat(if (CODE.containsMatchIn(norm(h))) v else fmt(v), h, cs.onSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Stat(value: String, label: String, color: Color) {
    Column {
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ColPicker(label: String, options: List<String>, selected: Int, allowNone: Boolean, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    if (selected < 0) "— بدون —" else options.getOrElse(selected) { "" },
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (allowNone) DropdownMenuItem(text = { Text("— بدون —") }, onClick = { onSelect(-1); expanded = false })
                options.forEachIndexed { k, h ->
                    DropdownMenuItem(text = { Text(h) }, onClick = { onSelect(k); expanded = false })
                }
            }
        }
    }
}

@Composable
fun SettingsPanel(vm: MainVM, onPick: () -> Unit, onExport: (String, List<List<String>>) -> Unit) {
    val d = vm.data
    val cs = MaterialTheme.colorScheme
    var thr by remember { mutableStateOf(plain(d.thr)) }
    var confirmForget by remember { mutableStateOf(false) }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importFont(uri) }
    Card(
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (vm.sheets.isNotEmpty())
                ColPicker("ورقة العمل", vm.sheets.map { it.name }, vm.sheetIdx, false) { vm.loadSheet(it) }
            ColPicker("عمود الاسم", d.head, d.map.n, false) { vm.setCol(0, it) }
            ColPicker("عمود السعر", d.head, d.map.p, true) { vm.setCol(1, it) }
            ColPicker("عمود سعر المفرق", d.head, d.map.r, true) { vm.setCol(5, it) }
            ColPicker("عمود الرصيد / العدد", d.head, d.map.q, true) { vm.setCol(2, it) }
            ColPicker("عمود الإجمالي", d.head, d.map.t, true) { vm.setCol(3, it) }
            ColPicker("عمود الوحدة", d.head, d.map.u, true) { vm.setCol(4, it) }
            OutlinedTextField(
                value = thr,
                onValueChange = { s ->
                    val f = s.filter { it.isDigit() || it == '.' }
                    thr = f
                    vm.setThr(f.toDoubleOrNull() ?: 0.0)
                },
                label = { Text("حدّ النواقص (الرصيد ≤)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            HorizontalDivider(color = cs.outline)
            Text("🎨 المظهر", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("تلقائي", "فاتح", "داكن").forEachIndexed { i, t ->
                    FilterChip(vm.themeMode == i, { vm.setTheme(i) }, { Text(t) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                ACCENTS.forEachIndexed { i, a ->
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(a.light))
                            .border(if (vm.accent == i) 3.dp else 0.dp, cs.onSurface, CircleShape)
                            .clickable { vm.setAccent(i) }
                    )
                }
            }
            ColPicker("الخط", FONT_LABELS, FONT_KEYS.indexOf(vm.fontKey), false) { i ->
                if (FONT_KEYS[i] == "custom") fontPicker.launch(arrayOf("*/*")) else vm.setFont(FONT_KEYS[i])
            }
            Text("معاينة: بحث سريع 1234 ABC", fontSize = 15.sp, color = cs.onSurfaceVariant)
            HorizontalDivider(color = cs.outline)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onExport("table.xlsx", d.rows.map { it.c }) }) { Text("⬇️ تصدير الجدول (Excel)") }
                TextButton(onClick = {
                    val l = vm.items.filter { it.status != Status.OK }.map { it.row.c }
                    if (l.isEmpty()) vm.message = "لا توجد نواقص" else onExport("shortages.xlsx", l)
                }) { Text("⬇️ تصدير النواقص") }
                TextButton(onClick = onPick) { Text("📂 اختيار ملف آخر") }
                TextButton(onClick = { confirmForget = true }) { Text("🗑 حذف الجدول المحفوظ", color = cs.error) }
            }
            if (d.fname.isNotEmpty())
                Text(
                    "الملف المحفوظ: ${d.fname} — ${SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(d.savedAt))}",
                    fontSize = 12.sp, color = cs.onSurfaceVariant
                )
        }
    }
    if (confirmForget) AlertDialog(
        onDismissRequest = { confirmForget = false },
        title = { Text("حذف الجدول المحفوظ؟") },
        text = { Text("سيتم حذف الجدول وكل تعديلاتك عليه من التطبيق.") },
        confirmButton = { TextButton(onClick = { confirmForget = false; vm.forget() }) { Text("حذف", color = cs.error) } },
        dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("إلغاء") } }
    )
}

@Composable
fun EditDialog(vm: MainVM, row: Rec, onClose: () -> Unit) {
    val d = vm.data
    val cs = MaterialTheme.colorScheme
    val fields = remember(row.id) { mutableStateListOf<String>().apply { addAll(row.c) } }
    var confirmDel by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("✏️ تعديل المادة") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                d.head.forEachIndexed { k, h ->
                    OutlinedTextField(
                        value = fields.getOrElse(k) { "" },
                        onValueChange = { if (k in fields.indices) fields[k] = it },
                        label = { Text(h) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.editRow(row.id, fields.toList()); onClose() }) { Text("حفظ") } },
        dismissButton = {
            Row {
                TextButton(onClick = { confirmDel = true }) { Text("🗑 حذف", color = cs.error) }
                TextButton(onClick = onClose) { Text("إلغاء") }
            }
        }
    )
    if (confirmDel) AlertDialog(
        onDismissRequest = { confirmDel = false },
        title = { Text("حذف هذه المادة من الجدول؟") },
        confirmButton = { TextButton(onClick = { vm.deleteRow(row.id); confirmDel = false; onClose() }) { Text("حذف", color = cs.error) } },
        dismissButton = { TextButton(onClick = { confirmDel = false }) { Text("إلغاء") } }
    )
}

@Composable
fun CartDialog(vm: MainVM, onClose: () -> Unit) {
    val d = vm.data
    val cs = MaterialTheme.colorScheme
    val pcols = remember(d.head, d.map) { priceCols(d.head, d.map) }
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(vm.cart.size) { if (vm.cart.isEmpty()) onClose() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("🧾 فاتورة سريعة") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pcols.isNotEmpty())
                    ColPicker("نوع السعر", pcols.map { d.head[it] }, pcols.indexOf(vm.activeCol()), false) { vm.cartCol = pcols[it] }
                vm.cart.forEachIndexed { i, l ->
                    val row = vm.rowById(l.id) ?: return@forEachIndexed
                    val up = vm.unitPrice(row)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(cell(row.c, d.map.n).ifBlank { "—" }, fontSize = 14.sp)
                            Text(fmtN(up), fontSize = 11.sp, color = cs.onSurfaceVariant)
                        }
                        OutlinedTextField(
                            value = l.qty,
                            onValueChange = { vm.setQty(i, it.filter { c -> c.isDigit() || c == '.' }) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(76.dp)
                        )
                        Text(
                            fmtN(up * (l.qty.toDoubleOrNull() ?: 0.0)), fontWeight = FontWeight.Bold,
                            modifier = Modifier.widthIn(min = 52.dp)
                        )
                        Text("✕", Modifier.clickable { vm.removeLine(i) }.padding(8.dp))
                    }
                }
                HorizontalDivider(color = cs.outline)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("المجموع", fontWeight = FontWeight.Bold)
                    Text(fmtN(vm.cartTotal()), fontWeight = FontWeight.Bold, color = cs.primary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = vm.cart.mapNotNull { l ->
                    vm.rowById(l.id)?.let {
                        "${cell(it.c, d.map.n)} × ${l.qty} = ${fmtN(vm.unitPrice(it) * (l.qty.toDoubleOrNull() ?: 0.0))}"
                    }
                }.joinToString("\n") + "\nالمجموع: ${fmtN(vm.cartTotal())}"
                clip.setText(AnnotatedString(t))
                copied = true
            }) { Text(if (copied) "✓ تم النسخ" else "نسخ الفاتورة") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.cart.clear(); onClose() }) { Text("تفريغ", color = cs.error) }
                TextButton(onClick = onClose) { Text("إغلاق") }
            }
        }
    )
}

@Composable
fun StockDialog(vm: MainVM, row: Rec, onClose: () -> Unit) {
    val d = vm.data
    val cs = MaterialTheme.colorScheme
    var amount by remember { mutableStateOf("") }
    val cur = num(cell(row.c, d.map.q)) ?: 0.0
    val a = num(amount) ?: 0.0
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("📦 رصيد المادة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(cell(row.c, d.map.n).ifBlank { "—" }, fontWeight = FontWeight.SemiBold)
                Text("الرصيد الحالي: ${fmtN(cur)}", color = cs.onSurfaceVariant)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("الكمية") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (a > 0) Text(
                    "بعد الإضافة: ${fmtN(cur + a)}   |   بعد الخصم: ${fmtN(cur - a)}",
                    fontSize = 12.sp, color = cs.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(enabled = a > 0, onClick = { vm.addStock(row.id, a); onClose() }) { Text("➕ إضافة") }
        },
        dismissButton = {
            Row {
                TextButton(enabled = a > 0, onClick = { vm.addStock(row.id, -a); onClose() }) { Text("➖ خصم", color = cs.error) }
                TextButton(onClick = onClose) { Text("إلغاء") }
            }
        }
    )
}
