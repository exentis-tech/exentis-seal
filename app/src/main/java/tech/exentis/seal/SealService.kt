package tech.exentis.seal

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * The guard. Event-driven only:
 *  - The system only sends events from YouTube / Instagram / Facebook (see seal_service.xml).
 *  - Bursts of events are collapsed into one check (debounce), so a playing video
 *    that changes its UI many times per second still costs at most ~3 checks/second,
 *    and only while that app is on screen.
 */
class SealService : AccessibilityService() {

    companion object {
        /** Read by the dashboard to show the service is alive. Memory only, no disk writes. */
        @Volatile var running = false
        @Volatile var lastPkg: String? = null
        @Volatile var lastEventAt = 0L
        @Volatile var lastResult = ""
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var overlay: SealOverlay
    private var checkScheduled = false
    private var quietUntil = 0L

    private val checkRunnable = Runnable {
        checkScheduled = false
        runCheck()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = SealOverlay(this)
        running = true
        android.widget.Toast.makeText(this, "Exentis Seal is watching", android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val p = Platform.fromPkg(e.packageName?.toString()) ?: return
        lastPkg = p.app
        lastEventAt = System.currentTimeMillis()
        if (SystemClock.uptimeMillis() < quietUntil) return
        if (!Prefs.isActive(this, p)) return
        if (checkScheduled) return
        checkScheduled = true
        val delay = if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) 60L else 280L
        handler.postDelayed(checkRunnable, delay)
    }

    private fun currentPlatformOnScreen(): Platform? {
        val root = rootInActiveWindow ?: return null
        val p = Platform.fromPkg(root.packageName?.toString()) ?: return null
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        if (Detector.isShortForm(root, p, w, h)) return p
        if (Prefs.isDebug(this)) Prefs.setLastScan(this, Detector.dump(root, w, h))
        return null
    }

    private fun runCheck() {
        val p = currentPlatformOnScreen()
        lastResult = if (p != null) "sealed ${p.app}" else "no reel on screen"
        if (p == null) return
        if (!Prefs.isActive(this, p)) return
        seal(p)
    }

    private fun seal(p: Platform) {
        quietUntil = SystemClock.uptimeMillis() + 1500L
        val today = Prefs.recordBlock(this, p)
        if (::overlay.isInitialized) overlay.show(p, today)
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        handler.postDelayed({ verify(p, 1) }, 700L)
    }

    /** Some screens need more than one "back" (e.g. a reel opened from a profile). */
    private fun verify(p: Platform, attempt: Int) {
        if (currentPlatformOnScreen() != p) return
        if (attempt < 3) {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            handler.postDelayed({ verify(p, attempt + 1) }, 600L)
        } else {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() {
        if (::overlay.isInitialized) overlay.removeNow()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        running = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.removeNow()
        super.onDestroy()
    }
}
