package com.hiczp.factorio.mcp

import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

class HttpTransportTest {
    private suspend fun withDetachedServer(block: suspend (String) -> Unit) {
        var attemptedAttach = false
        val game = GameSession {
            attemptedAttach = true
            error("Detached requests must not open a game process")
        }
        val http = embeddedServer(CIO, host = "127.0.0.1", port = 0) { mcpHttp(createServer(game)) }
        try {
            http.startSuspend(wait = false)
            val port = http.engine.resolvedConnectors().single().port
            withTimeout(30_000) { block("http://127.0.0.1:$port/mcp") }
            assertFalse(attemptedAttach)
        } finally {
            withContext(NonCancellable) { http.stopSuspend(0, 1000) }
        }
    }

    @Test
    fun allToolsAdvertisedAndGameCallsRejectedBeforeAttach() = runBlocking {
        withDetachedServer { url ->
            val client = McpHttpClient(url)
            try {
                client.initialize()
                client.verifyDetachedTools()
            } finally {
                withContext(NonCancellable) { client.close() }
            }
        }
    }

    @Test
    fun independentSessionsCanCloseAndReconnect() = runBlocking {
        withDetachedServer { url ->
            suspend fun cycle() {
                val client = McpHttpClient(url)
                try {
                    client.initialize()
                    val result = client.request("tools/list", requestId = 1_000).getValue("result").jsonObject
                    assertTrue(result.getValue("tools").jsonArray.isNotEmpty())
                    assertFalse(client.tool("status").toolValue().getValue("attached").jsonPrimitive.boolean)
                } finally {
                    withContext(NonCancellable) { client.close() }
                }
            }

            repeat(12) { cycle() }
            coroutineScope { List(4) { async { repeat(4) { cycle() } } }.awaitAll() }
            cycle()
        }
    }

    @Test
    fun uiFieldSelectionReachesTheAdapterAndCollectionsChooseOnlyTheirSource() = runBlocking {
        val observed = mutableListOf<Set<UiField>>()
        val game = GameSession {
            object : GameConnection {
                override suspend fun execute(operation: Int, limit: Int, action: UiAction?): GameSnapshot {
                    if (operation == 3) observed += checkNotNull(action).fields
                    return GameSnapshot("in_game", operation != 4, 1, nodes = if (operation == 3) listOf(
                        WidgetSnapshot(0, "Dropdown", "Original", true, 0, 0, 10, 10, false,
                            selected = true, properties = WidgetProperties(options = WidgetOptions(listOf(WidgetOption("Original option")), 1))),
                    ) else emptyList())
                }

                override suspend fun isAlive() = true

                override suspend fun close() = Unit
            }
        }
        val http = embeddedServer(CIO, host = "127.0.0.1", port = 0) { mcpHttp(createServer(game)) }
        var client: McpHttpClient? = null
        try {
            http.startSuspend(wait = false)
            val connection = McpHttpClient("http://127.0.0.1:${http.engine.resolvedConnectors().single().port}/mcp")
            client = connection
            connection.initialize()
            connection.tool("attach", buildJsonObject { put("pid", 42) }).toolValue()
            val structure = connection.tool("ui_read", buildJsonObject { putJsonArray("fields") {} }).toolValue()
            assertTrue(structure.getValue("nodes").jsonArray.single().jsonObject.keys.none { it in setOf("text", "properties") })
            assertEquals(emptySet(), observed.single())
            val options = connection.tool("ui_read", Json.parseToJsonElement("""{"selector":{"path":[{"axis":"descendant","match":{}}]},"collection":{"source":"options"}}""").jsonObject).toolValue()
            assertEquals(setOf(UiField.OPTIONS), observed.last())
            val collection = options.getValue("collection").jsonObject
            assertTrue("entries" in collection, options.toString())
            assertEquals("Original option", collection.getValue("entries").jsonArray.single().jsonObject.getValue("value").stringArgument())
            val rejected = connection.tool("ui_read", Json.parseToJsonElement("""{"fields":[],"selector":{"path":[{"axis":"descendant","match":{}}]},"collection":{"source":"text"}}""").jsonObject)
            assertTrue(rejected.getValue("isError").jsonPrimitive.boolean)
            assertEquals(2, observed.size)
        } finally {
            client?.close()
            game.close()
            http.stopSuspend(0, 1000)
        }
    }

