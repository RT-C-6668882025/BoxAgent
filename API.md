# BoxAgent API · 0.1
设备屏幕显示 HTTPS 基址。首次使用时核对屏幕上的 SHA-256 指纹。管理端使用 JSON POST，Content-Type 为 application/json，不使用 CORS。错误响应含 error。重启、停止和换网都会撤销当前配对。

| 路径 | 请求与结果 |
|---|---|
| /api/pair | code 六位字符串。成功写入 HttpOnly、Secure、SameSite=Strict Cookie，12 小时有效 |
| /api/status | 型号／系统／ABI／运行时间、存储和可用内存（MiB）、进程 CPU 和 HTTPS 地址 |
| /api/apps、/api/launch | 列出可启动应用；传 package 提交启动请求 |
| /api/capabilities、/api/usb、/api/log | 权限状态、USB ID 及授权、内存环形日志 |
| /api/files、/api/upload | 列目录；上传 name 和 base64 data，单文件 ≤2 MiB、目录 ≤32 MiB／128 个文件，拒绝覆盖 |
| /api/download、/api/delete | 传 name；删除另传 confirm=true |
| /api/config、/api/profiles | name、base、model、key、type；只返回已保存配置名。type 为 compatible 或 anthropic |
| /api/task、/api/tasks | prompt、profile、可选 context 消息数组；返回 id。查询最近任务状态和输出 |
| /api/stop | 停止所有 AI 任务、清除定时和事件计划、解除屏幕共享和手动控制 |
| /api/schedules、/api/schedules/edit | 列计划；创建时指定 profile、prompt、kind=interval 或 start、minutes(5–43200)。删除传 remove=计划 ID |
| /api/frame、/api/control | JPEG base64；action=elements/tap/swipe/text/back/home/recent，手势坐标 x/y 和 endX/endY 范围 0–1。需要对应电视授权 |
| /api/remote/save、/api/remote/list | 保存 url、可选 bearer；连接并返回工具和参数 Schema |
| /api/remote/call | name、arguments、confirm=true；返回 MCP result |
| /api/mcp-token | 配对管理员领取单独的只读 Bearer 令牌，12 小时有效 |
| /mcp | JSON-RPC 2.0，POST，Authorization: Bearer；Streamable HTTP 的 JSON 响应模式，协议 2025-03-26 |

本机 MCP 的 initialize、notifications/initialized、ping、tools/list、tools/call 可用。工具为 device.status、app.list、usb.list。远端 MCP 客户端支持 JSON 和 text/event-stream 两种响应。旧式 GET SSE + 独立 POST 端点未实现。
