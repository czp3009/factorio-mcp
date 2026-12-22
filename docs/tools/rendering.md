# Rendering and screenshots

[Tool reference](../../tools.md) / [Query sizes](../../tools.md#query-sizes)

Use `set_rendering` to change drawing and [`screenshot`](#screenshots) to capture the next rendered frame.
For controls and text, prefer a [UI read](ui.md) when structured data suffices.

## Rendering control

`set_rendering` requires a boolean `enabled` and returns `{"dispatch":"completed"}` after local execution.
Use `{"enabled":false}` to suppress drawing once or `{"enabled":true}` to clear that suppression once,
without minimizing, hiding or focusing the game window. It requires an attached, initialized graphical
client and works in menus, paused worlds and gameplay. It does not pause simulation or change persistent
settings. Structured observations and actions remain available.

User, window or system events may change drawing again, even before the result arrives. There is no
monitoring, automatic reapplication or restoration on detach. Repeated explicit calls are allowed,
including when the requested flag is already set. Enabling does not override minimization with
`halt-rendering-when-minimized` enabled or force the graphics backend to produce a frame. Completion
reports the local operation, without waiting for a rendered frame. Do not replay a call whose result is
uncertain.

The tool shares the command queue with screenshots. An earlier screenshot completes, fails or is cancelled
before the change executes. A later screenshot checks the current native state and fails promptly at the
frontend safe point while rendering is suppressed. If drawing is available again, it captures normally.
`set_rendering` does not cancel a pending screenshot. Use `screenshot` with `action:"cancel"` if needed.

## Screenshots

`screenshot` accepts `action: "capture"` (default) or `action: "cancel"`. Capture returns standard MCP
Base64 image content plus the format, effective JPEG `quality` (JPG only), output `width`/`height`,
original `source_width`/`source_height`, UI frame and observed game state. Only one capture can be pending.
Another capture returns a busy error.

- `format`: `"jpg"` (default) or `"png"` (lossless encoding).
- `quality`: optional integer from 1 to 100, default 85. Applies only to JPG capture. Specifying it with PNG is an
  error. Higher values retain more detail and generally produce larger images. A value of 100 is still lossy.
- `max_height`: optional positive 32-bit integer in pixels. Taller frames are reduced proportionally using area
  resampling. Width is rounded to the nearest integer, with a minimum of one pixel. Smaller frames are never enlarged.
  Omit to retain original dimensions. The full frame is preserved, without cropping, stretching or changing the game
  window, rendering resolution or field of view. PNG is lossless relative to the resized pixels when resizing is used.

For ordinary visual inspection, start with `{"format":"jpg","max_height":720}`. Request `{"format":"png"}`
for a lossless original-size image. The image MIME type is `image/jpeg` or `image/png`, matching the
encoded bytes. For example, `{"format":"jpg","max_height":720,"quality":60}` requests a smaller JPEG with
more compression. Output pixel coordinates must be scaled by `source_width/width` and
`source_height/height` to map to the original frame. Capture options are rejected with `action:"cancel"`.

Cancel stops the active capture, waits for cooperative cleanup and returns
`{"dispatch":"completed","cancelled":true}`. It starts no new capture and returns `cancelled:false` when no
capture is pending. Explicit MCP request cancellation also cancels capture. After cancellation finishes, a
new capture can be submitted.

It captures the rendered game and UI using OpenGL on Linux or DirectX on Windows, without activating the
window. It excludes desktop and Steam overlays. The source field is `factorio_rendered_frame`. If the
game's native condition suppresses rendering at frontend admission, capture returns
`Screenshot unavailable while rendering is suspended.` and releases its queue reservation.

Minimization alone does not reject capture: drawing may continue when `halt-rendering-when-minimized` is
disabled. Paused worlds can be captured while rendering continues. A stalled frontend or graphics backend
can still leave capture pending. This check does not detect every rendering stall. Capture supports at most
8192 pixels per side and 16,777,216 pixels in total. These source-frame bounds protect capture memory.
Encoded output must fit a signed 32-bit byte-array length. There is no separate 16 MiB image ceiling.
Exceeding these bounds returns an error.
