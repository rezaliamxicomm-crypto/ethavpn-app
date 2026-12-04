package com.v2ray.ang


object AppConfig {

    /** The application's package name. */
    const val ANG_PACKAGE = BuildConfig.APPLICATION_ID
    const val TAG = BuildConfig.APPLICATION_ID

    /** Directory names used in the app's file system. */
    const val DIR_ASSETS = "assets"

    const val WEBDAV_BACKUP_DIR = "backups"
    const val WEBDAV_BACKUP_FILE_NAME = "backup_ng.zip"

    /** Legacy configuration keys. */
    const val ANG_CONFIG = "ang_config"

    // Default subscription ID for ungrouped servers
    const val DEFAULT_SUBSCRIPTION_ID = "__default_subscription__"

    /** Preferences mapped to MMKV storage. */
    const val PREF_SNIFFING_ENABLED = "pref_sniffing_enabled"
    const val PREF_ROUTE_ONLY_ENABLED = "pref_route_only_enabled"
    const val PREF_PER_APP_PROXY = "pref_per_app_proxy"
    const val PREF_PER_APP_PROXY_SET = "pref_per_app_proxy_set"
    const val PREF_BYPASS_APPS = "pref_bypass_apps"
    const val PREF_LOCAL_DNS_ENABLED = "pref_local_dns_enabled"
    const val PREF_FAKE_DNS_ENABLED = "pref_fake_dns_enabled"
    const val PREF_APPEND_HTTP_PROXY = "pref_append_http_proxy"
    const val PREF_LOCAL_DNS_PORT = "pref_local_dns_port"
    const val PREF_VPN_DNS = "pref_vpn_dns"
    const val PREF_VPN_BYPASS_LAN = "pref_vpn_bypass_lan"
    const val PREF_VPN_INTERFACE_ADDRESS_CONFIG_INDEX = "pref_vpn_interface_address_config_index"
    const val PREF_VPN_MTU = "pref_vpn_mtu"
    const val PREF_ROUTING_DOMAIN_STRATEGY = "pref_routing_domain_strategy"
    const val PREF_ROUTING_RULESET = "pref_routing_ruleset"
    const val PREF_MUX_ENABLED = "pref_mux_enabled"
    const val PREF_MUX_CONCURRENCY = "pref_mux_concurrency"
    const val PREF_MUX_XUDP_CONCURRENCY = "pref_mux_xudp_concurrency"
    const val PREF_MUX_XUDP_QUIC = "pref_mux_xudp_quic"
    const val PREF_FRAGMENT_ENABLED = "pref_fragment_enabled"
    const val PREF_FRAGMENT_PACKETS = "pref_fragment_packets"
    const val PREF_FRAGMENT_LENGTH = "pref_fragment_length"
    const val PREF_FRAGMENT_INTERVAL = "pref_fragment_interval"
    const val PREF_FRAGMENT_MAXSPLIT = "pref_fragment_maxsplit"
    const val SUBSCRIPTION_UPDATE_TASK_NAME = "subscription_updater"
    const val SUBSCRIPTION_MIN_INTERVAL_MINUTES = 15L
    const val PREF_SPEED_ENABLED = "pref_speed_enabled"
    const val PREF_CONFIRM_REMOVE = "pref_confirm_remove"
    const val PREF_START_SCAN_IMMEDIATE = "pref_start_scan_immediate"
    const val PREF_DOUBLE_COLUMN_DISPLAY = "pref_double_column_display"
    const val PREF_GROUP_ALL_DISPLAY = "pref_group_all_display"
    const val PREF_LANGUAGE = "pref_language"
    const val PREF_UI_MODE_NIGHT = "pref_ui_mode_night"
    const val PREF_IPV6_ENABLED = "pref_ipv6_enabled"
    const val PREF_PREFER_IPV6 = "pref_prefer_ipv6"
    const val PREF_PROXY_SHARING = "pref_proxy_sharing_enabled"
    const val PREF_ENABLE_LOCAL_PROXY = "pref_enable_local_proxy"
    const val PREF_SOCKS_PORT = "pref_socks_port"
    const val PREF_DYNAMIC_SOCKS_PORT = "pref_dynamic_socks_port"
    const val PREF_SOCKS_USERNAME = "pref_socks_username"
    const val PREF_SOCKS_PASSWORD = "pref_socks_password"
    const val PREF_SOCKS_ENABLE_UDP = "pref_socks_enable_udp"
    const val PREF_REMOTE_DNS = "pref_remote_dns"
    const val PREF_DOMESTIC_DNS = "pref_domestic_dns"
    const val PREF_DNS_HOSTS = "pref_dns_hosts"
    const val PREF_DELAY_TEST_URL = "pref_delay_test_url"
    const val PREF_IP_API_URL = "pref_ip_api_url"
    const val PREF_LOGLEVEL = "pref_core_loglevel"
    const val PREF_OUTBOUND_DOMAIN_RESOLVE_METHOD = "pref_outbound_domain_resolve_method"
    const val PREF_MODE = "pref_mode"
    const val PREF_ROOT_MODE_ENABLE = "pref_root_mode_enabled"
    const val PREF_ROOT_LAN_SHARING = "pref_root_lan_sharing"
    const val PREF_IS_BOOTED = "pref_is_booted"
    const val PREF_CHECK_UPDATE_PRE_RELEASE = "pref_check_update_pre_release"
    const val PREF_GEO_FILES_SOURCES = "pref_geo_files_sources"
    const val PREF_USE_HEV_TUNNEL = "pref_use_hev_tunnel_v2"
    const val PREF_HEV_TUNNEL_LOGLEVEL = "pref_hev_tunnel_loglevel"
    const val PREF_HEV_TUNNEL_RW_TIMEOUT = "pref_hev_tunnel_rw_timeout_v2"
    const val PREF_AUTO_REMOVE_INVALID_AFTER_TEST = "pref_auto_remove_invalid_after_test"
    const val PREF_AUTO_SORT_AFTER_TEST = "pref_auto_sort_after_test"
    const val PREF_REAL_PING_CONCURRENCY = "pref_real_ping_concurrency"

