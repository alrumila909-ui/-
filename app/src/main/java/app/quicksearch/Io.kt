package app.quicksearch

import android.content.Context
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import java.math.BigDecimal
import java.math.MathContext
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class Sheet(val name: String, val rows: List<List<String>>)

class UnsupportedFormat(msg: String) : Exception(msg)

object TableReader {
    fun read(b: ByteArray): List<Sheet> {
        if (b.size >= 4 && b[0] == 0x50.toByte() && b[1] == 0x4B.toByte()) return Xlsx.read(b)
        if (b.size >= 4 && b[0] == 0xD0.toByte() && b[1] == 0xCF.toByte())
            throw UnsupportedFormat("صيغة xls القديمة غير مدعومة. افتح الملف في Excel واحفظه بصيغة xlsx أو CSV.")
        return listOf(Sheet("CSV", Csv.parse(decode(b))))
    }

    private fun decode(b: ByteArray): String {
        val s = String(b, Charsets.UTF_8)
        if (s.startsWith("\uFEFF")) return s.substring(1)
        if (s.contains('\uFFFD')) return String(b, charset("windows-1256"))
        return s
    }
}

object Csv {
    fun parse(text: String): List<List<String>> {
        val first = text.lineSequence().firstOrNull() ?: ""
        val d = listOf(',', ';', '\t').maxByOrNull { c -> first.count { it == c } } ?: ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (q) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { sb.append('"'); i++ } else q = false
                } else sb.append(ch)
            } else {
                when (ch) {
                    '"' -> q = true
                    d -> { row.add(sb.toString()); sb.setLength(0) }
                    '\n' -> { row.add(sb.toString()); sb.setLength(0); rows.add(row); row = ArrayList() }
                    '\r' -> {}
                    else -> sb.append(ch)
                }
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) { row.add(sb.toString()); rows.add(row) }
        return rows
    }
}

object Xlsx {
    private fun local(n: String?): String = n?.substringAfter(':') ?: ""

    private fun parser(b: ByteArray): XmlPullParser =
        Xml.newPullParser().apply { setInput(ByteArrayInputStream(b), null) }

    private fun attr(p: XmlPullParser, name: String): String? {
        for (i in 0 until p.attributeCount) if (local(p.getAttributeName(i)) == name) return p.getAttributeValue(i)
        return null
    }

