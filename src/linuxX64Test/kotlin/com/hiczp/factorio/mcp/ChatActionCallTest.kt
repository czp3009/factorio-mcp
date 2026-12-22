package com.hiczp.factorio.mcp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class ChatActionCallTest {
    @Test
    fun derivesAnInlinedPackedDiscriminatorInTheSubmittedAndDestroyedLocal() {
        val code =
            "48 83 ec 48 c7 44 24 08 34 12 ff ff " +
                "48 8d 44 24 20 48 89 44 24 10 48 89 5c 24 18 48 89 e6 e8 dd 01 00 00 " +
                "48 89 e7 e8 d5 02 00 00 48 83 c4 48 c3"
        fun analyze(bytes: String, field: Long = 8) =
            ChatActionCall.analyze(
                X64ControlFlow(X64Instructions(machineCode(bytes)).all()),
                64,
                0x300,
                0x200,
                field,
                NativeStringLayout(0, 8, 16, 32, ElfImage.Symbol("fixture_destroy", 0x2000, 1, 2, 1)),
            )
        assertEquals(ChatActionCall(0x1234, 64, 8, 16), analyze(code))
        assertEquals(ChatActionCall(0x5678, 64, 8, 16), analyze(code.replace("34 12", "78 56")))
        assertFails { analyze(code, 7) }
        assertFails { analyze(code, 63) }
        assertFails { analyze(code.replace("48 89 e7", "48 89 ef")) }
        assertFails { analyze(code.replace("e8 d5 02 00 00", "90 90 90 90 90")) }
        assertFails { analyze(code.replace("c7 44 24 08 34 12 ff ff", "90 90 90 90 90 90 90 90")) }
        assertFails { analyze(code.replace("8d 44 24 20", "8d 44 24 28")) }
        assertFails { analyze(code.replace("89 5c 24 18", "89 5c 24 20")) }
        assertFails { analyze(code.replace("89 44 24 10", "89 44 24 08")) }
    }
}
