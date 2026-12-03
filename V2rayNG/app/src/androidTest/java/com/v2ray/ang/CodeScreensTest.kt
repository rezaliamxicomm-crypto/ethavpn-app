package com.v2ray.ang

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.v2ray.ang.dto.entities.SubscriptionItem
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.EthaSubscription
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.ui.EthaSettingsActivity
import com.v2ray.ang.ui.HomeActivity
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * 4.0.0 seen on a real Android — the same emulators as the Servers sheet and Home (ci/sheet-test.sh): what "a code in place
 * of the link" adds to the screen. The empty card's wording (a code, not a link), the box a Paste without a code opens — the
 * settings open it too —, and the two settings rows for a phone that already holds a subscription: in English and in Farsi,
 * with a screenshot of each for the operator. And what no screen shows: the newest subscription taking the old one's place
 * on the phone's own storage (EthaSubscription.settle; its rule, afterImport, is a JVM test).
 *
 * Nothing here asks the network: the accounts are made up — lines on documentation addresses under links of our own form
 * with tokens no account has — and nothing is imported through a fetch. Everything is taken away again after each test.
 */
@RunWith(AndroidJUnit4::class)
class CodeScreensTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val out: File by lazy { File(inst.targetContext.filesDir, "sheet-test").apply { mkdirs() } }
    private val made = listOf("ui-code-a", "ui-code-b", "ui-code-c")
    private fun link(c: Char) = "https://${AppConfig.ETHA_SUB_HOST}${AppConfig.ETHA_SUB_PATH}${c.toString().repeat(32)}"

    @Before
    fun quiet() {
        if (Build.VERSION.SDK_INT >= 33) {
            inst.uiAutomation.grantRuntimePermission(inst.targetContext.packageName, "android.permission.POST_NOTIFICATIONS")
        }
        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LAST_UPDATE_CHECK, System.currentTimeMillis())   // no daily update check
        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_APP_MIN, "")                                       // no update screen
        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_APP_LATEST, "")
        made.forEach { MmkvManager.removeSubscription(it) }
    }

    @After
    fun away() {
        made.forEach { MmkvManager.removeSubscription(it) }
        MmkvManager.setSelectServer("")
        MmkvManager.encodeSettings(AppConfig.PREF_LANGUAGE, "auto")
        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINES_CHANGED, false)
    }

    private fun onScreen(v: View): Rect {
        val at = IntArray(2); v.getLocationOnScreen(at)
        return Rect(at[0], at[1], at[0] + v.width, at[1] + v.height)
    }

    private fun seen(v: View): Rect {
        val r = Rect()
        return if (v.isShown && v.getGlobalVisibleRect(r)) r else Rect()
    }

    private fun whole(v: View): Boolean = seen(v).let { s -> s.width() == v.width && s.height() == v.height && v.width > 0 && v.height > 0 }

    private fun texts(v: View, into: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView && v.isShown && v.text.isNotBlank()) into.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), into)
        return into
    }

    private fun shot(name: String) {
        try {
            val bmp: Bitmap = inst.uiAutomation.takeScreenshot() ?: return
            FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (e: Exception) {
            File(out, "$name.txt").writeText("no screenshot: $e\n")
        }
    }

    private fun report(tag: String, text: List<String>, problems: List<String>, good: String) {
        File(out, "$tag.txt").writeText((text + (if (problems.isEmpty()) "RESULT: $good" else "RESULT: FAILED\n   " + problems.joinToString("\n   "))).joinToString("\n") + "\n")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** A made-up account with three lines; [endedDaysAgo] > 0 puts its expiry in the past. */
    private fun account(guid: String, c: Char, endedDaysAgo: Int = 0, lines: Boolean = true) {
        val now = System.currentTimeMillis()
        MmkvManager.encodeSubscription(
            guid,
            SubscriptionItem(
                remarks = "EthaVPN", url = link(c), lastUpdated = now - 5 * 60_000L, download = 3_200_000_000L, total = 20_000_000_000L,
                expire = if (endedDaysAgo > 0) now / 1000 - endedDaysAgo * 86_400L else now / 1000 + 21 * 86_400L, infoUpdated = now
            )
        )
        if (!lines) return
        val text = listOf("FRA1" to "192.0.2.11", "FRA2" to "198.51.100.12", "ALI1-a" to "203.0.113.13").joinToString("\n") { (label, ip) ->
            "vless://00000000-0000-4000-8000-00000000000${guid.last().code % 10}@$ip:443?encryption=none&flow=xtls-rprx-vision&security=reality&sni=example.com&fp=chrome" +
                "&pbk=${"A".repeat(43)}&sid=ab&type=tcp#EthaVPN-REALITY-relay-$label-443"
        }
        AngConfigManager.importBatchConfig(text, guid, false)
    }

    // ---------------------------------------------------------------- the empty card

    private fun emptyCard(name: String, language: String, paste: String, hint: String, scan: String) {
        val tag = "$name-api${Build.VERSION.SDK_INT}"
        MmkvManager.encodeSettings(AppConfig.PREF_LANGUAGE, language)
        val text = ArrayList<String>(); val problems = ArrayList<String>()
        try {
            ActivityScenario.launch(HomeActivity::class.java).use { scenario ->
                SystemClock.sleep(2_000)
                inst.waitForIdleSync()
                scenario.onActivity { a ->
                    text.add("The empty card in '$language'; Android API ${Build.VERSION.SDK_INT}")
                    val card = a.findViewById<View>(R.id.card_empty)
                    if (card == null || !card.isShown) { problems.add("the empty card is not shown on a phone without a subscription"); return@onActivity }
                    val said = texts(card)
                    text.add("   it says: " + said.joinToString(" | ") { "'$it'" })
                    if (hint !in said) problems.add("the hint is not '$hint'")
                    for ((what, id, label) in listOf(Triple("Paste", R.id.btn_paste, paste), Triple("Scan", R.id.btn_scan, scan))) {
                        val b = a.findViewById<TextView>(id)
                        if (b == null || !b.isShown) { problems.add("the $what button is not shown"); continue }
                        text.add("   $what button ${onScreen(b).toShortString()}: '${b.text}'")
                        if (!b.text.toString().equals(label, ignoreCase = true)) problems.add("the $what button says '${b.text}', not '$label'")
                        if (!whole(b)) problems.add("the $what button is cut off")
                        if (!b.hasOnClickListeners()) problems.add("the $what button takes no tap")
                    }
                    if (said.any { it.contains("link", ignoreCase = true) || it.contains("لینک") }) problems.add("the card still speaks of a link")
                }
                shot(tag)
            }
        } catch (e: Throwable) {
            problems.add("the test itself failed: $e")
        }
        report(tag, text, problems, "the empty card asks for a code")
    }

    @Test
    fun theEmptyCardAsksForACodeInEnglish() = emptyCard("code-empty-en", "en", "Paste code", "👇 Tap Paste code — that's all.", "Scan QR code")

    @Test
    fun theEmptyCardAsksForACodeInFarsi() = emptyCard("code-empty-fa", "fa", "چسباندن کد", "👇 روی «چسباندن کد» بزنید؛ همین.", "اسکن کد QR")

    // ---------------------------------------------------------------- the box (from the settings' row, on a phone that holds a subscription)

    private fun box(name: String, language: String, title: String, body: String, add: String, telegram: String) {
        val tag = "$name-api${Build.VERSION.SDK_INT}"
        MmkvManager.encodeSettings(AppConfig.PREF_LANGUAGE, language)
        account(made[0], 'a')
        val text = ArrayList<String>(); val problems = ArrayList<String>()
        try {
            val intent = Intent(inst.targetContext, HomeActivity::class.java).putExtra(HomeActivity.EXTRA_ASK, HomeActivity.ASK_BOX)
            ActivityScenario.launch<HomeActivity>(intent).use { scenario ->
                SystemClock.sleep(2_500)
                inst.waitForIdleSync()
                scenario.onActivity { a ->
                    text.add("The box to put a code in, in '$language', opened as the settings' row opens it; Android API ${Build.VERSION.SDK_INT}")
                    val dialog = a.linkBox()
                    if (dialog == null) { problems.add("the box is not up"); return@onActivity }
                    val heading = dialog.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString().orEmpty()
                    val message = dialog.findViewById<TextView>(android.R.id.message)?.text?.toString().orEmpty()
                    text.add("   title '$heading'")
                    text.add("   text '$message'")
                    if (heading != title) problems.add("the title says '$heading', not '$title'")
                    if (message != body) problems.add("the text says '$message', not '$body'")
                    val buttons = listOf(Triple("Add", dialog.getButton(AlertDialog.BUTTON_POSITIVE), add), Triple("Open Telegram", dialog.getButton(AlertDialog.BUTTON_NEUTRAL), telegram),
                        Triple("Cancel", dialog.getButton(AlertDialog.BUTTON_NEGATIVE), null))
                    for ((what, button, label) in buttons) {
                        if (button == null || !button.isShown) { problems.add("the $what button is not shown"); continue }
                        text.add("   $what button ${onScreen(button).toShortString()}: '${button.text}'")
                        if (label != null && !button.text.toString().equals(label, ignoreCase = true)) problems.add("the $what button says '${button.text}', not '$label'")
                        if (!whole(button)) problems.add("the $what button is cut off")
                    }
                    val shown = buttons.mapNotNull { it.second }.filter { it.isShown }
                    for (i in shown.indices) for (j in i + 1 until shown.size) {
                        if (Rect.intersects(onScreen(shown[i]), onScreen(shown[j]))) problems.add("two of the box's buttons lie on each other")
                    }
                    if (EthaSubscription.find()?.guid != made[0]) problems.add("opening the box changed the subscription the phone holds")
                }
                shot(tag)
            }
        } catch (e: Throwable) {
            problems.add("the test itself failed: $e")
        }
        report(tag, text, problems, "the box asks for a code and keeps its three buttons apart")
    }

    @Test
    fun theBoxAsksForACodeInEnglish() = box("code-box-en", "en", "Add your code",
        "No code was found to paste. Paste or type it here, or open Telegram, tap ⚡ in the bot and come back.", "Add", "Open Telegram")

    @Test
    fun theBoxAsksForACodeInFarsi() = box("code-box-fa", "fa", "کد اشتراک خود را اضافه کنید",
        "کدی برای چسباندن پیدا نشد. آن را همین‌جا بچسبانید یا بنویسید، یا تلگرام را باز کنید، در ربات روی ⚡ بزنید و برگردید.", "افزودن", "باز کردن تلگرام")

    // ---------------------------------------------------------------- the settings' two rows

    private fun settingsRows(name: String, language: String, codeTitle: String, codeHint: String, scanTitle: String, scanHint: String) {
        val tag = "$name-api${Build.VERSION.SDK_INT}"
        MmkvManager.encodeSettings(AppConfig.PREF_LANGUAGE, language)
        val text = ArrayList<String>(); val problems = ArrayList<String>()
        try {
            ActivityScenario.launch(EthaSettingsActivity::class.java).use { scenario ->
                SystemClock.sleep(1_500)
                inst.waitForIdleSync()
                scenario.onActivity { a ->
                    // the rows are below the first screen on a small phone: the page is scrolled so that both are on it
                    val scan = a.findViewById<View>(R.id.layout_scan)
                    var p = scan?.parent
                    while (p != null && p !is ScrollView) p = p.parent
                    (p as? ScrollView)?.let { s -> s.scrollTo(0, maxOf(0, (scan?.bottom ?: 0) - s.height + 8)) }
                }
                SystemClock.sleep(600)
                inst.waitForIdleSync()
                scenario.onActivity { a ->
                    text.add("The settings in '$language'; Android API ${Build.VERSION.SDK_INT}")
                    for ((what, id, want) in listOf(Triple("Add a code", R.id.layout_code, listOf(codeTitle, codeHint)), Triple("Scan", R.id.layout_scan, listOf(scanTitle, scanHint)))) {
                        val row = a.findViewById<View>(id)
                        if (row == null || !row.isShown) { problems.add("the $what row is not shown"); continue }
                        val said = texts(row)
                        text.add("   $what row ${onScreen(row).toShortString()}: " + said.joinToString(" | ") { "'$it'" })
                        if (said != want) problems.add("the $what row says $said, not $want")
                        if (!whole(row)) problems.add("the $what row is cut off")
                        if (!row.hasOnClickListeners()) problems.add("the $what row takes no tap")
                    }
                    val delete = a.findViewById<View>(R.id.layout_delete)
                    val scan = a.findViewById<View>(R.id.layout_scan)
                    if (delete != null && scan != null && delete.top < scan.bottom) problems.add("Delete account does not come after the two rows")
                }
                shot(tag)
            }
        } catch (e: Throwable) {
            problems.add("the test itself failed: $e")
        }
        report(tag, text, problems, "the settings have the two rows, whole and in their place")
    }

    @Test
    fun theSettingsHaveTheTwoRowsInEnglish() = settingsRows("code-settings-en", "en", "Add a subscription code",
        "Paste or type a code from the bot. It takes the place of the subscription on this phone", "Scan QR code",
        "Scan a code from another screen. It takes the place of the subscription on this phone")

    @Test
    fun theSettingsHaveTheTwoRowsInFarsi() = settingsRows("code-settings-fa", "fa", "افزودن کد اشتراک",
        "کدی را که از ربات گرفته‌اید بچسبانید یا بنویسید. جای اشتراک فعلی این گوشی را می‌گیرد", "اسکن کد QR",
        "کد را از صفحه‌ی دیگری اسکن کنید. جای اشتراک فعلی این گوشی را می‌گیرد")

    // ---------------------------------------------------------------- the storage: the newest subscription takes the old one's place

    @Test
    fun theNewestSubscriptionTakesTheOldOnesPlaceOnThePhone() {
        val tag = "code-settle-api${Build.VERSION.SDK_INT}"
        val text = ArrayList<String>(); val problems = ArrayList<String>()
        fun ours() = MmkvManager.decodeSubscriptions().filter { EthaSubscription.isSubLink(it.subscription.url) }.map { it.guid }
        try {
            account(made[0], 'a', endedDaysAgo = 3)                      // the subscription that ended, with its lines
            account(made[1], 'b')                                        // the next one, just taken: stored behind it, with lines
            val oldLine = MmkvManager.decodeServerList(made[0]).firstOrNull().orEmpty()
            MmkvManager.setSelectServer(oldLine)                         // the chosen line is one of the old account's
            MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINES_CHANGED, false)
            text.add("before: the phone's subscriptions of ours ${ours()}, the one Home shows '${EthaSubscription.find()?.guid}', lines ${made.map { MmkvManager.decodeServerList(it).size }}")
            if (EthaSubscription.find()?.guid != made[0]) problems.add("the test's own start is wrong: Home would not show the ended subscription first")
            if (!EthaSubscription.ended(MmkvManager.decodeSubscriptions().first { it.guid == made[0] }.subscription)) problems.add("the ended subscription is not told as ended")

            val replaced = EthaSubscription.settle(link('b'), added = true)
            text.add("the new one arrived with lines: settle said $replaced; of ours ${ours()}, Home shows '${EthaSubscription.find()?.guid}', lines ${made.map { MmkvManager.decodeServerList(it).size }}, " +
                "chosen line '${MmkvManager.getSelectServer().orEmpty()}', restart asked ${MmkvManager.decodeSettingsBool(AppConfig.PREF_ETHA_LINES_CHANGED, false)}")
            if (!replaced) problems.add("settle did not say the account changed hands")
            if (ours() != listOf(made[1])) problems.add("the phone holds ${ours()}, not the new subscription alone")
            if (EthaSubscription.find()?.guid != made[1]) problems.add("Home would still show '${EthaSubscription.find()?.guid}'")
            if (MmkvManager.decodeServerList(made[0]).isNotEmpty()) problems.add("the old account's lines are still stored")
            if (MmkvManager.decodeServerList(made[1]).size != 3) problems.add("the new account's lines did not stay whole")
            if (!MmkvManager.getSelectServer().isNullOrEmpty()) problems.add("the chosen line is still the old account's")
            if (!MmkvManager.decodeSettingsBool(AppConfig.PREF_ETHA_LINES_CHANGED, false)) problems.add("a running core would not be restarted")

            // an unknown code, a refusal, no network: the new one has no lines — it goes, and what the phone had stays
            MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINES_CHANGED, false)
            account(made[2], 'c', lines = false)
            val wrong = EthaSubscription.settle(link('c'), added = true)
            text.add("a code that brought no lines: settle said $wrong; of ours ${ours()}, Home shows '${EthaSubscription.find()?.guid}', restart asked ${MmkvManager.decodeSettingsBool(AppConfig.PREF_ETHA_LINES_CHANGED, false)}")
            if (wrong) problems.add("settle said the account changed hands for a code without lines")
            if (ours() != listOf(made[1])) problems.add("after a code without lines the phone holds ${ours()}")
            if (MmkvManager.decodeServerList(made[1]).size != 3) problems.add("a code without lines cost the working subscription its lines")
            if (MmkvManager.decodeSettingsBool(AppConfig.PREF_ETHA_LINES_CHANGED, false)) problems.add("a code without lines asked for a restart of the core")

            // the same account taken again (a renewal, a reinstall): nothing is removed
            val again = EthaSubscription.settle(link('b'), added = false)
            if (again || ours() != listOf(made[1])) problems.add("taking the held account again changed what the phone holds")
        } catch (e: Throwable) {
            problems.add("the test itself failed: $e")
        }
        report(tag, text, problems, "the newest subscription takes the old one's place, and a code without lines takes nothing")
    }

    // ---------------------------------------------------------------- the box, with a code already copied (found on 4.0.0, 2026-12-03)

    private fun shell(cmd: String) {
        try { ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(cmd)).use { it.readBytes() } } catch (_: Throwable) { }
    }

    /**
     * The operator's walk on 4.0.0, the step that closed the app: a phone that holds a subscription, Home → the settings, a
     * code on the clipboard, the row "Add a subscription code". Home opens the box, and the box takes what is copied the
     * moment it has the screen. It closed itself inside its own window's focus callback, and Android, back from the callback,
     * went on to use the window it had just lost: the app was killed. Here: the same screens and the same taps — the app is
     * still there afterwards, and the box is gone.
     * The take ends in a fetch, so the emulator is off its networks for this test: nothing here asks the network.
     */
    @Test
    fun theBoxTakesACodeThatIsAlreadyCopiedAndTheAppLives() {
        val tag = "code-box-copied-api${Build.VERSION.SDK_INT}"
        MmkvManager.encodeSettings(AppConfig.PREF_LANGUAGE, "en")
        account(made[0], 'a', lines = false)      // held, in its days, without lines: the take ends in a word, not in a Connect (no VPN question on the screen)
        val text = ArrayList<String>(); val problems = ArrayList<String>()
        fun <T> resumed(c: Class<T>): T? = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance(c).firstOrNull()
        var started: HomeActivity? = null
        shell("svc wifi disable"); shell("svc data disable")
        try {
            SystemClock.sleep(1_500)
            // Home by the instrumentation itself, not by an ActivityScenario: the settings' row hands Home another intent, and
            // a scenario no longer knows the screen it started once that screen's intent is not the one it was started with
            val home = inst.startActivitySync(Intent(inst.targetContext, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as HomeActivity
            started = home
            SystemClock.sleep(2_000)
            inst.waitForIdleSync()
            inst.runOnMainSync { home.startActivity(Intent(home, EthaSettingsActivity::class.java)) }
            SystemClock.sleep(2_000)
            inst.waitForIdleSync()
            var tapped = false
            inst.runOnMainSync {
                val settings = resumed(EthaSettingsActivity::class.java)
                if (settings == null) { problems.add("the settings are not on the screen"); return@runOnMainSync }
                // copied while a screen of ours has the focus, as the customer copies it in Telegram and comes back
                (settings.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", "a".repeat(32)))
                text.add("A phone that holds a subscription: Home, the settings, a code on the clipboard, the row \"Add a subscription code\" tapped; Android API ${Build.VERSION.SDK_INT}")
                settings.findViewById<View>(R.id.layout_code).performClick()
                tapped = true
            }
            if (tapped) {
                SystemClock.sleep(5_000)
                inst.waitForIdleSync()
                inst.runOnMainSync {
                    val h = resumed(HomeActivity::class.java)
                    if (h == null) { problems.add("Home is not on the screen after the settings' row"); return@runOnMainSync }
                    text.add("   the app is alive and Home is back; the box is ${if (h.linkBox() == null) "gone: it took what was copied" else "still up"}")
                    if (h.linkBox() != null) problems.add("the box is still up: it did not take the code that was copied")
                    // nothing of this test stays on the clipboard for the next one (written while a screen of ours has the focus)
                    (h.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("", ""))
                }
                shot(tag)
                if (EthaSubscription.find()?.guid != made[0]) problems.add("the phone no longer holds its subscription")
            }
        } catch (e: Throwable) {
            problems.add("the test itself failed: $e")
        } finally {
            val h = started
            if (h != null) { try { inst.runOnMainSync { h.finish() } } catch (_: Throwable) { } }
            shell("svc wifi enable"); shell("svc data enable")
        }
        report(tag, text, problems, "the box takes the code that is already copied, closes, and the app goes on")
    }
}