    @Test
    fun explicitRequestBudgetAdmitsLargeFramesAndPreservesTheSessionAfterRejection() = runBlocking {
        withTimeout(30000) {
            val game = GameSession()
            val http = embeddedServer(CIO, host = "127.0.0.1", port = 0) { mcpHttp(createServer(game)) }
            var client: McpHttpClient? = null
            try {
                http.startSuspend(wait = false)
                client = McpHttpClient("http://127.0.0.1:${http.engine.resolvedConnectors().single().port}/mcp")
                client.initialize()
                fun body(size: Int) = buildJsonObject {
                    put("jsonrpc", "2.0")
                    put("id", "budget-probe")
                    put("method", "tools/call")
                    putJsonObject("params") {
                        put("name", "status")
                        putJsonObject("arguments") { put("padding", "x".repeat(size)) }
                    }
                }.toString()
                val admitted = client.rawPost(body(5 * 1024 * 1024))
                assertEquals(200, admitted.first)
                assertTrue(admitted.second.contains("Unknown argument"))
                val rejected = client.rawPost(body(MCP_REQUEST_BYTES + 1))
                assertEquals(413, rejected.first)
                val state = client.tool("status").toolValue()
                assertFalse(state.getValue("attached").jsonPrimitive.boolean)
            } finally {
                withContext(NonCancellable) {
                    client?.close()
                    game.close()
                    http.stopSuspend(0, 1000)
                }
            }
        }
    }

    @Test
    fun screenshotCancellationBypassesTheQueueAcrossHttpSessions() = runBlocking {
        withTimeout(15000) {
            val started = CompletableDeferred<Unit>()
            var cleaned = false
            val renderingRequests = mutableListOf<Boolean>()
            val game = GameSession {
                object : GameConnection {
                    override suspend fun execute(
                        operation: Int,
                        limit: Int,
                        action: UiAction?,
                    ): GameSnapshot {
                        if (operation == 6) {
                            started.complete(Unit)
                            try {
                                awaitCancellation()
                            } finally {
                                cleaned = true
                            }
                        }
                        return GameSnapshot("main_menu", operation != 4, 1)
                    }

                    override suspend fun isAlive() = true

                    override suspend fun setRendering(enabled: Boolean): GameSnapshot {
                        renderingRequests += enabled
                        return execute(12, 4096, null)
                    }

                    override suspend fun query(query: WorldQuery) =
                        GameSnapshot(
                            "in_game",
                            true,
                            1,
                            worldJson =
                                """{"player":{"zoom":1.10408951367},"objects":[],"truncated":false}""",
                        )

                    override suspend fun close() = Unit
                }
            }
            val http =
                embeddedServer(CIO, host = "127.0.0.1", port = 0) {
                    mcpHttp(createServer(game))
                }
            val clients = mutableListOf<McpHttpClient>()
            try {
                http.startSuspend(wait = false)
                val endpoint =
                    "http://127.0.0.1:${http.engine.resolvedConnectors().single().port}/mcp"
                repeat(2) { clients += McpHttpClient(endpoint).also { it.initialize() } }
                val first = clients[0]
                val second = clients[1]
                val tools =
                    first
                        .request("tools/list")
                        .getValue("result")
                        .jsonObject
                        .getValue("tools")
                        .jsonArray
                val input =
                    tools
                        .map { it.jsonObject }
                        .single { it.getValue("name").jsonPrimitive.content == "input" }
                val schema = input.getValue("inputSchema").jsonObject
                assertEquals(
                    listOf("timeline"),
                    schema.getValue("required").jsonArray.map { it.jsonPrimitive.content },
                )
                assertEquals(
                    setOf("timeline", "stop_previous"),
                    schema.getValue("properties").jsonObject.keys,
                )
                val attached = first.tool("attach", buildJsonObject { put("pid", 12) })
                val renderingSchema = tools.map { it.jsonObject }.single {
                    it.getValue("name").jsonPrimitive.content == "set_rendering"
                }.getValue("inputSchema").jsonObject
                assertEquals(setOf("enabled"), renderingSchema.getValue("properties").jsonObject.keys)
                assertEquals(listOf("enabled"), renderingSchema.getValue("required").jsonArray.map { it.jsonPrimitive.content })
                for (invalid in listOf("{}", "{\"enabled\":null}", "{\"enabled\":1}", "{\"enabled\":\"true\"}",
                    "{\"enabled\":true,\"extra\":false}")) {
                    assertTrue(first.tool("set_rendering", Json.parseToJsonElement(invalid).jsonObject)
                        .getValue("isError").jsonPrimitive.boolean)
                }
                assertTrue(renderingRequests.isEmpty())
                for (enabled in listOf(false, true)) {
                    assertEquals("completed", first.tool("set_rendering", buildJsonObject { put("enabled", enabled) })
                        .toolValue().getValue("dispatch").jsonPrimitive.content)
                }
                assertEquals(listOf(false, true), renderingRequests)
                assertEquals(attached.toolValue(), attached.getValue("structuredContent"))
                val world =
                    first
                        .worldQuery(buildJsonObject { putJsonObject("selection") { put("kind", "player") } },
                        )
                        .toolValue()
                assertEquals(
                    1.10408951367,
                    world.getValue("player").jsonObject.getValue("zoom").jsonPrimitive.double,
                )
                val capture = async { first.tool("screenshot") }
                started.await()
                val busy = second.tool("screenshot")
                assertTrue(busy.getValue("isError").jsonPrimitive.boolean)
                assertEquals(
                    Json.parseToJsonElement(
                        busy
                            .getValue("content")
                            .jsonArray
                            .first()
                            .jsonObject
                            .getValue("text")
                            .jsonPrimitive
                            .content
                    ),
                    busy.getValue("structuredContent"),
                )
                assertTrue(
                    busy
                        .getValue("structuredContent")
                        .jsonObject
                        .getValue("error")
                        .jsonPrimitive
                        .content
                        .contains("active")
                )
                val cancelled =
                    second.tool("screenshot", buildJsonObject { put("action", "cancel") })
                assertTrue(cancelled.toolValue().getValue("cancelled").jsonPrimitive.boolean)
                assertTrue(cleaned)
                assertTrue(capture.await().getValue("isError").jsonPrimitive.boolean)
                assertFalse(
                    second
                        .tool("screenshot", buildJsonObject { put("action", "cancel") })
                        .toolValue()
                        .getValue("cancelled")
                        .jsonPrimitive
                        .boolean
                )
                assertEquals(
                    "main_menu",
                    second.tool("status").toolValue().getValue("state").jsonPrimitive.content,
                )
            } finally {
                withContext(NonCancellable) {
                    game.close()
                    clients.forEach { it.close() }
                    http.stopSuspend(0, 1000)
                }
            }
        }
    }

