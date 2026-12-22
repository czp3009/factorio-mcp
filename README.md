# factorio-mcp

[English](README.md) | [简体中文](README-zh-cn.md)

Let an AI agent inspect a running Factorio client and operate it through MCP. It can read
inventories and world data, use menus and mod windows, send chat and control the keyboard and
mouse in game. It works in single player and multiplayer without a mod, RCON or administrator rights
in the game.

**Linux x64 and Windows x64**. Tested with Factorio 2.1.28 and the official DLC. Older game versions are unsupported.

**Before using it**, check the rules of your game or server. factorio-mcp injects code into the game process, which may count as cheating. Only give access to an agent you trust. It can take real actions, including quitting the game.

![I'm not even touching it](images/im-not-even-touching-it.jpg)

## Installation

On Linux, install libpng (`libpng16.so.16`) and libjpeg-turbo (`libturbojpeg.so.0`). On Debian or
Ubuntu, use `sudo apt install libpng16-16t64 libturbojpeg0`. Older distributions may use `libpng16-16`
and `libturbojpeg`. Run Factorio and MCP as the same user.

Choose one installation method and one connection method. Adapt the JSON to your MCP client.

- **npx**. Install Node.js 24 or later with npm.
- **ZIP**. Download your platform from the [latest GitHub Release](https://github.com/czp3009/factorio-mcp/releases/latest). Extract the entire archive and keep the executable and its libraries together.

### stdio

For a client that accepts a command, use this configuration with npx.

```json
{
  "mcpServers": {
    "factorio-mcp": {
      "command": "npx",
      "args": ["--yes", "@czp3009/factorio-mcp@latest", "--no-http"]
    }
  }
}
```

On Windows, if your client needs a shell to run npx, use `"command": "cmd"` and
`"args": ["/c", "npx", "--yes", "@czp3009/factorio-mcp@latest", "--no-http"]`.

For the ZIP, use the executable's absolute path.

```json
{
  "mcpServers": {
    "factorio-mcp": {
      "command": "/absolute/path/to/factorio-mcp/factorio-mcp.kexe",
      "args": ["--no-http"]
    }
  }
}
```

On Windows, set `command` to a path such as `"C:/path/to/factorio-mcp/factorio-mcp.exe"`.

### Streamable HTTP

For a client that connects by URL, start the service and keep it running. With npx, run this command.

```text
npx --yes @czp3009/factorio-mcp@latest --no-stdio --http-port 3000
```

For the ZIP, run the extracted executable on Linux or in Windows PowerShell.

```bash
"/absolute/path/to/factorio-mcp/factorio-mcp.kexe" --no-stdio --http-port 3000
```

```powershell
& "C:/path/to/factorio-mcp/factorio-mcp.exe" --no-stdio --http-port 3000
```

The service listens on localhost. Add the URL to your MCP client. If you change the port, update both the command and the URL.

```json
{
  "mcpServers": {
    "factorio-mcp": {
      "type": "http",
      "url": "http://127.0.0.1:3000/mcp"
    }
  }
}
```

## First use

Start Factorio normally and wait for the main menu or a loaded world. Try asking your agent to do
a read-only check first.

> Attach to my running Factorio client and tell me whether a world is loaded and paused.

If multiple processes match, provide the graphical client's PID. On Linux, attachment needs process
debugging permission. If a Steam-launched client refuses attachment, check the
[Linux Yama policy](https://docs.kernel.org/admin-guide/LSM/Yama.html) before changing any system-wide settings.

**Restart Factorio after updating or moving factorio-mcp**, then ask the agent to attach again.

## Tools

| Tool | Purpose |
|---|---|
| `status` | Check the connection, game state and pause status. |
| `attach` | Connect by PID or executable name. |
| `detach` | Cancel pending work and disconnect without closing Factorio. |
| `world_overview` | Summarize an area or list matching entities. |
| `world_query` | Read objects, players, inventories, recipes, research and catalogs. |
| `ui_read` | Inspect menus, controls, text and widget properties. |
| `ui_action` | Click a control, replace text or press a key. |
| `input_bindings` | Look up keyboard and mouse bindings, including mod controls. |
| `input` | Schedule key combinations, mouse holds and drags. |
| `chat_read` | Read retained messages and notifications or wait for new ones. |
| `chat_send` | Send a chat message as the local player. |
| `screenshot` | Capture the game and UI as JPEG or PNG. |
| `set_rendering` | Suspend or resume drawing without pausing the simulation. |

See the [tool reference](tools.md) for arguments, examples, result limits and cancellation.

## Practical limits

- Avoid playing at the same time as the agent. Clients sharing one MCP process share its game
  connection. Disconnecting with `detach` cancels work for everyone. Closing an HTTP session leaves
  the game attached. A dropped connection may leave work pending. Tools have no execution deadline.
- An action can finish locally before a multiplayer server accepts it. Its effects can be delayed or
  reversed. Chat history covers only messages retained by this client.
- Timed input requires a running world. Widget actions work in menus and paused games. Direct widget
  dragging, scrolling and gamepad input are unsupported. Wheel input over UI can be unreliable.
- World queries can include hidden objects. Custom graphics and some mod data may be unavailable.
  The tools do not execute arbitrary Lua. Large responses may exceed your client's limits.
- Screenshots require OpenGL on Linux or DirectX on Windows. They exclude desktop and Steam overlays.
  Only one capture can run at a time. Frequent capture can slow the game. Window events can change
  rendering again, and capture can fail while drawing is suspended.
- A game update may require a factorio-mcp update.

Building from source requires a compatible JDK, CMake, Ninja and platform C++ tools. See the
[development guide](https://github.com/czp3009/factorio-mcp/blob/master/development.md#build).
