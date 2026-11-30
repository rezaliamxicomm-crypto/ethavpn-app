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

    /** Samples a second apart from t0: each (up, down, answered) as the tunnel would give them. */
    private fun run(vararg s: Triple<Long, Long, Long>): List<AutoPolicy.StallSample> =
        s.mapIndexed { i, (up, down, answered) -> AutoPolicy.StallSample(1_000_000L + i * 1000L, up, down, answered) }
    private fun at(samples: List<AutoPolicy.StallSample>) = samples.last().atMs

    @Test
    fun aStallIsBytesThatHaveWaitedTheWholeWindowForAnAnswer() {
        // 5000 sent and answered; then 3000 more go out and nothing comes back (stallSec is 4)
        val quiet = Triple(5000L, 9000L, 5000L)
        val waiting = Triple(8000L, 9000L, 5000L)
        val s = run(quiet, waiting, waiting, waiting, waiting, waiting)
        assertTrue(p.stalled(s, at(s)))                                  // they have waited four seconds
        assertFalse(p.stalled(s.dropLast(1), at(s.dropLast(1))))         // three seconds: not yet
        // one byte back and the waiting is over, whatever was sent
        val answeredLate = run(quiet, waiting, waiting, waiting, waiting, Triple(8000L, 9001L, 8000L))
        assertFalse(p.stalled(answeredLate, at(answeredLate)))
        // too little waiting
        val little = Triple(6500L, 9000L, 5000L)
        val t = run(quiet, little, little, little, little, little)
        assertFalse(p.stalled(t, at(t)))
        assertFalse(p.stalled(run(waiting), 1_000_000L)); assertFalse(p.stalled(emptyList(), 1_000_000L))
    }

    @Test
    fun aBurstAfterAQuietSpellIsNoStall() {
        // the fault of every version before: quiet for five seconds, then a tap sends 6000 bytes — the sample a moment later, before
        // the first byte back, read "6000 up and none down over the window"
        val quiet = Triple(5000L, 9000L, 5000L)
        val burst = Triple(11000L, 9000L, 5000L)
        val s = run(quiet, quiet, quiet, quiet, quiet, burst)
        assertFalse(p.stalled(s, at(s)))
        // …and it is one only when the burst itself has waited the window
        val later = run(quiet, quiet, quiet, quiet, quiet, burst, burst, burst, burst)
        assertFalse(p.stalled(later, at(later)))
        val waited = run(quiet, quiet, quiet, quiet, quiet, burst, burst, burst, burst, burst)
        assertTrue(p.stalled(waited, at(waited)))
    }

    @Test
    fun aRequestRightAfterTheLastByteBackCountsFromThatByte() {
        // the line dies; a request goes out a moment after the last byte came back, inside the same second: the tunnel says what
        // has gone out since that byte, so nothing depends on when the sample fell
        val before = Triple(5000L, 9000L, 4800L)          // 200 bytes waiting: an answer still on its way
        val cut = Triple(8200L, 9300L, 5000L)             // the last 300 bytes back, then 3200 sent after them
        val s = run(before, cut, cut, cut, cut, cut)
        assertEquals(3200L, s.last().waiting)
        assertTrue(p.stalled(s, at(s)))
    }

    @Test
    fun anUploadInFlightIsNoStallAndOneThatStopsIs() {
        // an upload over a line that carries: 60 kB leave every second, the server says nothing until the end
        val flying = run(*Array(8) { Triple(5000L + it * 60_000L, 9000L, 5000L) })
        assertFalse(p.stalled(flying, at(flying)))
        // the same upload onto a line that has died: the core's buffers take 400 kB at once, then nothing more leaves
        val stuck = run(Triple(5000L, 9000L, 5000L), *Array(6) { Triple(405_000L, 9000L, 5000L) })
        assertTrue(p.stalled(stuck, at(stuck)))
        // a trickle of retries is no upload: 1 kB a second, nothing back
        val knocking = run(*Array(9) { Triple(5000L + it * 1000L, 9000L, 5000L) })
        assertTrue(p.stalled(knocking, at(knocking)))
    }

    @Test
    fun theBoxCanQuietTheDetectorOfThisVersion() {
        val quiet = Triple(5000L, 9000L, 5000L)
        val waiting = Triple(8000L, 9000L, 5000L)
        val s = run(quiet, waiting, waiting, waiting, waiting, waiting)
        assertEquals(1, AutoPolicy.DEFAULT.stallOn)
        assertTrue(AutoPolicy.DEFAULT.stalled(s, at(s)))
        assertFalse(AutoPolicy.parse("stallon=0").stalled(s, at(s)))
        assertTrue(AutoPolicy.parse("stallon=1").stalled(s, at(s)))
        assertEquals(1, AutoPolicy.parse("stallon=9").stallOn); assertEquals(0, AutoPolicy.parse("stallon=-4").stallOn)
        assertEquals(1, AutoPolicy.parse("stallon=x").stallOn)
        assertFalse(AutoPolicy.parse("stall=10").stalled(s, at(s)))      // the window follows the header's `stall`, as before
        assertTrue(AutoPolicy.parse("stall=3").stalled(s.dropLast(1), at(s.dropLast(1))))
    }

    @Test
    fun aReadingTornBetweenTwoCountersNeverCountsBelowNothing() {
        // the counters are read one after the other while the tunnel runs: `answered` may be a moment newer than `up`
        assertEquals(0L, AutoPolicy.StallSample(0, 5000, 9000, 5200).waiting)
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
