package com.v2ray.ang.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.text.InputType
import android.text.format.DateUtils
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import android.net.VpnService
import android.os.SystemClock
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.core.EthaAuto
import com.v2ray.ang.databinding.ActivityHomeBinding
import com.v2ray.ang.dto.CheckUpdateResult
import com.v2ray.ang.dto.entities.SubscriptionCache
import com.v2ray.ang.dto.entities.SubscriptionItem
import com.v2ray.ang.enums.PermissionType
import com.v2ray.ang.extension.toastError
import com.v2ray.ang.extension.toastSuccess
import com.v2ray.ang.handler.AngConfigManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.view.LayoutInflater
import com.v2ray.ang.handler.Exits
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.v2ray.ang.handler.AutoSelect
import com.v2ray.ang.handler.EthaReport
import com.v2ray.ang.handler.EthaSubscription
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.util.MessageUtil
import com.v2ray.ang.handler.RatePrompt
import com.v2ray.ang.handler.SettingsChangeManager
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.handler.SubscriptionUpdater
import com.v2ray.ang.handler.Updates
import com.v2ray.ang.handler.UpdateCheckerManager
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import com.v2ray.ang.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The one screen a customer needs: the subscription (from the link, the clipboard or a QR code), one Connect button
 * that picks the best line by itself, the latency of the line in use, "Test latency" and "Refresh", and the account
 * card built from the subscription headers. No line is named anywhere (2.0.0): the names and every test go to the
 * box instead (EthaReport → the panel). Everything v2rayNG exposes stays reachable under Advanced (expert mode).
 *
 * Three states while the tunnel is up: Connected (the chip shows the line in use's time), Searching for a line (Auto
 * found no line answering — the disc amber, the chip red, the line under the buttons says what to do; Auto keeps
 * measuring and fetching by itself, EthaAuto), and Testing (Test latency is running). The core answers with
 * broadcasts; the service decides every move.
 */
class HomeActivity : HelperBaseActivity() {
    companion object {
        const val EXTRA_LINK = "etha_link"
        const val EXTRA_ASK = "etha_ask"      // 4.0.0, from the settings: ASK_BOX opens the box to paste or type a code, ASK_SCAN the scanner
        const val ASK_BOX = "box"
        const val ASK_SCAN = "scan"
        private const val CONNECT_GUARD_MS = 25_000L
        private const val RING_DP = 204f                // the disc's box as designed (activity_home.xml)
        private const val RING_MIN_DP = 132f            // …and the least it is made on a screen too short for the page (the disc itself then 97 dp)
    }

    private val binding by lazy { ActivityHomeBinding.inflate(layoutInflater) }
    private val mainViewModel: MainViewModel by viewModels()
    private var sub: SubscriptionCache? = null
    private var connecting = false        // waiting for the core to report started / stopped
    private var refreshing = false        // a subscription fetch is running (quiet, or asked for with Refresh)
    private var clipboardTried: String? = null   // the link last taken from the clipboard (no second import of the same one)
    private var clipSeenAt = 0L                  // the clipboard last read for a phone whose subscription ended, by the time it was set (4.0.0)
    private var linkBoxDialog: AlertDialog? = null   // the box to paste or type a code in, while it is up (the on-device test looks at it)
    private var testing = false           // Test latency is running: the button is busy, the chip says so
    private var searching = false         // Auto found no line answering (the service's state)
    private var outage = false            // …and the box says this network blocks every line right now (the hint's word): the text says so
    private var expired = false           // the box said the subscription ended (the service's state, 2.1.2): Expired, and Renew is the way
    private var latencyMs = 0L            // the line in use's last time: ms, -1 failed, 0 none yet
    private var latencyAt = 0L
    private var outcome = 0               // the string under the buttons after a test, 0 = none
    // 3.0.0: the Servers box — the phone's exit (Exits); its own exit watched through its probe while connected
    private var exitDown = false
    private var exitFails = 0
    private var exitWaitUntil = 0L
    private var exitWatchedAt = 0L
    private var sheet: BottomSheetDialog? = null
    private var sheetSelected = ""
    private var updateDialog: AlertDialog? = null   // the update screen while it is up (3.1.1: its form follows the VPN's state)
    private var downSince = 0L                      // since when the VPN is known not to run (elapsedRealtime; 0 = running)
    private var restarting = false                  // Home is restarting the core (other lines, another country): no Connect to offer meanwhile
    private var updateRecheck = false               // a look at the update screen's form is already on its way
    private var exitFetchQueued = false   // a choice made while a fetch was running: one follow-up fetch that carries it (3.0.0 audit)
    private var exitChosen: String? = null   // the last choice, until the box has answered: a word when it was not applied
    private var measureStartedAt = 0L     // the sheet's "measuring…" turns to "unavailable" after ten seconds without an answer
    private var devicesDialog: AlertDialog? = null
    private var devicesShownAt = 0L
    private var updateResult: CheckUpdateResult? = null
    private var updatePill: View? = null                    // "Update the app" at the start of the toolbar (3.1.0)
    private var pulse: AnimatorSet? = null         // the halo's slow breath while connected
    private var rateOnLatency = false              // the customer just connected by hand: the first time that lands decides the rating ask

