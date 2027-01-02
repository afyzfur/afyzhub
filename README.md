<div align="center">

# AfyzHub

### 把聊天界面还给内容本身。

一个注重阅读、自由配置与个性化的 Android AI 聊天客户端。

**Android 8.0+ · Kotlin · Jetpack Compose · 免费开源**

[**下载开发版**](https://github.com/afyzfur/afyzhub/releases/tag/v0.4.1-dev)　·　[更新日志](CHANGELOG.md)　·　[反馈问题](https://github.com/afyzfur/afyzhub/issues)

</div>

---

## 简洁，但不简单

让回答成为界面的主角，把模型、思考、提示词和外观的选择留给你。

- **专注内容** — 流式回答与 Markdown 阅读，思考内容独立折叠，状态提示不打断正文。
- **自由连接** — 在一个客户端中管理多个 API 配置，按需切换模型与服务。
- **保留个性** — 提示词分组、角色卡、长期记忆，以及可以自行调整的聊天外观。

> 当前为 **v0.4.1-dev 开发预览版**。功能与交互仍在迭代，重要内容建议自行备份。

## 快速开始

1. **安装**：从 [Releases](https://github.com/afyzfur/afyzhub/releases) 下载 APK，支持 Android 8.0 及以上。
2. **连接**：进入「设置 → API 配置」，新建配置并填写服务地址和 API Key。
3. **选模型**：拉取模型列表，选择要使用的模型；聊天时也可从输入栏快速切换。
4. **开始聊天**：按需要调整思考程度、提示词与外观。

客户端无需注册或自建后端；模型及联网服务仍需相应的服务权限，费用与可用能力以服务商为准。

---

## 随手用，也能细致调

### 对话与阅读

- 流式输出可开关，生成过程中可停止并保留已生成内容。
- 支持 Markdown、失败重试、编辑重发、消息回滚与删除撤回。
- 思考过程仅在接口实际返回可见内容时展示，不伪造模型内部推理。
- 模型、Token 用量与耗时等元信息可按需显示，支持独立或合并气泡。

### 模型与参数

- 兼容 **OpenAI、Anthropic Claude、Google Gemini** 协议，可配置自定义服务地址。
- 多组 API 配置独立管理，模型列表可拉取、缓存与筛选。
- 生成长度、采样、惩罚和自定义 JSON 参数按单个 API 配置保存。
- 思考开关与强度按协议映射；实际支持范围由模型和所配置接口决定。

### 提示词与记忆

- 提示词支持分组、角色卡导入与多种注入方式。
- AI 优化结果先预览再应用，可继续编辑或撤销。
- 长期记忆可查看、编辑与整理，按设置参与聊天上下文。

### 会话与外观

- 抽屉会话列表支持置顶、星标、分组与搜索。
- 标题与简介在首轮自动生成，也可手动编辑或重新总结。
- 提供预设配色、动态取色、深色模式、消息气泡、头像和聊天背景设置。
- 顶部采用独立的抽屉圆泡与标题胶囊；输入栏、气泡及浮层采用直接跟手的凝光交互，释放时按控件大小和速度回弹，边缘与指尖光影更柔和。模型／思考浮层支持独立透视及共用材质的实时预览，开合与遮罩同步；凝光为试验功能，可关闭。 本轮已恢复增强前的柔和反馈，差异与待复核问题见 [凝光复查记录](docs/glass-review.md)。

### 联网与诊断

- 支持 Gemini 原生联网与可配置的检索能力，具体效果依赖所选服务。
- 请求日志可按时间、模型、提供商和失败状态筛选，敏感密钥脱敏。
- 内置浏览器支持网页阅读；JavaScript 默认关闭，可按需临时开启。

## 数据与你

API Key 与长期记忆内容使用 Android Keystore 支持的 AES-GCM 加密后存于本机。
使用模型、联网或提示词优化时，相关请求数据会发往你配置的服务；**本地保存不代表离线推理**。

旧配置会自动迁移，加密失败保留原文件。升级后，旧版本可能无法直接读取新的加密配置。

---

## 开发与构建

需要 **Python 3、JDK 17、Android SDK 37.0**（`sdkmanager 'platforms;android-37.0' 'build-tools;36.0.0'`）。编译与目标平台为 Android 17，最低支持 Android 8.0。Android 17 上连接局域网模型地址时需要允许访问本地网络，普通公网服务无需此授权。

```bash
git clone https://github.com/afyzfur/afyzhub.git
cd afyzhub
./gradlew assembleDebug
```

Windows PowerShell 使用 `./gradlew.bat assembleDebug`。APK 产物位于 `app/build/outputs/apk/`。
构建会自动规范本版更新日志并同步到应用内，详见 [发布规范](docs/releasing.md)。

<details>
<summary><strong>技术栈与自动验证</strong></summary>

| 领域 | 实现 |
| :--- | :--- |
| 界面 | Jetpack Compose · Material 3 |
| 架构 | MVVM · Koin |
| 网络 | OkHttp · SSE |
| 存储 | Room · DataStore |
| 序列化 | Kotlin Serialization |

- **checks**：Debug 构建、单元测试、Android Lint、Detekt 与日志脚本测试。
- **migrations**：Android 10 全量设备测试，包含 Room 历史迁移与数据保留。
- **startup**：Android 15 启动、主题、凝光及独立窗口交互回归，Android 17 启动、预览及预测性返回回归。
- **build**：main 的验证任务成功后构建签名 APK，并以仓库所有者身份发布。

PR 不读取签名凭据。安装标识与 namespace 保持 `com.afyzhub.chat`，以保留升级路径。
自动验证不替代真机体验验收，UI 设计稿也不代表所有设计均已实现。

</details>

## 一起完善 AfyzHub

发现问题，欢迎提交 [Issue](https://github.com/afyzfur/afyzhub/issues)；改进实现与文档，欢迎发起 [Pull Request](https://github.com/afyzfur/afyzhub/pulls)。

如果这个项目对你有帮助，也欢迎通过 [爱发电支持开发者](https://afdian.com/a/afyzhub)。免费使用与开源获取不受赞助影响。

**项目文档**　[版本状态](docs/v0.4.0-plan.md) · [发布规范](docs/releasing.md) · [审查记录](docs/audit-21-items.md) · [UI 设计稿](docs/ui-redesign.md)

## 作者与许可

AfyzHub 原作者：[afyzfur](https://github.com/afyzfur) · Copyright © 2026 afyzfur

[原始仓库](https://github.com/afyzfur/afyzhub) · [署名声明](NOTICE) · [GNU AGPL v3](LICENSE) · [第三方声明](THIRD_PARTY_NOTICES)

自 2026-12-27 许可迁移提交起，AfyzHub 自有代码采用 **AGPL-3.0-only**（仅第 3 版），不提供任何担保。迁移前的最后一个提交是 [22361a18](https://github.com/afyzfur/afyzhub/tree/22361a18a15165d473e0fb5f8fe9965245b2fbda)。已按 Apache 2.0 授出的权利不受影响；第三方代码、字体和品牌图标仍遵循各自许可。开发版版本号会复用，请以提交记录为准。

分发修改版时须按许可证保留适用声明、显著标注改动和日期，并按第 5、6 条为受覆盖的作品提供相应许可和完整对应源码。若修改版支持用户远程网络交互，还须按第 13 条向这些用户显著提供免费获取对应源码的方式。

**获取对应源码**：请使用 [Release](https://github.com/afyzfur/afyzhub/releases) 中与 APK 对应的源码链接，或打开官方构建的「设置 → 关于 → 本版本源码」。不要用滚动标签或 `main` 的最新内容代替特定构建的源码。构建步骤见上文和[发布规范](docs/releasing.md)。

---

<div align="center">

**AfyzHub** · 界面为内容服务

</div>

### 图片对话

输入栏「＋」可选择图片，每条最多 4 张，单张原图上限 20MB；图片自动校正方向并压缩为 JPEG，透明区域使用白底。可只发送图片，也可配合文字提问。发送前可预览、移除，历史消息可点击放大和双指缩放；重试及后续上下文继续携带图片。需选择支持视觉输入的模型及服务，纯文本模型可能拒绝图片请求。

图片保存在应用私有目录，不依赖临时相册授权；清除应用数据或卸载会删除附件。当前不支持视频、音频和文档附件。

### 图片生成

保留四种 API 协议，通过输入栏模型选择面板中的「当前模型生图设置」为每个 API 配置下的模型单独保存生图方式、比例、分辨率、质量和数量。自动识别常见 GPT Image、DALL·E 和 Gemini 图片模型；其他中转别名请手动选择，或指定「普通对话」关闭识别。

- **OpenAI 图片接口**：文生图使用 `/v1/images/generations`，用「＋」添加参考图后使用 multipart `/v1/images/edits`。GPT Image 原生尺寸为方形 1024×1024、横向 1536×1024、纵向 1024×1536，每次最多 4 张；DALL·E 3 仅单张且不支持编辑，DALL·E 2 仅支持方形文生图，其蒙版编辑接口暂未接入。
- **Gemini 原生生图**：使用 `generateContent` 的 TEXT/IMAGE 输出及参考图输入；2K/4K 需模型和服务支持。
- **Responses 生图工具**：选择支持 `image_generation` 工具的对话模型（并非图片模型名），支持参考图输入和单张图片输出。
- **聊天接口生图**：兼容通过 Chat Completions 返回 Markdown 图片、图片内容块或 message.images 的服务；`image_config` 为扩展参数，服务端可能忽略。

图片按原始字节保存到对话私有目录，点击可缩放、通过系统文件选择器另存原图，或授权只读临时文件分享。支持 Base64、HTTP(S) 图片 URL、Gemini inlineData 和 Responses image_generation_call；每张输出上限 20MB，最多 4 张。百炼万相接入异步任务轮询，未接入视频生成及超分专用接口。


生图请求采用独立长超时，不自动重试或重定向付费 POST，也不会用生图模型自动生成标题和记忆总结。停止/超时后服务端可能仍执行并计费，请先查看任务记录。`No available channel for model` 表示上游分组或渠道问题，客户端不能恢复失效渠道。

### 扩展生图接口

在输入栏模型按钮 →「当前模型生图设置」选择协议。新接口按当前模型配置单独保存，不增加或改动四种聊天协议：

- **精简 OpenAI Images 兼容**：只发送 `model` 和 `prompt`，不带 size、quality、n 等容易被冷门中转拒绝的可选字段。适用于实现 `/v1/images/generations` 的模型别名；当前仅文生图；标准 `/v1/images/edits` 请选择 OpenAI 图片接口。
- **SiliconFlow / Together**：调用各自的 Images API，模型 ID 必须是服务账号可用的精确名称。硅基流动最多传一张参考图；Together 仅文生图且支持 1～4 张输出。尺寸与参考图能力取决于具体模型。
- **OpenRouter 图片输出**：提供专用 `/api/v1/images`（支持图片专用模型和 `input_references`）及 `/api/v1/chat/completions` 两种入口；Chat 模式可选仅输出图片，模型须支持所选入口。
- **Seedream**：使用火山方舟同步图像接口 `/api/v3/images/generations`，支持 2K/4K 尺寸及参考图；需要对应模型版本支持。
- **Google Imagen**：使用 Gemini API 的 `predict` 路径和 Imagen instances/parameters 格式。API 地址、模型 ID 和 Key 必须对应 Google 原生服务。
- **AUTOMATIC1111 / Forge**：使用 `/sdapi/v1/txt2img` 或 `/img2img`，支持无 Key 服务及 Basic Auth（Key 填 `用户名:密码`）；模型填写 checkpoint 名。
- **百炼万相**：调用 DashScope 异步文生图并轮询任务；当前支持文生图。
- **自定义 JSON 接口**：配置相对路径、JSON 请求模板和图片结果字段路径；模板用完整 JSON 字符串值作为占位符，例如 `{"prompt":"{{prompt}}","model":"{{model}}","width":"{{width}}","height":"{{height}}"}`（宽高占位符替换为数值）。可用 `{{image}}`（data URI）或 `{{base64}}`（裸 Base64）传一张参考图；结果路径示例 `data.*.url`、`output.results.*.url`，裸 Base64 需开启对应选项。路径不允许 URL、查询参数或 `..`。

自动识别会依据常见模型名和已知服务主机名选择适配；中转站给模型起的自定义别名，请在模型生图设置里手动选择合适接口。所有适配都要求上游模型、Key 分组和渠道实际可用；兼容接口名称不保证中转站实现了对应协议。当前不包含 ComfyUI 工作流、超分专用端点或任意二进制 multipart 模板；其余自定义 JSON 请求可通过模板方式对接。

### 接口协议

支持 OpenAI通用（Chat Completions）、OpenAI Responses通用（Responses API）、Gemini通用（generateContent）、Anthropic通用（Messages API）。按服务实际提供的协议选择；Responses 使用 /v1/responses，支持文字、图片输入、流式正文及接口公开的思考摘要。已有协议配置保持原值。
