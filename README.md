# BoxAgent

用手机管理 Android 9 机顶盒，并让云端模型读取这台盒子的实际状态。当前为 0.1.2 首个侧载版本，目标机型为Android 9 机顶盒。验收情况见 docs/EVIDENCE.md。

## 安装与连接
1. 将签名 APK 复制到 U 盘，在盒子的文件管理器点开安装。运营商固件须允许第三方应用安装。
2. 打开 BoxAgent，用手机连接同一家庭局域网，扫码或输入屏幕显示的完整 HTTPS 地址。访客 Wi-Fi 若隔离设备，将无法连接。
3. 首次访问使用盒子生成的自签证书。在浏览器的证书详情中核对电视上的 SHA-256 指纹，再接受该设备的证书。在电视上读出六位码，输入手机。限制多次错误尝试，配对码三分钟轮换。
4. 先在「设备」页查看型号、内存、存储和盒子媒体音量。进入「设置」选择云服务并填写模型、Base URL 和 API Key。OpenAI 兼容配置填到 v1 一层，原生 Anthropic 填到 v1 一层。
5. 在「助手」选择配置，发送“调用工具，读取这台盒子的可用存储空间”。在任务记录查看回答，在日志中核对模型是否调用了 device_status。需要视觉识别时，在电视授权屏幕共享，然后在本次提问勾选发送画面。
6. 按 Home 返回原桌面或打开 IPTV。停止服务可在电视上操作；换网、重启或手动重启后需重新配对。

## 远程屏幕
电视端可授权或停止共享。Android 的受保护窗口可能显示黑屏。需要点击、滑动或输入时，先在电视系统无障碍设置启用 BoxAgent，再回到应用按「授权／停止远程操作」并确认。手机「屏幕」页可开启预览、点击、拖动、操作导航键和读取界面元素。手机端紧急停止会同时解除这些授权状态。BoxAgent 自身画面受保护，配对码不对预览开放。

## 构建和签名
开发机使用 JDK 17、Android SDK 35、Build Tools 35 和随项目附带的 Gradle 8.9 wrapper。执行 `./gradlew testDebugUnitTest assembleDebug`。发布版使用 `BOX_KEYSTORE` 指向 PKCS12 文件、`BOX_STORE_PASSWORD` 提供密码，别名 boxagent，然后执行 `./gradlew assembleRelease`。用户安装和运行无需开发工具。

Actions 的发布 job 在 v 开头的 tag 上运行。GitHub Secrets 名为 BOX_KEYSTORE_B64 和 BOX_STORE_PASSWORD。私钥及密码保存在独立的私密备份中，不应提交。更新版本保留 applicationId 和签名密钥，递增 versionCode。模拟器接口测试运行 `python tools/emulator_smoke.py`，需要已安装本 APK 的独占测试模拟器和真实局域网网卡。发布证书与每台盒子自己的 HTTPS 证书相互独立。

## 问题与解决记录

[查看排查过程和修复结果](docs/TROUBLESHOOTING.md)，包括手机扫码后连接被关闭，以及电视端重复刷新状态文字。

## 文档
- PRD.md：完整产品需求与最终验收。
- ROADMAP.md：各模块完成度与剩余工作。
- ARCHITECTURE.md：进程、线程、权限与数据边界。
- API.md：管理与 MCP 接口。
- docs/COMPATIBILITY.md、docs/EVIDENCE.md：目标机型与测试记录。

## 第三方依赖
ZXing Core 3.5.3（Apache-2.0），Eclipse Paho Java MQTT 1.2.5（EPL-2.0 或 EDL-1.0），Gradle Wrapper 8.9（Apache-2.0）。

## 许可
项目原创代码采用 Apache License 2.0。第三方组件沿用各自许可证。TLS 使用 Conscrypt Android 2.5.3（Apache-2.0）。

## 0.3.0 跨网访问和截图

1. 机顶盒与手机分别安装 [Tailscale Android](https://pkgs.tailscale.com/stable/#android)，用同一受信任的虚拟网络连接两台设备，允许 Android VPN 授权。
2. 电视端开启「跨网访问」。屏幕出现「远程扫码」后，核对二维码对应的 100.x 地址，手机扫码配对并保存网址。若仅出现局域网地址，请先检查 VPN 是否在线。固件缺少 VPN 授权页时无法使用此方案。
3. 个人手机可在配对时选择保持 30 天。普通配对 12 小时。重启服务、进程退出或切换远程开关后需要重新配对。远程模式使用 VPN 接口的 100.64.0.0/10 地址，无法仅凭 IP 确定 VPN 的供应商，请只连接自己的可信网络。
4. 出门前在电视上允许屏幕共享和远程操作，回到桌面。手机关闭 Wi-Fi，保留 Tailscale，打开远程地址，在「屏幕」预览、遥控或保存当前 JPEG。重启后可能需要在电视上重新授权。受保护窗口可能为黑屏。
