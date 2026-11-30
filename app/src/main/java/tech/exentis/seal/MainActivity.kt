package tech.exentis.seal

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000L)
        }
    }

    private lateinit var statusDot: View
    private lateinit var statusTitle: TextView
    private lateinit var statusSub: TextView
    private lateinit var btnEnable: TextView
    private lateinit var btnResume: TextView
    private lateinit var statToday: TextView
    private lateinit var statSaved: TextView
    private lateinit var statTotal: TextView
    private lateinit var pauseNote: TextView

    private val counters = mutableMapOf<Platform, TextView>()
    private var logoTaps = 0
    private lateinit var diagCard: View
    private lateinit var diagText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusDot = findViewById(R.id.status_dot)
        statusTitle = findViewById(R.id.status_title)
        statusSub = findViewById(R.id.status_sub)
        btnEnable = findViewById(R.id.btn_enable)
        btnResume = findViewById(R.id.btn_resume)
        statToday = findViewById(R.id.stat_today)
        statSaved = findViewById(R.id.stat_saved)
        statTotal = findViewById(R.id.stat_total)
        pauseNote = findViewById(R.id.pause_note)

        diagCard = findViewById(R.id.diag_card)
        diagText = findViewById(R.id.diag_text)
        findViewById<View>(R.id.logo).setOnClickListener {
            logoTaps++
            if (logoTaps >= 5) {
                logoTaps = 0
                val on = !Prefs.isDebug(this)
                Prefs.setDebug(this, on)
                SealService.refreshFilter()
                Toast.makeText(this, if (on) "Diagnostics on" else "Diagnostics off", Toast.LENGTH_SHORT).show()
                refresh()
            }
        }
        findViewById<View>(R.id.diag_capture).setOnClickListener {
            Prefs.setCapture(this, "")
            SealService.captureAt = System.currentTimeMillis() + 6000L
            Toast.makeText(this, "Now open a YouTube Short", Toast.LENGTH_LONG).show()
        }
        findViewById<View>(R.id.diag_copy).setOnClickListener {
            val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("seal", diagText.text))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }

        bindPlatform(Platform.YOUTUBE, R.id.switch_yt, R.id.count_yt)
        bindPlatform(Platform.INSTAGRAM, R.id.switch_ig, R.id.count_ig)
        bindPlatform(Platform.FACEBOOK, R.id.switch_fb, R.id.count_fb)

        bindHold(R.id.chip_5, 5)
        bindHold(R.id.chip_15, 15)
        bindHold(R.id.chip_30, 30)
        bindHold(R.id.chip_60, 60)

        btnEnable.setOnClickListener { showDisclosure() }
        btnResume.setOnClickListener {
            Prefs.resume(this)
            Toast.makeText(this, R.string.toast_resumed, Toast.LENGTH_SHORT).show()
            refresh()
        }
        findViewById<View>(R.id.link_site).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.site_url))))
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun bindPlatform(p: Platform, switchId: Int, countId: Int) {
        val s = findViewById<Switch>(switchId)
        s.isChecked = Prefs.isEnabled(this, p)
        s.setOnCheckedChangeListener { _, on ->
            Prefs.setEnabled(this, p, on)
            refresh()
        }
        counters[p] = findViewById(countId)
    }

    /**
     * Pausing needs a 1.5 s press-and-hold: a small speed bump that stops
     * "just one quick reel" from being a single thoughtless tap.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun bindHold(id: Int, minutes: Int) {
        val chip = findViewById<TextView>(id)
        val label = chip.text
        var pending: Runnable? = null
        chip.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    chip.setText(R.string.hold)
                    v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(HOLD_MS).start()
                    val r = Runnable {
                        pending = null
                        Prefs.pause(this, minutes)
                        chip.text = label
                        v.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
                        Toast.makeText(this, getString(R.string.toast_paused, minutes), Toast.LENGTH_SHORT).show()
                        refresh()
                    }
                    pending = r
                    handler.postDelayed(r, HOLD_MS)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pending?.let { handler.removeCallbacks(it) }
                    if (pending != null) {
                        Toast.makeText(this, R.string.toast_hold, Toast.LENGTH_SHORT).show()
                    }
                    pending = null
                    chip.text = label
                    v.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
                    true
                }
                else -> true
            }
        }
    }

    private fun refresh() {
        val serviceOn = isServiceEnabled()
        val paused = Prefs.isPaused(this)

        when {
            !serviceOn -> {
                statusDot.setBackgroundResource(R.drawable.dot_off)
                statusTitle.setText(R.string.status_off)
                statusSub.setText(R.string.status_off_sub)
                btnEnable.visibility = View.VISIBLE
            }
            paused -> {
                statusDot.setBackgroundResource(R.drawable.dot_paused)
                statusTitle.setText(R.string.status_paused)
                statusSub.text = getString(R.string.status_paused_sub, formatRemaining(Prefs.pauseRemainingMs(this)))
                btnEnable.visibility = View.GONE
            }
            else -> {
                statusDot.setBackgroundResource(R.drawable.dot_on)
                statusTitle.setText(R.string.status_on)
                val ago = (System.currentTimeMillis() - SealService.lastEventAt) / 1000L
                val live = when {
                    !SealService.running -> "\nService not running: turn Accessibility off and on again"
                    SealService.lastPkg == null -> "\nWaiting: open YouTube, Instagram or Facebook"
                    else -> "\nLast seen ${SealService.lastPkg} ${ago}s ago · ${SealService.lastResult}"
                }
                statusSub.text = getString(R.string.status_on_sub, Prefs.enabledCount(this)) + live
                btnEnable.visibility = View.GONE
            }
        }
        btnResume.visibility = if (paused) View.VISIBLE else View.GONE

        val today = Prefs.blocksToday(this)
        statToday.text = today.toString()
        statSaved.text = getString(R.string.minutes_fmt, today * MINUTES_PER_DODGE)
        statTotal.text = Prefs.totalBlocks(this).toString()

        counters.forEach { (p, tv) ->
            tv.text = getString(R.string.platform_count, p.feature, Prefs.blocksToday(this, p))
        }

        val dbg = Prefs.isDebug(this)
        diagCard.visibility = if (dbg) View.VISIBLE else View.GONE
        if (dbg) {
            val apps = synchronized(SealService.seenApps) { SealService.seenApps.reversed().joinToString("\n") }
            diagText.text = "v${packageManager.getPackageInfo(packageName, 0).versionName}" +
                " · service " + (if (SealService.running) "RUNNING" else "NOT RUNNING") +
                " · YouTube shield " + (if (Prefs.isEnabled(this, Platform.YOUTUBE)) "on" else "OFF") +
                "\nLast: ${SealService.lastPkg ?: "-"} · ${SealService.lastResult}" +
                "\n\nApps opened recently:\n" + apps.ifEmpty { "(none yet)" } +
                "\n\n" + Prefs.capture(this).ifEmpty {
                    if (SealService.captureAt > 0) "Waiting to capture…" else "Last scan:\n" + Prefs.lastScan(this).ifEmpty { "Nothing scanned yet." }
                }
        }

        val pauses = Prefs.pausesToday(this)
        pauseNote.text = if (pauses == 0) getString(R.string.pause_note_none)
        else resources.getQuantityString(R.plurals.pauses_today, pauses, pauses)
    }

    private fun formatRemaining(ms: Long): String {
        val total = ms / 1000L
        return String.format("%d:%02d", total / 60L, total % 60L)
    }

    private fun isServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val me = ComponentName(this, SealService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    /** Clear, up-front explanation before sending the user to Accessibility settings. */
    private fun showDisclosure() {
        AlertDialog.Builder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_body)
            .setPositiveButton(R.string.open_accessibility) { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNeutralButton(R.string.open_app_info) { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        private const val HOLD_MS = 1500L
        /** Rough estimate used for the "time saved" stat. */
        private const val MINUTES_PER_DODGE = 3
    }
}