    /** Cache keys. */
    const val CACHE_SUBSCRIPTION_ID = "cache_subscription_id"

    /** Protocol identifiers. */
    const val PROTOCOL_FREEDOM = "freedom"

    /** Broadcast actions. */
    const val BROADCAST_ACTION_SERVICE = "$ANG_PACKAGE.action.service"
    const val BROADCAST_ACTION_ACTIVITY = "$ANG_PACKAGE.action.activity"
    const val BROADCAST_ACTION_WIDGET_CLICK = "$ANG_PACKAGE.action.widget.click"

    /** Tasker extras. */
    const val TASKER_EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"
    const val TASKER_EXTRA_STRING_BLURB = "com.twofortyfouram.locale.intent.extra.BLURB"
    const val TASKER_EXTRA_BUNDLE_SWITCH = "tasker_extra_bundle_switch"
    const val TASKER_EXTRA_BUNDLE_GUID = "tasker_extra_bundle_guid"
    const val TASKER_DEFAULT_GUID = "Default"

    /** Tags for different proxy modes. */
    const val TAG_PROXY = "proxy"
    const val TAG_DIRECT = "direct"
    const val TAG_BLOCKED = "block"
    const val TAG_FRAGMENT = "fragment"
    const val TAG_DNS = "dns-module"
    const val TAG_DOMESTIC_DNS = "domestic-dns"
    const val TAG_BALANCER = "balancer-main"
    const val TAG_BALANCER_PRE = "balancer"

    /** Network-related constants. */
    const val UPLINK = "uplink"
    const val DOWNLINK = "downlink"

    /** URLs for various resources. */
    const val GITHUB_URL = "https://github.com"
    const val GITHUB_RAW_URL = "https://raw.githubusercontent.com"
    const val GITHUB_DOWNLOAD_URL = "$GITHUB_URL/%s/releases/latest/download"
    const val ANDROID_PACKAGE_NAME_LIST_URL = "$GITHUB_RAW_URL/2dust/androidpackagenamelist/master/proxy.txt"
    const val APP_URL = "$GITHUB_URL/rezaliamxicomm-crypto/ethavpn-app"
    const val APP_API_URL = "https://api.github.com/repos/rezaliamxicomm-crypto/ethavpn-app/releases"
    const val APP_ISSUES_URL = "$APP_URL/issues"
    const val APP_WIKI_MODE = "$GITHUB_URL/2dust/v2rayNG/wiki/Mode"
    const val APP_PRIVACY_POLICY = "$GITHUB_RAW_URL/rezaliamxicomm-crypto/ethavpn-app/main/PRIVACY.md"
    const val UPSTREAM_URL = "$GITHUB_URL/2dust/v2rayNG"
    const val TG_CHANNEL_URL = "https://t.me/vpnandfree"

