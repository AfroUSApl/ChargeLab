package com.afrousapl.chargelab

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Compact chart point. Float.NaN = missing. */
class Pt(
    val t: Long,
    val pct: Int,
    val v: Float,
    val a: Float,
    val w: Float,
    val bt: Float,
    val ct: Float,
)

/** One charging session: from plug-in to unplug. */
class Session(val start: Long, val startPct: Int) {
    val pts = ArrayList<Pt>()
    var end = start
    var endPct = startPct
    var mAh = 0.0
    var wh = 0.0
    var peakW = 0.0
    var maxTemp = Double.NaN
    var charger = ""
    /** User-given charger / cable name, e.g. "Samsung 25W + short cable". */
    var name = ""
    private var lastT = 0L

    // per-session alert flags (not saved)
    var tempAlerted = false
    var targetAlerted = false
    var fullAlerted = false
    var slowAlerted = false

    val durationMs: Long get() = end - start
    /** Time actually charging (excludes pauses by a charge limit / overnight hold). */
    var activeMs = 0L
    val chargingMs: Long get() = if (activeMs > 0) activeMs else durationMs
    val gained: Int get() = endPct - startPct
    val avgW: Double
        get() {
            val h = chargingMs / 3_600_000.0
            return if (h > 0.0005) wh / h else 0.0
        }

    /** Estimated full capacity from this session (needs >= 30 % gained). */
    val estCapacity: Double
        get() = if (gained >= 30) mAh / (gained / 100.0) else Double.NaN

    fun add(s: Sample) {
        if (lastT > 0) {
            val dtH = (s.t - lastT) / 3_600_000.0
            // ignore gaps longer than 60 s (e.g. the service was frozen)
            if (dtH > 0 && dtH < 60.0 / 3600.0 && !s.amp.isNaN() && s.amp > 0.05) activeMs += s.t - lastT
            if (dtH > 0 && dtH < 60.0 / 3600.0 && !s.amp.isNaN() && s.amp > 0) {
                mAh += s.amp * 1000.0 * dtH
                if (!s.watt.isNaN()) wh += s.watt * dtH
            }
        }
        lastT = s.t
        end = s.t
        endPct = s.pct
        if (!s.watt.isNaN() && s.watt > peakW) peakW = s.watt
        if (!s.battTemp.isNaN() && (maxTemp.isNaN() || s.battTemp > maxTemp)) maxTemp = s.battTemp
        if (s.charger.isNotEmpty()) charger = s.charger
        pts.add(
            Pt(
                s.t, s.pct, s.volt.toFloat(), s.amp.toFloat(), s.watt.toFloat(),
                s.battTemp.toFloat(), s.chgTemp.toFloat()
            )
        )
    }

    fun toJson(maxPts: Int = 4000): JSONObject {
        val o = JSONObject()
        o.put("start", start)
        o.put("startPct", startPct)
        o.put("end", end)
        o.put("endPct", endPct)
        o.put("mAh", mAh)
        o.put("wh", wh)
        o.put("peakW", peakW)
        o.put("maxTemp", if (maxTemp.isNaN()) -999.0 else maxTemp)
        o.put("charger", charger)
        o.put("name", name)
        o.put("activeMs", activeMs)
        val step = if (pts.size > maxPts) (pts.size + maxPts - 1) / maxPts else 1
        val t = JSONArray()
        val p = JSONArray()
        val v = JSONArray()
        val a = JSONArray()
        val w = JSONArray()
        val bt = JSONArray()
        val ct = JSONArray()
        var i = 0
        while (i < pts.size) {
            val q = pts[i]
            t.put(q.t - start)
            p.put(q.pct)
            v.put(enc(q.v))
            a.put(enc(q.a))
            w.put(enc(q.w))
            bt.put(enc(q.bt))
            ct.put(enc(q.ct))
            i += step
        }
        o.put("t", t); o.put("p", p); o.put("v", v); o.put("a", a)
        o.put("w", w); o.put("bt", bt); o.put("ct", ct)
        return o
    }

    private fun enc(f: Float): Double =
        if (f.isNaN() || f.isInfinite()) -999.0 else Math.round(f * 1000.0) / 1000.0

