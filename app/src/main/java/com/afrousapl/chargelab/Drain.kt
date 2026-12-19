package com.afrousapl.chargelab

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tracks battery drain while unplugged (main thread only). Resets when a charger is connected.
 * Points use positive values: a = drain current (A), w = drain power (W).
 */
object Drain {
    var start = 0L
    var startPct = -1
    var lastPct = -1
    var lastT = 0L
    var onMs = 0L
    var offMs = 0L
    var onMah = 0.0
    var offMah = 0.0
    val pts = ArrayList<Pt>()
    private var lastPtT = 0L
    private var lastSave = 0L
    private var loaded = false

    val active: Boolean get() = start > 0
    val totalMs: Long get() = onMs + offMs
    val usedMah: Double get() = onMah + offMah
    val avgMa: Double get() = if (totalMs > 60_000) usedMah / (totalMs / 3_600_000.0) else Double.NaN
    val onMa: Double get() = if (onMs > 60_000) onMah / (onMs / 3_600_000.0) else Double.NaN
    val offMa: Double get() = if (offMs > 60_000) offMah / (offMs / 3_600_000.0) else Double.NaN
    val usedPct: Int get() = if (startPct >= 0 && lastPct >= 0) startPct - lastPct else 0
    val pctPerHour: Double
        get() = if (totalMs > 10 * 60_000 && usedPct > 0) usedPct / (totalMs / 3_600_000.0) else Double.NaN

    fun reset() {
        start = 0; startPct = -1; lastPct = -1; lastT = 0
        onMs = 0; offMs = 0; onMah = 0.0; offMah = 0.0
        pts.clear(); lastPtT = 0
    }

    fun add(ctx: Context, s: Sample, screenOn: Boolean) {
        load(ctx)
        if (start == 0L) {
            start = s.t; startPct = s.pct; lastT = s.t
        }
        val dt = s.t - lastT
        if (dt in 1..120_000) {
            val ma = if (s.amp.isNaN()) 0.0 else Math.abs(s.amp) * 1000.0
            val mah = ma * dt / 3_600_000.0
            if (screenOn) { onMs += dt; onMah += mah } else { offMs += dt; offMah += mah }
        }
        lastT = s.t
        lastPct = s.pct
        if (s.t - lastPtT >= 30_000) {
            lastPtT = s.t
            pts.add(
                Pt(
                    s.t, s.pct, s.volt.toFloat(), Math.abs(s.amp).toFloat(), Math.abs(s.watt).toFloat(),
                    s.battTemp.toFloat(), s.chgTemp.toFloat()
                )
            )
            if (pts.size > 3000) pts.removeAt(0)
        }
        if (s.t - lastSave > 10 * 60_000) save(ctx)
    }

    fun summary(): String =
        "Last on battery: ${fmtDur(totalMs)} · −$usedPct% · avg ${fmt(avgMa, 0)} mA" +
            (if (!onMa.isNaN()) " · screen on ${fmt(onMa, 0)} mA" else "") +
            (if (!offMa.isNaN()) " · off ${fmt(offMa, 0)} mA" else "")

    /** Estimated time left (ms) from remaining % × capacity ÷ average drain. */
    fun timeLeftMs(pct: Int, capacityMah: Double): Long {
        val ma = avgMa
        if (ma.isNaN() || ma < 5 || capacityMah.isNaN()) return -1
        return (pct / 100.0 * capacityMah / ma * 3_600_000).toLong()
    }

    private fun file(ctx: Context) = File(ctx.filesDir, "drain.json")

