package com.hiczp.factorio.mcp

import kotlin.test.*

class ControlFlagsTest {
    private fun flow(text: String) = X64ControlFlow(X64Instructions(machineCode(text)).all())

    @Test
    fun requiresSeparateOriginalByteReferencesOnBothSidesOfTheCall() {
        val caller = "48 8d 4f 12 4c 8d 47 14 e8 f3 0f 00 00 c3"
        val callee = "0f b6 09 45 0f b6 00 e8 f4 1f 00 00 c3"
        fun read(a: String = caller, b: String = callee) =
            ControlFlags.analyze(flow(a), 0x1000, flow(b), 0x2000, 64)

        assertEquals(ControlFlags(18, 20), read())
        assertEquals(ControlFlags(23, 20), read(caller.replace("12", "17")))
        assertEquals(ControlFlags(18, 20), read("90 " + caller.replace("f3", "f2")))
        assertFails { read(caller.replace("12", "14")) }
        assertFails { read(caller.replace("12", "40")) }
        assertFails { read(caller.replace("4f", "4e")) }
        assertFails { read(b = callee.replace("b6 09", "b7 09")) }
        assertFails { read(b = callee.replace("b6 09", "b6 0f")) }
        assertFails { read(b = callee.replace("f4", "f3")) }
    }
}