    /**
     * EthaVPN: the service this build (the SkyRay app) is made for. Its links come from one address only,
     * fra.skyrayconfig.org (a link-only domain, since 2026-09-29). A link on an earlier address
     * (ETHA_OLD_SUB_HOSTS) is never used as is: it becomes https://fra.skyrayconfig.org/sub/<the same token>
     * (EthaSubscription.migratedUrl) — the phone's stored link on first open or its next refresh, and a
     * pasted, scanned or tapped one before it is saved. The tunnels' address comes from the subscription.
     */
    const val ETHA_SUB_HOST = "fra.skyrayconfig.org"
    val ETHA_SUB_HOSTS = listOf(ETHA_SUB_HOST)
    val ETHA_OLD_SUB_HOSTS = listOf("fra.mobileiphonez.org", "fra.mobileiphone.org")
    const val ETHA_SUB_PATH = "/sub/"
    const val ETHA_SUB_NAME = "EthaVPN"
    const val ETHA_USER_AGENT = "SkyRay/${BuildConfig.VERSION_NAME} (android)"   // how the server knows this app fetched
    const val ETHA_SUB_UPDATE_MINUTES = 180L                 // = the API's Profile-Update-Interval: 3 h (the header wins after the first fetch)
    const val ETHA_SUB_STALE_MS = 3_600_000L                 // on open: refresh the subscription quietly when its last fetch is older than this
    // Auto measures every line with two HEAD requests to the box's own probe target (a TEST-NET address Xray on the box
    // sends to a 204 on loopback: no third party, no TLS, ~0.3 KB a probe); the fallback is tried once when no line
    // answers the target, for a box that does not have it yet.
    const val ETHA_PROBE_URL = "http://203.0.113.1/"
    const val ETHA_PROBE_FALLBACK_URL = "https://www.gstatic.com/generate_204"
    const val ETHA_LINES_HEADER = "X-Etha-Lines"              // what Auto measured, on the next fetch (EthaReport); the box stores it
    const val ETHA_DEVICE_HEADER = "X-Etha-Device"            // this phone as a code on every fetch of our link (EthaDevice: a hash, never the id); the box counts the phones a link is on (2.1.2)
    const val ETHA_CARRIER_HEADER = "X-Etha-Carrier"          // the SIM's MCC-MNC on mobile data (EthaNetwork.carrier): the phone's network when its fetch's address says nothing (2.1.2)
    // The Servers box (3.0.0, handler/Exits): the countries the box offers and where this phone leaves; the box's probe for the sheet
    const val ETHA_EXITS_HEADER = "x-etha-exits"            // code|name|country|state|rtt|probe;… (signed like every x-etha-* header)
    const val ETHA_EXIT_HEADER = "x-etha-exit"              // the box's word of this phone's choice ("" = Auto)
    const val ETHA_EXIT_SET_HEADER = "X-Etha-Exit-Set"      // this phone's choice, on the next fetch (a code, or "auto"); the box renames the phone's user
    const val ETHA_APP_MIN_HEADER = "x-etha-app-min"        // android=3.0.0;ios=3.0.0: below it the update screen
    const val ETHA_APP_LATEST_HEADER = "x-etha-app-latest"  // android=3.1.0;ios=3.1.0;play=3.1.0 (3.1.0): above this build → the Update button
    const val ETHA_MODEL_HEADER = "X-Etha-Model"            // the phone's model and OS version, for the operator's device card (never an id)
    const val ETHA_OS_HEADER = "X-Etha-OS"
    const val ETHA_PROBE_BOX_IP = "203.0.113.3"              // the box itself in the sheet's probes (an exit's is its own address, routed to its card)
    const val ETHA_EXIT_PROBE_PATH = "/exit"                 // a country's probe: HEAD http://<probe>/exit through the line in use — no fallback, a dead card fails
    const val ETHA_PULL_URL = "http://203.0.113.1/blob/256k"  // the pull (2.1.2): a Range of the box's blob through one line, the bytes counted — the second opinion a HEAD cannot give
    // Our own link is fetched with Encrypted Client Hello enforced (EthaEchFetch → the core's FetchSubscriptionEch,
    // echfetch/ in this repo), on the phone's own network and then through the tunnel; only when nobody answered on
    // either way is it fetched once more without ECH, the last resort (AngConfigManager.updateConfigViaSub). The ECH key (Cloudflare's configuration, one for every zone) is asked over plain
    // UDP DNS of these resolvers, all at once, as the HTTPS record of the ECH public name — what the lines' own ECH
    // lookups ask; when none answers, the pinned key is offered and the server's retry key replaces it. The connection
    // goes to a Cloudflare address the app already knows — the stored lines' addresses, then these pinned ones — never
    // to the host's A record. The pinned addresses and key are what DNS said on 2026-10-04; stale is fine. Last in the
    // list a name, not an address: the ECH public name, resolved by the phone's own resolver — on a network without
    // IPv4 (IPv6 only, NAT64) no IPv4 address can be dialled, only a name; any Cloudflare address serves the link host.
    val ETHA_ECH_RESOLVERS = listOf("8.8.8.8", "1.1.1.1", "9.9.9.9")
    const val ETHA_ECH_LOOKUP_NAME = "cloudflare-ech.com"
    val ETHA_ECH_ADDRESSES = listOf("104.21.67.176", "172.67.179.3", ETHA_ECH_LOOKUP_NAME)
    const val ETHA_ECH_PINNED_KEY = "AEX+DQBB+AAgACD1pZvdD5sHHANMZyCYm0HK9WMgj+BzRP7oSbbFgbGsNQAEAAEAAQASY2xvdWRmbGFyZS1lY2guY29tAAA="
    // The link hop inside Iran: the service's second address for the link, for networks that filter the link host's
    // name. The fetch takes it after the two ECH ways gave nothing and before the last resort (EthaHopFetch): plain,
    // by the core ("plain": true) — the hop's name is not listed and its certificate is public — dialled at the address
    // given, so no DNS is asked and none can be poisoned; the name serves the certificate check alone. The service
    // names the current hops in the header X-Etha-Link-Hops ("host=ip,host=ip"): the app keeps the last value it saw
    // (PREF_ETHA_LINK_HOPS) and falls back to this list, so the spare name can take over without a release. A link on
    // one of ETHA_HOP_SUB_HOSTS is ours too: moved to ETHA_SUB_HOST like a link on an old address.
    val ETHA_LINK_HOPS = listOf("www.harlow-systems.org" to "185.83.210.148")
    val ETHA_HOP_SUB_HOSTS = listOf("www.harlow-systems.org", "harlow-systems.org", "www.selvanemetricsz.com", "selvanemetricsz.com")
    const val ETHA_LINK_HOPS_HEADER = "x-etha-link-hops"
    // The signed answer (2.1): the box signs every subscription answer with an Ed25519 key only it holds; the core
    // (echfetch/signature.go) checks it against these public keys — A in use, B the spare the operator holds. An answer
    // whose signature is missing, forged or made with a key not here counts as no answer (EthaEchFetch.trusted).
    // Generated 2026-10-30 (/opt/staging/auto-2.1, keygen).
    val ETHA_SIGN_KEYS = listOf("x1P7PGU48fnmDii+oUqRq2BNEc/JKhldw2oDKIYC9RY=", "nEb0S15kOFA081vRo8SwKijoFZopS5Ot4zrHRoxqT6I=")
    const val ETHA_SIG_AT_HEADER = "x-etha-sig-at"
    const val ETHA_SIGNED_STALE_SEC = 3600L                  // an answer signed longer ago is taken only when nothing fresher comes (a hop replaying an old one)
    const val ETHA_SIGNED_MAX_AGE_SEC = 172_800L             // an answer signed longer ago is refused outright (a hop freezing a phone on a captured answer)
    const val ETHA_SIGNED_HELD_AHEAD_SEC = 86_400L           // the held signed time never runs further ahead of the phone's clock than this (a box clock ahead must not strand the phone)
    const val ETHA_HINT_HEADER = "x-etha-hint"               // the box's ranking of the lines on this network (Hint): advice for Auto
    const val PREF_ETHA_HINT = "pref_etha_hint"              // the last hint, kept for the next Connect
    const val PREF_ETHA_SIGNED_AT = "pref_etha_signed_at"    // the signed time of the last answer taken: an older one is never taken again
    const val PREF_ETHA_LINE_HEALTH = "pref_etha_line_health:"   // + a network signature: what Auto knows of each line there (LineHealth)
    // The app's own updates (/dl/ on the service), not the link: this one address only (operator's rule) —
    // no fallback host, no GitHub. latest.json and the APK both come from here, and the APK must match the
    // sha256 latest.json names. (1.2.2 fell back to fra.mobileiphone.org, 1.1.5 and older read only that;
    // the server keeps serving /dl/ there for them.)
    const val ETHA_DL_HOST = "fra.mobileiphonez.org"
    const val ETHA_DOWNLOAD_BASE = "https://$ETHA_DL_HOST/dl/"
    const val ETHA_BOT_URL = "https://t.me/Ethaconfigbot"
    const val ETHA_RENEW_URL = "$ETHA_BOT_URL?start=app_renew"
    const val ETHA_SUPPORT_URL = "$ETHA_BOT_URL?start=app_support"
    // "Share this app" (Settings): the two stores and the bot, the bot link with its own registry code
    const val ETHA_SHARE_URL = "$ETHA_BOT_URL?start=app_share"
    // "Open Telegram" in the add-your-link box (Paste found no link): the bot answers with the customer's link message
    const val ETHA_LINK_URL = "$ETHA_BOT_URL?start=app_link"
    const val ETHA_PLAY_URL = "https://play.google.com/store/apps/details?id=com.allion.skyray"
    const val ETHA_APPSTORE_URL = "https://apps.apple.com/app/id6809038308"
    const val ETHA_PRIVACY_URL = "https://allionapp.com/skyray-privacy"   // the store listing's privacy policy
    const val ETHA_DELAY_FRESH_MS = 600_000L                 // measured delays younger than this choose the line Connect starts on
    // SkyRay's Auto (core/EthaAuto, handler/AutoPolicy): the running core holds every line of the subscription behind
    // one balancer, the service measures the lines through it and holds the balancer to the best, so a change of line
    // moves new connections only. The policy's numbers default in AutoPolicy; the service's header X-Etha-Auto
    // replaces them on the next fetch (its last value kept here), so they change without a release.
    const val ETHA_AUTO_HEADER = "x-etha-auto"
    const val PREF_ETHA_AUTO_POLICY = "pref_etha_auto_policy"
    const val ETHA_UPDATE_CHECK_MS = 86_400_000L             // ask /dl/latest.json at most once a day
    const val PREF_ETHA_PINNED = "pref_etha_pinned"          // a line chosen by hand: no auto-select, no auto-switch
    const val PREF_ETHA_EXPERT = "pref_etha_expert"          // seven taps on the version: the v2rayNG UI appears in Settings
    const val PREF_ETHA_LAST_TEST = "pref_etha_last_test"
    const val PREF_ETHA_LAST_UPDATE_CHECK = "pref_etha_last_update_check"
    const val PREF_ETHA_DELETED_LINK = "pref_etha_deleted_link"   // "Delete account" removed it: never imported from the clipboard by itself again
    const val PREF_ETHA_LINK_HOPS = "pref_etha_link_hops"       // the service's last X-Etha-Link-Hops: where the link hop inside Iran is
    const val PREF_ETHA_LINE_REPORT = "pref_etha_line_report"   // Auto's latest report (EthaReport), sent on the next fetch and cleared
    const val PREF_ETHA_TUNNEL_BEAT = "pref_etha_tunnel_beat"   // 4.0.2: the awake clock's reading (ms) when the tunnel's engine last ticked, "" once it stopped — the report's `on` (EthaReport.tunnelUp)
    const val PREF_ETHA_FETCH_WAY = "pref_etha_fetch_way:"      // + a network signature: which fetch way answered there last (EthaLinkFetch)
    const val PREF_ETHA_LINES_FP = "pref_etha_lines_fp"         // the fingerprint of the line set the last fetch stored (EthaReport.fingerprint)
    const val PREF_ETHA_LINES_CHANGED = "pref_etha_lines_changed"   // true after a fetch changed the line set or the phone's country (3.0.1): the running core must be restarted
    const val PREF_ETHA_RESTART_NOW = "pref_etha_restart_now"       // 4.0.0, beside it: the change is another country or another account — at once; without it other lines wait for a quiet moment (AutoCalm)
    const val PREF_ETHA_EXITS = "pref_etha_exits"               // the last X-Etha-Exits (Exits)
    const val PREF_ETHA_EXIT = "pref_etha_exit"                 // the box's word of this phone's choice
    const val PREF_ETHA_EXIT_WANT = "pref_etha_exit_want"       // a choice the box has not confirmed yet ("auto" for none)
    const val PREF_ETHA_EXIT_MS = "pref_etha_exit_ms"           // code=ms,… the countries' last measured latencies (greyed before connecting)
    const val PREF_ETHA_APP_MIN = "pref_etha_app_min"           // the last X-Etha-App-Min
    const val PREF_ETHA_APP_LATEST = "pref_etha_app_latest"     // the last X-Etha-App-Latest (3.1.0): the newest version each store carries
    const val PREF_ETHA_SEARCH_RESTART = "pref_etha_search_restart"   // "<wall ms>|label,…" left by a searching engine (3.1.0): the engine that starts on other lines measures the new ones first
    const val PREF_ETHA_DIRECT_LATEST = "pref_etha_direct_latest"     // the newest version the direct build's own daily check found (3.1.0): the Update button survives a new Home
    const val PREF_ETHA_DEVICES = "pref_etha_devices"           // the last device-limit refusal: limit,active,when
    // The rating ask (handler/RatePrompt): the phone's, not the account's — "Delete account" leaves them
    const val PREF_ETHA_RATE_CONNECTS = "pref_etha_rate_connects"            // connections that worked, made by hand
    const val PREF_ETHA_RATE_FIRST_AT = "pref_etha_rate_first_at"            // when the first of them was
    const val PREF_ETHA_RATE_ASKS = "pref_etha_rate_asks"                    // how many times the app has asked
    const val PREF_ETHA_RATE_LAST_ASK_AT = "pref_etha_rate_last_ask_at"
    const val PREF_ETHA_RATE_LAST_ASK_CONNECTS = "pref_etha_rate_last_ask_connects"
    const val PREF_ETHA_RATE_DONE = "pref_etha_rate_done"                    // the customer went to the store to rate: never asked again
    const val DELAY_TEST_URL = "https://www.gstatic.com/generate_204"
    const val DELAY_TEST_URL2 = "https://www.google.com/generate_204"

