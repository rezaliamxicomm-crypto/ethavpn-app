package com.v2ray.ang.handler

import com.v2ray.ang.dto.V2rayConfig

/**
 * The byte counters the engine reads (3.1.1). Auto's stall alarm ("bytes out and none back"), its "warm" clock, the idle
 * gate and the rate it reports all read the inbound's counters through the core (CoreController.inboundTraffic). Xray keeps
 * counters only when its config has a `stats` object, and counts an inbound's bytes only with the policy's
 * statsInboundUplink / statsInboundDownlink. The app's config builder takes `stats` and `policy` out whenever the speed
 * display is off (the default) — and the lines' config put back only the two policy flags. So from 1.3.8 to 3.1.0 the
 * engine read "0,0" on every phone without the speed display: the stall alarm never fired, the steady trickle ran only
 * with Home on screen, and no report carried a rate (0 of 5,392 Android reports in five days, 2026-11-30; a line that died
 * under a customer in another app was found when the screen came on again).
 *
 * The lines' config always carries both, whatever the speed display. Pure; covered by a JVM unit test.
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
