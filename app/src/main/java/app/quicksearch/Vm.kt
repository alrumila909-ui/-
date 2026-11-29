package app.quicksearch

import android.app.Application
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.util.concurrent.Executors

class MainVM(app: Application) : AndroidViewModel(app) {
    private val ctx: Application get() = getApplication<Application>()
    private val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val prefs = app.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    // ---------- المظهر ----------
    var themeMode by mutableIntStateOf(prefs.getInt("theme", 0)) // 0 تلقائي، 1 فاتح، 2 داكن
        private set
    var accent by mutableIntStateOf(prefs.getInt("accent", 0))
        private set
    var fontKey by mutableStateOf(prefs.getString("font", "default") ?: "default")
        private set
    var fontFamily by mutableStateOf<FontFamily?>(loadFont(prefs.getString("font", "default") ?: "default"))
        private set

    var data by mutableStateOf(AppData())
        private set
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var sheets by mutableStateOf<List<Sheet>>(emptyList())
        private set
    var sheetIdx by mutableIntStateOf(0)
        private set
    var ready by mutableStateOf(false)
        private set

    var query by mutableStateOf("")
    var filter by mutableStateOf<Status?>(null)
    var message by mutableStateOf<String?>(null)
    var cartCol by mutableIntStateOf(-1)
    val cart = mutableStateListOf<CartLine>()

    private var indexJob: Job? = null

    init {
        viewModelScope.launch {
            val d = withContext(Dispatchers.IO) { Store.load(ctx) }
            if (d != null) {
                data = d
                items = withContext(Dispatchers.Default) { buildIndex(d) }
            }
            ready = true
        }
    }

