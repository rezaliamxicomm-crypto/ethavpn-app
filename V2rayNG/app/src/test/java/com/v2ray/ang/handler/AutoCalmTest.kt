package com.v2ray.ang.handler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 4.0.0: the rules that keep a phone on its line (AutoCalm). The iOS app's AutoCalmTests hold the same cases. */
class AutoCalmTest {

    @Test
    fun aLineLeftIsReportedFailedOnlyWhenItFailedItsFullWindow() {
        assertEquals("failover", AutoCalm.moveTrigger(oldLineFailed = true))
        assertEquals("stall", AutoCalm.moveTrigger(oldLineFailed = false))
        // both are words the box's parser knows (linereports.TRIGGERS); it counts a failure under a phone only for "failover"
        assertTrue(AutoCalm.moveTrigger(false) in setOf("manual", "connect", "auto", "stall", "refresh", "network", "failover", "first", "search"))
    }

    @Test
    fun otherLinesWaitWhileBytesMove() {
        // a line answers, the customer is using the phone: the lines wait
        assertFalse(AutoCalm.applyNow(searchingForMs = null, quietForMs = 0L, screenOff = false, confirmedNone = false))
        assertFalse(AutoCalm.applyNow(null, 5_000L, screenOff = true, confirmedNone = false))
        assertFalse(AutoCalm.applyNow(null, AutoCalm.QUIET_APPLY_MS - 1, screenOff = true, confirmedNone = false))
        // the screen is off and nothing has moved for the quiet window: now
        assertTrue(AutoCalm.applyNow(null, AutoCalm.QUIET_APPLY_MS, screenOff = true, confirmedNone = false))
        assertTrue(AutoCalm.applyNow(null, 3_600_000L, screenOff = true, confirmedNone = false))
    }

    @Test
    fun withTheScreenOnHalfAMinuteOfReadingIsNotAQuietMoment() {
        // somebody reads a page: no byte for half a minute, the screen on — a restart would show as "Connecting…" in the app that is open
        assertFalse(AutoCalm.applyNow(null, AutoCalm.QUIET_APPLY_MS, screenOff = false, confirmedNone = false))
        assertFalse(AutoCalm.applyNow(null, 120_000L, screenOff = false, confirmedNone = false))
        assertFalse(AutoCalm.applyNow(null, AutoCalm.QUIET_AWAKE_MS - 1, screenOff = false, confirmedNone = false))
        // a phone left lying awake: five minutes without a byte
        assertTrue(AutoCalm.applyNow(null, AutoCalm.QUIET_AWAKE_MS, screenOff = false, confirmedNone = false))
    }

    @Test
    fun aSearchTakesTheLinesOnlyWhenTheLinkAnsweredOrItHasLasted() {
        // a search that has just begun: a lift is over in seconds, and what is open would survive it
        assertFalse(AutoCalm.applyNow(searchingForMs = 0L, quietForMs = 0L, screenOff = false, confirmedNone = false))
        assertFalse(AutoCalm.applyNow(9_000L, 0L, screenOff = true, confirmedNone = false))
        // apps that ask a dead line in vain are traffic, and a search is no quiet moment: neither the quiet window nor the screen decides
        assertFalse(AutoCalm.applyNow(9_000L, 3_600_000L, screenOff = true, confirmedNone = false))
        assertFalse(AutoCalm.applyNow(AutoCalm.PENDING_IN_SEARCH_MS - 1, 3_600_000L, screenOff = true, confirmedNone = false))
        // the link has answered and no line of the set held is proved to carry: it is the lines
        assertTrue(AutoCalm.applyNow(2_000L, 0L, screenOff = false, confirmedNone = true))
        // …or the search has gone on
        assertTrue(AutoCalm.applyNow(AutoCalm.PENDING_IN_SEARCH_MS, 0L, screenOff = false, confirmedNone = false))
        // a confirmation is its own word, searching or not (the caller asks it only while searching)
        assertTrue(AutoCalm.applyNow(null, 0L, screenOff = false, confirmedNone = true))
    }

