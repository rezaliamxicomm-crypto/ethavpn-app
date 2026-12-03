package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig

/**
 * The rules of Auto — the same in both apps (the iOS app's AutoPolicy). The running core holds every line of the
 * subscription behind one balancer; the service measures the lines through that core (core/EthaAuto) as a trickle,
 * never in bursts, and holds the balancer to the best, so a change of line moves new connections only and cuts nothing
 * that is open. The numbers here are the policy's defaults; the service's header X-Etha-Auto ("round=180,failed=900,
 * idle=600,margin=15,floor=25,stall=4,timeout=5,conc=8,fresh=600,search=60,sfetch=300,pace=1,cur=30,jitter=10,dwell=90,
 * persist=2,cap=7200,warm=20,fover=1500,pull=128,pullcap=6,pullwin=15,alarm=0,calm=63,stallrate=16") replaces any of them on the next fetch, so they change without a release.
 */
data class AutoPolicy(
    /** every line measured once in this long, one probe at a time (the trickle), while the radio is warm or the app on screen */
    val roundSec: Int = 180,
    /** a line that failed its last probe is tried again after this long, doubling at each failure (LineHealth) */
    val failedRetrySec: Int = 900,
    /** no traffic for this long: idle — traffic returning probes the line in use and resumes the trickle at once */
    val idleSec: Int = 600,
    /** another line must beat the line in use by this share of its time… */
    val marginPct: Int = 15,
    /** …and by at least this many ms, to take over */
    val floorMs: Int = 25,
    /** bytes going out and none coming back for this long: the line in use and the best alternative are probed at once */
    val stallSec: Int = 4,
    /** one probe request's window; a line that does not answer within it counts as failed */
    val probeTimeoutSec: Int = 5,
    /** lines probed at once by a manual test (Test latency measures every line at once) */
    val concurrency: Int = 8,
    /** results younger than this are trusted at Connect */
    val freshSec: Int = 600,
    /** no line answers (the Searching state): every line probed again within this long, in use or not */
    val searchSec: Int = 60,
    /** …and the subscription fetched again this often, for lines the box may have replaced */
    val searchFetchSec: Int = 300,
    /** the first pass after Connect (and after a network change) goes best-known-first at this pace per step, two at a time */
    val firstPaceSec: Int = 1,
    /** the line in use is probed again this often while the app is on screen; otherwise its health is read from the traffic */
    val currentSec: Int = 30,
    /** each step of the trickle is the pace give or take this share, so the probes are not metronomic */
    val jitterPct: Int = 10,
    /** no latency-only move within this long of the last move (a failover ignores it) */
    val dwellSec: Int = 90,
    /** a latency-only move needs the candidate ahead by the margin at this many consecutive pass ends (one when ahead by twice the margin) */
    val persistPasses: Int = 2,
    /** a failed line's retry doubles from failedRetrySec at each failure up to this */
    val retryCapSec: Int = 7200,
    /** a steady step fires only while bytes moved within this long (the radio is up anyway) or the app is on screen */
    val warmSec: Int = 20,
    /** the window of the failover probes (the line in use and the best alternative together) */
    val failoverMs: Int = 1500,
    /** the pull (2.1.2): this many KB of the box's blob through a line — at Connect, on a stall whose HEAD passes, before a switch,
     *  when the box calls the line in use dead; a line that answers a HEAD and carries nothing fails it; 0 = never */
    val pullKb: Int = 128,
    /** at most this many pulls in any hour */
    val pullCapPerHour: Int = 6,
    /** a pull that has not finished within this long counts as not carrying */
    val pullWinSec: Int = 15,
    /** the stall alarm: 0 never fires (the default), 1 on — the key `alarm` (4.0.0). 3.1.1 and 3.1.2 read `stallon`, which
     *  the box has held at 0 since 2026-12-02: their alarm set off a chain that cost customers their line (AutoCalm). This
     *  version ends that chain and does not read their key — and ships with its own alarm OFF, the box turning it on
     *  (`alarm=1`) for this version alone. In two days of the field it fired some 140 times per 100 hours of use, and nothing
     *  in the box's logs shows it shortening a real loss of line: a line in use that was left and did not answer again came
     *  about once in 100 hours with the alarm and without, the standstill around it no shorter with it. What it is for —
     *  leaving within seconds a line that dies while the app is in the background, and the one way to notice a line that
     *  answers probes and carries nothing — is unproven, not disproven: it is switched on to find out, not shipped on. */
    val alarmOn: Int = 0,
    /** 4.0.0 — the box's way back: which of this version's line-keeping rules are in force (AutoCalm), as a sum. 1: a line left in
     *  a failover is judged before it is held as failed (off: held and reported at the move, as until 3.1.1). 2: nothing answers
     *  is looked at twice before it is a search (off: a search at the first sweep that finds no line). 4: other lines wait for a
     *  quiet moment (off: the core restarts on them at once). 7, the default: all three; 0: the engine keeps its line as 3.1.1
     *  did with its alarm off. Nothing here can be proved before phones run it — so each rule can be taken back from the box
     *  within the hour, without a release (`calm=<n>`; read again at each decision, so it reaches a tunnel that stays up).
     *  4.0.2 — three more: 8 a failed test of the line in use is asked again while the phone's own bytes pass, 16 a line in
     *  use that answers stays (it is not left for one that answered sooner), 32 a measurement the phone slept under is no
     *  measurement. 63, the default: all six. A box that knows the key up to 7 only (as it did when 4.0.2 was built) takes
     *  the three new ones back together by sending `calm=7`, which is 4.0.0's and 4.0.1's own default. */
    val calm: Int = 63,
    /** the slowest uplink the stall detector reckons with, kB a second (3.1.1): what the phone still holds gets this long to
     *  leave before its silence counts — 16 is 128 kbit/s. Lower: fewer alarms on slow uplinks, a dead line that was handed
     *  much is found later; higher: the other way. Nobody has measured the fleet's uplinks: the box can move it. */
    val stallRateKb: Int = 16,
) {
    val roundMs: Long get() = roundSec * 1000L
    val idleMs: Long get() = idleSec * 1000L
    val probeTimeoutMs: Long get() = probeTimeoutSec * 1000L
    val freshMs: Long get() = freshSec * 1000L
    val searchMs: Long get() = searchSec * 1000L
    val searchFetchMs: Long get() = searchFetchSec * 1000L
    val warmMs: Long get() = warmSec * 1000L
    val currentMs: Long get() = currentSec * 1000L
    val dwellMs: Long get() = dwellSec * 1000L
    val pullWinMs: Long get() = pullWinSec * 1000L
    val stallMs: Long get() = stallSec * 1000L
    /** `calm` 1: a line left in a failover is judged before it is held as failed. */
    val judgeSlow: Boolean get() = (calm and 1) != 0
    /** `calm` 2: nothing answers is looked at twice before it is a search. */
    val lookTwice: Boolean get() = (calm and 2) != 0
    /** `calm` 4: other lines from the box wait for a quiet moment. */
    val linesWait: Boolean get() = (calm and 4) != 0
    /** `calm` 8 (4.0.2): a failed test of the line in use is asked again while the phone's own bytes pass (AutoCalm.carried). */
    val askAgain: Boolean get() = (calm and 8) != 0
    /** `calm` 16 (4.0.2): a line in use that answers stays — the sweep does not leave it for one that answered sooner. */
    val answeringStays: Boolean get() = (calm and 16) != 0
    /** `calm` 32 (4.0.2): a measurement the phone slept under is no measurement (AutoCalm.sleptUnder). */
    val sleepAware: Boolean get() = (calm and 32) != 0

    /**
     * Should new connections move from the line in use (its last time, -1 failed, 0 not measured) to the best line
     * (bestMs > 0)? Yes when the line in use failed, or when the best is better by the margin — at least floorMs and
     * at least marginPct of the line in use, both times [factor] (2 for "clearly better"). A line not measured yet
     * keeps its connections until its own result is in.
     */
    fun shouldSwitch(currentMs: Long, bestMs: Long, factor: Long = 1): Boolean {
        if (bestMs <= 0) return false
        if (currentMs < 0) return true
        if (currentMs == 0L) return false
        val margin = maxOf(floorMs.toLong() * factor, currentMs * marginPct * factor / 100)
        return bestMs < currentMs - margin
    }

    /**
     * The line new connections should take, or null to stay: the lowest measured time (AutoSelect.best: an exact tie
     * goes to the earlier line) when the line in use failed or is beaten by the margin; never while pinned, never
     * without a measured line, and a line in use that is not among the candidates counts as failed. (The service's
     * decisions are AutoDecision's since 2.1; this is the app's test and the offline pick.)
     */
    fun target(current: String?, candidates: List<AutoSelect.Candidate>, pinned: Boolean): String? {
        if (pinned) return null
        val best = AutoSelect.best(candidates) ?: return null
        if (best == current) return null
        if (current == null) return best
        val currentMs = candidates.firstOrNull { it.guid == current }?.delayMs ?: -1L
        val bestMs = candidates.first { it.guid == best }.delayMs
        return if (shouldSwitch(currentMs, bestMs)) best else null
    }

    /**
     * One reading of the tunnel's TCP payload counters (TProxyService.payload; the iPhone's HevTunnel.payload): [up], what the
     * phone's apps have sent, handed to the core; [down], what the core has handed back for them; [answered], what `up` read
     * when payload last came back — or when the engine last forgave what waited (a verdict, a change of line, a search's end).
     * [waiting] — what was sent since — is still without an answer.
     */
    data class StallSample(val atMs: Long, val up: Long, val down: Long, val answered: Long) {
        val waiting: Long get() = maxOf(0L, up - answered)
    }

    /**
     * A stall (3.1.1): bytes have waited for an answer for stallSec — and for as long again as the phone itself may need to send
     * them — and not one byte has come back. Over the samples (oldest first, a second apart):
     *
     *  - the run: the samples since anything last came back; nothing (much) waiting now is no stall;
     *  - what the phone may still hold in its own buffers: what waits, or what was handed over in the last ten seconds (an answer
     *    says the far end is there, not that the buffers are empty). The tunnel counts a byte when it hands it to the core, and
     *    between the core and the air sit socket buffers that take a whole photo, or the first megabytes of an upload, in a
     *    tenth of a second; the far end cannot answer what has not left the phone;
     *  - hand-over that goes on although more than the buffers can hold (STALL_BUFFER_BYTES) is already held is the line taking
     *    bytes: what waited before it has left the phone, and the run begins again there;
     *  - the first sample of the run with STALL_MIN_UP_BYTES waiting has had stallSec plus the time the phone needs to send what
     *    it holds NOW at the slowest uplink reckoned with (stallRateKb), the buffers' size at most: then it is a stall.
     *
     * So: requests that go unanswered after a quiet spell — a line cut mid-flow, new connections that never come up — are a
     * stall stallSec and a fraction later; a photo or an upload gets the time its bytes need to leave; a burst after a quiet
     * spell is none (its bytes have not waited); retries slower than that uplink do not hide a dead line (what waits only grows;
     * unanswered bytes handed over faster than it, or megabytes sent again and again, put the verdict off — the probes find it). What it
     * cannot tell: a far end that takes longer than that to answer while nothing else comes back; an upload on an uplink
     * slower than the one reckoned with; a download cut while nothing is sent. Never with the box's `alarm` 0.
     *
     * Until 3.1.0 the rule compared two samples stallSec apart — "bytes up and none down between them", whenever in that
     * window the bytes had left — and read counters that are no word of a line. The core's inbound counters (Android): the
     * SOCKS inbound counts its own replies to every new connection as bytes down, and the core counts a connection it splices
     * only when it ends. The tunnel's packet counters (the iPhone): they count the tunnel's own TCP answers, which hid the
     * rule's haste for TCP and left blocked QUIC to set it off. Where the rule was live its verifying pull found the line
     * whole 44 times of 44 on Android and 99.3 % of 21,930 times on the iPhone (seven days to 2026-11-30).
     */
    fun stalled(samples: List<StallSample>, nowMs: Long): Boolean {
        if (alarmOn <= 0 || samples.size < 2) return false
        val last = samples.lastIndex
        val newest = samples[last]
        if (newest.waiting < STALL_MIN_UP_BYTES) return false
        var start = last
        while (start > 0 && samples[start - 1].down == newest.down) start--
        fun held(i: Int): Long {
            var k = i
            while (k > 0 && samples[k - 1].atMs >= samples[i].atMs - STALL_LATELY_MS) k--
            return maxOf(samples[i].waiting, samples[i].up - samples[maxOf(k - 1, 0)].up)
        }
        var first = start
        for (j in start + 1..last) if (samples[j].up - samples[j - 1].up >= STALL_FLOW_BYTES && held(j - 1) >= STALL_BUFFER_BYTES) first = j
        val waitingSince = (first..last).firstOrNull { samples[it].waiting >= STALL_MIN_UP_BYTES } ?: return false
        // …less the second the sampling itself costs (3 kB of requests are not made to wait a tick longer), three minutes at most
        val drainMs = (minOf(held(last), STALL_BUFFER_BYTES) * 1000L / (stallRateKb * 1024L) - STALL_TICK_MS).coerceIn(0L, STALL_DRAIN_MAX_MS)
        return nowMs - samples[waitingSince].atMs >= stallSec * 1000L + drainMs
    }

    companion object {
        const val STALL_MIN_UP_BYTES = 2048L
        const val STALL_FLOW_BYTES = 2048L                 // a hand-over of this much between two samples, with the buffers already full, is the line taking bytes
        const val STALL_BUFFER_BYTES = 2L * 1024 * 1024    // what the phone's own buffers between the core and the air are reckoned to hold at most
        const val STALL_LATELY_MS = 10_000L                // what was handed over this lately may still be in those buffers, answered or not
        const val STALL_TICK_MS = 1_000L                   // the sampling's own second, not charged twice
        const val STALL_DRAIN_MAX_MS = 180_000L            // the wait for what the phone holds is never longer than this, whatever the box's `stallrate`
        const val STALL_SAMPLES = 256                      // what the engine keeps: the longest `stall` (60 s), the longest wait, the look-back — held to that by a test
        val DEFAULT = AutoPolicy()

        /**
         * The header's "key=value" list over base: unknown keys ignored, each value clamped to its range, a value that
         * is no number ignored; null or blank leaves base as it is.
         */
        fun parse(header: String?, base: AutoPolicy = DEFAULT): AutoPolicy {
            if (header.isNullOrBlank()) return base
            var p = base
            for (part in header.split(',', ';')) {
                val kv = part.split('=', limit = 2)
                if (kv.size != 2) continue
                val v = kv[1].trim().toIntOrNull() ?: continue
                when (kv[0].trim().lowercase()) {
                    "round" -> p = p.copy(roundSec = v.coerceIn(30, 3600))
                    "failed" -> p = p.copy(failedRetrySec = v.coerceIn(30, 7200))
                    "idle" -> p = p.copy(idleSec = v.coerceIn(60, 7200))
                    "margin" -> p = p.copy(marginPct = v.coerceIn(0, 90))
                    "floor" -> p = p.copy(floorMs = v.coerceIn(0, 2000))
                    "stall" -> p = p.copy(stallSec = v.coerceIn(3, 60))
                    "timeout" -> p = p.copy(probeTimeoutSec = v.coerceIn(2, 30))
                    "conc" -> p = p.copy(concurrency = v.coerceIn(1, 64))
                    "fresh" -> p = p.copy(freshSec = v.coerceIn(0, 86400))
                    "search" -> p = p.copy(searchSec = v.coerceIn(15, 600))
                    "sfetch" -> p = p.copy(searchFetchSec = v.coerceIn(60, 3600))
                    "pace" -> p = p.copy(firstPaceSec = v.coerceIn(1, 30))
                    "cur" -> p = p.copy(currentSec = v.coerceIn(10, 300))
                    "jitter" -> p = p.copy(jitterPct = v.coerceIn(0, 50))
                    "dwell" -> p = p.copy(dwellSec = v.coerceIn(0, 3600))
                    "persist" -> p = p.copy(persistPasses = v.coerceIn(1, 10))
                    "cap" -> p = p.copy(retryCapSec = v.coerceIn(60, 86400))
                    "warm" -> p = p.copy(warmSec = v.coerceIn(5, 600))
                    "fover" -> p = p.copy(failoverMs = v.coerceIn(500, 10000))
                    "pull" -> p = p.copy(pullKb = v.coerceIn(0, 256))
                    "pullcap" -> p = p.copy(pullCapPerHour = v.coerceIn(0, 60))
                    "pullwin" -> p = p.copy(pullWinSec = v.coerceIn(5, 60))
                    "alarm" -> p = p.copy(alarmOn = v.coerceIn(0, 1))       // 4.0.0; `stallon` is 3.1.x's and is not read
                    "calm" -> p = p.copy(calm = v.coerceIn(0, 63))          // 4.0.0: the box's way back for the line-keeping rules (4.0.2: six of them)
                    "stallrate" -> p = p.copy(stallRateKb = v.coerceIn(4, 1024))
                }
            }
            return p
        }

        /** The policy in force on this phone: the service's last header over the defaults. */
        fun current(): AutoPolicy = parse(MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_AUTO_POLICY))
    }
}
