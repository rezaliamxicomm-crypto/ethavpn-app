package com.v2ray.ang.handler

/**
 * 4.0.0 — what keeps a phone on its line. Pure; the same in both apps (the iOS app's AutoCalm); AutoCalmTest.
 *
 * 3.1.1 made the stall alarm work, and the field showed what each alarm set off (two days, both apps, per 100 hours of
 * use): it fired some 140 times, on a line that then carried every byte 95–98 % of the times; each firing ran the
 * failover's short window, in which the line in use must answer by itself while any one of three backups is enough to
 * move — so phones that were awake left a healthy line three times as often as before, and of the lines left and
 * measured again within the hour five in six answered; each line left was held as failed and reported as failed, the
 * box took a line reported so twice out of the phone's set, and the core restarted on the changed set at once — every
 * open connection cut. The customer felt that as connecting and disconnecting. Three rules end the chain:
 *
 *  - **leave fast, judge slow** — a failover still moves new connections within the short window, but the line left is
 *    not held as failed and not reported as failed on that window's word. Once the line taken has answered and carried —
 *    the phone's own network is then known to work — the line left is asked once more, alone, with the full window. Only
 *    a line that stays silent then failed ([moveTrigger] "failover": the box counts it, one quiet fetch follows); one
 *    that answers was a moment ("stall": nothing is held against it and the box counts nothing). A line whose own bytes
 *    stopped in a pull needs no second question;
 *  - **nothing answers is looked at twice, and is not yet "the lines failed"** — in six searches of seven that began in
 *    the middle of use, a probe of the phone reached the box before the box had even heard of the search, or within two
 *    seconds after: the lines carried, and the round trip had only been slower than the window for a moment. So a sweep
 *    that finds no line calls nothing a search: every line is asked once more [SECOND_LOOK_MS] later, and only then does
 *    a search begin — no report, no call to the box and no word on the screen for a slow moment. In the search the line
 *    in use is held as failed only when its bytes stopped, the screen says "searching" once the search has lasted or the
 *    link has answered and no line has ([shown]), and lines the box sends meanwhile are taken only when the link has
 *    answered and no line of the set held is proved to carry, or the search has gone on ([applyNow]);
 *  - **other lines wait for a quiet moment** — a fetch that brings another set no longer restarts the core while bytes
 *    move through it ([applyNow]): the set held goes on working, and the engine watches its lines as it always did.
 *    Quiet is half a minute without a byte with the screen off (five minutes with it on), by the engine's own watching.
 *    In a search the lines that wait are the rescue: they are left waiting only for a line of the set held that is
 *    PROVED to carry (a pull) — a line the network has soft-killed answers a probe and carries nothing;
 *  - **one answer is not a verdict** — after a stall alarm new connections leave the line in use at once only when
 *    two of the three backups answered ([othersClearlyAnswer]); with one, the line in use is asked once more, alone.
 *    Another country, another account and another user id restart at once, as before: what is open must not stay where it
 *    was opened, and an id the box has replaced is refused from that moment (EthaReport.userIds).
 *
 * 4.0.2 — what the first day of 4.0.x and four days of 3.1.1 showed (2026-12-03: every move set against the box's own log
 * of that phone, and against other phones' tests of the very line it left). The alarm was half the story: with it off the
 * apps left their line as often as before. What sets a move off is one failed test of the line in use — and three moves
 * in four were not a failed line: the line had just answered and was left for one that answered sooner (one move in
 * three); the phone's own traffic was passing through it while its test found no answer (one in four); or nothing at all
 * had come from the phone for twenty seconds — it had slept, or had no network of its own (one in seven). Other phones
 * on the same network testing the same line within ten minutes had their answer 94 times in 96. Three more rules:
 *
 *  - **a test is asked again while the phone's own bytes pass** ([carried]) — the line in use found no answer in its
 *    full window, and in that very window the phone's apps got bytes back through the tunnel: the test is taken once
 *    more, alone, before the failover's race, and a line that answers then never left. Silent twice, the failover goes
 *    on as it did. A pull right after Connect whose bytes stopped while the apps' own bytes went on coming
 *    ([carriedBulk]) is no proof against the line either: every open connection is on that line then;
 *  - **a line in use that answers stays** — the sweep ("every line at once") used to leave an answering line for any
 *    line that had answered sooner, by whatever margin: that was the one move in three. A better line is the latency
 *    rule's business (a lead that lasts, measured together), not a failover's;
 *  - **a measurement the phone slept under is no measurement** ([sleptUnder]; the iPhone's SleepWatch since 4.0.0) —
 *    a time limit that ran out while the phone slept, or while the system held its apps back (Doze), is not the failure
 *    of a line: nothing is recorded and nothing held, and the line in use is asked first once the phone is awake.
 * Each has its bit in the box's `calm` (AutoPolicy: 8, 16, 32).
 */
object AutoCalm {
    /** No byte through the tunnel for this long, with the screen off: nothing the customer is doing would be cut by a restart
     *  of the core. */
    const val QUIET_APPLY_MS = 30_000L

