# Architecture and build rules

[Source map](../../development.md#source-map) / [Repository instructions](../../AGENTS.md)

These constraints apply when changing shared contracts, adding a platform adapter or modifying the build.
See [Development](../../development.md) for commands, configuration and output paths.

## Platform boundaries

- Preserve the default Kotlin Multiplatform source-set layout. Put portable tool definitions, lifecycle,
  cancellation, task models, serialization and UI projection in `commonMain`.
- Linux x64 (`linuxX64`) and Windows x64 (`mingwX64`) are implemented. Reserve macOS ARM64
  (`macosArm64`) for future work. Do not expand the architecture matrix beyond these targets.
- Put process discovery, developer debug information, injection and platform IPC in the corresponding platform Kotlin
  source set. Use C/C++ only for necessary resident hooks, atomic wire helpers and game C++ ABI adapters.
- Let platform source sets identify the operating system. Prefer role-based names for equivalent platform classes and
  variables. Keep OS, file-format or ABI names where they distinguish the actual responsibility or mechanism.
- Runtime injection must not depend on Frida, Python, LLVM utilities or an additional hooking library installed by
  users.

## Shared behavior

- Keep one portable MCP tool contract, including schemas and result semantics. Every supported platform must
  implement every tool. Platform-specific omissions or incompatible argument schemas are not a completed port.
  Treat missing metadata and different native layouts as engineering work to resolve, not grounds for dropping
  existing functionality. Report a platform capability as impossible only with evidence of a fundamental limitation.
  Use insights from any platform's game implementation to reassess tool abstractions, parameters, schemas and
  results. When research suggests a better design, improve the shared contract and update all implementations,
  tests and documentation together. Reuse the existing common game Lua readers and validated Windows behavior.
  Keep only native entry/layout/ABI differences in the platform adapter.
- Before implementing or revising any tool on another platform, inspect the previously validated Windows
  implementation as the behavioral reference, including call paths, execution phases, cleanup and result semantics.
  Adapt platform ABI and layout differences without independently redesigning established behavior. Change the
  reference logic only when concrete evidence justifies it, and apply the improvement consistently across platforms.
  Extracting shared code is a separate refactoring concern. It does not itself justify changing implementation logic.

## Dependencies and transport

- Prefer Kotlin standard libraries and kotlinx-io, kotlinx-serialization-json and kotlinx-coroutines. Do not add
  expect/actual wrappers for APIs already provided by portable libraries.
- Use CIO for HTTP servers on every platform. HTTP clients currently exist only in tests against HTTP endpoints.
  Use CIO for those clients in commonTest. If product clients or HTTPS are introduced, use Curl consistently across
  platforms instead of selecting a different client engine per platform.

The installed launcher and native executable must expose the same
[tool contract](../../tools.md) over stdio and Streamable HTTP.

## Target registration

- Prefer default KMP target registration, source sets, directory layouts and task wiring. Keep implemented targets
  registered on every host, but link native binaries only when the target OS and architecture match the host.
  Retain normal compilation and default host checks for tests. Keep npm packaging separate from ordinary builds.
  Do not alter target declarations or npm task dependencies merely to suppress foreign linking.
  Configure platforms through the standard named target/source-set blocks, such as `mingwX64` and `linuxX64`, and
  preserve the default source-set hierarchy rather than adding manual hierarchy edges or replacement source roots.
- Keep native compilation/linking in CMake and reusable Gradle logic in `buildSrc`. Scope platform tasks and native
  output directories by host and target. Never attach Windows dependencies to common or other platform compilations.
  Register platform build/test adapters within their target configuration, and connect host-only tooling only on
  supported hosts. A skipped task still has dependencies. Do not use `onlyIf` as a substitute for isolating its task
  graph. Keep platform cinterop definitions with that platform's sources and select them explicitly. Derive task names
  and output scopes from the configured target. Shared configuration must not assume DLLs, MSVC, WinHTTP or x64.
  Do not register unimplemented targets or add placeholder platform code just to advertise future support.

## Native builds

- Reuse Kotlin/Native's bundled compiler, assembler and linker. The Windows resident requires an
  MSVC-compatible C++ ABI and standard-library headers. Do not require the Visual Studio IDE.
- Each native artifact has one build-system owner. Declare inputs, dependencies and outputs. Do not create custom
  distribution or executable-renaming tasks. Do not overwrite an unchanged resident library while it is mapped by
  Factorio.
- Treat project files and build outputs as exclusively owned by this project. Do not assume the user is running a
  particular build variant or add build/test workarounds to preserve externally occupied outputs. Tests should declare
  dependencies on the project artifacts they need and obtain their paths from the build model.

The Gradle adapters in `buildSrc` invoke CMake for products and fixtures separately. Scope their outputs
under `build/native/` and `build/native-tests/` by host and target. Host tasks include
`buildLinuxX64Native`, `buildLinuxX64NativeFixtures` and `testLinuxX64Native`, with corresponding
`MingwX64` tasks on Windows. Keep `WindowsNativeBuild`, `KonanWindows.cmake` and Windows SDK settings
specific to that adapter. Ninja tracks compiler-discovered dependencies, including external SDK headers.
Use a fresh native build directory after changing compiler or SDK installations.

## Toolchain configuration

- Name local toolchain settings by operating system and concrete purpose. Avoid shared `native.*` keys.
- Prefix project-owned environment variables and other global configuration with `FACTORIO_MCP` and name their
  platform and purpose consistently with the corresponding configuration keys. Never use broad ambient names such
  as `INCLUDE` or `LIB` as project configuration fallbacks. Standard OS/toolchain variables belong only to their
  documented external interfaces. Keep any translation into them scoped to the relevant subprocess.

The Linux encoder dynamically links libpng and TurboJPEG. The Windows encoder uses Windows Imaging Component.
Both use shared area resampling before encoding. Keep the upstream header and license notes beside the
[libpng](../../src/linuxX64Main/cinterop/libpng/README.txt) and
[libjpeg-turbo](../../src/linuxX64Main/cinterop/libjpeg-turbo/README.txt) bindings.

## Versioning and distribution

- Keep the project version in `ProjectInfo.VERSION` only. Use `latest` in installation examples and Gradle's
  `printVersion` task in automation. Do not duplicate the current release number in documentation or code.
  Dependency/protocol versions and historical test evidence retain their own explicit version identifiers.
- Reference third-party GitHub Actions by version tags, not commit hashes.
- The launcher carries the two READMEs, their images, `tools.md` and the Markdown pages in
  [docs/tools](../tools). Keep contributor and test material outside that directory. Verify the
  [local packages](../../development.md#local-npm-verification) on both hosts when changing this boundary.
- Keep [publication instructions](../releasing.md) aligned with the enabled platform matrix.
