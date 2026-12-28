package io.github.vocalane.whatsapp

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView
import io.github.vocalane.R

/** What covers the phone's screen while a voice note is being sent. */
enum class Shield {
    OFF,
    /** Invisible and untouchable: only keeps the screen upright, so WhatsApp's buttons stay where expected. */
    UPRIGHT,
    /** Vocalane unlocked the phone: covers everything, and any touch counts as an intrusion. */
    GUARD
}

class ScreenShield(private val service: AccessibilityService, private val onTouched: () -> Unit) {
    private val windows = service.getSystemService(WindowManager::class.java)
    private var view: TextView? = null
    private var mode = Shield.OFF

    fun set(next: Shield) {
        if (next == mode) return
        view?.let { try { windows.removeView(it) } catch (_: RuntimeException) { } }
        view = null
        mode = Shield.OFF
        if (next == Shield.OFF) return
        val cover = build(next == Shield.GUARD)
        try {
            windows.addView(cover, params(next, open = false))
            view = cover
            mode = next
        } catch (error: RuntimeException) {
            SendLog.add("shield $next: $error")
        }
    }

    /** True while the guard is up. */
    val guarding get() = mode == Shield.GUARD

    /** Lets Vocalane's own simulated tap through ([open] true) for the fraction of a second it needs. */
    fun letThrough(open: Boolean) {
        val cover = view ?: return
        if (guarding) windows.updateViewLayout(cover, params(Shield.GUARD, open))
    }

    @SuppressLint("ClickableViewAccessibility") // not a control: every touch, whatever its kind, is an alarm
    private fun build(guard: Boolean) = TextView(service).apply {
        if (!guard) return@apply
        setText(R.string.shield_text)
        setTextColor(Color.WHITE)
        textSize = 22f
        gravity = Gravity.CENTER
        setPadding(80, 80, 80, 80)
        setBackgroundColor(Color.argb(235, 0, 0, 0))
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) onTouched()
            true
        }
    }

    private fun params(shield: Shield, open: Boolean): LayoutParams {
        val guard = shield == Shield.GUARD
        var flags = LayoutParams.FLAG_NOT_FOCUSABLE
        if (!guard || open) flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
        if (guard) {
            flags = flags or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        val size = if (guard) LayoutParams.MATCH_PARENT else 1
        return LayoutParams(size, size, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply {
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS.takeIf {
                android.os.Build.VERSION.SDK_INT >= 30
            } ?: LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
}
