package com.v2ray.ang.handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPolicyTest {
    @Test
    fun thePullKeysAreParsedAndClamped() {
        val q = AutoPolicy.parse("pull=96,pullcap=100,pullwin=3")
        assertEquals(96, q.pullKb); assertEquals(60, q.pullCapPerHour); assertEquals(5, q.pullWinSec)
        assertEquals(0, AutoPolicy.parse("pull=0").pullKb)
        assertEquals(256, AutoPolicy.parse("pull=999").pullKb)
        assertEquals(128, AutoPolicy.DEFAULT.pullKb); assertEquals(6, AutoPolicy.DEFAULT.pullCapPerHour); assertEquals(15, AutoPolicy.DEFAULT.pullWinSec)
        assertEquals(15_000L, AutoPolicy.DEFAULT.pullWinMs); assertEquals(4_000L, AutoPolicy.DEFAULT.stallMs)
    }

    private val p = AutoPolicy()
    private fun c(guid: String, delay: Long, order: Int) = AutoSelect.Candidate(guid, delay, order)

    @Test
    fun theMarginIsAShareOfTheLineInUseWithAFloor() {
        assertTrue(p.shouldSwitch(currentMs = 400, bestMs = 330))      // 60 ms margin at 400: 330 is under 340
        assertFalse(p.shouldSwitch(currentMs = 400, bestMs = 345))
        assertTrue(p.shouldSwitch(currentMs = 100, bestMs = 70))       // the floor, 25 ms, applies under 167 ms
        assertFalse(p.shouldSwitch(currentMs = 100, bestMs = 80))
        assertFalse(p.shouldSwitch(currentMs = 200, bestMs = 200))
    }

    @Test
    fun aFailedLineInUseIsLeftAtOnceAndAnUnmeasuredOneWaits() {
        assertTrue(p.shouldSwitch(currentMs = -1, bestMs = 900))
        assertFalse(p.shouldSwitch(currentMs = 0, bestMs = 50))
        assertFalse(p.shouldSwitch(currentMs = -1, bestMs = -1))
        assertFalse(p.shouldSwitch(currentMs = 300, bestMs = 0))
    }

    @Test
    fun theTargetIsTheBestLineOnlyWhenItEarnsTheMove() {
        val lines = listOf(c("relay", 180, 0), c("clean1", 160, 1), c("clean2", -1, 2), c("ws", 0, 3))
        assertNull(p.target("relay", lines, pinned = false))            // 160 is not 27 (15 % of 180) under 180
        assertEquals("clean1", p.target("relay", listOf(c("relay", 180, 0), c("clean1", 150, 1)), pinned = false))   // 150 is
        assertEquals("clean1", p.target("clean2", lines, pinned = false))
        assertEquals("clean1", p.target(null, lines, pinned = false))
        assertEquals("clean1", p.target("gone", lines, pinned = false))  // a line in use that is not a candidate counts as failed
        assertNull(p.target("ws", lines, pinned = false))                // not measured yet: wait
        assertNull(p.target("clean2", lines, pinned = true))
        assertNull(p.target("relay", listOf(c("relay", -1, 0), c("x", -1, 1)), pinned = false))
        assertNull(p.target("clean1", lines, pinned = false))
    }

    /** Samples a second apart: each (up, down, answered) as the tunnel would give them. */
    private fun run(rows: List<Triple<Long, Long, Long>>): List<AutoPolicy.StallSample> =
        rows.mapIndexed { i, (up, down, answered) -> AutoPolicy.StallSample(1_000_000L + i * 1000L, up, down, answered) }
    /** The rule itself is tested with the alarm switched on — since 4.0.0 it ships off and the box turns it on; [armed] false asks the policy as it is. */
    private fun stalled(rows: List<Triple<Long, Long, Long>>, policy: AutoPolicy = p, armed: Boolean = true): Boolean =
        run(rows).let { (if (armed) policy.copy(alarmOn = 1) else policy).stalled(it, it.last().atMs) }
    private val on = AutoPolicy(alarmOn = 1)
    private fun times(n: Int, row: Triple<Long, Long, Long>) = List(n) { row }
    private val quiet = Triple(5000L, 9000L, 5000L)             // 5000 sent and answered
    private val waiting = Triple(8000L, 9000L, 5000L)           // 3000 more gone out, nothing back

    @Test
    fun aStallIsBytesThatHaveWaitedTheWholeWindowForAnAnswer() {
        // stallSec is 4; what 3 kB need to leave the phone is less than the sampling's own second, and is not charged
        assertFalse(stalled(listOf(quiet) + times(4, waiting)))          // three seconds: not yet
        assertTrue(stalled(listOf(quiet) + times(5, waiting)))
        assertFalse(stalled(listOf(quiet) + times(5, waiting) + Triple(8000L, 9001L, 8000L)))   // one byte back and the waiting is over
        assertFalse(stalled(listOf(quiet) + times(12, Triple(6500L, 9000L, 5000L))))            // too little waiting, however long
        assertFalse(stalled(listOf(waiting))); assertFalse(on.stalled(emptyList(), 1_000_000L))
    }

    @Test
    fun aBurstAfterAQuietSpellIsNoStall() {
        // the fault of every version before: quiet for five seconds, then a tap sends 6000 bytes — the sample a moment later, before
        // the first byte back, read "6000 up and none down over the window"
        val burst = Triple(11000L, 9000L, 5000L)
        assertFalse(stalled(times(5, quiet) + burst))
        assertFalse(stalled(times(5, quiet) + times(4, burst)))
        assertTrue(stalled(times(5, quiet) + times(5, burst)))           // …only when the burst itself has waited the window
    }

    @Test
    fun aRequestRightAfterTheLastByteBackCountsFromThatByte() {
        // the line dies; a request goes out a moment after the last byte came back, inside the same second: the tunnel says what
        // has gone out since that byte, so nothing depends on when the sample fell
        val before = Triple(5000L, 9000L, 4800L)          // 200 bytes waiting: an answer still on its way
        val cut = Triple(8200L, 9300L, 5000L)             // the last 300 bytes back, then 3200 sent after them
        assertEquals(3200L, run(listOf(before, cut)).last().waiting)
        assertFalse(stalled(listOf(before) + times(4, cut)))
        assertTrue(stalled(listOf(before) + times(5, cut)))
    }

    @Test
    fun whatThePhoneStillHoldsGetsTheTimeItNeedsToLeave() {
        // a photo of 300 kB: the phone's buffers take all of it in a tenth of a second, the far end has it seconds later. Measured so
        // on a loopback probe (sender, relay, a sink at 50 kB/s): all handed over at once, delivered after 6.0 s
        val photo = Triple(5000L + 307_200L, 9000L, 5000L)
        assertFalse(stalled(listOf(quiet) + times(7, photo)))                                            // the rule of the round before alarmed here
        assertFalse(stalled(listOf(quiet) + times(7, photo) + times(30, Triple(312_200L, 9600L, 312_200L))))   // answered at seven seconds: nothing
        assertFalse(stalled(listOf(quiet) + times(22, photo)))                                           // 4 s and the 18.75 s its bytes need at 128 kbit/s, less the tick
        assertTrue(stalled(listOf(quiet) + times(23, photo)))                                            // …a line that has died is found then
        // 400 kB taken at once, then nothing leaves and nothing comes
        val stuck = Triple(405_000L, 9000L, 5000L)
        assertFalse(stalled(listOf(quiet) + times(28, stuck))); assertTrue(stalled(listOf(quiet) + times(29, stuck)))
    }

    @Test
    fun anUploadInFlightIsNoStallHoweverLongItsFarEndSaysNothing() {
        // paced by the wire, 60 kB a second, nothing back: what waits grows faster than the clock, and past what the buffers can hold
        // every further hand-over is the line taking bytes
        val flying = List(61) { Triple(5000L + 60_000L * it, 9000L, 5000L) }
        for (n in 2..61) assertFalse("at $n samples", stalled(flying.take(n)))
        // …then nothing more leaves and nothing comes: the buffers' two megabytes get their 128 s less the tick, and four more
        assertFalse(stalled(flying + times(130, flying.last())))
        assertTrue(stalled(flying + times(131, flying.last())))
        // answers on the way (a window update every fourth second) clear the waiting, not the buffers: what was handed over
        // in the last ten seconds still counts as held
        var up = 5000L; var down = 9000L; var answered = 5000L
        val withAnswers = List(60) { i -> up += 30_000L; if (i % 4 == 3) { down += 40L; answered = up }; Triple(up, down, answered) }
        for (n in 2..60) assertFalse("at $n samples", stalled(withAnswers.take(n)))
    }

    @Test
    fun retriesDoNotHideADeadLine() {
        // knocks of 1 kB a second, nothing back: 2 kB (2,048 B) wait from the fourth sample on
        val knocks = List(12) { Triple(5000L + 1000L * it, 9000L, 5000L) }
        assertFalse(stalled(knocks.take(7))); assertTrue(stalled(knocks.take(8)))
        // a storm of 6 kB a second, which read as an upload to the rule of the round before for as long as it lasted
        val storm = List(40) { Triple(5000L + 6000L * it, 9000L, 5000L) }
        assertFalse(stalled(storm.take(7))); assertTrue(stalled(storm.take(8)))
    }

    @Test
    fun aCutAfterAnAnsweredPhotoIsFoundAsSoon() {
        // the photo handed over and answered; twelve seconds after it went, 3 kB that the line never answers
        val rows = listOf(quiet) + times(6, Triple(312_200L, 9000L, 5000L)) + times(6, Triple(312_200L, 9600L, 312_200L)) + times(8, Triple(315_200L, 9600L, 312_200L))
        assertFalse(stalled(rows.take(17))); assertTrue(stalled(rows.take(18)))      // the requests are the fourteenth sample
    }

    @Test
    fun theBoxCanTakeBackEachOfThisVersionsRules() {
        // 4.0.0: the line-keeping rules ship on, and the box can take each back by itself (`calm`, a sum: 1 the judge, 2 the second look, 4 the lines that wait)
        // 4.0.2: three more — 8 a failed test asked again while the phone's own bytes pass, 16 a line in use that answers stays, 32 nothing measured in the dark
        val d = AutoPolicy.DEFAULT
        assertEquals(63, d.calm); assertTrue(d.judgeSlow); assertTrue(d.lookTwice); assertTrue(d.linesWait)
        assertTrue(d.askAgain); assertTrue(d.answeringStays); assertTrue(d.sleepAware)
        val off = AutoPolicy.parse("calm=0")
        assertFalse(off.judgeSlow); assertFalse(off.lookTwice); assertFalse(off.linesWait)
        assertFalse(off.askAgain); assertFalse(off.answeringStays); assertFalse(off.sleepAware)
        // the box of the day 4.0.2 was built knows the key up to 7: `calm=7` is 4.0.0's own default, and takes 4.0.2's three back together
        val as401 = AutoPolicy.parse("calm=7")
        assertTrue(as401.judgeSlow); assertTrue(as401.lookTwice); assertTrue(as401.linesWait)
        assertFalse(as401.askAgain); assertFalse(as401.answeringStays); assertFalse(as401.sleepAware)
        assertTrue(AutoPolicy.parse("calm=15").askAgain); assertFalse(AutoPolicy.parse("calm=15").answeringStays)
        assertTrue(AutoPolicy.parse("calm=23").answeringStays); assertFalse(AutoPolicy.parse("calm=23").askAgain)
        assertTrue(AutoPolicy.parse("calm=39").sleepAware); assertFalse(AutoPolicy.parse("calm=39").answeringStays)
        val noWait = AutoPolicy.parse("calm=3")
        assertTrue(noWait.judgeSlow); assertTrue(noWait.lookTwice); assertFalse(noWait.linesWait)
        val onlyWait = AutoPolicy.parse("calm=4")
        assertFalse(onlyWait.judgeSlow); assertFalse(onlyWait.lookTwice); assertTrue(onlyWait.linesWait)
        assertTrue(AutoPolicy.parse("calm=2").lookTwice); assertFalse(AutoPolicy.parse("calm=2").judgeSlow)
        assertEquals(63, AutoPolicy.parse("calm=99").calm); assertEquals(0, AutoPolicy.parse("calm=-3").calm); assertEquals(63, AutoPolicy.parse("calm=x").calm)
        // the row the box sends today names no `calm`: everything is in force
        assertEquals(63, AutoPolicy.parse("search=15,sfetch=60,stall=3,timeout=4,stallon=0").calm)
    }

    @Test
    fun theBoxCanQuietTheDetectorOfThisVersion() {
        val rows = listOf(quiet) + times(5, waiting)
        // 4.0.0: the alarm ships OFF and the box turns it on (`alarm=1`), for this version alone
        assertEquals(0, AutoPolicy.DEFAULT.alarmOn)
        assertTrue(stalled(rows))                                                              // the rows are a stall by the rule…
        assertFalse(stalled(rows, AutoPolicy.DEFAULT, armed = false))                          // …and the policy as it ships never fires
        assertFalse(stalled(rows, AutoPolicy.parse("alarm=0"), armed = false))
        assertTrue(stalled(rows, AutoPolicy.parse("alarm=1"), armed = false))
        assertEquals(1, AutoPolicy.parse("alarm=9").alarmOn); assertEquals(0, AutoPolicy.parse("alarm=-4").alarmOn)
        assertEquals(0, AutoPolicy.parse("alarm=x").alarmOn)
        // `stallon` is the key of 3.1.1 and 3.1.2, which the box holds at 0 (their alarm cost customers their line): this version
        // does not read it — neither value of it moves this version's alarm, the row the box sends today leaves it off, and
        // `alarm` alone turns it on
        assertFalse(stalled(rows, AutoPolicy.parse("stallon=1"), armed = false))
        assertFalse(stalled(rows, AutoPolicy.parse("search=15,sfetch=60,stall=3,timeout=4,stallon=0"), armed = false))
        assertTrue(stalled(rows, AutoPolicy.parse("search=15,sfetch=60,stall=3,timeout=4,stallon=0,alarm=1"), armed = false))
        assertFalse(stalled(rows, AutoPolicy.parse("stallon=1,alarm=0"), armed = false))
        assertFalse(stalled(rows, AutoPolicy.parse("stall=10")))         // the window follows the header's `stall`, as before
        assertTrue(stalled(listOf(quiet) + times(4, waiting), AutoPolicy.parse("stall=3")))
        assertFalse(stalled(listOf(quiet) + times(3, waiting), AutoPolicy.parse("stall=3")))
    }

    @Test
    fun theBoxCanMoveTheSlowestUplinkReckonedWith() {
        // a 300 kB photo handed to a line that has died: found after 4 s and the time its bytes would need
        val photo = Triple(5000L + 307_200L, 9000L, 5000L)
        assertEquals(16, AutoPolicy.DEFAULT.stallRateKb)
        assertFalse(stalled(listOf(quiet) + times(22, photo))); assertTrue(stalled(listOf(quiet) + times(23, photo)))            // 18.75 s at 16 kB/s
        val faster = AutoPolicy.parse("stallrate=32")                                                                             // 9.4 s at 32 kB/s
        assertFalse(stalled(listOf(quiet) + times(13, photo), faster)); assertTrue(stalled(listOf(quiet) + times(14, photo), faster))
        val slower = AutoPolicy.parse("stallrate=8")                                                                              // 37.5 s at 8 kB/s
        assertFalse(stalled(listOf(quiet) + times(41, photo), slower)); assertTrue(stalled(listOf(quiet) + times(42, photo), slower))
        // …and whatever the box says, what the phone holds never gets more than three minutes: two megabytes at 4 kB/s would be nine
        val twoMb = Triple(5000L + 2L * 1024 * 1024, 9000L, 5000L)
        val slowest = AutoPolicy.parse("stallrate=4")
        assertFalse(stalled(listOf(quiet) + times(184, twoMb), slowest)); assertTrue(stalled(listOf(quiet) + times(185, twoMb), slowest))
        // the engine keeps enough samples for the longest wait there can be: the longest `stall`, the ceiling, the look-back
        assertTrue(AutoPolicy.STALL_SAMPLES >= 60 + AutoPolicy.STALL_DRAIN_MAX_MS / 1000 + AutoPolicy.STALL_LATELY_MS / 1000 + 2)
        assertEquals(4, AutoPolicy.parse("stallrate=1").stallRateKb); assertEquals(1024, AutoPolicy.parse("stallrate=99999").stallRateKb)
        assertEquals(16, AutoPolicy.parse("stallrate=x").stallRateKb)
    }

    @Test
    fun whatWaitedIsForgivenWhereTheEngineSaysSo() {
        // a verdict, a change of line, a search's end: the engine marks everything sent so far as answered; the same bytes do not
        // raise the alarm again
        val forgiven = run(listOf(quiet) + times(6, waiting)).map { it.copy(answered = it.up) }
        assertFalse(on.stalled(forgiven, forgiven.last().atMs))
        assertEquals(0L, AutoPolicy.StallSample(0, 5000, 9000, 5200).waiting)    // a reading torn between two counters never counts below nothing
    }

    @Test
    fun theHeaderReplacesValuesWithinBoundsAndIgnoresTheRest() {
        val q = AutoPolicy.parse("round=120, failed=600;idle=300,margin=10,floor=40,stall=6,timeout=4,conc=16,fresh=900,colour=blue,round=x")
        assertEquals(AutoPolicy(roundSec = 120, failedRetrySec = 600, idleSec = 300, marginPct = 10, floorMs = 40, stallSec = 6, probeTimeoutSec = 4, concurrency = 16, freshSec = 900), q)
        assertEquals(AutoPolicy(), AutoPolicy.parse(null))
        assertEquals(AutoPolicy(), AutoPolicy.parse(" "))
        assertEquals(AutoPolicy(), AutoPolicy.parse("garbage"))
        val clamped = AutoPolicy.parse("round=5,failed=1,idle=1,margin=200,floor=-3,stall=1,timeout=0,conc=0,fresh=-1")
        assertEquals(AutoPolicy(roundSec = 30, failedRetrySec = 30, idleSec = 60, marginPct = 90, floorMs = 0, stallSec = 3, probeTimeoutSec = 2, concurrency = 1, freshSec = 0), clamped)
        assertEquals(30, AutoPolicy.parse("margin=30", base = q).marginPct)
        assertEquals(120, AutoPolicy.parse("margin=30", base = q).roundSec)
    }

    @Test
    fun theSearchingCadenceComesFromTheHeaderToo() {
        val d = AutoPolicy()
        assertEquals(60, d.searchSec)
        assertEquals(300, d.searchFetchSec)
        val q = AutoPolicy.parse("search=30,sfetch=120")
        assertEquals(30, q.searchSec)
        assertEquals(120, q.searchFetchSec)
        assertEquals(30_000L, q.searchMs)
        val clamped = AutoPolicy.parse("search=1,sfetch=99999")
        assertEquals(15, clamped.searchSec)
        assertEquals(3600, clamped.searchFetchSec)
    }

    @Test
    fun theTrickleKnobsComeFromTheHeaderToo() {
        val d = AutoPolicy()
        assertEquals(4, d.stallSec); assertEquals(1, d.firstPaceSec); assertEquals(30, d.currentSec); assertEquals(10, d.jitterPct)
        assertEquals(90, d.dwellSec); assertEquals(2, d.persistPasses); assertEquals(7200, d.retryCapSec); assertEquals(20, d.warmSec); assertEquals(1500, d.failoverMs)
        val q = AutoPolicy.parse("pace=5,cur=60,jitter=50,dwell=300,persist=3,cap=600,warm=60,fover=3000")
        assertEquals(5, q.firstPaceSec); assertEquals(60, q.currentSec); assertEquals(50, q.jitterPct)
        assertEquals(300, q.dwellSec); assertEquals(3, q.persistPasses); assertEquals(600, q.retryCapSec); assertEquals(60, q.warmSec); assertEquals(3000, q.failoverMs)
        val clamped = AutoPolicy.parse("pace=0,cur=9999,jitter=99,dwell=-5,persist=0,cap=1,warm=1,fover=1")
        assertEquals(1, clamped.firstPaceSec); assertEquals(300, clamped.currentSec); assertEquals(50, clamped.jitterPct)
        assertEquals(0, clamped.dwellSec); assertEquals(1, clamped.persistPasses); assertEquals(60, clamped.retryCapSec); assertEquals(5, clamped.warmSec); assertEquals(500, clamped.failoverMs)
        // twice the margin: 15 % and 25 ms become 30 % and 50 ms
        assertTrue(d.shouldSwitch(currentMs = 400, bestMs = 270, factor = 2))    // 400 − 120 = 280: 270 is clearly better
        assertFalse(d.shouldSwitch(currentMs = 400, bestMs = 290, factor = 2))
        assertTrue(d.shouldSwitch(currentMs = 400, bestMs = 290))                // by the plain margin it is
    }
}
