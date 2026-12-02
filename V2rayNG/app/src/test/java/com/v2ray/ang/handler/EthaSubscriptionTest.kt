package com.v2ray.ang.handler

import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.entities.SubscriptionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class EthaSubscriptionTest {

    @Test
    fun userInfoParsesTheApiShape() {
        val info = EthaSubscription.parseUserInfo("upload=0; download=1234567; total=21474836480; expire=1790000000")!!
        assertEquals(0L, info.upload)
        assertEquals(1234567L, info.download)
        assertEquals(21474836480L, info.total)
        assertEquals(1790000000L, info.expire)
    }

    @Test
    fun userInfoKeepsServerSemanticsForZero() {
        val info = EthaSubscription.parseUserInfo("upload=0; download=0; total=0; expire=0")!!
        assertEquals(0L, info.total)          // unlimited
        assertEquals(0L, info.expire)         // never
        assertEquals(Long.MAX_VALUE, EthaSubscription.daysLeft(0L))
    }

    @Test
    fun userInfoToleratesGarbage() {
        assertNull(EthaSubscription.parseUserInfo(null))
        assertNull(EthaSubscription.parseUserInfo(""))
        assertNull(EthaSubscription.parseUserInfo("nonsense"))
        val partial = EthaSubscription.parseUserInfo("download=5; total=abc; expire=")!!
        assertEquals(5L, partial.download)
        assertEquals(-1L, partial.total)
        assertEquals(-1L, partial.expire)
        assertEquals(-1L, partial.upload)
        assertEquals(12L, EthaSubscription.parseUserInfo("download=12.7")!!.download)
    }

    @Test
    fun daysLeftRoundsUpAndNeverGoesNegative() {
        val now = 1_700_000_000L
        assertEquals(1L, EthaSubscription.daysLeft(now + 1, now))
        assertEquals(1L, EthaSubscription.daysLeft(now + 86400, now))
        assertEquals(2L, EthaSubscription.daysLeft(now + 86401, now))
        assertEquals(0L, EthaSubscription.daysLeft(now - 5, now))
        assertNull(EthaSubscription.daysLeft(-1, now))
    }

    @Test
    fun headerTextDecodesBase64OrPassesPlain() {
        assertEquals("EthaVPN", EthaSubscription.decodeHeaderText("base64:RXRoYVZQTg=="))
        assertEquals("سلام", EthaSubscription.decodeHeaderText("base64:2LPZhNin2YU="))
        assertEquals("plain", EthaSubscription.decodeHeaderText("  plain "))
        assertNull(EthaSubscription.decodeHeaderText(""))
        assertNull(EthaSubscription.decodeHeaderText("base64:***"))
        assertNull(EthaSubscription.decodeHeaderText(null))
    }

    @Test
    fun updateIntervalIsHoursToMinutesWithAFloor() {
        assertEquals(720L, EthaSubscription.updateIntervalMinutes("12"))
        assertEquals(60L, EthaSubscription.updateIntervalMinutes("1"))
        assertTrue(EthaSubscription.updateIntervalMinutes("1")!! >= AppConfig.SUBSCRIPTION_MIN_INTERVAL_MINUTES)
        assertNull(EthaSubscription.updateIntervalMinutes("0"))
        assertNull(EthaSubscription.updateIntervalMinutes("x"))
        assertNull(EthaSubscription.updateIntervalMinutes(null))
    }

    @Test
    fun subLinkRecognition() {
        val host = AppConfig.ETHA_SUB_HOST
        assertTrue(EthaSubscription.isSubLink("https://$host/sub/0123456789abcdef"))
        assertTrue(EthaSubscription.isSubLink("https://$host/sub/0123456789abcdef#EthaVPN"))
        assertTrue(EthaSubscription.isSubLink("HTTPS://${host.uppercase()}/sub/0123456789abcdef"))
        assertFalse(EthaSubscription.isSubLink("http://$host/sub/0123456789abcdef"))
        assertFalse(EthaSubscription.isSubLink("https://evil.example/sub/0123456789abcdef"))
        assertFalse(EthaSubscription.isSubLink("https://$host/sub/"))
        assertFalse(EthaSubscription.isSubLink("https://$host/sub/abc"))
        assertFalse(EthaSubscription.isSubLink("https://$host/sub/0123456789abcdef/x"))
        assertFalse(EthaSubscription.isSubLink("https://$host/dl/"))
        assertFalse(EthaSubscription.isSubLink("vless://x"))
        assertFalse(EthaSubscription.isSubLink(null))
        assertFalse(EthaSubscription.isSubLink("not a url at all ://"))
    }

    @Test
    fun linksComeFromFraSkyrayconfigOnly() {
        assertEquals(listOf("fra.skyrayconfig.org"), AppConfig.ETHA_SUB_HOSTS)
        assertEquals("fra.skyrayconfig.org", AppConfig.ETHA_SUB_HOST)
        assertTrue(EthaSubscription.isSubLink("https://fra.skyrayconfig.org/sub/XXXXXXXXXXXXXX"))
        // the earlier addresses, the tunnels' address, the bare domain and look-alikes are not a link
        for (h in listOf("fra.mobileiphonez.org", "fra.mobileiphone.org", "api.mobileiphonez.org", "mobileiphonez.org",
                         "fra.skyrayconfig.org.evil.example", "skyrayconfig.org")) {
            assertFalse(h, EthaSubscription.isSubLink("https://$h/sub/0123456789abcdef"))
        }
        assertFalse(EthaSubscription.isSubLink("https://evil.example/fra.skyrayconfig.org/sub/0123456789abcdef"))
        assertEquals("0123456789abcdef", EthaSubscription.tokenOf("https://fra.skyrayconfig.org/sub/0123456789abcdef#EthaVPN"))
        assertNull(EthaSubscription.tokenOf("https://fra.mobileiphone.org/sub/0123456789abcdef"))
        assertNull(EthaSubscription.tokenOf(null))
    }

    @Test
    fun anEarlierAddressBecomesFraSkyrayconfigWithTheSameToken() {
        assertEquals("https://fra.skyrayconfig.org/sub/0123456789abcdef#EthaVPN",
            EthaSubscription.migratedUrl("https://fra.mobileiphone.org/sub/0123456789abcdef#EthaVPN"))
        assertEquals("https://fra.skyrayconfig.org/sub/0123456789abcdef",
            EthaSubscription.migratedUrl("https://FRA.MOBILEIPHONEZ.ORG/sub/0123456789abcdef"))
        assertNull(EthaSubscription.migratedUrl("https://fra.skyrayconfig.org/sub/0123456789abcdef"))   // already there
        assertNull(EthaSubscription.migratedUrl("https://api.mobileiphonez.org/sub/0123456789abcdef"))  // never a link address
        assertNull(EthaSubscription.migratedUrl("https://fra.mobileiphone.org/dl/latest.json"))
        assertNull(EthaSubscription.migratedUrl("https://fra.mobileiphone.org/sub/abc"))
        assertNull(EthaSubscription.migratedUrl("http://fra.mobileiphone.org/sub/0123456789abcdef"))
        assertNull(EthaSubscription.migratedUrl("https://evil.example/sub/0123456789abcdef"))
        assertNull(EthaSubscription.migratedUrl(null))
    }

    @Test
    fun oneAccountWhateverTheAddressOrName() {
        val new = "https://fra.skyrayconfig.org/sub/0123456789abcdef"
        assertTrue(EthaSubscription.sameAccount(new, "$new#EthaVPN"))
        assertTrue(EthaSubscription.sameAccount("https://fra.mobileiphone.org/sub/0123456789abcdef#EthaVPN", new))
        assertFalse(EthaSubscription.sameAccount(new, "https://fra.skyrayconfig.org/sub/fedcba9876543210"))
        assertFalse(EthaSubscription.sameAccount(new, "https://evil.example/sub/0123456789abcdef"))
        assertFalse(EthaSubscription.sameAccount(new, ""))
        assertFalse(EthaSubscription.sameAccount(null, null))
    }

    @Test
    fun extractsTheLinkFromPastedText() {
        val host = AppConfig.ETHA_SUB_HOST
        val link = "https://$host/sub/0123456789abcdef"
        assertEquals(link, EthaSubscription.extractSubLink("🔗 Your link:\n$link\n\nTap it."))
        assertEquals(link, EthaSubscription.extractSubLink("لینک شما: $link، بعد وصل شوید."))
        assertEquals(link, EthaSubscription.extractSubLink(link))
        val newLink = "https://fra.skyrayconfig.org/sub/XXXXXXXXXXXXXX"
        assertEquals(newLink, EthaSubscription.extractSubLink("👇 Tap the link below, or the button.\n$newLink"))
        // a message with an earlier address gives the link on the current one
        assertEquals(newLink, EthaSubscription.extractSubLink("🔗 https://fra.mobileiphone.org/sub/XXXXXXXXXXXXXX."))
        // the invisible marks of a right-to-left message around the link (they are not spaces)
        assertEquals(newLink, EthaSubscription.extractSubLink("‏$newLink‏"))
        assertEquals(newLink, EthaSubscription.extractSubLink("لینک شما:\n⁨$newLink⁩."))
        assertEquals(newLink, EthaSubscription.extractSubLink("$newLink‏."))
        assertNull(EthaSubscription.extractSubLink("https://api.mobileiphonez.org/sub/XXXXXXXXXXXXXX"))
        assertNull(EthaSubscription.extractSubLink("nothing here"))
        assertNull(EthaSubscription.extractSubLink(null))
    }

    // ---------------------------------------------------------------- 4.0.0: a code in place of the link

    private val code = "0a1b2c3d4e5f60718293a4b5c6d7e8f9"
    private val codeLink = "https://fra.skyrayconfig.org/sub/0a1b2c3d4e5f60718293a4b5c6d7e8f9"

    @Test
    fun aCodeIsTheTokenAloneAndBecomesTheLinkTheAppUses() {
        assertEquals(codeLink, EthaSubscription.linkOfCode(code))
        assertEquals(codeLink, EthaSubscription.linkOfCode("  $code\n"))
        assertEquals(codeLink, EthaSubscription.linkOfCode(code.uppercase()))          // typed in capitals: the same token
        assertEquals(codeLink, EthaSubscription.linkOfCode("`$code`"))                 // copied with the marks of a code block
        assertEquals(codeLink, EthaSubscription.linkOfCode("«$code»."))
        assertEquals(codeLink, EthaSubscription.linkOfCode("\u200f$code\u200f"))       // the direction marks of a right-to-left message
        assertTrue(EthaSubscription.isSubLink(EthaSubscription.linkOfCode(code)))
        assertEquals(code, EthaSubscription.tokenOf(EthaSubscription.linkOfCode(code)))
        // only the shape the service makes: 32 hexadecimal characters, no more, no fewer, nothing else
        assertNull(EthaSubscription.linkOfCode(code.dropLast(1)))
        assertNull(EthaSubscription.linkOfCode(code + "0"))
        assertNull(EthaSubscription.linkOfCode(code.replaceRange(5, 6, "g")))
        assertNull(EthaSubscription.linkOfCode("0a1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9"))   // a UUID is not a code
        assertNull(EthaSubscription.linkOfCode("0a1b2c3d 4e5f6071 8293a4b5 c6d7e8f9"))
        assertNull(EthaSubscription.linkOfCode("12345678"))
        assertNull(EthaSubscription.linkOfCode("hello"))
        assertNull(EthaSubscription.linkOfCode(""))
        assertNull(EthaSubscription.linkOfCode(null))
    }

    @Test
    fun aCodeIsFoundInPastedTextAndALinkStillIs() {
        assertEquals(codeLink, EthaSubscription.extractSubLink(code))
        assertEquals(codeLink, EthaSubscription.extractSubLink("کد اشتراک شما:\n$code"))
        assertEquals(codeLink, EthaSubscription.extractSubLink("Your subscription code: $code."))
        assertEquals(codeLink, EthaSubscription.extractSubLink("\u2068$code\u2069"))
        // a link is taken as before, on every address it was ever handed out on
        assertEquals(codeLink, EthaSubscription.extractSubLink(codeLink))
        assertEquals(codeLink, EthaSubscription.extractSubLink("https://www.harlow-systems.org/sub/$code"))
        assertEquals("$codeLink#EthaVPN", EthaSubscription.extractSubLink("https://fra.mobileiphone.org/sub/$code#EthaVPN"))
        // what stands first is taken
        val other = "https://fra.skyrayconfig.org/sub/ffffffffffffffffffffffffffffffff"
        assertEquals(other, EthaSubscription.extractSubLink("$other\n$code"))
        assertEquals(codeLink, EthaSubscription.extractSubLink("$code\n$other"))
        // nothing that only looks like one
        assertNull(EthaSubscription.extractSubLink("order 0a1b2c3d4e5f60718293a4b5c6d7e8f arrived"))
        assertNull(EthaSubscription.extractSubLink("https://example.org/sub/$code"))
        assertNull(EthaSubscription.extractSubLink("md5:$code"))
        assertTrue(EthaSubscription.sameAccount(EthaSubscription.extractSubLink(code), "https://fra.mobileiphonez.org/sub/$code#x"))
    }

    @Test
    fun endedIsPastTheExpiryOrOutOfData() {
        val now = 1_800_000_000L
        fun item(expire: Long, total: Long, down: Long = 0, up: Long = 0) = SubscriptionItem().apply { this.expire = expire; this.total = total; download = down; upload = up }
        assertFalse(EthaSubscription.ended(item(now + 86400, 10_000, 100, 100), now))
        assertTrue(EthaSubscription.ended(item(now - 1, 10_000, 100, 100), now))            // the box's refusal sets the expiry to the past too
        assertTrue(EthaSubscription.ended(item(now + 86400, 10_000, 9_000, 1_000), now))    // data used up
        assertTrue(EthaSubscription.ended(item(now + 86400, 10_000, 20_000, 0), now))
        assertFalse(EthaSubscription.ended(item(0, 0, 5_000_000, 0), now))                  // no expiry, unlimited
        assertFalse(EthaSubscription.ended(item(-1, -1, 0, 0), now))                        // the headers never came: not known to have ended
        assertFalse(EthaSubscription.ended(item(now + 1, 0, 0, 0), now))
    }

    @Test
    fun theAccountTakenLastIsTheOneThePhoneHolds() {
        val a = "https://fra.skyrayconfig.org/sub/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa#EthaVPN"
        val b = "https://fra.skyrayconfig.org/sub/bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb#EthaVPN"
        val c = "https://fra.skyrayconfig.org/sub/cccccccccccccccccccccccccccccccc"
        val foreign = "https://example.org/another/provider"
        fun s(guid: String, url: String, lines: Boolean) = EthaSubscription.Stored(guid, url, lines)
        // a new phone: nothing else to remove
        assertEquals(emptyList<String>(), EthaSubscription.afterImport(listOf(s("1", a, true)), a, added = true))
        assertEquals(emptyList<String>(), EthaSubscription.afterImport(listOf(s("1", a, false)), a, added = true))   // its first fetch failed: it stays, Paste tries again
        // the next subscription arrived with lines: the one before goes, whatever its state
        assertEquals(listOf("1"), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, true)), b, added = true))
        assertEquals(listOf("1"), EthaSubscription.afterImport(listOf(s("1", a, false), s("2", b, true)), b, added = true))
        // an unknown code, a refusal, no network: the new one goes and the old one stays
        assertEquals(listOf("2"), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, false)), b, added = true))
        // a phone that an earlier version left with two: taking the second one's code again makes it the one
        assertEquals(listOf("1"), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, true)), b, added = false))
        assertEquals(listOf("2"), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, true)), a, added = false))
        // already stored and without lines (a fetch that failed): nothing is thrown away on a second failure
        assertEquals(emptyList<String>(), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, false)), b, added = false))
        // three stored: all the others go
        assertEquals(listOf("1", "2"), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, true), s("3", c, true)), c, added = true))
        // the same account under another name or an earlier address is the same account
        assertEquals(listOf("1"), EthaSubscription.afterImport(listOf(s("1", a, true), s("2", b, true)), b.substringBefore('#'), added = true))
        // another provider's subscription (expert mode) is never touched, and is no reason to remove ours
        assertEquals(emptyList<String>(), EthaSubscription.afterImport(listOf(s("9", foreign, true), s("1", a, true)), a, added = true))
        assertEquals(listOf("1"), EthaSubscription.afterImport(listOf(s("9", foreign, true), s("1", a, true), s("2", b, true)), b, added = true))
        // a link that is not stored at all (the import stored nothing): nothing to do
        assertEquals(emptyList<String>(), EthaSubscription.afterImport(listOf(s("1", a, true)), b, added = true))
        assertEquals(emptyList<String>(), EthaSubscription.afterImport(emptyList(), a, added = true))
    }

    @Test
    fun applyHeadersFillsTheItemAndLeavesItAloneOtherwise() {
        val sub = SubscriptionItem(remarks = "EthaVPN", url = "https://x/sub/0123456789abcdef")
        assertFalse(EthaSubscription.applyHeaders(sub, mapOf("content-type" to "text/plain")))
        assertEquals(-1L, sub.total)
        assertEquals(-1L, sub.infoUpdated)
        val headers = mapOf(
            "subscription-userinfo" to "upload=0; download=100; total=0; expire=0",
            "profile-title" to "base64:UmV6YQ==",
            "announce" to "base64:2LPZhNin2YU=",
            "support-url" to "https://t.me/freeandsecurevpn",
            "profile-web-page-url" to "https://x/sub/0123456789abcdef",
            "profile-update-interval" to "12",
        )
        assertTrue(EthaSubscription.applyHeaders(sub, headers))
        assertEquals(100L, sub.download)
        assertEquals(0L, sub.total)
        assertEquals(0L, sub.expire)
        assertEquals("Reza", sub.profileTitle)
        assertEquals("سلام", sub.announce)
        assertEquals("https://t.me/freeandsecurevpn", sub.supportUrl)
        assertEquals("https://x/sub/0123456789abcdef", sub.webPageUrl)
        assertEquals(720L, sub.updateInterval)
        assertTrue(sub.autoUpdate)
        assertTrue(sub.infoUpdated > 0)
        // a later fetch without an announce clears it (the header is present but empty)
        EthaSubscription.applyHeaders(sub, mapOf("announce" to ""))
        assertNull(sub.announce)
        // a broken userinfo keeps the last good numbers
        EthaSubscription.applyHeaders(sub, mapOf("subscription-userinfo" to "garbage"))
        assertEquals(100L, sub.download)
    }

    @Test
    fun base64DecoderHandlesPaddingAndUrlAlphabet() {
        assertEquals("hello", String(EthaSubscription.base64Decode("aGVsbG8=")!!))
        assertEquals("hello", String(EthaSubscription.base64Decode("aGVsbG8")!!))
        assertEquals("hello", String(EthaSubscription.base64Decode("aGVs\nbG8=")!!))
        assertNull(EthaSubscription.base64Decode("!!"))
        assertNull(EthaSubscription.base64Decode(""))
    }

    @Test
    fun staleWhenNeverFetchedOrOlderThanAnHour() {
        val now = 10_000_000_000L
        assertTrue(EthaSubscription.isStale(-1L, now))
        assertTrue(EthaSubscription.isStale(0L, now))
        assertTrue(EthaSubscription.isStale(now - AppConfig.ETHA_SUB_STALE_MS, now))
        assertFalse(EthaSubscription.isStale(now - AppConfig.ETHA_SUB_STALE_MS + 1, now))
        assertFalse(EthaSubscription.isStale(now, now))
        assertEquals(180L, AppConfig.ETHA_SUB_UPDATE_MINUTES)                 // = the API's 3 h
        assertEquals(180L, EthaSubscription.updateIntervalMinutes("3"))
    }

    @Test
    fun quotaTextDropsTheDecimalOfAWholeNumber() {
        val gb = 1L shl 30
        assertEquals("120 GB", EthaSubscription.quotaText(120 * gb, Locale.US))
        assertEquals("70.2 GB", EthaSubscription.quotaText((70.2 * gb).toLong(), Locale.US))
        assertEquals("120 GB", EthaSubscription.quotaText(120 * gb - 1, Locale.US))      // 119.99… reads 120, never 120.0
        assertEquals("1 GB", EthaSubscription.quotaText(gb, Locale.US))
        assertEquals("1.5 GB", EthaSubscription.quotaText(gb + gb / 2, Locale.US))
        assertEquals("205 MB", EthaSubscription.quotaText(214748365L, Locale.US))        // the trial's 0.2 GB
        assertEquals("512 KB", EthaSubscription.quotaText(512 * 1024L, Locale.US))
    }

    @Test
    fun hopLinksMoveToTheCurrentAddressToo() {
        assertEquals("https://fra.skyrayconfig.org/sub/0123456789abcdef", EthaSubscription.migratedUrl("https://www.harlow-systems.org/sub/0123456789abcdef"))
        assertEquals("https://fra.skyrayconfig.org/sub/0123456789abcdef#N", EthaSubscription.migratedUrl("https://harlow-systems.org/sub/0123456789abcdef#N"))
        assertEquals("https://fra.skyrayconfig.org/sub/0123456789abcdef", EthaSubscription.extractSubLink("لینک: https://www.harlow-systems.org/sub/0123456789abcdef ."))
        assertFalse(EthaSubscription.isSubLink("https://www.harlow-systems.org/sub/0123456789abcdef"))   // ours, but never used as it is
        assertTrue(EthaSubscription.sameAccount("https://www.harlow-systems.org/sub/0123456789abcdef", "https://fra.skyrayconfig.org/sub/0123456789abcdef#X"))
    }
}
