import com.hiczp.factorio.mcp.buildlogic.*
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.MetadataDependencyTransformationTask
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink
import org.jetbrains.kotlin.gradle.utils.NativeCompilerDownloader
import org.jetbrains.kotlin.konan.target.HostManager
import java.nio.file.Files

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinNativeNpmPublishing)
}

group = "com.hiczp"

version = ProjectInfo.VERSION

// The generated library indexes contain absolute paths and are shared by Windows and WSL.
tasks.withType<MetadataDependencyTransformationTask>().configureEach {
    inputs.property("factorioMcpMetadataProjectPath", layout.projectDirectory.asFile.absolutePath)
}

tasks.register<PrintVersion>("printVersion") {
    group = "help"
    description = "Prints the project version; use --quiet for machine-readable output."
    releaseVersion.set(project.version.toString())
}

val generateBuildVersion = tasks.register<GenerateBuildVersion>("generateBuildVersion") {
    group = "build"
    description = "Generates the runtime version type with KotlinPoet."
    releaseVersion.set(project.version.toString())
    outputDirectory.set(layout.buildDirectory.dir("generated/build-version/kotlin"))
}

val kotlinNativeHome =
    providers
        .gradleProperty("kotlin.native.home")
        .getOrElse(NativeCompilerDownloader(project).compilerDirectory.absolutePath)
val konanData =
    providers
        .gradleProperty("konan.data.dir")
        .orElse(providers.environmentVariable("KONAN_DATA_DIR"))
        .orElse(providers.systemProperty("user.home").map { "$it/.konan" })

fun KotlinNativeTarget.registerHostChecks() {
    val hostTarget = name
    val suffix = name.replaceFirstChar { it.uppercaseChar() }
    val debug = binaries.getExecutable(NativeBuildType.DEBUG)
    val smoke = tasks.register<TestMcpExecutable>("test${suffix}Stdio") {
        group = "verification"
        description = "Checks startup, stdio requests and EOF on the local $hostTarget executable."
        dependsOn(debug.linkTaskProvider)
        executable.fileProvider(debug.linkTaskProvider.flatMap { it.outputFile })
        releaseVersion.set(project.version.toString())
    }
    val tests = binaries.getTest(NativeBuildType.DEBUG)
    val manual = tasks.register<PrepareManualTests>("prepare${suffix}ManualTests") {
        group = "verification"
        description = "Checks the manual test plan against $hostTarget without running game tests."
        targetName.set(hostTarget)
        dependsOn(tests.linkTaskProvider)
        testExecutable.fileProvider(tests.linkTaskProvider.flatMap { it.outputFile })
        plan.set(layout.projectDirectory.file("src/nativeTest/manual-tests.txt"))
        inventory.set(layout.buildDirectory.file("reports/manual-tests/$hostTarget.txt"))
    }
    tasks.named<KotlinNativeTest>("${hostTarget}Test") {
        dependsOn(smoke, manual)
        filter.excludeTestsMatching("com.hiczp.factorio.mcp.acceptance.*")
        filter.excludeTestsMatching("com.hiczp.factorio.mcp.offline.*")
    }
}

fun KotlinNativeTarget.registerNpmVerification(residentName: String, npmPlatform: String, npmCommand: String) {
    val release = binaries.getExecutable(NativeBuildType.RELEASE)
    val targetName = name
    val taskSuffix = name.replaceFirstChar { it.uppercaseChar() }
    tasks.register<VerifyNpmPackage>("verifyNpm${taskSuffix}Package") {
        group = "verification"
        description = "Packs, installs offline and verifies the $targetName npm runtime without publishing."
        dependsOn("generateKotlinNativeNpmMainPackage", "generateKotlinNativeNpm${taskSuffix}Package")
        mainPackageDirectory.set(layout.buildDirectory.dir("kotlinNativeNpmPublishing/main"))
        toolReferenceDirectory.set(layout.projectDirectory.dir("docs/tools"))
        platformPackageDirectory.set(layout.buildDirectory.dir("kotlinNativeNpmPublishing/platforms/${konanTarget.name}"))
        releasePlatforms.set(layout.projectDirectory.file(".github/release-platforms.json"))
        executableFile.fileProvider(release.linkTaskProvider.flatMap { it.outputFile })
        residentFile.fileProvider(release.linkTaskProvider.flatMap { it.outputFile }.map { it.parentFile.resolve(residentName) })
        packageName.set("@czp3009/factorio-mcp")
        releaseVersion.set(project.version.toString())
        this.npmPlatform.set(npmPlatform)
        npmExecutable.set(npmCommand)
        reportDirectory.set(layout.buildDirectory.dir("reports/npm/$targetName"))
    }
}

