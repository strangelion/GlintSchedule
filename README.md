# 琉课（GlintSchedule）

> 纯原生 Android 课程表与课前/课后自动化应用 —— **无广告 · 真 AGSL 液态玻璃 · 隔离沙盒导入 · 零后台轮询 · 多品牌灵动岛 · GNU AGPL-3.0 开源**

[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](./LICENSE)

- **官方包名**：`com.glintschedule.app`（当前版本 `v1.6.0`）
- **开源协议**：GNU AGPL-3.0（禁止闭源商用套壳）

## 为什么做琉课？

- 小爱课程表关停，而现有第三方课表往往广告繁多、界面臃肿、常驻 WebView 耗电占内存、后台被杀后漏提醒。
- **琉课（GlintSchedule）** 使用 **Kotlin + Jetpack Compose 纯原生** 编写，主进程完全不加载 WebView / Chromium 内核（教务导入运行在独立 `:importer` 进程中，退出即销毁）；使用系统级 `AlarmManager` 精准唤醒与原生倒计时通知，真正做到轻量、省电、准时。

## 核心特性（v1.6.0）

- **官方多品牌系统风格 + 6 套动画预设 + 预判式返回开关**：
  - 内置 **琉课默认 / 小米 HyperOS / OPPO ColorOS / vivo OriginOS / 三星 OneUI / Apple iOS** 6 套官方风格色板与卡片圆角，支持「匹配本机」一键识别。
  - 内置 **灵动弹簧 / 水生柔和 / 缩放景深 / 横向平移 / 极速利落 / 简约无动效** 6 套页面与底栏切换动画。
  - 支持 **Android 14+ 预判式返回手势开关**（`enableOnBackInvokedCallback="true"`），侧滑返回可实时预览并跟随手势缩放。
- **极简细线视觉体系 & 定制交互控件**：
  - 原创细线几何图标库 [GlintIcons.kt](./app/src/main/java/com/glintschedule/app/ui/theme/GlintIcons.kt)，告别默认 Material 实心图标与紫底弹窗。
  - 同风格定制 **日历选择器**（`GlintCalendarDialog`）与 **时间选择器**（`GlintTimePickerDialog`），支持小时/5 分钟快选与 ±1 分钟微调。
  - 点击顶部 **「第 X 周 ▾」** 即可弹出毛玻璃周次面板：粗圆角可拖拽滑块 + 5 列周次网格 + 快捷工具栏（上课时间 / 课表外观 / 调课调休 / 暗黑模式）。
- **4 款多尺寸可缩放桌面小组件 + 实时预览画廊**：
  - 支持 **今日课程 (`2×2`)**、**日视图 · 今日课表 (`4×2`)**、**一周课程 (`4×2`)**、**近日课程 (`4×4` 含明日预告)**，均可自由拖拽缩放、点击任意区域直达应用，并在「设置 → 外观与课表视效」内置实时预览画廊与一键添加按钮。
- **跨品牌桌面长按快捷动作**：
  - 基于 Android 标准 `ShortcutManagerCompat` 适配小米 HyperOS、OPPO ColorOS、vivo OriginOS、华为 HarmonyOS、荣耀、三星 OneUI 与 Pixel 桌面长按菜单。
  - 4 项静态快捷入口：**今日日程 / 添加课程 / 教务导入 / 调课与考试**，外加动态刷新的 **下节/上课中课程快捷入口**（无课时自动切换为「清单与作业」）。
- **动态视频 / 图片壁纸 + AGSL 液态玻璃悬浮底栏**：
  - 支持本地相册选图（两段式降采样）或 **本地视频壁纸**（静音循环居中裁剪，切后台自动暂停省电），可调节遮罩浓度。
  - Android 13+ 基于 `RuntimeShader` + `RenderEffect` 实现实时磨砂模糊、边缘折射与高光水滴透镜，支持 **滚动时自动隐藏底栏**。
- **深度课程卡片自定义 + 重叠课程叠卡 + HSV 色轮 + 类 CSS 样式表**：
  - 4 套卡片风格（琉璃磨砂 / 柔彩渐变 / 鲜明纯色 / 极简线框），支持 **叠卡（`+N` 弹窗查看）/ 并排** 两种重叠课程显示模式。
  - 内置交互式 **HSV 色彩轮盘 + HEX 输入**，以及 **类 CSS `:root { --var: val; }` 样式表** 导入/导出与色板一键同步。