    @Test
    fun oneAnswerInTheShortWindowIsNotAVerdict() {
        // three backups (the usual): one answer beside a silent line in use is the race the line in use loses in a bad second of the radio
        assertFalse(AutoCalm.othersClearlyAnswer(backups = 3, answered = 0))
        assertFalse(AutoCalm.othersClearlyAnswer(3, 1))
        assertTrue(AutoCalm.othersClearlyAnswer(3, 2))
        assertTrue(AutoCalm.othersClearlyAnswer(3, 3))
        // two backups: both; one backup (a subscription of two lines): that one
        assertFalse(AutoCalm.othersClearlyAnswer(2, 1))
        assertTrue(AutoCalm.othersClearlyAnswer(2, 2))
        assertTrue(AutoCalm.othersClearlyAnswer(1, 1))
        assertFalse(AutoCalm.othersClearlyAnswer(1, 0))
        assertFalse(AutoCalm.othersClearlyAnswer(0, 0))
    }

    @Test
    fun aSearchIsSaidOnTheScreenOnceItLastsOrIsConfirmed() {
        assertFalse(AutoCalm.shown(searchingForMs = 0L, confirmed = false))
        assertFalse(AutoCalm.shown(AutoCalm.SEARCH_SHOWN_AFTER_MS - 1, false))
        assertTrue(AutoCalm.shown(AutoCalm.SEARCH_SHOWN_AFTER_MS, false))
        assertTrue(AutoCalm.shown(0L, confirmed = true))
        // the engine counts from the moment THIS search was entered: on a network that drops again and again every gap is a new one
        assertTrue(AutoCalm.shown(120_000L, false))
    }

    @Test
    fun anotherUserIdCannotWaitOtherAddressesCan() {
        val a = EthaReport.fingerprint(listOf(
            EthaReport.LineKey("185.1.2.3", "443", "EthaVPN-REALITY-relay-FRA9-443", "11111111-aaaa-4bbb-8ccc-000000000001"),
            EthaReport.LineKey("2a01:4f8::7", "443", "EthaVPN-REALITY-relay-FRA4-443", "11111111-aaaa-4bbb-8ccc-000000000001")))
        val otherAddress = EthaReport.fingerprint(listOf(
            EthaReport.LineKey("185.1.2.3", "443", "EthaVPN-REALITY-relay-FRA9-443", "11111111-aaaa-4bbb-8ccc-000000000001"),
            EthaReport.LineKey("45.9.8.7", "443", "EthaVPN-REALITY-relay-FRA17-2-443", "11111111-aaaa-4bbb-8ccc-000000000001")))
        val otherId = EthaReport.fingerprint(listOf(
            EthaReport.LineKey("185.1.2.3", "443", "EthaVPN-REALITY-relay-FRA9-443", "22222222-aaaa-4bbb-8ccc-000000000002"),
            EthaReport.LineKey("2a01:4f8::7", "443", "EthaVPN-REALITY-relay-FRA4-443", "22222222-aaaa-4bbb-8ccc-000000000002")))
        assertEquals(setOf("11111111-aaaa-4bbb-8ccc-000000000001"), EthaReport.userIds(a))            // an IPv6 address has colons of its own
        assertTrue(a != otherAddress && EthaReport.userIds(a) == EthaReport.userIds(otherAddress))      // the same identity: the lines wait
        assertTrue(EthaReport.userIds(a) != EthaReport.userIds(otherId))                                // another identity: at once
        assertEquals(emptySet<String>(), EthaReport.userIds(""))
        assertEquals(emptySet<String>(), EthaReport.userIds("1.2.3.4:443:EthaVPN-X-1-443:"))            // a line without an id names none
    }

