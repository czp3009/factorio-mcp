package com.hiczp.factorio.mcp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class WidgetIconNamesLayoutTest {
    @Test
    fun requiresOneGlobalRegistryAcrossAllReachableLookups() {
        // The two calls schedule the output address on opposite sides of the registry load.
        val output = "48 8d 7c 24 08"
        val receiver = "48 8b 70 18"
        val first = "48 8b 05 f5 1f 00 00 $receiver $output e8 e7 0f 00 00"
        val second = "$output 48 8b 05 db 1f 00 00 $receiver e8 d2 0f 00 00"

        fun registry(body: String): Long {
            val code = "48 83 ec 48 $body 48 83 c4 48 c3"
            val flow = X64ControlFlow(X64Instructions(machineCode(code)).all())
            return WidgetIconNamesLayout.registry(flow, 0x1000, 0x2000, 64, 0x3000, 64)
        }

        assertEquals(24L, registry(first))
        assertEquals(24L, registry("$first $second"))
        val unrelated = first.replace("e8 e7", "e8 e6")
        assertEquals(24L, registry("$unrelated $second"))
        assertFails { registry(unrelated) }
        assertFails { registry("$first " + second.replace("70 18", "70 20")) }
        assertFails { registry("$first " + second.replace("db 1f", "e3 1f")) }
        assertFails { registry(first.replace("24 08", "24 10")) }
        assertFails { registry(first.replace("70 18", "70 40")) }
    }
}