    //    const val IP_API_URL = "https://speed.cloudflare.com/meta"
    const val IP_API_URL = "https://api.ip.sb/geoip"

    /** DNS server addresses. */
    const val DNS_PROXY = "1.1.1.1"
    const val DNS_DIRECT = "178.22.122.100"                  // Shecan: reachable inside Iran, resolves the direct-routed .ir traffic
    const val DNS_VPN = "1.1.1.1"
    const val GEOSITE_PRIVATE = "geosite:private"
    const val GEOSITE_CN = "geosite:cn"
    const val GEOIP_PRIVATE = "geoip:private"
    const val GEOIP_CN = "geoip:cn"

    /** Geo data file names. */
    const val GEOSITE_DAT = "geosite.dat"
    const val GEOIP_DAT = "geoip.dat"
    const val GEOIP_ONLY_CN_PRIVATE_DAT = "geoip-only-cn-private.dat"
    const val GEOIP_ONLY_CN_PRIVATE_URL = "$GITHUB_RAW_URL/Loyalsoldier/geoip/release/$GEOIP_ONLY_CN_PRIVATE_DAT"

    /** Ports and addresses for various services. */
    const val PORT_LOCAL_DNS = "10853"
    const val PORT_SOCKS = "10808"
    const val WIREGUARD_LOCAL_ADDRESS_V4 = "172.16.0.2/32"
    const val WIREGUARD_LOCAL_ADDRESS_V6 = "2606:4700:110:8f81:d551:a0:532e:a2b3/128"
    const val WIREGUARD_LOCAL_MTU = "1420"
    const val LOOPBACK = "127.0.0.1"