    /** …and with the screen on, this long: a phone left lying awake. Thirty seconds of reading a page are not that — a restart
     *  then shows as "Connecting…" in whatever app is open. */
    const val QUIET_AWAKE_MS = 300_000L

    /** A search this old takes the lines that wait, whether or not the link has answered since they came. */
    const val PENDING_IN_SEARCH_MS = 30_000L

    /** A search is said on the screen once it has lasted this long (it begins only after two looks that found nothing: by then
     *  nothing has answered for some ten seconds). */
    const val SEARCH_SHOWN_AFTER_MS = 5_000L

    /** Nothing answered: every line is asked once more this long after, and only when that finds nothing too is it a search. */
    const val SECOND_LOOK_MS = 3_000L

    /** The report's trigger for new connections that moved out of a failover: "failover" when the line left failed its
     *  full window after the line taken had carried, "stall" when it answered — the box knows both words and counts a
     *  failure only under the first. */
    fun moveTrigger(oldLineFailed: Boolean): String = if (oldLineFailed) "failover" else "stall"

    /**
     * Other lines have come from the box while the core runs on the ones it started with: restart on them now?
     * [searchingForMs]: how long the engine has been searching, null when a line answers. [quietForMs]: for how long the
     * engine has WATCHED the tunnel carry nothing, either way — its clock begins again at every byte and at every gap in
     * the watching (a phone that slept was quiet, but the moment it wakes is the moment somebody picks it up).
     * [screenOff]: the screen is off (false where the system cannot say). [confirmedNone]: the link has just answered and
     * no line of the set held is proved to carry (the phone's own network is alive: it is the lines).
     */
    fun applyNow(searchingForMs: Long?, quietForMs: Long, screenOff: Boolean, confirmedNone: Boolean): Boolean = when {
        confirmedNone -> true
        searchingForMs != null -> searchingForMs >= PENDING_IN_SEARCH_MS
        else -> quietForMs >= QUIET_APPLY_MS && (screenOff || quietForMs >= QUIET_AWAKE_MS)
    }

    /**
     * The failover's short window, after a stall alarm: the line in use was silent and [answered] of [backups] other
     * lines answered. Is that clearly this line and not the phone's own network? Until 3.1.1 one answer was enough —
     * a race the line in use, which must answer by itself, loses to "any one of three" in every bad second of the
     * phone's radio. Two answers (every one, where there are fewer than two backups) are a network that works. With
     * fewer the line in use is asked once more, alone, before anything moves.
     */
    fun othersClearlyAnswer(backups: Int, answered: Int): Boolean = answered > 0 && answered >= minOf(2, backups)

    /** Is a search said on the screen? [confirmed]: the link has answered in this search and no line did. */
    fun shown(searchingForMs: Long, confirmed: Boolean): Boolean = confirmed || searchingForMs >= SEARCH_SHOWN_AFTER_MS

    /** 4.0.2: this much back for the phone's own apps, through the tunnel, within one test's window is traffic that passes — a
     *  handshake's worth and more; less is a keep-alive or a push that says nothing. */
    const val CARRY_MIN_BYTES = 4_096L

    /** 4.0.2: …and this much within one pull's window is a line that carries in bulk — half of what the pull itself asks for. A
     *  line the network has soft-killed lets a handshake's few kilobytes through and nothing more: those are not this. */
    const val CARRY_BULK_BYTES = 65_536L

    /**
     * 4.0.2 — the line in use found no answer in its full window while [backBytes] came back for the phone's own apps through
     * the tunnel in that same window (the tunnel's payload counters: what the core handed back to the apps, not the engine's
     * own requests). Then the test is not believed yet: it is asked once more, alone, before anything is built on it. The
     * bytes may have come on connections opened on a line the phone left a while ago — which is why they buy one more
     * question and not a verdict.
     */
    fun carried(backBytes: Long): Boolean = backBytes >= CARRY_MIN_BYTES

    /** 4.0.2 — a pull of the line in use stopped, or got no answer, while [backBytes] came back for the phone's own apps: with
     *  every open connection on that line (nothing has moved since the core started) the line carries, and the pull says nothing
     *  against it. */
    fun carriedBulk(backBytes: Long): Boolean = backBytes >= CARRY_BULK_BYTES

    /** 4.0.2: how far the clock that runs through a sleep may get ahead of the awake clock under one measurement before the
     *  stretch counts as slept through (the two are read one after the other). */
    const val SLEEP_SLACK_MS = 1_000L

    /**
     * 4.0.2 (Android; the iPhone's SleepWatch is the same question) — was a measurement taken in the dark? [elapsedMs]: how
     * long it took by the clock that runs on through a sleep; [awakeMs]: by the clock that stands still while the phone sleeps;
     * [heldAtStart], [heldAtEnd]: the system was holding apps back (Doze) when it began, when it ended. Its time limits ran
     * out in the dark, on lines that were never really asked — and an answer that did come carries the sleep in its
     * milliseconds: no measurement.
     */
    fun sleptUnder(elapsedMs: Long, awakeMs: Long, heldAtStart: Boolean, heldAtEnd: Boolean): Boolean =
        heldAtStart || heldAtEnd || elapsedMs - awakeMs > SLEEP_SLACK_MS
}
