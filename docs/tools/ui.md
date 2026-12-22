# UI reads and actions

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Use `ui_read` to find controls, then reuse the [selector](#ui-selectors) with [`ui_action`](#ui-actions) .
See [widget properties](ui-properties.md) for field meanings. If the game exposes the object directly,
[world queries](world.md) can read it without opening a window.

## UI observation

Start with a shallow tree to find the active windows.

```json
{"max_depth":2,"fields":["text"]}
```

Without a selector, the root is the current game UI root. Each match starts an independent subtree at
relative depth 0. Overlapping matches repeat their subtrees. An empty match returns empty `roots` and
`nodes`. The selector searches the complete live tree, even when returning only a shallow branch. An
incomplete search fails the call.

Nodes appear in flat preorder, parent before child. `roots` lists the returned root IDs. Only these nodes
omit `parent`. Use IDs to reconstruct this response. Every later request resolves its own path. When the
parent is known, `sibling_index` is the one-based native sibling position. Append a `child` step with
`match:{}` and that `position` to a live parent selector to inspect that child.

`max_depth:0` returns roots alone. A depth of 1 adds direct children. The default and effective maximum are
65535. At the boundary, `children_truncated:true` means real children were omitted. Leaves have no such
marker. Top-level `truncated` indicates depth omission anywhere in the tree. Text and properties have
independent truncation markers. Depth does not limit the width of a level.

### Visibility and geometry

`visible`, `render_enabled` and `hidden_by_search` describe only the widget's own flags
(`visibility_basis:"own_widget_flags"`). Interpret them alongside the parent relationships. Missing flags
may have a `visibility_unavailable_reason`. Hidden widgets may retain stale values.
`flagged_for_destruction` exposes the widget's own destruction flag when available.

Request `bounds:true` for geometry, including offscreen content. The default is `false`. Neither flags nor
bounds establish clipping or occlusion. Visibility does not filter reads or actions. A widget's own
`enabled` state is only one prerequisite for actions, which also check its ancestors and the active modal
UI.

### Selecting fields

Empty text is `text:""`. An unsupported accessor reports `text:null` and may include
`text_unavailable_reason`. Check for truncated text and type names before matching them.

Use `fields: []` to explore structure, script identity and each widget's own flags without optional
contents. Omitting `fields` captures all supported paths. The response echoes the requested paths in
`fields`. These paths correspond to fields in the response.

- `text`
- `properties.check_state`, `properties.toggled`, `properties.toggle_mode`, `properties.selected_index`
- `properties.value`, `properties.minimum`, `properties.maximum`, `properties.step`
- `properties.options`, `properties.prototype`, `properties.quality`, `properties.number`, `properties.progress`
- `properties.element`, `properties.icons`, `properties.quality_condition`, `properties.switch`, `properties.tooltip`
- `properties.image`, `properties.graph`, `properties.achievement`
- `gui.properties`, `gui.children`

For example, `fields: ["text", "properties.icons", "gui.properties"]` reads labels, image references and
the attributes selected by `gui_fields`. The response omits unrequested paths. Native text/prototype
predicates still read the values needed to resolve a selector. Other optional native properties are
collected only for the bounded selected nodes. Structure-only reads omit GUI child arrays. Read
`collection: {"source": "gui", "path": [{"property": "children"}], "limit": 64}` to page those
relationships.

### Example snapshot

```json
{
  "frame": 42,
  "state": "in_game",
  "truncated": false,
  "order": "preorder",
  "identity_scope": "snapshot",
  "max_depth": 65535,
  "roots": [0],
  "visibility_basis": "own_widget_flags",
  "nodes": [
    {"id":0,"depth":0,"type":"agui::Window","enabled":true,"visible":false},
    {
      "id": 1,
      "depth": 1,
      "parent": 0,
      "type": "agui::Switch",
      "enabled": true,
      "visible": true,
      "properties": {"switch":{"state_value":1,"state":"right","allow_none":false}}
    }
  ]
}
```

The child retains its own `visible: true` even when the parent reports false. IDs and the example state
value are observations, not reusable selectors or constants to assume in later snapshots.

## UI selectors

Use the same selector structure for `ui_read` and `ui_action`. Reads return every matched subtree. Actions
require one eligible target. `matched` marks directly selected nodes. Descendants are included without
becoming action handles.

A selector has one or more steps, without a separate step-count ceiling. Each step requires `axis` (`child`
or `descendant`) and `match`, whose optional predicates are `native_type`, `text`, `enabled`, `visible`,
`prototype` and `gui`. A step's `position` selects within each preceding context in preorder (parent before
descendants), following native sibling order.

