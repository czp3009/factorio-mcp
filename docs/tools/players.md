# Players and inventories

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Use [`world_query`](world.md#world-queries) in a loaded world. Choose [`players`](#multiplayer-players) for
the roster, [`player`](#player-context) for controller and cursor state, [`quickbar`](#quickbar) for
filters and references, or [`inventories` and `inventory`](#inventories) for stored items. Follow
[inspection paths](inspection.md) to expand references.

## Multiplayer players

`selection: {"kind":"players"}` enumerates current-world players, including disconnected players. Optional
`connected`, `names` and `indices` filters combine with AND. Entries within each list are OR. Results sort
by player index and support optional `offset` and `limit`. All matches are returned by default. Names and
indices must be distinct. `fields` uses the same set as a single player query.

```json
{
  "query": {
    "selection": {"kind":"players","connected":true},
    "fields": ["index","name","position","surface","physical_position","physical_surface","character"]
  }
}
```

Specify `player` by name or positive API index for `player`, `character`, `vehicle`, `physical_vehicle` and
`force` selections, and for these inventory owners. Omission still selects the injected client's local
player. The shared `player` envelope always describes the local observer, even when the selected object
belongs to someone else.

Surface references include their native planet relation or explicit absence. A surface is not assumed to be
a planet. Direction and health can be read from the selected player's character. Other players' supported
inventories are direct reads. Unavailable controllers/references retain errors or nil rather than
substituting the local player.

```json
{
  "query": {
    "selection": {"kind":"player","player":"Alice"},
    "fields": ["name","connected","position","surface","physical_position","physical_surface"]
  }
}
```



```json
{
  "query": {
    "selection": {"kind":"inventory","owner":{"kind":"character","player":"Alice"},"inventory":"main"},
    "limit": 32
  }
}
```

## Player context

Use `world_query` with `{"query":{"selection":{"kind":"player"}}}` for current held-stack identity, held
ghost, held blueprint record, cursor temporariness, original hand location and crafting queue. The shared
`player` envelope also includes controller type, current `position`/`surface` and
`physical_position`/`physical_surface`. Retain both pairs when using remote view. These are native API
values, not MCP predictions about which actions are allowed. Select fewer properties when only one fact is
needed.

```json
{
  "query": {
    "selection": {"kind":"player"},
    "fields": ["cursor_stack","cursor_ghost","cursor_record","cursor_stack_temporary","hand_location"]
  }
}
```

An occupied `cursor_stack` includes name, count and quality. An empty stack reports
`valid_for_read: false`. A missing stack or ghost is reported in `read_status` as `nil`. These cases are
distinct. A blueprint's stack identity does not describe its blueprint contents. Optional player fields
also include `selected`, `character`, `crafting_queue_size` and the native reach/build distances. Those
distances alone do not determine action validity. `physical_controller_type`, `vehicle`, `physical_vehicle`
and `driving` are also available as player fields.

`cursor_record` is a separate blueprint-library reference. An empty stack alone does not mean an empty
cursor. `cursor_stack_temporary` is the native flag for a stack discarded on clearing the cursor.
`hand_location` preserves the original native inventory enum and one-based slot, not a newly inferred
inventory location. Optional `blueprint_to_setup` identifies the stack being configured. It is not an
import-progress field.

### Held items and blueprint records

Inspect the held stack directly for condition, label and type-specific properties. Unsupported property
reads stay in `read_status`. Durability or ammunition is not meaningful for every item.

```json
{
  "query": {
    "selection": {"kind":"inspect","target":{"kind":"player"},"path":[{"property":"cursor_stack"}]},
    "fields": [
      "valid_for_read",
      "name",
      "count",
      "quality",
      "health",
      "durability",
      "ammo",
      "label",
      "is_blueprint",
      "is_blueprint_book"
    ]
  }
}
```

Use the same path with `cursor_record` and `mode:"members"` to discover record properties such as
`is_preview`, `type` and snapping settings. A record may initially be a preview. Content reads can return
the game's preview-read error until it becomes available. The admitted `is_blueprint_setup` and
`get_blueprint_entity_count` methods can inspect a supported blueprint stack or record without expanding
its entities. For example, append `{"method":"get_blueprint_entity_count"}` after the cursor property path
step.

### Characters and vehicles

Local `character`, `vehicle` and `physical_vehicle` selections follow the corresponding player references
without coordinates. They use entity fields, including `health`, `max_health`, `speed`,
`selected_gun_index` and `driver_is_gunner`. Missing references return `objects: []` and
`availability: "nil"`. No character or vehicle is invented. These selections accept `kind` and optional
`player`, and cannot override `surface`. Entity visibility flags use that entity's own surface.

```json
{
  "query": {
    "selection": {"kind":"character"},
    "fields": ["position","surface","health","max_health","selected_gun_index"]
  }
}
```

## Quickbar

Quickbar slots contain filters or references, not inventory storage. Query explicit one-based page/slot
locations.

```json
{
  "query": {
    "selection": {
      "kind": "quickbar",
      "slots": [
        {"page_index":1,"slot_index":1},
        {"page_index":1,"slot_index":2},
        {"page_index":2,"slot_index":1}
      ],
      "screen_pages": [1,2]
    }
  }
}
```

`objects` preserves each `page_index` and `slot_index`. `attributes.value` contains the native slot's
`type` and nested `filter`, `item`, `record` or `selection` when provided. Missing slots and invalid game
locations have explicit `read_status.value` nil/error results. Object references do not reproduce blueprint
instance contents.

`page_width` reports the game's actual row width. `active_pages` contains requested screen indices and
`attributes.page`, with per-entry `read_status.page` for nil/error results. Provide at least one nonempty
list: `slots` accepts distinct locations, and `screen_pages` accepts distinct indices. Page and slot
indices are bounded to 1..256.

Screen indices accept the API's unsigned 32-bit range, 1..4294967295. These argument domains do not assert
that the game has that many pages or slots. Input order is preserved. This selection does not accept
`fields`, `surface`, `offset` or `limit` and does not infer which rows are visible.

## Inventories

Use `selection: {kind: "inventories"}` to discover the local player's inventories. To inspect an entity,
provide `owner` using an ordinary `entities` selection. It must resolve exactly one current entity. Each
inventory reports its actual name, API index, size, filter support and bar support. A bar is the one-based
first restricted slot.

Discovery and slot reads return all matches unless a `limit` is supplied. Owners may also select
`character`, `vehicle` or `physical_vehicle`. A missing owner is an error. Discover actual names before
reading weapon, ammunition, armor or vehicle inventories. Stack fields include `ammo` and `durability`.
Unsupported properties remain explicit read errors rather than fabricated defaults.

Use `kind: "inventory"` to read slots. `inventory` defaults to `main`, the selected owner's native main
inventory. The default player owner is controller-dependent. It is not an automatic fallback to the
physical character. For other inventories, use a name returned by discovery. Names are checked against the
actual inventory: enum numbers are reused across different entity types and are insufficient to identify
the requested inventory.

```json
{
  "query": {
    "selection": {
      "kind": "inventory",
      "owner": {"kind":"entities","position":{"x":6.5,"y":0.5},"unit_number":30},
      "inventory": "chest"
    },
    "offset": 0,
    "limit": 32,
    "fields": ["name","count","quality","health","spoil_percent"]
  }
}
```

Slot indices are one-based. `offset` is a zero-based page offset. Empty slots remain present with
`valid_for_read: false`. Occupied slots expose requested API attributes, including item quality. Slot
filters are included when present. `inventory` metadata describes the whole inventory, while `objects`
contains only the requested slots. Discovery does not accept `fields`. Slot reads do. Missing inventories
and ambiguous owners are errors. These queries do not insert, remove, sort or test whether an inventory can
accept an item.

### Inventory owners and examples

Read the main inventory without opening its UI or discovering it first.

```json
{"query":{"selection":{"kind":"inventory"},"fields":["name","count","quality"],"limit":128}}
```

The actual inventory name and size are returned. Follow `next_offset` if truncated. Do not assume a fixed
backpack size or merge stacks of different qualities. Separate calls are separate observations with their
own ticks. The default owner is the current player controller. In remote view its main inventory can be
unavailable. To inspect the attached character's inventory, use `owner: {kind: "character"}`. This follows
the native character reference within the observation rather than resolving a previously observed position.
Vehicle owners work the same way.

```json
{
  "query": {
    "selection": {"kind":"inventory","owner":{"kind":"character"}},
    "fields": ["name","count","quality"]
  }
}
```
