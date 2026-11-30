package com.v2ray.ang.handler

import com.v2ray.ang.dto.V2rayConfig

/**
 * The core's inbound counters for the engine where there is no hev tunnel to ask (3.1.1). With the hev tunnel — the default —
 * Auto reads the phone's traffic from the tunnel's own payload counters (TProxyService.payload) and the core's config is left
 * as it was. In the other modes the engine's idle and warm clocks and the rate it reports read the inbound's counters through
 * the core (CoreController.inboundTraffic). Xray keeps counters only when its config has a `stats` object, and counts an
 * inbound's bytes only with the policy's statsInboundUplink / statsInboundDownlink; the app's config builder takes `stats` and
 * `policy` out whenever the speed display is off (the default), and the lines' config put back only the two policy flags. So
 * from 1.3.8 to 3.1.0 the engine read "0,0" on every phone without the speed display: no clock ran, the steady trickle only
 * with Home on screen, and no report carried a rate (0 of 5,392 Android reports in five days, 2026-11-30).
 *
 * No stall is read from these counters, with or without them: they are no word of a line (AutoPolicy.stalled says why).
 * Pure; covered by a JVM unit test.
 */
object EngineCounters {
    /** Puts the `stats` object and the two inbound counters' flags into a config that is to run the engine. */
    fun ensure(config: V2rayConfig) {
        if (config.stats == null) config.stats = emptyMap<String, Any>()
        val policy = config.policy ?: V2rayConfig.PolicyBean(levels = emptyMap())
        val system = (policy.system as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value }?.toMutableMap() ?: mutableMapOf()
        system["statsInboundUplink"] = true
        system["statsInboundDownlink"] = true
        policy.system = system
        config.policy = policy
    }
}
