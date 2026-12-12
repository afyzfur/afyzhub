<div align="center">

# AfyzHub

**把聊天界面还给内容本身。**

一个 Android AI 聊天客户端，Kotlin + Jetpack Compose 构建。

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-green.svg)](https://www.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.21-purple.svg)](https://kotlinlang.org)
[![Release](https://img.shields.io/badge/version-v0.4.0--dev-orange.svg)](https://github.com/afyzfur/afyzhub/releases)

[下载 APK](https://github.com/afyzfur/afyzhub/releases) · [更新日志](CHANGELOG.md)

</div>

---

## 为什么是 AfyzHub

多数 AI 客户端把功能做成了面板堆砌。AfyzHub 的思路相反：界面为聊天内容服务，每一处设计都可以回答"为什么要出现在这里"——

- 发送状态只在输入栏出现一行字，气泡下不再挂"发送中"
- 思考过程折叠在正文旁，不与回答混排
- 流式回复逐字呈现，进度由内容本身说明

## 功能

### 对话

流式输出逐字呈现（SSE，可关闭），任何阶段可暂停且保留已生成内容。支持 Markdown、实际返回的思考内容、失败重试、编辑重发、消息回滚和删除撤回。消息元信息（模型、token 用量、耗时）可分项显示。

### 模型与配置

兼容 OpenAI、Anthropic Claude、Google Gemini 协议，可配置多组密钥和服务地址。模型列表可从服务端拉取并筛选；聊天输入栏可快速切换模型、思考开关与强度。思考过程仅在服务实际返回时展示。

### 参数、提示词与记忆

生成长度、采样、惩罚和自定义 JSON 参数按 API 配置独立保存；支持角色卡导入、提示词分组与多种注入方式。AI 优化先预览再应用，可撤销。长期记忆可查看、编辑和整理，按设置参与上下文。

### 会话管理

抽屉式会话列表，按时间分组、显示末条摘要，支持置顶、星标、自定义分组。可按标题、总结、简介、分组搜索，多个关键词空格分隔。

### 外观

多套预设配色、Material You 动态取色、深色模式、消息气泡、头像与聊天背景均可自定义。支持输入栏凝光材质与跟手回弹；背景、输入栏及模型/思考浮层可设置透视效果，增强透视可显示下层消息。

### 联网与日志

Gemini 原生联网搜索，设置页一键开关。请求日志记录提供商、模型与实际主机名（密钥脱敏），成功的请求也保留，可按时间、模型、提供商、只看失败叠加筛选。

### 隐私

API Key 和长期记忆内容使用 Android Keystore 支持的 AES-GCM 加密后存于本机；请求时仅发送给你配置的服务端。旧配置自动迁移，加密失败保留原文件。升级后旧版本不能直接读取加密配置。

## 快速开始

1. 从 [Releases](https://github.com/afyzfur/afyzhub/releases) 下载 APK 安装（Android 8.0+）
2. 设置 → API 配置，新建一组配置
3. 填入任一服务的 Key（自定义地址支持中转）
4. 拉取模型列表并选择，返回聊天

客户端无需注册或自建后端；使用模型或联网服务仍需对应的 API 配置与服务权限。

## 技术栈

| 层 | 选择 |
|---|---|
| UI | Jetpack Compose, Material 3 |
| 架构 | MVVM, Koin |
| 网络 | OkHttp（含 SSE 流式） |
| 存储 | Room, DataStore |
| 序列化 | Kotlin Serialization |

## 支持开发

AfyzHub 是完全免费开源的项目。如果它对你有帮助，欢迎通过爱发电赞助开发者，助力项目持续更新：

<div align="center">

[**⚡ 前往爱发电赞助**](https://afdian.com/a/afyzhub)

[![afdian](https://pic1.afdiancdn.com/static/img/welcome/button-sponsorme-hi.png)](https://afdian.com/a/afyzhub)

</div>

> 你的每一份支持都会变成更快的更新节奏和更多的功能。

## 本地构建

```bash
git clone https://github.com/afyzfur/afyzhub.git
cd afyzhub
./gradlew assembleDebug
```

Windows PowerShell 使用 `./gradlew.bat assembleDebug`；Linux/macOS 使用上面的命令。

需要 Python 3、JDK 17 和 Android SDK 35。构建会自动整理本版日志并同步到应用内；产物在 `app/build/outputs/apk/`。详见 [发布规范](docs/releasing.md)。

## 版本说明

当前版本为 **v0.4.0-dev**，属于开发预览版。下载与完整版本记录见 [GitHub Releases](https://github.com/afyzfur/afyzhub/releases) 和 [CHANGELOG.md](CHANGELOG.md)。

## 协议与贡献

[Apache License 2.0](LICENSE)。欢迎 Issue 与 Pull Request。

---

<div align="center">

**AfyzHub** · 界面为内容服务

</div>

## 开发与验证
- `checks`：Debug 构建、单元测试、Android Lint、Detekt 与日志脚本测试；PR 不读取签名凭据。
- `migrations`：Android 10 全量设备测试，包含 Room 历史迁移及数据保留；schema 位于 `app/schemas/`。
- `startup`：Android 15 启动、主题及凝光交互回归。视觉效果仍需真机验收。
- main 的三项验证成功后构建签名 APK，并以仓库所有者身份更新开发预览 Release。
- 安装标识及 namespace 保持 `com.afyzhub.chat`，以保留升级路径。
- [版本状态](docs/v0.4.0-plan.md) · [发布规范](docs/releasing.md) · [审查记录](docs/audit-21-items.md)。
- [UI 设计稿](docs/ui-redesign.md) 只记录设计意图；HTML 搜索与浏览器兼容性仍依赖上游页面和系统 WebView。浏览器 JavaScript 默认关闭，可按需临时开启。
