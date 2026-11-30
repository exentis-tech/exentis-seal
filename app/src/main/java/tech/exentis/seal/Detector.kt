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
        "shorts_container",
        "reel_player_overlay_container",
        "reel_player_underlay",
        "shorts_player",
        "reel_dyn_remix",
        "reel_like_button",
        "reel_dislike_button",
        "reel_comment_button",
        "reel_player_page_view_pager"
    )

    private val INSTAGRAM_IDS = listOf(
        "clips_viewer_view_pager",
        "clips_viewer_container",
        "clips_video_container",
        "root_clips_layout",
        "clips_viewer_fragment",
        "clips_single_media_component",
        "clips_ufi_component",
        "clips_media_component"
    )

    fun isShortForm(root: AccessibilityNodeInfo, p: Platform, screenW: Int, screenH: Int): Boolean =
        when (p) {
            // Real Shorts player views fill most of the screen. Leftovers YouTube keeps on
            // Home (like reel_time_bar) are excluded, and a size check filters stale ones.
            Platform.YOUTUBE -> anyVisibleId(root, pkgOf(root, p), YOUTUBE_IDS, minH = screenH * 0.5f) ||
                selectedLabel(root, "Shorts", screenH) ||
                bigKeywordView(root, listOf("reel_watch", "reel_player", "reel_recycler", "shorts"), screenW, screenH)
            Platform.INSTAGRAM -> anyVisibleId(root, pkgOf(root, p), INSTAGRAM_IDS) ||
                selectedId(root, pkgOf(root, p), "clips_tab") ||
                selectedLabel(root, "Reels", screenH) ||
                bigKeywordView(root, listOf("clips"), screenW, screenH)
            Platform.FACEBOOK -> facebookReels(root, screenH) ||
                rightRail(root, FB_RAIL, screenW, screenH)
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
            if (n == null || visited > 5000 || depth > 40) return false
            visited++
            val id = n.viewIdResourceName
            if (id != null && n.isVisibleToUser && kws.any { id.contains(it, ignoreCase = true) } &&
                !id.contains("time_bar") && !id.contains("progress")
            ) {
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

    private fun pkgOf(root: AccessibilityNodeInfo, p: Platform) = root.packageName?.toString() ?: p.pkg

    private fun anyVisibleId(root: AccessibilityNodeInfo, pkg: String, ids: List<String>, minH: Float = 0f): Boolean {
        val r = Rect()
        for (id in ids) {
            for (n in root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")) {
                if (!n.isVisibleToUser) continue
                if (minH <= 0f) return true
                n.getBoundsInScreen(r)
                if (r.height() >= minH && r.top >= 0) return true
            }
        }
        return false
    }

    private fun selectedId(root: AccessibilityNodeInfo, pkg: String, id: String): Boolean =
        root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any { it.isVisibleToUser && it.isSelected }

    // Button labels in the vertical action column on the right of a full-screen short video.
    private val YT_RAIL = listOf(listOf("islike", "aime pas"), listOf("omment"), listOf("Share", "Partager"), listOf("Remix"), listOf("like this video", "J'aime cette vidéo"))
    private val FB_RAIL = listOf(listOf("Like", "J'aime", "React"), listOf("omment"), listOf("Share", "Partager"), listOf("Send", "Envoyer"))

    /**
     * Works without any internal view name: short-video players (Shorts, Reels) stack
     * Like / Comment / Share as a column on the right edge, while normal videos and posts
     * put them in a horizontal row. If at least 2 of these buttons sit on the far right
     * in the lower part of the screen, it's a short-video player.
     */
    private fun rightRail(root: AccessibilityNodeInfo, groups: List<List<String>>, w: Int, h: Int): Boolean {
        val r = Rect()
        val found = BooleanArray(groups.size)
        var visited = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || visited > 5000 || depth > 45) return
            visited++
            val label = (n.contentDescription ?: n.text)?.toString()
            if (label != null && n.isVisibleToUser) {
                n.getBoundsInScreen(r)
                if (r.centerX() > w * 0.8f && r.centerY() > h * 0.35f && r.centerY() < h * 0.97f) {
                    groups.forEachIndexed { gi, words ->
                        if (!found[gi] && words.any { label.contains(it, ignoreCase = true) }) found[gi] = true
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        return found.count { it } >= 2
    }

    /**
     * Facebook's "Reels" row inside the home feed. Returns the row's close (X) button,
     * found as the right-most clickable element on the same line as the "Reels" header.
     */
    fun facebookFeedRowClose(root: AccessibilityNodeInfo, w: Int, h: Int): AccessibilityNodeInfo? {
        val hr = Rect()
        val r = Rect()
        for (n in root.findAccessibilityNodeInfosByText("Reels")) {
            if (!n.isVisibleToUser || n.isSelected) continue
            val label = (n.text ?: n.contentDescription ?: "").toString().trim()
            if (!label.equals("Reels", true)) continue
            n.getBoundsInScreen(hr)
            if (hr.top < h * 0.08f || hr.bottom > h * 0.85f || hr.left > w * 0.4f) continue
            var anc: AccessibilityNodeInfo? = n.parent
            var best: AccessibilityNodeInfo? = null
            var bestRight = -1
            var level = 0
            while (anc != null && level < 4 && best == null) {
                val stack = ArrayDeque<AccessibilityNodeInfo>()
                stack.add(anc)
                var seen = 0
                while (stack.isNotEmpty() && seen < 300) {
                    val c = stack.removeLast(); seen++
                    c.getBoundsInScreen(r)
                    if (c.isClickable && c.isVisibleToUser && r.left > w * 0.82f &&
                        r.centerY() in hr.top - hr.height()..hr.bottom + hr.height() &&
                        r.right > bestRight
                    ) { best = c; bestRight = r.right }
                    for (i in 0 until c.childCount) c.getChild(i)?.let { stack.add(it) }
                }
                anc = anc.parent; level++
            }
            if (best != null) return best
        }
        return null
    }

    /**
     * YouTube keeps hidden Shorts views (e.g. a full-screen reel_time_bar) loaded even on
     * the Home screen. If the bottom bar shows Home / Subscriptions / You as the selected
     * tab, the user is not in a Short, whatever those leftover views say.
     */
    private fun youtubeOtherTabSelected(root: AccessibilityNodeInfo, h: Int): Boolean {
        val r = Rect()
        for (word in listOf("Home", "Subscriptions", "You", "Accueil", "Abonnements", "Vous")) {
            for (n in root.findAccessibilityNodeInfosByText(word)) {
                if (!n.isVisibleToUser || !n.isSelected) continue
                val label = (n.contentDescription ?: n.text ?: "").toString().trim()
                if (!label.startsWith(word, ignoreCase = true)) continue
                n.getBoundsInScreen(r)
                if (r.top >= h * 0.8f) return true
            }
        }
        return false
    }

    /** A bottom navigation tab with this label that is currently selected. */
    private fun selectedLabel(root: AccessibilityNodeInfo, label: String, h: Int): Boolean {
        val r = Rect()
        for (n in root.findAccessibilityNodeInfosByText(label)) {
            if (!n.isVisibleToUser) continue
            n.getBoundsInScreen(r)
            if (r.top < h * 0.8f) continue
            if (n.isSelected || n.parent?.isSelected == true) return true
        }
        return false
    }

    /**
     * A reel posted inside the Facebook feed (big autoplaying "Reel" box). Returns the
     * "Hide post" button of that post: the closest one above the reel.
     */
    fun facebookFeedReelHide(root: AccessibilityNodeInfo, w: Int, h: Int): AccessibilityNodeInfo? {
        val r = Rect()
        val reels = ArrayList<Rect>()
        val hides = ArrayList<Pair<AccessibilityNodeInfo, Rect>>()
        var visited = 0
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || visited > 5000 || depth > 45) return
            visited++
            if (n.isVisibleToUser) {
                val l = (n.contentDescription ?: n.text)?.toString()?.trim() ?: ""
                if (l.equals("Reel", true)) {
                    n.getBoundsInScreen(r)
                    if (r.width() >= w * 0.9f && r.height() >= h * 0.35f) reels.add(Rect(r))
                } else if (l.equals("Hide post", true) || l.equals("Masquer la publication", true)) {
                    n.getBoundsInScreen(r)
                    hides.add(n to Rect(r))
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        walk(root, 0)
        for (reel in reels) {
            // Only act once a good part of the reel is on screen (it's what autoplays).
            val shown = minOf(reel.bottom, h) - maxOf(reel.top, 0)
            if (shown < h * 0.3f) continue
            val hide = hides.filter { it.second.bottom <= reel.top + 10 && reel.top - it.second.top < h * 0.6f }
                .maxByOrNull { it.second.top } ?: continue
            return hide.first
        }
        return null
    }

    /** True if this node (or a parent) is a tab item such as "Reels, 3 of 4". */
    private fun inTabRow(n: AccessibilityNodeInfo): Boolean {
        val pattern = Regex("\\d+ of \\d+")
        var c: AccessibilityNodeInfo? = n
        var hops = 0
        while (c != null && hops < 3) {
            val l = (c.contentDescription ?: c.text)?.toString() ?: ""
            if (pattern.containsMatchIn(l)) return true
            c = c.parent; hops++
        }
        return false
    }

    /** Facebook's bottom bar shows a selected tab other than Reels (e.g. "Profile, tab 6 of 6"). */
    private fun facebookOtherTabSelected(root: AccessibilityNodeInfo, h: Int): Boolean {
        val r = Rect()
        for (n in root.findAccessibilityNodeInfosByText(", tab ")) {
            if (!n.isVisibleToUser || !n.isSelected) continue
            val l = (n.contentDescription ?: n.text ?: "").toString()
            if (l.startsWith("Reels", true)) continue
            n.getBoundsInScreen(r)
            if (r.top >= h * 0.75f) return true
        }
        return false
    }

    private fun facebookReels(root: AccessibilityNodeInfo, screenHeight: Int): Boolean {
        val hits = root.findAccessibilityNodeInfosByText("Reel")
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
            // Reel viewer labels like "Reel by ...", "Reels player", "Create reel" button on top.
            // Only when it fills the screen, so reel thumbnails in the feed don't trigger it.
            if (label.startsWith("Reel by", true) || label.contains("reels player", true) ||
                label.contains("reel viewer", true)) {
                n.getBoundsInScreen(bounds)
                if (bounds.height() >= screenHeight * 0.6f) return true
            }
            // Full-screen reel viewer shows a plain "Reels" header at the very top.
            // Not when it's an item of a tab row (profile: "All / Photos / Reels, 3 of 4"),
            // and not while another bottom tab (Home, Profile...) is the selected one.
            if (label.equals("Reels", ignoreCase = true)) {
                n.getBoundsInScreen(bounds)
                if (bounds.top !in 0..topZone) continue
                if (inTabRow(n)) continue
                if (facebookOtherTabSelected(root, screenHeight)) continue
                return true
            }
        }
        return false
    }
}
