# Widget properties

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Select these paths in [`ui_read`](ui.md#selecting-fields) . Script attributes live under
[`gui.properties`](ui.md#existing-script-ui-attributes) . For an individual collection or string, use a
[selected read](ui.md#selected-collections-and-text-slices) .

## Control values

Supported controls also expose `properties`: `check_state` for checkboxes/radio buttons, independent stored
native `toggled` and `toggle_mode` flags for buttons, `selected_index` for dropdowns, and slider `value`,
`minimum`, `maximum` and `step`. Dropdown indices are zero-based. Null means no selection. Missing
properties are not false or empty values.

When property decoding is unavailable, the snapshot includes a reason and retains the basic tree.
`check_state` is the original native enum integer on both platforms, preserving every state without
converting it to a boolean or inventing a name. Do not assume a numeric mapping to state names. `toggled`
is returned even when `toggle_mode` is false. Script-controlled selection need not use automatic native
button toggling. A script element's `auto_toggle` is retained separately in `gui.properties`.

Progress widgets expose `properties.progress` with their raw `value`, lowercase native enum identifier
`direction`, and `has_text` flag. Values are not clamped or converted to a completion percentage. Unknown
directions use `unknown_<number>`. Non-finite values become null with `value_non_finite: true`. An
unavailable adapter is reported as `progress_unavailable_reason`. A slot's custom-painted health or
durability bar is not necessarily a progress widget.

Dropdown properties also include `options`, each with a zero-based `index` and `text`, plus `options_total`
and `options_truncated`. Empty labels are preserved. All observed options for each selected widget are
returned in native list order. Reported list and label truncation are independent. A selected index may lie
outside a returned page. If option metadata cannot be resolved, `options_unavailable_reason` is returned
instead of an invented empty list. Reading options does not open or change the dropdown.

Switch controls expose `properties.switch` with the raw `state_value`, its lowercase native `state`
identifier, and `allow_none`. Known state identifiers include `left`, `right` and `none`. Unknown values
retain their number and use `unknown_<value>`. These are positions, not booleans or gameplay modes.
Interpret neighboring labels in the returned tree, and use normal widget clicks to interact.
`switch_unavailable_reason` reports unavailable adapter metadata.

## Prototype identity and quality

Widgets that expose a prototype provider also return `properties.prototype`, with `name` (the internal
prototype name) and `native_type` (the prototype's native class). For example, an item slot can return
`{"name":"stone-furnace","native_type":"ItemPrototype"}` and a recipe slot can return `RecipePrototype`. An
absent `prototype` means no supported provider was observed.

A present object with null fields means the provider returned no prototype. This alone does not establish
that an inventory is empty. Names are bounded to 255 UTF-8 bytes, with `name_truncated` when shortened.
Native type text is copied in full, subject to representation and allocation checks. It has no separate
small field capacity. If provider metadata is unavailable, `slot_identity_unavailable_reason` explains the
failure. Do not infer quantity, quality or durability from the prototype name.

Native widgets that directly retain a supported prototype pointer or typed ID also use
`properties.prototype`. Starmap connection widgets expose their connection prototype, and achievement cards
expose their achievement prototype. Select these by the same observed `prototype.name` predicate used for
slots.

Use the ordinary `world_query` prototype catalog and requested attributes for connection endpoints,
location coordinates or other prototype details. The UI observation does not infer topology from screen
geometry. Missing metadata for these retained references or card state is reported by
`stored_identity_unavailable_reason`.

The same provider returns `properties.quality`, using the same name/type/truncation structure. It is the
quality prototype returned by the widget itself. Null fields mean the provider returned no quality. An
absent property means no supported provider was observed. Base prototype and quality are independent
observations, including for empty slots. This quality reference alone does not encode a comparison
condition.

Supported item-filter providers additionally expose `properties.quality_condition`: the native
`quality_index`, `comparison_value` and `comparison`, the game's original comparison string (for example
`≥`). Unknown enum values retain their number and use `unknown_<value>` as the string. The condition's own
`quality_name` is resolved from the current prototype registry.

`quality_lookup` distinguishes `present`, `null` and `index_out_of_range`. Names are limited to 255 UTF-8
bytes with `quality_name_truncated` when shortened. Indices are native data, not stable cross-session IDs
or action handles. The separate `quality` property preserves its provider's result: that provider may
return null for a non-equality condition even when `quality_condition.quality_name` is present.

Zero indices are preserved without inventing a default quality or an "any" state. An absent condition means
that no supported provider was observed, not equality. `quality_condition_unavailable_reason` reports
unavailable adapter metadata. This covers the common item-filter provider used by inventory and other item
slots. It does not claim every entity/signal filter or custom painter.

## Graphs and achievement cards

Native `agui::Graph` components expose `properties.graph`: `sample_count`, `minimum_value`,
`maximum_value`, `index_base: 0`, and `series`. Each series retains its zero-based `index`, original
`label` and ordered `values`. Empty and repeated labels and differing sample counts remain unchanged.
Values are the stored native floats.

They are not reconstructed from prototypes, pixels or graph formulas. Non-finite numbers use
`{"value_type":"non_finite_number","value":"nan"}`, `"infinity"` or `"-infinity"` instead of invalid JSON
numbers. Axis captions and formatted tick labels remain ordinary child widgets. Their formatting can differ
from the raw sample units. No formatter or tooltip callback is invoked to convert them. An absent graph
property means no supported graph component was observed. `graph_unavailable_reason` reports unavailable
adapter metadata.

Read a graph subtree through a live selector, then request a sample slice.

```json
{
  "selector": {"path":[{"axis":"descendant","match":{"native_type":"agui::Graph"},"position":1}]},
  "collection": {
    "source": "graph",
    "path": [{"property":"series"},{"index":0},{"property":"values"}],
    "offset": 0,
    "limit": 16
  }
}
```

Native achievement cards expose `properties.achievement` with `state_type: "AchievementState"`, raw
`state_value`, `shown_state_value` and the card's `in_sidebar` flag. These are the card's cached native
enums and context, preserving unknown values without inventing completion booleans or unlock eligibility.
Names, descriptions, any progress bars and explanatory messages remain original child widgets and text.
Global achievement history, a card's shown state and whether the current save can earn an achievement are
distinct observations. No combined status is inferred.

## Item state

Supported element providers expose `properties.element`. A returned `ItemStack` has its raw `count` and an
`item` object or null. Direct item providers return the item object itself. Item objects include native
type and raw `health`, plus `durability_left` or `magazine_left` when those native fields apply. Values are
not clamped or converted into bar percentages.

A non-finite field is null with `<field>_non_finite: true`. Native type text has no separate small field
capacity. Representation and allocation failures are errors. Null `element` means a supported provider
returned no object. An absent property means no supported provider was observed. A stack's null `item` does
not imply any health, durability or ammunition default. The observation never creates an item object to
fill in missing data. `element_unavailable_reason` reports missing adapter metadata.

## Icons and images

Supported icon buttons expose `properties.icons` with independent `normal`, `hovered` and `disabled`
values. Each non-null value contains an opaque `reference` and `identity_scope: "snapshot"`. Equal
references identify the same native resource within this response. They are not reusable action handles or
file-download endpoints. Null means no referenced icon.

A reference omitted by a native capture capacity has `reference: null` and `truncated: true`. The adapter
preserves the widget's own references without choosing a rendered state or substituting one icon for
another. An absent `icons` property means no supported component was observed. `icons_unavailable_reason`
reports missing adapter metadata. Image pixels, filenames, crops, colors and render layers are not
reconstructed. Use `screenshot` when missing visual information is needed.

Each referenced icon also has `name`: the game's utility-resource registration key when its existing lookup
can identify the resource, otherwise null. Names are copied verbatim, without adding a namespace or
deriving names from pixels or filenames. For example, a native button may report
`"name": "side_menu_production_icon"`. `name_truncated: true` reports a bounded name.
`icon_names_unavailable_reason` reports unavailable lookup metadata. Opaque references remain available
when names cannot be read.

Native image widgets also expose `properties.image`. Null means the widget holds no image. An absent
property means no supported image component was observed. A non-null value has the existing image object's
`native_type`. For `GuiImage`, `sprite` is the stored static sprite, using the same snapshot-local
references and optional game registration names as `properties.icons`. Null means no static sprite. Other
image types, including `GuiAnimation`, retain their original type without expanding frames or selecting a
sprite from an animation.

```json
{
  "image": {
    "native_type": "GuiImage",
    "sprite": {"reference":7,"identity_scope":"snapshot","name":"technology_white"}
  }
}
```

An unidentified resource has `name: null`. A dynamic image may return only
`{"native_type":"GuiAnimation"}`. `image_unavailable_reason` reports unavailable adapter metadata. No
pixels, animation frames, simulation initialization/update scripts or inferred media names are returned.
Simulation widgets remain visible in the tree by their native type. A widget type does not identify the
subject of its animation.

## Tooltips and script sprites

Widgets with a stored tooltip provider expose `properties.tooltip`. `status: "stored"` includes the
provider's original `title` and `text`, including empty strings, rich-text markers and line breaks.
`title_truncated` and `text_truncated` report bounded copies. An unsupported provider reports
`status: "unsupported_provider"`.

A failed stored-text read reports `status: "unavailable"`. An absent property means no stored provider was
observed or its metadata is unavailable. `tooltips_unavailable_reason` reports the latter. This does not
establish that hovering would show no tooltip: style defaults and dynamically generated tooltips are
outside this passive read. The reader never hovers, creates a tooltip or invokes a tooltip callback.

For script GUI elements, `gui.properties` preserves original `SpritePath` values such as `item/iron-plate`,
`recipe/iron-plate` or a mod's own identifier. Empty configured sprite strings remain empty. They are not
filled from a rendered fallback. `clicked_sprite` is an API configuration field, separate from a native
icon's `disabled` reference.

`tooltip` and `elem_tooltip` retain existing localization expressions or element descriptors without
generating hover content. These observations do not name every native image or expand image layers. The
same attributes are also available through [object inspection](inspection.md#script-gui-roots) , even
without native widget registration.

```json
{
  "query": {
    "selection": {
      "kind": "inspect",
      "target": {"kind":"player"},
      "path": [{"property":"gui"},{"property":"screen"},{"index":"my_frame"},{"index":"my_sprite_button"}]
    },
    "fields": ["sprite","hovered_sprite","clicked_sprite"]
  }
}
```

## Numeric overlays

Supported numeric overlays return `properties.number`: `draw_requested`, `value`, and, when drawing is
requested, `show_zero`, `unknown` and `infinite`. `value` is the raw numeric value before display
formatting. Its meaning follows the widget, such as stack quantity or a recipe's craftable count. A
suppressed, unknown or infinite number has a null value.

Non-finite numeric results also return null with `value_non_finite: true`. An absent `number` means that no
supported number interface was found. `number_unavailable_reason` reports unavailable adapter metadata.
`draw_requested` is the component's number-drawing preference, not effective visibility. Hidden components
may hold stale cached numbers. An inactive quickbar entry is not an inventory query. Custom-painted bars
are not standalone widgets. Element properties expose existing object fields, not reconstructed rendering
or implicit item defaults.