    private fun forEachStart(b: ByteArray, block: (XmlPullParser) -> Unit) {
        val p = parser(b)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) block(p)
            ev = p.next()
        }
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break
        }
        return n - 1
    }

    private fun cleanNum(s: String): String {
        val t = s.trim()
        if (t.isEmpty()) return ""
        return try {
            BigDecimal(t).round(MathContext(15)).stripTrailingZeros().toPlainString()
        } catch (e: Exception) {
            t
        }
    }

    fun read(b: ByteArray): List<Sheet> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(b)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                val n = e.name
                if (n == "xl/workbook.xml" || n == "xl/_rels/workbook.xml.rels" || n == "xl/sharedStrings.xml" ||
                    (n.startsWith("xl/worksheets/") && n.endsWith(".xml"))
                ) files[n] = z.readBytes()
                e = z.nextEntry
            }
        }
        val wbx = files["xl/workbook.xml"] ?: throw UnsupportedFormat("الملف ليس بصيغة xlsx صالحة.")
        val rels = HashMap<String, String>()
        files["xl/_rels/workbook.xml.rels"]?.let { bytes ->
            forEachStart(bytes) { p ->
                if (local(p.name) == "Relationship") {
                    val id = attr(p, "Id")
                    val t = attr(p, "Target")
                    if (id != null && t != null) rels[id] = t
                }
            }
        }
        val defs = ArrayList<Pair<String, String>>()
        forEachStart(wbx) { p ->
            if (local(p.name) == "sheet") {
                val name = attr(p, "name") ?: "Sheet"
                val t = attr(p, "id")?.let { rels[it] }
                if (t != null) defs.add(name to (if (t.startsWith("/")) t.substring(1) else "xl/$t"))
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { parseShared(it) } ?: emptyList()
        val sheets = defs.mapNotNull { (n, path) -> files[path]?.let { Sheet(n, parseSheet(it, shared)) } }
        if (sheets.isEmpty()) throw UnsupportedFormat("لا توجد أوراق عمل في الملف.")
        return sheets
    }

    private fun parseShared(b: ByteArray): List<String> {
        val out = ArrayList<String>()
        val p = parser(b)
        var sb: StringBuilder? = null
        var inT = false
        var inPh = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (local(p.name)) {
                    "si" -> sb = StringBuilder()
                    "rPh" -> inPh = true
                    "t" -> if (!inPh) inT = true
                }
                XmlPullParser.TEXT -> if (inT) sb?.append(p.text)
                XmlPullParser.END_TAG -> when (local(p.name)) {
                    "t" -> inT = false
                    "rPh" -> inPh = false
                    "si" -> { out.add(sb?.toString() ?: ""); sb = null }
                }
            }
            ev = p.next()
        }
        return out
    }

    private fun parseSheet(b: ByteArray, shared: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val p = parser(b)
        var cur: ArrayList<String>? = null
        var col = 0
        var type = ""
        var capture = false
        val v = StringBuilder()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (local(p.name)) {
                    "row" -> cur = ArrayList()
                    "c" -> {
                        type = attr(p, "t") ?: ""
                        val ref = attr(p, "r")
                        col = if (ref != null) colIndex(ref) else (cur?.size ?: 0)
                        if (col < 0) col = 0
                        v.setLength(0)
                    }
                    "v", "t" -> capture = true
                }
                XmlPullParser.TEXT -> if (capture) v.append(p.text)
                XmlPullParser.END_TAG -> when (local(p.name)) {
                    "v", "t" -> capture = false
                    "c" -> {
                        val row = cur
                        if (row != null) {
                            val s = v.toString()
                            val value = when (type) {
                                "s" -> shared.getOrElse(s.trim().toIntOrNull() ?: -1) { "" }
                                "b" -> if (s.trim() == "1") "TRUE" else "FALSE"
                                "inlineStr", "str", "e", "d" -> s
                                else -> cleanNum(s)
                            }
                            while (row.size <= col) row.add("")
                            row[col] = value
                        }
                    }
                    "row" -> { cur?.let { rows.add(it) }; cur = null }
                }
            }
            ev = p.next()
        }
        return rows
    }

    // ---------- كتابة xlsx ----------
    private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val RNS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG = "http://schemas.openxmlformats.org/package/2006/relationships"
    private val NUM_OUT = Regex("^-?(0|[1-9]\\d{0,14})(\\.\\d{1,10})?$")

    private fun colName(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.append('A' + r)
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) when {
            ch == '&' -> sb.append("&amp;")
            ch == '<' -> sb.append("&lt;")
            ch == '>' -> sb.append("&gt;")
            ch == '"' -> sb.append("&quot;")
            ch < ' ' && ch != '\n' && ch != '\t' && ch != '\r' -> {}
            else -> sb.append(ch)
        }
        return sb.toString()
    }

    fun write(out: OutputStream, head: List<String>, rows: List<List<String>>) {
        val isCode = head.map { CODE.containsMatchIn(norm(it)) }
        ZipOutputStream(out).use { z ->
            fun put(name: String, s: String) {
                z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray(Charsets.UTF_8)); z.closeEntry()
            }
            put(
                "[Content_Types].xml",
                "$XML<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                    "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                    "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                    "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                    "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>"
            )
            put(
                "_rels/.rels",
                "$XML<Relationships xmlns=\"$PKG\"><Relationship Id=\"rId1\" Type=\"$RNS/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
            )
            put(
                "xl/workbook.xml",
                "$XML<workbook xmlns=\"$NS\" xmlns:r=\"$RNS\"><sheets><sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>"
            )
            put(
                "xl/_rels/workbook.xml.rels",
                "$XML<Relationships xmlns=\"$PKG\"><Relationship Id=\"rId1\" Type=\"$RNS/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>"
            )
            z.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val w = z.bufferedWriter(Charsets.UTF_8)
            w.write("$XML<worksheet xmlns=\"$NS\"><sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews><sheetData>")
            var r = 1
            fun line(cells: List<String>, header: Boolean) {
                w.write("<row r=\"$r\">")
                cells.forEachIndexed { i, v ->
                    if (v.isEmpty()) return@forEachIndexed
                    val ref = colName(i) + r
                    if (!header && !isCode.getOrElse(i) { false } && NUM_OUT.matches(v)) {
                        w.write("<c r=\"$ref\"><v>$v</v></c>")
                    } else {
                        w.write("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v)}</t></is></c>")
                    }
                }
                w.write("</row>")
                r++
            }
            line(head, true)
            rows.forEach { line(it, false) }
            w.write("</sheetData></worksheet>")
            w.flush()
            z.closeEntry()
        }
    }
}

object Store {
    private fun file(ctx: Context) = File(ctx.filesDir, "table.json")

    fun save(ctx: Context, d: AppData) {
        val o = JSONObject()
        o.put("head", JSONArray(d.head))
        val rows = JSONArray()
        for (r in d.rows) rows.put(JSONArray(r.c))
        o.put("rows", rows)
        o.put("map", JSONArray(listOf(d.map.n, d.map.p, d.map.q, d.map.t, d.map.u, d.map.r)))
        o.put("thr", d.thr)
        o.put("fname", d.fname)
        o.put("at", d.savedAt)
        val tmp = File(ctx.filesDir, "table.json.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file(ctx))
    }

    fun load(ctx: Context): AppData? = try {
        val f = file(ctx)
        if (!f.exists()) null else {
            val o = JSONObject(f.readText())
            val hA = o.getJSONArray("head")
            val head = List(hA.length()) { hA.getString(it) }
            val rA = o.getJSONArray("rows")
            val rows = List(rA.length()) { i ->
                val a = rA.getJSONArray(i)
                Rec(i, List(a.length()) { a.getString(it) })
            }
            val m = o.getJSONArray("map")
            AppData(
                head, rows, ColMap(m.getInt(0), m.getInt(1), m.getInt(2), m.getInt(3), m.getInt(4), if (m.length() > 5) m.getInt(5) else -1),
                o.optDouble("thr", 5.0), o.optString("fname"), o.optLong("at")
            ).takeIf { it.rows.isNotEmpty() }
        }
    } catch (e: Exception) {
        null
    }

    fun clear(ctx: Context) {
        file(ctx).delete()
    }
}