`visible` accepts a boolean. Widgets with unknown visibility match neither value. String predicates contain
no null characters. Type and prototype predicates must be nonempty, while text may be empty. There is no
separate small byte-length ceiling. `prototype` takes a required `name` and optional `native_type`.

For example, `match: {native_type: "InventoryGuiSlot", prototype: {name: "stone-furnace"}}` matches that
identity in a live slot. All predicates are exact matches. Truncated identity fields cannot match. Add
ancestor or position constraints when the same prototype appears in several widgets. Native quality is not
a dedicated selector predicate.

Script attributes can be matched through `gui`. Overlapping contexts select each target once without
removing repeated nodes from observations. Selector resolution uses the complete live tree before
observation-depth projection. Unsafe or incomplete traversal is an error.

`match.gui` compares existing `LuaGuiElement` attributes, including those returned inside `gui.properties`.
Attribute names are direct in the predicate: `{"gui":{"name":"my_button","sprite":"item/iron-plate"}}`.
Object predicates recursively require the supplied fields. Arrays and scalar values match exactly.

For example, `{"gui":{"tags":{"opaque_key":12}}}` tests that stored value without interpreting the tag.
Nested readable API attributes can also be matched. Unavailable attributes do not match, null predicates
are rejected, and no methods or tooltip callbacks are invoked to evaluate predicates. Add native ancestors
or positions to distinguish repetitions.

## UI actions

To select an option, click the dropdown, read the expanded tree and click the option's live widget
selector. Existing options can be clicked outside the visible scroll region. Scrolling is not required.
Expanding a list makes its option widgets discoverable for selectors. A widget that has not yet been
created cannot be selected.

This click targets a button whose displayed text is `Settings`.

```json
{
  "action": "click",
  "selector": {"path":[{"axis":"descendant","match":{"native_type":"agui::TextButton","text":"Settings"}}]}
}
```

### Click and release

Use the text actually returned by your game, including its language. Add ancestor steps or a one-based
`position` to distinguish repeated controls. `click` supports left, right and middle buttons, optional
modifiers and a relative point within the widget. Click dispatch includes the corresponding button/modifier
state, so controls that consult the game's bindings can respond normally.

It does not require the widget to be under the OS pointer. Each click includes release. It does not leave a
held gesture for the next call. Click modifiers are `alt`, `control` and `shift`. `position: {x, y}` uses
fractions in 0 to 1, defaulting to the center.

### Text and keyboard actions

`set_text` takes a `text` value and respects the control's editing restrictions. When a slider has an
editable numeric field, prefer selecting that field and using `set_text` for precise entry. The agent
chooses the field from the observed UI. MCP does not infer a slider-to-field relationship or redirect
actions. `set_text` accepts up to 16384 Unicode scalar values, including line feeds. Other C0 controls
(U+0000 through U+001F) and malformed surrogate pairs are rejected. The widget's own rules can filter or
shorten the replacement.

`press_key` takes an uppercase key name from `input_bindings`, such as `TAB`, `ESCAPE` or `RETURN`, and
optional modifiers. It sends a complete press/release gesture, including in menus and paused games. Omit
`selector` to use current focus, or specify it to focus a widget first. Use `set_text` for character text.
Key gestures do not type text or hold a key across simulation ticks.

### Action limits