    @Test
    fun cioClientUsesTheSdkStreamableHttpSession() = runBlocking {
        withTimeout(15000) {
            val protocol =
                Server(
                    Implementation("factorio-mcp-http-test", "test"),
                    ServerOptions(
                        capabilities = ServerCapabilities(tools = ServerCapabilities.Tools())
                    ),
                )
            val http =
                embeddedServer(CIO, host = "127.0.0.1", port = 0) { mcpHttp(protocol) }
            try {
                http.startSuspend(wait = false)
                val port = http.engine.resolvedConnectors().single().port
                val client = McpHttpClient("http://127.0.0.1:$port/mcp")
                try {
                    client.initialize()
                    val result = client.request("tools/list").getValue("result").jsonObject
                    assertTrue(result.getValue("tools").jsonArray.isEmpty())
                } finally {
                    withContext(NonCancellable) { client.close() }
                }
            } finally {
                withContext(NonCancellable) { http.stopSuspend(0, 1000) }
            }
        }
    }

    @Test
    fun acceptanceClientRejectsHttpsBeforeCreatingAnEngine() {
        assertFailsWith<IllegalArgumentException> { McpHttpClient("https://127.0.0.1/mcp") }
    }
}

/** The same pre-attachment contract applies to an ephemeral server and a real client session. */
internal suspend fun McpHttpClient.verifyDetachedTools() {
    val advertised = request("tools/list").getValue("result").jsonObject.getValue("tools").jsonArray
        .map { it.jsonObject.getValue("name").jsonPrimitive.content }
    val probes = mapOf(
        "ui_read" to buildJsonObject {},
        "ui_action" to buildJsonObject {
            put("action", "click")
            put("selector", uiSelector("No such MCP acceptance widget"))
        },
        "screenshot" to buildJsonObject { put("format", "png") },
        "set_rendering" to buildJsonObject { put("enabled", false) },
        "input_bindings" to buildJsonObject {},
        "world_overview" to buildJsonObject {},
        "world_query" to buildJsonObject {
            putJsonObject("query") { putJsonObject("selection") { put("kind", "player") } }
        },
        "chat_read" to buildJsonObject {},
        "chat_send" to buildJsonObject { put("text", "MCP detached probe") },
        "input" to buildJsonObject {
            putJsonArray("timeline") {
                addJsonObject {
                    put("device", "keyboard")
                    put("key", "C")
                    put("tick", "0-1")
                }
            }
        },
    )
    assertEquals(advertised.size, advertised.distinct().size)
    assertEquals(probes.keys + setOf("status", "attach", "detach"), advertised.toSet())
    tool("detach").toolValue()
    assertFalse(tool("status").toolValue().getValue("attached").jsonPrimitive.boolean)
    for ((name, arguments) in probes) {
        val result = tool(name, arguments)
        assertTrue(result.getValue("isError").jsonPrimitive.boolean, name)
        val message = result.getValue("structuredContent").jsonObject.getValue("error").jsonPrimitive.content
        assertTrue(
            message.startsWith("Call attach before "),
            "$name rejected a valid request for the wrong reason: $message",
        )
    }
    assertTrue(tool("input", buildJsonObject { putJsonArray("timeline") {} }).getValue("isError").jsonPrimitive.boolean)
    assertTrue(tool("attach").getValue("isError").jsonPrimitive.boolean)
    assertTrue(tool("status", buildJsonObject { put("pid", 1) }).getValue("isError").jsonPrimitive.boolean)
    assertFalse(tool("status").toolValue().getValue("attached").jsonPrimitive.boolean)
}
