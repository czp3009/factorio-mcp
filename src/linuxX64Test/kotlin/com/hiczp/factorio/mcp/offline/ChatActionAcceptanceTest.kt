@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.hiczp.factorio.mcp.offline

import com.hiczp.factorio.mcp.*

import kotlinx.cinterop.toKString
import platform.posix.getenv
import kotlin.test.Test

/** Explicit file-only proof. Does not submit chat or install hooks. */
class ChatActionAcceptanceTest {
    @Test
    fun resolvesNativeConsoleActionConstructionAndSubmission() {
        val path = checkNotNull(getenv("FACTORIO_MCP_TEST_ELF")).toKString()
        MappedBinary(path).use { file ->
            val image = ElfImage(file.view)
            val string = ChatStringEntries.resolve(image)
            val action = ChatActionCall.resolve(image, string.layout)
            println("Verified console callback action: $action")
            println("Verified native chat submission gate: ${ChatSubmissionGate.resolve(image)}")
            ChatActionDestruction.verify(image, action, string.layout)
            println("Verified chat action inline and heap destruction")
        }
    }
}
