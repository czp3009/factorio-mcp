# Keyboard and mouse

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Use `input_bindings` to choose the actual keys, buttons and modifiers for an
[`input` timeline](#input-timelines) . Use [widget actions](ui.md#ui-actions) to operate menus and paused
UI. Controller input is unsupported.

## Input bindings

```json
{"ids":["build","confirm-gui"]}
```

`input_bindings` returns the primary and secondary keyboard and mouse bindings, including mod controls. Use
`ids` for exact control IDs or `search` for a case-insensitive substring. Both filters must match when
combined. A control ID identifies a binding. Pass the actual key or button name to `input` or `ui_action`.
A binding does not establish that a game action is available.

By default, all matching controls are returned in ID order. `offset` defaults to 0. Use `limit`, `has_more`
and `next_offset` for paging. Each call reads a fresh registry. Empty slots are omitted. Control IDs and
linked-owner IDs must fit 255 UTF-8 bytes. Longer identifiers produce a capacity error. Controls use stable
IDs without localized names or descriptions.

`bindings` contains the control's own slots. For linked controls use `effective_bindings` and
`binding_owner`. `has_binding` counts `Keyboard`, `MouseButton` and `MouseWheel`. Other native types can
appear as `Unknown(n)`. Unknown codes omit `name`. Only send a supported type, name and modifiers.

`native_usage`, `native_contexts` and `native_options` retain the raw usage enum and bit sets.
`native_code` and `native_modifier_bits` also retain the game's values. Numbers can change between builds.
A complete snapshot lists unmatched IDs in `missing_ids`. An incomplete snapshot uses `unobserved_ids`.
Check `snapshot_complete` before treating a control as absent.

## Input timelines

Use `input` to combine multi-key chords, simultaneous holds, repeated presses and timed sequences. A single
timeline can hold the build button while moving through several path segments and pressing rotation at
corners, for example to lay a long belt route with turns. Keep an entire held gesture in one call. Its keys
and buttons are released when that timeline completes or aborts.

`timeline` entries share one relative tick clock. Overlapping ranges run together. Later ranges schedule
subsequent actions. Array order controls dispatch within a tick, not sequential execution of whole entries.
Give each key, modifier, button and pointer action its own entry. Discover current bindings with
`input_bindings`. `stop_previous` defaults to `false`.

Tick `0` is the first eligible local-player input evaluation after the task is admitted, meaning start as
soon as possible. It is not the time the agent sends the request, a wall-clock deadline or an authoritative
server tick.

For example, this holds Ctrl and Shift while briefly pressing C. The physical keys are illustrative. Select
keys and modifiers from the current bindings for the intended action. Put modifiers before the key they
modify.

```json
{
  "timeline": [
    {"device":"keyboard","key":"LCTRL","tick":"0-7"},
    {"device":"keyboard","key":"LSHIFT","tick":"0-7"},
    {"device":"keyboard","key":"C","tick":"2-3"}
  ]
}
```

For a drag with a turn, combine one button hold, two motion segments and a rotation press. The following
example assumes the intended item is already held, its initial orientation follows the first leg, build is
bound to left mouse and rotate to R. Choose world coordinates inside the current viewport. Each motion uses
`per_point_ticks:2` to dwell at each tile center.

```json
{
  "timeline": [
    {
      "device": "mouse",
      "motion": {"space":"world","snap":"tile_center","from":{"x":-4,"y":-3},"to":{"x":3,"y":-3}},
      "start_tick": 0,
      "per_point_ticks": 2
    },
    {"device":"mouse","button":"left","tick":"0-31"},
    {"device":"keyboard","key":"R","tick":"16"},
    {
      "device": "mouse",
      "motion": {"space":"world","snap":"tile_center","from":{"x":3,"y":-3},"to":{"x":3,"y":4}},
      "start_tick": 16,
      "per_point_ticks": 2
    }
  ]
}
```

The first leg visits eight centers from `(-3.5,-2.5)` to `(3.5,-2.5)` during ticks `0-15`. The second
visits eight from `(3.5,-2.5)` to `(3.5,4.5)` during `16-31`. R is pressed at the shared corner while the
mouse button remains held throughout both legs. Longer routes use additional motion entries and
appropriately timed rotation presses. The tool sends these inputs. Placement still depends on the held
item, orientation, available space and game rules.

The first motion entry precedes the button entry so the initial pointer position is dispatched before the
press.

### Scheduling and release

Within each tick, entries dispatch in array order, with intervals in their supplied order. The last active
pointer position wins. All scheduled presses/moves run before the local input evaluation, and
interval-ending buttons release after it. Motion alone does not press a mouse button.

`tick: "0-100"` includes 101 evaluations. A single value such as `"100"` occupies one evaluation. Multiple
segments such as `"100-200,201,300-400"` stay separate. Each interval owns and closes its hold, including
adjacent intervals. Each entry permits at most 64 intervals, with endpoints in `0..4294967295`. Intervals
may overlap or repeat, and their supplied order is preserved.

Intervals within an entry and different entries may repeat the same physical key or button. A shared button
stays pressed until its last active owner ends. Overlapping holds do not generate extra down events. When
no other holder remains, adjacent intervals release and press again. Gaps before or between actions still
advance the timeline.

### Timeline entries

Choose one action per entry.

- Keyboard `key`: an uppercase physical key name from `input_bindings`.
- Mouse `button`: `left`, `right`, `middle`, `button_4` or `button_5`.
- Mouse `position`: `{space, x, y}` applied on each active tick.
- Mouse `motion`: `{space, from: {x, y}, to: {x, y}}`.
- Mouse `wheel`: `up` or `down`, sent once at the start of each interval, with no release event.

### Mouse paths and coordinates

For timed motion, each interval restarts the straight path, including both endpoints. A one-tick interval
uses `to`. Viewport paths round interpolated positions to the nearest integer pixel, with half ties toward
the greater value. World paths preserve fractional coordinates unless `snap: "tile_center"` is supplied
inside `motion` or `position`.

Snapping uses `floor(x)+0.5, floor(y)+0.5`, including for negative coordinates, and snapped motion visits
grid centers. World coordinates use the same tile units as ordinary positions returned by `world_query` and
`world_overview`. They refer to the currently viewed surface, which can differ from the character's
physical surface. The current game view projects each world position to the nearest representable viewport
pixel on that tick. Offscreen world positions fail and release held input. The tool does not move the
camera.

For point-by-point dwell, replace `tick` with `per_point_ticks` and optional `start_tick` (default 0), as
above. The generated path has `ceil(max(abs(dx),abs(dy)))+1` uniformly spaced points, including endpoints,
after any endpoint snapping. Viewport points are rounded to pixels. Tile-center paths are snapped to
centers. Duration is the point count times `per_point_ticks`.

A segment starting at `s` occupies `s` through `s + duration - 1`. Schedule the next segment explicitly.
Separate entries do not concatenate automatically. This mode is available only for motion and cannot be
combined with `tick`. Its final tick must fit the same endpoint bound. Dwell counts client input
evaluations, without guaranteeing placement, selection or server effects. Use several entries for complex
paths or varying speeds.

Viewport coordinates are nonnegative integer game-content pixels from the top-left, not desktop pixels.
Choose positions within the viewport. Viewport coordinates are not clamped. Input changes the game's cursor
without OS input or focus. For UI actions, a same-tick move and press can precede hover processing. Use an
earlier position entry or prefer `ui_action`. Wheel input over UI can be unreliable.

### Replacement and cancellation

A request permits at most 256 entries. Empty `timeline` completes without input when idle. With
`stop_previous: true`, it cancels and cleans up the previous task without starting another. All input calls
require attachment, including empty timelines. Nonempty timelines require a running world. Only one task
may run in the attached game.

Busy calls fail unless `stop_previous` is true. Replacement validates arguments and context before aborting
the old task. Other observation and UI tools can run while input is pending. Pause, unload, detach or
cancellation stops further work and releases MCP-held buttons cooperatively. Original player-held state and
concurrent player operation are outside the contract.

Results contain `status` (`completed` or `aborted`), `completed_entries`, `evaluated_ticks` and an optional
abort `reason`. An entry is complete after its last interval and required release. Evaluations include
timeline gaps. These describe client execution and cleanup, never server acceptance or gameplay
fulfillment.

Client prediction, rollback and network latency can alter observed effects. Explicit MCP request
cancellation may suppress that caller's response. Detach and replacement return abort progress to a
still-live original caller. If cleanup reports an error, use `detach` to retry it before starting further
work.
