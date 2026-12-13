package com.afrousapl.chargelab

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dp(v: Int): Int = dp(v.toFloat())

val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

fun Context.text(s: CharSequence = "", size: Float = 14f, color: Int = Pal.TEXT, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = MEDIUM
        includeFontPadding = true
    }

fun Context.vbox(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun Context.hbox(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.roundBg(color: Int, radiusDp: Float, stroke: Int? = Pal.STROKE): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

fun lp(w: Int = MATCH, h: Int = WRAP, weight: Float = 0f): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(w, h, weight)

fun Context.card(): LinearLayout = vbox().apply {
    background = roundBg(Pal.CARD, 20f)
    setPadding(dp(14), dp(12), dp(14), dp(14))
    layoutParams = lp().apply { setMargins(dp(14), dp(6), dp(14), dp(6)) }
}

/** Uppercase small card title with optional right-side text. Returns the right TextView. */
fun Context.cardTitle(parent: LinearLayout, title: String, right: String = ""): TextView {
    val row = hbox()
    val t = text(title.uppercase(), 11f, Pal.DIM).apply { letterSpacing = 0.12f }
    val r = text(right, 11f, Pal.DIM).apply { letterSpacing = 0.08f; gravity = Gravity.END }
    row.addView(t, lp(0, WRAP, 1f))
    row.addView(r, lp(WRAP, WRAP))
    parent.addView(row, lp().apply { bottomMargin = dp(8) })
    return r
}

/** Value with a smaller grey unit, e.g. "4.31 V". */
fun valU(v: String, u: String, color: Int? = null): CharSequence {
    val sb = SpannableStringBuilder(v)
    if (color != null) sb.setSpan(ForegroundColorSpan(color), 0, v.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    if (u.isNotEmpty()) {
        val st = sb.length
        sb.append(" ").append(u)
        sb.setSpan(RelativeSizeSpan(0.62f), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(Pal.MUTED), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return sb
}

/** Label + value stacked; returns value view. */
fun Context.stat(parent: LinearLayout, label: String, size: Float = 18f): TextView {
    val box = vbox()
    box.addView(text(label, 11f, Pal.DIM))
    val v = text("—", size, Pal.TEXT, bold = true)
    box.addView(v, lp().apply { topMargin = dp(2) })
    parent.addView(box, lp(0, WRAP, 1f))
    return v
}

fun Context.button(label: String, filled: Boolean = false, onClick: () -> Unit): TextView =
    text(label, 14f, if (filled) Pal.ON_ACCENT else Pal.GREEN, bold = true).apply {
        gravity = Gravity.CENTER
        background = roundBg(if (filled) Pal.GREEN else Pal.GREEN_DARK, 22f, null)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

fun Context.styledSwitch(): Switch = Switch(this).apply {
    val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
    thumbTintList = ColorStateList(states, intArrayOf(Pal.ON_ACCENT, Pal.THUMB_OFF))
    trackTintList = ColorStateList(states, intArrayOf(Pal.GREEN, Pal.SWITCH_OFF))
    showText = false
}

/** Row with title/subtitle and a switch. */
fun Context.switchRow(
    parent: LinearLayout, title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit,
): Switch {
    val row = hbox().apply { setPadding(0, dp(8), 0, dp(8)) }
    val texts = vbox()
    texts.addView(text(title, 15f))
    if (sub != null) texts.addView(text(sub, 12f, Pal.DIM))
    row.addView(texts, lp(0, WRAP, 1f))
    val sw = styledSwitch()
    sw.isChecked = checked
    sw.setOnCheckedChangeListener { _, b -> onChange(b) }
    row.addView(sw, lp(WRAP, WRAP))
    row.setOnClickListener { sw.toggle() }
    parent.addView(row)
    return sw
}

/** Row that cycles through options on tap. */
fun Context.cycleRow(
    parent: LinearLayout, title: String, sub: String?, options: List<Int>, get: () -> Int,
    label: (Int) -> String, set: (Int) -> Unit,
): TextView {
    val row = hbox().apply { setPadding(0, dp(10), 0, dp(10)) }
    val texts = vbox()
    texts.addView(text(title, 15f))
    if (sub != null) texts.addView(text(sub, 12f, Pal.DIM))
    row.addView(texts, lp(0, WRAP, 1f))
    val v = text(label(get()), 15f, Pal.GREEN, bold = true).apply {
        background = roundBg(Pal.GREEN_DARK, 14f, null)
        setPadding(dp(12), dp(5), dp(12), dp(5))
    }
    row.addView(v, lp(WRAP, WRAP))
    row.setOnClickListener {
        val cur = options.indexOf(get())
        val next = options[(cur + 1).mod(options.size)]
        set(next)
        v.text = label(next)
    }
    parent.addView(row)
    return v
}

fun Context.divider(parent: LinearLayout) {
    parent.addView(View(this).apply { setBackgroundColor(Pal.DIVIDER) }, lp(MATCH, dp(1)))
}
