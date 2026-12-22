package com.hiczp.factorio.mcp.buildlogic

import kotlinx.serialization.json.*
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Exercise the host executable on pipes with no game, Node runtime or listening port. */
@DisableCachingByDefault(because = "Starts a disposable local MCP process.")
abstract class TestMcpExecutable : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val executable: RegularFileProperty

    @get:Input
    abstract val releaseVersion: Property<String>

    @TaskAction
    fun verify() {
        val path = executable.get().asFile.absolutePath
        val invalid = ProcessBuilder(path, "--no-http", "--no-stdio")
            .directory(temporaryDir)
            .redirectError(temporaryDir.resolve("invalid.stderr"))
            .start()
        try {
            check(invalid.waitFor(10, TimeUnit.SECONDS) && invalid.exitValue() == 1) {
                "Disabling both transports must exit with code 1"
            }
        } finally {
            stopOwnedProcess(invalid)
        }
        verifyStdio(listOf(path), temporaryDir, temporaryDir, releaseVersion.get())
    }
}

internal fun verifyStdio(command: List<String>, directory: File, report: File, version: String) {
    fun JsonObject.string(name: String) = getValue(name).jsonPrimitive.content

    report.resolve("stdio.jsonl").writeText("")
    val process = ProcessBuilder(command + "--no-http")
        .directory(directory)
        .redirectError(report.resolve("stdio.stderr"))
        .start()
    val readerExecutor = Executors.newSingleThreadExecutor()
    try {
        val input = process.outputStream.bufferedWriter()
        val output = process.inputStream.bufferedReader()
        fun send(value: JsonObject) {
            input.write(value.toString())
            input.newLine()
            input.flush()
        }

        fun response(id: Int): JsonObject {
            val line = readerExecutor.submit(Callable { output.readLine() }).get(30, TimeUnit.SECONDS)
            check(line != null) { "MCP process closed stdout before response $id" }
            report.resolve("stdio.jsonl").appendText("$line\n")
            val message = Json.parseToJsonElement(line).jsonObject
            check(message.string("jsonrpc") == "2.0" && message.getValue("id").jsonPrimitive.int == id)
            return message.getValue("result").jsonObject
        }

        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "initialize")
            putJsonObject("params") {
                put("protocolVersion", "2025-11-25")
                putJsonObject("capabilities") {}
                putJsonObject("clientInfo") {
                    put("name", "factorio-mcp-stdio-test")
                    put("version", "1")
                }
            }
        })
        val initialized = response(1)
        val info = initialized.getValue("serverInfo").jsonObject
        check(info.string("name") == "factorio-mcp" && info.string("version") == version)
        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("method", "notifications/initialized")
        })
        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 2)
            put("method", "tools/list")
        })
        val tools = response(2).getValue("tools").jsonArray.map { it.jsonObject.string("name") }
        check(tools.isNotEmpty() && tools.distinct() == tools && "status" in tools)
        send(buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", 3)
            put("method", "tools/call")
            putJsonObject("params") {
                put("name", "status")
                putJsonObject("arguments") {}
            }
        })
        val statusResult = response(3)
        check(statusResult["isError"]?.jsonPrimitive?.boolean != true)
        val status = Json.parseToJsonElement(statusResult.getValue("content").jsonArray.single().jsonObject.string("text")).jsonObject
        check(!status.getValue("attached").jsonPrimitive.boolean && status.string("state") == "detached")
        input.close()
        check(process.waitFor(30, TimeUnit.SECONDS)) { "MCP process did not exit after EOF" }
        check(process.exitValue() == 0 && output.readText().isEmpty()) { "MCP process failed or wrote unexpected stdout" }
    } finally {
        stopOwnedProcess(process)
        readerExecutor.shutdownNow()
    }
}

internal fun stopOwnedProcess(process: Process) {
    if (!process.isAlive) return
    process.descendants().use { children -> children.forEach { it.destroyForcibly() } }
    process.destroyForcibly()
    process.waitFor(10, TimeUnit.SECONDS)
}