    /** Message constants for communication. */
    const val MSG_REGISTER_CLIENT = 1
    const val MSG_STATE_RUNNING = 11
    const val MSG_STATE_NOT_RUNNING = 12
    const val MSG_UNREGISTER_CLIENT = 2
    const val MSG_STATE_START = 3
    const val MSG_STATE_START_SUCCESS = 31
    const val MSG_STATE_START_FAILURE = 32
    const val MSG_STATE_STOP = 4
    const val MSG_STATE_STOP_SUCCESS = 41
    const val MSG_STATE_RESTART = 5
    const val MSG_MEASURE_DELAY = 6
    const val MSG_MEASURE_DELAY_SUCCESS = 61
    const val MSG_MEASURE_CONFIG_START = 7
    const val MSG_MEASURE_CONFIG_CANCEL = 71
    const val MSG_MEASURE_CONFIG_SUCCESS = 72
    const val MSG_MEASURE_CONFIG_NOTIFY = 73
    const val MSG_MEASURE_CONFIG_FINISH = 74
    const val MSG_ETHA_PING_ALL = 82        // UI → service: measure every line now and decide (Ping all, Auto chosen again)
    const val MSG_ETHA_SWITCHED = 83        // service → UI: new connections take this line (content: its guid)
    const val MSG_ETHA_ROUND_DONE = 84      // service → UI: the round the customer asked for ended ("switched" | "kept" | "none")
    const val MSG_ETHA_LATENCY = 85         // service → UI: the line in use was measured (content: ms, -1 failed)
    const val MSG_ETHA_STATE = 86           // service → UI: "searching" (no line answers; Auto keeps trying), "outage" (the same, and the box says the network blocks every line) or "ok"
    const val MSG_ETHA_WATCH = 87           // UI → service: the Home screen is showing the chip; the line in use is kept fresh for it (every 10 s while shown)
    const val MSG_ETHA_FETCHED = 88         // app → service: our link answered (content: the subscription's guid); the engine reads the fresh advice (2.1.2)
    const val MSG_ETHA_MEASURE_EXITS = 90   // UI → service: measure these countries through the line in use (content: "code=probe,…"; Exits, 3.0.0)
    const val MSG_ETHA_EXITS_MEASURED = 91  // service → UI: "code=ms,…" (-1 failed)
    const val MSG_ETHA_DEVICES = 93         // fetch → UI: the box refused the link for the device limit (content: "limit,active")
    const val MSG_ETHA_LINES_PENDING = 94   // app → service (4.0.0): a fetch brought other lines; the engine takes them at a quiet moment (EthaAuto.onLinesPending)
    const val MSG_ETHA_LINES_NOW = 95       // app → service (4.0.0): the customer's own fetch brought nothing new: lines that wait from an earlier fetch are taken now (EthaAuto.onLinesNow)
    const val MSG_ETHA_EXPIRED = 89         // app → service: the box said the subscription ended, a signed 403 (content: its guid); the engine stops looking (2.1.2)

