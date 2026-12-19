package com.afrousapl.chargelab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Draws the home-screen widget as a picture, so it can have any shape, colour or transparency
 * (normal widget layouts can't draw a ring or a see-through background).
 */
object WidgetArt {
    val STYLES = listOf(0, 1, 2, 3)
    fun styleName(i: Int) = when (i) { 1 -> "Ring"; 2 -> "Tiles"; 3 -> "Text only"; else -> "Bar" }

    val BGS = listOf(0, 1, 2, 3)
    fun bgName(i: Int) = when (i) { 1 -> "Light"; 2 -> "See-through"; 3 -> "Colour"; else -> "Dark" }

    /** background colours for the "Colour" option */
    val COLOURS = listOf(0xFF1E6F50, 0xFF1F4E8C, 0xFF5B2C83, 0xFF8C2F39, 0xFFB35C00, 0xFF2F3A48, 0xFF00796B, 0xFF6D4C41).map { it.toInt() }
    val COLOUR_NAMES = listOf("Green", "Blue", "Purple", "Red", "Orange", "Slate", "Teal", "Brown")

    val SHAPES = listOf(0, 1, 2, 3)
    fun shapeName(i: Int) = when (i) { 1 -> "Pill"; 2 -> "Square"; 3 -> "Circle"; else -> "Rounded" }

    private const val GREEN = 0xFF3DDC97.toInt()
    private const val AMBER = 0xFFFFB547.toInt()
    private const val GREEN_DARK = 0xFF0E9F63.toInt()
    private const val AMBER_DARK = 0xFFC77700.toInt()

    /** What the widget shows, taken from a reading (or made up for the preview). */
    class Data(
        val watts: Double, val pct: Int, val temp: Double, val cpu: Double, val amps: Double, val volts: Double,
        val charging: Boolean, val status: String, val head: String,
    )

    fun data(s: Sample?, w: Double, prefs: Prefs): Data? {
        if (s == null) return null
        val charging = s.plugged > 0
        val status = when {
            !Monitor.running -> "Monitor stopped"
            s.full -> "Full"
            charging && s.ttfSec > 0 -> "Full in ${fmtMin(s.ttfSec)}"
            charging -> "Charging"
            else -> "On battery"
        }
        val head = if (prefs.apOn) AirPods.short(prefs.apCase, prefs.apLowest) else ""
        return Data(if (w.isNaN()) s.watt else w, s.pct, s.battTemp, s.cpuTemp, s.amp, s.volt, charging, status, head)
    }

    fun demo() = Data(6.6, 72, 31.0, 46.0, 1.52, 4.35, true, "Full in 48m", "🎧100/90")

    /** One value of the chosen extras: (label, text). */
    private fun extras(d: Data, p: Prefs, skipPct: Boolean = false, skipWatts: Boolean = false): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        if (p.wgWatts && !skipWatts) out.add("Power" to (if (d.watts.isNaN()) "—" else fmt(Math.abs(d.watts), 1)) + " W")
        if (p.wgPct && !skipPct) out.add("Battery" to "${d.pct}%")
        if (p.wgTemp && !d.temp.isNaN()) out.add("Temp" to "${fmt(d.temp, 0)}°")
        if (p.wgCpu && !d.cpu.isNaN() && d.cpu > 0) out.add("CPU" to "${fmt(d.cpu, 0)}°")
        if (p.wgAmps && !d.amps.isNaN()) out.add("Current" to "${fmt(d.amps, 2)} A")
        if (p.wgVolts && !d.volts.isNaN()) out.add("Voltage" to "${fmt(d.volts, 2)} V")
        if (p.wgHead && d.head.isNotEmpty()) out.add("Headphones" to d.head)
        if (p.wgStatus) out.add("Status" to d.status)
        return out
    }

    fun render(p: Prefs, d: Data?, wPx: Int, hPx: Int, dens: Float): Bitmap {
        val w = wPx.coerceAtLeast(40); val h = hPx.coerceAtLeast(40)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // ---- background ----
        val alpha = (p.wgAlpha.coerceIn(0, 100) * 255 / 100)
        val bgBase = when (p.wgBg) {
            1 -> 0xFFF4F6F8.toInt()
            2 -> Color.TRANSPARENT
            3 -> COLOURS[p.wgColour.coerceIn(0, COLOURS.size - 1)]
            else -> 0xFF121418.toInt()
        }
        val light = p.wgBg == 1
        val see = p.wgBg == 2
        val text = if (light) 0xFF15171A.toInt() else Color.WHITE
        val dim = if (light) 0xFF5F6670.toInt() else 0xCCFFFFFF.toInt()
        val circleShape = p.wgShape == 3
        if (!see) {
            paint.color = bgBase
            paint.alpha = alpha
            val r = when (p.wgShape) { 1 -> minOf(w, h) / 2f; 2 -> 4f * dens; else -> 22f * dens }
            if (circleShape) c.drawCircle(w / 2f, h / 2f, minOf(w, h) / 2f, paint)
            else c.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, paint)
        }
        val shadow = see || (p.wgAlpha < 40 && !light)
        fun prep(size: Float, col: Int, bold: Boolean = false, light2: Boolean = false): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; color = col
            typeface = when { bold -> Typeface.create("sans-serif-medium", Typeface.NORMAL); light2 -> Typeface.create("sans-serif-light", Typeface.NORMAL); else -> Typeface.DEFAULT }
            if (shadow) setShadowLayer(3f * dens, 0f, 1f * dens, 0xAA000000.toInt())
        }
        fun fit(pt: Paint, s: String, maxW: Float) { while (pt.measureText(s) > maxW && pt.textSize > 8f) pt.textSize *= 0.92f }

        if (d == null) {
            val pt = prep(h * 0.22f, dim)
            val s = if (Monitor.running) "Starting…" else "ChargeScope – tap to start"
            fit(pt, s, w * 0.9f)
            pt.textAlign = Paint.Align.CENTER
            c.drawText(s, w / 2f, h / 2f + pt.textSize / 3, pt)
            return bmp
        }
        val accent = if (d.charging) (if (light) GREEN_DARK else GREEN) else (if (light) AMBER_DARK else AMBER)
        val wattTxt = if (d.watts.isNaN()) "—" else fmt(Math.abs(d.watts), 1)
        // circle shape draws inside the inscribed square
        val box = if (circleShape) {
            val side = minOf(w, h) * 0.78f
            RectF((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2)
        } else RectF(0f, 0f, w.toFloat(), h.toFloat())
        val pad = minOf(box.width(), box.height()) * 0.1f

        when (p.wgStyle) {
            1 -> { // ---- ring: battery % around, watts and temperature inside ----
                val wide = box.width() > box.height() * 1.6f
                val side = minOf(if (wide) box.height() else box.width(), box.height()) - pad * 1.4f
                val cx = if (wide) box.left + pad * 0.7f + side / 2 else box.centerX()
                val cy = box.centerY()
                val sw = side * 0.085f
                val ring = RectF(cx - side / 2 + sw / 2, cy - side / 2 + sw / 2, cx + side / 2 - sw / 2, cy + side / 2 - sw / 2)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = sw; paint.strokeCap = Paint.Cap.ROUND
                paint.color = text; paint.alpha = 45
                if (shadow) paint.setShadowLayer(3f * dens, 0f, 1f * dens, 0x66000000)
                c.drawArc(ring, 0f, 360f, false, paint)
                paint.color = accent; paint.alpha = 255
                c.drawArc(ring, -90f, 3.6f * d.pct.coerceIn(0, 100), false, paint)
                paint.style = Paint.Style.FILL; paint.clearShadowLayer()
                // centre: watts, then % and temperature
                val inner = side - sw * 2.6f
                val wp = prep(inner * 0.34f, text, light2 = true).apply { textAlign = Paint.Align.CENTER }
                fit(wp, wattTxt, inner * 0.78f)
                val up = prep(wp.textSize * 0.42f, dim).apply { textAlign = Paint.Align.CENTER }
                val sub = listOfNotNull(
                    if (p.wgPct) "${d.pct}%" else null,
                    if (p.wgTemp && !d.temp.isNaN()) "${fmt(d.temp, 0)}°" else null,
                ).joinToString(" · ")
                val sp = prep(inner * 0.14f, dim).apply { textAlign = Paint.Align.CENTER }
                fit(sp, sub, inner * 0.8f)
                c.drawText(wattTxt, cx, cy + wp.textSize * 0.18f, wp)
                c.drawText("W", cx, cy - wp.textSize * 0.62f, up)
                if (sub.isNotEmpty()) c.drawText(sub, cx, cy + wp.textSize * 0.18f + sp.textSize * 1.35f, sp)
                if (wide) {
                    val rest = extras(d, p, skipPct = true, skipWatts = true).filter { it.first != "Temp" }
                    val left = cx + side / 2 + pad
                    val avail = box.right - pad - left
                    if (rest.isNotEmpty() && avail > 20) {
                        val lh = minOf(box.height() * 0.8f / rest.size, box.height() * 0.24f)
                        val lp2 = prep(lh * 0.72f, text)
                        var y = cy - lh * rest.size / 2f + lh * 0.78f
                        for ((_, v) in rest) { val pt = Paint(lp2); fit(pt, v, avail); c.drawText(v, left, y, pt); y += lh }
                    }
                }
            }
            2 -> { // ---- tiles ----
                val items = extras(d, p).filter { it.first != "Status" }.ifEmpty { listOf("Power" to "$wattTxt W") }
                val n = items.size
                val cols = when { box.width() > box.height() * 2.2f -> minOf(n, 4); box.width() > box.height() * 1.2f -> minOf(n, 3).coerceAtLeast(minOf(n, 2)); else -> minOf(n, 2) }
                val rows = (n + cols - 1) / cols
                val inner = RectF(box.left + pad * 0.6f, box.top + pad * 0.6f, box.right - pad * 0.6f, box.bottom - pad * 0.6f)
                val cw = inner.width() / cols; val ch = inner.height() / rows
                val tileBg = if (light) 0x14000000 else 0x1FFFFFFF
                for ((k, it) in items.withIndex()) {
                    val col = k % cols; val row = k / cols
                    val r = RectF(inner.left + col * cw + 3 * dens, inner.top + row * ch + 3 * dens, inner.left + (col + 1) * cw - 3 * dens, inner.top + (row + 1) * ch - 3 * dens)
                    paint.color = tileBg; paint.style = Paint.Style.FILL
                    if (!see) c.drawRoundRect(r, 12 * dens, 12 * dens, paint)
                    val vp = prep(minOf(r.height() * 0.42f, r.width() * 0.3f), if (it.first == "Power") accent else text, bold = true).apply { textAlign = Paint.Align.CENTER }
                    fit(vp, it.second, r.width() * 0.86f)
                    val lpnt = prep(vp.textSize * 0.5f, dim).apply { textAlign = Paint.Align.CENTER }
                    fit(lpnt, it.first, r.width() * 0.86f)
                    val total = vp.textSize + lpnt.textSize * 1.2f
                    val top = r.centerY() - total / 2
                    c.drawText(it.second, r.centerX(), top + vp.textSize * 0.85f, vp)
                    c.drawText(it.first, r.centerX(), top + vp.textSize + lpnt.textSize * 1.05f, lpnt)
                }
            }
            3 -> { // ---- text only: one centred line ----
                val items = extras(d, p).map { it.second }.ifEmpty { listOf("$wattTxt W") }
                val s = items.joinToString("  ·  ")
                val pt = prep(box.height() * 0.42f, text, bold = true).apply { textAlign = Paint.Align.CENTER }
                fit(pt, s, box.width() - pad * 2)
                c.drawText(s, box.centerX(), box.centerY() + pt.textSize / 3, pt)
            }
            else -> { // ---- bar: watts left, % right, details underneath ----
                val wp = prep(box.height() * 0.40f, accent, light2 = true)
                val right = if (p.wgPct) "${d.pct}%" else ""
                val rp = prep(box.height() * 0.30f, text, bold = true).apply { textAlign = Paint.Align.RIGHT }
                val rw = if (right.isEmpty()) 0f else rp.measureText(right) + pad
                val big = if (p.wgWatts) "$wattTxt W" else d.status
                fit(wp, big, box.width() - pad * 2 - rw)
                val line = extras(d, p, skipPct = true, skipWatts = true).joinToString(" · ") { it.second }
                val sp = prep(box.height() * 0.17f, dim)
                fit(sp, line, box.width() - pad * 2 - rw)
                val total = wp.textSize + (if (line.isEmpty()) 0f else sp.textSize * 1.3f)
                val top = box.centerY() - total / 2
                c.drawText(big, box.left + pad, top + wp.textSize * 0.85f, wp)
                if (line.isNotEmpty()) c.drawText(line, box.left + pad, top + wp.textSize + sp.textSize * 1.1f, sp)
                if (right.isNotEmpty()) c.drawText(right, box.right - pad, box.centerY() + rp.textSize / 3, rp)
            }
        }
        return bmp
    }
}
