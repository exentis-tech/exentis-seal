package tech.exentis.seal

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.TextView

/**
 * The "Blocked by Exentis" screen. Drawn as an accessibility overlay, so it needs
 * no extra "draw over other apps" permission. The five-piece seal spins one fifth
 * of a turn (72°) as it assembles, then the screen fades away by itself.
 */
class SealOverlay(private val ctx: Context) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private val hideRunnable = Runnable { dismiss() }

    fun show(p: Platform, todayCount: Int) {
        removeNow()
        val v = LayoutInflater.from(ctx).inflate(R.layout.overlay_seal, null)

        v.findViewById<TextView>(R.id.seal_feature).text =
            ctx.getString(R.string.overlay_feature, p.app, p.feature)
        val quotes = ctx.resources.getStringArray(R.array.seal_quotes)
        v.findViewById<TextView>(R.id.seal_quote).text = quotes[todayCount % quotes.size]
        v.findViewById<TextView>(R.id.seal_count).text =
            ctx.resources.getQuantityString(R.plurals.dodged_today, todayCount, todayCount)
        v.setOnTouchListener { _, ev ->
            if (ev.actionMasked == android.view.MotionEvent.ACTION_UP) dismiss()
            true
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        try {
            wm.addView(v, lp)
        } catch (e: Exception) {
            return
        }
        view = v

        v.alpha = 0f
        v.animate().alpha(1f).setDuration(180L).start()

        val mark = v.findViewById<View>(R.id.seal_mark)
        mark.scaleX = 0.55f
        mark.scaleY = 0.55f
        mark.rotation = -72f
        mark.animate()
            .scaleX(1f).scaleY(1f).rotation(0f)
            .setDuration(480L)
            .setInterpolator(OvershootInterpolator(1.8f))
            .start()

        handler.postDelayed(hideRunnable, SHOW_MS)
    }

    val isShowing: Boolean get() = view != null

    fun dismiss() {
        val v = view ?: return
        view = null
        handler.removeCallbacks(hideRunnable)
        v.animate().alpha(0f).setDuration(220L).withEndAction { safeRemove(v) }.start()
    }

    fun removeNow() {
        handler.removeCallbacks(hideRunnable)
        view?.let {
            it.animate().cancel()
            safeRemove(it)
        }
        view = null
    }

    private fun safeRemove(v: View) {
        try {
            wm.removeView(v)
        } catch (e: Exception) {
        }
    }

    companion object {
        /** How long the "Blocked by Exentis" screen stays unless tapped. */
        const val SHOW_MS = 6000L
    }
}