    // ---------- تحميل الملف ----------
    fun importFile(uri: Uri) {
        viewModelScope.launch {
            try {
                val (name, parsed) = withContext(Dispatchers.IO) {
                    val cr = ctx.contentResolver
                    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("open")
                    var n = "table"
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) n = it.getString(0) ?: n
                    }
                    n to TableReader.read(bytes)
                }
                sheets = parsed
                loadSheet(0, name)
            } catch (e: UnsupportedFormat) {
                message = e.message
            } catch (e: Exception) {
                message = "تعذّرت قراءة الملف. تأكد أنه Excel (xlsx) أو CSV صالح."
            }
        }
    }

    fun loadSheet(i: Int, fname: String = data.fname) {
        val sh = sheets.getOrNull(i) ?: return
        val (head, rows) = tableFrom(sh.rows)
        if (rows.isEmpty()) {
            message = "لا توجد بيانات في هذه الورقة"
            return
        }
        sheetIdx = i
        cart.clear()
        cartCol = -1
        query = ""
        filter = null
        setData(
            AppData(head, rows.mapIndexed { k, c -> Rec(k, c) }, detect(head), data.thr, fname, System.currentTimeMillis())
        )
    }

    // ---------- الحالة والحفظ ----------
    private fun setData(d: AppData) {
        data = d
        rebuild()
        persist()
    }

    private fun rebuild() {
        indexJob?.cancel()
        val d = data
        indexJob = viewModelScope.launch { items = withContext(Dispatchers.Default) { buildIndex(d) } }
    }

    private fun persist() {
        val d = data.copy(savedAt = System.currentTimeMillis())
        data = d
        viewModelScope.launch(io) { runCatching { Store.save(ctx, d) } }
    }

    fun setCol(kind: Int, idx: Int) {
        val m = data.map
        val nm = when (kind) {
            0 -> m.copy(n = idx)
            1 -> m.copy(p = idx)
            2 -> m.copy(q = idx)
            3 -> m.copy(t = idx)
            4 -> m.copy(u = idx)
            else -> m.copy(r = idx)
        }
        if (nm.q < 0) filter = null
        setData(data.copy(map = nm))
    }

    fun setThr(v: Double) = setData(data.copy(thr = v))

    fun editRow(id: Int, cells: List<String>) =
        setData(data.copy(rows = data.rows.map { if (it.id == id) Rec(id, cells) else it }))

    fun deleteRow(id: Int) {
        cart.removeAll { it.id == id }
        setData(data.copy(rows = data.rows.filter { it.id != id }))
    }

    fun forget() {
        data = AppData()
        items = emptyList()
        sheets = emptyList()
        cart.clear()
        query = ""
        filter = null
        viewModelScope.launch(io) { Store.clear(ctx) }
    }

    // ---------- التصدير ----------
    fun export(uri: Uri, rows: List<List<String>>) {
        val head = data.head
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { Xlsx.write(it, head, rows) } ?: error("x")
                }.isSuccess
            }
            message = if (ok) "تم حفظ الملف" else "تعذّر حفظ الملف"
        }
    }

    // ---------- الفاتورة ----------
    fun rowById(id: Int): Rec? = data.rows.firstOrNull { it.id == id }

    fun activeCol(): Int {
        val pc = priceCols(data.head, data.map)
        val r = data.map.r
        return if (cartCol in pc) cartCol else if (r >= 0 && r in pc) r else (pc.firstOrNull() ?: -1)
    }

    fun unitPrice(r: Rec): Double {
        val k = activeCol()
        return if (k < 0) 0.0 else (num(cell(r.c, k)) ?: 0.0)
    }

    fun cartTotal(): Double = cart.sumOf { l ->
        rowById(l.id)?.let { unitPrice(it) * (l.qty.toDoubleOrNull() ?: 0.0) } ?: 0.0
    }

    fun addToCart(id: Int) {
        val i = cart.indexOfFirst { it.id == id }
        if (i >= 0) cart[i] = cart[i].copy(qty = plain((cart[i].qty.toDoubleOrNull() ?: 0.0) + 1))
        else cart.add(CartLine(id, "1"))
    }

    fun setQty(i: Int, q: String) {
        if (i in cart.indices) cart[i] = cart[i].copy(qty = q)
    }

    fun removeLine(i: Int) {
        if (i in cart.indices) cart.removeAt(i)
    }

    // ---------- الرصيد ----------
    fun addStock(id: Int, delta: Double) {
        val q = data.map.q
        if (q < 0) {
            message = "اختر عمود الرصيد من الإعدادات أولاً"
            return
        }
        val row = rowById(id) ?: return
        if (q !in row.c.indices) return
        val cur = num(row.c[q]) ?: 0.0
        val nv = Math.round((cur + delta) * 1000.0) / 1000.0
        editRow(id, row.c.toMutableList().also { it[q] = plain(nv) })
    }

    // ---------- المظهر: دوال ----------
    private fun loadFont(key: String): FontFamily? = when (key) {
        "sans" -> FontFamily.SansSerif
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        "custom" -> runCatching { FontFamily(Typeface.createFromFile(File(ctx.filesDir, "font.ttf"))) }.getOrNull()
        else -> null
    }

    fun setTheme(m: Int) {
        themeMode = m
        prefs.edit().putInt("theme", m).apply()
    }

    fun setAccent(i: Int) {
        accent = i
        prefs.edit().putInt("accent", i).apply()
    }

    fun setFont(key: String) {
        fontKey = key
        fontFamily = loadFont(key)
        prefs.edit().putString("font", key).apply()
    }

    fun importFont(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    val magic = String(bytes.copyOfRange(0, 4), Charsets.ISO_8859_1)
                    require(magic == "\u0000\u0001\u0000\u0000" || magic == "OTTO" || magic == "true" || magic == "ttcf")
                    File(ctx.filesDir, "font.ttf").writeBytes(bytes)
                }.isSuccess
            }
            if (ok) setFont("custom") else message = "الملف ليس خطاً صالحاً (ttf أو otf)"
        }
    }

    override fun onCleared() {
        io.close()
    }
}