    /** Notification channel IDs and names. */
    const val RAY_NG_CHANNEL_ID = "RAY_NG_M_CH_ID"
    const val RAY_NG_CHANNEL_NAME = "SkyRay Background Service"

    /** Protocols Scheme **/
    const val VMESS = "vmess://"
    const val CUSTOM = ""
    const val SHADOWSOCKS = "ss://"
    const val SOCKS = "socks://"
    const val SOCKS4 = "socks4://"
    const val SOCKS5 = "socks5://"
    const val HTTP = "http://"
    const val VLESS = "vless://"
    const val TROJAN = "trojan://"
    const val WIREGUARD = "wireguard://"
    const val TUIC = "tuic://"
    const val HYSTERIA = "hysteria://"
    const val HYSTERIA2 = "hysteria2://"
    const val HY2 = "hy2://"

    /** Give a good name to this, IDK*/
    const val VPN = "VPN"
    const val VPN_MTU = 1500

    /** Root (system-wide) mode runtime constants. */
    const val ROOT_RUNTIME_DIR = "root"
    const val ROOT_IPTABLES_CHAIN = "V2RAY_NG"
    const val ROOT_FWMARK = 255            // defensive RETURN tag; hev's only upstream socket is loopback (already bypassed)
    const val ROOT_MARK_ROUTE = 1          // packets we want pushed into the tun device
    const val ROOT_ROUTE_TABLE = 2024
    const val ROOT_RULE_PRIORITY = 1000
    const val ROOT_TUN_NAME = "v2raytun0"
    const val ROOT_TUN_ADDR_V4 = "198.18.0.1/15"
    const val ROOT_TUN_ADDR_V6 = "fdfe:dcba:9876::1/64"

