# GitHub Actions 自动打包与签名配置指南

仓库已内置工作流 [.github/workflows/android-release.yml](../.github/workflows/android-release.yml)，支持：
- 每次 `push` / PR 自动校验 **WebView 隔离红线**、跑单元测试并打包 Debug / Release APK
- 推送 `v*` 标签（如 `git tag v1.2.0 && git push --tags`）时自动发布 GitHub Release 并附带 `SHA256SUMS.txt`

## 1. 生成正式签名密钥（只需一次）

```powershell
keytool -genkeypair -v -keystore release.jks -alias glintschedule -keyalg RSA -keysize 2048 -validity 36500
```

> **重要**：请妥善离线备份 `release.jks` 和密码，不要提交到 Git 仓库（`.gitignore` 已忽略 `*.jks` / `*.keystore` / `signing.properties`）。

## 2. 将 Keystore 转为 Base64（Windows PowerShell）

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks")) | Set-Clipboard
```

## 3. 在 GitHub 仓库中添加 4 个 Secrets

打开仓库 **Settings → Secrets and variables → Actions → New repository secret**，依次添加：

| Secret 名称 | 内容 |
| --- | --- |
| `KEYSTORE_BASE64` | 上一步复制的 Base64 字符串 |
| `SIGNING_STORE_PASSWORD` | keystore 密码 |
| `SIGNING_KEY_ALIAS` | 密钥别名（如 `glintschedule`） |
| `SIGNING_KEY_PASSWORD` | 密钥密码 |

## 4. 本地手动签名（可选）

在项目根目录创建 `signing.properties`（已被 `.gitignore` 忽略）：

```properties
storeFile=C:/path/to/release.jks
storePassword=your_store_password
keyAlias=glintschedule
keyPassword=your_key_password
```

然后执行：

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
.\gradlew.bat assembleRelease
```
