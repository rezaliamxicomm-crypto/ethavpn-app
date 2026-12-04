package com.v2ray.ang.handler

/**
 * What Auto measured, for the box: the header X-Etha-Lines on the next subscription fetch (the API stores it as one
 * row of line_reports; the panel shows it — the customer sees no line name). Pure; covered by JVM unit tests.
 *
 *     v=1;t=<epoch s>;trig=<connect|first|auto|failover|manual|network|search>;use=<label>;sw=<0|1>;r=<kbps>;l=<label>:<ms>,<label>:-1,…;c=<label>:<ms>,…;p=<label>:<got>/<want>/<ms>/<why>/<end>,…
 *
 * `r` (2.1): the best five-second download rate seen on the line in use during the pass, in kbps, when any (the passive
 * throughput figure for the box's ranking; a latency probe cannot see a slow line). `c` (2.1.1): the connect time of each
 * line that was measured — its first request, handshakes and all — beside `l`'s warm round trip; only lines with one. `p` (2.1.2):
 * the pulls since the last report — `want` KB of the box's blob asked through the line, `got` the KB that came, `ms` how long it took
 * or ran, `why` c (at Connect) | s (a stall whose HEAD passed) | w (before a switch) | h (the box called the line dead), `end` how
 * it ended — f every byte came, i the bytes stopped (no byte for the stall window: the line answers but carries nothing), w the
 * window ran out with bytes still coming (slow, but carrying), e no answer at all; at most MAX_PULLS, the newest kept.
 *
 * A label is the line's name without its "EthaVPN-" prefix (REALITY-relay-FRA9-443, XHTTP-api-CleanIP1-443); a line
 * named otherwise is left out. ms -1 = no answer. The header stays under 4 KB (at most 64 lines).
 */
object EthaReport {
    const val PREFIX = "EthaVPN-"
    const val MAX_LINES = 64
    const val MAX_PULLS = 16

    /** One pull (2.1.2): the line's label, the KB that came, the KB asked, the time, why, how it ended (f | i | w | e; "" = f when every
     *  byte came, else i). */
    data class Pull(val label: String, val got: Int, val want: Int, val ms: Long, val why: String, val end: String = "") {
        /** The line carries: every byte came, or the window ran out with bytes still coming. */
        val carries: Boolean get() = endLetter == "f" || (endLetter == "w" && got > 0)
        val endLetter: String get() = end.take(1).ifEmpty { if (got >= want) "f" else "i" }
    }
    private val LABEL = Regex("[A-Za-z0-9._-]{1,48}")

    /** The line's label for the box, or null when the line is not one of ours. */
    fun label(remarks: String?): String? {
        val r = remarks?.trim() ?: return null
        if (!r.startsWith(PREFIX)) return null
        val l = r.removePrefix(PREFIX)
        return if (LABEL.matches(l)) l else null
    }

    /**
     * The header. `results`: (remarks, ms) in the subscription's order, -1 failed, 0 not measured (left out);
     * null when nothing measured was one of our lines.
     */
    fun build(nowMs: Long, trigger: String, inUseRemarks: String?, switched: Boolean, results: List<Pair<String, Long>>, rateKbps: Long = 0L,
              colds: Map<String, Long> = emptyMap(), pulls: List<Pull> = emptyList()): String? {
        val items = results.mapNotNull { (remarks, ms) ->
            val l = label(remarks) ?: return@mapNotNull null
            if (ms == 0L) null else "$l:${if (ms < 0) -1 else ms}"
        }.take(MAX_LINES)
        if (items.isEmpty()) return null
        val named = items.map { it.substringBeforeLast(':') }.toSet()
        val cold = results.mapNotNull { (remarks, _) ->
            val l = label(remarks) ?: return@mapNotNull null
            val c = colds[remarks] ?: return@mapNotNull null
            if (l in named && c > 0) "$l:$c" else null
        }
        val use = label(inUseRemarks).orEmpty()
        val rate = if (rateKbps > 0) ";r=$rateKbps" else ""
        val c = if (cold.isEmpty()) "" else ";c=${cold.joinToString(",")}"
        val p = pulls.filter { LABEL.matches(it.label) && it.want > 0 }.takeLast(MAX_PULLS)
            .joinToString(",") { "${it.label}:${maxOf(0, it.got)}/${it.want}/${maxOf(0L, it.ms)}/${it.why.take(1).ifEmpty { "o" }}/${it.endLetter}" }
            .let { if (it.isEmpty()) "" else ";p=$it" }
        return "v=1;t=${nowMs / 1000};trig=$trigger;use=$use;sw=${if (switched) 1 else 0}$rate;l=${items.joinToString(",")}$c$p"
    }

    /** The report as the fetch sends it (3.0.2): with whether the VPN is up at that moment — `;on=1` or `;on=0`. A report is
     *  the tunnel's last word and rides on the next fetch, which may come after the VPN was switched off: without this the box
     *  cannot tell a phone that is cut from one that was put away. The box ignores a key it does not know. Empty stays empty. */
    fun withVpn(report: String, vpnUp: Boolean): String = if (report.isEmpty()) "" else "$report;on=${if (vpnUp) 1 else 0}"

    /** A beat this old still says "up": the engine writes one every twenty seconds while it ticks (4.0.2). */
    const val BEAT_FRESH_MS = 90_000L

