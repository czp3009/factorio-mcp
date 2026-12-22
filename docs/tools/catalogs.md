# Catalogs, recipes and research

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Use [`world_query`](world.md#world-queries) with a loaded world and local player. Use
[inspection](inspection.md) to discover readable attributes or follow object references. Prototypes,
recipes and technologies return all explicitly named matches by default. Other catalog queries default to
64 entries. Each page reads the current catalog in internal name order. Increase `limit` or use
`next_offset` to continue.

## Prototype catalogs

Use `selection: {kind: "prototypes", type: "item"}` to list prototype definitions. `type` can name any native
`LuaCustomTable` catalog attribute of `LuaPrototypes`, including equipment, tiles, virtual signals and space
locations. Inspect the `prototypes` root with `mode:"members"` to discover catalog names/types. Scalar catalog
entries retain their native value. `names` accepts a
nonempty list of distinct exact names for batch reads. `search` accepts a nonempty string and filters internal
names by a case-insensitive substring. Neither accepts null characters. Both may be combined. Unresolved exact
names appear in `missing_names`.

## Force recipes

```json
{
  "query": {
    "selection": {"kind":"recipes","names":["iron-gear-wheel","transport-belt"]},
    "fields": ["name","enabled","categories","energy","ingredients","products"]
  }
}
```

`recipes` reads the local player's force recipes, including their current enabled state. Optional
`selection.force` selects another force by name/index. `technologies` supports the same force selection. A
recipe prototype's `enabled` attribute describes its default definition instead. `categories` retains the
game's category collection.

Ingredient and product records retain the game's API fields, including amounts, probabilities and
temperature constraints when supplied. Localized names/descriptions are returned as untranslated
`LocalisedString` values. No translation request is sent. Related prototypes and groups are shallow typed
references. Native property discovery uses inspection `members`. Unavailable values retain nil/error
status.

Recipe names need not match product names. `product` and `ingredient` select recipes or recipe prototypes
containing at least one exact `{type: "item"|"fluid", name: "..."}` entry. They combine with names/search
and with each other.

```json
{
  "query": {
    "selection": {"kind":"recipes","product":{"type":"item","name":"iron-plate"}},
    "fields": ["name","enabled","ingredients","products"]
  }
}
```

A matching recipe does not establish crafting feasibility. Prototype `type`, `group` and `subgroup` retain
game-defined values. An item's type may be `item` while its `place_result` entity's type is `mining-drill`.
Groups/subgroups can be queried for labels, ordering, parent and subgroup references. Prototype reads also
expose `hidden_in_factoriopedia`, `factoriopedia_description` and supported `factoriopedia_alternative`
references. This is not full encyclopedia parity.

## Force and technology state

`selection: {kind: "force"}` reads the local player's force, including current/previous research, research
queue, progress and whether research is enabled. Its selection accepts optional `player` or `force`
name/index, mutually exclusive. Use `fields` to choose force properties. It returns one force and does not
accept `surface`, `offset` or selection filters. Use `technologies` for current-force technology objects
with names/search and normal catalog pagination.

```json
{
  "query": {
    "selection": {"kind":"technologies","names":["automation","electronics"]},
    "fields": ["name","researched","enabled","level","prerequisites","saved_progress"]
  }
}
```

`researched`, `enabled`, current level and saved progress remain separate native properties.
Prerequisites/successors are name-keyed dictionaries of shallow technology references. Prototype defaults,
force research state and recipe availability are distinct. None alone proves that an action can be
performed. Research effects can be read from the related technology prototype. Native nil and per-field
errors remain explicit, including an absent current research.