    fun save(ctx: Context) {
        lastSave = System.currentTimeMillis()
        try {
            val o = JSONObject()
            o.put("start", start); o.put("startPct", startPct); o.put("lastPct", lastPct); o.put("lastT", lastT)
            o.put("onMs", onMs); o.put("offMs", offMs); o.put("onMah", onMah); o.put("offMah", offMah)
            val t = JSONArray(); val p = JSONArray(); val a = JSONArray(); val w = JSONArray()
            for (q in pts) {
                t.put(q.t); p.put(q.pct)
                a.put(if (q.a.isNaN()) 0.0 else q.a.toDouble()); w.put(if (q.w.isNaN()) 0.0 else q.w.toDouble())
            }
            o.put("t", t); o.put("p", p); o.put("a", a); o.put("w", w)
            file(ctx).writeText(o.toString())
        } catch (_: Exception) {
        }
    }

    private fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            val f = file(ctx)
            if (!f.exists()) return
            val o = JSONObject(f.readText())
            start = o.optLong("start"); startPct = o.optInt("startPct", -1); lastPct = o.optInt("lastPct", -1)
            lastT = o.optLong("lastT"); onMs = o.optLong("onMs"); offMs = o.optLong("offMs")
            onMah = o.optDouble("onMah", 0.0); offMah = o.optDouble("offMah", 0.0)
            val t = o.optJSONArray("t") ?: JSONArray()
            val p = o.optJSONArray("p"); val a = o.optJSONArray("a"); val w = o.optJSONArray("w")
            for (i in 0 until t.length()) {
                pts.add(
                    Pt(
                        t.getLong(i), p?.optInt(i) ?: 0, Float.NaN,
                        (a?.optDouble(i, 0.0) ?: 0.0).toFloat(), (w?.optDouble(i, 0.0) ?: 0.0).toFloat(),
                        Float.NaN, Float.NaN
                    )
                )
            }
            lastPtT = pts.lastOrNull()?.t ?: 0
        } catch (_: Exception) {
            reset()
        }
    }

    fun clearSaved(ctx: Context) {
        reset()
        loaded = true
        file(ctx).delete()
    }
}

/** Export / import of all history + settings as one JSON file. */
object Backup {
    fun export(ctx: Context): String? {
        return try {
            val o = JSONObject()
            o.put("app", "ChargeLog")
            o.put("version", 2)
            o.put("exported", System.currentTimeMillis())
            val arr = JSONArray()
            for (s in History.list(ctx)) arr.put(s.toJson())
            o.put("sessions", arr)
            val prefs = ctx.getSharedPreferences("chargelab", Context.MODE_PRIVATE).all
            val po = JSONObject()
            for ((k, v) in prefs) if (v != null) po.put(k, v)
            o.put("prefs", po)
            val name = "ChargeLog_backup_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".json"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ChargeLog")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(o.toString().toByteArray()) }
            "Download/ChargeLog/$name"
        } catch (e: Exception) {
            null
        }
    }

    /** Returns number of sessions added (existing ones are kept), or -1 on error. */
    fun import(ctx: Context, uri: Uri): Int {
        return try {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return -1
            val o = JSONObject(text)
            if (o.optString("app") !in listOf("ChargeLog", "ChargeScope", "ChargeLab")) return -1
            val existing = History.list(ctx).map { it.start }.toHashSet()
            val arr = o.optJSONArray("sessions") ?: JSONArray()
            var added = 0
            for (i in 0 until arr.length()) {
                val s = Session.fromJson(arr.getJSONObject(i))
                if (s.start in existing) continue
                History.save(ctx, s)
                added++
            }
            val po = o.optJSONObject("prefs")
            if (po != null) {
                val ed = ctx.getSharedPreferences("chargelab", Context.MODE_PRIVATE).edit()
                for (k in po.keys()) {
                    when (val v = po.get(k)) {
                        is Boolean -> ed.putBoolean(k, v)
                        is Int -> ed.putInt(k, v)
                        is Long -> ed.putLong(k, v)
                        is String -> ed.putString(k, v)
                        is Double -> if (v == Math.floor(v) && Math.abs(v) < Int.MAX_VALUE) ed.putInt(k, v.toInt())
                    }
                }
                ed.apply()
            }
            added
        } catch (e: Exception) {
            -1
        }
    }
}
