@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.hiczp.factorio.mcp.offline

import com.hiczp.factorio.mcp.ChatLayouts
import com.hiczp.factorio.mcp.ControlLayouts
import com.hiczp.factorio.mcp.DebugTypes
import com.hiczp.factorio.mcp.EventLayouts
import com.hiczp.factorio.mcp.PeImage
import com.hiczp.factorio.mcp.RuntimeApi
import com.hiczp.factorio.mcp.nativebridge.*
import com.hiczp.factorio.mcp.readPdbVirtualMethods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.cinterop.*
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import platform.posix.getenv
import platform.windows.GetCurrentProcess

class OfflineQueryMetadataTest {
    @Test
    fun virtualInterfaceMetadataResolvesFromAnExplicitPdb() {
        val path =
            getenv("FACTORIO_MCP_TEST_PDB")?.toKString()?.takeIf { it.isNotBlank() } ?: error("Set FACTORIO_MCP_TEST_PDB")
        require(path.endsWith(".pdb", ignoreCase = true))
        val started = TimeSource.Monotonic.markNow()
        val (guid, age) = PeImage(path.dropLast(4) + ".exe").debugIdentity()
        val imageElapsed = started.elapsedNow()
        val signatures =
            mapOf(
                "getCount" to 0x41u,
                "shouldDrawNumber" to 0x30u,
                "shouldShowZero" to 0x30u,
                "isUnknown" to 0x30u,
                "isInfinite" to 0x30u,
                "getAbilityCount" to 0x74u,
            )
        val methods = readPdbVirtualMethods(path, guid, age, "ButtonNumber", signatures)
        println(
            "factorio-mcp: metadata acceptance image=$imageElapsed pdb=${started.elapsedNow() - imageElapsed}"
        )
        assertEquals(signatures.keys, methods.keys)
        assertEquals(methods.size, methods.values.map { it.offset }.distinct().size)
        assertTrue(methods.values.all { it.offset % 8u == 0u })
        val providers =
            readPdbVirtualMethods(
                path,
                guid,
                age,
                "PrototypeProvider",
                emptyMap(),
                mapOf(
                    "getBasePrototype" to "PrototypeBase",
                    "getQualityPrototype" to "QualityPrototype",
                ),
            )
        assertEquals(2, providers.size)
        assertEquals(2, providers.values.map { it.offset }.distinct().size)
        val conditions =
            readPdbVirtualMethods(
                path,
                guid,
                age,
                "IDButtonProvider<IDWithQualityFilter<ID<ItemPrototype,unsigned short> > >",
                emptyMap(),
                aggregateSignatures =
                    mapOf("getID" to "IDWithQualityFilter<ID<ItemPrototype,unsigned short> >"),
                primaryBase = "PrototypeProvider",
            )
        assertEquals(setOf("getID"), conditions.keys)
        assertEquals(0u, conditions.getValue("getID").offset % 8u)
    }

    @Test
    fun resolvesClickReleaseAndControlFieldsFromPdb() = memScoped {
        val path = checkNotNull(getenv("FACTORIO_MCP_TEST_PDB")).toKString()
        val process = checkNotNull(GetCurrentProcess())
        check(SymInitializeW(process, null, 0) != 0)
        try {
            val base =
                SymLoadModuleExW(process, null, path.wcstr.ptr, null, 0x180000000uL, 0u, null, 0u)
            check(base != 0uL)
            val types = DebugTypes(process, base)
            val controls = alloc<ControlLayout>()
            ControlLayouts(types).write(controls)
            assertNotEquals(controls.contexts, controls.options)
            val layout = alloc<EventLayout>()
            EventLayouts(types).write(layout)
            assertNotEquals(layout.up, layout.click)
            assertNotEquals(layout.down, layout.click)
            assertTrue(layout.eventType + 4u <= layout.mouseSize)
            assertTrue(layout.mouseTime + 8u <= layout.mouseSize)
            assertTrue(layout.keyTime + 8u <= layout.keySize)
        } finally {
            SymCleanup(process)
        }
    }

    @Test
    fun chatLayoutResolvesFromPdbWithoutOpeningAGameProcess() = memScoped {
        val path =
            getenv("FACTORIO_MCP_TEST_PDB")?.toKString()?.takeIf { it.isNotBlank() }
                ?: error("Set FACTORIO_MCP_TEST_PDB")
        println("factorio-mcp: offline chat PDB layout check enabled")
        val process = checkNotNull(GetCurrentProcess())
        check(SymInitializeW(process, null, 0) != 0)
        try {
            val base =
                SymLoadModuleExW(process, null, path.wcstr.ptr, null, 0x180000000uL, 0u, null, 0u)
            check(base != 0uL)
            val layout = alloc<ChatLayout>()
            ChatLayouts(DebugTypes(process, base)).write(layout)
            assertEquals(1u, layout.supported)
            assertEquals(1u, layout.sendSupported)
            assertTrue(layout.actionBuffer + layout.stringSize <= layout.actionSize)
            assertTrue(layout.lists[0] != layout.lists[1])
        } finally {
            SymCleanup(process)
        }
    }

    @Test
    fun installedApiCatalogFitsTheWireAndExcludesMutationMethods() {
        val path =
            getenv("FACTORIO_MCP_TEST_RUNTIME_API")?.toKString()?.takeIf { it.isNotBlank() }
                ?: error("Set FACTORIO_MCP_TEST_RUNTIME_API")
        println("factorio-mcp: offline runtime API catalog check enabled")
        val document = SystemFileSystem.source(Path(path)).buffered().use { it.readString() }
        val api = RuntimeApi(Json.parseToJsonElement(document).jsonObject)
        val player = api.catalog.getValue("LuaPlayer").jsonObject
        assertTrue(
            player.getValue("attributes").jsonArray.any {
                it.jsonPrimitive.content == "physical_position"
            }
        )
        assertFalse(
            api.catalog.values.any {
                "can_insert" in
                    it.jsonObject.getValue("methods").jsonArray.map { value ->
                        value.jsonPrimitive.content
                    }
            }
        )
    }
}
