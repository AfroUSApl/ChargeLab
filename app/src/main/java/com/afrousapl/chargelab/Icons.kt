package com.afrousapl.chargelab

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan

/**
 * Small black & white icons for the status bar text. They are drawn with the text's own paint,
 * so they always take the text colour (and its shadow), like the system's own icons.
 */
object MonoIcons {
    const val WATTS = '\uE001'
    const val BATT = '\uE002'
    const val BATT_TEMP = '\uE003'
    const val CPU = '\uE004'
    const val TIME = '\uE005'
    const val HEAD = '\uE006'

    fun isMarker(c: Char) = c in '\uE001'..'\uE006'

    /** Replace marker characters with drawn icons. [level] = battery % for the battery icon. */
    fun apply(text: String, level: Int): CharSequence {
        if (text.none { isMarker(it) }) return text
        val sp = SpannableString(text)
        for ((i, c) in text.withIndex()) if (isMarker(c)) sp.setSpan(IconSpan(c, level), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sp
    }

    private class IconSpan(val kind: Char, val level: Int) : ReplacementSpan() {
        private fun box(p: Paint): Float { val fm = p.fontMetrics; return (fm.descent - fm.ascent) * 0.78f }

        private fun widthFactor() = when (kind) {
            BATT, BATT_TEMP -> 0.62f
            WATTS, TIME -> 0.62f
            else -> 1f
        }

        override fun getSize(p: Paint, t: CharSequence?, s: Int, e: Int, fm: Paint.FontMetricsInt?): Int =
            (box(p) * widthFactor() + box(p) * 0.22f).toInt()   // icon + a little gap after it

        override fun draw(c: Canvas, t: CharSequence?, s: Int, e: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint) {
            val h = box(p)
            val w = h * widthFactor()
            val fm = p.fontMetrics
            val cy = y + (fm.ascent + fm.descent) / 2f
            val l = x; val tp = cy - h / 2f; val r = x + w; val b = cy + h / 2f
            val oldStyle = p.style; val oldStroke = p.strokeWidth
            val sw = h * 0.11f
            p.strokeWidth = sw
            p.strokeJoin = Paint.Join.ROUND
            p.strokeCap = Paint.Cap.ROUND
            when (kind) {
                WATTS -> {
                    p.style = Paint.Style.FILL
                    c.drawPath(Path().apply {
                        moveTo(l + w * 0.62f, tp); lineTo(l + w * 0.05f, tp + h * 0.58f); lineTo(l + w * 0.45f, tp + h * 0.58f)
                        lineTo(l + w * 0.32f, b); lineTo(l + w * 0.95f, tp + h * 0.40f); lineTo(l + w * 0.55f, tp + h * 0.40f); close()
                    }, p)
                }
                BATT, BATT_TEMP -> {
                    // upright battery: cap on top, body below
                    val capW = w * 0.42f; val capH = h * 0.10f
                    p.style = Paint.Style.FILL
                    c.drawRoundRect(RectF(l + (w - capW) / 2, tp, l + (w + capW) / 2, tp + capH + sw), sw / 2, sw / 2, p)
                    p.style = Paint.Style.STROKE
                    val body = RectF(l + sw / 2, tp + capH + sw / 2, r - sw / 2, b - sw / 2)
                    c.drawRoundRect(body, sw, sw, p)
                    p.style = Paint.Style.FILL
                    val inner = RectF(body.left + sw * 1.1f, body.top + sw * 1.1f, body.right - sw * 1.1f, body.bottom - sw * 1.1f)
                    if (kind == BATT) {
                        val f = (level.coerceIn(0, 100) / 100f)
                        if (f > 0f) c.drawRect(inner.left, inner.bottom - inner.height() * f, inner.right, inner.bottom, p)
                    } else {
                        // temperature: a small thermometer inside the battery
                        val cx = inner.centerX()
                        val bulbR = inner.width() * 0.42f
                        c.drawCircle(cx, inner.bottom - bulbR, bulbR, p)
                        c.drawRect(cx - bulbR * 0.38f, inner.top + inner.height() * 0.12f, cx + bulbR * 0.38f, inner.bottom - bulbR, p)
                    }
                }
                CPU -> {
                    // chip: square with two pins on each side and a core
                    val m = h * 0.2f
                    val chip = RectF(l + m, tp + m, r - m, b - m)
                    p.style = Paint.Style.STROKE
                    c.drawRoundRect(chip, sw, sw, p)
                    p.style = Paint.Style.FILL
                    val core = chip.width() * 0.28f
                    c.drawRect(chip.centerX() - core, chip.centerY() - core, chip.centerX() + core, chip.centerY() + core, p)
                    p.style = Paint.Style.STROKE
                    for (k in listOf(0.33f, 0.67f)) {
                        val px = chip.left + chip.width() * k; val py = chip.top + chip.height() * k
                        c.drawLine(px, tp + sw / 2, px, chip.top, p); c.drawLine(px, chip.bottom, px, b - sw / 2, p)
                        c.drawLine(l + sw / 2, py, chip.left, py, p); c.drawLine(chip.right, py, r - sw / 2, py, p)
                    }
                }
                TIME -> {
                    p.style = Paint.Style.STROKE
                    c.drawLine(l + sw, tp + sw / 2, r - sw, tp + sw / 2, p)
                    c.drawLine(l + sw, b - sw / 2, r - sw, b - sw / 2, p)
                    c.drawPath(Path().apply {
                        moveTo(l + w * 0.22f, tp + sw); lineTo(r - w * 0.22f, tp + sw); lineTo(l + w * 0.5f, cy)
                        lineTo(r - w * 0.22f, b - sw); lineTo(l + w * 0.22f, b - sw); lineTo(l + w * 0.5f, cy); close()
                    }, p)
                    p.style = Paint.Style.FILL
                    c.drawPath(Path().apply { moveTo(l + w * 0.3f, b - sw); lineTo(r - w * 0.3f, b - sw); lineTo(l + w * 0.5f, cy + h * 0.15f); close() }, p)
                }
                HEAD -> {
                    p.style = Paint.Style.STROKE
                    val arc = RectF(l + sw, tp + sw / 2, r - sw, tp + h * 1.0f)
                    c.drawArc(arc, 180f, 180f, false, p)
                    p.style = Paint.Style.FILL
                    val cupW = w * 0.26f; val cupT = tp + h * 0.5f
                    c.drawRoundRect(RectF(l, cupT, l + cupW, b), sw, sw, p)
                    c.drawRoundRect(RectF(r - cupW, cupT, r, b), sw, sw, p)
                }
            }
            p.style = oldStyle; p.strokeWidth = oldStroke
        }
    }
}
