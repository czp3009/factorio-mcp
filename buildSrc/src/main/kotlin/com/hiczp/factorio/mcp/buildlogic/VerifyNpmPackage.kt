package com.hiczp.factorio.mcp.buildlogic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.gradle.api.DefaultTask
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.ProjectLayout
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Verifies the generated packages through an offline installation without publishing them. */
@DisableCachingByDefault(because = "Runs the installed host executable and the local npm toolchain.")
abstract class VerifyNpmPackage : DefaultTask() {
    @get:Inject
    abstract val fileSystemOperations: FileSystemOperations

    @get:Inject
    abstract val archives: ArchiveOperations

    @get:Inject
    abstract val layout: ProjectLayout

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val mainArchive: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val platformArchive: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val documentation: ConfigurableFileCollection

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val releasePlatforms: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val executableFile: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val residentFile: RegularFileProperty

    @get:Input
    abstract val packageName: Property<String>

    @get:Input
    abstract val releaseVersion: Property<String>

    @get:Input
    abstract val npmPlatform: Property<String>

    @get:Input
    abstract val npmExecutable: Property<String>

    @get:OutputDirectory
    abstract val reportDirectory: DirectoryProperty

    init {
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun verify() {
        val report = reportDirectory.get().asFile
        fileSystemOperations.delete { delete(report) }
        report.mkdirs()
        val workspace = Files.createTempDirectory(temporaryDir.toPath(), "consumer-").toFile()
        try {
            val config = workspace.resolve("empty.npmrc").apply { writeText("") }
            val environment = mapOf(
                "NPM_CONFIG_USERCONFIG" to config.path,
                "NPM_CONFIG_GLOBALCONFIG" to workspace.resolve("global.npmrc").apply { writeText("") }.path,
                "NPM_CONFIG_CACHE" to workspace.resolve("cache").path,
                "NPM_CONFIG_OFFLINE" to "true",
            )
            val main = mainArchive.get().asFile
            val platform = platformArchive.get().asFile
            val docs = documentation.files.associateBy { it.relativeTo(layout.projectDirectory.asFile).invariantSeparatorsPath }
            check(docs.keys.any { it.startsWith("docs/tools/") }) { "No tool reference pages found" }
            val mainMetadata = verifyArchive(main, "bin/factorio-mcp.js", docs.keys)
            val platformMetadata = verifyArchive(
                platform,
                "bin/${executableFile.get().asFile.name}",
                setOf("bin/${residentFile.get().asFile.name}"),
            )
            validateMetadata(mainMetadata, platformMetadata)

            val consumer = workspace.resolve("consumer").apply { mkdirs() }
            consumer.resolve("package.json").writeText(buildJsonObject { put("private", true) }.toString())
            command(
                consumer,
                environment,
                report.resolve("install.log"),
                npmExecutable.get(), "install", "--offline", "--ignore-scripts", "--no-audit", "--no-fund",
                "--package-lock=false", main.path, platform.path,
            )
            val installedMain = consumer.resolve("node_modules/${packageName.get()}")
            val installedPlatform = consumer.resolve("node_modules/${platformMetadata.string("name")}")
            check(metadata(installedMain) == mainMetadata && metadata(installedPlatform) == platformMetadata) {
                "The installed manifests differ from the unmodified package manifests"
            }
            docs.forEach { (path, source) -> checkInstalledFile(source, installedMain.resolve(path)) }
            for (source in listOf(executableFile.get().asFile, residentFile.get().asFile)) {
                checkInstalledFile(source, installedPlatform.resolve("bin/${source.name}"))
            }
            val installedBinary = installedPlatform.resolve(platformMetadata.getValue("kotlinNativeNpmPublishing").jsonObject.string("binary"))
            if (!npmPlatform.get().startsWith("win32-")) {
                check(Files.isExecutable(installedBinary.toPath())) { "Installed native binary lost execute permission" }
            }
            val commandShim = consumer.resolve("node_modules/.bin/factorio-mcp" + if (npmPlatform.get().startsWith("win32-")) ".cmd" else "")
            check(commandShim.isFile) { "npm did not install the factorio-mcp command" }
            verifyStdio(
                listOf("node", installedMain.resolve("bin/factorio-mcp.js").path),
                consumer,
                report,
                releaseVersion.get(),
            )
            report.resolve("result.txt").writeText(
                "Verified ${npmPlatform.get()} ${releaseVersion.get()}: archive contents, offline tarball installation, " +
                    "release binary identity, installed command, detached MCP initialize/status and clean EOF.\n",
            )
            logger.lifecycle("Verified npm package for ${npmPlatform.get()}; report: $report")
        } finally {
            fileSystemOperations.delete { delete(workspace) }
        }
    }

    private fun validateMetadata(main: JsonObject, platform: JsonObject) {
        check(main.string("name") == packageName.get() && main.string("version") == releaseVersion.get())
        check(main.getValue("bin").jsonObject == buildJsonObject { put("factorio-mcp", "bin/factorio-mcp.js") })
        val declared = main.getValue("kotlinNativeNpmPublishing").jsonObject.getValue("platformPackages").jsonObject
        val enabled = Json.parseToJsonElement(releasePlatforms.get().asFile.readText()).jsonArray
            .map { it.jsonObject }.filter { it.getValue("enabled").jsonPrimitive.boolean }
            .map { it.string("id").replaceFirst("windows-", "win32-").replaceFirst("macos-", "darwin-") }.toSet()
        check(declared.keys == enabled) { "Launcher platforms ${declared.keys} differ from release platforms $enabled" }
        check(main.getValue("optionalDependencies").jsonObject == buildJsonObject {
            declared.values.forEach { put(it.jsonPrimitive.content, releaseVersion.get()) }
        }) { "Launcher dependencies must pin every platform package to the release version" }
        check(platform.string("name") == declared.getValue(npmPlatform.get()).jsonPrimitive.content)
        check(platform.string("version") == releaseVersion.get())
        check(platform.getValue("os").jsonArray.single().jsonPrimitive.content == npmPlatform.get().substringBeforeLast('-'))
        check(platform.getValue("cpu").jsonArray.single().jsonPrimitive.content == npmPlatform.get().substringAfterLast('-'))
        check(platform.getValue("kotlinNativeNpmPublishing").jsonObject.string("binary") == "bin/${executableFile.get().asFile.name}")
    }

    private fun verifyArchive(archive: File, executable: String, resources: Set<String>): JsonObject {
        val expected = resources + setOf(executable, "package.json")
        val actual = mutableSetOf<String>()
        var manifest: JsonObject? = null
        archives.tarTree(archive).visit {
            if (isDirectory) return@visit
            check(path.startsWith("package/")) { "Unexpected entry in $archive: $path" }
            val entry = path.removePrefix("package/")
            check(actual.add(entry)) { "Duplicate entry in $archive: $entry" }
            val mode = permissions.toUnixNumeric().toString(8)
            check(mode == if (entry == executable) "755" else "644") {
                "Unexpected permissions in $archive: $entry has mode $mode"
            }
            if (entry == "package.json") {
                manifest = open().bufferedReader().use { Json.parseToJsonElement(it.readText()).jsonObject }
            }
        }
        check(actual == expected) {
            "$archive contents differ. Missing: ${expected - actual}. Unexpected: ${actual - expected}"
        }
        return checkNotNull(manifest)
    }

    private fun checkInstalledFile(source: File, installed: File) {
        check(Files.mismatch(source.toPath(), installed.toPath()) == -1L) {
            "Installed $installed differs from $source"
        }
    }

    private fun command(directory: File, environment: Map<String, String>, output: File, vararg args: String) {
        val process = ProcessBuilder(args.toList()).directory(directory).apply {
            environment().keys.removeIf { it.startsWith("npm_config_", ignoreCase = true) }
            environment().putAll(environment)
            redirectOutput(output)
            redirectError(File(output.path + ".stderr"))
        }.start()
        try {
            check(process.waitFor(120, TimeUnit.SECONDS)) { "Package verification command exceeded its watchdog: ${args.first()}" }
            check(process.exitValue() == 0) { "Package verification command failed; see $output and ${output.path}.stderr" }
        } finally {
            stopOwnedProcess(process)
        }
    }

    private fun metadata(directory: File) = Json.parseToJsonElement(directory.resolve("package.json").readText()).jsonObject

    private fun JsonObject.string(name: String) = getValue(name).jsonPrimitive.content
}