    // hev-socks5-tunnel run as a standalone root binary (reuses the same project already
    // bundled for the VPN hev path; distinct filename from the JNI lib to avoid collision).
    const val ROOT_TUN2SOCKS_BIN = "libhevsockstun.so"
    const val ROOT_FWD_CHAIN = "V2RAY_NG_FWD"   // FORWARD chain for LAN/tethering sharing
    const val ROOT_DNS_CHAIN = "V2RAY_NG_DNS"   // nat chain for tethered-client DNS DNAT
    const val ROOT_V6_CHAIN = "V2RAY_NG6"       // ip6tables filter/OUTPUT chain: blackhole native IPv6 when it isn't tunneled
    const val ROOT_V6_FWD_CHAIN = "V2RAY_NG6_FWD" // ip6tables FORWARD chain: route or reject tethered clients' native IPv6
    const val ROOT_V6_PRE_CHAIN = "V2RAY_NG6_PRE" // ip6tables mangle/PREROUTING chain: mark forwarded clients' IPv6 into the tun
    const val ROOT_LAN_DNS = "1.1.1.1"          // fallback resolver for tethered clients when no plain-IPv4 DNS is configured
    const val ROOT_OOM_SCORE = "-1000"          // oom_score_adj that makes the LMK never kill us

    /** hev-sock5-tunnel read-write-timeout value */
    const val HEVTUN_RW_TIMEOUT = "300,60"

    // Google API rule constants
    const val GOOGLEAPIS_CN_DOMAIN = "domain:googleapis.cn"
    const val GOOGLEAPIS_COM_DOMAIN = "googleapis.com"

    // Android Private DNS constants
    const val DNS_ALIDNS_DOMAIN = "dns.alidns.com"
    const val DNS_CISCO_SSE_DOMAIN = "dns.sse.cisco.com"
    const val DNS_CISCO_UMBRELLA_DOMAIN = "dns.umbrella.com"
    const val DNS_CLOUDFLARE_ONE_DOMAIN = "one.one.one.one"
    const val DNS_CLOUDFLARE_ONEDOT_DNS_DOMAIN = "1dot1dot1dot1.cloudflare-dns.com"
    const val DNS_CLOUDFLARE_DNS_COM_DOMAIN = "dns.cloudflare.com"
    const val DNS_CLOUDFLARE_DNS_DOMAIN = "cloudflare-dns.com"
    const val DNS_CLOUDFLARE_WARP_DOMAIN = "engage.cloudflareclient.com"
    const val DNS_DNSPOD_DOH_DOMAIN = "doh.pub"
    const val DNS_DNSPOD_DOT_DOMAIN = "dot.pub"
    const val DNS_GOOGLE_DOMAIN = "dns.google"
    const val DNS_QUAD9_DOMAIN = "dns.quad9.net"
    const val DNS_SB_DOMAIN = "dns.sb"
    const val DNS_YANDEX_DOMAIN = "common.dot.dns.yandex.net"

