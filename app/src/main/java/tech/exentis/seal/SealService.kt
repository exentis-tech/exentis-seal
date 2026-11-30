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
        @Volatile var instance: SealService? = null
        /** Diagnostics only: apps that opened a window recently (memory only). */
        val seenApps = java.util.LinkedHashSet<String>()
        /** Diagnostics capture: the next screen of a supported app after this time gets recorded in full. */
        @Volatile var captureAt = 0L

        fun refreshFilter() {
            instance?.applyFilter()
        }
    }

    /**
     * Normal mode: Android only sends events from the supported apps (battery saver).
     * Diagnostics mode: listen to every app so we can see YouTube's real package name.
     */
    fun applyFilter() {
        val info = serviceInfo ?: return
        info.packageNames = if (Prefs.isDebug(this)) null else Platform.allPkgs
        serviceInfo = info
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
        instance = this
        applyFilter()
        android.widget.Toast.makeText(this, "Exentis Seal is watching", android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkgName = e.packageName?.toString()
        if (pkgName != null && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && Prefs.isDebug(this)) {
            synchronized(seenApps) {
                seenApps.remove(pkgName); seenApps.add(pkgName)
                while (seenApps.size > 12) seenApps.remove(seenApps.first())
            }
        }
        val p = Platform.fromPkg(pkgName) ?: return
        if (captureAt in 1..System.currentTimeMillis()) {
            captureAt = 0L
            handler.postDelayed({ capture() }, 400L)
        }
        lastPkg = p.app
        lastEventAt = System.currentTimeMillis()
        if (SystemClock.uptimeMillis() < quietUntil) return
        if (::overlay.isInitialized && overlay.isShowing) return
        if (!Prefs.isActive(this, p)) return
        if (checkScheduled) return
        checkScheduled = true
        val delay = if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) 60L else 280L
        handler.postDelayed(checkRunnable, delay)
    }

    /** Roots of the supported app's windows: the active one first, then any other app window. */
    private fun candidateRoots(): List<android.view.accessibility.AccessibilityNodeInfo> {
        val out = ArrayList<android.view.accessibility.AccessibilityNodeInfo>()
        rootInActiveWindow?.let { out.add(it) }
        try {
            for (w in windows) {
                if (w.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val r = w.root ?: continue
                if (Platform.fromPkg(r.packageName?.toString()) != null && out.none { it == r }) out.add(r)
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun currentPlatformOnScreen(): Platform? {
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        var dumpRoot: android.view.accessibility.AccessibilityNodeInfo? = null
        for (root in candidateRoots()) {
            val p = Platform.fromPkg(root.packageName?.toString()) ?: continue
            if (Detector.isShortForm(root, p, w, h)) return p
            if (dumpRoot == null) dumpRoot = root
        }
        if (dumpRoot != null && Prefs.isDebug(this)) Prefs.setLastScan(this, Detector.dump(dumpRoot, w, h))
        return null
    }

    private fun capture() {
        val dm = resources.displayMetrics
        val roots = candidateRoots()
        val text = roots.joinToString("\n\n=== window ===\n") { Detector.dump(it, dm.widthPixels, dm.heightPixels, full = true) }
        val detected = currentPlatformOnScreen()
        Prefs.setCapture(this, "CAPTURE (${roots.size} windows) · detected: ${detected?.app ?: "nothing"}\n" + text)
        android.widget.Toast.makeText(this, "Exentis captured this screen", android.widget.Toast.LENGTH_SHORT).show()
    }

    /** Stops the video: sends "pause" to the playing app and takes audio focus from it. */
    private fun stopPlayback() {
        try {
            val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
            val t = SystemClock.uptimeMillis()
            for (a in intArrayOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) {
                am.dispatchMediaKeyEvent(android.view.KeyEvent(t, t, a, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
            }
            val req = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                ).build()
            am.requestAudioFocus(req)
            // Release it after a moment: the other app treats it as a permanent loss and stays paused.
            handler.postDelayed({ am.abandonAudioFocusRequest(req) }, 1500L)
        } catch (e: Exception) {
        }
    }

    private var lastRowClose = 0L

    /** Taps the X on Facebook's in-feed Reels row so Facebook hides it. */
    private fun closeFacebookRow(): Boolean {
        val root = rootInActiveWindow ?: return false
        if (Platform.fromPkg(root.packageName?.toString()) != Platform.FACEBOOK) return false
        if (!Prefs.isActive(this, Platform.FACEBOOK)) return false
        val now = SystemClock.uptimeMillis()
        if (now - lastRowClose < 1500L) return false
        val dm = resources.displayMetrics
        Detector.facebookFeedRowClose(root, dm.widthPixels, dm.heightPixels)?.let { x ->
            if (click(x)) {
                lastRowClose = now
                Prefs.recordBlock(this, Platform.FACEBOOK)
                lastResult = "hid Facebook Reels row"
                android.widget.Toast.makeText(this, "Reels row sealed by Exentis", android.widget.Toast.LENGTH_SHORT).show()
                return true
            }
        }
        Detector.facebookFeedReelHide(root, dm.widthPixels, dm.heightPixels)?.let { x ->
            if (click(x)) {
                lastRowClose = now
                stopPlayback()
                Prefs.recordBlock(this, Platform.FACEBOOK)
                lastResult = "hid a reel post in the feed"
                android.widget.Toast.makeText(this, "Reel post hidden by Exentis", android.widget.Toast.LENGTH_SHORT).show()
                return true
            }
        }
        return false
    }

    /** Clicks the node or its nearest clickable parent. */
    private fun click(n: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        var c: android.view.accessibility.AccessibilityNodeInfo? = n
        var hops = 0
        while (c != null && !c.isClickable && hops < 3) { c = c.parent; hops++ }
        return c != null && c.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun runCheck() {
        val p = currentPlatformOnScreen()
        lastResult = if (p != null) "sealed ${p.app}" else "no reel on screen"
        if (p == null) {
            closeFacebookRow()
            return
        }
        if (!Prefs.isActive(this, p)) return
        seal(p)
    }

    private var lastSealAt = 0L
    private var lastSealPlatform: Platform? = null

    private fun seal(p: Platform) {
        val now = SystemClock.uptimeMillis()
        quietUntil = now + 2000L
        val today = Prefs.recordBlock(this, p)
        if (::overlay.isInitialized) overlay.show(p, today)
        stopPlayback()
        performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        handler.postDelayed({ verify(p, 1) }, 1300L)
    }

    /**
     * Checks once the exit animation is over. If the reel is still there (e.g. it was
     * opened from a profile), go to the app's own Home tab instead of pressing back
     * again, so the app itself never gets closed.
     */
    private fun verify(p: Platform, attempt: Int) {
        if (currentPlatformOnScreen() != p) return
        stopPlayback()
        if (tapHomeTab()) return
        if (attempt < 2) {
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            handler.postDelayed({ verify(p, attempt + 1) }, 1300L)
        }
    }

    /** Taps the "Home" item of the app's bottom navigation bar, if there is one. */
    private fun tapHomeTab(): Boolean {
        val root = rootInActiveWindow ?: return false
        val h = resources.displayMetrics.heightPixels
        val r = android.graphics.Rect()
        for (word in listOf("Home", "Accueil")) {
            for (n in root.findAccessibilityNodeInfosByText(word)) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(r)
                if (r.top < h * 0.8f) continue
                var c: android.view.accessibility.AccessibilityNodeInfo? = n
                var hops = 0
                while (c != null && !c.isClickable && hops < 3) { c = c.parent; hops++ }
                if (c != null && c.isClickable &&
                    c.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
        }
        return false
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
        instance = null
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.removeNow()
        super.onDestroy()
    }
}
