# Development

Build and test factorio-mcp on Linux x64 or Windows x64. For an installed client, use the
[README](README.md). For arguments and results, see the [tool reference](tools.md).

| Task | Start here |
|---|---|
| Build from source | [Prerequisites and commands](#build) |
| Run checks without Factorio | [Tests](#tests) |
| Verify a local installation or game session | [Manual tests for agents](#manual-tests-for-agents) |
| Check a package locally | [Local npm verification](#local-npm-verification) |
| Change an implementation | [Source map](#source-map) |
| Publish a version | [Release guide](docs/releasing.md) |

## Build

Use the Gradle wrapper with a compatible JDK (CI uses JDK 25), CMake 3.24+ and Ninja on `PATH`.
Gradle downloads Kotlin/Native with its compiler, assembler and linker. A normal build needs
neither a game installation nor Node.js.

### Linux

Install C/C++ development headers, standard libraries, pkg-config and the development packages for
libpng and libjpeg-turbo. On Debian or Ubuntu with the C/C++ build prerequisites installed, run

```bash
sudo apt install libpng-dev libturbojpeg0-dev pkg-config
./gradlew build
```

### Windows

Install Visual Studio Build Tools with the MSVC C++ build components and Windows SDK. The Visual
Studio IDE is optional. To match CI, select the MSVC v143 x64/x86 tools (14.44) and Windows SDK
10.0.26100.0. The MSVC standard library headers must support the Clang version bundled with
Kotlin/Native.

Set these keys in ignored `local.properties` using absolute paths with forward slashes and
semicolons between directories. Each file value overrides its environment variable. The native
build passes the configured paths to the build subprocess.

| Configuration key | Environment variable fallback |
|-------------------|-------------------------------|
| `windows.native.includeDirectories` | `FACTORIO_MCP_WINDOWS_NATIVE_INCLUDE_DIRECTORIES` |
| `windows.native.libraryDirectories` | `FACTORIO_MCP_WINDOWS_NATIVE_LIBRARY_DIRECTORIES` |
| `windows.native.toolDirectories` | `FACTORIO_MCP_WINDOWS_NATIVE_TOOL_DIRECTORIES` |

Include the MSVC headers and Windows SDK shared, UCRT and UM headers. Supply x64 library paths for
MSVC, UCRT and UM. Set `toolDirectories` if the MSVC or SDK executables are missing from `PATH`.
The [Windows CI setup](.github/workflows/build.yml) shows how to take include and library paths
from an initialized developer shell. Gradle reads the project-specific keys above.

```powershell
.\gradlew.bat build
```

### Commands and outputs

Run commands from the repository root. Replace `./gradlew` with `.\gradlew.bat` in PowerShell.
Use the same checkout for Windows and WSL, running one host at a time.

| Gradle task | Purpose |
|---|---|
| `assemble` | Build binaries without executing tests. |
| `build` | Assemble and run `check`. |
| `check` | Run automated checks and build their dependencies. |
| `clean build` | Rebuild and verify from a clean output directory. |
| `linuxX64Test` or `mingwX64Test` | Run the host Kotlin suite and its prerequisites. |
| `linkReleaseExecutableLinuxX64` or `linkReleaseExecutableMingwX64` | Build one release executable. Substitute `Debug` for the debug variant. |

Find the pair for the host under `build/bin/<target>/debugExecutable/` or
`build/bin/<target>/releaseExecutable/`. Keep both files together.

| Host | Target | Executable | Resident library |
|---|---|---|---|
| Linux x64 | `linuxX64` | `factorio-mcp.kexe` | `libfactorio_mcp_resident.so` |
| Windows x64 | `mingwX64` | `factorio-mcp.exe` | `factorio_bridge.dll` |

Stop MCP before replacing its executable. Close Factorio before replacing a loaded resident.
Restart Factorio after updating or moving MCP. Documentation and test changes alone can reuse
a running client. The build never stops either process.

## Tests

### Unit tests on developer hosts and CI

Run `./gradlew check` or `.\gradlew.bat check`. The host Kotlin suite builds its native dependencies
and exercises request handling with a temporary CIO endpoint on loopback. It verifies detached
requests for every tool. The stdio check launches an owned executable and checks invalid options,
initialization, tool listing, detached status and clean shutdown on EOF.

`check` also runs the CTest fixtures and checks test package boundaries. Inspect the Gradle reports
in `build/reports/tests/` and CTest logs under `build/native-tests/`. Investigate unexpected skips,
empty suites and failures. The [CI workflow](.github/workflows/ci.yml) runs `build` and the host's
[offline npm verification](#local-npm-verification). The test artifact includes the generated
manual inventory and stdio transcript.

### Where to add a test

| Prerequisites | Location | Execution |
|---|---|---|
| Only the build environment, including dependencies the test creates itself | `commonTest`, `nativeTest` or the platform test source set | Default Kotlin suite or CMake/CTest fixtures |
| Installed Factorio executable, PDB or runtime API | `com.hiczp.factorio.mcp.offline` | Manual file checks, no running game |
| External endpoint, live client, specific world or operator action | `com.hiczp.factorio.mcp.acceptance` | Manual phases with an explicit PID or endpoint as required |

Self-contained tests can generate metadata, start a disposable server or own a subprocess. Test
supported variations and unsafe counterexamples. Keep fixture assertions enabled in optimized builds.

Gradle excludes both external packages even when game variables are set. It runs `--ktest_list_tests`
on the compiled host binary to inventory the entire offline package and check that every live method
has exactly one [phase assignment](src/nativeTest/manual-tests.txt) for that host. Update the phase
instructions when adding a live method. The inventory appears in `build/reports/manual-tests/<target>.txt`.

### Manual tests for agents

Run `build` first. Use a separate run directory per host. The manual procedures are text-only.
Generate disposable worlds from the [scenario sources](src/nativeTest/resources). Do not reuse
a recorded game, screenshot or prior run as a prerequisite.

1. [Prepare a run](docs/testing/prepare.md) to verify installed files, create the shell helpers,
   protect saves and configure the client. Read the startup checks before launching Factorio.
2. [Run the live phases](docs/testing/run.md) in order. The guide distinguishes stock multiplayer,
   single player, native windows, rendering, process lifecycle and the optional mod session.
3. For exploratory calls use the [HTTP examples](docs/testing/http.md). Finish with
   [cleanup and reporting](docs/testing/run.md#cleanup-and-reporting), including after a failure.

## Local npm verification

Install Node.js 24+ with npm. Use the task for the host whose release binaries you want to test.

```bash
./gradlew verifyNpmLinuxX64Package
```

```powershell
.\gradlew.bat verifyNpmMingwX64Package
```

The verification task consumes the publishing plugin's final tarballs. It checks their manifests,
platform declarations, exact file lists and archive permissions, then installs both with
`npm install --offline --ignore-scripts` in a disposable consumer with empty npm configuration and
an isolated cache. It compares installed documents, images, binaries and libraries byte for byte,
checks Linux executable permissions and runs the installed launcher through the stdio checks.
The task needs no registry credentials and publishes nothing.

Find reports in `build/reports/npm/<target>/` and archives in `build/kotlinNativeNpmPublishing/tarballs/`.
Each host produces `main.tgz` and its own `linux_x64.tgz` or `mingw_x64.tgz`. Temporary consumers and caches
are removed at the end. To pack without installing, run `packKotlinNativeNpmMainPackage` with
`packKotlinNativeNpmLinuxX64Package` or `packKotlinNativeNpmMingwX64Package`. Use the individual platform
tasks because each native library and executable must be linked on its own host. For staging only,
replace the `pack` prefix with `generate`.

## Source map

| Change | Start here | Constraints |
|---|---|---|
| Tool registration, schemas and shared game reads | [commonMain](src/commonMain/kotlin/com/hiczp/factorio/mcp), especially `McpServer.kt` and the query parsers | [Observations and actions](docs/engineering/tools.md) |
| Attachment, task ownership and cancellation | `GameSession.kt`, `InputTaskOwner.kt` and the platform `ResidentConnection.kt` files | [Process and resident lifetime](docs/engineering/native.md) |
| Native entry discovery and adapters | [Linux](src/linuxX64Main) and [Windows](src/mingwX64Main) | [Metadata and ABI checks](docs/engineering/native.md#metadata-and-abi) |
| Shared input execution and fixtures | [Native sources](src/nativeMain/native) and [native tests](src/nativeTest/native) | [Input and UI dispatch](docs/engineering/tools.md#input-and-ui-dispatch) |
| Build tasks, toolchains and packaging | [Gradle build](build.gradle.kts) and [build logic](buildSrc/src/main/kotlin/com/hiczp/factorio/mcp/buildlogic) | [Architecture and build rules](docs/engineering/architecture.md) |
