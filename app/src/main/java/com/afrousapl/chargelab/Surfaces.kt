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

/** Look of the overlay bubble – shared by the real overlay and the live preview in Settings. */
object BubbleStyle {
    class Views(val root: LinearLayout, val main: TextView, val sub: TextView, val badge: TextView)

    /** 0 pill, 1 rounded, 2 circle, 3 text only */
    val SHAPES = listOf("Pill", "Rounded", "Circle", "Text only")
    val SIZES = listOf("Small", "Medium", "Large", "Extra large")
    private val SCALE = floatArrayOf(0.8f, 1.0f, 1.3f, 1.65f)

    fun build(ctx: Context, prefs: Prefs): Views {
        val d = ctx.resources.displayMetrics.density
        val k = SCALE[prefs.ovSize.coerceIn(0, 3)]
        val shape = prefs.ovShape
        val alpha = (prefs.ovOpacity.coerceIn(30, 100) * 255 / 100)
        val box = LinearLayout(ctx).apply {
            orientation = if (prefs.ovOneLine) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val ph = (if (shape == 2) 10 else 12) * d * k
            val pv = (if (shape == 2) 10 else 6) * d * k
            setPadding(ph.toInt(), pv.toInt(), ph.toInt(), pv.toInt())
            background = if (shape == 3) null else GradientDrawable().apply {
                setColor((alpha shl 24) or 0x101014)
                if (shape == 2) this.shape = GradientDrawable.OVAL
                else cornerRadius = (if (shape == 0) 100f else 14f) * d * k
                setStroke((1 * d).toInt(), (minOf(255, alpha) shl 24) or 0x2A2A32)
            }
        }
        val main = TextView(ctx).apply {
            textSize = 17f * k
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            if (shape == 3) setShadowLayer(4f * d, 0f, 1f * d, 0xE6000000.toInt())
        }
        val sub = TextView(ctx).apply {
            textSize = 11f * k
            gravity = Gravity.CENTER
            setTextColor(if (shape == 3) 0xFFFFFFFF.toInt() else 0xFFB0B4BE.toInt())
            if (shape == 3) setShadowLayer(4f * d, 0f, 1f * d, 0xE6000000.toInt())
            if (prefs.ovOneLine) setPadding((8 * d * k).toInt(), 0, 0, 0)
        }
        val badge = TextView(ctx).apply {
            textSize = 10f * k; setTextColor(0xFF101014.toInt()); typeface = Typeface.DEFAULT_BOLD
            setPadding((6 * d).toInt(), (1 * d).toInt(), (6 * d).toInt(), (1 * d).toInt())
            background = GradientDrawable().apply { setColor(0xFFFFB547.toInt()); cornerRadius = 8 * d }
            visibility = android.view.View.GONE
        }
        box.addView(main)
        box.addView(sub)
        box.addView(badge, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            if (prefs.ovOneLine) leftMargin = (6 * d).toInt() else topMargin = (3 * d).toInt()
        })
        if (shape == 2) {
            // circle: square size that fits the content
            box.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
            )
            val side = maxOf((72 * d * k).toInt(), box.measuredWidth.coerceAtMost((150 * d * k).toInt()))
            box.minimumWidth = side; box.minimumHeight = side
        }
        return Views(box, main, sub, badge)
    }

    /** Fill the bubble with live values according to the chosen content options. */
    fun bind(v: Views, prefs: Prefs, s: Sample?, w: Double, updateName: String?) {
        if (s == null) {
            v.main.text = "— W"; v.sub.text = "waiting…"; return
        }
        val charging = s.plugged > 0
        v.main.text = (if (w.isNaN()) "—" else fmt(Math.abs(w), 1)) + " W"
        v.main.setTextColor(
            when {
                prefs.ovColorMode == 1 -> 0xFFFFFFFF.toInt()
                charging -> 0xFF3DDC97.toInt()
                else -> 0xFFFFB547.toInt()
            }
        )
        val parts = ArrayList<String>()
        if (prefs.ovPct) parts.add("${s.pct}%")
        if (prefs.ovTemp) parts.add("${fmt(s.battTemp, 1)}°C")
        if (prefs.ovAmps) parts.add("${fmt(Math.abs(s.amp), 2)} A")
        if (prefs.ovVolts) parts.add("${fmt(s.volt, 2)} V")
        if (prefs.ovTime) {
            if (charging && s.ttfSec > 0) parts.add("full ${shortMin(s.ttfSec)}")
            else if (!charging) {
                val left = Drain.timeLeftMs(s.pct, ChargeControl.capacityMah)
                if (left > 0) parts.add("${shortMin(left / 1000)} left")
            }
        }
        if (prefs.ovCpu && !s.cpuTemp.isNaN()) parts.add("CPU ${fmt(s.cpuTemp, 0)}°")
        if (prefs.ovPhase) {
            if (ChargeControl.paused) parts.add("⏸") else if (SlowMode.active) parts.add("🌙")
        }
        v.sub.text = parts.joinToString(" · ")
        v.sub.visibility = if (parts.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        val upd = prefs.ovBadge && !updateName.isNullOrBlank()
        v.badge.visibility = if (upd) android.view.View.VISIBLE else android.view.View.GONE
        if (upd) v.badge.text = "⬆ $updateName"
    }

    private fun shortMin(sec: Long): String {
        val m = (sec + 59) / 60
        return if (m >= 60) "${m / 60}h${String.format(java.util.Locale.US, "%02d", m % 60)}" else "${m}m"
    }

    /** A sample used by the preview when no live reading exists yet. */
    fun demoSample(): Sample = Sample(
        System.currentTimeMillis(), 72, 4.31, 1.62, 6.98, 33.2, 36.0, 46.3, Double.NaN, 2, 1260,
        2, true, false, "Super Fast Charging · 25W", true
    )
}

