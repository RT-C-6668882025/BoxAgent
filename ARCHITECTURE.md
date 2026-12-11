# 运行架构
电视 Activity 管理授权和服务生命周期。RuntimeService 持有可见前台通知，每三秒检查活动 Wi-Fi 或 Ethernet 和局域网 IPv4，网络变化时重新绑定 TLS 监听。没有通配地址监听，不替换 Launcher，不申请存储权限。进程重启后重新配对。

| 模块 | 所有权与边界 |
|---|---|
| Main、Boot、RuntimeService | 电视遥控操作、二维码、系统授权、开机启动、网络变化和用户停止 |
| LanHttp、Pairing | TLS 1.2、绑定 LAN IP、Host 和 Origin 校验、请求上限、限速、短期会话、独立 MCP 令牌 |
| Vault | Android Keystore 保存 AES-GCM 密钥并保护设备 TLS 私钥；模型配置与远端令牌加密落盘 |
| BoxApi、Workspace | 认证分发、系统状态、启动器应用、私有文件、USB 枚举和操作日志 |
| Agent、History、Schedules | 两个任务并行，总共六个在途任务，五轮推理、每轮最多四个工具、90 秒超时；SQLite 保留最近 80 个结束任务。服务重新启动将未结束任务标成已中断 |
| McpClient | 已配对管理员指定 HTTPS 端点，协商会话、发现工具及 JSON Schema、管理员确认后调用。外部内容直接作为数据返回 |
| Capture、Controls | Android 系统屏幕共享和无障碍服务；手机操作另需电视端显式开启；重启、断网和停止会解除授权状态 |
| assets | 原生浏览器、无构建依赖、同源 JSON 请求；设备状态 4 秒轮询，预览约每秒一帧 |

CPU 指标来自本进程 CPU 时间差，以一个核心为 100%。内存和磁盘读取系统 API。远程应用启动响应只表示 Intent 已提交。模型自行决定是否调用设备工具，可在日志中核对。高风险本地控制能力不进入模型的只读工具集。

模块以 Java 编写，构建时生成平台 DEX，TLS 使用 Conscrypt JNI。选择原生 HTTPS、SQLite 和浏览器原生 JS，便于压缩 APK。WebSocket、外部插件装载、无人值守操作和多节点协作仍是后续工程。