    /** Pure (4.0.2): the tunnel's beat as it is stored — "<boot>:<awake ms>": the boot's number (EthaNetwork.bootCount; 0
     *  where the system does not say) and the awake clock's reading (SystemClock.uptimeMillis) when the engine last ticked. */
    fun beat(boot: Int, awakeMs: Long): String = "$boot:$awakeMs"

    /** Pure (4.0.2): is the tunnel up, by its own word? [beat]: the stored text (above), "" once the engine stopped
     *  (AppConfig.PREF_ETHA_TUNNEL_BEAT); [boot] and [nowAwakeMs]: the same two readings now — one clock and one number for
     *  both of the app's processes. Up: the same boot, and a beat at most BEAT_FRESH_MS of awake time old. The awake clock
     *  stands still while the phone sleeps, as the engine does: a beat is as fresh in the second the phone wakes as it was
     *  when it fell asleep. The report's `on` was read from the app's active network until 4.0.1, which is never the VPN: the
     *  app's own package is left out of the tunnel, so every Android report said 0. A tunnel whose process was killed without
     *  a word goes on reading "up" for BEAT_FRESH_MS of awake time. */
    fun tunnelUp(beat: String?, boot: Int, nowAwakeMs: Long): Boolean {
        val parts = beat?.trim()?.split(':') ?: return false
        if (parts.size != 2) return false
        val b = parts[0].toIntOrNull() ?: return false
        val at = parts[1].toLongOrNull() ?: return false
        return b == boot && nowAwakeMs - at in 0L..BEAT_FRESH_MS
    }

    /** The report with what 4.0.2's two rules did since the tunnel's engine started — `;k=<asked>/<stayed>/<answering>/<since>`:
     *  failed tests of the line in use asked again because bytes were coming back through the tunnel; of them the times the
     *  line answered and stayed; sweeps in which the line in use answered and stayed although another line had answered
     *  sooner; and the second (epoch) that engine started. TOTALS since then, in every report: the box takes the last it holds
     *  of each start, so a report carried twice (one header rides every way of a fetch, and a fetch that is not ours to clear
     *  leaves it standing) or never miscounts nothing. Moves that never happened leave no other trace: without this the box
     *  could not tell whether the rules do anything. Nothing done: nothing added. The box ignores a key it does not know.
     *  Empty stays empty. */
    fun withCalm(report: String, k: IntArray, since: Long): String =
        if (report.isEmpty() || since <= 0 || k.all { it <= 0 }) report
        else "$report;k=" + k.joinToString("/") { it.coerceIn(0, 9999).toString() } + "/" + since.coerceAtMost(9_999_999_999L)

    /** Pure (3.1.1): the phone's state for a report — `scr` 1 with the screen on, `pw` 1 under the battery saver and 2 in Doze
     *  (the system holding apps back), 0 otherwise. */
    fun phoneState(screenOn: Boolean, saver: Boolean, doze: Boolean): String = "scr=${if (screenOn) 1 else 0};pw=${if (doze) 2 else if (saver) 1 else 0}"

    /** The report as it is kept (3.1.1): with what the phone itself was like when it was made — `net` 0 when the phone had no
     *  network of its own under the tunnel, 1 when it had ([net] null: the system could not say, the key is left out), and
     *  [state] (phoneState; "" leaves it out). A report in which no line answers used to read the same for a phone whose lines
     *  had died, one in a lift and one the system had put to sleep: the box could not tell them apart, and the day's sheet
     *  counted them all as cut. The box ignores a key it does not know. Empty stays empty. */
    fun withPhone(report: String, net: Boolean?, state: String): String =
        if (report.isEmpty()) "" else report + (if (net == null) "" else ";net=${if (net) 1 else 0}") + (if (state.isEmpty()) "" else ";$state")

    /** Pure: a kept report told that the phone's own network has gone since it was made — `net=1` becomes `net=0`; a report
     *  that says nothing of the network gets the key. A search begins seconds before the system gives a network up, and its
     *  report would otherwise ride the next fetch saying "a network". Empty stays empty. */
    fun netGone(report: String): String = when {
        report.isEmpty() -> ""
        Regex("(^|;)net=0(;|$)").containsMatchIn(report) -> report
        Regex("(^|;)net=1(;|$)").containsMatchIn(report) -> report.replace(Regex("(^|;)net=1(?=;|$)"), "\$1net=0")
        else -> "$report;net=0"
    }

    /** What identifies a line to the running core: its address, port, name and user id — not Cloudflare's ECH
     *  configuration of the hour, which rides in the share link and would make every refresh look like new lines. */
    data class LineKey(val server: String?, val port: String?, val remarks: String?, val userId: String?)

    /** One text for a set of lines: the same set → the same text, whatever the ids; a new user id (the box's
     *  "new user ID") is a change — the running core must take it. */
    fun fingerprint(lines: List<LineKey>): String =
        lines.map { "${it.server.orEmpty()}:${it.port.orEmpty()}:${it.remarks.orEmpty()}:${it.userId.orEmpty()}" }.sorted().joinToString("|")

    /** The user ids a fingerprint holds (each line's last field). 4.0.0: other addresses under the same id wait for a quiet
     *  moment (AutoCalm), but another id is another identity at the box — the id the running core dials with may be refused
     *  from that moment (the box's "new user ID", a phone given a new id) — so that change restarts the core at once. */
    fun userIds(fingerprint: String): Set<String> =
        fingerprint.split('|').mapNotNull { it.substringAfterLast(':', "").takeIf { id -> id.isNotEmpty() } }.toSet()
}
