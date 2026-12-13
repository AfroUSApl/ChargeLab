package com.afrousapl.chargelab

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import kotlin.math.abs

/** Floating "10.5 W · 72%" bubble over other apps. Lives inside MonitorService (main thread). */
class Overlay(private val ctx: Context, private val prefs: Prefs) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: LinearLayout? = null
    private var tvW: TextView? = null
    private var tvSub: TextView? = null
    private var tvBadge: TextView? = null
    private var lp: WindowManager.LayoutParams? = null
    private val myCode = Updater.currentCode(ctx)
    private fun updateReady() = prefs.updateAvailCode > myCode

    companion object {
        /** Human-readable overlay state, shown in Settings for troubleshooting. */
        @Volatile
        var status = "Monitor service not running"

        /** Shows a test bubble for 6 s from any context. Returns null on success or the error text. */
        fun test(ctx: Context): String? {
            if (!Settings.canDrawOverlays(ctx)) return "Settings.canDrawOverlays() = false (permission not seen by the app)"
            val app = ctx.applicationContext
            val wm = app.getSystemService(WindowManager::class.java)
            val d = app.resources.displayMetrics.density
            val tv = TextView(app).apply {
                text = "ChargeLab test bubble ✓"
                textSize = 16f
                setTextColor(0xFF3DDC97.toInt())
                setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
                background = GradientDrawable().apply { setColor(0xE6101014.toInt()); cornerRadius = 18 * d }
            }
            val p = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.CENTER }
            return try {
                wm.addView(tv, p)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    try { wm.removeView(tv) } catch (_: Exception) {}
                }, 6000)
                null
            } catch (e: Exception) {
                e.javaClass.simpleName + ": " + (e.message ?: "")
            }
        }
    }

    fun update(s: Sample?, w: Double) {
        val reason = when {
            !prefs.overlay -> "Off"
            !Settings.canDrawOverlays(ctx) -> "Waiting for 'Appear on top' permission"
            s == null -> "Waiting for first battery reading"
            prefs.overlayOnlyCharging && s.plugged == 0 -> "Hidden – shows only while charging"
            else -> null
        }
        if (reason != null) {
            status = reason
            hide(); return
        }
        if (view == null) show()
        if (view == null) return
        val charging = s!!.plugged > 0
        tvW?.text = (if (w.isNaN()) "—" else fmt(Math.abs(w), 1)) + " W"
        tvW?.setTextColor(if (charging) 0xFF3DDC97.toInt() else 0xFFFFB547.toInt())
        tvSub?.text = "${s.pct}% · ${fmt(s.battTemp, 1)}°C" + if (ChargeControl.paused) " · ⏸" else ""
        val upd = updateReady()
        tvBadge?.visibility = if (upd) android.view.View.VISIBLE else android.view.View.GONE
        if (upd) tvBadge?.text = "⬆ Update ${prefs.updateAvailName}"
    }

    /** Usable screen size in pixels for the current rotation. */
    private fun screen(): Pair<Int, Int> {
        return if (android.os.Build.VERSION.SDK_INT >= 30) {
            val r = wm.currentWindowMetrics.bounds
            Pair(r.width(), r.height())
        } else {
            val dm = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    private fun viewSize(): Pair<Int, Int> {
        val v = view ?: return Pair(0, 0)
        val w = if (v.width > 0) v.width else v.measuredWidth
        val h = if (v.height > 0) v.height else v.measuredHeight
        return Pair(w, h)
    }

    /** Put the bubble at its saved relative position, always fully on screen. */
    private fun place(p: WindowManager.LayoutParams) {
        val (sw, sh) = screen()
        val (vw, vh) = viewSize()
        val maxX = (sw - vw).coerceAtLeast(0)
        val maxY = (sh - vh).coerceAtLeast(0)
        var fx = prefs.overlayFx
        var fy = prefs.overlayFy
        if (fx < 0f || fy < 0f) {   // first run / migrate old pixel position
            fx = if (maxX > 0) (prefs.overlayX.toFloat() / maxX).coerceIn(0f, 1f) else 0.05f
            fy = if (maxY > 0) (prefs.overlayY.toFloat() / maxY).coerceIn(0f, 1f) else 0.15f
            prefs.overlayFx = fx; prefs.overlayFy = fy
        }
        p.x = (fx * maxX).toInt().coerceIn(0, maxX)
        p.y = (fy * maxY).toInt().coerceIn(0, maxY)
    }

    /** Called on rotation / screen-size change and after the bubble's size changes. */
    fun reposition() {
        val v = view ?: return
        val p = lp ?: return
        val ox = p.x; val oy = p.y
        place(p)
        if (p.x != ox || p.y != oy) try { wm.updateViewLayout(v, p) } catch (_: Exception) {}
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        val d = ctx.resources.displayMetrics.density
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            background = GradientDrawable().apply {
                setColor(0xD9101014.toInt()); cornerRadius = 18 * d; setStroke((1 * d).toInt(), 0xFF2A2A32.toInt())
            }
        }
        val w = TextView(ctx).apply {
            textSize = 17f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xFF3DDC97.toInt()); text = "00.0 W"
        }
        val sub = TextView(ctx).apply { textSize = 11f; setTextColor(0xFFB0B4BE.toInt()); text = "100% · 00.0°C" }
        val badge = TextView(ctx).apply {
            textSize = 10f; setTextColor(0xFF101014.toInt()); typeface = Typeface.DEFAULT_BOLD
            setPadding((6 * d).toInt(), (1 * d).toInt(), (6 * d).toInt(), (1 * d).toInt())
            background = GradientDrawable().apply { setColor(0xFFFFB547.toInt()); cornerRadius = 8 * d }
            visibility = android.view.View.GONE
        }
        box.addView(w); box.addView(sub)
        box.addView(badge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (3 * d).toInt() })
        box.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
        )
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        view = box
        place(params)
        // keep inside the screen whenever the bubble's own size changes (e.g. "9.9 W" → "10.5 W")
        box.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob ->
            if (r - l != orr - ol || b - t != ob - ot) box.post { reposition() }
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        box.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > 8 * d || abs(dy) > 8 * d) moved = true
                    val (sw, sh) = screen()
                    val maxX = (sw - v.width).coerceAtLeast(0)
                    val maxY = (sh - v.height).coerceAtLeast(0)
                    params.x = (startX + dx.toInt()).coerceIn(0, maxX)
                    params.y = (startY + dy.toInt()).coerceIn(0, maxY)
                    try { wm.updateViewLayout(v, params) } catch (_: Exception) {}
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        val (sw, sh) = screen()
                        val maxX = (sw - v.width).coerceAtLeast(1)
                        val maxY = (sh - v.height).coerceAtLeast(1)
                        prefs.overlayFx = (params.x.toFloat() / maxX).coerceIn(0f, 1f)
                        prefs.overlayFy = (params.y.toFloat() / maxY).coerceIn(0f, 1f)
                    } else {
                        val i = Intent(ctx, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        if (updateReady()) i.action = Updater.ACTION_CHECK
                        ctx.startActivity(i)
                    }
                }
            }
            true
        }
        try {
            wm.addView(box, params)
            tvW = w; tvSub = sub; tvBadge = badge; lp = params
            status = "Showing ✓"
        } catch (e: Exception) {
            view = null
            status = "Error: " + e.javaClass.simpleName + ": " + (e.message ?: "")
        }
    }

    fun hide() {
        view?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        view = null; tvW = null; tvSub = null; tvBadge = null; lp = null
    }
}