    private val requestVpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            startCore()
        } else {
            connecting = false
            render()
            maybeShowUpdate()
        }
    }
    private val requestActivityLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (SettingsChangeManager.consumeRestartService() && mainViewModel.isRunning.value == true) {
            restartCore()
        }
        SettingsChangeManager.consumeSetupGroupTab()
        refreshSubscription()
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentViewWithToolbar(binding.root, showHomeAsUp = false, title = getString(R.string.app_name))
        setupUpdatePill()
        // A line pinned by hand in 1.3.x would have no screen to unpin it now: nobody is pinned in 2.0.0.
        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_PINNED, false)

        binding.btnConnect.setOnClickListener { onConnectClick() }
        binding.btnPaste.setOnClickListener { pasteLink() }
        binding.btnScan.setOnClickListener { scanLink() }
        binding.btnRefresh.setOnClickListener { if (exitDown && mainViewModel.isRunning.value == true) keepWaiting() else refreshServers() }
        binding.btnTest.setOnClickListener { if (exitDown && mainViewModel.isRunning.value == true) openServers() else testLatency() }
        binding.boxServer.setOnClickListener { openServers() }   // 3.0.0: the Servers box
        binding.btnRenew.setOnClickListener { Utils.openUri(this, AppConfig.ETHA_RENEW_URL) }
        binding.btnSupport.setOnClickListener { Utils.openUri(this, AppConfig.ETHA_SUPPORT_URL) }
        // The hero has the height the phone leaves over (activity_home.xml): the disc with its halo grows with it, up
        // to 12 % at 160 dp to spare (168 dp, the design's tall-phone hero) — drawn larger, laid out the same, so
        // nothing else moves; the halo's clear rim is what reaches past its box.
        //
        // 3.1.0 (the operator's word): on a short screen the page was taller than the screen — Renew and Support sat below the
        // edge, and the disc was cut when the page was scrolled to them. There the disc gives way: its box is made smaller by
        // what the page is too tall (down to RING_MIN_DP) and what is in it follows — the halo is laid out at the box's size, the disc
        // is drawn smaller in its place — so the whole page is on screen without scrolling. The box itself is not scaled (a scaled
        // box takes taps only on its scaled bounds, and the disc's rim would be dead). The box is laid out anew, this listener runs
        // once more and finds nothing left to do; a page that gets shorter again (a line of text gone) gives the disc its size back.
        binding.hero.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val density = resources.displayMetrics.density
            val spare = (bottom - top) - binding.hero.paddingTop - binding.hero.paddingBottom - binding.heroBlock.height
            val full = Math.round(RING_DP * density)
            val least = Math.round(RING_MIN_DP * density)
            val page = binding.root.getChildAt(0)
            val room = binding.root.height - binding.root.paddingTop - binding.root.paddingBottom
            val over = if (page != null && room > 0) maxOf(page.height - room, 0) else 0
            val box = binding.ring.layoutParams.height.takeIf { it > 0 } ?: full
            val want = (box + maxOf(spare, 0) - over).coerceIn(least, full)
            val fit = want.toFloat() / full
            val grow = if (want == full) 1f + 0.12f * (spare / (160f * density)).coerceIn(0f, 1f) else 1f
            val apply = Runnable {
                val lp = binding.ring.layoutParams
                if (lp.height != want) { lp.width = want; lp.height = want; binding.ring.layoutParams = lp }
                val hl = binding.halo.layoutParams
                if (hl.height != want) { hl.width = want; hl.height = want; binding.halo.layoutParams = hl }
                binding.btnConnect.scaleX = fit
                binding.btnConnect.scaleY = fit
                binding.ring.scaleX = grow
                binding.ring.scaleY = grow
            }
            if (want != box) binding.ring.post(apply) else apply.run()   // a new size is given after this layout pass, with the disc's scale: one change on screen
        }
        binding.tvUpdate.setOnClickListener { Updates.open(this) }

        mainViewModel.isRunning.observe(this) { running ->
            rateOnLatency = running && connecting && !Exits.updateDue()   // the customer's own Connect, not the state found on opening — and no rating ask over the update screen
            connecting = false
            if (running) { downSince = 0L; restarting = false } else if (downSince == 0L) downSince = SystemClock.elapsedRealtime()
            // A screen opened onto a VPN that is already up asks for the line's number the moment it learns the VPN is up. Its
            // first ask (onResume) comes before that word has arrived and is not sent, and the next is ten seconds later: until
            // then the button was green and the chip said "Connecting…" over a tunnel that had been up all along (the operator,
            // 2026-12-03; so since 2.1.0). After the customer's own Connect the engine still answers nothing before its first
            // reading, so the chip keeps saying "Connecting…" there.
            if (running) MessageUtil.sendMsg2Service(this, AppConfig.MSG_ETHA_WATCH, "")
            maybeShowUpdate()                       // 3.1.1: the update screen follows the VPN's state, and is back after a connect made past it
            if (!running) {
                searching = false; outage = false; expired = false; testing = false; latencyMs = 0L; latencyAt = 0L; outcome = 0
                exitDown = false; exitFails = 0; exitWatchedAt = 0L   // the red state belongs to a connection; the next one is judged afresh
            }
            render()
        }
        mainViewModel.lineLatency.observe(this) { ms ->
            latencyMs = ms
            latencyAt = System.currentTimeMillis()
            renderChip()
            if (rateOnLatency && ms > 0) {
                rateOnLatency = false
                askForRating()
            }
        }
        mainViewModel.autoState.observe(this) { state ->
            searching = state == "searching" || state == "outage"
            outage = state == "outage"
            expired = state == "expired"
            if (searching) outcome = 0
            render()
        }
        mainViewModel.lineSwitched.observe(this) { exitFails = 0; render() }   // a new line: the country's count starts over
        mainViewModel.exitsMeasured.observe(this) { if (it.isNotEmpty()) { onExitsMeasured(it); mainViewModel.exitsMeasured.value = "" } }   // consumed once (a recreated activity must not re-count it)
        mainViewModel.devicesRefused.observe(this) { if (it.isNotEmpty()) { showDevicesLimit(it); mainViewModel.devicesRefused.value = "" } }
        mainViewModel.roundDone.observe(this) { result ->
            testing = false
            outcome = when (result) {
                "switched" -> R.string.etha_switched_faster
                "kept" -> R.string.etha_on_fastest
                else -> R.string.etha_no_line_answers
            }
            render()
            refreshQuietly()   // the report of that test reaches the box now, not with the next scheduled fetch
        }
        mainViewModel.startListenBroadcast()
        mainViewModel.initAssets(assets)
        SubscriptionUpdater.sync()
        checkAndRequestPermission(PermissionType.POST_NOTIFICATIONS) {}

        refreshSubscription()
        render()
        intent?.getStringExtra(EXTRA_LINK)?.let { importLink(it) }
        handleAsk(intent)
        checkForUpdateDaily()
        showUpdatePill()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_LINK)?.let { importLink(it) }
        handleAsk(intent)
    }

    /** 4.0.0: the settings' two rows for a phone that already holds a subscription — the box (paste or type a code) and the scanner. Asked once. */
    private fun handleAsk(intent: Intent?) {
        val what = intent?.getStringExtra(EXTRA_ASK) ?: return
        intent.removeExtra(EXTRA_ASK)
        when (what) {
            ASK_BOX -> askForLink()
            ASK_SCAN -> scanLink()
        }
    }

    override fun onResume() {
        super.onResume()
        maybeShowUpdate()
        showUpdatePill()
        refreshSubscription()
        render()
        refreshQuietlyIfStale()
        watch.run()
    }

    override fun onPause() {
        binding.root.removeCallbacks(watch)
        super.onPause()
    }

    /** While the chip is on screen the service keeps the line in use's number fresh (every 30 s): told every 10 s (Auto's "watched"). */
    private val watch = object : Runnable {
        override fun run() {
            if (mainViewModel.isRunning.value == true) MessageUtil.sendMsg2Service(this@HomeActivity, AppConfig.MSG_ETHA_WATCH, "")
            maybeWatchExit()   // 3.0.0: the chosen country's probe every 30 s
            binding.root.postDelayed(this, 10_000L)
        }
    }

    override fun onDestroy() {
        updateDialog?.dismiss()
        sheet?.dismiss()
        pulse?.cancel()
        super.onDestroy()
    }

    /**
     * No account yet: the landing page copies the customer's link to the clipboard before the
     * download, so the app can add the account by itself — the card underneath only says "tap
     * Paste link" for the phones that hand nothing over. Android gives the clipboard to the app
     * only once its window has focus, hence here, on every focus gain while there is no
     * subscription; a phone that answers the first read with nothing (the focus not yet
     * registered, a vendor's clipboard prompt) gets a second read a moment later. One of our
     * links is imported once, whatever the outcome.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        if (!importFromClipboard()) binding.root.postDelayed({ importFromClipboard() }, 400)
    }

    /**
     * Returns true when the clipboard had text (a link, a code or neither) — false means nothing came back.
     *
     * 4.0.0: a phone whose subscription has ended looks too — the code of the next one is taken as on a new phone, and
     * takes the ended one's place (EthaSubscription.settle). There the clipboard is read once for each thing copied, not
     * at every focus gain: Android tells the customer of every read. A subscription that works is left alone, and so is
     * its clipboard: the settings have "Add a code" and "Scan" for a change.
     */
    private fun importFromClipboard(): Boolean {
        if (connecting) return true
        val held = sub
        if (held != null && !(EthaSubscription.isSubLink(held.subscription.url) && EthaSubscription.ended(held.subscription))) return true
        val stamp = clipboardStamp()
        if (held != null && stamp != 0L && stamp == clipSeenAt) return true
        val text = clipboardText()
        if (text.isBlank()) return false
        clipSeenAt = stamp
        val link = EthaSubscription.extractSubLink(text) ?: return true
        if (held != null && EthaSubscription.sameAccount(link, held.subscription.url)) return true   // its own code: a renewal arrives by the refresh
        // by account, not by text: the deleted link was stored with its "#EthaVPN" name and maybe an old address
        if (link == clipboardTried || EthaSubscription.sameAccount(link, MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_DELETED_LINK))) return true
        clipboardTried = link
        LogUtil.i(AppConfig.TAG, "A link on the clipboard, importing")
        importLink(link)
        return true
    }

    // ---------------------------------------------------------------- state

    private fun refreshSubscription() {
        EthaSubscription.migrateAll()   // links on an earlier address → fra.skyrayconfig.org; one subscription per account
        sub = EthaSubscription.find()
        mainViewModel.subscriptionIdChanged(sub?.guid ?: "")
    }

    private fun render() {
        val s = sub
        val servers = s?.let { MmkvManager.decodeServerList(it.guid) } ?: emptyList()
        val empty = s == null || servers.isEmpty()
        binding.cardEmpty.isVisible = empty
        binding.hero.isVisible = !empty
        binding.cardAccount.isVisible = !empty

        val running = mainViewModel.isRunning.value == true
        binding.tvState.text = getString(
            when {
                connecting -> R.string.etha_state_connecting
                running && expired -> R.string.etha_state_expired
                running && searching -> R.string.etha_state_searching
                running && exitDown -> R.string.etha_state_not_connected   // the chosen country does not answer (3.0.0); a dead line says Searching first
                running -> R.string.etha_state_connected
                else -> R.string.etha_state_not_connected
            }
        )
        // One of three under the state, in a slot that keeps the hint's two lines of height (so the Connect button
        // never moves): the hint ("Tap to connect" + what Auto does), connected the chip, busy the spinner alone.
        val busy = connecting
        binding.tvConnectHint.visibility = if (!running && !busy) View.VISIBLE else View.INVISIBLE
        binding.tvConnectHint.text = getString(R.string.etha_tap_to_connect) + "\n" + getString(R.string.etha_auto_hint)
        binding.btnConnect.isEnabled = !connecting
        val disc = when {
            running && expired -> R.color.etha_red
            running && searching -> R.color.etha_amber
            running && exitDown -> R.color.etha_red
            running -> R.color.etha_green
            else -> R.color.etha_blue
        }
        binding.btnConnect.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, disc))
        binding.halo.setBackgroundResource(
            when {
                running && (searching || expired) -> R.drawable.bg_halo_amber
                running && exitDown -> R.drawable.bg_halo_red
                running -> R.drawable.bg_halo_green
                else -> R.drawable.bg_halo_blue
            }
        )
        pulseHalo(running)
        binding.progress.isVisible = busy
        binding.btnTest.isEnabled = !empty && !testing && !connecting
        val down = running && exitDown && !searching
        binding.btnTest.text = getString(if (down) R.string.etha_switch_server else if (testing) R.string.etha_testing else R.string.etha_test_latency)
        binding.btnRefresh.isEnabled = !empty && !refreshing && !connecting
        binding.btnRefresh.text = getString(if (down) R.string.etha_keep_waiting else R.string.etha_refresh)
        renderServerBox(running)
        renderChip()
        renderOutcome()
        if (s != null) renderAccount(s.subscription)
    }

    /** The halo breathes slowly while connected — the one motion on the screen. */
    private fun pulseHalo(on: Boolean) {
        if (on) {
            if (pulse?.isRunning == true) return
            val sx = ObjectAnimator.ofFloat(binding.halo, "scaleX", 1f, 1.12f)
            val sy = ObjectAnimator.ofFloat(binding.halo, "scaleY", 1f, 1.12f)
            val a = ObjectAnimator.ofFloat(binding.halo, "alpha", 0.85f, 1f)
            for (o in listOf(sx, sy, a)) { o.repeatCount = ValueAnimator.INFINITE; o.repeatMode = ValueAnimator.REVERSE }
            pulse = AnimatorSet().apply { playTogether(sx, sy, a); duration = 1300; interpolator = AccelerateDecelerateInterpolator(); start() }
        } else {
            pulse?.cancel(); pulse = null
            binding.halo.scaleX = 1f; binding.halo.scaleY = 1f; binding.halo.alpha = 0.85f
        }
    }

    /** The chip under the state while connected: the line in use's time and its age — never its name. */
    private fun renderChip() {
        val chip = binding.tvLine
        if (mainViewModel.isRunning.value != true || connecting) {
            chip.isVisible = false
            return
        }
        when {
            testing -> styleChip(chip, red = false, text = getString(R.string.etha_testing))
            expired -> styleChip(chip, red = true, text = getString(R.string.etha_expired_short))
            searching -> styleChip(chip, red = true, text = getString(R.string.etha_no_line_answers) + " · " + ago(latencyAt))
            exitDown -> styleChip(chip, red = true, text = getString(R.string.etha_server_unreachable, Exits.byCode(Exits.shown())?.name ?: ""))
            latencyAt == 0L -> styleChip(chip, red = false, text = getString(R.string.etha_state_connecting))   // the first measurement is on its way
            latencyMs > 0 -> styleChip(chip, red = false, text = "$latencyMs ms · " + ago(latencyAt))
            else -> styleChip(chip, red = true, text = getString(R.string.etha_no_answer_yet) + " · " + ago(latencyAt))   // the line in use failed its probe; Auto is on it
        }
        chip.isVisible = true
    }

    private fun styleChip(chip: TextView, red: Boolean, text: String) {
        chip.text = text
        chip.setBackgroundResource(if (red) R.drawable.bg_chip_red else R.drawable.bg_chip)
        chip.setTextColor(ContextCompat.getColor(this, if (red) R.color.etha_red else R.color.etha_green_light))
        chip.setCompoundDrawablesRelativeWithIntrinsicBounds(if (red) R.drawable.bg_dot_red else R.drawable.bg_dot, 0, 0, 0)
    }

    private fun ago(at: Long): String {
        if (at <= 0L || System.currentTimeMillis() - at < 60_000L) return getString(R.string.etha_just_now)
        return DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
    }

    /** Under the buttons: what the last test did, or what to do while no line answers; invisible otherwise (the block keeps its height). */
    private fun renderOutcome() {
        val running = mainViewModel.isRunning.value == true
        val text = when {
            running && expired -> getString(R.string.etha_expired_hint)
            running && searching -> getString(if (outage) R.string.etha_lines_blocked else R.string.etha_searching_hint)   // the box's word when every phone of the network fails
            running && exitDown -> getString(R.string.etha_exit_down_hint)
            outcome != 0 -> getString(outcome)
            else -> ""
        }
        binding.tvOutcome.text = text
        binding.tvOutcome.visibility = if (text.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    /**
     * Test latency: connected, the service measures every line through the running core and says what it did
     * (roundDone); disconnected, one throw-away core measures them and the best is the line the next Connect starts
     * on. Either way the result is kept for the box (EthaReport) and a quiet fetch carries it there.
     */
    private fun testLatency() {
        val s = sub ?: return
        val lines = MmkvManager.decodeServerList(s.guid)
        if (lines.isEmpty() || testing) return
        testing = true
        outcome = 0
        render()
        if (mainViewModel.isRunning.value == true) {
            MessageUtil.sendMsg2Service(this, AppConfig.MSG_ETHA_PING_ALL, "")
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val results = try {
                EthaAuto.measureOffline(this@HomeActivity, lines)
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Test latency failed", e)
                null
            }
            withContext(Dispatchers.Main) {
                testing = false
                if (results == null) {
                    toastError(R.string.toast_failure)
                    render()
                    return@withContext
                }
                for ((guid, ms) in results) MmkvManager.encodeServerTestDelayMillis(guid, ms)
                AutoSelect.markTested()
                val best = AutoSelect.pickBest(s.guid)
                if (best != null) MmkvManager.setSelectServer(best)
                val bestMs = best?.let { results[it] } ?: -1L
                val report = EthaReport.build(
                    System.currentTimeMillis(), "manual", best?.let { MmkvManager.decodeServerConfig(it)?.remarks }, false,
                    lines.map { (MmkvManager.decodeServerConfig(it)?.remarks ?: "") to (results[it] ?: 0L) },
                )
                if (report != null) MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINE_REPORT, report)
                outcome = if (bestMs > 0) R.string.etha_ready else R.string.etha_no_line_answers
                if (bestMs > 0) toastSuccess(getString(R.string.etha_ready_ms, bestMs)) else toastError(R.string.etha_no_line)
                render()
                refreshQuietly()
            }
        }
    }

    private fun renderAccount(item: SubscriptionItem) {
        val days = EthaSubscription.daysLeft(item.expire)
        when {
            days == null -> { binding.tvDays.text = "–"; binding.tvDaysLabel.text = getString(R.string.etha_days_label) }
            days == Long.MAX_VALUE -> { binding.tvDays.text = "∞"; binding.tvDaysLabel.text = getString(R.string.etha_no_expiry) }
            days == 0L -> { binding.tvDays.text = "0"; binding.tvDaysLabel.text = getString(R.string.etha_expired) }
            else -> { binding.tvDays.text = days.toString(); binding.tvDaysLabel.text = getString(R.string.etha_days_label) }
        }
        val used = fmtBytes(maxOf(0L, item.download) + maxOf(0L, item.upload))
        when {
            item.total < 0 -> { binding.tvData.text = "–"; binding.tvDataLabel.text = getString(R.string.etha_data_unknown) }
            item.total == 0L -> { binding.tvData.text = used; binding.tvDataLabel.text = getString(R.string.etha_data_unlimited) }
            else -> { binding.tvData.text = used; binding.tvDataLabel.text = getString(R.string.etha_data_label_of, EthaSubscription.quotaText(item.total)) }
        }
        binding.dataBar.isVisible = item.total > 0
        if (item.total > 0) {
            val usedBytes = maxOf(0L, item.download) + maxOf(0L, item.upload)
            binding.dataBar.setProgressCompat((usedBytes * 100 / item.total).toInt().coerceIn(0, 100), false)
        }
        binding.tvUpdated.text = if (item.lastUpdated > 0) {
            getString(R.string.etha_updated, DateUtils.getRelativeTimeSpanString(item.lastUpdated, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
        } else getString(R.string.etha_updated_never)
        binding.tvAnnounce.isVisible = !item.announce.isNullOrBlank()
        binding.tvAnnounce.text = item.announce
    }

    private fun fmtBytes(b: Long): String = when {
        b >= 1L shl 30 -> String.format(Locale.getDefault(), "%.1f GB", b / 1073741824.0)
        b >= 1L shl 20 -> String.format(Locale.getDefault(), "%.0f MB", b / 1048576.0)
        else -> String.format(Locale.getDefault(), "%.0f KB", b / 1024.0)
    }

    // ---------------------------------------------------------------- connect

    private fun onConnectClick() {
        val s = sub ?: return
        if (mainViewModel.isRunning.value == true) {
            connecting = true
            render()
            CoreServiceManager.stopVService(this)
            guardConnecting()
            return
        }
        // The line to start on: the best of results younger than ETHA_DELAY_FRESH_MS; else the line used last; else
        // the first. Nothing is waited for: the service measures every line through the running core as soon as the
        // tunnel is up and moves new connections to a better one by itself (EthaAuto).
        val lines = MmkvManager.decodeServerList(s.guid)
        val selected = MmkvManager.getSelectServer()?.takeIf { EthaSubscription.selectedIsIn(s.guid) }
        val start = (if (AutoSelect.resultsFresh()) AutoSelect.pickBest(s.guid) ?: selected else selected) ?: lines.firstOrNull()
        if (start == null) {
            toastError(R.string.etha_no_line)
            return
        }
        MmkvManager.setSelectServer(start)
        connecting = true
        startVpnFlow()
    }

    private fun startVpnFlow() {
        render()
        if (SettingsManager.isVpnMode()) {
            val intent = VpnService.prepare(this)
            if (intent == null) startCore() else requestVpnPermission.launch(intent)
        } else {
            startCore()
        }
    }

    private fun startCore() {
        if (MmkvManager.getSelectServer().isNullOrEmpty()) {
            connecting = false
            restarting = false
            render()
            maybeShowUpdate()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN && MmkvManager.decodeSettingsBool(AppConfig.PREF_PROXY_SHARING)) {
            checkAndRequestPermission(PermissionType.ACCESS_LOCAL_NETWORK) {}
        }
        CoreServiceManager.startVService(this)
        guardConnecting()
    }

    /** The core answers with a broadcast; if none comes, the button must not stay dead. */
    private fun guardConnecting() {
        lifecycleScope.launch {
            delay(CONNECT_GUARD_MS)
            val wasRestarting = restarting
            restarting = false                      // whatever became of a restart, its time is over
            if (connecting) {
                connecting = false
                render()
                maybeShowUpdate()
            } else if (wasRestarting) {
                maybeShowUpdate()                   // a restart that did not come up: the screen looks again (it held back while one was pending)
            }
        }
    }

    private fun restartCore() {
        restarting = true                           // 3.1.1: between this stop and this start the update screen offers no Connect — a second start takes the VPN down
        if (mainViewModel.isRunning.value == true) CoreServiceManager.stopVService(this)
        lifecycleScope.launch {
            delay(500)
            startCore()
        }
    }

    // ---------------------------------------------------------------- the link

    private fun pasteLink() {
        val link = EthaSubscription.extractSubLink(clipboardText())
        if (link == null) {
            askForLink()   // nothing to paste: never a dead end
            return
        }
        clipboardTried = link
        importLink(link)
    }

    /** Everything on the clipboard as text: every item, a web address or styled text included (Utils.getClipboard reads the first item's plain text only). */
    private fun clipboardText(): String = try {
        val clip = (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        (0 until (clip?.itemCount ?: 0)).joinToString("\n") { clip?.getItemAt(it)?.coerceToText(this)?.toString().orEmpty() }
    } catch (_: Exception) {
        ""
    }

    /** When the clipboard was set, read from its description — which is not a read of what was copied (Android 8+); 0 = not told. */
    private fun clipboardStamp(): Long = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClipDescription?.timestamp ?: 0L else 0L
    } catch (_: Exception) {
        0L
    }

    /**
     * Paste found no link on the clipboard (nothing copied it — an install straight from the store or
     * from the bot's file —, the phone cleared it, or something else was copied since): a box to put the
     * link in, where the keyboard's own paste works, and "Open Telegram", which brings the bot's message
     * with the link. The customer who copies the link there and comes back needs no further tap: the
     * box takes it from the clipboard as soon as it has the screen again.
     */
    private fun askForLink() {
        val input = EditText(this).apply {
            hint = getString(R.string.etha_link_box_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 4
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.etha_link_box_title)
            .setMessage(R.string.etha_link_box_text)
            .setView(box)
            .setPositiveButton(R.string.etha_link_box_add, null)   // set below: a text that is not a link keeps the box open
            .setNeutralButton(R.string.etha_link_box_telegram, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        linkBoxDialog = dialog
        fun useLink(link: String) {
            dialog.dismiss()
            clipboardTried = link
            importLink(link)
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val link = EthaSubscription.extractSubLink(input.text?.toString())
                if (link == null) input.error = getString(R.string.etha_link_invalid) else useLink(link)
            }
            // the box stays open behind Telegram: back with the link copied, it is taken by itself
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { Utils.openUri(this, AppConfig.ETHA_LINK_URL) }
            // The take is posted, never made inside the callback: closing the box there takes its window away under Android's
            // hands — back from the callback ViewRootImpl goes on to use the view it has just lost, and the app is killed. Seen
            // on 4.0.0 (2026-12-03) the moment the settings' row opened the box with a code already copied; the way back from
            // Telegram with a code copied goes through the same callback (since 1.3.5).
            dialog.window?.decorView?.viewTreeObserver?.addOnWindowFocusChangeListener { hasFocus ->
                if (hasFocus && dialog.isShowing) input.post {
                    if (dialog.isShowing) EthaSubscription.extractSubLink(clipboardText())?.let { useLink(it) }
                }
            }
        }
        dialog.show()
    }

    /** The box while it is on the screen (CodeScreensTest). */
    fun linkBox(): AlertDialog? = linkBoxDialog?.takeIf { it.isShowing }

    private fun scanLink() {
        launchQRCodeScanner { result ->
            val link = EthaSubscription.extractSubLink(result)
            if (link == null) toastError(R.string.etha_link_invalid) else importLink(link)
        }
    }

    /**
     * Adds the subscription (or refreshes it when it is already there) and connects.
     *
     * 4.0.0 (the operator's word: as the iPhone does): a link or a code of another account than the one held takes its
     * place once its own fetch has brought lines (EthaSubscription.settle) — until 3.1.1 it was stored behind the first
     * one and never used, so a phone whose subscription had ended went on saying so with the new one in hand. A code the
     * box does not know, a refusal or a fetch that reached nothing leaves what the phone had, and says it failed.
     */
    private fun importLink(raw: String) {
        val link = EthaSubscription.extractSubLink(raw) ?: raw
        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_DELETED_LINK, "")   // asked for by hand: no longer "deleted"
        val named = if (link.contains('#')) link else "$link#${AppConfig.ETHA_SUB_NAME}"
        val ours = EthaSubscription.isSubLink(link)
        val heldUrl = sub?.subscription?.url
        if (ours && EthaSubscription.isSubLink(heldUrl) && !EthaSubscription.sameAccount(link, heldUrl)) {
            MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINE_REPORT, "")   // what Auto found on the old account's lines is not the new account's to report
        }
        showLoading()
        lifecycleScope.launch(Dispatchers.IO) {
            val (count, countSub) = try {
                AngConfigManager.importBatchConfig(named, "", false)
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to import the link", e)
                0 to 0
            }
            if (count + countSub == 0) {
                // The same link again (a renewal, a reinstall): refresh instead of failing.
                try { AngConfigManager.updateConfigViaSubAll() } catch (e: Exception) { LogUtil.e(AppConfig.TAG, "Failed to refresh", e) }
            }
            if (ours) {
                try {
                    if (EthaSubscription.settle(link, added = countSub > 0)) LogUtil.i(AppConfig.TAG, "Another account's subscription: it takes the place of the one held")
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Failed to settle the subscriptions", e)
                }
            }
            withContext(Dispatchers.Main) {
                hideLoading()
                afterFetch(byHand = true)   // a link or a code the customer has just given: what it brings is taken now
                val servers = sub?.let { MmkvManager.decodeServerList(it.guid) }.orEmpty()
                val taken = !ours || EthaSubscription.sameAccount(sub?.subscription?.url, link)   // the account just asked for is the one the phone holds now
                if (servers.isEmpty() || !taken) {
                    toastError(R.string.import_subscription_failure)
                } else {
                    toastSuccess(R.string.etha_link_added)
                    if (mainViewModel.isRunning.value != true && !connecting) onConnectClick()
                }
            }
        }
    }

    /**
     * The subscription refreshes by itself: a WorkManager job every ETHA_SUB_UPDATE_MINUTES (the
     * API's Profile-Update-Interval, applied on every fetch) and — because Android may hold that
     * job back for hours on a battery-saving phone — a quiet refresh whenever this screen comes
     * up and the last fetch is older than ETHA_SUB_STALE_MS. No spinner, no toast: a failure
     * just leaves the current servers in place.
     */
    private fun refreshQuietlyIfStale() {
        val s = sub ?: return
        val ended = EthaSubscription.daysLeft(s.subscription.expire) == 0L   // an ended card is refreshed on every open: a renewal is the same link (2.1.2)
        if (!ended && !EthaSubscription.isStale(s.subscription.lastUpdated)) return
        refreshQuietly()
    }

    private fun refreshQuietly() {
        if (sub == null || refreshing) return
        refreshing = true
        render()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                AngConfigManager.updateConfigViaSubAll()
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Quiet refresh failed", e)
            }
            withContext(Dispatchers.Main) {
                refreshing = false
                afterFetch()
            }
        }
    }

    /** Refresh: the configs fetched now, with a spinner and a word at the end. */
    private fun refreshServers() {
        if (refreshing) return
        refreshing = true
        render()
        showLoading()
        lifecycleScope.launch(Dispatchers.IO) {
            val result = mainViewModel.updateConfigViaSubAll()
            withContext(Dispatchers.Main) {
                hideLoading()
                refreshing = false
                afterFetch(byHand = true)   // the customer pressed Refetch: what it brings is taken now
                if (result.successCount > 0) toastSuccess(R.string.etha_refreshed) else toastError(R.string.toast_failure)
            }
        }
    }

    /** After any fetch: the screen, the background schedule, and — when the lines changed — a running core restarted or told that
     *  other lines wait. [byHand]: the customer asked for this fetch (Refetch, a link or a code just given). */
    private fun afterFetch(byHand: Boolean = false) {
        refreshSubscription()
        render()
        maybeShowUpdate()
        showUpdatePill()
        if (exitFetchQueued && Exits.want() != null) { exitFetchQueued = false; refreshQuietly() }   // a choice made while a fetch was running: one follow-up that carries it
        exitChosen?.let { chosen -> if (Exits.want() == null) { exitChosen = null; if (Exits.current() != chosen) toastError(R.string.etha_server_notapplied) } }   // the box's word stands
        SubscriptionUpdater.sync(forceReschedule = true)   // the background refresh, timed from this fetch
        if (MmkvManager.decodeSettingsBool(AppConfig.PREF_ETHA_LINES_CHANGED, false)) {
            MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINES_CHANGED, false)
            val now = MmkvManager.decodeSettingsBool(AppConfig.PREF_ETHA_RESTART_NOW, false)
            MmkvManager.encodeSettings(AppConfig.PREF_ETHA_RESTART_NOW, false)
            if (mainViewModel.isRunning.value == true) {
                // the core holds the set it started with. Another country, account or user id: at once — what is open must not stay
                // where it was opened. A fetch the customer asked for: at once too — Refetch is what the app and the bot tell a
                // customer whose lines serve badly to press, and it must do something (the review's finding). Other lines that a
                // fetch of the app's own brought (4.0.0): the engine takes them at a quiet moment — until 3.1.1 this restart cut
                // whatever the customer was doing at the moment the app was opened
                if (now || byHand) restartCore() else MessageUtil.sendMsg2Service(this, AppConfig.MSG_ETHA_LINES_PENDING, "")
            }
        } else if (byHand && mainViewModel.isRunning.value == true) {
            // 4.0.0: this fetch brought nothing new — but lines an earlier fetch of the app's own brought may still wait in the
            // engine, and the customer has now asked: they are taken at once (EthaAuto.onLinesNow; the second review's finding)
            MessageUtil.sendMsg2Service(this, AppConfig.MSG_ETHA_LINES_NOW, "")
        }
    }

    // ---------------------------------------------------------------- the Servers box (3.0.0)

    /** The box under the chip: the flag and the name of the country this phone leaves from — the pending choice, else the box's word; Auto
     *  with the globe. Shown once the box offers a second country; red while the chosen one does not answer. */
    private fun renderServerBox(running: Boolean) {
        val offered = Exits.offered()
        binding.boxServer.isVisible = binding.hero.isVisible && offered.size >= 2
        if (!binding.boxServer.isVisible) return
        val exit = Exits.byCode(Exits.shown())
        binding.tvServerFlag.text = if (exit != null) Exits.flag(exit.country) else "🌐"
        binding.tvServerName.text = exit?.name ?: getString(R.string.etha_server_auto)
        binding.boxServer.setBackgroundResource(if (running && exitDown) R.drawable.bg_server_box_red else R.drawable.bg_auto_card)
    }

    /** The Servers sheet: Auto and every country on offer with its measured latency (connected: measured now through the line in use;
     *  otherwise the last figures, greyed), the chosen one ticked; the button connects or switches. */
    private fun openServers() {
        val offered = Exits.offered()
        if (offered.isEmpty() || sheet != null) return
        val running = mainViewModel.isRunning.value == true
        if (running) measureStartedAt = System.currentTimeMillis()
        sheetSelected = Exits.shown()
        val dialog = BottomSheetDialog(this)
        val view = LayoutInflater.from(this).inflate(R.layout.sheet_servers, null)
        dialog.setContentView(view)
        // The sheet opens at its full height (no half-open state, which leaves the button below the edge); the rows scroll in what
        // the sheet has left beside the title and the button — the layout's own doing (sheet_servers.xml: the list's weight), with
        // no height worked out here: 3.0.3's, from Configuration.screenHeightDp, was wrong on Android 15 and later
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        val rows = view.findViewById<LinearLayout>(R.id.exit_rows)
        val go = view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_exit_go)
        go.text = getString(if (running) R.string.etha_server_switch else R.string.etha_server_connect)
        fun fill() {
            rows.removeAllViews()
            val measured = Exits.measured()
            val entries = listOf<Exits.Exit?>(null) + offered
            for (e in entries) {
                val row = LayoutInflater.from(this).inflate(R.layout.item_exit, rows, false)
                val code = e?.code ?: ""
                row.findViewById<TextView>(R.id.tv_flag).text = if (e != null) Exits.flag(e.country) else "🌐"
                row.findViewById<TextView>(R.id.tv_name).text = e?.name ?: getString(R.string.etha_server_auto)
                val ms = row.findViewById<TextView>(R.id.tv_ms)
                val m = if (e != null) measured[e.code] else null
                ms.text = when {
                    e == null -> ""
                    !e.ok -> getString(R.string.etha_server_unavailable)
                    m == null -> if (!running) "" else if (System.currentTimeMillis() - measureStartedAt < 10_000L) getString(R.string.etha_server_measuring) else getString(R.string.etha_server_unavailable)
                    m <= 0 -> getString(R.string.etha_server_unavailable)
                    else -> "$m ms"
                }
                ms.setTextColor(ContextCompat.getColor(this, if (running && m != null && m > 0) R.color.etha_green_light else R.color.etha_muted))
                row.findViewById<ImageView>(R.id.iv_tick).isVisible = code == sheetSelected
                row.setBackgroundResource(if (code == sheetSelected) R.drawable.bg_auto_card else R.drawable.bg_panel)
                row.setOnClickListener { sheetSelected = code; fill() }
                rows.addView(row)
            }
        }
        fill()
        sheetFill = ::fill
        go.setOnClickListener {
            dialog.dismiss()
            if (sheetSelected != Exits.shown()) {
                Exits.choose(sheetSelected)
                exitChosen = sheetSelected
                exitDown = false; exitFails = 0; exitWaitUntil = 0L; exitWatchedAt = 0L
                render()
                if (refreshing) exitFetchQueued = true else refreshQuietly()   // the choice rides a fetch that carries it (X-Etha-Exit-Set); one already running was built without it
            }
            if (!running && !connecting) onConnectClick()
        }
        dialog.setOnDismissListener { sheet = null; sheetFill = null }
        sheet = dialog
        dialog.show()
        if (running) { measureExits(offered); view.postDelayed({ if (sheet === dialog) fill() }, 10_500L) }   // real figures, through the line in use; an unanswered row reads "unavailable" after ten seconds
    }

    private var sheetFill: (() -> Unit)? = null

    /** The countries measured through the line in use (EthaAuto.measureExits): "code=probe,…" to the service. */
    private fun measureExits(which: List<Exits.Exit>) {
        val spec = which.filter { it.probe.isNotEmpty() }.joinToString(",") { "${it.code}=${it.probe}" }
        measureStartedAt = System.currentTimeMillis()
        if (spec.isNotEmpty()) MessageUtil.sendMsg2Service(this, AppConfig.MSG_ETHA_MEASURE_EXITS, spec)
    }

    /** The service's answer: kept for the sheet, shown if it is open; the phone's own country failing twice in a row is the red state. */
    private fun onExitsMeasured(raw: String) {
        val got = Exits.pairs(raw).mapNotNull { (k, v) -> v.toLongOrNull()?.let { k to it } }.toMap()
        if (got.isEmpty()) return
        Exits.rememberMeasured(got)
        val mine = Exits.shown()
        val lineOk = Exits.controlCode()?.let { got[it] }?.let { it > 0 } ?: true   // the box's own probe in the same batch: a dead line, not a dead country
        if (mine.isNotEmpty() && Exits.byCode(mine)?.routed == true && mine in got && lineOk && !searching) {
            if (got.getValue(mine) <= 0) {
                exitFails++
                if (exitFails >= 2 && System.currentTimeMillis() > exitWaitUntil && !exitDown) { exitDown = true; render() }
            } else if (exitFails > 0 || exitDown) { exitFails = 0; exitDown = false; render() }
        }
        sheetFill?.invoke()
    }

    /** Every 30 s while connected on a country of its own: its probe through the line in use (the chip's watch runnable calls this every 10 s). */
    private fun maybeWatchExit() {
        if (mainViewModel.isRunning.value != true) return
        val mine = Exits.byCode(Exits.shown()) ?: return
        if (!mine.routed) { if (exitDown) { exitDown = false; exitFails = 0; render() }; return }
        val now = System.currentTimeMillis()
        if (now - exitWatchedAt < 30_000L) return
        exitWatchedAt = now
        measureExits(listOfNotNull(mine, Exits.controlCode()?.let { Exits.byCode(it) }))   // with the box itself as the control
    }

    /** "Keep waiting": the red state put away for ten minutes; the country stays chosen. */
    private fun keepWaiting() {
        exitWaitUntil = System.currentTimeMillis() + 600_000L
        exitDown = false; exitFails = 0
        render()
    }

    /** The device limit (3.0.0): the box refused the link because this subscription is on more phones than allowed. */
    private fun showDevicesLimit(raw: String) {
        val p = raw.split(",")
        val limit = p.getOrNull(0)?.toIntOrNull() ?: 0
        val active = p.getOrNull(1)?.toIntOrNull() ?: 0
        if (isFinishing) return
        val text = getString(R.string.etha_devices_text, active, limit)
        devicesDialog?.takeIf { it.isShowing }?.let { it.setMessage(text); return }   // one dialog, its numbers kept fresh
        val now = System.currentTimeMillis()
        if (now - devicesShownAt < 600_000L) return   // told ten minutes ago; the engine asks the box again every few minutes while it searches
        devicesShownAt = now
        devicesDialog = AlertDialog.Builder(this)
            .setTitle(R.string.etha_devices_title)
            .setMessage(text)
            .setPositiveButton(R.string.etha_devices_bot) { _, _ -> Utils.openUri(this, AppConfig.ETHA_SUPPORT_URL) }
            .setNegativeButton(android.R.string.ok, null)
            .create().also { it.show() }
    }

    /**
     * The update screen (3.0.0): the box's lowest Android version is above this build (X-Etha-App-Min). It cannot be closed and comes back whenever
     * the app comes to the front.
     *
     * 3.1.1 — a way past it to Connect. Until 3.1.0 its one button was "Update", and the screen stood in front of Connect: a
     * phone that was not connected when it was told could not connect from the app — and the update itself comes through
     * the connection (the direct build's download says "Connect first"; Google Play does not load in Iran without one). Of
     * the 19 Android phones of paying subscriptions still below 3.1.0 two days after it was forced, six had carried until
     * the day they were told and nothing since. While the VPN is down the screen now says "connect first" and has a Connect
     * button beside Update; it steps aside while that connect is on its way and is back with its outcome — connected, as
     * the screen it always was.
     */
    private fun maybeShowUpdate() {
        if (isFinishing || isDestroyed || !Exits.updateDue()) return
        val running = mainViewModel.isRunning.value == true
        if (!running && (connecting || restarting)) return          // a connect or a restart is on its way: back with its outcome
        // Connect is offered only once the VPN has been down for a moment. The first frames after the app opens and every restart
        // of the core read "not running" too, and a start sent into a core that runs takes the VPN down (the service builds its
        // interface again, finds the core running and stops everything). Until then the screen is the one of before.
        val now = SystemClock.elapsedRealtime()
        val offline = Exits.updateOffersConnect(running, downSince, now)
        if (!running && !offline && !updateRecheck) {
            updateRecheck = true
            val downFor = if (downSince == 0L) 0L else now - downSince
            binding.root.postDelayed({ updateRecheck = false; maybeShowUpdate() }, maxOf(50L, Exits.UPDATE_CONNECT_AFTER_MS - downFor + 50L))
        }
        updateDialog?.takeIf { it.isShowing }?.let { updateForm(it, offline); return }
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.etha_update_title)
            .setMessage(R.string.etha_update_text)
            .setCancelable(false)
            // a button's listener runs before its dialog is gone: the dialog is forgotten first, so that whatever comes next
            // raises a new one instead of dressing the one that is leaving
            .setPositiveButton(R.string.etha_update_now) { _, _ -> updateDialog = null; Updates.open(this) }
            .setNeutralButton(R.string.etha_connect) { _, _ -> updateDialog = null; connectPastUpdate() }
            .show()
        updateDialog = dialog
        updateForm(dialog, offline)
    }

    /** The screen's two forms, changed in place: the VPN up, or not yet known to be down — the text and the one button of before;
     *  down — "connect first", and Connect beside Update. */
    private fun updateForm(dialog: AlertDialog, offline: Boolean) {
        dialog.setMessage(getString(if (offline) R.string.etha_update_text_offline else R.string.etha_update_text))
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.isVisible = offline
    }

    /** The update screen while it is up: for the screen test (HomeScreenTest), which reads its text and its buttons. */
    fun updateScreen(): AlertDialog? = updateDialog?.takeIf { it.isShowing }

    /** Connect, from the update screen — never into a core that runs or is being restarted. Whatever does not start a connect
     *  (no subscription, no line, the VPN up after all) brings the screen back. */
    private fun connectPastUpdate() {
        if (mainViewModel.isRunning.value != true && !restarting) onConnectClick()
        if (!connecting) maybeShowUpdate()
    }

    /** "Update the app" (3.1.0, the operator's design): a small frosted button at the start of the toolbar, in the app name's
     *  place, shown while the store this build came from carries a newer version — the box's word in its last answer
     *  (X-Etha-App-Latest), or the direct build's own daily check. One tap goes where every update goes (Updates.open). */
    private fun setupUpdatePill() {
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar) ?: return
        val pill = layoutInflater.inflate(R.layout.view_update_pill, toolbar, false)
        pill.setOnClickListener { Updates.open(this) }
        toolbar.addView(pill)
        updatePill = pill
    }

    private fun showUpdatePill() {
        val pill = updatePill ?: return
        val show = Exits.updateAvailable() || updateResult?.hasUpdate == true
        if (pill.isVisible == show) return
        pill.isVisible = show
        supportActionBar?.setDisplayShowTitleEnabled(!show)
    }

    // ---------------------------------------------------------------- the rating ask

    /**
     * A connection the customer made that works (its first measured time landed) counts towards the rating ask;
     * RatePrompt says when one is due — rarely, and never after a failure. The stars themselves are on the store's
     * page: "Rate" opens it, "Not now" waits for the next round.
     */
    private fun askForRating() {
        if (!RatePrompt.connected() || isFinishing || isDestroyed) return
        RatePrompt.asked()
        AlertDialog.Builder(this)
            .setTitle(R.string.etha_rate_app)
            .setMessage(R.string.etha_rate_ask)
            .setPositiveButton(R.string.etha_rate_do) { _, _ ->
                RatePrompt.done()
                Updates.rate(this)
            }
            .setNegativeButton(R.string.etha_rate_later, null)
            .show()
    }

    // ---------------------------------------------------------------- updates

    private fun checkForUpdateDaily() {
        if (Updates.isPlay()) return          // Google Play keeps the app current
        val last = MmkvManager.decodeSettingsLong(AppConfig.PREF_ETHA_LAST_UPDATE_CHECK, 0L)
        if (System.currentTimeMillis() - last < AppConfig.ETHA_UPDATE_CHECK_MS) return
        lifecycleScope.launch {
            try {
                val result = UpdateCheckerManager.checkForUpdate()
                MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LAST_UPDATE_CHECK, System.currentTimeMillis())
                if (!result.hasUpdate && result.error == null) {
                    MmkvManager.encodeSettings(AppConfig.PREF_ETHA_DIRECT_LATEST, "")   // the check answered and offers nothing (a version withdrawn): the button goes
                }
                if (result.hasUpdate) {
                    updateResult = result
                    result.latestVersion?.let { MmkvManager.encodeSettings(AppConfig.PREF_ETHA_DIRECT_LATEST, it) }   // the Update button outlives this activity
                    showUpdatePill()
                    binding.tvUpdate.isVisible = true
                    binding.tvUpdate.text = if (result.mandatory) {
                        getString(R.string.etha_update_required)
                    } else {
                        getString(R.string.etha_update_available, result.latestVersion)
                    }
                }
            } catch (e: Exception) {
                LogUtil.w(AppConfig.TAG, "Update check skipped: ${e.message}")
            }
        }
    }

    // ---------------------------------------------------------------- menu

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_home, menu)
        // 3.1.0: the action is a view of its own (the menu button, a frosted square): its tap is the item's
        menu.findItem(R.id.etha_settings)?.let { item -> item.actionView?.setOnClickListener { onOptionsItemSelected(item) } }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.etha_settings -> {
            requestActivityLauncher.launch(Intent(this, EthaSettingsActivity::class.java))
            true
        }
        else -> super.onOptionsItemSelected(item)
    }
}