    @Test
    fun theWindowsAreWhatTheNotesSay() {
        assertEquals(30_000L, AutoCalm.QUIET_APPLY_MS)
        assertEquals(300_000L, AutoCalm.QUIET_AWAKE_MS)
        assertEquals(30_000L, AutoCalm.PENDING_IN_SEARCH_MS)
        assertEquals(5_000L, AutoCalm.SEARCH_SHOWN_AFTER_MS)
        assertEquals(3_000L, AutoCalm.SECOND_LOOK_MS)
    }

    // ---- 4.0.2

    @Test
    fun aFailedTestIsAskedAgainWhileThePhonesOwnBytesPass() {
        // the line in use found no answer in its window; what came back for the phone's own apps through the tunnel meanwhile decides
        assertFalse(AutoCalm.carried(0L))
        assertFalse(AutoCalm.carried(AutoCalm.CARRY_MIN_BYTES - 1))        // a keep-alive, a push: says nothing
        assertTrue(AutoCalm.carried(AutoCalm.CARRY_MIN_BYTES))
        assertTrue(AutoCalm.carried(5_000_000L))
        // the engine hands -1 where there is no tunnel to ask: that is no traffic
        assertFalse(AutoCalm.carried(-1L))
        assertEquals(4_096L, AutoCalm.CARRY_MIN_BYTES)
    }

    @Test
    fun aPullIsBelievedUnlessTheLineCarriedInBulkMeanwhile() {
        // a line the network has soft-killed lets a handshake's few kilobytes through and nothing more: its pull is believed
        assertFalse(AutoCalm.carriedBulk(0L))
        assertFalse(AutoCalm.carriedBulk(AutoCalm.CARRY_MIN_BYTES))
        assertFalse(AutoCalm.carriedBulk(AutoCalm.CARRY_BULK_BYTES - 1))
        assertFalse(AutoCalm.carriedBulk(-1L))
        // half of what the pull itself asks for came back for the phone's own apps: the line carries
        assertTrue(AutoCalm.carriedBulk(AutoCalm.CARRY_BULK_BYTES))
        assertTrue(AutoCalm.carriedBulk(2_000_000L))
        assertEquals(65_536L, AutoCalm.CARRY_BULK_BYTES)
        assertTrue(AutoCalm.CARRY_BULK_BYTES > AutoCalm.CARRY_MIN_BYTES)
    }

    @Test
    fun aMeasurementThePhoneSleptUnderIsNoMeasurement() {
        // awake all the way: the two clocks ran alike
        assertFalse(AutoCalm.sleptUnder(elapsedMs = 4_000L, awakeMs = 4_000L, heldAtStart = false, heldAtEnd = false))
        assertFalse(AutoCalm.sleptUnder(4_000L, 3_990L, heldAtStart = false, heldAtEnd = false))      // they are read one after the other
        assertFalse(AutoCalm.sleptUnder(4_000L, 4_000L - AutoCalm.SLEEP_SLACK_MS, heldAtStart = false, heldAtEnd = false))
        // the clock that runs through a sleep got ahead of the awake clock: the phone slept under it
        assertTrue(AutoCalm.sleptUnder(4_000L, 4_000L - AutoCalm.SLEEP_SLACK_MS - 1, heldAtStart = false, heldAtEnd = false))
        assertTrue(AutoCalm.sleptUnder(600_000L, 4_000L, heldAtStart = false, heldAtEnd = false))
        // the system was holding the app back when it began, or when it ended: its time limits ran out in the dark
        assertTrue(AutoCalm.sleptUnder(4_000L, 4_000L, heldAtStart = true, heldAtEnd = false))
        assertTrue(AutoCalm.sleptUnder(4_000L, 4_000L, heldAtStart = false, heldAtEnd = true))
        // an awake clock ahead of the other (it cannot be, but for the order of the two readings): nothing slept
        assertFalse(AutoCalm.sleptUnder(4_000L, 4_500L, heldAtStart = false, heldAtEnd = false))
        assertEquals(1_000L, AutoCalm.SLEEP_SLACK_MS)
    }
}
