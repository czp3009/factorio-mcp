# Prepare a manual test run

[Development](../../development.md#manual-tests-for-agents) / Preparation / [Live procedures](run.md) / [HTTP requests](http.md)

Use this guide once per host. Start from the [build instructions](../../development.md#build) and
run `build`. To check installed files only, stop after [Installed files](#installed-files).
For a live run, read [Startup and main menu](run.md#startup-and-main-menu) **before launching the game**.
The startup rejection check needs the initial loading window. Keep the [cleanup steps](run.md#cleanup-and-reporting)
available even if setup fails.

Use a fresh Bash or PowerShell session in the checkout. Keep the same shell, including
the environment below, throughout the run. Replace example paths and PIDs with observed values. Keep raw
logs, requests, failures and retries under the new ignored run directory. Never require a previous save,
screenshot, recording, UI dump or captured response. Generate worlds from the installed game and the
[text scenarios](../../src/nativeTest/resources). Discover current names, selectors and coordinates anew.

## Select and verify a phase

The host inventory in `build/reports/manual-tests/<target>.txt` contains one phase and one
fully qualified method per line. The [phase assignments](../../src/nativeTest/manual-tests.txt)
cover live cases. The remaining methods come from the installed-file package.

The following helpers run the **built test executable** explicitly. They compare the exact successful
methods with the generated inventory, including multiplicity. An empty phase, failing process, skipped
case or partial run cannot count as a pass. To isolate a case, supply the fully qualified method from the
inventory as a second argument. For a split phase, reconcile all successful methods with the whole phase.

```bash
mkdir -p temp
run=$(mktemp -d "$PWD/temp/acceptance-XXXXXXXX")
test_binary="$PWD/build/bin/linuxX64/debugTest/test.kexe"
plan="$PWD/build/reports/manual-tests/linuxX64.txt"

run_manual_phase() {
    local phase=$1 method=${2-} log filter
    local -a methods
    mapfile -t methods < <(awk -v p="$phase" -v m="$method" '$1 == p && (!m || $2 == m) { print $2 }' "$plan")
    (( ${#methods[@]} > 0 )) || { echo "No methods for $phase $method" >&2; return 1; }
    filter=$(IFS=:; echo "${methods[*]}")
    log=$(mktemp "$run/$phase-XXXXXXXX") || return 1
    echo "$log"
    "$test_binary" "--ktest_filter=$filter" >"$log" 2>&1 || { tail -n 50 "$log"; return 1; }
    diff -u <(printf '%s\n' "${methods[@]}" | sort) \
        <(awk '/^\[ +OK +\]/ { print $4 }' "$log" | sort)
}
```

```powershell
$run = Join-Path $PWD ("temp\acceptance-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path $run | Out-Null
$testBinary = "$PWD\build\bin\mingwX64\debugTest\test.exe"
$plan = "$PWD\build\reports\manual-tests\mingwX64.txt"

function Invoke-ManualPhase([string]$Phase, [string]$Method) {
    $methods = @(Get-Content -LiteralPath $plan | ForEach-Object {
        $p, $m = $_ -split '\s+', 2
        if ($p -ceq $Phase -and (!$Method -or $m -ceq $Method)) { $m }
    })
    if (!$methods.Count) { throw "No methods for $Phase $Method" }
    $log = Join-Path $run ("$Phase-" + [guid]::NewGuid() + ".log")
    Write-Output $log
    & $testBinary "--ktest_filter=$($methods -join ':')" > $log 2>&1
    if ($LASTEXITCODE -ne 0) { Get-Content -LiteralPath $log -Tail 50; throw "Failed $Phase" }
    $passed = @(Get-Content -LiteralPath $log | ForEach-Object {
        if ($_ -cmatch '^\[\s+OK\s+\]\s+(\S+)') { $Matches[1] }
    })
    if (!$passed.Count -or (Compare-Object $methods $passed -CaseSensitive)) {
        throw "Unexpected test results in $log"
    }
}
```

## Installed files

Select the actual graphical x86-64 ELF on Linux. Use `file` to follow any launcher to the game binary.
On Windows select the matching EXE, PDB and runtime API in one installation. No process or endpoint is
needed. Record the game build, file paths and test output. Investigate metadata failures before attaching.

```bash
game=/path/to/Factorio
export FACTORIO_MCP_TEST_ELF="$game/bin/x64/factorio"
run_manual_phase offline
```

```powershell
$game = 'C:\path\to\Factorio'
$env:FACTORIO_MCP_TEST_EXE = "$game\bin\x64\factorio.exe"
$env:FACTORIO_MCP_TEST_PDB = "$game\bin\x64\factorio.pdb"
$env:FACTORIO_MCP_TEST_RUNTIME_API = "$game\doc-html\runtime-api.json"
Invoke-ManualPhase offline
```

For subsequent phases use `run_manual_phase session` or `Invoke-ManualPhase session`, substituting the
phase name **only after** preparing its state. For one case, copy its complete name from the host
inventory into the second argument. Run one phase at a time. Multiple filters select a set of methods
without imposing an execution order. After preparing a live state, detach and confirm detached status
before invoking an HTTP phase. Its tests attach by PID. Reattach explicitly for exploratory calls.
When a state changes unexpectedly, preserve the failure, inspect both logs, reset the disposable state
and rerun the affected methods. Never retry a mutation with an uncertain result.

## Prepare the client and endpoint

1. Check Linux (`pgrep -ax factorio`) and Windows
   (`Get-CimInstance Win32_Process -Filter "Name='factorio.exe'"`). Inspect paths and arguments. Use one graphical client and at most one
   isolated local server across both systems. Never operate an unrelated process or join a remote
   server. Reuse the running Steam session without starting or managing Steam. Reuse a prepared client unless testing startup or changing
   MCP or its resident, which requires a fresh game process.
2. Locate the write directory from the client's `factorio-current.log`. Typical locations are
   `~/.factorio`, `~/snap/steam/common/.factorio` and `%APPDATA%\Factorio`. Verify the config and
   mods paths, including redirected directories. Before launch, use an isolated profile or back up
   `config/config.ini`, `mods/mod-list.json`, `mods/mod-settings.dat`, `player-data*`, `achievements*`,
   `blueprint-storage*` and `wiki-type-mapping*`. Record files that do not exist. Store backups privately.
   Record names and SHA-256 hashes of **all** saves, including autosaves, with `sha256sum` or
   `Get-FileHash`. Disable interval and travel autosaves in the test configuration
   (`autosave-interval=0` and `autosave-when-platform-travels-to-new-location=false`). Verify the
   settings before entering a world. If the running session is unprotected, defer world tests.
3. Enable base and all official DLC, disable third-party mods and use ordinary keyboard/mouse bindings.
   Use English or Simplified Chinese. Copy the entire `src/nativeTest/resources/space-map` directory
   to a **new** `scenarios/<unique-name>` under the client write directory. Check for
   `scenarios/<unique-name>/control.lua`. Keep the original path and name for cleanup.
4. Start the test endpoint with a free loopback port. Save its PID and check its own stderr for
   `HTTP listening at` before sending requests. If binding fails, use `--http-port 0` and copy the
   reported URL into `FACTORIO_MCP_ACCEPTANCE_URL` after each start. Never assume that a service
   already listening at the example address belongs to this run. Initialize an HTTP session using
   [Manual HTTP requests](http.md). Expect detached status without opening a game process.

```bash
client="$HOME/.factorio"
export FACTORIO_MCP_ACCEPTANCE_URL=http://127.0.0.1:3000/mcp
export FACTORIO_MCP_UI_CLIENT_LOG="$client/factorio-current.log"
build/bin/linuxX64/releaseExecutable/factorio-mcp.kexe --no-stdio --http-port 3000 \
    >"$run/endpoint.log" 2>&1 &
endpoint=$!
```

```powershell
$client = Join-Path $env:APPDATA 'Factorio'
$env:FACTORIO_MCP_ACCEPTANCE_URL = 'http://127.0.0.1:3000/mcp'
$env:FACTORIO_MCP_UI_CLIENT_LOG = "$client\factorio-current.log"
$endpoint = Start-Process -WindowStyle Hidden -PassThru `
    -FilePath "$PWD\build\bin\mingwX64\releaseExecutable\factorio-mcp.exe" `
    -ArgumentList '--no-stdio', '--http-port', '3000' `
    -RedirectStandardOutput "$run\endpoint.log" -RedirectStandardError "$run\endpoint.err"
```

### Graphical client

Prepare the [live test variables](#live-test-variables) and [startup request](http.md#send-requests)
in advance. Fill in the final PID as soon as the process appears. Choose one launch method.
Start the **graphical** client normally without game arguments, or use the
Linux helper below when needed. Do not force focus, read the desktop,
send OS input or operate the player concurrently. Verify the actual executable, PID and startup log
after any launcher handoff. Keep the window unminimized and drawing unless a phase says otherwise.

On Linux run as the same user with tracing permitted for the endpoint and the direct test probes.
If local Yama scope 1 prevents sibling tracing, an authorized test operator can use a dedicated Bash
session as the permitted tracer for its own disposable client. Start the endpoint above, this helper
and all test commands directly from that shell. Keep it alive and run no unrelated tasks there.
This optional helper needs a C compiler and grants only the parent and its descendants access to the
test process under that policy. It passes no game arguments. Use the normal client launcher path if
the distribution needs a wrapper. Check the final PID and permissions again if Steam respawns it.
Leave system-wide tracing policy unchanged.

```bash
cat >"$run/launch.c" <<'EOF'
#include <sys/prctl.h>
#include <unistd.h>
int main(int argc, char **argv) {
    const pid_t parent = getppid();
    if (argc != 2 || parent <= 1) return 2;
    if (prctl(PR_SET_PTRACER, parent, 0, 0, 0)) return 3;
    execl(argv[1], argv[1], (char *)0);
    return 4;
}
EOF
cc "$run/launch.c" -o "$run/launch"
"$run/launch" "$game/bin/x64/factorio" >"$run/client.log" 2>&1 &
```

### Live test variables

Use the actual PID wherever a PID is required and in the environment. Set the UI language to `en` or `zh-CN`,
the configured menu key, and the exact displayed Linux navigation labels. Use a fresh single-line chat
probe per run. Keep the optional `FACTORIO_MCP_TEST_TEXT_OPEN` and `FACTORIO_MCP_TEST_TEXT_CLOSE`
unset for the supplied field. For a different disposable text field they accept JSON arrays of successive
button labels. Never edit a saved game setting to test text replacement.

```bash
export FACTORIO_MCP_TEST_PID=12345
export FACTORIO_MCP_TEST_UI_LANGUAGE=en
export FACTORIO_MCP_TEST_MENU_KEY=ESCAPE
export FACTORIO_MCP_TEST_OPEN_TEXT=Settings
export FACTORIO_MCP_TEST_CLOSE_TEXT=Back
export FACTORIO_MCP_TEST_CHAT_MESSAGE="MCP chat acceptance $(date +%s) café [item=iron-plate] [gps=0,0]"
export FACTORIO_MCP_TEST_TEXT_SELECTOR='{"path":[{"axis":"descendant","match":{"gui":{"name":"text_field"}}}]}'
export FACTORIO_MCP_TEST_SCREENSHOT_PREFIX="$run/menu"
unset FACTORIO_MCP_TEST_TEXT_OPEN FACTORIO_MCP_TEST_TEXT_CLOSE FACTORIO_MCP_TEST_SCREENSHOT_WORLD
```

```powershell
$env:FACTORIO_MCP_TEST_PID = '12345'
$env:FACTORIO_MCP_TEST_UI_LANGUAGE = 'en'
$env:FACTORIO_MCP_TEST_MENU_KEY = 'ESCAPE'
$env:FACTORIO_MCP_TEST_CHAT_MESSAGE = "MCP chat acceptance $([guid]::NewGuid()) café [item=iron-plate] [gps=0,0]"
$env:FACTORIO_MCP_TEST_TEXT_SELECTOR = '{"path":[{"axis":"descendant","match":{"gui":{"name":"text_field"}}}]}'
$env:FACTORIO_MCP_TEST_SCREENSHOT_PREFIX = "$run\menu"
$env:FACTORIO_MCP_TEST_TEXT_OPEN = $null
$env:FACTORIO_MCP_TEST_TEXT_CLOSE = $null
$env:FACTORIO_MCP_TEST_SCREENSHOT_WORLD = $null
```

Continue to [Startup and main menu](run.md#startup-and-main-menu). Leave the endpoint detached until
the startup check. Ordinary successful attachment must wait until `preflight` finishes.