    const val DEFAULT_PORT = 443
    const val DEFAULT_SECURITY = "auto"
    const val DEFAULT_LEVEL = 8
    const val DEFAULT_NETWORK = "tcp"
    const val TLS = "tls"
    const val REALITY = "reality"
    const val HEADER_TYPE_HTTP = "http"

    const val UNIDENTIFIED_PACKAGE = "__unknown_app__"

    val DNS_ALIDNS_ADDRESSES = arrayListOf("223.5.5.5", "223.6.6.6", "2400:3200::1", "2400:3200:baba::1")
    val DNS_CISCO_SSE_ADDRESSES = arrayListOf("208.67.220.220", "208.67.222.222", "2620:119:35::35", "2620:119:53::53")
    val DNS_CISCO_UMBRELLA_ADDRESSES = arrayListOf("208.67.220.220", "208.67.222.222", "2620:119:35::35", "2620:119:53::53")
    val DNS_CLOUDFLARE_ONE_ADDRESSES = arrayListOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")
    val DNS_CLOUDFLARE_ONEDOT_DNS_ADDRESSES = arrayListOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")
    val DNS_CLOUDFLARE_DNS_COM_ADDRESSES = arrayListOf("162.159.61.8", "172.64.41.8", "2a06:98c1:52::8", "2803:f800:53::8")
    val DNS_CLOUDFLARE_DNS_ADDRESSES = arrayListOf("104.16.248.249", "104.16.249.249", "2606:4700::6810:f8f9", "2606:4700::6810:f9f9")
    val DNS_CLOUDFLARE_WARP_ADDRESSES = arrayListOf("162.159.192.1", "2606:4700:d0::a29f:c001")
    val DNS_DNSPOD_DOH_ADDRESSES = arrayListOf("1.12.12.12", "120.53.53.53")
    val DNS_DNSPOD_DOT_ADDRESSES = arrayListOf("1.12.12.12", "120.53.53.53")
    val DNS_GOOGLE_ADDRESSES = arrayListOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844")
    val DNS_QUAD9_ADDRESSES = arrayListOf("9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9")
    val DNS_SB_ADDRESSES = arrayListOf("45.11.45.11", "185.222.222.222", "2a09::", "2a11::")
    val DNS_YANDEX_ADDRESSES = arrayListOf("77.88.8.8", "77.88.8.1", "2a02:6b8::feed:0ff", "2a02:6b8:0:1::feed:0ff")

    //minimum list https://serverfault.com/a/304791
    val ROUTED_IP_LIST = arrayListOf(
        "0.0.0.0/5",
        "8.0.0.0/7",
        "11.0.0.0/8",
        "12.0.0.0/6",
        "16.0.0.0/4",
        "32.0.0.0/3",
        "64.0.0.0/2",
        "128.0.0.0/3",
        "160.0.0.0/5",
        "168.0.0.0/6",
        "172.0.0.0/12",
        "172.32.0.0/11",
        "172.64.0.0/10",
        "172.128.0.0/9",
        "173.0.0.0/8",
        "174.0.0.0/7",
        "176.0.0.0/4",
        "192.0.0.0/9",
        "192.128.0.0/11",
        "192.160.0.0/13",
        "192.169.0.0/16",
        "192.170.0.0/15",
        "192.172.0.0/14",
        "192.176.0.0/12",
        "192.192.0.0/10",
        "193.0.0.0/8",
        "194.0.0.0/7",
        "196.0.0.0/6",
        "200.0.0.0/5",
        "208.0.0.0/4",
        "240.0.0.0/4"
    )

    val PRIVATE_IP_LIST = arrayListOf(
        "0.0.0.0/8",
        "10.0.0.0/8",
        "127.0.0.0/8",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "169.254.0.0/16",
        "224.0.0.0/4"
    )

    val GEO_FILES_SOURCES = arrayListOf(
        "Loyalsoldier/v2ray-rules-dat",
        "runetfreedom/russia-v2ray-rules-dat",
        "Chocolate4U/Iran-v2ray-rules"
    )

    val BUILTIN_OUTBOUND_TAGS = setOf(
        TAG_PROXY,
        TAG_DIRECT,
        TAG_BLOCKED,
    )
}
