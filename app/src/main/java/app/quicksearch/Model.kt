package app.quicksearch

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** صف في الجدول: id ثابت + الخلايا */
data class Rec(val id: Int, val c: List<String>)

/** فهارس الأعمدة: الاسم، السعر، الرصيد، الإجمالي، الوحدة (-1 = بدون) */
data class ColMap(val n: Int = 0, val p: Int = -1, val q: Int = -1, val t: Int = -1, val u: Int = -1, val r: Int = -1)

data class AppData(
    val head: List<String> = emptyList(),
    val rows: List<Rec> = emptyList(),
    val map: ColMap = ColMap(),
    val thr: Double = 5.0,
    val fname: String = "",
    val savedAt: Long = 0L,
)

enum class Status { OK, LOW, ZERO }

data class Item(val row: Rec, val text: String, val status: Status, val key: String)

data class CartLine(val id: Int, val qty: String)

private val WS = Regex("\\s+")
val CODE = Regex("كود|رمز|رقم|باركود|code|barcode|^id$")
private val NUM = Regex("^[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?$")
private val DF = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

/** توحيد النص العربي للبحث: إزالة التشكيل، توحيد الألف والياء والتاء المربوطة، تحويل الأرقام */
fun norm(s: String): String {
    val sb = StringBuilder(s.length)
    for (raw in s.lowercase()) {
        val ch = when (raw) {
            in '\u064B'..'\u065F', '\u0670', '\u0640' -> continue
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى' -> 'ي'
            'ة' -> 'ه'
            in '٠'..'٩' -> '0' + (raw - '٠')
            in '۰'..'۹' -> '0' + (raw - '۰')
            else -> raw
        }
        sb.append(ch)
    }
    return WS.replace(sb, " ").trim()
}

fun num(v: String): Double? {
    val s = norm(v).replace(",", "")
    if (!NUM.matches(s)) return null
    return s.toDoubleOrNull()?.takeIf { it.isFinite() }
}

fun fmtN(d: Double): String = DF.format(d)

fun fmt(v: String): String {
    if (v.isBlank()) return "—"
    val n = num(v) ?: return v
    return fmtN(n)
}

fun plain(d: Double): String =
    if (d == Math.floor(d) && Math.abs(d) < 1e12) d.toLong().toString() else d.toString()

fun cell(r: List<String>, i: Int): String = if (i in r.indices) r[i] else ""

private val KEYS = listOf(
    listOf("اسم", "المادة", "الصنف", "البيان", "المنتج", "السلعة", "name", "item", "product", "description"),
    listOf("سعر", "price", "بيع", "المبلغ"),
    listOf("رصيد", "كمية", "عدد", "مخزون", "qty", "quantity", "stock", "count"),
    listOf("اجمالي", "المجموع", "total", "sum"),
    listOf("وحدة", "unit"),
)

private val RETAIL = listOf("مفرق", "المفرق", "retail")

/** اكتشاف تلقائي لأعمدة الاسم/السعر/الرصيد/الإجمالي/الوحدة/سعر المفرق من العناوين */
fun detect(head: List<String>): ColMap {
    val r = head.indexOfFirst { h ->
        val x = norm(h)
        RETAIL.any { x.contains(norm(it)) } && !CODE.containsMatchIn(x)
    }
    val m = intArrayOf(-1, -1, -1, -1, -1)
    for (k in 0..4) {
        for (w in KEYS[k]) {
            val nw = norm(w)
            val i = head.indices.firstOrNull { idx ->
                idx != r && norm(head[idx]).let { x -> x.contains(nw) && !CODE.containsMatchIn(x) }
            } ?: -1
            if (i >= 0 && (0..4).none { it != k && m[it] == i }) {
                m[k] = i
                break
            }
        }
    }
    if (m[0] < 0) m[0] = 0
    return ColMap(m[0], m[1], m[2], m[3], m[4], r)
}

/** أعمدة الأسعار: السعر ثم سعر المفرق ثم أي عمود آخر يحتوي "سعر/price" */
fun priceCols(head: List<String>, map: ColMap): List<Int> {
    if (map.p < 0 && map.r < 0) return emptyList()
    val a = mutableListOf<Int>()
    if (map.p >= 0) a.add(map.p)
    if (map.r >= 0 && map.r != map.p) a.add(map.r)
    head.forEachIndexed { k, h ->
        val x = norm(h)
        if (k !in a && (x.contains("سعر") || x.contains("price")) && !CODE.containsMatchIn(x)) a.add(k)
    }
    return a
}

fun statusOf(r: Rec, map: ColMap, thr: Double): Status {
    if (map.q < 0) return Status.OK
    val n = num(cell(r.c, map.q)) ?: return Status.OK
    return if (n <= 0) Status.ZERO else if (n <= thr) Status.LOW else Status.OK
}

fun buildIndex(d: AppData): List<Item> =
    d.rows.map { Item(it, norm(it.c.joinToString(" ")), statusOf(it, d.map, d.thr), norm(cell(it.c, d.map.n))) }
        .sortedBy { it.key }

/** تحويل ورقة خام إلى (عناوين، صفوف): أول صف فيه خليتان غير فارغتين = العناوين */
fun tableFrom(all: List<List<String>>): Pair<List<String>, List<List<String>>> {
    var h = all.indexOfFirst { r -> r.count { it.isNotBlank() } >= 2 }
    if (h < 0) h = 0
    val raw = all.getOrElse(h) { emptyList() }
    val body = all.drop(h + 1)
    val width = maxOf(raw.size, body.maxOfOrNull { it.size } ?: 0)
    val head = List(width) { k -> (raw.getOrNull(k) ?: "").trim().ifEmpty { "عمود ${k + 1}" } }
    val rows = body.filter { r -> r.any { it.isNotBlank() } }
        .map { r -> List(width) { k -> (r.getOrNull(k) ?: "").trim() } }
    return head to rows
}
