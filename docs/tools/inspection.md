# Object inspection and batched reads

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Use `world_query` with `query.selection.kind` set to `inspect` to explore a target. Use
[batched reads](#batched-relative-reads) to apply several paths to each selected object in one observation.
Both forms require a loaded world and local player. See [world queries](world.md#world-queries) for spatial
selections and field projection.

## Targets and modes

Specify a `target`. Supported roots include `game`, `prototypes`, `defines`, ordinary entity/player/
character/vehicle/physical_vehicle/force selectors, `surface` with an optional name,
`planet`/`recipe`/`technology` with a name, or `prototype` with catalog `type` and `name`. Entity targets
must resolve exactly one entity.

Optional `player` selects player references or the force used for a recipe/technology. `force` selects a
force by name/index for force, recipe and technology targets, mutually exclusive with `player`. `game`
provides roots such as players, surfaces, forces and the train manager. `prototypes` exposes the native
prototype registry. `defines` exposes the game's stored enum tables, including inventory indices and status
codes. No mod or vanilla-name catalog is inferred.

Choose a `mode` for the value at the end of the path.

- `members`: discover admitted passive attributes and query methods, including shipped API descriptions, parameter
  and return metadata, subclass restrictions and index/length/iterator capabilities. Optional `search` filters native
  member names by a case-insensitive literal substring before paging. Availability in metadata does not mean
  a property applies to the current concrete object.
- `values` (default): read the specified `fields`, or all admitted passive attributes of a native object when omitted.
  Without `fields`, a selected plain table or scalar is returned as `value`, bounded by table depth. Explicit fields
  read stored properties of a plain table. `fields:[]` omits optional values/attributes. No entry paging or attribute
  count is applied. Native errors and nil values remain explicit. Select distinct field names.
- `entries`: page a returned table or indexable collection. Each entry has its native `key`, bounded value preview,
  and any read status. Keys sort by native scalar type/value. Array-like objects use one-based indices. A fresh
  `LuaChunkIterator` from `get_chunks` can also be consumed: entries have one-based ordinal `index` values, and
  `total` is present only after exhaustion. Calls recreate the iterator. Offsets are not persistent cursors.
- `slice`: read a string reached by the target/path, using `offset` and `limit` as UTF-8 byte positions/counts.
  The result preserves bytes and reports `value`, `total`, `unit: "utf8_bytes"`, `truncated` and any `next_offset`.
  Offsets must start on a character boundary. The limit must fit the next character. Continuations never split a
  character. Offsets at or beyond the end return an empty value.

## Paths and method calls

Use `selection.path` to follow an ordered path from a freshly resolved target, without a separate
step-count cap. Each step is exactly `{"property":"name"}`, `{"index":1}` (or a string key), or
`{"method":"get_recipe","arguments":[],"result":2}`. Methods come from a restricted passive-query set.

Arbitrary Lua, mutation methods, insertion-capacity probes and statistics reads that can create missing
serialized data are not accepted. A documented readable attribute or a `get_` method name alone does not
establish passivity. `arguments` contains positional JSON data matching the selected method's signature.
`result` is a positive one-based return position and defaults to 1. Omit trailing optional arguments. Paths
and argument data must fit the request buffer. Actual API contracts still apply.

```json
{
  "query": {
    "selection": {"kind":"inspect","target":{"kind":"entities","position":{"x":10,"y":20},"unit_number":123}},
    "mode": "members",
    "limit": 32
  }
}
```



```json
{
  "query": {
    "selection": {
      "kind": "inspect",
      "target": {"kind":"entities","position":{"x":10,"y":20},"unit_number":123},
      "path": [{"method":"get_recipe"}]
    },
    "fields": ["name","ingredients","products","enabled"]
  }
}
```



```json
{
  "query": {
    "selection": {
      "kind": "inspect",
      "target": {"kind":"entities","position":{"x":10,"y":20},"unit_number":123},
      "path": [{"method":"get_fluid","arguments":[1]}]
    },
    "mode": "entries"
  }
}
```

Fluid storage indices range from 1 through the observed `fluids_count`. Inspect `get_fluid_capacity`,
`get_fluid_filter`, `get_fluid_box_neighbours` or `get_fluid_box_pipe_connections` with the same index.
`has_fluid_segment` and admitted `get_fluid_segment_*` methods expose existing segment observations. No
fluid mutation methods are admitted.

## Pages and table depth

Only `members`, `entries` and `slice` accept `offset` (default 0) and `limit`. `members` returns the
complete catalog unless a count is supplied. `entries` defaults to 64 and `slice` to 4096 UTF-8 bytes.
`values` rejects both parameters. Paged results report `has_more` and `next_offset` when more entries/bytes
remain, plus `total` when the collection size is known.

Continuation is also available on the outer result. Properties returning native objects remain references:
continue the path to inspect them. After resolving the path, the selected plain value, each attribute or
each collection entry starts at preview depth 0. `depth` controls its expansion (default 3, effective
maximum 65535).

Nonempty boundary tables remain `depth_bound` references with `children_truncated:true`. Empty tables stay
empty. Ancestor cycles are `cycle` references, while shared branches are expanded independently. Plain
table previews read stored entries without table indexing, iteration or length callbacks. An ordinary
`object_name` key remains data.

`depth_truncated:true` reports omitted nested children and contributes to `truncated`, even on a final
collection page with `has_more:false`. There is no separate per-table entry count, string length or total
preview-value budget. Indexed lengths must fit a 32-bit signed integer. This interface exposes supported
native data, not arbitrary mod-private state, and does not compute game eligibility.

Index steps preserve string keys, including empty strings and embedded NUL, or finite numeric keys,
including zero, negative and fractional plain-table keys. An indexed native object still applies its own
API rules.

## Batched relative reads

`query.reads` is an ordered array of independent relative reads. It applies to each selected entity,
generated tile, player, force, catalog value, inventory kind or inventory slot. Ungenerated tile
placeholders have no live object to read. With `inspect` in `values` mode it applies to the available
selected root.

In `entries` mode it applies to each selected entry before its value becomes a shallow reference. Each read
has `path` (default `[]`), `mode` (default `values`) and its own projection/depth or collection/text
bounds. Reads cannot contain further `reads`. One path error produces that read's `read_status`, preserving
the other reads and their order. Repeated paths and values remain repeated. All selected roots and reads
observe the same safe point.

This batch reads recipes, output contents and module contents for every selected machine in one call.

```json
{
  "query": {
    "selection": {
      "kind": "entities",
      "area": {"left_top":{"x":0,"y":0},"right_bottom":{"x":32,"y":32}},
      "type": "assembling-machine"
    },
    "fields": ["name","crafting_speed","products_finished"],
    "reads": [
      {"path":[{"method":"get_recipe"}],"fields":["name","ingredients","products"]},
      {"path":[{"method":"get_recipe","result":2}],"fields":["name"]},
      {"path":[{"method":"get_output_inventory"},{"method":"get_contents"}]},
      {"path":[{"method":"get_module_inventory"},{"method":"get_contents"}]}
    ]
  }
}
```

Rows for native objects retain their `reference`. Scalar catalog values and empty inventory slots need no
reference. Available selected roots add ordered `reads[]`. A read returns attributes, `value`,
entries/members, a slice, explicit `availability:"nil"` or a read error. Its public path preserves the
original arguments. Native runtime `object_name` values remain unchanged.

`api_class` records a declared documented interface when the concrete runtime class has no separate
metadata. This type information follows documented properties, method returns and container entries. It
does not guess concrete class aliases or game meaning.

Native references remain references regardless of depth. To read a related object's properties, extend its
path or add a relative read. Raising depth expands ordinary tables only. Native empty tables retain the
game's `{}` encoding. Only MCP envelope arrays such as `objects`, `reads`, `entries` and paths normalize
empty arrays to `[]`. Nested truncation contributes to the overall `truncated` flag but never turns a
complete spatial selection into an incomplete one or creates a spatial continuation.

The same paths cover quality-dependent prototype methods, blueprint entities/tiles/tags, schedule records
and wait conditions, train-manager collections, transport-line contents, surface properties and generated
chunks. Discover their applicable signatures with `members`. No UI navigation, player reach check or
workflow interpretation is added.

Force statistics getters and `LuaFlowStatistics` count attributes/methods are unavailable because they can
allocate synchronized game state when the underlying statistics are empty. Safe statistics references and
their native identity remain observable. This does not promise access to their counters.

## Script GUI roots

For script GUI elements exposed to the selected Lua context, `ui_read` returns selected attributes
alongside native widgets. Use this inspection path for additional object traversal or script elements
without native registration. This path reaches a named radio button inside a named screen frame.

```json
{
  "query": {
    "selection": {
      "kind": "inspect",
      "target": {"kind":"player"},
      "path": [{"property":"gui"},{"property":"screen"},{"index":"frame_name"},{"index":"radio_name"}]
    },
    "fields": ["name","type","state"]
  }
}
```

These roots expose script GUI elements, not the complete native interface tree. Use [ui_read](ui.md) for
that tree.