kotlin {
    linuxX64 {
        val mainDirectory = "src/${compilations.getByName("main").defaultSourceSet.name}"
        val testDirectory = "src/${compilations.getByName("test").defaultSourceSet.name}"
        compilations.getByName("main").cinterops.create("png") {
            definitionFile.set(layout.projectDirectory.file("$mainDirectory/cinterop/png.def"))
            includeDirs("$mainDirectory/cinterop/libpng")
        }
        compilations.getByName("main").cinterops.create("jpeg") {
            definitionFile.set(layout.projectDirectory.file("$mainDirectory/cinterop/jpeg.def"))
            includeDirs("$mainDirectory/cinterop/libjpeg-turbo")
        }
        val interop = compilations.getByName("main").cinterops.create("linux") {
            definitionFile.set(layout.projectDirectory.file("$mainDirectory/cinterop/linux.def"))
            includeDirs("$mainDirectory/native")
        }
        compilations.getByName("test").cinterops.create("fixture") {
            definitionFile.set(layout.projectDirectory.file("$testDirectory/cinterop/fixture.def"))
            includeDirs("$testDirectory/native")
        }
        binaries.executable { entryPoint = "com.hiczp.factorio.mcp.main" }
        if (HostManager.host == konanTarget) {
            // Kotlin/Native's sysroot does not search the host's system library directories.
            val pngLibraryDirectory = providers.exec {
                commandLine("pkg-config", "--variable=libdir", "libpng")
            }.standardOutput.asText.map { it.trim() }
            binaries.configureEach {
                linkTaskProvider.configure {
                    toolOptions.freeCompilerArgs.addAll(
                        pngLibraryDirectory.map {
                            // Distribution codecs may require newer glibc symbols than the bundled sysroot.
                            // Resolve their indirect dependencies with the host loader; application symbols
                            // are still checked by the linker.
                            listOf("-linker-option", "-L$it", "-linker-option", "--allow-shlib-undefined")
                        }
                    )
                }
            }
            registerHostChecks()
            registerNpmVerification("libfactorio_mcp_resident.so", "linux-x64", "npm")
            val taskSuffix = name.replaceFirstChar { it.uppercaseChar() }
            val outputScope = "${HostManager.host.name}/$name"
            fun LinuxNativeBuild.configureToolchain() {
                inputs.dir("src/nativeMain/native")
                dependsOn(interop.interopProcessingTaskName)
                nativeHome.set(kotlinNativeHome)
                konanDataDirectory.set(konanData)
            }

            val nativeBuild = tasks.register<LinuxNativeBuild>("build${taskSuffix}Native") {
                configureToolchain()
                sourceDirectory.set(layout.projectDirectory.dir("$mainDirectory/native"))
                outputDirectory.set(layout.buildDirectory.dir("native/$outputScope"))
            }
            val nativeFixtures = tasks.register<LinuxNativeBuild>("build${taskSuffix}NativeFixtures") {
                configureToolchain()
                sourceDirectory.set(layout.projectDirectory.dir("$testDirectory/native"))
                inputs.dir("$mainDirectory/native")
                inputs.dir("src/nativeTest/lua")
                inputs.dir("src/nativeTest/native")
                outputDirectory.set(layout.buildDirectory.dir("native-tests/$outputScope"))
            }
            tasks.named<KotlinNativeTest>("${name}Test") {
                dependsOn(nativeFixtures)
                inputs.files(nativeFixtures.flatMap { it.outputDirectory }.map { directory ->
                    directory.asFileTree.matching {
                        include("*fixture*", "resident/*.so")
                    }
                }).withPropertyName("nativeFixtures").withPathSensitivity(PathSensitivity.RELATIVE)
                environment(
                    "FACTORIO_MCP_TEST_NATIVE",
                    nativeFixtures.get().outputDirectory.get().asFile.absolutePath,
                    true
                )
                val luaFixture = nativeFixtures.flatMap { it.outputDirectory.file("lua/libquery_lua_fixture.so") }
                inputs.file(luaFixture)
                environment("FACTORIO_MCP_TEST_LUA_LIBRARY", luaFixture.get().asFile.absolutePath, true)
            }
            binaries.configureEach {
                linkTaskProvider.configure {
                    dependsOn(nativeBuild)
                    val sourceLibrary = nativeBuild.flatMap { it.outputDirectory.file("libfactorio_mcp_resident.so") }
                    val runtime = outputFile.map { it.parentFile.resolve("libfactorio_mcp_resident.so") }
                    inputs.file(sourceLibrary)
                    outputs.file(runtime)
                    doLast {
                        val source = sourceLibrary.get().asFile
                        val destination = runtime.get()
                        if (!destination.exists() || Files.mismatch(source.toPath(), destination.toPath()) != -1L)
                            source.copyTo(destination, overwrite = true)
                    }
                }
            }
            val nativeTest = tasks.register<Exec>("test${taskSuffix}Native") {
                dependsOn(nativeFixtures)
                commandLine(
                    "ctest", "--test-dir", nativeFixtures.get().outputDirectory.get().asFile,
                    "--output-on-failure", "--no-tests=error"
                )
            }
            tasks.named("check") { dependsOn(nativeTest) }
        }
    }
    mingwX64 {
        val mainDirectory = "src/${compilations.getByName("main").defaultSourceSet.name}"
        val testDirectory = "src/${compilations.getByName("test").defaultSourceSet.name}"
        compilations.getByName("main").cinterops.create("image") {
            definitionFile.set(layout.projectDirectory.file("$mainDirectory/cinterop/image.def"))
        }
        compilations.getByName("main").cinterops.create("bridge") {
            definitionFile.set(layout.projectDirectory.file("$mainDirectory/cinterop/bridge.def"))
            includeDirs("$mainDirectory/native")
        }
        binaries.executable { entryPoint = "com.hiczp.factorio.mcp.main" }

        // These adapters execute host tools and require the Windows SDK.
        if (HostManager.host == konanTarget) {
            registerHostChecks()
            registerNpmVerification("factorio_bridge.dll", "win32-x64", "npm.cmd")
            val taskSuffix = name.replaceFirstChar { it.uppercaseChar() }
            val outputScope = "${HostManager.host.name}/$name"
            val interop = compilations.getByName("main").cinterops.getByName("bridge")

            fun WindowsNativeBuild.configureToolchain() {
                inputs.dir("src/nativeMain/native")
                dependsOn(interop.interopProcessingTaskName)
                nativeHome.set(kotlinNativeHome)
                konanDataDirectory.set(konanData)
                toolchainFile.set(
                    layout.projectDirectory.file("$mainDirectory/native/cmake/KonanWindows.cmake")
                )
                localConfiguration.set(
                    layout.projectDirectory.file("local.properties").takeIf { it.asFile.exists() }
                )
            }

            val nativeBuild =
                tasks.register<WindowsNativeBuild>("build${taskSuffix}Native") {
                    configureToolchain()
                    sourceDirectory.set(layout.projectDirectory.dir("$mainDirectory/native"))
                    outputDirectory.set(layout.buildDirectory.dir("native/$outputScope"))
                }
            val nativeFixtures =
                tasks.register<WindowsNativeBuild>("build${taskSuffix}NativeFixtures") {
                    configureToolchain()
                    sourceDirectory.set(layout.projectDirectory.dir("$testDirectory/native"))
                    inputs.dir("src/nativeTest/lua")
                    inputs.dir("src/nativeTest/native")
                    inputs.dir("$mainDirectory/native")
                    outputDirectory.set(layout.buildDirectory.dir("native-tests/$outputScope"))
                }

            tasks.named<KotlinNativeTest>("${name}Test") {
                dependsOn(nativeFixtures)
                val luaFixture =
                    nativeFixtures.flatMap { it.outputDirectory.file("lua/query_lua_fixture.dll") }
                inputs.file(luaFixture)
                environment("FACTORIO_MCP_TEST_LUA_LIBRARY", luaFixture.get().asFile.absolutePath, true)
            }
            binaries.configureEach {
                linkTaskProvider.configure {
                    dependsOn(nativeBuild)
                    val runtime = outputFile.map { it.parentFile.resolve("factorio_bridge.dll") }
                    val sourceDll =
                        nativeBuild.get().outputDirectory.file("factorio_bridge.dll").get().asFile
                    outputs.file(runtime)
                    inputs.file(sourceDll)
                    doLast {
                        val destination = runtime.get()
                        if (
                            !destination.exists() ||
                            Files.mismatch(sourceDll.toPath(), destination.toPath()) != -1L
                        )
                            sourceDll.copyTo(destination, overwrite = true)
                    }
                }
            }

            val nativeTest =
                tasks.register<Exec>("test${taskSuffix}Native") {
                    dependsOn(nativeFixtures)
                    commandLine(
                        "ctest",
                        "--test-dir",
                        nativeFixtures.get().outputDirectory.get().asFile,
                        "--output-on-failure",
                        "--no-tests=error",
                    )
                }
            tasks.named("check") { dependsOn(nativeTest) }
        }
    }
    sourceSets {
        commonMain { kotlin.srcDir(generateBuildVersion.flatMap { it.outputDirectory }) }
        commonMain.dependencies {
            implementation(libs.mcp.server)
            implementation(libs.ktor.server.cio)
            implementation(libs.serialization.json)
            implementation(libs.io.core)
            implementation(libs.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.cio)
        }
    }
}