- **多品牌灵动岛 / 实时活动适配**：
  - 兼容 Android 16 实况通知（`POST_PROMOTED_NOTIFICATIONS` / `ProgressStyle`）、小米 HyperOS 焦点通知、OPPO ColorOS / vivo OriginOS / 魅族 Flyme 扩展参数，无白名单时平滑回退为原生倒计时通知。
- **内置多模态 AI 课表助手（`o/` 含 DeepSeek 与 `a/` API）**：
  - 同时兼容 **OpenAI 兼容 (`o/`)**、**DeepSeek（一键预设 + `deepseek-reasoner` 推理记忆兼容）** 与 **Anthropic 兼容 (`a/`)** 接口及中转站地址，支持一键 **拉取模型列表**、**测试连接（测速 + Ping 兜底）**，API Key 仅保存在本机 `MODE_PRIVATE` 存储。
  - 支持直接从相册 **上传课表/考试通知截图**（端侧自动压缩至 `≤1440px` JPEG），通过统一工具引擎（**25 项工具**，其中 20 项向 MCP 开放、5 项仅限本机 AI）支持正常多轮对话、**单轮并行多项修改**、增删改课程、设置放假区间/调休补课、录入精确时间考试、管理待办作业、调整自动化规则（含雹解冻/冻结）、**直接读取/编写/导入 `:root { --var: val; }` 类 CSS 样式表并一键同步课程配色**。
  - **Pi / DeepSeek Harness 上下文架构**：`system` 头部保持 100% 静态以最大化 **KV Prefix Cache 命中率**，动态状态（日期/置顶记忆/标签索引/跨压缩 **工作草稿本 `SCRATCHPAD`** / 滚动摘要 / 规划模式）统一置于尾部注入；支持 **无损检查点回溯**、带焦点指令的 **`/compact 重点`**、**多会话本地持久化（最近 10 个）**、**斜杠命令**（`/new` `/plan` `/compact` `/rewind` `/memory` `/today` `/css` `/clear`）、**思考过程折叠卡片**与原生 **Markdown 渲染**（不含公式）。
  - **可选本机手机能力（默认全关，严禁局域网 MCP 调用，全私有目录零外部落盘）**：可按需开启 **自主读取手机最近截屏**（仅限 `Screenshots`/截屏相册，内存压缩不产生临时文件）、**系统级控制**（静音/勿扰/亮度/系统闹钟/打开与雹解冻应用）与 **可选无障碍屏幕操控**（查看语义控件树/实时截屏/点击滑动/输入，自带 **流光呼吸边框 + 点击水波纹 + 滑动光轨 + 顶部急停胶囊**，无需额外悬浮窗权限，闲置自动移除零耗电；内置 **支付/银行/密码管理器/验证器/短信验证码硬黑名单**）。所有 AI 会话统一收纳在应用私有 `filesDir/ai_agent/` 目录内。
  - 内置交互式安全确认卡片：删除课程/清除异动等高风险操作强制弹窗确认，也可一键开启「所有修改操作均需确认」。
- **安全加固的局域网/IPv6 MCP 服务（JSON-RPC 2.0 Streamable HTTP）**：
  - 纯 Kotlin 轻量 **IPv4 + IPv6 双栈** HTTP 服务端，运行在用户显式启停的前台服务中（**未开启时零监听、零唤醒、零额外功耗**；开启后内核态阻塞等待 + 空闲自动停机），可直接接入 **Cursor / Claude / Antigravity / Cherry Studio**。
  - **本机一键同意 & 设备指纹绑定**：支持「只读模式 / **写入需本机同意** / 自动写入」三档策略与「新设备接入需本机同意」开关，连接或修改时在 **通知栏与 MCP 页面** 同步弹出确认卡片；自动提取 **IPv6 EUI-64 MAC**（或可用 ARP 表）并生成 **SHA-256 设备指纹**，支持已授权设备查看、拉黑与移除（Android 11+ 因 SELinux 隔离 ARP 表，IPv4 场景如实标注并回退客户端指纹）。
  - **纵深防恶意安全设计**：默认只读、单次删除上限 3 门课且永久禁止远程全库清空；256-bit `SecureRandom` Bearer 密钥恒定时间校验（禁用 URL Query 传参）；严格 RFC1918 + IPv6 `::1`/ULA/链路本地/同 `/64` 子网白名单（跨网段公网 IPv6 需独立开启）；IPv4/IPv6 `Host` 防 DNS 重绑定与 `Origin` 防跨站 CSRF；失败 5 次封禁 IP 15 分钟、限流 `60 req/min`（写入 `20/min`）、最大 8 并发与最近 30 条实时安全审计日志。
