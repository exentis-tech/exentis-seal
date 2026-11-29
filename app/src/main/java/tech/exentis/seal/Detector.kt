package tech.exentis.seal

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Decides whether the screen currently shows a short-video player.
 *
 * YouTube and Instagram are matched by internal view IDs. A view-ID lookup is
 * done natively by the system (no walking the whole tree in Kotlin), so it is cheap,
 * and it works in every app language.
 *
 * Facebook obfuscates its IDs, so it is matched by the "Reels" label at the top of
 * the screen or a selected "Reels" tab (works when Facebook is in English/French).
 *
 * If an app update renames its views, add the new ID to the lists below.
 */
object Detector {

    private val YOUTUBE_IDS = listOf(
        "reel_recycler",
        "reel_player_page_container",
        "reel_watch_player",
        "reel_watch_fragment_root",
        "shorts_container"
    )

    private val INSTAGRAM_IDS = listOf(
        "clips_viewer_view_pager",
        "clips_viewer_container",
        "clips_video_container",
        "root_clips_layout"
    )

    fun isShortForm(root: AccessibilityNodeInfo, p: Platform, screenW: Int, screenH: Int): Boolean =
        when (p) {
            Platform.YOUTUBE -> anyVisibleId(root, p.pkg, YOUTUBE_IDS) ||
                bigKeywordView(root, listOf("reel", "shorts"), screenW, screenH)
            Platform.INSTAGRAM -> anyVisibleId(root, p.pkg, INSTAGRAM_IDS) ||
                selectedId(root, p.pkg, "clips_tab") ||
                bigKeywordView(root, listOf("clips"), screenW, screenH)
            Platform.FACEBOOK -> facebookReels(root, screenH)
        }

    /**
     * Fallback that survives app updates: a short-video player is a near full-screen view
     * whose internal ID contains "reel"/"shorts"/"clips". Small shelf items on the
     * home feed are far smaller than 60% of the screen, so they never match.
     */
    private fun bigKeywordView(root: AccessibilityNodeInfo, kws: List<String>, w: Int, h: Int): Boolean {
        val r = Rect()
        var visited = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int): Boolean {
            if (n == null || visited > 2500 || depth > 40) return false
            visited++
            val id = n.viewIdResourceName
            if (id != null && n.isVisibleToUser && kws.any { id.contains(it, ignoreCase = true) }) {
                n.getBoundsInScreen(r)
                if (r.height() >= h * 0.6f && r.width() >= w * 0.9f) return true
            }
            for (i in 0 until n.childCount) {
                if (walk(n.getChild(i), depth + 1)) return true
            }
            return false
        }
        return walk(root, 0)
    }

    /** Diagnostics: lists the biggest visible views (ID + size) so detection can be tuned. */
    fun dump(root: AccessibilityNodeInfo, w: Int, h: Int): String {
        val out = ArrayList<String>()
        val r = Rect()
        var visited = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || visited > 2500 || depth > 40) return
            visited++
            val id = n.viewIdResourceName
            if (id != null && n.isVisibleToUser) {
                n.getBoundsInScreen(r)
                if (r.height() >= h * 0.3f && r.width() >= w * 0.5f) {
                    out.add("${id.substringAfter(":id/")}  ${r.width()}x${r.height()}")
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return "${root.packageName}  screen ${w}x$h\n" + out.distinct().take(40).joinToString("\n")
    }

    private fun anyVisibleId(root: AccessibilityNodeInfo, pkg: String, ids: List<String>): Boolean {
        for (id in ids) {
            val hits = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")
            if (hits.any { it.isVisibleToUser }) return true
        }
        return false
    }

    private fun selectedId(root: AccessibilityNodeInfo, pkg: String, id: String): Boolean =
        root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any { it.isVisibleToUser && it.isSelected }

    private fun facebookReels(root: AccessibilityNodeInfo, screenHeight: Int): Boolean {
        val hits = root.findAccessibilityNodeInfosByText("Reels")
        if (hits.isEmpty()) return false
        val bounds = Rect()
        val topZone = (screenHeight * 0.16f).toInt()
        for (n in hits) {
            if (!n.isVisibleToUser) continue
            val label = (n.contentDescription ?: n.text ?: "").toString().trim()
            // Navigation tab, e.g. "Reels, tab 2 of 6": only block when it's the selected tab.
            if (label.startsWith("Reels", ignoreCase = true) && label.contains("tab", ignoreCase = true)) {
                if (n.isSelected) return true
                continue
            }
            // Full-screen reel viewer shows a plain "Reels" header at the very top.
            if (label.equals("Reels", ignoreCase = true)) {
                n.getBoundsInScreen(bounds)
                if (bounds.top in 0..topZone) return true
            }
        }
        return false
    }
}