/** Home-screen widget: watts, % and status. Pushed from MonitorService. */
class ChargeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        push(context, Monitor.last, Monitor.smoothW, true)
    }

    companion object {
        private var lastPush = 0L

        fun push(ctx: Context, s: Sample?, w: Double, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastPush < 5000) return
            lastPush = now
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, ChargeWidget::class.java))
                if (ids.isEmpty()) return
                val rv = RemoteViews(ctx.packageName, R.layout.widget)
                if (s == null) {
                    rv.setTextViewText(R.id.w_power, "— W")
                    rv.setTextViewText(R.id.w_pct, "—%")
                    rv.setTextViewText(R.id.w_status, if (Monitor.running) "Starting…" else "Monitor stopped")
                } else {
                    val charging = s.plugged > 0
                    rv.setTextViewText(R.id.w_power, (if (w.isNaN()) "—" else fmt(Math.abs(w), 1)) + " W")
                    rv.setTextColor(R.id.w_power, if (charging) 0xFF3DDC97.toInt() else 0xFFFFB547.toInt())
                    rv.setTextViewText(R.id.w_pct, "${s.pct}%")
                    rv.setTextViewText(
                        R.id.w_status,
                        when {
                            !Monitor.running -> "Monitor stopped"
                            s.full -> "Full · ${fmt(s.battTemp, 1)}°C"
                            charging && s.ttfSec > 0 -> "Full in ${fmtMin(s.ttfSec)} · ${fmt(s.battTemp, 1)}°C"
                            charging -> "Charging · ${fmt(s.battTemp, 1)}°C"
                            else -> "On battery · ${fmt(s.battTemp, 1)}°C"
                        }
                    )
                }
                val pi = PendingIntent.getActivity(
                    ctx, 10, Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                rv.setOnClickPendingIntent(R.id.w_root, pi)
                mgr.updateAppWidget(ids, rv)
            } catch (_: Exception) {
            }
        }
    }
}

/** Quick Settings tile: shows watts and %, tap starts/stops monitoring, long-press opens the app. */
class ChargeTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (Monitor.running) MonitorService.stop(this) else MonitorService.start(this)
        qsTile?.let {
            it.state = if (Monitor.running) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            it.updateTile()
        }
    }

    private fun refresh() {
        val t = qsTile ?: return
        val s = Monitor.last
        t.icon = Icon.createWithResource(this, R.drawable.ic_bolt)
        if (!Monitor.running || s == null) {
            t.state = Tile.STATE_INACTIVE
            t.label = "ChargeLab"
            t.subtitle = if (Monitor.running) "Starting…" else "Off"
        } else {
            val w = if (Monitor.smoothW.isNaN()) s.watt else Monitor.smoothW
            t.state = Tile.STATE_ACTIVE
            t.label = (if (w.isNaN()) "—" else fmt(Math.abs(w), 1)) + " W"
            t.subtitle = "${s.pct}% · " + if (s.plugged > 0) "charging" else "on battery"
        }
        t.updateTile()
    }

    companion object {
        private var last = 0L

        fun request(ctx: Context, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - last < 5000) return
            last = now
            try {
                requestListeningState(ctx, ComponentName(ctx, ChargeTile::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