- **232+ 所中国高校教务一键导入 + AI 截图转课表**：
  - **独立 `:importer` 沙盒进程**：内置 **232 所高校 + 7 套通用教务模板**（同名高校多入口合并，支持 WebVPN / 校内直连 / CAS 切换），兼容新/旧正方、强智、树维/金智（`TaskActivity`）、URP、青果与小爱 `AISchedule` 脚本。
  - **AI 截图转课表**（零联网）：复制提示词发给任意 AI 识别课表截图/PDF，粘贴 JSON 即可导入。
  - 同时兼容 **WakeUp 导出文件**、**`.ics` 日历**、**JSON 备份** 导入与导出。
- **放假日期区间 / 调休补课 / 精确时间考试 / 课前课后自动化**：
  - 支持设置 **多天放假时间段**（自动连续合并展示与批量删除）、按某天课表调休补课。
  - 考试与临时加课支持 **「精确起止时间」** 与 **「按节次」** 双模式自由切换，严格按精确时间提醒并在课表网格智能定位显示。
  - 静音/震动/勿扰自动恢复（连堂课智能保持）、亮度调节、**雹（Hail）原生冻结联动**、黑阈/Shizuku 检测、Tasker/MacroDroid 广播与通知栏快捷记作业。

## 目录结构

```text
GlintSchedule/
├── app/src/main/assets/schools/school_registry.json  # 232+ 高校教务预设与通用模板注册表
├── app/src/main/java/com/glintschedule/app/
│   ├── ai/          # AiMcpPrefs、GlintToolEngine（25 项工具）、AiContextCompactor、o/ 与 a/ API 客户端、图片压缩
│   ├── control/     # SensitiveAppGuard、DeviceScreenshotReader、DeviceControlBridge、GlintAccessibilityService、ScreenControlOverlay
│   ├── data/        # Room 数据库 (v2)、Repository、ThemePrefs（系统风格/动效/预判返回/壁纸）
│   ├── engine/      # ScheduleCalculator、AlarmManager、AutomationExecutor、DynamicIslandAdapter
│   ├── importer/    # 学校注册表、WakeUp/ICS/JSON/AISchedule/AI 文本解析器
│   ├── mcp/         # McpSecurityGuard、McpApprovalManager、McpLanServer、McpServerService（双栈 IPv4/IPv6 安全 MCP 服务）
│   ├── model/       # 自动化规则、雹联动枚举、常用校园软件预设
│   ├── receiver/    # 闹钟/系统开机/快捷回复广播接收器
│   ├── ui/          # 纯 Compose UI（GlintIcons / GlintCalendarDialog / GlintTimePickerDialog / LiquidGlassDock）
│   ├── util/        # AppShortcutHelper（跨品牌长按快捷动作）、AppUpdateChecker、WeekMaskUtils
│   └── widget/      # 4 款多尺寸原生小组件（NextClass 2×2 / Today 4×2 / Week 4×2 / Agenda 4×4）
├── app/src/main/res/xml/shortcuts.xml                # 桌面长按静态快捷动作声明
├── docs/SCHOOL_ADAPTER_AGENT_GUIDE.md                # AI Agent 编写学校导入脚本完整指南
├── docs/RELEASE_SIGNING.md                           # GitHub Actions 打包与签名配置说明
├── AGENTS.md                                         # 仓库架构与开发规范（供 AI Agent 阅读）
└── LICENSE                                           # GNU AGPL-3.0 协议全文
```

## 构建与测试

环境要求：JDK 17+（推荐 JDK 21）、Android SDK 36。

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 贡献新学校导入脚本

欢迎提交 PR 到 `app/src/main/assets/schools/school_registry.json`！
如果你使用 AI Agent（如 Cursor / Claude / Gemini / Antigravity），请先让它阅读：

- [AGENTS.md](./AGENTS.md)
- [docs/SCHOOL_ADAPTER_AGENT_GUIDE.md](./docs/SCHOOL_ADAPTER_AGENT_GUIDE.md)

## 开源协议

本项目采用 **[GNU Affero General Public License v3.0 (AGPL-3.0)](./LICENSE)** 协议开源。

- 允许自由学习、使用、修改与分发源码；
- **任何修改后的衍生作品或通过网络向用户提供的服务，都必须同样以 AGPL-3.0 完整开源**，防止闭源商用套壳。
