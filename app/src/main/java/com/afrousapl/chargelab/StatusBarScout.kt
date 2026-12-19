package com.afrousapl.chargelab

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Optional "Smart placement" for the status bar text.
 *
 * Reads ONLY the layout of the status bar (where the clock, notification icons and system icons
 * end) so ChargeScope's text can sit in the free space between them, moving aside as icons appear
 * and disappear. It doesn't read the content of other apps, store anything, or send anything.
 */
class StatusBarScout : AccessibilityService() {

    companion object {
        @Volatile var running = false
        /** right edge of the clock + notification icons (px), -1 = unknown */
        @Volatile var leftEnd = -1
        /** left edge of the system icons (Wi-Fi, signal, battery…) (px), -1 = unknown */
        @Volatile var rightStart = -1
        @Volatile var lastUpdate = 0L
        /** called on the main thread when the free space changes */
        @Volatile var onChange: (() -> Unit)? = null

        val fresh: Boolean get() = running && leftEnd >= 0 && rightStart > 0
    }

    private val main = Handler(Looper.getMainLooper())
    private var pending = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        scan()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // events come only from SystemUI (see sb_accessibility.xml); rescan at most ~3×/s
        if (pending) return
        pending = true
        main.postDelayed({ pending = false; scan() }, 300)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        leftEnd = -1; rightStart = -1
        main.post { onChange?.invoke() }
        super.onDestroy()
    }

    private fun scan() {
        try {
            val dm = resources.displayMetrics
            val sw = dm.widthPixels
            val maxBarH = (48 * dm.density).toInt()
            var left = -1
            var right = Int.MAX_VALUE
            for (w in windows) {
                if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
                val b = Rect()
                w.getBoundsInScreen(b)
                if (b.top > 0) continue   // the status bar starts at the very top of the screen
                val root = w.root ?: continue
                val found = ArrayList<Rect>()
                collect(root, found, maxBarH, sw, 0)
                for (r in found) {
                    val cx = r.centerX()
                    if (cx < sw / 2) left = maxOf(left, r.right) else right = minOf(right, r.left)
                }
            }
            val newLeft = left
            val newRight = if (right == Int.MAX_VALUE) -1 else right
            if (newLeft != leftEnd || newRight != rightStart) {
                leftEnd = newLeft
                rightStart = newRight
                onChange?.invoke()
            }
            lastUpdate = System.currentTimeMillis()
        } catch (_: Exception) {
        }
    }

    /** Collect visible, small leaf items (clock, icons) inside the top strip. */
    private fun collect(n: AccessibilityNodeInfo, out: ArrayList<Rect>, maxH: Int, sw: Int, depth: Int) {
        if (depth > 12 || out.size > 120) return
        if (n.packageName?.toString() == packageName) return   // never measure our own text
        val r = Rect()
        n.getBoundsInScreen(r)
        if (r.top >= maxH) return
        if (n.childCount == 0) {
            val labelled = !n.text.isNullOrBlank() || !n.contentDescription.isNullOrBlank()
            val small = r.width() in 1 until (sw * 0.35).toInt() && r.height() in 1..maxH
            if (n.isVisibleToUser && small && (labelled || r.width() < sw / 8)) out.add(r)
            return
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            collect(c, out, maxH, sw, depth + 1)
        }
    }
}
