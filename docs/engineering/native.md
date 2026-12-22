# Process boundaries and resident lifetime

[Source map](../../development.md#source-map) / [Repository instructions](../../AGENTS.md)

Use these rules for attachment, injection, command ownership, process exit and cleanup. For observation
and input semantics, see [Tool implementation](tools.md).

## Client ownership

- Product code does not launch, terminate, restart or otherwise manage the Factorio process lifecycle. Attach targets an
  existing fully initialized client. Reject initial startup loading. Process-launch helpers belong only in tests.
- `status` takes no parameters and never injects. `attach` takes exactly a PID or process name. Ambiguous names fail.
  `detach` is repeatable. An inert retained resident library is permitted after hook removal.
- Check target liveness before functional calls and reconcile exit during an operation. Process exit and detach must
  share cleanup, release local resources and reset the attachment without waiting for a dead resident. Event-driven
  OS exit notification is optional per platform. Platforms without it may detect exit on the next tool call. Do not
  add background polling or treat a still-running, unresponsive process as exited.
- Do not infer a running simulation from world presence, absent tick callbacks or UI appearance. Report unobserved pause
  state as unknown until a validated source exists.
- Keep stdio and HTTP sessions separate from the shared attachment. A new MCP reports detached until explicit attach,
  even when a resident exists. Do not version the resident wire contract or implement cross-build compatibility.
  Updating factorio-mcp requires restarting Factorio before attaching again. Document this usage requirement.

## Command ownership and cancellation

- Keep queues, lifecycle and cancellation policy in Kotlin. The resident stays small and nonblocking, with fixed
  command ownership and request-sized observation storage. Owned result copies may survive their safe point for
  chunked transfer. Borrowed game objects may not. Retire these copies before the next command or successful detach.
  Native wire notifications must never wait for MCP to consume a result.
- A newly acquired IPC mutex does not imply the resident is idle. MCP may have died after admission. Reconcile the
  outstanding resident command before writing another payload. Never replay or overwrite an uncertain mutation.
- All admitted work finishes or cleans up cooperatively. Detach aborts admitted and waiting observations, waits for their cleanup, removes hooks and then releases the attachment. Do not cancel handlers in a way that drops a live caller's
  terminal abort result.
  If native unhook or local resource cleanup fails, retain ownership so detach can retry. Do not report successful
  detachment or discard the original failure before cleanup has completed.
- Do not add tool execution timeouts. Test watchdogs are allowed. Automatic HTTP disconnect cancellation is optional
  until verified end to end. Do not claim it follows merely from response cancellation.
- Admit only one screenshot capture per MCP process. Explicit screenshot cancellation stops the current capture
  and waits for cleanup without starting another. Repeat cancellation while idle remains successful.

## Metadata and ABI

- Read the selected executable's matching developer PDB on Windows and ELF/debug/unwind information on Linux before
  injection. Resolve symbols and unwind ranges dynamically.
  Do not use address tables, hardcoded game object offsets, version allowlists or instruction fingerprints.
- Game member locations may be resolved dynamically from the target PDB. Validate declaring types, member types,
  widths and bounds before reading them. Never substitute a remembered offset when metadata is missing or incompatible.
  Resolve virtual-method positions from the same matching debug metadata as well. Never encode a researched vtable
  slot or infer one from declaration order. File-format constants, documented external SDK ABI constants and synthetic
  fixture layouts are not game offsets. SDK identity must still be connected to the decoded game data flow before use.
- On Linux, when matching debug information lacks game type layouts, derive necessary member and virtual-method
  locations from the selected executable's symbols and bounded, decoded machine instructions, with matching RTTI
  and vtable data where available. Validate receiver provenance, access widths, object bounds and the required ABI
  before use. Reject ambiguous or unsupported code shapes. This exception permits dynamic binary analysis, not
  remembered game offsets, version address tables, instruction fingerprints or inferred declaration-order slots.
- A symbol name alone does not establish its optimized ABI. Verify receivers, hidden return storage and arguments.
  Apply this verification to the native entries called by the adapter and to code used to derive layouts or values.
  Unchanged calls between game functions retain the game's own calling convention. Register liveness alone does not
  create an additional adapter ABI boundary or require recursively proving the game's transitive call graph.

## Resolving calls across game updates

- Prefer stable semantic boundaries for injection and call-site discovery. Use matching symbols, verified virtual entries,
  receiver/argument provenance and control flow. Accommodate unrelated instructions, register allocation and equivalent
  compiler output where the same proof holds. Do not depend on call ordinal, adjacent setup instructions or one observed
  prologue when those are incidental. Cover supported variations and ambiguous/unsafe cases in fixtures. Retain strict
  ABI, bounds, lifetime and ownership validation on both Windows and Linux.
  During game updates, treat fixed argument registers without provenance, whole-function branch/call counts,
  optimizer-created helper boundaries and assumed SDK generations as potential hidden hardcoding too. Derive the
  required semantic relationship from matching metadata and control/data flow. Do not replace a rejected old shape
  with a new single-build fingerprint or weaken the proof to make an updated executable pass. Record which invariant
  failed and add source fixtures for equivalent code and unsafe counterexamples. Distinguish unexecuted fixtures from
  verified results when runtime or build execution is unavailable.

## Hook installation and removal

- Conservative detours must reject unsupported instructions or unwind data without patching the target. Test relocation,
  register/argument preservation, unwind behavior, transaction rollback and removal in native fixtures before game use.
  Decode only a bounded, readable copy of the entry point. Validate function bounds before reading a relocated prefix.
- Before changing a detour, verify that its current bytes are still owned by that detour. Preserve each affected memory
  region's protection separately. Before calling resident exports, check the loaded module's path and require an
  initialized IPC mapping when reusing it. Do not compare resident build identities or maintain compatibility rules.

## Measuring attachment

- Bound attachment and injection work. Reuse validated metadata within the owned attachment and remove
  demonstrated duplicate work. Preserve identity, bounds, ABI, lifetime and cleanup checks.
- Prefer local semantic proofs over whole-program scans or recursive call-graph analysis. Stable documented
  constants may remain when replacing them would add substantial cost. Never guess game layouts.
- Optimize for the fastest practical attachment without a fixed threshold. Require runtime measurements.
  Keep changes readable and avoid fragile techniques or complexity for marginal gains.
- Measure attachment, first-tool metadata resolution and frontend latency separately. Account for WSL
  overhead and slow rendering when investigating disproportionate costs. Avoid imposing a native-host
  latency target on WSL. Verify behavior independently of resolution, fullscreen mode and window focus.
