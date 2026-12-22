package com.hiczp.factorio.mcp.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import javax.inject.Inject

/** List the compiled host tests without executing any game-dependent method. */
@DisableCachingByDefault(because = "Checks the host test executable's own inventory.")
abstract class PrepareManualTests @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val testExecutable: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val plan: RegularFileProperty

    @get:Input
    abstract val targetName: Property<String>

    @get:OutputFile
    abstract val inventory: RegularFileProperty

    @TaskAction
    fun prepare() {
        val output = ByteArrayOutputStream()
        exec.exec {
            commandLine(testExecutable.get().asFile, "--ktest_list_tests")
            standardOutput = output
        }
        val live = "com.hiczp.factorio.mcp.acceptance."
        val offline = "com.hiczp.factorio.mcp.offline."
        val methods = mutableSetOf<String>()
        var suite = ""
        for (line in output.toString(Charsets.UTF_8).lineSequence()) {
            if (line.isBlank()) continue
            if (!line.first().isWhitespace()) {
                suite = line.trimEnd()
            } else if (suite.startsWith(live) || suite.startsWith(offline)) {
                val method = suite + line.trim()
                check(methods.add(method)) { "Duplicate compiled test: $method" }
            }
        }
        val installed = methods.filter { it.startsWith(offline) }
        check(installed.isNotEmpty() && methods.size > installed.size) { "Missing manual test packages" }
        val phases = installed.associateWith { "offline" }.toMutableMap()
        for (line in plan.get().asFile.readLines()) {
            if (line.isBlank() || line.startsWith('#')) continue
            val columns = line.trim().split(Regex("\\s+"))
            require(columns.size == 3) { "Invalid manual test row: $line" }
            val (phase, host, method) = columns
            require(host in setOf("both", "linuxX64", "mingwX64") && phase != "offline") {
                "Invalid manual test assignment: $line"
            }
            if (host != "both" && host != targetName.get()) continue
            check(phases.put(live + method, phase) == null) { "Duplicate manual test: $method" }
        }
        check(methods == phases.keys) {
            "Reconcile manual-tests.txt with the compiled tests. Missing: ${methods - phases.keys}. " +
                "Unknown: ${phases.keys - methods}"
        }
        inventory.get().asFile.writeText(phases.entries.joinToString("") { (method, phase) -> "$phase\t$method\n" })
    }
}
