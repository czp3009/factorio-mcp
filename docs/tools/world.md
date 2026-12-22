# World areas and entities

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Choose [`world_overview`](#world-overviews) for viewport summaries and grid aggregates or
[`world_query`](#world-queries) for precise objects. Both require a loaded world and local player. Use
[object inspection](inspection.md) for related values, [players and inventories](players.md) for character
and slot reads, or [catalogs and forces](catalogs.md) for definitions and research.

## World overviews

`world_overview` with no arguments summarizes the current native game viewport. It works in normal and
remote views, including while research or another UI covers the world. It returns the viewport's
client-content pixel dimensions, map bounds and surface index, plus the local player's controller and
physical context. UI occlusion is explicitly `not_evaluated`. World data may be hidden from the player and
is not remembered map-chart content.

The default `detail: "grid"` aggregates cells. `detail: "entities"` returns individual objects with the
same `attributes`, `read_status`, `details` and `detail_status` as entity queries. It accepts native
`fields`, [per-root reads](inspection.md#batched-relative-reads) , table `depth` and
`include: ["recipe", "fluids", "filters"]`.

`entity_limit` then applies to the entire area. Related objects stay references. This provides selected
configuration information without reproducing the game's ALT overlay or inferring what should be drawn.
Both modes accept additional native entity `filters`. Grid mode rejects `fields`/`include`/`reads`. Entity
mode rejects `cell_size`, `cell_limit`, `start_cell`, `group_by` and `aggregates`. In either mode, `depth`
bounds ordinary table values in fields or grouping keys.

Grid grouping defaults to `group_by: ["name", "type", "quality"]`. Choose distinct entity fields.
`group_by: []` produces one group per cell. Equal projected values group together regardless of table key
order. Missing and failed grouping reads remain distinct in `read_status`.

Numeric aggregation is opt-in, with distinct `{operation,field}` requests. Operations are `sum`, `min` and
`max`. MCP applies the same calculation to any requested field without selecting rules by entity type. For
example, `aggregates: [{"operation":"sum","field":"amount"}]` sums numeric observed amounts.

Each result retains `operation`, `field`, `numeric_values`, `nil_values`, `read_errors`,
`non_numeric_values` and `non_finite_values`. Excluded values do not enter the calculation. `value` is
absent when no numeric values were observed. An unrepresentable calculated value is omitted with
`value_non_finite:true`. These exclusions and scan truncation prevent an aggregate from being treated as a
complete total. No field is summed automatically. Grouping and aggregates are grid-only.

Both modes accept `name` and `type`, each a string or a nonempty list of distinct strings. Native types
match mod entities too. Entries in one list are OR. Name and type conditions combine with AND. No category
is expanded automatically. For instance, `transport-belt`, `underground-belt` and `splitter` are separate
native types.

```json
{
  "detail": "entities",
  "type": ["transport-belt","underground-belt","splitter","mining-drill"],
  "fields": ["name","type","position"],
  "include": ["recipe","filters"]
}
```

### Grid pages and scan limits

With `detail` omitted or set to `grid`, supply an area to inspect it without moving the camera.

```json
{
  "area": {"left_top":{"x":-16,"y":-16},"right_bottom":{"x":16,"y":16}},
  "cell_size": 4,
  "entity_limit": 64
}
```

An explicit area may also specify `surface` by name or positive index. Otherwise it uses the current
controller's surface. Coordinates must be finite and within ±1,000,000 tiles. Areas must have positive
dimensions. `cell_size` is a positive integer. It defaults to at least 32, enlarged as needed to fit within
16 rows and 16 columns. Partial edge cells retain their actual bounds.

`cell_limit` defaults to 256 returned cells. If cells remain, `next_cell` contains the inclusive zero-based
`{row,column}` for `start_cell`. Continue with the original explicit `area`, `surface` and `cell_size`.
Default-viewport queries must first be repeated with explicit bounds and cell size. Order is row-major,
with columns increasing first. `total_cells` counts the entire grid, including grids larger than a signed
32-bit count. A page's `truncated` also includes partial entity scans. Only `next_cell` indicates remaining
cells. Each page reads current world state.

The row-major `objects` array contains cells with zero-based `row`/`column`, map `area`, `entity_groups`, a
center `tile_sample`, and `coverage`. Each group contains the original grouping values in `attributes`,
their `read_status`, `count` and requested `aggregates`. Spatial discovery uses collision candidates, then
assigns only entities whose centers lie within the cell's half-open bounds.

Groups sort by a structural key of the original grouping values and read statuses. The center tile is one
sample, not the entire cell's terrain distribution. Coverage reports counts of intersecting chunks that are
generated, charted and currently visible. The sample's availability remains explicit in ungenerated
terrain. Reads do not generate chunks.

`entity_limit` defaults to 64 candidates per cell, or per whole area in entity mode. Increase it to inspect
more candidates. There is no separate overall candidate-scan budget. Lookahead detects truncation.
`entity_scan` is `complete` or `partial`, and per-cell and overall `truncated` flags identify incomplete
enumeration. Group counts and numeric aggregates in a partial cell cover only observed members. A boundary
candidate can consume a cell's requested limit even when its center belongs to another cell.

Viewport coordinates use the game's conversion, including camera offsets and fixed-point rounding.
`viewport.area` describes pixel edges `(0,0)` through `(width,height)`. It may differ from an explicit
queried `area`. If a native viewport is unavailable, explicit-area queries still run and return its
availability reason. Default-viewport queries fail instead of inventing camera state. Use `world_query` for
individual objects and additional properties.

## World queries

`world_query` takes one `query` object and reads a loaded world without moving the player or opening entity
windows, including on another surface or while another UI window is open. All selection, projection and
read options belong inside `query`.

```json
{
  "query": {
    "selection": {"kind":"entities","position":{"x":0,"y":0},"radius":16},
    "fields": ["name","type","position","quality","health"],
    "limit": 64
  }
}
```

Use `kind: "tiles"` for tiles or `kind: "player"` for the injected client's own player. Spatial selections
can instead use `area: {left_top: {x, y}, right_bottom: {x, y}}`. Entities can also filter by a
current-world `unit_number`. Combine that number with a position or area for entities the game does not
index directly. A number alone uses the game's limited unit-number index.

Failed lookup is an error because it does not prove the entity is absent. Spatial unit-number resolution
scans the selected area completely. Spatial selections also accept exact `name` and `type` filters for
entities, each as one string or a nonempty list of distinct strings. Entries within a list are OR, and
name/type conditions combine with AND.

For example, `"type":["transport-belt","mining-drill"]` selects either native type, including mod
prototypes. Underground belts and splitters have their own native types. This query selects belts,
underground belts, splitters and mining drills in one area.

```json
{
  "query": {
    "selection": {
      "kind": "entities",
      "area": {"left_top":{"x":0,"y":0},"right_bottom":{"x":32,"y":32}},
      "type": ["transport-belt","underground-belt","splitter","mining-drill"]
    },
    "fields": ["name","type","position"],
    "limit": 128
  }
}
```

Additional `selection.filters` pass native `EntitySearchFilters` such as `force`, `quality`, `ghost_name`,
`to_be_deconstructed` or `has_item_inside` to the game. They cannot override geometry, `name`, `type` or
the result limit. Unknown filter names fail against the installed runtime API instead of being silently
ignored.

### Filters and spatial limits

Filters apply before the result limit. Check truncation and narrow the area when necessary. A bounded
response does not promise every matching entity in a dense area. Each `name`/`type` filter string is
nonblank and contains no null characters. Coordinates must be finite and within ±1,000,000 tiles.
`query.surface` accepts a nonempty name or positive index and defaults to the current controller's surface.

Results include the observation tick, controller/physical positions, truncation and per-property nil/error
status. Entity point/area queries use collision geometry. Radius queries use entity centers. Tile queries
round to containing/intersecting cells. These are **live world reads**, which may include hidden entities.

Chunk visibility/charting flags distinguish them from what the player can currently see. Results are not
remembered map-chart data. Queries do not generate chunks. Spatial `limit` defaults to 128 and can be
increased. Exact `unit_number`, player/force/entity-reference selections and one-tile reads reject `limit`.
They already select at most one object.

Areas require positive dimensions and radius must be finite and nonnegative. `fields` accepts distinct
native readable property names, including names outside the branch defaults. Discover applicable attributes
with inspection `members`. Absent/unsupported reads remain explicit nil/error statuses. `fields:[]` omits
optional attributes while retaining identities and requested `reads`.

Related objects are shallow references. Follow [paths](inspection.md) to inspect inventories and
prototypes. Entity order is unspecified. Tile order is row-major. `candidates_observed` is not an entity
total when the result is truncated. Use the containing world's identity scope when retaining entity unit
numbers across calls.

Player and surface numeric selectors accept positive unsigned 32-bit API indices. Entity `unit_number`
accepts positive unsigned 64-bit integers exactly representable by the game's Lua number type.
Nonrepresentable integers fail before execution. Above 2^53, only appropriately spaced integers are
representable. Clients must preserve the requested integer instead of rounding it during JSON encoding.

### Completeness and depth

Spatial results report `selection_complete`: false means matching entities or selected tiles were omitted
by the count bound. They have no `has_more`, offset or continuation position. Choose a smaller area,
stronger filters or a larger count for another current observation. Calls do not share a frozen snapshot.
Tiles are returned in row-major order, x first. `total` is the rounded rectangle's tile count and may
exceed a signed 32-bit count. `candidates_observed` is the observed candidate count, not an entity total
for an incomplete scan.

`depth` controls ordinary table-valued attributes, starting at 0 for each selected value. The default is 3
and the effective maximum is 65535. Nonempty boundary tables carry `reason:"depth_bound"` and
`children_truncated:true`. Empty tables remain empty and cycles become references. `depth_truncated:true`
marks nested depth omission and contributes to top-level `truncated`, independently of
`selection_complete`.

Native object references remain shallow. Non-finite numbers and unsupported Lua value kinds have explicit
observation markers. Unsupported table key kinds report read errors rather than silently dropping entries.

### Entity configuration and related objects

Entity and character/vehicle selections accept `include` with any distinct subset of `recipe`, `fluids` and
`filters`. These return separate `details` entries with per-entry nil/error information in `detail_status`.

- `recipe`: configured recipe and quality references. A missing recipe is explicit. It does not imply craftability.
- `fluids`: native fluid-name to amount dictionary. Use object inspection for individual storage temperatures,
  capacities, filters and connections. Discover the available properties and methods with `mode: "members"`.
- `filters`: native slot count, indexed filters, mode flags and per-property/per-slot errors. Unsupported
  filters/modes are not inferred from the entity's name.

```json
{
  "query": {
    "selection": {"kind":"entities","position":{"x":10,"y":20}},
    "fields": ["name","status","crafting_progress"],
    "include": ["recipe","fluids","filters"]
  }
}
```
