# MCP tool reference

Use this guide to choose a call, interpret its result and decide what to read next. Request examples in the
linked pages show the contents of `arguments` for `tools/call`. Check `tools/list` for the running
server's schemas. Unknown arguments and unsupported combinations fail. For installation and connection
settings, see the [README](README.md).

## Choosing tools

| What you need | Where to start |
|---|---|
| Check or change the active client | [Attachment and process state](#attachment-and-process-state) |
| Find a control, inspect its state or act on it | [UI reads, selectors and actions](docs/tools/ui.md) |
| Read a widget's item, quality, icon, tooltip, graph or achievement data | [Widget properties](docs/tools/ui-properties.md) |
| Discover key bindings, hold buttons or schedule gestures | [Input bindings and timelines](docs/tools/input.md) |
| Summarize a viewport, filter entities or read tiles | [World areas and entities](docs/tools/world.md) |
| Discover object members, follow references or batch related reads | [Object inspection](docs/tools/inspection.md) |
| Inspect players, vehicles, held items or slots | [Players and inventories](docs/tools/players.md) |
| Look up definitions, recipes, research or technology | [Catalogs and forces](docs/tools/catalogs.md) |
| Follow retained messages or send chat | [Chat](docs/tools/chat.md) |
| Capture a frame or change drawing | [Rendering and screenshots](docs/tools/rendering.md) |

Prefer a structured query when the game exposes the data directly. Use a screenshot for missing
visual information, visual verification or a requested image. Resolve widgets against the current UI.
Use `ui_action` for menus and paused games. For timed input, discover bindings first and put a
continuous gesture in one timeline.

## Attachment and process state

A new MCP process starts detached. All sessions on that process share one attachment. Closing an HTTP
session leaves the attachment in place. Wait for Factorio to finish startup loading.

1. Call `status` with `{}`. This never injects. Check `attached`, `pid`, `state`, `paused` and
   `ui_ready`. A null pause flag means unknown.
2. Call `attach` with exactly one selector. Use `{"pid":12345}` with the observed positive PID,
   or `{"process_name":"factorio"}` on Linux and `{"process_name":"factorio.exe"}` on Windows.
   Ambiguous names fail. Attaching to the same process again is safe.
3. Call `detach` with `{}` before switching clients. It cancels outstanding work across all sessions,
   waits for cleanup and leaves Factorio running. Repeating `detach` is safe. After a cleanup error,
   retry `detach`. A partially cleaned attachment rejects functional calls until cleanup finishes.

An attached client can report `main_menu`, `loading`, `in_game`, `paused` or `unknown`. World tools
require a loaded world and local player. Timed input needs running simulation. Screenshots require
drawing. Each call checks its own prerequisites again.

An operation racing with process exit may fail. After exit detection, `status` reports `attached:false`
and `state:exited`. Explicit detachment returns the state to `detached`. A stalled process can still
be alive. Restart Factorio after changing the MCP build or moving its files.

## Completion and cancellation

A successful tool result contains `structuredContent` and an equivalent JSON text block. Screenshots
also carry an image. Tool failures use `isError:true` and `{"error":"description"}`. Check for
JSON-RPC or transport errors separately. An input result with `status:"aborted"` preserves partial progress.

Action completion confirms local dispatch and cleanup. Multiplayer latency and prediction rollback
can delay or undo effects. Read the relevant state before the next dependent action. Never replay a
mutation after losing its response. Avoid concurrent player input. The tools do not arbitrate between
the player and the agent.

Tools have no execution deadline. Send explicit MCP cancellation for a pending request. Closing an
HTTP socket may leave work running. Most calls share one queue. A pending screenshot can delay later
calls. [Screenshot cancellation](docs/tools/rendering.md#screenshots) bypasses that queue. An admitted
input sequence can run alongside observations. Use `detach` to cancel admitted and queued work together.

## Query sizes

Keep missing, null, unavailable and truncated values distinct. Use the stable identifiers returned by
the game. Pass opaque values back unchanged. Original text and localization expressions retain their
language. Each page is a fresh observation, so values can change between calls.

| Read | Default | How to get more |
|---|---|---|
| UI tree | Whole tree up to depth 65535 | Select a live subtree. Start with `max_depth:1` or `2` and narrow `fields`. |
| Script GUI table | `gui_depth:8` | Increase depth up to 65535 or follow a path. |
| Selected UI collection | 64 entries | Use `offset` and `next_offset`. Check the unit for text. |
| Input bindings, players, inventory kinds and slots | All matches | Supply `offset` and `limit` for a smaller page. |
| Spatial entities or area tiles | 128 objects | Increase `limit` or narrow the area. There is no cursor. |
| Single object, single tile or reference | One target | No collection count. Follow related paths. |
| Prototypes, recipes and technologies | All explicit names, otherwise 64 entries | Use `next_offset`. Catalogs sort by internal name. |
| Object inspection | All selected values or members, 64 entries, 4096 UTF-8 bytes per slice, table depth 3 | Only members, entries and slices accept paging. Nested reads page independently. |
| Quickbar | Requested locations | Specify page, slot or screen indices. |
| World overview | 256 cells, 64 candidates per cell or per area in entity mode | Use `next_cell` with a fixed grid. Increase `entity_limit` for a partial scan. |
| Chat history | Latest 64 messages, 4096 bytes per optional slice | Continue from the returned watermark. Evicted records are unavailable. |

Explicit counts are positive signed 32-bit integers. Collection offsets are nonnegative. Coordinates
must stay within ±1,000,000 tiles. Query areas have no additional width or height cap. Explicit field
selections return all selected fields by default. Tables have an effective maximum depth of 65535.
A reference at a depth boundary or cycle can require a separate path read.

A page counts entries after the prefix skipped by `offset`. It does not bound the size of each value. Check `has_more` and `next_offset` for an unread suffix. Inspect nested
truncation separately, even on the last page. Spatial reads use `selection_complete` to distinguish
incomplete scans from omitted nested values. For large text, use a byte slice. Collection and slice
costs can still depend on the full source.

Incoming JSON-RPC messages over stdio and HTTP are limited to 16 MiB including the envelope. Responses
can exceed 16 MiB, but clients may have smaller limits. The SDK stdio client limits received frames to
16 MiB. Account for escaping, duplicate text and structured content, and Base64 images. Prefer focused
fields, pages or an HTTP client able to accept the result. Available memory and signed 32-bit string
and byte-array sizes still apply. Representation and allocation failures produce errors.