    companion object {
        private fun dec(d: Double): Float = if (d <= -998.0) Float.NaN else d.toFloat()

        fun fromJson(o: JSONObject): Session {
            val s = Session(o.getLong("start"), o.getInt("startPct"))
            s.end = o.optLong("end", s.start)
            s.endPct = o.optInt("endPct", s.startPct)
            s.mAh = o.optDouble("mAh", 0.0)
            s.wh = o.optDouble("wh", 0.0)
            s.peakW = o.optDouble("peakW", 0.0)
            val mt = o.optDouble("maxTemp", -999.0)
            s.maxTemp = if (mt <= -998.0) Double.NaN else mt
            s.charger = o.optString("charger", "")
            s.name = o.optString("name", "")
            s.activeMs = o.optLong("activeMs", 0L)
            val t = o.optJSONArray("t") ?: JSONArray()
            val p = o.optJSONArray("p")
            val v = o.optJSONArray("v")
            val a = o.optJSONArray("a")
            val w = o.optJSONArray("w")
            val bt = o.optJSONArray("bt")
            val ct = o.optJSONArray("ct")
            for (i in 0 until t.length()) {
                s.pts.add(
                    Pt(
                        s.start + t.getLong(i),
                        p?.optInt(i, 0) ?: 0,
                        dec(v?.optDouble(i, -999.0) ?: -999.0),
                        dec(a?.optDouble(i, -999.0) ?: -999.0),
                        dec(w?.optDouble(i, -999.0) ?: -999.0),
                        dec(bt?.optDouble(i, -999.0) ?: -999.0),
                        dec(ct?.optDouble(i, -999.0) ?: -999.0),
                    )
                )
            }
            return s
        }
    }
}

/** Saved sessions live in files/history/<start>.json */
object History {
    private fun dir(ctx: Context): File = File(ctx.filesDir, "history").apply { mkdirs() }

    fun save(ctx: Context, s: Session) {
        try {
            File(dir(ctx), "${s.start}.json").writeText(s.toJson().toString())
        } catch (_: Exception) {
        }
    }

    fun list(ctx: Context): List<Session> {
        val files = (dir(ctx).listFiles() ?: return emptyList()).filter { it.name.endsWith(".json") }
        val out = ArrayList<Session>()
        for (f in files.sortedByDescending { it.name.removeSuffix(".json").toLongOrNull() ?: 0L }) {
            try {
                out.add(Session.fromJson(JSONObject(f.readText())))
            } catch (_: Exception) {
            }
        }
        return out
    }

    /** Per-charger statistics (sessions with a name and >= 5 % gained). */
    class ChargerStat(val name: String, val count: Int, val avgW: Double, val peakW: Double, val minPer10: Double, val maxTemp: Double)

    fun chargerStats(sessions: List<Session>): List<ChargerStat> {
        val out = ArrayList<ChargerStat>()
        for ((name, list) in sessions.filter { it.name.isNotBlank() && it.gained >= 5 }.groupBy { it.name }) {
            val hours = list.sumOf { it.chargingMs } / 3_600_000.0
            val wh = list.sumOf { it.wh }
            val gained = list.sumOf { it.gained }
            val mins = list.sumOf { it.chargingMs } / 60_000.0
            val temps = list.map { it.maxTemp }.filter { !it.isNaN() }
            out.add(
                ChargerStat(
                    name, list.size,
                    if (hours > 0) wh / hours else Double.NaN,
                    list.maxOf { it.peakW },
                    if (gained > 0) mins / gained * 10 else Double.NaN,
                    if (temps.isEmpty()) Double.NaN else temps.max()
                )
            )
        }
        return out.sortedByDescending { if (it.avgW.isNaN()) 0.0 else it.avgW }
    }

    fun names(sessions: List<Session>): List<String> =
        sessions.map { it.name }.filter { it.isNotBlank() }.distinct()

    fun delete(ctx: Context, s: Session) {
        File(dir(ctx), "${s.start}.json").delete()
    }

    /** Writes CSV to Download/ChargeScope. Returns the display path or null. */
    fun exportCsv(ctx: Context, sessions: List<Session>): String? {
        if (sessions.isEmpty()) return null
        val sb = StringBuilder()
        sb.append("session_start,time_s,percent,voltage_V,current_A,power_W,battery_temp_C,charger_temp_C\n")
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        for (s in sessions.sortedBy { it.start }) {
            val st = df.format(Date(s.start))
            for (p in s.pts) {
                sb.append(st).append(',')
                    .append((p.t - s.start) / 1000.0).append(',')
                    .append(p.pct).append(',')
                    .append(c(p.v)).append(',')
                    .append(c(p.a)).append(',')
                    .append(c(p.w)).append(',')
                    .append(c(p.bt)).append(',')
                    .append(c(p.ct)).append('\n')
            }
        }
        val name = "ChargeScope_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".csv"
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ChargeScope")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray()) }
            "Download/ChargeScope/$name"
        } catch (e: Exception) {
            null
        }
    }

    private fun c(f: Float): String = if (f.isNaN()) "" else String.format(Locale.US, "%.3f", f)
}
