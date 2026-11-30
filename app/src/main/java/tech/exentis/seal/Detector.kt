package tech.exentis.seal

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Decides whether the foreground screen is a short-video player.
 *
 * Precision first: each app is matched by ONE specific signal that only exists inside its
 * short-video player, never by loose words like "Reels"/"Shorts" (those also appear on
 * profiles, channel pages and menus). A match also needs real on-screen size, because apps
 * keep old player views alive in the background.
 *
 *  - YouTube:   the Shorts player page view.
 *  - Instagram: the Reels viewer pager.
 *  - Facebook:  the Reels bottom tab when it is the selected tab, or the full-screen reel
 *               viewer structure (a full-screen scrolling list holding a full-screen video).
 */
object Detector {

    private const val MIN_PLAYER_HEIGHT = 0.6f

    private val YOUTUBE_PLAYER_IDS = listOf("reel_player_page_container", "reel_watch_player")
    private val INSTAGRAM_PLAYER_IDS = listOf("clips_viewer_view_pager")

    fun isShortForm(root: AccessibilityNodeInfo, p: Platform, w: Int, h: Int): Boolean {
        val pkg = root.packageName?.toString() ?: return false
        if (Platform.fromPkg(pkg) != p) return false
        return when (p) {
            Platform.YOUTUBE -> playerView(root, pkg, YOUTUBE_PLAYER_IDS, w, h)
            Platform.INSTAGRAM -> playerView(root, pkg, INSTAGRAM_PLAYER_IDS, w, h)
            Platform.FACEBOOK -> facebookReelsTabSelected(root, h) || facebookReelViewer(root, w, h)
        }
    }

    /** A known player view that is visible and fills most of the screen. */
    private fun playerView(root: AccessibilityNodeInfo, pkg: String, ids: List<String>, w: Int, h: Int): Boolean {
        val r = Rect()
        for (id in ids) {
            for (n in root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(r)
                if (r.top >= 0 && r.width() >= w * 0.9f && r.height() >= h * MIN_PLAYER_HEIGHT) return true
            }
        }
        return false
    }

    /** Facebook's bottom navigation "Reels, tab 2 of 6" is the selected tab. */
    private fun facebookReelsTabSelected(root: AccessibilityNodeInfo, h: Int): Boolean {
        val r = Rect()
        for (n in root.findAccessibilityNodeInfosByText("Reels,")) {
            if (!n.isVisibleToUser || !n.isSelected) continue
            val label = (n.contentDescription ?: n.text ?: "").toString()
            if (!label.startsWith("Reels,", ignoreCase = true) || !label.contains("tab", ignoreCase = true)) continue
            n.getBoundsInScreen(r)
            if (r.top >= h * 0.75f) return true
        }
        return false
    }

    /**
     * Facebook's full-screen reel viewer, however it was opened (feed, profile, link):
     * a scrollable list filling the screen that contains a long-clickable item filling the
     * screen that contains a video surface filling the screen. Feed videos, photos and
     * profile grids never fill the screen this way. Works in any app language.
     */
    private fun facebookReelViewer(root: AccessibilityNodeInfo, w: Int, h: Int): Boolean {
        val r = Rect()
        fun big(n: AccessibilityNodeInfo): Boolean {
            if (!n.isVisibleToUser) return false
            n.getBoundsInScreen(r)
            return r.width() >= w * 0.9f && r.height() >= h * 0.75f
        }
        fun isClass(n: AccessibilityNodeInfo, name: String) = n.className?.toString() == name

        fun findBelow(start: AccessibilityNodeInfo, maxDepth: Int, match: (AccessibilityNodeInfo) -> Boolean): Boolean {
            val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
            for (i in 0 until start.childCount) start.getChild(i)?.let { stack.add(it to 1) }
            var seen = 0
            while (stack.isNotEmpty() && seen < 400) {
                val (n, d) = stack.removeLast(); seen++
                if (match(n)) return true
                if (d < maxDepth) for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it to d + 1) }
            }
            return false
        }

        // Only big nodes can contain the viewer, so the walk skips small subtrees early.
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 600) {
            val n = stack.removeLast(); visited++
            if (!big(n)) continue
            if (n.isScrollable && isClass(n, "androidx.recyclerview.widget.RecyclerView")) {
                val hit = findBelow(n, 6) { item ->
                    item.isLongClickable && isClass(item, "android.widget.Button") && big(item) &&
                        findBelow(item, 8) { v -> isClass(v, "android.view.SurfaceView") && big(v) }
                }
                if (hit) return true
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        return false
    }

    /** Diagnostics: lists big views (ID + size) and labels in the top/bottom bars. */
    fun dump(root: AccessibilityNodeInfo, w: Int, h: Int, full: Boolean = false): String {
        val out = ArrayList<String>()
        val r = Rect()
        var visited = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || visited > 5000 || depth > 40) return
            visited++
            if (n.isVisibleToUser) {
                n.getBoundsInScreen(r)
                val id = n.viewIdResourceName?.substringAfter(":id/")
                val label = (n.contentDescription ?: n.text)?.toString()?.replace("\n", " ")?.take(40)
                val big = r.height() >= h * 0.3f && r.width() >= w * 0.5f
                val bar = r.top < h * 0.2f || r.top > h * 0.85f
                if ((id != null && (big || full)) || (label != null && label.isNotBlank())) {
                    val sel = if (n.isSelected) " [SEL]" else ""
                    out.add("${id ?: "-"} | ${label ?: ""} | ${r.width()}x${r.height()}@${r.top}$sel")
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return "${root.packageName} screen ${w}x$h\n" + out.distinct().take(if (full) 220 else 90).joinToString("\n")
    }
}
