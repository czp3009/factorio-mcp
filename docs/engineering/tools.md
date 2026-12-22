# Tool implementation

[Source map](../../development.md#source-map) / [Repository instructions](../../AGENTS.md)

Use these rules to design and review shared tool behavior. The [public reference](../../tools.md)
describes arguments and results. [Native boundaries](native.md) cover metadata, IPC and cleanup.

## Choosing an API

- Prefer the game Lua API for every tool's game-facing behavior. Check its documented contract and actual execution
  path before using game C++ or lower-level framework APIs. Reuse common Lua implementations wherever the API can
  provide the required behavior and synchronization. An existing native implementation is not a reason to bypass
  a suitable Lua API. Document concrete capability gaps before falling back. Input may require the game's SDL or
  other framework layer. This does not authorize OS input simulation or replacing normal input with world mutation.
  For chat, existing-history reading and normal synchronized player-message submission remain required. Local
  console printing and manually raising script events are not substitutes for those behaviors.
  Read tools should use existing-object Lua observations wherever available. Assess actual state effects when an
  API's read-only behavior is uncertain. For Lua writes, trace the call path to a permitted synchronized execution
  mechanism and verify authoritative local-server effects and full CRC. A game-thread/frontend/tick callback alone
  proves neither replication nor freedom from desynchronization. Do not call a mutating Lua API only on one client.
- Do not use console commands, RCON or server administrator privileges for product behavior. Do not replace normal game
  action submission with unsynchronized world mutation. Do not replay mutations after an uncertain result.

## Synchronized state

- For writable paths, validate authoritative local-server effects and force a full CRC. Read-only-looking Lua APIs
  can still mutate serialized state. Synthetic `LuaInventory.can_insert` and client-only translation requests previously
  caused desynchronization and must not be reused as passive queries. Force statistics getters can lazily create
  serialized statistics and are not passive merely because their names start with `get_`. Existing statistics
  wrappers can also allocate serialized counters when their documented readable count attributes or methods are
  accessed. Observing a wrapper reference does not establish that its data reads are passive.
- Confirm authoritative effects on the [isolated local server](../testing/run.md#local-multiplayer-acceptance).
  Keep all such verification outside product behavior.

## Structured observations

- Act as a transparent observation/action adapter. Do not interpret game rules, workflows or the meaning of UI hierarchy
  or properties. Knowing native types and accessors for safe traversal, serialization and dispatch does not authorize
  deriving gameplay conclusions or replacing native values with inferred defaults. Expose each widget's own flags
  without propagating ancestor state, computing effective visibility,
  inventing semantic roles or dropping containers by type. Agents interpret the returned data and parent relationships.
- Develop observation coverage through API-metadata-driven reads plus generic native data inspection. Prefer shared
  readers for documented Lua objects and ordinary stored native values, containers and references over growing
  catalogs of gameplay or widget-specific interpretations. Native inspection still requires validated layouts,
  ownership and safe-point execution. It must not invoke arbitrary getters, formatters or callbacks. Where the API
  omits useful retained UI data, small component adapters may expose those original values through the shared
  observation contract. Use their findings to improve reusable native codecs without promising unrestricted
  reflection or treating every native field as safe or useful to expose.
- High-frequency player, inventory and catalog reads may use dedicated selectors or tools when they materially reduce
  calls or context. Prefer extending an existing coherent query contract. Read native references, properties and
  registries without vanilla-name tables, assumed inventory sizes or inferred crafting/research/action eligibility.
- Design direct structured tools to cover ordinary information reads across the game, not just machines or currently
  supported world fields. Agents should not have to navigate windows one by one to gather ordinary state, configuration,
  contents, catalogs or statistics. Missing ordinary reads are query-coverage gaps to address, not a reason to make UI
  navigation the normal workflow. Prefer coherent, discoverable queries and bounded expansion over a tool per fact.
  Reserve UI-based inspection primarily for interface state, unusual information or mod-specific content without a
  supported direct reader. Preserve safe-point execution and raw values. Do not infer missing facts or promise access
  to all mod-private state.
- Summary tools may group observed properties and perform general calculations, like database aggregation.
  Let arguments select grouping fields and numeric operations, with documented generic defaults. Never choose
  aggregation rules from entity types, prototype names or gameplay meaning. Report bounds, truncation and excluded
  values explicitly. Ordinary observation tools still preserve individual values and repetitions.

## Bounds and transfer

- Prefer complete default reads for small loaded registries and member catalogs, retaining optional filters and
  pages when useful. A finite type does not by itself establish a small practical collection. Let callers choose
  larger query result counts through positive `limit` values, with modest defaults for potentially large
  collections and recommendations rather than fixed business-level maxima. Use pages or bounded UI subtrees where
  their source structure supports continuation. Do not retain hidden scan or projection budgets that
  defeat a larger requested result. Preserve integer, memory, identity and lifetime validation. Prefer chunked
  transfer of owned observation copies. Where fixed storage remains necessary, use a practical larger capacity and
  report exhaustion explicitly. Keep each observation in its existing safe point, without cross-tick collection.
  Use native indices, ordering or existing continuation positions for paging.
- Bound snapshots by the request and report truncation. Generated UI node IDs and opaque image references are
  snapshot-local. Native game identifiers retain their original scopes. Preserve unknown types and unsupported
  properties instead of inventing semantic state, visibility or action capabilities.
- Apply observation selection and truncation inside the resident game process, before IPC transfer to MCP. Do not
  transfer complete observations merely to apply count, depth, field or text-slice limits in the MCP process.
  MCP-side selection is permitted when required by stateful semantics or another concrete constraint. Document
  that reason and keep the transferred observation as narrow as those semantics allow.

## World selections and tables

- Keep world spatial selections as independent count-bounded observations, without result cursors. Exact single
  objects and inspect values do not accept collection counts or offsets. Return explicit field/name selections in
  full by default. Reserve paging for actual collections, member catalogs and string slices. Resolve paths before
  depth-limited value projection. Apply one plain-table depth/cycle policy, preserve shared branches and empty
  boundary leaves, and distinguish native references from omitted children. Report spatial selection completeness
  independently of nested omission and collection continuation. Observe ordinary tables through stored keys/values.
  Do not classify them by an `object_name` data field or invoke their indexing, iteration or length metamethods.

## Original data and image identity

- Preserve human-readable game text in its original language and form. Do not translate, interpret or rewrite it
  for the agent. Preserve opaque values when reading and passing them back. Format encoding, bounded reads and
  reported truncation remain necessary. Use stable IDs and structured values for programmatic behavior rather than
  interpreting display text. `input_bindings` maps control IDs to bindings without localized names or descriptions.
  UI text and existing localization expressions remain available as supplied by the game.
  Preserve chat-specific text, rich-text markers, links and game-generated formatting unchanged as well. Do not
  interpret, expand, normalize or recreate them. Encoding and explicit bounded truncation still apply.
- Keep UI observations focused on structured contents, native state and game-provided image identifiers or references.
  Prefer logical icon identifiers such as `item/iron-plate` or `utility/close` when the game retains them. Never infer
  them from filenames or pixels. Do not reconstruct rendering, expand image layers or process image contents for
  ordinary tools. For animated or dynamic UI media, return directly retained identifying metadata only. Do not
  expand frames or return associated initialization/update scripts. Omit identities that require costly inference.
  Use `screenshot` as an optional fallback for missing visual information.
- Simplify processing and presentation across the shared contract and both platforms together.
  Remove obsolete helpers and unused abstractions, including those in the Windows reference implementation.
  Retain original values, text, relationships and repetitions. Do not deduplicate observations for
  presentation or adapt them to a gameplay workflow. The agent interprets the observations.

## Widget lifetime and traversal

- Read-only UI snapshots must execute at the verified frontend safe point, after GUI logic and before rendering/worker
  work. Reacquire the root on each frame. Do not retain borrowed widget pointers across frames or world changes.
  Unfinished action cleanup may own stable native lifetime-reference records after their registration, invalidation
  and release behavior is verified. Reacquire their current targets at each safe point and validate the current root
  and tree. An address reused by a new widget must not revive a destroyed target. Retain these records on cleanup
  failure and release them before successful detach.
- Resolve selectors against the current root on every call. Keep UI reads stateless without reusable
  handles or generated cross-call locators. Return independent parent-first subtrees with each selected root at
  depth 0. No selector means the actual UI root. Bound tree expansion by relative depth rather than a node-list
  prefix. Mark omitted children only when real children exist at the boundary. An actual leaf has no truncation
  marker. Keep field projection optional. Detect cycles through identities on the active ancestry path, without
  deduplicating shared branches. Use iterative native traversal and a high hard depth fallback. Reaching that
  fallback behaves like an explicit depth request and does not cause a depth-exceeded error.
- Prefer shared UI interfaces for observation and actions, without interpreting inventory, crafting or machine
  workflows. Component-specific adapters may expose otherwise unavailable visible properties such as item identity,
  count or durability. Keep these as UI properties and retain generic widget operations.

## Input and UI dispatch

- Input execution supports keyboard and mouse only on every platform. Do not implement controller/gamepad input.
  Use independent concurrent timeline entries with inclusive relative tick intervals and closed input ownership.
  Preserve overlapping entries. Same-button holds share ownership until the final active holder ends. World positions
  retain exact coordinates unless explicit tile-center snapping is requested. Project them using the current view.
  Release the buttons pressed by MCP, including after cancellation or dispatch failure. Preserving keys already held
  by the user is outside this contract. Do not add prerequisite user-input ownership detection.
  Keep `input_bindings` focused on keyboard/mouse slots. Controller-binding observation is not required and must
  not become a prerequisite for platform support. Native controller readers may still supply static evidence needed
  to distinguish keyboard/mouse fields. This does not authorize controller execution.
- Resolve action selectors against a complete live traversal at the UI safe point. Use widget event handlers rather
  than OS input. A successful dispatch is not a guarantee of gameplay effects. Verify effects separately in acceptance.
  Finite mouse gestures must also release any native GUI capture they acquire, including capture transferred to another
  widget. Widget-level mouse-up alone does not prove GUI bookkeeping was cleared. Revalidate lifetimes after callbacks.
  For selected observations, resolve the selector before collecting bounded optional properties so unrelated widgets
  cannot consume the selected subtree's resource budget. Keep both phases within the same safe point.
  Apply UI field selection before optional native capture. Structure-only reads preserve identity, hierarchy and
  own flags without collecting optional text, options, tooltips or script properties. Selectors may still read
  their required predicates. Keep field paths generic and aligned with the returned native/script structure.
- Distinguish persistent toggles, such as Alt display mode, from transient held-key state. Base input cleanup assertions
  on verified key-state fields or behavior. A setting remaining enabled after a restart is not evidence of a held key.

## Completion and failure

- Action completion reports client dispatch/execution progress and cleanup, never server acceptance, delivery or
  fulfillment of gameplay intent. Network latency and client prediction rollback can change or undo observed effects.
  Design every tool assuming the player is not operating the game concurrently. Errors, failures and unexpected
  results caused by concurrent player actions are outside the contract. Do not add interference detection,
  arbitration, restoration or compensating actions for them. MCP work must still satisfy its own lifecycle,
  cancellation, native lifetime and cleanup requirements.
  Apply this contract to every action, including chat. Return after local submission and required cleanup, without
  waiting for a server acknowledgement or resulting state. Verify effects in acceptance tests only. Do not add runtime
  effect polling, retries or compensating actions to achieve an outcome.
