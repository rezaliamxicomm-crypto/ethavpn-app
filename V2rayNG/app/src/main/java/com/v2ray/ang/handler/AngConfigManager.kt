package com.v2ray.ang.handler

import android.content.Context
import android.graphics.Bitmap
import android.text.TextUtils
import com.v2ray.ang.AngApplication
import com.v2ray.ang.util.MessageUtil
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreConfigManager
import com.v2ray.ang.dto.SubscriptionUpdateResult
import com.v2ray.ang.dto.UrlContentRequest
import com.v2ray.ang.dto.UrlContentResponse
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.dto.entities.SubscriptionCache
import com.v2ray.ang.dto.entities.SubscriptionItem
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.isNotNullEmpty
import com.v2ray.ang.fmt.CustomFmt
import com.v2ray.ang.fmt.Hysteria2Fmt
import com.v2ray.ang.fmt.ShadowsocksFmt
import com.v2ray.ang.fmt.SocksFmt
import com.v2ray.ang.fmt.TrojanFmt
import com.v2ray.ang.fmt.VlessFmt
import com.v2ray.ang.fmt.VmessFmt
import com.v2ray.ang.fmt.WireguardFmt
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.JsonUtil
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.QRCodeDecoder
import com.v2ray.ang.util.Utils
import java.net.URI

object AngConfigManager {

    /** When the box last gave its own signed word to a fetch of our link — its lines or its refusal, by any way (3.1.0). Auto's
     *  search reads it before and after its call: a changed value is the box's answer, the same value a call that reached
     *  nobody, or only something on the way that answered in its place (SearchFetch). */
    @Volatile var oursAnsweredAt = 0L

    // Parser mapping for different config types (lazy initialized)
    private val configFmtParsers: Map<String, (String) -> ProfileItem?> by lazy {
        mapOf(
            EConfigType.VMESS.protocolScheme to VmessFmt::parse,
            EConfigType.SHADOWSOCKS.protocolScheme to ShadowsocksFmt::parse,
            EConfigType.SOCKS.protocolScheme to SocksFmt::parse,
            AppConfig.SOCKS4 to SocksFmt::parse,
            AppConfig.SOCKS5 to SocksFmt::parse,
            EConfigType.TROJAN.protocolScheme to TrojanFmt::parse,
            EConfigType.VLESS.protocolScheme to VlessFmt::parse,
            EConfigType.WIREGUARD.protocolScheme to WireguardFmt::parse,
            EConfigType.HYSTERIA2.protocolScheme to Hysteria2Fmt::parse,
            AppConfig.HY2 to Hysteria2Fmt::parse
        )
    }

    /**
     * Shares the configuration to the clipboard.
     *
     * @param context The context.
     * @param guid The GUID of the configuration.
     * @return The result code.
     */
    fun share2Clipboard(context: Context, guid: String): Int {
        try {
            val conf = shareConfig(guid)
            if (TextUtils.isEmpty(conf)) {
                return -1
            }

            Utils.setClipboard(context, conf)

        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share config to clipboard", e)
            return -1
        }
        return 0
    }

    /**
     * Shares non-custom configurations to the clipboard.
     *
     * @param context The context.
     * @param serverList The list of server GUIDs.
     * @return The number of configurations shared.
     */
    fun shareNonCustomConfigsToClipboard(context: Context, serverList: List<String>): Int {
        try {
            val sb = StringBuilder()
            for (guid in serverList) {
                val url = shareConfig(guid)
                if (TextUtils.isEmpty(url)) {
                    continue
                }
                sb.append(url)
                sb.appendLine()
            }
            if (sb.count() > 0) {
                Utils.setClipboard(context, sb.toString())
            }
            return sb.lines().count() - 1
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share non-custom configs to clipboard", e)
            return -1
        }
    }

    /**
     * Shares the configuration as a QR code.
     *
     * @param guid The GUID of the configuration.
     * @return The QR code bitmap.
     */
    fun share2QRCode(guid: String): Bitmap? {
        try {
            val conf = shareConfig(guid)
            if (TextUtils.isEmpty(conf)) {
                return null
            }
            return QRCodeDecoder.createQRCode(conf)

        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share config as QR code", e)
            return null
        }
    }

