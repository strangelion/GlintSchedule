# 琉课（GlintSchedule）

> 纯原生 Android 课程表与课前/课后自动化应用 —— **无广告 · 真 AGSL 液态玻璃 · 主进程零 WebView · 零后台轮询 · 多品牌灵动岛 · GNU AGPL-3.0 开源**

[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](./LICENSE)

> **包名说明**：为保障老版本平滑覆盖升级（不丢失本地课表与设置），内部 Android `applicationId` 与 Kotlin 包名暂保留为 `com.pureschedule.app`。

## 为什么做琉课？

- 小爱课程表关停，而现有第三方课表往往广告繁多、界面臃肿、常驻 WebView 耗电占内存、后台被杀后漏提醒。
- **琉课（GlintSchedule）** 使用 **Kotlin + Jetpack Compose 纯原生** 编写，主进程完全不加载 WebView / Chromium 内核；使用系统级 `AlarmManager` 精准唤醒与原生 `Chronometer` 通知倒计时，真正做到轻量、省电、准时。

## 核心特性（v1.3.0）

- **AGSL 真液态玻璃悬浮底栏（支持自动隐藏）**：
  - Android 13+ 基于 `RuntimeShader` + `RenderEffect` 实现实时磨砂模糊、圆角边缘折射、轻微色散与菲涅耳高光，支持按住拖动水滴透镜切换页面（Android 12 及以下自动回退为 `Haze` 毛玻璃）。
  - 默认开启 **滚动时自动隐藏底栏**（纯 `NestedScrollConnection` 驱动，零定时器耗电），下滑浏览收起底栏释放视野，上滑或轻触底部指示条即刻唤回。
- **课表个性化与非本周视图**：
  - 支持本地相册选图作为课表壁纸（两段式降采样压缩、零联网隐私安全）及遮罩浓度调节。
  - 支持自定义格子高度（紧凑 / 标准 / 舒展）、课程卡片圆角及 **显示非本周课程**（虚化灰显并标注 `[非本周]`）。
- **多品牌灵动岛 / 实时活动适配**：
  - 兼容 Android 16 实况通知（`POST_PROMOTED_NOTIFICATIONS` / `ProgressStyle`）、小米 HyperOS 焦点通知、OPPO ColorOS / vivo OriginOS / 魅族 Flyme 扩展参数，无白名单时平滑回退为原生倒计时通知。
- **简洁分层设置 & 分段可折叠自动化**：
  - **设置** 收敛为 5 大清晰分类（外观与课表视效 / 灵动岛与通知提醒 / 课表导入与备份 / 学期与排课管理 / 权限体检）。
  - **自动化** 采用「课前动作 / 课后恢复 / 单课规则」分段切换 + 三组可折叠摘要卡片，告别冗长滚动列表。
- **多渠道离线 / 沙盒导入**：
  - **搜索学校教务一键导入**（独立 `:importer` 沙盒进程，退出即销毁 WebView）：内置 60+ 高校与通用教务预设（支持按名称/简称/拼音搜索），兼容新/旧正方、强智、树维/金智、URP、青果与小爱 `AISchedule` 脚本，已加固 CAS/WebVPN 防白屏。
  - **AI 截图转课表**（零联网）：一键复制专用提示词，配合任意 AI 解析课表截图/PDF 后粘贴返回 JSON（自动剥离 Markdown 代码块与闲聊文字）即可导入。
  - 同时兼容 **WakeUp 导出文件**、**`.ics` 日历**、**JSON 备份** 导入与导出。
- **临时调课 / 节假日调休 / 考试倒计时 / 未排时间课程收纳 / 课前课后自动化**：
  - 静音/震动/勿扰与自动恢复（连堂课智能保持）、亮度调节、**雹（Hail）原生冻结联动**、Tasker/MacroDroid 广播、通知栏直接回复记作业、权限与防杀后台体检（检测雹/黑阈/Shizuku）。

## 目录结构

```text
GlintSchedule/
├── app/src/main/assets/schools/school_registry.json  # 高校教务预设与脚本注册表
├── app/src/main/java/com/pureschedule/app/
│   ├── data/        # Room 数据库 (v2)、Repository、ThemePrefs（外观/壁纸/底栏隐藏）
│   ├── engine/      # ScheduleCalculator、AlarmManager、AutomationExecutor、DynamicIslandAdapter
│   ├── importer/    # 学校注册表、WakeUp/ICS/JSON/AISchedule/AI 文本解析器
│   ├── model/       # 自动化规则、雹联动枚举、常用校园软件预设
│   ├── receiver/    # 闹钟/系统开机/快捷回复广播接收器
│   ├── ui/          # 纯 Compose UI（仅 ui/importer/PortalImportActivity 隔离使用 WebView）
│   └── widget/      # 原生 RemoteViews 今日/本周桌面小组件
├── docs/SCHOOL_ADAPTER_AGENT_GUIDE.md  # AI Agent 编写学校导入脚本完整指南
├── docs/RELEASE_SIGNING.md             # GitHub Actions 打包与签名配置说明
├── AGENTS.md                           # 仓库架构与开发规范（供 AI Agent 阅读）
└── LICENSE                             # GNU AGPL-3.0 协议全文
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