Direct widget dragging and scrolling are unsupported. If direct widget operations cannot express an
interaction, [viewport-positioned mouse input](input.md#input-timelines) is a fallback in a normally
running world. It follows current geometry and hit testing, so observe the UI before choosing coordinates
and verify the result afterwards. Nonempty `input` timelines require simulation ticks and are unavailable
in menus or paused worlds.

Selector-based actions require exactly one enabled target within the active modal UI. A successful call
returns `{"dispatch":"completed"}`. Check the changed state with `ui_read` or a screenshot before a
dependent action. In multiplayer the response may arrive before the synchronized update.

## Existing script UI attributes

When a native widget is registered to an existing `LuaGuiElement`, its `gui` object supplements the native
tree.

```json
{
  "index": 9,
  "name": "my_button",
  "type": "sprite-button",
  "parent": 8,
  "children": [],
  "properties": {
    "sprite": "item/iron-plate",
    "tooltip": ["my-mod.help"],
    "tags": {"opaque_key":12},
    "toggled": true,
    "auto_toggle": false
  },
  "read_status": {}
}
```

`index`, `parent` and `children` retain the game's script element indices, including zero when present.
They are separate from native node IDs and may refer to elements outside the returned native subtree.
Script and native ancestry can differ. Neither replaces the other. These indices are observations of
existing objects, not durable action handles. Names and types retain their API values, including empty
names and unknown types.

When `gui.properties` is selected, `gui_fields` selects readable `LuaGuiElement` attributes. Defaults are
`caption`, `tooltip`, `elem_tooltip`, `tags`, `style`, `sprite`, `hovered_sprite`, `clicked_sprite`,
`toggled`, `auto_toggle`, `number`, `elem_type` and `elem_value`. Use `[]` for no optional script
attributes, or `["*"]` for all readable attributes in the selected installation's API catalog.

The response echoes the expanded `gui_fields`. Unsupported attributes for an element report the game's
error under `read_status`. Nil attributes report `status: "nil"`. Missing values are not synthesized.

`gui_depth` is a nonnegative table expansion depth for each attribute value, default 8, with effective
maximum 65535. Nonempty tables at the depth boundary remain `depth_bound` references with
`children_truncated:true`. Empty tables stay empty. Ancestor cycles remain explicit `cycle` references.
Sharing between separate branches is preserved.

Plain table previews read stored entries without invoking indexing, iteration or length metamethods.
`gui.values_truncated:true` marks depth omission in that widget's attribute values. Selected GUI
collections also report `depth_truncated` independently of `has_more`. Lua objects remain shallow
references with their existing identity fields.

Further API inspection is available through `world_query`. Only the response envelopes' arrays are
standardized. Attribute table values retain the game's encoding, repetitions, original language and
rich-text/localization expressions. Tags remain opaque and are not promoted to native flags, action
capabilities or gameplay identities. `style` is an existing `LuaStyle` reference, not reconstructed
rendering.

These attributes require a loaded local world. When unavailable, native observations remain available with
`gui_unavailable_reason`. A widget without a registered script element has no `gui`. Many original game
windows are entirely native. Script attributes do not expose arbitrary mod-private state.

## Selected collections and text slices

Use `collection` with a selector resolving exactly one widget to read one value instead of a subtree. This
mode does not accept `fields`, `max_depth`, `bounds` or `gui_fields`. `gui_depth` still bounds returned GUI
value previews. `source` is `options`, `graph`, `gui`, `text`, `tooltip_title` or `tooltip_text`. `offset`
defaults to 0 and `limit` to 64. The result contains `native_type`, `source`, observation context and a
`collection` envelope.

For native dropdown options, `entries` retains zero-based `key` values and original label strings, with
`total`, `offset`, `has_more`, `truncated` and any `next_offset`. Reading a page does not open the
dropdown.

```json
{
  "selector": {"path":[{"axis":"descendant","match":{"gui":{"name":"options"}}}]},
  "collection": {"source":"options","offset":64,"limit":64}
}
```

To slice one option's label, add `path: [{"index": 64}]` with its zero-based native option index. In that
case, `offset` and `limit` count UTF-8 bytes of that label, and the result uses the string envelope below.

For `source: "graph"`, `path: [{"property":"series"}]` pages original series records, including each
retained label and its values. `path: [{"property":"series"},{"index":0},{"property":"values"}]` pages only
that series' numeric samples. Both use zero-based keys and the same collection envelope as options. An
invalid series index is an error. An offset beyond a collection's end returns no entries. Samples outside
the requested slice are not copied or transferred. These are native array pages, independent of widget-tree
depth.

For `source: "gui"`, `path` starts at the matched existing `LuaGuiElement` and accepts property/index steps
only, such as `[{"property":"items"}]` or `[{"property":"tags"},{"index":"opaque_key"}]`. Methods and
callbacks are not invoked. Tables and indexable objects return paged `entries` with original keys and
bounded value previews. Unavailable properties retain read status. Use `next_offset` for continuation
without changing the path. Plain-table numeric indices retain zero, negative and fractional keys. Native
API index operators enforce their own domains.

String sources return `value`, `value_type: "string"`, `unit: "utf8_bytes"`, `offset`, `total`, `has_more`,
`truncated` and any `next_offset`. This also applies when a GUI path reaches a string. Offsets must start
on UTF-8 character boundaries. Limits must fit the next character. Offsets at or beyond the end return an
empty value. Text sources read stored values only and do not invoke dynamic tooltip providers. Missing
values report unavailable status.

Every page is a fresh observation. Changing UI, table order or text can affect continuation. No historical
widget or string snapshot is retained between requests. Tree reads use live selectors and relative
`max_depth`.
