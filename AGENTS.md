# Instructions for repository agents

These instructions apply throughout the checkout. The engineering rules linked below are part of
these instructions. Read every section relevant to your change before editing its implementation.

## Working agreement

- Work without subagents unless the user explicitly re-enables them.
- Speak to the user in their preferred language. Write documentation, comments and docstrings in
  English except for requested translations. Use ASCII punctuation and symbols when writing Chinese.
- Work in this checkout directly on Windows and WSL. Never copy project sources to a second
  development directory. Run Windows and Linux builds and tests sequentially.
- When the user repeats or emphasizes a lasting convention, refine the relevant rule here or in the
  linked engineering rules. Keep one authoritative statement of each rule.
- Keep product, executable base name, server name and diagnostic prefix consistent as `factorio-mcp`.
- Keep original research and useful negative findings. Store experiments, unverified designs,
  measurements, run evidence and gaps under ignored `temp/`. Index historical evidence with its
  original scope. Remove empty source directories left by changes.

## Before changing code

| Area | Required guidance |
|---|---|
| Targets, source sets, platform ports, dependency choices, build logic, versions or packaging | [Architecture and build rules](docs/engineering/architecture.md) |
| Any tool, Lua access, selectors, data projection, input, UI dispatch or synchronization | [Tool implementation](docs/engineering/tools.md) |
| Process discovery, attachment, symbols, ABI, hooks, cancellation, resident lifetime or IPC | [Process boundaries and resident lifetime](docs/engineering/native.md) |
| Test classification, fixtures or acceptance | [Tests](development.md#tests) and [verification rules](#verification) |
| Running Factorio or a local test server | [Live testing safeguards](#live-testing-safeguards), [preparation](docs/testing/prepare.md) and [live procedures](docs/testing/run.md) |

- Support only the latest stable game API. Remove older-game branches and obsolete schemas,
  implementations and tests. Do not restore the old gameplay-specific catalog.
- Keep one portable contract on Linux x64 and Windows x64. Implement every tool on both. Before
  porting or revising behavior on another platform, inspect the validated Windows paths, execution
  phases, results and cleanup. Require concrete evidence for changes to that behavior. Update the
  shared contract, both implementations, tests, server instructions and documentation together.
- Keep portable logic in Kotlin/Native `commonMain`. Prefer documented game Lua APIs and shared readers.
  Keep platform-specific work in its source set. Verify native symbol identity, ABI, layout, ownership
  and safe points. Never encode game offsets, address lists, version allowlists or instruction fingerprints.
- Product code attaches to a running client. It must never manage Factorio's process lifecycle, simulate
  OS input, require focus, execute console commands, use RCON, require admin rights or apply
  unsynchronized world changes. Do not add tool timeouts or replay uncertain mutations.
- Use typed native data and serialize in `commonMain`. Never concatenate JSON in Kotlin or C/C++.
  Use format-specific encoders, one literal for a single line and raw literals for multiline text.
  Prefer imports, including aliases where useful. Use conventional Kotlin and C++ formatting. Separate
  functions with blank lines, place annotations on their own lines and put each statement on its own line.

## Documentation ownership

| Reader | Authoritative location |
|---|---|
| Players installing and using MCP | [README](README.md) and [Simplified Chinese README](README-zh-cn.md) |
| Agents operating the game and integration authors | [Tool reference](tools.md) and [topic pages](docs/tools) |
| Contributors building or testing | [Development](development.md) and [manual procedures](docs/testing/prepare.md) |
| Maintainers publishing a version | [Releasing](docs/releasing.md) |
| Agents modifying this repository | This file and the [engineering rules](docs/engineering) |

- Write for the reader's next task. Link to the authoritative explanation across topics. Keep internal
  mechanisms, implementation progress, platform verification status and unverified plans out of user guides.
- Name translated READMEs `README-{language}.md`. Keep requirements, setup, examples, tool coverage
  and practical limits aligned. Explain user actions only. Do not ask users to prepare bundled debug
  or API files. Diagnose missing or incompatible files at runtime.
- Present supported platforms as peers. Show Linux paths and shell examples first, then Windows or
  PowerShell differences. Show platform-independent examples once. Mention tested Factorio versions
  briefly only in the READMEs. Do not describe the project as targeting a specific game version.
- Keep detailed arguments and results in the tool reference. Keep agent operating guidance there and
  in the MCP server instructions. Align `tools/list` with implemented behavior. Keep descriptions short,
  with parameter constraints in schemas. Prefer structured observations and direct widget actions.
  Reserve screenshots for missing visuals, verification or requested images.
- When moving a page, update incoming links and check npm contents if the page ships to users.

## Verification

- Put self-contained checks in the default Kotlin/Gradle or CMake/CTest suites. Create and dispose
  of local test dependencies automatically. Retain assertions in optimized builds. Do not restore
  a Python test runner. Keep a stdio smoke check on each host.
- Classify by prerequisites, even when an agent performs every step. Keep installed-file checks in
  `com.hiczp.factorio.mcp.offline` and live checks in `com.hiczp.factorio.mcp.acceptance`. Exclude
  both by package from ordinary Gradle tests. Keep external-game variables out of other test
  packages. Environment settings must never opt Gradle into a game session.
- Assign every live method to a phase in [manual-tests.txt](src/nativeTest/manual-tests.txt).
  Verify the assignments against the compiled host inventory without executing external cases.
  Keep [preparation](docs/testing/prepare.md), [execution](docs/testing/run.md) and
  [HTTP examples](docs/testing/http.md) aligned. Describe materials, setup, expected observations,
  recovery and cleanup in text. Generate disposable worlds with the installed game and scenario
  sources. Never require committed binary saves, recordings or game artifacts.
- Before claiming platform support, verify local builds, unit and native checks, installed npm packages,
  real-game acceptance and the documented contract. Maintain build, test and release workflows for
  each supported platform. Distinguish local verification from an actual CI run. Report unit,
  fixture, file, live, multiplayer and optional mod evidence separately. State unverified cases.

## Live testing safeguards

- Real-game tests require explicit selection of the target PID and endpoint when applicable.
  Check both systems before launching anything. Use at most one graphical client and one isolated
  local server across Windows and WSL. Never test remote servers.
- Reuse the existing Steam session. Do not start or manage Steam. Launch graphical Factorio without
  arguments and open worlds through the game UI. Reuse a prepared game for test or documentation
  changes. Restart after changing the MCP build or resident, or for startup and exit checks.
  Never terminate an externally managed client or endpoint from a fixture.
- Never force focus or inspect the desktop without explicit testing permission. Use the official
  SDK's Streamable HTTP endpoint for acceptance and curl for exploration. Use live selectors for UI
  actions, current widget bounds for gesture tests and projected world coordinates for world actions.
  Never use fixed screen pixels or viewport fractions.
- Never overwrite user saves or rotating autosaves. Use isolated data or back up shared files,
  disable client autosaves before launch and restore settings after exit. Use fresh scenarios,
  disposable copies or new dedicated in-game saves. Prefer peaceful worlds without enemy bases when
  combat is irrelevant. Keep other test materials and logs in `temp/`.
- Use only stock Factorio, official DLC and project fixtures for the standard suite. Verify active
  mods in the main-menu Mods screen and retain startup logs. Run Factory Planner and other third-party
  workflows separately. Verify authoritative local-server effects and later full CRC progress for
  writes and potentially stateful reads. Tool dispatch alone cannot demonstrate those effects.
