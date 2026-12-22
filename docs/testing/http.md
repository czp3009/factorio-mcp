# Manual HTTP requests

[Preparation](prepare.md#prepare-the-client-and-endpoint) / [Live procedures](run.md) / HTTP requests

These examples are for exploratory calls from an agent or test operator. The acceptance methods
initialize their own sessions through the SDK. Do not issue a successful `attach` before
[preflight](run.md#startup-and-main-menu).

## Initialize a session

Use [the tool reference](../../tools.md) for public arguments, results and examples. Send each JSON object below as
a separate UTF-8 request file in the run directory. Use a fresh filename for each request and response.
In Bash use `curl`, and in PowerShell use `curl.exe` with the same options and the corresponding
`$env:FACTORIO_MCP_ACCEPTANCE_URL`, or serialize objects with `ConvertTo-Json -Depth 100`.
Initialize each session independently.

```json
{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25","capabilities":{},"clientInfo":{"name":"acceptance","version":"1"}}}
```

```bash
curl --silent --show-error --dump-header "$run/init.headers" --output "$run/init.reply" \
    --header 'Accept: application/json, text/event-stream' --header 'Content-Type: application/json' \
    --data-binary "@$run/init.json" "$FACTORIO_MCP_ACCEPTANCE_URL"
```

```powershell
curl.exe --silent --show-error --dump-header "$run\init.headers" --output "$run\init.reply" `
    --header 'Accept: application/json, text/event-stream' --header 'Content-Type: application/json' `
    --data-binary "@$run\init.json" $env:FACTORIO_MCP_ACCEPTANCE_URL
```

## Send requests

Read `Mcp-Session-Id` from the response headers and `result.protocolVersion` from the JSON response
or SSE `data:` event. Keep these per session as `session` and `protocol`. Send the following requests
in order, starting with a notification without an ID. Replace `12345` with the selected numeric PID
and **only send attach at the appropriate step**. Use a new request ID for each call.

```jsonl
{"jsonrpc":"2.0","method":"notifications/initialized"}
{"jsonrpc":"2.0","id":2,"method":"tools/list"}
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"status","arguments":{}}}
{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"attach","arguments":{"pid":12345}}}
{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"ui_read","arguments":{"max_depth":2}}}
```

For example, save the notification as `initialized.json`. Change `name` for each subsequent file.

```bash
name=initialized
curl --silent --show-error --dump-header "$run/$name.headers" --output "$run/$name.reply" \
    --header 'Accept: application/json, text/event-stream' --header 'Content-Type: application/json' \
    --header "Mcp-Session-Id: $session" --header "MCP-Protocol-Version: $protocol" \
    --data-binary "@$run/$name.json" "$FACTORIO_MCP_ACCEPTANCE_URL"
```

```powershell
$name = 'initialized'
curl.exe --silent --show-error --dump-header "$run\$name.headers" --output "$run\$name.reply" `
    --header 'Accept: application/json, text/event-stream' --header 'Content-Type: application/json' `
    --header "Mcp-Session-Id: $session" --header "MCP-Protocol-Version: $protocol" `
    --data-binary "@$run\$name.json" $env:FACTORIO_MCP_ACCEPTANCE_URL
```

## Check replies and close the session

Check HTTP status, JSON-RPC ID, protocol errors and `result.isError` separately. A notification may
succeed with an empty body. Inspect `result.structuredContent` and any image content. For navigation,
reacquire the live UI after each transition. Use [selectors](../tools/ui.md#ui-selectors) with observed
labels, tooltips or GUI names, confirm a unique match and issue [widget actions](../tools/ui.md#ui-actions).
Check the resulting state independently. At session end use the same session and protocol headers
with HTTP DELETE and no body. Detach explicitly when required. Never replay an uncertain mutation.

The SDK test client allows up to four connection attempts for the native TCP-connect diagnostic with
socket error zero before submission. Other failures and cancellation are terminal. Test watchdogs may
bound a run. See [completion and cancellation](../../tools.md#completion-and-cancellation) for product behavior.