/** Floating bubble over other apps. Lives inside MonitorService (main thread). */
class Overlay(private val ctx: Context, private val prefs: Prefs) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: LinearLayout? = null
    private var views: BubbleStyle.Views? = null
    private var lp: WindowManager.LayoutParams? = null
    private var builtVersion = -1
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
        val landscape = ctx.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val reason = when {
            !prefs.overlay -> "Off"
            !Settings.canDrawOverlays(ctx) -> "Waiting for 'Appear on top' permission"
            s == null -> "Waiting for first battery reading"
            prefs.overlayOnlyCharging && s.plugged == 0 -> "Hidden – shows only while charging"
            prefs.ovHideLandscape && landscape -> "Hidden in landscape"
            prefs.ovHideFull && s.plugged > 0 && (s.full || s.pct >= 100) -> "Hidden – battery full"
            else -> null
        }
        if (reason != null) {
            status = reason
            hide(); return
        }
        // style changed in Settings → rebuild the bubble
        if (view != null && builtVersion != prefs.ovStyleVersion) hide()
        if (view == null) show()
        val v = views ?: return
        BubbleStyle.bind(v, prefs, s, w, if (updateReady()) prefs.updateAvailName else null)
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
        if (fx < 0f || fy < 0f) {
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
        val v = BubbleStyle.build(ctx, prefs)
        BubbleStyle.bind(v, prefs, Monitor.last ?: BubbleStyle.demoSample(), Monitor.smoothW, null)
        val box = v.root
        box.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
        )
        // locked + no tap action = touches pass straight through to the app underneath
        val passThrough = prefs.ovLock && !prefs.ovTapOpen
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (passThrough) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        if (passThrough && android.os.Build.VERSION.SDK_INT >= 31) {
            // Android 12+ only passes touches through windows that are mostly transparent
            params.alpha = minOf(params.alpha, 0.8f)
        }
        view = box
        place(params)
        box.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, orr, ob ->
            if (r - l != orr - ol || b - t != ob - ot) box.post { reposition() }
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        box.setOnTouchListener { vw, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!prefs.ovLock) {
                        val dx = e.rawX - downX; val dy = e.rawY - downY
                        if (abs(dx) > 8 * d || abs(dy) > 8 * d) moved = true
                        val (sw, sh) = screen()
                        params.x = (startX + dx.toInt()).coerceIn(0, (sw - vw.width).coerceAtLeast(0))
                        params.y = (startY + dy.toInt()).coerceIn(0, (sh - vw.height).coerceAtLeast(0))
                        try { wm.updateViewLayout(vw, params) } catch (_: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        val (sw, sh) = screen()
                        prefs.overlayFx = (params.x.toFloat() / (sw - vw.width).coerceAtLeast(1)).coerceIn(0f, 1f)
                        prefs.overlayFy = (params.y.toFloat() / (sh - vw.height).coerceAtLeast(1)).coerceIn(0f, 1f)
                    } else if (prefs.ovTapOpen || updateReady()) {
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
            views = v; lp = params; builtVersion = prefs.ovStyleVersion
            status = "Showing ✓"
        } catch (e: Exception) {
            view = null
            status = "Error: " + e.javaClass.simpleName + ": " + (e.message ?: "")
        }
    }

    fun hide() {
        view?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        view = null; views = null; lp = null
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
