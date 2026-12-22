# Live Factorio acceptance

[Development](../../development.md#manual-tests-for-agents) / [Preparation](prepare.md) / Live procedures / [HTTP requests](http.md)

Start with [Preparation](prepare.md) for the test materials, backups, PID, endpoint and shell helpers.
Invoke each phase with `run_manual_phase <phase>` in Bash or `Invoke-ManualPhase <phase>` in PowerShell.
Use the [host inventory](prepare.md#select-and-verify-a-phase) for individual methods. Before each
HTTP phase, finish any exploratory calls and detach. Reattach by client PID when resuming manual UI work.
Leave game focus alone and operate only the disposable client and isolated local server.

| Order | Required state | What to run |
|---|---|---|
| 1 | [Loading and main menu](#startup-and-main-menu) | Startup rejection, `preflight`, Linux `menu`, `session`, `render` |
| 2 | [Local multiplayer](#local-multiplayer-acceptance) | `ui-actions`, Linux `ui-properties`, `query-capacity`. Perform [mixed input checks](#mixed-sessions-and-process-lifecycle) before leaving `ui-actions`. |
| 3 | [Single player](#single-player-and-native-windows) | `single`, Linux `graphics-key`, paused `render`, `suspended`, `connection`, `graph`, `achievement` |
| 4 | [Drawing and window states](#rendering-and-cancellation) | Restored drawing, cross-session cancellation and `minimized` |
| 5 | [Main menu and exit](#mixed-sessions-and-process-lifecycle) | Endpoint loss, reattachment, process exit and [cleanup](#cleanup-and-reporting) |
| Separate | [Factory Planner](#separate-mod-ui-check) | Repeat preparation and cleanup in a separate mod session if available. |

## Startup and main menu

1. During initial resource loading, try `attach` by PID. Verify rejection, detached status and no
   resident library mapped in the process (`/proc/<pid>/maps` or `Get-Process -Id <pid> -Module`).
   If the call arrives too late, record the missed window. Use a fresh launch for startup testing.
2. Wait for initialization. Run **`preflight` before the first successful attach** on the unmodified
   process, including before dismissing release notes via MCP. It checks live metadata on Windows and
   readiness, graphics, input, key relocation and lifetime evidence on Linux. The Linux trace must be
   released. Preserve the selected ELF path from `offline`. Record readiness and attachment times
   separately from first metadata queries and frontend waits.
3. With just one Factorio process, attach by `process_name` (`factorio` or `factorio.exe`). Verify PID,
   detach twice and attach by PID. Dismiss release notes via the current Back button. Confirm `main_menu`
   and `ui_ready`. Inspect the Mods screen and retain the startup log and enabled rows. A persisted
   mod list alone cannot establish what is active. Return to the main menu. If a mod change restarts
   the game, reacquire the PID and repeat preflight before attaching.
4. Run `menu` on Linux with Settings and Back available for all modifier combinations. A modified
   click on Single player can start a world. Confirm the menu again. On both hosts run `session` and
   [`render`](#rendering-and-cancellation). Verify that world-only calls fail cleanly in the menu.
   Capture `tools/list` and unfiltered `input_bindings`. Compare against [the tool reference](../../tools.md),
   including control flags, filters, unknown IDs and paging.
5. Follow the multiplayer, single-player and exit sections in order. Each supplied case owns its
   HTTP sessions or direct probe. The endpoint, attachment, client, worlds and server are shared
   resources. Do not run independent phases concurrently.

## Local multiplayer acceptance

Repeat the following setup for `ui-actions`, then `ui-properties` (Linux only), then `query-capacity`.
Use a new absolute directory under `$run` for each attempt. Record the client log position before
connecting so evidence from a previous world cannot satisfy the current run. Use the same game build
and official DLC on both peers. Do not give the player administrator rights, use console commands or RCON.

Choose a scenario and create its directory in the control shell. Copy **all** source files, including
`ui-actions/query-expansion.lua`. Keep the client log path and PID unchanged.

```bash
scenario=ui-actions
server=$(mktemp -d "$run/$scenario-XXXXXXXX")
mkdir -p "$server/scenarios" "$server/mods"
cp -R "src/nativeTest/resources/$scenario" "$server/scenarios/"
printf '[path]\nread-data=%s/data\nwrite-data=%s\n' "$game" "$server" >"$server/config.ini"
export FACTORIO_MCP_UI_SERVER_LOG="$server/factorio-current.log"
```

```powershell
$scenario = 'ui-actions'
$server = Join-Path $run ("$scenario-" + [guid]::NewGuid())
New-Item -ItemType Directory -Path "$server\scenarios", "$server\mods" | Out-Null
Copy-Item -LiteralPath "src\nativeTest\resources\$scenario" -Destination "$server\scenarios" -Recurse
$config = "[path]`nread-data=$game/data`nwrite-data=$server`n".Replace('\', '/')
[IO.File]::WriteAllText("$server\config.ini", $config)
$env:FACTORIO_MCP_UI_SERVER_LOG = "$server\factorio-current.log"
```

Save these three UTF-8 files relative to `$server`. In `mods/mod-list.json` enable the installed
official modules used by the client. Verify the actual loaded list in both logs.

```json
{"mods":[{"name":"base","enabled":true},{"name":"elevated-rails","enabled":true},{"name":"quality","enabled":true},{"name":"recycler","enabled":true},{"name":"space-age","enabled":true}]}
```

Use `map-gen-settings.json` to keep the test area peaceful.

```json
{"peaceful_mode":true,"autoplace_controls":{"enemy-base":{"frequency":0,"size":0,"richness":0}}}
```

Use `server-settings.json` for a private server with delayed input.

```json
{
  "name": "factorio-mcp local acceptance",
  "visibility": {"public":false,"lan":false},
  "require_user_verification": false,
  "max_players": 1,
  "auto_pause": false,
  "auto_pause_when_players_connect": false,
  "autosave_interval": 0,
  "autosave_only_on_server": true,
  "allow_commands": "false",
  "minimum_latency_in_ticks": 32
}
```

Check both systems again. Only the **server** takes game arguments. Run the command in a dedicated
terminal with the same `game`, `server`, `scenario` and executable variables, or use an owned background
command session. Keep the test shell free. Record the actual server PID.

```bash
"$FACTORIO_MCP_TEST_ELF" --config "$server/config.ini" --mod-directory "$server/mods" \
    --start-server-load-scenario "$scenario" --bind 127.0.0.1 --port 34216 \
    --map-gen-settings "$server/map-gen-settings.json" --server-settings "$server/server-settings.json"
```

```powershell
& $env:FACTORIO_MCP_TEST_EXE --config "$server\config.ini" --mod-directory "$server\mods" `
    --start-server-load-scenario $scenario --bind 127.0.0.1 --port 34216 `
    --map-gen-settings "$server\map-gen-settings.json" --server-settings "$server\server-settings.json"
```

1. Confirm the log reports the isolated write path, matching mods and hosting on loopback. When the two
   processes have the same name, detach and verify that attaching by that name fails as ambiguous.
   Check detached status, then attach by **client PID**. Never use the server PID for live probes.
2. In Multiplayer choose Connect to address. Use `ui_action` to set the address field to
   `127.0.0.1:34216`, read it back, then click Connect. Wait for `in_game`, a local player, increasing
   ticks and the indicated controls. Close incidental dialogs via live selectors. Reject a mod mismatch
   or sync prompt. Verify non-admin status. Set a new screenshot prefix before each rendering phase.
3. Execute the following rows in order. Start each with the expected UI, empty cursor and no pending
   actions. Select individual methods when a fixture needs resetting between them. Recreate a fresh
   scenario if an action consumed objects or the player state does not match the prerequisites. Rejoining
   an existing server may preserve the old world. Use the fixture's `MCP toggle fixture` button to
   restore the `MCP action fixture` frame when needed. Check modifier states from the recorded events.
   A persistent display mode does not establish a held Alt key. Use current widget bounds for gestures and world
   positions for world actions. Never use fixed screen pixels or fractions of a viewport.

| Scenario | Phase | Preparation and independent checks |
|---|---|---|
| `ui-actions` | `session`, `render` | Confirm a single editable `text_field`, inventory and a character. Run the loaded-world branch of HTTP acceptance, full controls and UI after reattachment. Keep the window drawing. |
| `ui-actions` | `chat` | Record the initial history offset. Check the original Unicode and rich-text probe in both logs, distinguish scenario echoes from submissions, preserve repeated records and check pagination, waiting and cancellation. Invalid messages must produce no server submission. |
| `ui-actions` | `ui-world` | Keep the fixture frame and editable field visible. Verify text restoration, key release, widget events, item quality, icons, numbers, HUD and tooltips. Compare inventory, filters, remote objects, prototype catalogs, viewport bounds and world summaries against the fixture. Check large unsigned IDs, member pages, passive statistics guards and recovery after errors. |
| `ui-actions` | `windows-ui` (Windows only) | Leave room to drag the test window. Verify motion cancellation, widget replacement, selected effects on the server and subsequent independent clicks. |
| `ui-actions` | `input` | Use the original walking area, blueprint anchor, vehicle and train. Verify held movement, overlapping intervals, cancellation, release, zoom impulses, blueprint placement, controller changes and train schedules. Compare the final cursor and placed objects with server events. |
| `ui-properties` | `properties` (Linux only) | Wait for the radio fixture and ready log. Verify the three original switch states and progress direction in full and selected reads after reattachment. |
| `query-capacity` | `capacity` | Wait for the fixture-ready log, 1600 chests, 5000 labels and 1200 options. Check large values over 16 MiB, nesting and spatial limits, option slices, chat watermarks, native pages, authoritative clicks and movement release. |

For **each** row compare the client and server event sequence after joining. Use `UI_ACTION_ACCEPTANCE`
and `INPUT_ACCEPTANCE` for actions and motion, and `QUERY_CAPACITY_ACTION`, `QUERY_CAPACITY_POSITION`
and `QUERY_CAPACITY_CHAT` for capacity. Compare the confirmed common prefix during held input. Verify
release after completion and wait for matching later full CRC requests on both peers, continued
simulation and no desynchronization, disconnect or script error. Check `UI_ACTION_FULL_CRC` and
`UI_PROPERTIES_FULL_CRC` every 300 ticks or `factorio-mcp query capacity full CRC requested at tick`
every 600 ticks. A dispatch result and a CRC request alone cannot establish delivery or synchronization.
Complete steps 1 and 2 of [Mixed sessions](#mixed-sessions-and-process-lifecycle) before leaving `ui-actions`.

Leave through the game menu without saving. Confirm `main_menu` and refusal of world-only queries.
Archive the relevant client log segment and the server log. Interrupt only the owned server in its
command session and wait for exit before starting the next one.

## Single player and native windows

1. In Single player choose New game, then the [`space-map` copy](prepare.md#prepare-the-client-and-endpoint) created for this run. Start with
   Space Age enabled and default map settings. Dismiss dialogs and resume. Check the open walking lane,
   three chests and researched starmap. A random Freeplay map may lack enough entities for truncation.
   Confirm a stationary character with room to walk right. Run `single`, then `graphics-key` on Linux.
   Verify movement stops, menu opening pauses, closing resumes and a rejected query leaves reads usable.
2. Open the game menu and check `paused` while the world remains loaded. Run `render` with a fresh
   prefix. Resume, then run [`suspended`](#rendering-and-cancellation). Check that drawing has resumed before
   moving on.
3. Open remote view with the configured key (normally `TAB`), then Space map. With connections visible
   run `connection`. Reattach and read `UniverseWidget::SpaceConnectionWidget` nodes with
   `fields:["properties.prototype"]`. Click one unique live connection using its observed prototype name.

   ```json
   {"action":"click","selector":{"path":[{"axis":"descendant","match":{"native_type":"UniverseWidget::SpaceConnectionWidget","prototype":{"name":"<observed name>"}}}]}}
   ```

4. Check that the first `agui::Graph` has `properties.graph.series` with stored samples. Run `graph`
   and verify the first and last sample, out-of-range behavior and recovery from an invalid path.
   Close the graph and map. Locate the achievements control by its current tooltip, open it and confirm
   `AchievementCard` nodes. Run `achievement` and inspect identities, states and original descriptions.
   Record progress widgets actually present. If there are none, leave progress-specific checks open
   until a disposable world shows one. Close the window and return to the menu without saving.

## Rendering and cancellation

- Run `render` at the main menu, in the running multiplayer world, while paused in single player and
  after restoring drawing. Give `FACTORIO_MCP_TEST_SCREENSHOT_PREFIX` a fresh writable filename stem
  such as `$run/paused` for each run. Keep the window unminimized. Verify PNG and JPEG decoding, MIME
  type, original dimensions, aspect ratio, quality, no enlargement, invalid options and consecutive
  frames. Check stop/resume across detach without window events. Compare resource samples separately.
- For `suspended`, attach in a loaded world and issue `set_rendering` with `{"enabled":false}`. Detach
  without changing window state. Set `FACTORIO_MCP_TEST_SCREENSHOT_WORLD` to `1`. Run the phase and
  verify both capture rejections plus working UI and tile reads. Even on failure, inspect current state,
  reattach, enable rendering with `{"enabled":true}` and confirm a new capture. Unset the world flag.
- At the end of the stock run, start with rendering enabled. Have the operator minimize the client
  without activating it and independently confirm its state, for example via the window manager's
  minimized flag. Run `minimized`. Verify that disabling suppresses capture and enabling preserves
  the initial native policy. Record the value of `halt-rendering-when-minimized`. Repeat with the
  other policy in the disposable configuration where available. If drawing continues while minimized,
  repeat both screenshot methods from `render` individually. Restore the window without forcing focus.
  A failed minimization request leaves this state unverified.
- While drawing, open two independent HTTP sessions A and B. Launch a full PNG capture in A and,
  while pending, try a second capture in B. Expect busy and retain both replies. On a new pending
  capture in A, send `screenshot` with `{"action":"cancel"}` in B. Expect termination of the original
  request and `cancelled:true`. Repeat while idle for `cancelled:false` and capture a small JPEG.
  If the first capture already finished, log the race and repeat with a new observation. The automatic
  suite can hold a mock capture pending deterministically.

## Mixed sessions and process lifecycle

Use [independent HTTP sessions](http.md) and distinct request IDs. Preserve each terminal response.
Perform steps 1 and 2 during `ui-actions`. Return for steps 3 and 4 after the window-state checks.
Closing a transport alone does not establish cancellation.

1. In `ui-actions`, use `input_bindings` to select a movement key with room to walk. In session A
   start a long `input` timeline, for example `{"timeline":[{"device":"keyboard","key":"D","tick":"0-599"}]}`
   with the observed key. When server events show walking, send `notifications/cancelled` in A with
   `{"requestId":<input request id>,"reason":"acceptance"}`. Verify release and stationary positions
   in the logs, a subsequent successful read and a later full CRC. The SDK may close the cancelled reply.
   Repeat with `detach` in B and require a terminal aborted input for a still-connected caller.
2. During a pending capture, queue a `ui_read` in another session, then detach from a third session.
   Collect terminal aborts for requests still outstanding, reattach and repeat a read and capture.
   If the queue drained before detach, record the race separately. Close one HTTP session and confirm
   another still observes the same attachment.
3. With the game at the main menu, restart only the owned endpoint with the unchanged build, using a
   fresh log path. Initialize new sessions. Verify detached status before attaching, then attach by
   PID, read and detach twice. Also exercise endpoint loss during an outstanding **read**. Reconnect
   and check that an uncertain operation cannot overwrite the next result. Never replay a mutation.
   Keep cleanup failures and verify a later detach can retry them.
4. For exit detection, attach and exit the disposable client through the game menu. Wait for process
   exit, call `status` to check `attached:false` and `state:exited`, then detach and verify `detached`.
   Check that local handles are released. Otherwise detach before normal game exit.

## Cleanup and reporting

1. On failure preserve the original request, replies, method log and peer log positions before
   resetting. Cancel pending work, restore rendering, leave without saving and detach if still attached.
   Stop only the endpoint and isolated server owned by this run. Never close a borrowed client without
   authorization. Check both hosts for leftover processes.
2. After normal client exit and cloud synchronization, restore the original shared files and settings.
   Remove only known test scenario copies and links created for this run. Recheck the save filenames and
   hashes against the initial inventory, including autosaves. Investigate changes and new files before
   removing anything. Retain the backup until verification is complete.
3. Under `$run` save a copy of the [generated inventory](prepare.md#select-and-verify-a-phase) and a report with host, game build, MCP revision,
   mods, language, fixture, phase, exact method or exploratory action, state, expected and actual effects,
   evidence path and outcome (`passed`, `failed`, `blocked` or `unrun`). Record repeats and initial failures.
   Reconcile both the method list and required repetitions in this guide. Include later CRC ticks,
   desync checks and restoration evidence. A skipped state or unobserved property remains unverified.
4. For dual-platform runs use the same mods and compare `tools/list` schemas by name and complete
   `input_bindings` by ID, including `native_usage`, `native_contexts`, `native_options` and ownership.
   Investigate differences using the matching game metadata. Local keyboard/mouse assignments can vary.
   Keep automated, installed-file, live, multiplayer and optional mod results separate. An advertised
   tool or one successful method does not establish coverage of every property or game state.

## Separate mod UI check

Use a separate session if Factory Planner is installed. Keep it out of the standard stock and DLC checks.
Repeat the [client backup](prepare.md#prepare-the-client-and-endpoint), verify the enabled row in the
Mods screen and retain the startup log.
Use the disposable single-player scenario and discover the mod's entry through the live toolbar.

1. Open the planner and create a factory. Pick iron gear wheels from intermediate products. Enter 60
   per minute, submit, select the product and choose the ordinary iron gear wheel recipe.
2. Read the product, ingredient, machine and recipe identifiers from the current buttons. Compare the
   numeric overlays in the product summary and production table. Change the time unit to seconds and
   check that both views update consistently. Restore the original unit.
3. Open the calculator. Enter `60*2`, evaluate and verify the result and original rich-text history.
   Read the stored solver help and open a native game window in the same session. Locate controls
   again after each change. Avoid recorded widget IDs and translated text assumptions.
4. Close the dialogs, exit without saving and follow the cleanup procedure. Retain requests, replies
   and findings only under ignored `temp/`. Record unavailable features separately if the mod differs.
