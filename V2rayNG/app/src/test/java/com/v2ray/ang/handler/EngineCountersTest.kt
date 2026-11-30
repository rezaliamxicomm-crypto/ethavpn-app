package com.v2ray.ang.handler

import com.google.gson.Gson
import com.v2ray.ang.dto.V2rayConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineCountersTest {
    private fun config(json: String): V2rayConfig = Gson().fromJson(json, V2rayConfig::class.java)
    private val base = """{"log":{"loglevel":"warning"},"inbounds":[],"outbounds":[],"routing":{"domainStrategy":"AsIs","rules":[]}"""

    @Test
    fun aConfigWithTheSpeedDisplayOffGetsItsCountersBack() {
        // what buildUnifiedConfig leaves when the speed display is off: no stats, no policy
        val c = config("$base}")
        EngineCounters.ensure(c)
        assertNotNull(c.stats)
        val system = c.policy!!.system as Map<*, *>
        assertEquals(true, system["statsInboundUplink"]); assertEquals(true, system["statsInboundDownlink"])
        val json = Gson().toJson(c)
        assertTrue(json, json.contains("\"stats\":{}"))
        assertTrue(json, json.contains("\"statsInboundUplink\":true") && json.contains("\"statsInboundDownlink\":true"))
    }

    @Test
    fun aConfigWithTheSpeedDisplayOnKeepsWhatItHas() {
        val c = config("""$base,"stats":{},"policy":{"levels":{"8":{"handshake":4,"connIdle":300}},"system":{"statsOutboundUplink":true,"statsOutboundDownlink":true}}}""")
        EngineCounters.ensure(c)
        val system = c.policy!!.system as Map<*, *>
        assertEquals(true, system["statsOutboundUplink"]); assertEquals(true, system["statsOutboundDownlink"])
        assertEquals(true, system["statsInboundUplink"]); assertEquals(true, system["statsInboundDownlink"])
        assertEquals(4, c.policy!!.levels.getValue("8").handshake)
        assertNotNull(c.stats)
    }

    @Test
    fun itIsTheSameWhenAppliedTwice() {
        val c = config("$base}")
        EngineCounters.ensure(c); val once = Gson().toJson(c)
        EngineCounters.ensure(c)
        assertEquals(once, Gson().toJson(c))
    }
}
