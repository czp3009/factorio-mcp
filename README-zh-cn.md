# factorio-mcp

[English](README.md) | [简体中文](README-zh-cn.md)

让 Agent 通过 MCP 查看和操作正在运行的 Factorio 客户端. 它可以读取库存和世界数据,
操作菜单和模组窗口, 发送聊天消息, 也能在游戏内执行键鼠操作. 单人和多人游戏均可使用,
无需安装模组, 不依赖 RCON, 也不需要游戏内管理员权限.

支持 **Linux x64 和 Windows x64**. 已在 Factorio 2.1.28 和官方 DLC 上测试. 不支持旧版游戏.

**使用前请确认游戏或服务器规则允许此类操作.** factorio-mcp 会向游戏进程注入代码, 在某些场景下可能被视为作弊. 请只授权你信任的 Agent, 它可以执行实际操作, 包括退出游戏.

![电脑自己在动](images/电脑自己在动.jpg)

## 安装

Linux 需要 libpng (`libpng16.so.16`) 和 libjpeg-turbo (`libturbojpeg.so.0`). Debian 或 Ubuntu
可执行 `sudo apt install libpng16-16t64 libturbojpeg0`. 较旧的发行版可能使用 `libpng16-16` 和
`libturbojpeg` 这两个包名. 请使用同一用户运行 Factorio 和 MCP.

选择一种安装方式和一种连接方式. 请按你的 MCP 客户端要求调整 JSON 格式.

- **npx**. 安装包含 npm 的 Node.js 24 或更高版本.
- **ZIP**. 从 [最新 GitHub Release](https://github.com/czp3009/factorio-mcp/releases/latest) 下载对应系统的压缩包. 完整解压, 将可执行文件和动态库保留在同一目录.

### stdio

如果客户端支持配置启动命令, 使用 npx 时可采用以下配置.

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

在 Windows 上, 如果客户端需要通过命令解释器运行 npx, 请使用 `"command": "cmd"` 和
`"args": ["/c", "npx", "--yes", "@czp3009/factorio-mcp@latest", "--no-http"]`.

如果使用 ZIP, 请填写可执行文件的绝对路径.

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

Windows 上的 `command` 可填写 `"C:/path/to/factorio-mcp/factorio-mcp.exe"`.

### Streamable HTTP

如果客户端通过 URL 连接, 请先启动服务并保持运行. 使用 npx 时执行以下命令.

```text
npx --yes @czp3009/factorio-mcp@latest --no-stdio --http-port 3000
```

如果使用 ZIP, 请在 Linux 终端或 Windows PowerShell 中运行解压后的程序.

```bash
"/absolute/path/to/factorio-mcp/factorio-mcp.kexe" --no-stdio --http-port 3000
```

```powershell
& "C:/path/to/factorio-mcp/factorio-mcp.exe" --no-stdio --http-port 3000
```

服务仅监听本机地址. 将 URL 填入 MCP 客户端. 如需更换端口, 请同时修改启动命令和 URL.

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

## 首次使用

正常启动 Factorio, 等待进入主菜单或游戏世界. 初次使用可以先让 Agent 执行一次只读检查.

> 请连接正在运行的 Factorio 客户端, 告诉我是否已进入游戏世界, 游戏是否暂停.

如果有多个同名进程, 请提供图形客户端的 PID. Linux 需要允许进程调试. 如果无法连接 Steam 启动的游戏,
修改全局设置前请先检查 [Linux Yama 策略](https://docs.kernel.org/admin-guide/LSM/Yama.html).

**更新或移动 factorio-mcp 后, 请先重启 Factorio**, 再让 Agent 重新连接.

## 工具

| 工具 | 用途 |
|---|---|
| `status` | 查看连接状态, 游戏状态和暂停状态. |
| `attach` | 按 PID 或进程名连接游戏. |
| `detach` | 取消待处理的操作并断开连接, 保持游戏运行. |
| `world_overview` | 汇总区域数据或列出符合条件的实体. |
| `world_query` | 读取对象, 玩家, 库存, 配方, 研究和原型目录. |
| `ui_read` | 查看菜单, 控件, 文本和控件属性. |
| `ui_action` | 点击控件, 替换文本或按键. |
| `input_bindings` | 查询游戏和模组的键鼠绑定. |
| `input` | 安排组合键, 鼠标按住和拖动操作. |
| `chat_read` | 读取本地保留的聊天和通知, 或等待新消息. |
| `chat_send` | 以本地玩家身份发送聊天消息. |
| `screenshot` | 将游戏和界面截取为 JPEG 或 PNG 图片. |
| `set_rendering` | 停止或恢复绘制, 不影响游戏模拟. |

参数, 示例, 结果限制和取消操作详见[工具参考](tools.md) (英文).

## 使用限制

-  Agent 操作时请避免同时手动操作. 同一 MCP 进程的所有客户端共享游戏连接. `detach` 会取消所有客户端的待处理操作.
  关闭 HTTP 会话不会断开游戏连接. 网络断开也不保证取消操作. 工具没有执行超时限制.
- 本地操作完成时, 多人游戏服务器可能尚未接受操作. 效果可能延迟出现或被撤销. 聊天记录仅包含本地客户端保留的消息.
- 键鼠时间线需要游戏世界处于运行状态. 菜单和暂停时可以操作控件. 不支持直接拖动或滚动控件, 也不支持手柄.
  界面对滚轮输入的响应可能不可靠.
- 世界查询可能包含隐藏对象. 自定义绘制内容和部分模组数据可能无法读取. 工具不执行任意 Lua 代码.
  大量数据可能超过客户端的响应限制.
- 截图需要 Linux 上的 OpenGL 或 Windows 上的 DirectX, 不包含桌面和 Steam 叠加层. 同时只能执行一次截图.
  频繁截图可能降低游戏性能. 窗口事件可能再次改变绘制状态, 停止绘制时截图可能失败.
- 游戏更新后可能需要更新 factorio-mcp.

从源码构建需要兼容的 JDK, CMake, Ninja 和对应平台的 C++ 工具. 详见
[开发指南](https://github.com/czp3009/factorio-mcp/blob/master/development.md#build) (英文).