val checkTestPackageBoundaries =
    tasks.register<CheckTestPackageBoundaries>("checkTestPackageBoundaries") {
        group = "verification"
        description = "Rejects external-game test markers outside the excluded test packages."
        sources.from(
            kotlin.sourceSets
                .filter { it.name.endsWith("Test") }
                .map { it.kotlin },
        )
        excludedPackages.addAll(
            "com.hiczp.factorio.mcp.acceptance",
            "com.hiczp.factorio.mcp.offline",
        )
        fixtureVariables.addAll("FACTORIO_MCP_TEST_NATIVE", "FACTORIO_MCP_TEST_LUA_LIBRARY")
    }
tasks.named("check") { dependsOn(checkTestPackageBoundaries) }

kotlinNativeNpmPublishing {
    packageName.set("@czp3009/factorio-mcp")
    description.set("MCP server for observing and interacting with a running Factorio client.")
    repository.set("https://github.com/czp3009/factorio-mcp")
    homepage.set("https://github.com/czp3009/factorio-mcp")
    keywords.addAll("factorio", "mcp", "kotlin-native")
    access.set("public")
    registry.set(providers.gradleProperty("npmRegistry"))
    otp.set(providers.gradleProperty("npmOtp"))
    stage {
        main {
            readme()
            copy(layout.projectDirectory.file("README-zh-cn.md"))
            copy(layout.projectDirectory.file("tools.md"))
            copy(layout.projectDirectory.dir("docs/tools"), "docs/tools")
            copy(layout.projectDirectory.dir("images"))
        }
        platforms {
            linuxX64 {
                val release = kotlin.targets.getByName<KotlinNativeTarget>("linuxX64")
                    .binaries.getExecutable(NativeBuildType.RELEASE)
                copy(
                    release.linkTaskProvider.flatMap { it.outputFile }
                    .map { it.parentFile.resolve("libfactorio_mcp_resident.so") },
                    "bin/libfactorio_mcp_resident.so"
                )
            }
            mingwX64 {
                val release =
                    kotlin.targets.getByName<KotlinNativeTarget>("mingwX64")
                        .binaries.getExecutable(NativeBuildType.RELEASE)
                copy(
                    release.linkTaskProvider
                        .flatMap { it.outputFile }
                        .map { it.parentFile.resolve("factorio_bridge.dll") },
                    "bin/factorio_bridge.dll",
                )
            }
        }
    }
}

// Compilation remains available for metadata and IDE use; only final linking is host-specific.
tasks.withType<KotlinNativeLink>().configureEach {
    if (binary.target.konanTarget != HostManager.host) {
        onlyIf("the binary target matches the current host") { false }
    }
}
