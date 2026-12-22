# Chat and notifications

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Both `chat_read` and `chat_send` require a loaded world and local player. Retain the original text,
localization expressions, links and rich-text markers.

## Reading history

`chat_read` takes optional `limit` (positive integer, default 64), `offset` and `timeout` (nonnegative
integer seconds, default 0). It reads the local client's retained console without opening chat UI,
including received player messages, notifications and mod output. The client may evict records. There is no channel
filter or server-wide event subscription.

Each message has a native update `tick`, zero-based `position_in_tick` within its storage, a continuation
`offset`, `storage` (`game_state` or `local`), `player_index_raw`, `text`, `raw` and separate truncation
flags. `player_index_raw` is the unmodified native unsigned index, not the one-based Lua player selector.
Non-player messages can carry a sentinel.

No sender/channel is parsed from text. `text` is existing cached display text, which may be empty or stale.
`raw` formats the localization expression without requesting translation. Original rich-text markers and
formatting are preserved. `player_name` and `player_name_truncated` preserve a separately retained sender
when available, and `text`/`raw` describe the stored message body. MCP does not reconstruct a formatted
message from these fields or refresh the game's translation/rendering cache.

## Continuing from a message

Omit `offset` or use `0` to return the latest requested observations. A positive integer selects the native
tick inclusively: its boundary messages are included so messages sharing a tick are not silently skipped.
For exact continuation, pass the returned `next_offset` or a message `offset`:
`{"tick":2412,"counts":[3,1]}` means three `game_state` records and one `local` record at tick 2412 have
already been read.

Later ticks start at zero counts. Follow `has_more` to drain further pages. Separate storage counts also
admit a new synchronized message at an unchanged tick after local messages have been read, including in
paused worlds. Reads do not acknowledge or remove messages, and concurrent readers can use their own
offsets.

For a long message field, use `text_slice: {field: "text", offset: 0, limit: 4096}`. `field` is `text`
(default), `raw` or `player_name`. Only that textual field is emitted, alongside metadata and
`<field>_range` with UTF-8 byte `offset`, `total`, `truncated` and any `next_offset`. See
[UTF-8 slice boundaries](inspection.md#targets-and-modes) .

Each message's `read_from` watermark points immediately before that record: repeat with
`offset: read_from`, `limit: 1` and the next text byte offset to continue the same field. A page is a fresh
history read. Eviction or changed cached text can affect continuation. Omitting `text_slice` retains the
ordinary complete-field projection.

The watermarks use native ticks and chronological retained-list positions, without process addresses,
random attachment identifiers or MCP observation counters. They survive MCP restarts with unchanged native
history. `offset_basis` is `native_tick_and_storage_position`. These are per-player console watermarks, not
server-issued globally unique message IDs.

Different players can receive different history and local notifications. Carry offsets only between
observations of the same player history in the same world. Identical messages at one tick retain separate
positions instead of being merged by text.

## Waiting for messages


With `timeout` omitted or `0`, the tool returns the next safe-point observation immediately. A positive timeout
waits while the selected history is empty, returning when messages appear or the wait expires. An expired wait
returns an empty `messages` array and `next_offset`. A history-loss notification also returns immediately.
Other tool calls can proceed between observations. Detach or process exit aborts the wait. The timeout bounds
waiting for new messages, not completion or cleanup of an already admitted safe-point observation. If rendering
is suspended, even an immediate read can remain pending until its safe point resumes or the call is cancelled.

```json
{"offset":0,"limit":64}
```

Use the returned offset on the next call.

```json
{"offset":{"tick":2412,"counts":[3,1]},"timeout":30,"limit":64}
```

## History loss

Retained metadata from both native storage lists is captured at one safe point. Only the selected page and
text slice are transferred with message text. `retained_counts` reports the native list counts.
`snapshot_truncated` reports incomplete capture. `boundary_truncated` reports an incomplete tick group
whose counts cannot provide complete continuation through that group.

`history_lost` reports observed console replacement, missing boundary positions or an incomplete requested
boundary. It cannot detect every history edit or world change. `missed_between_reads_possible` is always
true: messages can disappear between reads, and the console may merge repeated output. Changing cached
translations does not create a new position. Reset `offset` after changing worlds or players, or after
reported history loss. Messages are ordered by tick, storage and chronological list position, not a claim
of global server message chronology.

## Sending chat

Send one nonblank line as `text` (up to 4096 UTF-8 bytes). NUL and slash commands are rejected, even after
leading whitespace. It submits ordinary chat as the local player without opening or overwriting a draft UI.
The result is `{"dispatch":"completed"}`. It does not guarantee server acceptance, delivery or a
corresponding read record. Game/mod rules still apply. Do not retry after an uncertain result.