    /**
     * Shares the full content of the configuration to the clipboard.
     *
     * @param context The context.
     * @param guid The GUID of the configuration.
     * @return The result code.
     */
    fun shareFullContent2Clipboard(context: Context, guid: String?): Int {
        try {
            if (guid == null) return -1
            val result = CoreConfigManager.getV2rayConfig(context, guid)
            if (result.status) {
                Utils.setClipboard(context, result.content)
            } else {
                return -1
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share full content to clipboard", e)
            return -1
        }
        return 0
    }

    /**
     * Shares the configuration.
     *
     * @param guid The GUID of the configuration.
     * @return The configuration string.
     */
    private fun shareConfig(guid: String): String {
        try {
            val config = MmkvManager.decodeServerConfig(guid) ?: return ""

            return config.configType.protocolScheme + when (config.configType) {
                EConfigType.VMESS -> VmessFmt.toUri(config)
                EConfigType.SHADOWSOCKS -> ShadowsocksFmt.toUri(config)
                EConfigType.SOCKS -> SocksFmt.toUri(config)
                EConfigType.VLESS -> VlessFmt.toUri(config)
                EConfigType.TROJAN -> TrojanFmt.toUri(config)
                EConfigType.WIREGUARD -> WireguardFmt.toUri(config)
                EConfigType.HYSTERIA2 -> Hysteria2Fmt.toUri(config)
                else -> {}
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to share config for GUID: $guid", e)
            return ""
        }
    }

    /**
     * Imports a batch of configurations.
     *
     * @param server The server string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return A pair containing the number of configurations and subscriptions imported.
     */
    fun importBatchConfig(server: String?, subid: String, append: Boolean): Pair<Int, Int> {
        var count = parseBatchConfig(Utils.decode(server), subid, append)
        if (count <= 0) {
            count = parseBatchConfig(server, subid, append)
        }
        if (count <= 0) {
            count = parseCustomConfigServer(server, subid, append)
        }

        var countSub = parseBatchSubscription(server)
        if (countSub <= 0) {
            countSub = parseBatchSubscription(Utils.decode(server))
        }
        if (countSub > 0) {
            updateConfigViaSubAll()
        }

        return count to countSub
    }

    /**
     * Parses a batch of subscriptions.
     *
     * @param servers The servers string.
     * @return The number of subscriptions parsed.
     */
    private fun parseBatchSubscription(servers: String?): Int {
        try {
            if (servers == null) {
                return 0
            }

            var count = 0
            servers.lines()
                .distinct()
                .forEach { str ->
                    if (Utils.isValidSubUrl(str)) {
                        count += importUrlAsSubscription(str)
                    }
                }
            return count
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to parse batch subscription", e)
        }
        return 0
    }

    /**
     * Parses a batch of configurations.
     *
     * @param servers The servers string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return The number of configurations parsed.
     */
    private fun parseBatchConfig(servers: String?, subid: String, append: Boolean): Int {
        try {
            if (servers == null) {
                return 0
            }
            // Find the currently selected server that belongs to the same subscription before replacement.
            val removedSelected = getRemovedSelectedProfile(subid, append)

            val subItem = MmkvManager.decodeSubscription(subid)

            // Parse all configs first (no I/O during parsing)
            val configs = mutableListOf<ProfileItem>()
            servers.lines()
                .distinct()
                .reversed()
                .forEach {
                    val config = parseConfig(it, subid, subItem)
                    if (config != null) {
                        configs.add(config)
                    }
                }

            // Batch save all parsed configs (only one serverList read/write)
            if (configs.isNotEmpty()) {
                if (!append) {
                    MmkvManager.removeServerViaSubid(subid)
                }
                val keyToProfile = batchSaveConfigs(configs, subid)
                val matchKey = findMatchedProfileKey(keyToProfile, removedSelected)
                matchKey?.let { MmkvManager.setSelectServer(it) }
            }

            return configs.size
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to parse batch config", e)
        }
        return 0
    }

    /**
     * Batch save configurations to reduce serverList read/write operations.
     * Reads serverList once, saves all configs, then writes serverList once.
     *
     * @param configs The list of ProfileItem to save.
     * @param subid The subscription ID.
     * @return Map of generated keys to their corresponding ProfileItem.
     */
    private fun batchSaveConfigs(configs: List<ProfileItem>, subid: String): Map<String, ProfileItem> {
        val keyToProfile = mutableMapOf<String, ProfileItem>()

        // Read serverList once
        val serverList = MmkvManager.decodeServerList(subid)

        configs.forEach { config ->
            val key = Utils.getUuid()
            // Save profile directly without updating serverList
            MmkvManager.encodeProfileDirect(key, JsonUtil.toJson(config))

            if (!serverList.contains(key)) {
                serverList.add(0, key)
            }
            keyToProfile[key] = config
        }

        // Write serverList once
        MmkvManager.encodeServerList(serverList, subid)
        return keyToProfile
    }

    /**
     * Finds a matched profile key from the given key-profile map using multi-level matching.
     * Matching priority (from highest to lowest):
     * 1. Exact match: server + port + password
     * 2. Match by remarks (exact match)
     * 3. Match by server + port
     * 4. Match by server only
     *
     * @param keyToProfile Map of server keys to their ProfileItem
     * @param target Target profile to match
     * @return Matched key or null
     */
    private fun findMatchedProfileKey(keyToProfile: Map<String, ProfileItem>, target: ProfileItem?): String? {
        if (keyToProfile.isEmpty()) return null
        if (target == null) return null

        // Level 0: Full match (remarks + server + port + password)
        if (target.remarks.isNotBlank()) {
            keyToProfile.entries.firstOrNull { (_, saved) ->
                isSameText(saved.remarks, target.remarks) &&
                        isSameText(saved.server, target.server) &&
                        isSameText(saved.serverPort, target.serverPort) &&
                        isSameText(saved.password, target.password)
            }?.key?.let { return it }
        }

        // Level 1: Match by remarks
        if (target.remarks.isNotBlank()) {
            keyToProfile.entries.firstOrNull { (_, saved) ->
                isSameText(saved.remarks, target.remarks)
            }?.key?.let { return it }
        }

        // Level 2: Exact match (server + port + password)
        keyToProfile.entries.firstOrNull { (_, saved) ->
            isSameText(saved.server, target.server) &&
                    isSameText(saved.serverPort, target.serverPort) &&
                    isSameText(saved.password, target.password)
        }?.key?.let { return it }

        // Level 3: Match by server + port
        keyToProfile.entries.firstOrNull { (_, saved) ->
            isSameText(saved.server, target.server) &&
                    isSameText(saved.serverPort, target.serverPort)
        }?.key?.let { return it }

        // Level 4: Match by server only
        keyToProfile.entries.firstOrNull { (_, saved) ->
            isSameText(saved.server, target.server)
        }?.key?.let { return it }

        // If old selected node cannot be matched, fall back to the first imported config.
        return keyToProfile.keys.firstOrNull()
    }

    /**
     * Returns the currently selected profile if it belongs to the target subscription and will be replaced.
     */
    private fun getRemovedSelectedProfile(subid: String, append: Boolean): ProfileItem? {
        if (subid.isBlank() || append) return null

        return MmkvManager.getSelectServer()
            .takeIf { it?.isNotBlank() == true }
            ?.let { MmkvManager.decodeServerConfig(it) }
            ?.takeIf { it.subscriptionId == subid }
    }

    /**
     * Case-insensitive trimmed string comparison.
     *
     * @param left First string
     * @param right Second string
     * @return True if both are non-empty and equal (case-insensitive, trimmed)
     */
    private fun isSameText(left: String?, right: String?): Boolean {
        if (left.isNullOrBlank() || right.isNullOrBlank()) return false
        return left.trim().equals(right.trim(), ignoreCase = true)
    }

    /**
     * Parses a custom configuration server.
     *
     * @param server The server string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return The number of configurations parsed.
     */
    private fun parseCustomConfigServer(server: String?, subid: String, append: Boolean): Int {
        if (server == null) {
            return 0
        }
        if (server.contains("inbounds")
            && server.contains("outbounds")
            && server.contains("routing")
        ) {
            try {
                val serverList: Array<Any> =
                    JsonUtil.fromJson(server, Array<Any>::class.java) ?: arrayOf()

                if (serverList.isNotEmpty()) {
                    val removedSelected = getRemovedSelectedProfile(subid, append)
                    if (!append) {
                        MmkvManager.removeServerViaSubid(subid)
                    }
                    var count = 0
                    val keyToProfile = mutableMapOf<String, ProfileItem>()
                    for (srv in serverList.reversed()) {
                        val config = CustomFmt.parse(JsonUtil.toJson(srv)) ?: continue
                        config.subscriptionId = subid
                        config.description = generateDescription(config)
                        val key = MmkvManager.encodeServerConfig("", config)
                        MmkvManager.encodeServerRaw(key, JsonUtil.toJsonPretty(srv) ?: "")
                        keyToProfile[key] = config
                        count += 1
                    }
                    if (count > 0) {
                        val matchKey = findMatchedProfileKey(keyToProfile, removedSelected)
                        matchKey?.let { MmkvManager.setSelectServer(it) }
                    }
                    return count
                }
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to parse custom config server JSON array", e)
            }

            try {
                // For compatibility
                val config = CustomFmt.parse(server) ?: return 0
                config.subscriptionId = subid
                config.description = generateDescription(config)
                if (!append) {
                    MmkvManager.removeServerViaSubid(subid)
                }
                val key = MmkvManager.encodeServerConfig("", config)
                MmkvManager.encodeServerRaw(key, server)
                return 1
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to parse custom config server as single config", e)
            }
            return 0
        } else if (server.startsWith("[Interface]") && server.contains("[Peer]")) {
            try {
                val config = WireguardFmt.parseWireguardConfFile(server) ?: return R.string.toast_incorrect_protocol
                config.description = generateDescription(config)
                if (!append) {
                    MmkvManager.removeServerViaSubid(subid)
                }
                val key = MmkvManager.encodeServerConfig("", config)
                MmkvManager.encodeServerRaw(key, server)
                return 1
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Failed to parse WireGuard config file", e)
            }
            return 0
        } else {
            return 0
        }
    }

    /**
     * Parses the configuration from a QR code or string.
     * Only parses and returns ProfileItem, does not save.
     *
     * @param str The configuration string.
     * @param subid The subscription ID.
     * @param subItem The subscription item.
     * @return The parsed ProfileItem or null if parsing fails or filtered out.
     */
    private fun parseConfig(
        str: String?,
        subid: String,
        subItem: SubscriptionItem?
    ): ProfileItem? {
        try {
            if (str == null || TextUtils.isEmpty(str)) {
                return null
            }

            val config = configFmtParsers.firstNotNullOfOrNull { (scheme, parser) ->
                if (str.startsWith(scheme)) parser(str) else null
            }

            if (config == null) {
                return null
            }

            // Apply filter
            if (subItem?.filter.isNotNullEmpty() && config.remarks.isNotNullEmpty()) {
                val matched = Regex(pattern = subItem?.filter.orEmpty())
                    .containsMatchIn(input = config.remarks)
                if (!matched) return null
            }

            config.subscriptionId = subid
            config.description = generateDescription(config)

            return config
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to parse config", e)
            return null
        }
    }

    /**
     * Updates the configuration via all subscriptions.
     *
     * @return Detailed result of the subscription update operation.
     */
    fun updateConfigViaSubAll(): SubscriptionUpdateResult {
        return try {
            val subscriptions = MmkvManager.decodeSubscriptions()
            subscriptions.fold(SubscriptionUpdateResult()) { acc, subscription ->
                acc + updateConfigViaSub(subscription)
            }.also { EthaSubscription.mergeDuplicates() }   // after the loop: two copies may now share an address
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to update config via all subscriptions", e)
            SubscriptionUpdateResult()
        }
    }

    /**
     * Updates the configuration via a subscription.
     *
     * @param it The subscription item.
     * @return Subscription update result.
     */
    /** A signed 403 for our link (2.1.2): the subscription ended — the box's own word, which no hop can forge. The account card says
     *  so at once (the expiry set to the past; a renewal's fetch sets it right again), the running engine stops looking for a line that
     *  cannot come back (EthaAuto.onExpired), and the lines stay for the day the link is renewed — the same link. A failure to the caller. */
    /** A signed 403 (3.0.0): the device limit's refusal carries `{"detail":"devices","limit":…,"active":…}` — the phone is over its
     *  subscription's limit; the screen says so (MSG_ETHA_DEVICES) and nothing is marked expired. Any other signed 403: expired, as before. */
    private fun refused(it: SubscriptionCache, body: String?): SubscriptionUpdateResult {
        Exits.devicesRefusal(body)?.let { (limit, active) ->
            LogUtil.w(AppConfig.TAG, "Subscription answered 403 with the box's word: the device limit ($active of $limit)")
            MmkvManager.encodeSettings(AppConfig.PREF_ETHA_DEVICES, "$limit,$active,${System.currentTimeMillis()}")
            MessageUtil.sendMsg2UI(AngApplication.application, AppConfig.MSG_ETHA_DEVICES, "$limit,$active")
            return SubscriptionUpdateResult(failureCount = 1)
        }
        return expired(it)
    }

    private fun expired(it: SubscriptionCache): SubscriptionUpdateResult {
        LogUtil.w(AppConfig.TAG, "Subscription answered 403 with the box's word: expired")
        it.subscription.expire = System.currentTimeMillis() / 1000 - 1    // not lastUpdated: the Home screen refreshes an ended card on every open, so a renewal is seen
        MmkvManager.encodeSubscription(it.guid, it.subscription)
        MessageUtil.sendMsg2Service(AngApplication.application, AppConfig.MSG_ETHA_EXPIRED, it.guid)
        return SubscriptionUpdateResult(failureCount = 1)
    }

    fun updateConfigViaSub(it: SubscriptionCache): SubscriptionUpdateResult {
        try {
            // Check if disabled
            if (!it.subscription.enabled) {
                return SubscriptionUpdateResult(skipCount = 1)
            }

            // Validate subscription info
            if (TextUtils.isEmpty(it.guid)
                || TextUtils.isEmpty(it.subscription.remarks)
                || TextUtils.isEmpty(it.subscription.url)
            ) {
                return SubscriptionUpdateResult(skipCount = 1)
            }

            // A link on an earlier EthaVPN address: fetch, and keep, the current one (the same account).
            EthaSubscription.migratedUrl(it.subscription.url)?.let { next ->
                LogUtil.i(AppConfig.TAG, "Subscription moves to the current link address")
                it.subscription.url = next
                MmkvManager.encodeSubscription(it.guid, it.subscription)
            }
            val url = HttpUtil.toIdnUrl(it.subscription.url)
            if (!Utils.isValidUrl(url)) {
                return SubscriptionUpdateResult(failureCount = 1)
            }
            if (!it.subscription.allowInsecureUrl) {
                if (!Utils.isValidSubUrl(url)) {
                    return SubscriptionUpdateResult(failureCount = 1)
                }
            }
            LogUtil.i(AppConfig.TAG, url)
            val userAgent = it.subscription.userAgent
            val proxyUsername = SettingsManager.getSocksUsername()
            val proxyPassword = SettingsManager.getSocksPassword()

            // Our own link is fetched with Encrypted Client Hello enforced (EthaEchFetch): on the phone's own network
            // and, failing that, through the tunnel. When nobody answered on either way: through the link hop inside
            // Iran (EthaHopFetch — plain, the hop's name is not listed, dialled at its address). Only when nobody
            // answered on any of those does the plain client below fetch it once, the host's name in the clear, as
            // every version before 1.3.6 did — the operator's last resort for a network that blocks ECH itself. An
            // answer of any status is final: no further way after it. Any other provider's link: as upstream fetches it.
            val ours = EthaSubscription.isSubLink(url)
            var answered = false
            // What Auto measured rides on the fetch as X-Etha-Lines (EthaReport); it is cleared once a server answered.
            val report = if (ours) MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_LINE_REPORT).orEmpty() else ""
            val signature = EthaNetwork.signature(AngApplication.application)
            // Beside the report (2.1.2): this phone as a code (X-Etha-Device, EthaDevice) and, on mobile data, the SIM's network
            // (X-Etha-Carrier) — on every way of the fetch, report or not.
            val carried = if (ours) Exits.want() else null   // the pending choice this fetch carries (3.0.0): settled by its answer, confirmed or not
            val extraHeaders: Map<String, String> = if (!ours) emptyMap() else buildMap {
                if (report.isNotEmpty()) put(AppConfig.ETHA_LINES_HEADER, EthaReport.withVpn(report, EthaNetwork.vpnUp(AngApplication.application)))   // 3.0.2: with whether the VPN is on
                EthaDevice.hash(AngApplication.application)?.let { put(AppConfig.ETHA_DEVICE_HEADER, it) }
                EthaNetwork.carrier(signature)?.let { put(AppConfig.ETHA_CARRIER_HEADER, it) }
                carried?.let { put(AppConfig.ETHA_EXIT_SET_HEADER, it) }          // the Servers box (3.0.0): this phone's choice, until a fetch that carried it is answered
                put(AppConfig.ETHA_MODEL_HEADER, EthaDevice.model())              // the operator's device card: the phone's model and OS version
                put(AppConfig.ETHA_OS_HEADER, EthaDevice.os())
            }
            var response = if (ours) {
                val outcome = EthaLinkFetch.fetch(url, it.guid, userAgent, extraHeaders, signature)
                answered = outcome.answered
                if (outcome.answered && outcome.signed) oursAnsweredAt = System.nanoTime()   // the box's own signed word — its lines or its refusal (3.1.0: Auto's search paces its calls by it); a status with no signature (a 404 or 5xx of something on the way) is not that
                if (outcome.answered && outcome.signed && outcome.status == 403) return refused(it, outcome.body)   // the box's own word: the subscription ended, or the device limit (3.0.0)
                // the report is spent only when the box could file it under this phone's network: a fetch that won through the
                // tunnel reaches the box from its own address and is filed as "through the tunnel" (ignored for the ranking) —
                // and only when it is still the same report (Auto may have written a newer one meanwhile)
                if (answered && report.isNotEmpty() && outcome.way != "tunnel" && MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_LINE_REPORT) == report) MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINE_REPORT, "")
                outcome.response ?: UrlContentResponse("")
            } else try {
                val httpPort = SettingsManager.getHttpPort()
                HttpUtil.getUrlContentWithHeaders(
                    UrlContentRequest(
                        url = url,
                        userAgent = userAgent,
                        timeout = 15000,
                        httpPort = httpPort,
                        proxyUsername = proxyUsername,
                        proxyPassword = proxyPassword
                    )
                )
            } catch (e: Exception) {
                LogUtil.e(AppConfig.ANG_PACKAGE, "Update subscription: proxy not ready or other error", e)
                UrlContentResponse("")
            }
            if (response.body.isEmpty() && !answered) {
                response = if (ours) {
                    // The last resort for our link: by name, without ECH — through the core like every other way (2.1), so the
                    // certificate and the box's signature are checked the same; an answer signed before the one held is refused.
                    LogUtil.w(AppConfig.TAG, "ECH and the hop got no answer: fetching the link by name without ECH, the last resort")
                    val r = EthaEchFetch.call(EthaEchFetch.buildPlainRequest(url, userAgent, extraHeaders), "by name without ECH")
                    val held = MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_SIGNED_AT)?.toLongOrNull() ?: 0L
                    val verdict = if (EthaHopFetch.answered(r)) EthaLinkFetch.replayVerdict(r!!.signedAt, held, System.currentTimeMillis() / 1000) else "none"
                    val taken = verdict == "fresh" || verdict == "stale"
                    if (taken && r!!.signedAt > 0) oursAnsweredAt = System.nanoTime()
                    if (taken && r!!.status == 403) return refused(it, r.body)   // the box's own word by the last resort too (2.1.2)
                    if (taken) {
                        if (report.isNotEmpty() && MmkvManager.decodeSettingsString(AppConfig.PREF_ETHA_LINE_REPORT) == report) MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINE_REPORT, "")
                        EthaLinkFetch.rememberSigned(r!!.signedAt)
                        LogUtil.i(AppConfig.TAG, "Subscription answered by name without ECH (the last resort), status ${r.status}")
                        EthaHopFetch.toResponse(r) ?: UrlContentResponse("")
                    } else UrlContentResponse("")
                } else try {
                    HttpUtil.getUrlContentWithHeaders(
                        UrlContentRequest(
                            url = url,
                            userAgent = userAgent
                        )
                    )
                } catch (e: Exception) {
                    LogUtil.e(AppConfig.TAG, "Update subscription: Failed to get URL content with user agent", e)
                    UrlContentResponse("")
                }
            }
            val configText = response.body
            if (configText.isEmpty()) {
                return SubscriptionUpdateResult(failureCount = 1)
            }

            val before = if (ours) EthaSubscription.linesFingerprint(it.guid) else ""
            val count = parseConfigViaSub(configText, it.guid, false)
            if (count > 0) {
                if (ours) {
                    // the running core holds the set it started with: a different set has to reach it (Home, the updater, Auto)
                    val after = EthaSubscription.linesFingerprint(it.guid)
                    MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINES_FP, after)
                    if (before.isNotEmpty() && after != before) {
                        // 4.0.0: other addresses wait for a quiet moment; another user id does not — the box may refuse the old one already
                        // (the flag that says "at once" is written first: see Exits.remember)
                        if (EthaReport.userIds(after) != EthaReport.userIds(before)) MmkvManager.encodeSettings(AppConfig.PREF_ETHA_RESTART_NOW, true)
                        MmkvManager.encodeSettings(AppConfig.PREF_ETHA_LINES_CHANGED, true)
                    }
                }
                it.subscription.lastUpdated = System.currentTimeMillis()
                // The account card: days and data left, a notice, the support link — from the
                // response headers. A header that is missing or broken leaves the profile alone.
                EthaSubscription.applyHeaders(it.subscription, response.headers)
                response.headers[AppConfig.ETHA_AUTO_HEADER]?.let { v -> MmkvManager.encodeSettings(AppConfig.PREF_ETHA_AUTO_POLICY, v.trim()) }   // Auto's policy (AutoPolicy)
                if (ours) EthaHopFetch.remember(response.headers)   // where the link hop inside Iran is now, for the next time nothing else answers
                if (ours) Exits.remember(response.headers, carried)   // the countries on offer, the box's word of this phone's choice, the lowest app version (3.0.0)
                if (ours) MmkvManager.encodeSettings(AppConfig.PREF_ETHA_HINT, response.headers[AppConfig.ETHA_HINT_HEADER]?.trim()?.takeIf { Hint.parse(it) != null }.orEmpty())   // the box's advice for Auto (Hint); none this fetch: none kept
                MmkvManager.encodeSubscription(it.guid, it.subscription)
                LogUtil.i(AppConfig.TAG, "Subscription updated: ${it.subscription.remarks}, $count configs")
                if (ours) MessageUtil.sendMsg2Service(AngApplication.application, AppConfig.MSG_ETHA_FETCHED, it.guid)   // the running engine reads the fresh advice (EthaAuto.onFetched, 2.1.2)
                return SubscriptionUpdateResult(
                    configCount = count,
                    successCount = 1
                )
            } else {
                // Got response but no valid configs parsed
                return SubscriptionUpdateResult(failureCount = 1)
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Failed to update config via subscription", e)
            return SubscriptionUpdateResult(failureCount = 1)
        }
    }

    /**
     * Parses the configuration via a subscription.
     *
     * @param server The server string.
     * @param subid The subscription ID.
     * @param append Whether to append the configurations.
     * @return The number of configurations parsed.
     */
    private fun parseConfigViaSub(server: String?, subid: String, append: Boolean): Int {
        var count = parseBatchConfig(Utils.decode(server), subid, append)
        if (count <= 0) {
            count = parseBatchConfig(server, subid, append)
        }
        if (count <= 0) {
            count = parseCustomConfigServer(server, subid, append)
        }
        return count
    }

    /**
     * Imports a URL as a subscription.
     *
     * @param url The URL.
     * @return The number of subscriptions imported.
     */
    private fun importUrlAsSubscription(given: String): Int {
        val url = EthaSubscription.migratedUrl(given) ?: given   // an earlier EthaVPN address: the current one
        val subscriptions = MmkvManager.decodeSubscriptions()
        subscriptions.forEach {
            if (it.subscription.url == url) {
                return 0
            }
        }
        // The same account already there (another name after '#', or the old address): no second copy.
        if (EthaSubscription.isSubLink(url) && subscriptions.any { EthaSubscription.sameAccount(it.subscription.url, url) }) {
            return 0
        }
        val uri = URI(Utils.fixIllegalUrl(url))
        val subItem = SubscriptionItem()
        subItem.remarks = uri.fragment ?: "import sub"
        subItem.url = url
        if (EthaSubscription.isSubLink(url)) {
            // Our own link: named after the service, refreshed on the API's schedule by itself.
            if (uri.fragment.isNullOrBlank()) subItem.remarks = AppConfig.ETHA_SUB_NAME
            subItem.autoUpdate = true
            subItem.updateInterval = AppConfig.ETHA_SUB_UPDATE_MINUTES
        }
        MmkvManager.encodeSubscription("", subItem)
        return 1
    }

    /** Generates a description for the profile.
     *
     * @param profile The profile item.
     * @return The generated description.
     */
    fun generateDescription(profile: ProfileItem): String {
        // Hide xxx:xxx:***/xxx.xxx.xxx.***
        val server = profile.server
        val port = profile.serverPort
        if (server.isNullOrBlank() && port.isNullOrBlank()) return ""

        val addrPart = server?.let {
            if (it.contains(":"))
                it.split(":").take(2).joinToString(":", postfix = ":***")
            else
                it.split('.').dropLast(1).joinToString(".", postfix = ".***")
        } ?: ""

        return "$addrPart : ${port ?: ""}"
    }
}
