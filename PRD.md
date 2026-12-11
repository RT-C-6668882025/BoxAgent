# BoxAgent · 嵌入式 AI Agent 机顶盒改造系统
产品需求 V1.0。本文记录产品目标，交付状态和证据见 ROADMAP.md。

## 1 项目定位
通过安装一个 APK，将普通安卓机顶盒改造为支持远程管理、云端 AI、工具调用、设备控制和自动化任务的嵌入式 AI Agent 终端。云端负责推理，设备负责感知与执行。

## 2 目标设备
目标平台为 Android 9、ARMv7 机顶盒，支持 Wi-Fi 或以太网。未来可扩展到其他 Android 机顶盒、电视、智慧屏及嵌入式设备。

## 3 核心原则
免 Root、免刷机，无 ADB、Termux、本地模型或盒端命令输入依赖。保留原 IPTV，不替换桌面。所有配置可用手机浏览器完成。模块可插拔，界面默认简体中文。无法取得的系统权限必须明确提示，执行结果必须来自设备。

## 4 架构
手机、平板和电脑通过 Web 管理面板，以 HTTP / WebSocket 连接 BoxAgent Runtime。运行时连接 AI API、MCP 和自动化引擎。设备执行层面向应用、屏幕、网络、文件、USB 外设、HDMI 和智能家居。

## 5 功能范围
### 5.1 部署
可直接安装的 APK、Android 9 / armeabi-v7a、遥控器方向键和确认键、首次初始化、自动启动局域网服务、IP／端口／二维码、手机扫码连接、手机配置密钥、启动／停止／重启服务。
### 5.2 Web 管理
响应式界面、实时 CPU／内存／存储／网络、型号／系统／运行时间、应用列表和信息、启动允许的应用、文件上传下载删除、运行日志、AI／MCP／Agent 配置、任务记录、权限检测、远程停止、深浅色主题。
### 5.3 云端 AI
OpenAI Compatible，非兼容接口使用专用适配器。OpenAI、Anthropic、Gemini、DeepSeek、MiniMax、智谱、OpenRouter 和自定义服务。自定义 Base URL／Key／模型、多模型切换、流式输出、多轮、Function Calling、多模态、Token 统计、连接测试、失败重试、故障自动切换。
### 5.4 Agent
自然语言输入，规划、选工具、执行、回填及继续决策。上下文、持久记忆、定时和事件任务、并行队列、暂停／恢复／取消、超时和循环限制，高风险操作人工确认。
### 5.5 MCP
远程客户端，Streamable HTTP 与旧式 SSE，工具与参数发现、自主调用、连接测试、启用／禁用、日志。本机对外提供 MCP Server。按实际权限动态注册 device.info、device.status、app.list、app.launch、file.read、file.write、screen.capture、screen.tap、screen.swipe、network.request、media.play、tv.control 等工具。
### 5.6 Computer Use
MediaProjection 和 AccessibilityService 系统授权。截图、实时预览、UI 元素、OCR、AI 视觉、坐标点击、滑动、文本、返回、Home、应用切换、结果验证、手机手动和 AI 自主操作。闭环为截图、分析、决策、执行、再截图、验证。遵守受保护内容限制。
### 5.7 电视
检测 HDMI-CEC、UPnP / DLNA、局域网电视接口。根据硬件、权限和协议控制开关、音量、信号源、播放／暂停、投屏。自然语言控制和 USB 红外扩展。
### 5.8 外部硬件
发现 USB、摄像头、麦克风、串口、ESP32、Arduino、MQTT、Home Assistant、温湿度传感器、执行器和统一硬件工具注册。
### 5.9 多 Agent
独立 Agent ID、发现及注册、状态同步、A2A、跨设备任务、能力共享、上下文传递、加密通信、中心节点、人类指令通道、断线重连。节点可为机顶盒、手机、电脑和服务器。
### 5.10 后台
前台服务、固件允许时开机启动、异常恢复、断网重连、任务持久化、崩溃日志、资源限制、低功耗模式、健康检查。

## 6 安全
随机配对码、Web 认证、局域网默认、Key 加密、工具权限分级、文件范围限制、危险操作二次确认、审计、防未授权访问、禁任意 Shell、防提示注入提权、紧急停止、撤销配对和清除敏感数据。

## 7 建议技术
Kotlin、API 28、XML、NanoHTTPD 或 Ktor、HTML／CSS／TypeScript、OkHttp、WebSocket、SQLite／Room、Android Keystore、AccessibilityService、MediaProjection、OpenAI Compatible／Provider Adapter、MCP、A2A、GitHub Actions、GitHub Releases。允许围绕 Android 9 / ARMv7 调整，无更高系统版本硬依赖。

## 8 里程碑
- V0.1 设备连接与远管。APK、遥控器、局域网服务、二维码、状态、配对、文件与权限。
- V0.2 AI Agent。云端接入、对话、工具、运行时、MCP 两端、定时任务与日志。
- V0.3 Computer Use。屏幕采集、无障碍、远程操作、AI 视觉、自主操作闭环。
- V0.4 物理控制。HDMI-CEC、UPnP / DLNA、智能家居、USB、ESP32、MQTT。
- V1.0 平台。多 Agent、A2A、模块插件、长稳、自动更新、完整开发者文档。

## 9 真机性能目标
基础 APK ≤30 MB，空闲内存 ≤150 MB，空闲 CPU ≤5%，冷启动 ≤5 s，局域网控制延迟 ≤200 ms，连续运行 ≥72 h，云端推理不占用本地模型算力。

## 10 工程交付
独立 GitHub 仓库、完整源码、README、PRD、ROADMAP、ARCHITECTURE、API、设备清单、自动化测试、Actions 构建、签名正式 APK、Android 和 ABI 验证、保留数据更新。每项必须能核查，区分代码、自动测试和真机实测，占位不得标完。

## 11 兼容性
第三方安装、运营商后台回收、无障碍授权、MediaProjection、第三方 HDMI-CEC、USB 驱动和 IPTV 自动化均须真机验证。缺失时降级，基础管理、云端 AI 和 MCP 应独立运行。

## 12 最终验收
用户下载安装 APK，打开，手机扫码，配对并配置 AI，发送自然语言指令。需要额外权限时用遥控器授权。目标是可编程、可扩展、可远程控制的嵌入式 Agent 终端。
