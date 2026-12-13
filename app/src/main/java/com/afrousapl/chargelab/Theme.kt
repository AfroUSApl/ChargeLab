package com.afrousapl.chargelab

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController

/** Applies Dark (AMOLED) / Light palettes and optional Material You (wallpaper) accents. */
object AppTheme {

    fun isLight(ctx: Context, prefs: Prefs): Boolean = when (prefs.themeMode) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
            Configuration.UI_MODE_NIGHT_YES
    }

    fun apply(ctx: Context, prefs: Prefs) {
        val light = isLight(ctx, prefs)
        Pal.light = light
        if (light) {
            Pal.BG = 0xFFF4F5F7.toInt()
            Pal.CARD = 0xFFFFFFFF.toInt()
            Pal.STROKE = 0xFFE2E4E9.toInt()
            Pal.TRACK = 0xFFE7E9ED.toInt()
            Pal.TEXT = 0xFF15161A.toInt()
            Pal.MUTED = 0xFF5B6170.toInt()
            Pal.DIM = 0xFF8A8F9A.toInt()
            Pal.GREEN = 0xFF0FA968.toInt()
            Pal.GREEN_DARK = 0xFFDDF5EA.toInt()
            Pal.ON_ACCENT = 0xFFFFFFFF.toInt()
            Pal.BLUE = 0xFF1A8FD8.toInt()
            Pal.AMBER = 0xFFD98A00.toInt()
            Pal.AMBER_BG = 0xFFFFF0D6.toInt()
            Pal.RED = 0xFFE5484D.toInt()
            Pal.PURPLE = 0xFF7C5CE0.toInt()
            Pal.GRID = 0xFFEDEFF2.toInt()
            Pal.CHIP = 0xFFEDEEF2.toInt()
            Pal.DIVIDER = 0xFFEDEEF2.toInt()
            Pal.INNER = 0xFFEFF0F3.toInt()
            Pal.TIP = 0xF2FFFFFF.toInt()
            Pal.CURSOR = 0xFFB0B4BC.toInt()
            Pal.SWITCH_OFF = 0xFFD5D8DE.toInt()
            Pal.THUMB_OFF = 0xFFFFFFFF.toInt()
            Pal.GRAY_SERIES = 0xFF7D8390.toInt()
        } else {
            Pal.BG = 0xFF000000.toInt()
            Pal.CARD = 0xFF121216.toInt()
            Pal.STROKE = 0xFF1F1F26.toInt()
            Pal.TRACK = 0xFF1A1A20.toInt()
            Pal.TEXT = 0xFFE8E8EE.toInt()
            Pal.MUTED = 0xFF9AA0AA.toInt()
            Pal.DIM = 0xFF6E6E7C.toInt()
            Pal.GREEN = 0xFF3DDC97.toInt()
            Pal.GREEN_DARK = 0xFF0F2A1F.toInt()
            Pal.ON_ACCENT = 0xFF04150E.toInt()
            Pal.BLUE = 0xFF2BB3FF.toInt()
            Pal.AMBER = 0xFFFFB547.toInt()
            Pal.AMBER_BG = 0xFF2A2010.toInt()
            Pal.RED = 0xFFFF5D5D.toInt()
            Pal.PURPLE = 0xFFB18CFF.toInt()
            Pal.GRID = 0xFF1D1D24.toInt()
            Pal.CHIP = 0xFF1C1C22.toInt()
            Pal.DIVIDER = 0xFF1C1C22.toInt()
            Pal.INNER = 0xFF16161C.toInt()
            Pal.TIP = 0xF01C1C22.toInt()
            Pal.CURSOR = 0xFF555560.toInt()
            Pal.SWITCH_OFF = 0xFF2A2A32.toInt()
            Pal.THUMB_OFF = 0xFF8A8A96.toInt()
            Pal.GRAY_SERIES = 0xFFB8BCC6.toInt()
        }
        if (prefs.dynamicColor && Build.VERSION.SDK_INT >= 31) {
            try {
                val r = ctx.resources
                fun c(id: Int) = r.getColor(id, ctx.theme)
                if (light) {
                    Pal.GREEN = c(android.R.color.system_accent1_600)
                    Pal.GREEN_DARK = c(android.R.color.system_accent1_100)
                    Pal.ON_ACCENT = c(android.R.color.system_accent1_0)
                    Pal.BLUE = c(android.R.color.system_accent3_600)
                    Pal.BG = c(android.R.color.system_neutral1_50)
                    Pal.CHIP = c(android.R.color.system_neutral2_100)
                } else {
                    Pal.GREEN = c(android.R.color.system_accent1_300)
                    Pal.GREEN_DARK = c(android.R.color.system_accent1_800)
                    Pal.ON_ACCENT = c(android.R.color.system_accent1_900)
                    Pal.BLUE = c(android.R.color.system_accent3_300)
                    Pal.CHIP = c(android.R.color.system_neutral2_800)
                }
            } catch (_: Exception) {
            }
        }
    }

    /** Edge-to-edge (forced on Android 15+): pad the root by the system bars and set bar icon colours. */
    fun setupWindow(a: Activity, root: View) {
        a.window.setBackgroundDrawable(ColorDrawable(Pal.BG))
        // Same edge-to-edge behaviour on every Android version (forced by the system on 15+).
        if (Build.VERSION.SDK_INT >= 30) {
            a.window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            a.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left, b.top, b.right, b.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
            }
            insets
        }
        if (Build.VERSION.SDK_INT >= 30) {
            val flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            a.window.insetsController?.setSystemBarsAppearance(if (Pal.light) flags else 0, flags)
        } else {
            @Suppress("DEPRECATION")
            a.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                (if (Pal.light) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        }
        @Suppress("DEPRECATION")
        run {
            a.window.statusBarColor = android.graphics.Color.TRANSPARENT
            a.window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }
        root.requestApplyInsets()
    }
}
