package com.v2ray.ang.handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EthaReportTest {
    @Test
    fun aLabelIsTheNameWithoutOurPrefix() {
        assertEquals("REALITY-relay-FRA9-443", EthaReport.label("EthaVPN-REALITY-relay-FRA9-443"))
        assertEquals("XHTTP-api-CleanIP1-443", EthaReport.label(" EthaVPN-XHTTP-api-CleanIP1-443 "))
        assertNull(EthaReport.label("Some other provider"))
        assertNull(EthaReport.label("EthaVPN-with spaces-443"))
        assertNull(EthaReport.label(null))
    }

    @Test
    fun theHeaderCarriesEveryMeasuredLineOfOurs() {
        val h = EthaReport.build(1_761_770_000_123L, "manual", "EthaVPN-REALITY-relay-FRA9-443", true, listOf(
            "EthaVPN-REALITY-relay-FRA9-443" to 298L,
            "EthaVPN-XHTTP-api-CleanIP1-443" to -1L,
            "EthaVPN-WS-ECH3-CleanIP2-443" to 0L,          // not measured: left out
            "Other provider line" to 120L,                  // not ours: left out
        ))
        assertEquals("v=1;t=1761770000;trig=manual;use=REALITY-relay-FRA9-443;sw=1;l=REALITY-relay-FRA9-443:298,XHTTP-api-CleanIP1-443:-1", h)
    }

    @Test
    fun thePullsRideAfterTheConnectTimes() {
        val h = EthaReport.build(1_761_770_000_000L, "stall", "EthaVPN-REALITY-relay-FRA9-443", false, listOf("EthaVPN-REALITY-relay-FRA9-443" to 160L),
            pulls = listOf(EthaReport.Pull("REALITY-relay-FRA9-443", 128, 128, 940, "c", "f"), EthaReport.Pull("REALITY-relay-FRA3-443", 12, 128, 5000, "s", "i"),
                           EthaReport.Pull("bad label", 1, 1, 1, "w"), EthaReport.Pull("REALITY-relay-FRA5-443", -3, 64, 10, ""),
                           EthaReport.Pull("REALITY-relay-FRA1-443", 90, 128, 15000, "h", "w"), EthaReport.Pull("REALITY-relay-FRA2-443", 64, 64, 300, "c")))
        assertEquals("v=1;t=1761770000;trig=stall;use=REALITY-relay-FRA9-443;sw=0;l=REALITY-relay-FRA9-443:160;" +
            "p=REALITY-relay-FRA9-443:128/128/940/c/f,REALITY-relay-FRA3-443:12/128/5000/s/i,REALITY-relay-FRA5-443:0/64/10/o/i," +
            "REALITY-relay-FRA1-443:90/128/15000/h/w,REALITY-relay-FRA2-443:64/64/300/c/f", h)
        assertTrue(EthaReport.Pull("x", 128, 128, 1, "c", "f").carries && EthaReport.Pull("x", 90, 128, 1, "c", "w").carries && EthaReport.Pull("x", 64, 64, 1, "c").carries)
        assertTrue(!EthaReport.Pull("x", 12, 128, 1, "c", "i").carries && !EthaReport.Pull("x", 0, 128, 1, "c", "e").carries && !EthaReport.Pull("x", 0, 128, 1, "c", "w").carries && !EthaReport.Pull("x", 3, 16, 1, "c").carries)
        val many = (1..40).map { EthaReport.Pull("L$it-1-x-443", 1, 1, 1, "w") }
        val tail = EthaReport.build(0L, "auto", null, false, listOf("EthaVPN-A-1-x-443" to 5L), pulls = many)!!.substringAfter("p=").split(',')
        assertEquals(EthaReport.MAX_PULLS, tail.size)
        assertTrue(tail.last().startsWith("L40-1-x-443:"))   // the newest kept
        assertEquals("v=1;t=0;trig=auto;use=;sw=0;l=A-1-x-443:5", EthaReport.build(0L, "auto", null, false, listOf("EthaVPN-A-1-x-443" to 5L)))   // none: as before
    }

    @Test
    fun noLineOfOursMeasuredMeansNoHeader() {
        assertNull(EthaReport.build(1L, "auto", null, false, listOf("Other" to 5L, "EthaVPN-X-y-z-1" to 0L)))
    }

    @Test
    fun theHeaderStaysSmall() {
        val many = (1..200).map { "EthaVPN-XHTTP-api-CleanIP$it-443" to it.toLong() }
        val h = EthaReport.build(0L, "auto", null, false, many)!!
        assertEquals(EthaReport.MAX_LINES, h.substringAfter("l=").split(',').size)
        assertTrue(h.length < 4096)
    }

    @Test
    fun theFingerprintIgnoresOrderAndIdsButNotTheUserId() {
        fun k(server: String, remarks: String, user: String = "u1") = EthaReport.LineKey(server, "443", remarks, user)
        val a = EthaReport.fingerprint(listOf(k("1.1.1.1", "x"), k("2.2.2.2", "y")))
        val b = EthaReport.fingerprint(listOf(k("2.2.2.2", "y"), k("1.1.1.1", "x")))
        assertEquals(a, b)
        assertTrue(a != EthaReport.fingerprint(listOf(k("1.1.1.1", "x"), k("3.3.3.3", "y"))))
        assertTrue(a != EthaReport.fingerprint(listOf(k("1.1.1.1", "x", "u2"), k("2.2.2.2", "y", "u2"))))   // a rotated user id must reach the running core
        assertEquals(EthaReport.fingerprint(listOf(k("1.1.1.1", "x"))), EthaReport.fingerprint(listOf(k("1.1.1.1", "x"))))   // nothing of the ECH configuration is in the key
    }

    @Test
    fun theRateRidesAfterTheSwitchFlagOnlyWhenThereIsOne() {
        val with = EthaReport.build(1_800_000_000_000L, "auto", "EthaVPN-REALITY-relay-FRA4-443", false, listOf("EthaVPN-REALITY-relay-FRA4-443" to 200L), rateKbps = 18500L)
        assertEquals("v=1;t=1800000000;trig=auto;use=REALITY-relay-FRA4-443;sw=0;r=18500;l=REALITY-relay-FRA4-443:200", with)
        val without = EthaReport.build(1_800_000_000_000L, "auto", "EthaVPN-REALITY-relay-FRA4-443", false, listOf("EthaVPN-REALITY-relay-FRA4-443" to 200L))
        assertEquals("v=1;t=1800000000;trig=auto;use=REALITY-relay-FRA4-443;sw=0;l=REALITY-relay-FRA4-443:200", without)
    }

    @Test
    fun theConnectTimesRideAfterTheLinesOnlyForLinesNamedThere() {
        val h = EthaReport.build(1_800_000_000_000L, "manual", "EthaVPN-REALITY-relay-FRA4-443", false, listOf(
            "EthaVPN-REALITY-relay-FRA4-443" to 200L,
            "EthaVPN-WS-www-CleanIP1-443" to -1L,
            "EthaVPN-XHTTP-www-CleanIP1-443" to 0L,            // not measured: not in l, so not in c either
        ), colds = mapOf("EthaVPN-REALITY-relay-FRA4-443" to 540L, "EthaVPN-XHTTP-www-CleanIP1-443" to 900L, "EthaVPN-WS-www-CleanIP1-443" to -1L))
        assertEquals("v=1;t=1800000000;trig=manual;use=REALITY-relay-FRA4-443;sw=0;l=REALITY-relay-FRA4-443:200,WS-www-CleanIP1-443:-1;c=REALITY-relay-FRA4-443:540", h)
    }

    /** 3.0.2: the fetch adds whether the VPN is up when it carries the report; nothing is added to no report. */
    @Test
    fun theFetchSaysWhetherTheVpnIsOn() {
        val report = "v=1;t=1800000000;trig=search;use=REALITY-relay-FRA4-443;sw=0;l=REALITY-relay-FRA4-443:-1"
        assertEquals("$report;on=1", EthaReport.withVpn(report, true))
        assertEquals("$report;on=0", EthaReport.withVpn(report, false))
        assertEquals("", EthaReport.withVpn("", true))
        assertEquals("", EthaReport.withVpn("", false))
    }

    @Test
    fun theReportSaysWhatThePhoneWasLikeWhenItWasMade() {
        val r = "v=1;t=1;trig=search;use=REALITY-relay-FRA9-443;sw=0;l=REALITY-relay-FRA9-443:-1"
        assertEquals("$r;net=0;scr=0;pw=2", EthaReport.withPhone(r, net = false, state = EthaReport.phoneState(screenOn = false, saver = true, doze = true)))
        assertEquals("$r;net=1;scr=1;pw=0", EthaReport.withPhone(r, net = true, state = EthaReport.phoneState(screenOn = true, saver = false, doze = false)))
        assertEquals("$r;net=1;scr=0;pw=1", EthaReport.withPhone(r, net = true, state = EthaReport.phoneState(screenOn = false, saver = true, doze = false)))
        assertEquals("$r;scr=1;pw=0", EthaReport.withPhone(r, net = null, state = "scr=1;pw=0"))   // the system could not say whether there is a network: the key is left out
        assertEquals("$r;net=1", EthaReport.withPhone(r, net = true, state = ""))
        assertEquals("", EthaReport.withPhone("", net = false, state = "scr=0;pw=0"))      // no report stays none
        // and the fetch still adds whether the VPN is up, after it
        assertEquals("$r;net=0;scr=0;pw=2;on=1", EthaReport.withVpn(EthaReport.withPhone(r, false, EthaReport.phoneState(false, true, true)), true))
    }

    @Test
    fun theReportCarriesWhatTheNewRulesDid() {
        val r = "v=1;t=1700000000;trig=auto;use=FRA2;sw=0;l=FRA2:120"
        val since = 1_764_806_400L                                                               // the second the tunnel's engine started
        // nothing done: nothing added (a box that does not know the key sees the report it always saw)
        assertEquals(r, EthaReport.withCalm(r, intArrayOf(0, 0, 0), since))
        // totals since that start, and the start with them: the box takes the last it holds of each start
        assertEquals("$r;k=3/2/1/1764806400", EthaReport.withCalm(r, intArrayOf(3, 2, 1), since))
        assertEquals("$r;k=0/0/4/1764806400", EthaReport.withCalm(r, intArrayOf(0, 0, 4), since))
        assertEquals("$r;k=9999/0/1/1764806400", EthaReport.withCalm(r, intArrayOf(123456, -2, 1), since))   // bounded, never negative
        assertEquals("$r;k=1/0/0/9999999999", EthaReport.withCalm(r, intArrayOf(1, 0, 0), Long.MAX_VALUE))   // a clock gone wild stays ten digits
        assertEquals(r, EthaReport.withCalm(r, intArrayOf(1, 1, 1), 0L))                         // an engine that never started says nothing
        assertEquals("", EthaReport.withCalm("", intArrayOf(1, 1, 1), since))                    // no report stays none
        // the phone's own state and the VPN's follow it as before
        assertEquals("$r;k=1/1/0/1764806400;net=1;scr=1;pw=0;on=1",
            EthaReport.withVpn(EthaReport.withPhone(EthaReport.withCalm(r, intArrayOf(1, 1, 0), since), true, "scr=1;pw=0"), true))
        // …and a kept report told that the network has gone keeps its `k`
        assertEquals("$r;k=1/1/0/1764806400;net=0;scr=1;pw=0", EthaReport.netGone("$r;k=1/1/0/1764806400;net=1;scr=1;pw=0"))
    }

    @Test
    fun theTunnelSaysByItsOwnBeatThatItIsUp() {
        val now = 5_400_000L                                                                     // the awake clock, ms: an hour and a half awake since the boot
        val boot = 37                                                                            // …of the phone's 37th boot
        fun beat(at: Long, b: Int = boot) = EthaReport.beat(b, at)
        assertEquals("37:5400000", beat(now))
        assertTrue(EthaReport.tunnelUp(beat(now), boot, now))
        assertTrue(EthaReport.tunnelUp(beat(now - 20_000), boot, now))                           // the engine beats every twenty seconds
        assertTrue(EthaReport.tunnelUp(beat(now - EthaReport.BEAT_FRESH_MS), boot, now))
        assertFalse(EthaReport.tunnelUp(beat(now - EthaReport.BEAT_FRESH_MS - 1), boot, now))    // no tick for ninety awake seconds: not up
        // a phone asleep does not tick, and its awake clock stands still: the beat of the second it fell asleep is as fresh in the
        // second it wakes, hours later by the wall clock — the reading this test cannot make, and the reason for that clock
        assertFalse(EthaReport.tunnelUp("", boot, now))                                          // it stopped and took its beat back
        assertFalse(EthaReport.tunnelUp(null, boot, now))
        assertFalse(EthaReport.tunnelUp("soon", boot, now))
        assertFalse(EthaReport.tunnelUp("5400000", boot, now))                                   // a beat without its boot says nothing
        assertFalse(EthaReport.tunnelUp(beat(now + 1), boot, now))                               // from the future: not up
        // a reboot: the awake clock begins again, and an old beat must not read as fresh once that clock has caught up with it
        assertFalse(EthaReport.tunnelUp(beat(now - 5_000, b = 36), boot, now))
        // a phone whose system does not say its boots: 0 on both sides, the clock alone decides
        assertTrue(EthaReport.tunnelUp(beat(now - 5_000, b = 0), 0, now))
        assertEquals(90_000L, EthaReport.BEAT_FRESH_MS)
    }

    @Test
    fun aKeptReportIsToldThatTheNetworkHasGone() {
        val r = "v=1;t=1;trig=search;use=REALITY-relay-FRA9-443;sw=0;l=REALITY-relay-FRA9-443:-1"
        assertEquals("$r;net=0;scr=1;pw=0", EthaReport.netGone("$r;net=1;scr=1;pw=0"))
        assertEquals("$r;net=0;scr=1;pw=0", EthaReport.netGone("$r;net=0;scr=1;pw=0"))
        assertEquals("$r;scr=1;pw=0;net=0", EthaReport.netGone("$r;scr=1;pw=0"))            // it said nothing of the network
        assertEquals("$r;net=0", EthaReport.netGone("$r;net=1"))
        assertEquals("", EthaReport.netGone(""))
        // only the key itself: a label that happens to hold the letters is left alone
        assertEquals("v=1;use=subnet=1x;net=0", EthaReport.netGone("v=1;use=subnet=1x;net=1"))
    }
}
