package com.hiczp.factorio.mcp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class ChatActionHeaderTest {
    @Test
    fun derivesDiscriminatorAndChecksSubmission() {
        val field = ChatActionHeader.destruction(machineCode("55 48 89 e5 53 50 0f b7 47 14 c3"), 96)
        assertEquals(20L, field)
        ChatActionHeader.submission(machineCode("48 85 ff 74 04 0f b7 46 14 c3"), 96, field)
        ChatActionHeader.submission(machineCode("0f b7 46 14 ff e0"), 96, field)
    }

    @Test
    fun rejectsDifferentDestructorAndSubmissionObjectsOrFields() {
        for (invalid in listOf("0f b7 46 14 c3", "0f b7 47 16 c3", "0f b6 47 14 c3"))
            assertFails { ChatActionHeader.destruction(machineCode(invalid), 22) }
        for (invalid in listOf(
            "0f b7 47 14 c3", "0f b7 46 16 c3", "0f b6 46 14 c3",
            "48 89 fe 0f b7 46 14 c3", "0f b7 46 14 0f b7 4e 14 c3"
        ))
            assertFails { ChatActionHeader.submission(machineCode(invalid), 96, 20) }
    }
}
