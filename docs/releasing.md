# 更新日志与发布规范

## 写给用户，不记录调试流水
- 当前版本保持一份按主题整理的最终状态，建议 6–10 条，最多 16 条，每条不超过 150 字。
- 格式为 `- **主题**：变化`。同主题必须完整合并，最新条目放最前；不保留来回调尺寸、重复修复与 CI 过程。
- 新事实不能只因字数超限而被删除，必须明确归纳；已知未解决问题不能写成已修复。
- 历史版本不自动改写，完整实现细节仍可查 Git 历史。

## 自动流程
`python3 scripts/compact_changelog.py --write` 自动合并当前版同主题/相同内容并统一格式。过长或过多的内容报错，不做截断式“精简”。

每次 Gradle `preBuild` 都先运行 `compactChangelog`，再通过 `syncChangelog` 将同一文件复制进应用资源。GitHub Release 的提取脚本也共用这一规范化逻辑；CI 校验提交版本已整理且脚本回归通过。后续更新不再重复堆积小节。

本地构建因此需要 Python 3、JDK 17 和 Android SDK 35。发布前执行：

```bash
python3 -m unittest discover -s scripts -p 'test_*.py'
python3 scripts/compact_changelog.py --write
./gradlew assembleDebug testDebugUnitTest lintDebug detekt
```

## 发布核对
- 根日志、应用内资源和 Release 的当前版正文必须一致。
- PR 不读取签名凭据；main 在 checks、Android 10 回归和 Android 15 启动/凝光回归通过后构建签名 APK。
- Release 以仓库所有者账号发布，不回退机器人身份。
- 滚动开发版版本字符串可能不变。官方构建通过 `GITHUB_SHA` 将同一提交写入关于页和 Release 的源码链接。请使用发布说明中的 ZIP 或按该提交检出源码，勿以标签自动归档代替。解压源码后可按 README 构建；不提供官方签名私钥。自行分发修改版时请提供该版本的对应源码并更新链接。
- 自动化通过不等同于真机视觉验收，尚未确认的问题需如实记录。