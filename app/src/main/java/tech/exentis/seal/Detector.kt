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

    fun isShortForm(root: AccessibilityNodeInfo, p: Platform, screenHeight: Int): Boolean =
        when (p) {
            Platform.YOUTUBE -> anyVisibleId(root, p.pkg, YOUTUBE_IDS)
            Platform.INSTAGRAM -> anyVisibleId(root, p.pkg, INSTAGRAM_IDS) ||
                selectedId(root, p.pkg, "clips_tab")
            Platform.FACEBOOK -> facebookReels(root, screenHeight)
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
