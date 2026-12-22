@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.hiczp.factorio.mcp.acceptance

import com.hiczp.factorio.mcp.nativebridge.FmRenderingState
import com.hiczp.factorio.mcp.nativebridge.TimedInputLayout
import com.hiczp.factorio.mcp.processModule
import com.hiczp.factorio.mcp.resolveSymbols
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.cinterop.alloc
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ULongVar
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.posix.getenv
import platform.windows.CloseHandle
import platform.windows.OpenProcess
import platform.windows.PROCESS_QUERY_INFORMATION
import platform.windows.PROCESS_VM_READ
import platform.windows.ReadProcessMemory

/** Read-only acceptance for optional adapters against an explicitly selected local client. */
class DebugMetadataAcceptanceTest {
    @Test
    fun inputMetadataResolvesFromTheLoadedTarget() {
        val pid =
            getenv("FACTORIO_MCP_TEST_PID")?.toKString()?.takeIf { it.isNotBlank() }?.toUInt()
                ?: error("Set FACTORIO_MCP_TEST_PID")
        val process =
            checkNotNull(
                OpenProcess((PROCESS_QUERY_INFORMATION or PROCESS_VM_READ).toUInt(), 0, pid)
            )
        try {
            val symbols = resolveSymbols(process, checkNotNull(processModule(pid)))
            val adapters = mapOf(
                "mouseValue" to symbols.mouseValue,
                "controls" to symbols.controls,
                "frontend_input" to symbols.input,
                "world" to symbols.world,
                "timed_input" to symbols.timedInput,
                "viewport" to symbols.viewport,
                "properties" to symbols.properties,
                "slots" to symbols.slots,
                "numbers" to symbols.numbers,
                "visibility" to symbols.visibility,
                "progress" to symbols.progress,
                "elements" to symbols.elements,
                "icons" to symbols.icons,
                "conditions" to symbols.conditions,
                "switches" to symbols.switches,
                "chat" to symbols.chat,
                "rendering" to symbols.rendering,
                "rendering_control" to symbols.renderingControl,
            )
            adapters.forEach { (name, result) ->
                println("factorio-mcp: metadata $name: ${result.exceptionOrNull()?.message ?: "OK"}")
            }
            assertTrue(adapters.values.all { it.isSuccess }, "Every advertised adapter must resolve")
            assertTrue(symbols.pauseOffsets != null, "Pause state must resolve")
            symbols.viewport.getOrThrow()
            symbols.properties.getOrThrow().options.getOrThrow()
            symbols.slots.getOrThrow()
            symbols.numbers.getOrThrow()
            symbols.visibility.getOrThrow()
            symbols.progress.getOrThrow()
            symbols.elements.getOrThrow()
            symbols.icons.getOrThrow()
            symbols.conditions.getOrThrow()
            symbols.switches.getOrThrow()
            memScoped {
                fun readUnsigned(address: ULong, size: ULong): ULong {
                    val value = alloc<ULongVar>()
                    value.value = 0u
                    val count = alloc<ULongVar>()
                    check(
                        ReadProcessMemory(
                            process, address.toLong().toCPointer<ByteVar>(), value.ptr, size, count.ptr,
                        ) != 0 && count.value == size
                    )
                    return value.value
                }
                val presentation = alloc<FmRenderingState>()
                symbols.rendering.getOrThrow().write(presentation)
                val global = readUnsigned(presentation.global, 8u)
                val minimized = readUnsigned(global + presentation.minimized, 1u)
                val suppressed = readUnsigned(global + presentation.suppressed, 1u)
                val settings = readUnsigned(global + presentation.settings, 8u)
                val halt = if (settings == 0uL) null else readUnsigned(settings + presentation.halt, 1u)
                assertTrue(minimized <= 1uL && suppressed <= 1uL && (halt == null || halt <= 1uL))
                println("factorio-mcp presentation flags: minimized=$minimized suppressed=$suppressed halt_when_minimized=$halt")
                val layout = alloc<TimedInputLayout>()
                symbols.timedInput.getOrThrow().write(layout)
                assertEquals(1u, layout.supported)
                assertTrue(layout.events.eventSize in 1u..256u)
                assertTrue(layout.events.scancode + 4u <= layout.events.eventSize)
                assertTrue(layout.events.mouseButton + 4u <= layout.events.eventSize)
                assertTrue(layout.events.stateMouseX + 4u <= layout.events.stateSize)
                assertNotEquals(layout.events.keyDown, layout.events.keyUp)
                assertNotEquals(layout.events.mouseDown, layout.events.mouseUp)
            }
        } finally {
            CloseHandle(process)
        }
    }
}
