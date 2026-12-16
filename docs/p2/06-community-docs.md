# P2.6 社区与文档：README、管理员手册、Issue/PR 流程与翻译

> 目标：新玩家能在 5 分钟内完成安装；服务器管理员能查到每一个配置项；Issue 能带着足够信息进来；翻译可协作。

## 1. 现状

- 仓库只有 `docs/CURSEFORGE.md` 和 `docs/CURSEFORGE.zh_CN.md`，没有根目录 `README.md`；GitHub 首页缺少介绍、截图、安装步骤。
- `mods.toml` 已补 `issueTrackerURL`、`logoFile`、`authors/credits`，但还没有 Issue/PR 模板。
- 语言只有 `en_us.json` / `zh_cn.json`；没有翻译流程/术语表。
- 文档主要面向 CurseForge 用户，服务器管理员配置（`config/narutoloading-server.properties`）只有零散说明。
- 已知限制（需要同名媒体文件、依赖 FFmpeg、客户端/服务端差异）散落在 FAQ 中，缺少统一“兼容性矩阵”。

## 2. 根目录 README

建议结构：

1. **Banner + 一句话**：视频加载界面 + 世界内视频墙；Logo 用 `src/main/resources/logo.png`。
2. **GIF/截图**：加载界面、墙编辑器、多墙场景；文件放 `docs/assets/`，控制体积（GIF ≤ 8 MB，PNG 压缩）。
3. **功能列表**：加载屏、视频墙、发光、结构方块、Embeddium、服务端同步。
4. **Quick start**：安装模组 → 安装 FFmpeg/ffprobe → 放入 `narutoloading/` 视频 → 打开设置（F12）。
5. **Requirements**：FFmpeg/ffprobe 同版本同目录；yt-dlp 可选；Modern UI/Naruto UI 客户端必需；Java 版本按分支。
6. **客户端 vs 服务端**：加载屏纯客户端；墙需要服务端；其他玩家需要同名文件。
7. **Compatibility**：Forge 1.20.1 / NeoForge 1.21.1；Embeddium、Iris/Oculus、Modern UI、Naruto UI、Duplicationless。
8. **文档链接**：管理员手册、FAQ、Profiling、Crowdin、Issue。
9. **License/Credits**：LGPL-3.0；不捆绑媒体；FFmpeg/yt-dlp 的版权说明。

写作规则：

- 默认英文；中文版 `README.zh_CN.md` 与英文同步更新。
- 不承诺未实现的功能；P2 阶段的功能用“计划中”标注，不写成已支持。
- 不写“无需配置即可播放任意视频”；FFmpeg 依赖必须明确。

## 3. 管理员手册

新增 `docs/admin/server-config.md`，按 `ServerConfig` 的键分组：

- **建墙规则**：`wallBlocks`、`builderItem`、`wallMaxSide`、`wallMaxArea`、`editDistance`。
- **权限与配额**（P2.1）：`allowPlayerBuild`、`playerBuildPermissionLevel`、`opBypassLevel`、`allowAnyoneEdit`、`legacyWallsOpen`、`maxWallsPerPlayer`、`maxWallsPerDimension`、`allowedDimensions`、`blockedDimensions`。
- **限流/审计**：`buildCooldownTicks`、`maxUpdatesPerMinute`、`auditLog`、`syncWallsPerPage`。
- **媒体分发**（P2.2，默认关闭）：`mediaDistribution`、`mediaUploadMaxBytes`、`mediaAllowedFormats`、权限等级。
- 每个键给出：默认值、范围、改完是否需要重启、示例。
- 加“公开服建议配置”一节：owner-only 编辑、每玩家上限、审计开启、禁用分发。
- 加“迁移/回滚”一节：从旧版本升级时 `legacyWallsOpen` 的作用；协议版本不一致的表现。

## 4. 兼容性与已知限制

新增 `docs/COMPATIBILITY.md`：

| 组件 | 状态 | 说明 |
| --- | --- | --- |
| Forge 1.20.1 | 支持 | Java 17 |
| NeoForge 1.21.1 | 支持 | Java 21 |
| FFmpeg/ffprobe | 必需 | 同版本、同目录；PATH/游戏目录/自定义目录 |
| yt-dlp | 可选 | 仅下载链接 |
| Modern UI | 客户端必需 | 版本范围见 mods.toml |
| Naruto UI | 客户端必需 | jar 由构建/发布提供 |
| Duplicationless | 可选 | 立即删墙事件 |
| Embeddium | 兼容 | 隐藏面剔除 |
| Iris/Oculus/光影 | 部分兼容 | 墙走 entityTranslucent；加载屏 YUV 自定义绘制 |
| 5.1/7.1 音频 | 计划下混 | 当前只支持 mono/stereo |

同时记录“每个玩家需要同名媒体文件”“服务器只同步名字/哈希”等限制。

## 5. Issue 模板

`.github/ISSUE_TEMPLATE/bug_report.yml` 必填字段：

- 模组版本、Minecraft 版本、加载器（Forge/NeoForge）及版本；
- 客户端/服务端/单人；
- FFmpeg/ffprobe 路径与 `ffmpeg -version` 输出（至少版本行）；
- 是否使用光影/Embeddium/其他 UI 模组；
- 复现步骤、预期/实际；
- 日志：`logs/latest.log`、`logs/narutoloading-error.log`（说明可脱敏）；
- 媒体信息：容器/编码/分辨率/帧率/声道（不需要上传视频本身）。

`feature_request.yml`：使用场景、期望行为、是否影响服务端、是否愿意测试。

`config.yml`：引导先读 FAQ/兼容性，提供 Discussions/CurseForge 链接。

## 6. PR 与发布流程

新增 `.github/PULL_REQUEST_TEMPLATE.md`：

- 改了什么、为什么、影响哪些版本/分支；
- 是否改 NBT/网络协议/配置键（必须提升版本并写迁移说明）；
- 是否改 premain/agent 路径；
- 手动验证步骤（不要求 CI 跑客户端）；
- 截图/GIF（UI 改动）。

发布 checklist（`docs/RELEASE.md`）：

1. `mod_version` bump；公开发布项目更新 `CHANGELOG.md`（未发布内部迭代不更新，遵循用户规则）。
2. 两个分支都 `gradlew build`；按分支 JDK 17/21。
3. 生成/更新 CurseForge 描述、logo、截图。
4. 打 tag / GitHub Release；`publish.yml` 矩阵发布。
5. 更新兼容性矩阵、管理员手册、README 的功能状态。
6. 归档本次 release 的 `narutoloading-error.log` 处理方式/已知问题。

## 7. 翻译流程

- 语言文件：`src/main/resources/assets/narutoloading/lang/en_us.json` 与 `zh_cn.json`；键名保持稳定，新增键先加英文。
- 使用 Crowdin（或 GitHub PR）维护翻译；提供术语表：
  - wall / 视频墙、frame / 边框、media / 媒体、loading screen / 加载界面、glow / 发光。
- 占位符 `%s`、`%1$s` 必须保留；不翻译命令名/键名/配置键。
- 合并前检查 JSON 合法性、键数量一致、无缺失 `narutoloading.*` 键。
- 机器翻译仅作初稿，发布前由母语者审阅；中文文案遵循现有风格（简洁、面向玩家）。

## 8. 素材与截图

- `docs/assets/` 存放 README 用图片；GIF 用 FFmpeg 从游戏录制裁剪，控制体积。
- 截图不包含服务器 IP、玩家隐私、未授权视频内容。
- Logo 已使用 `src/main/resources/logo.png`；如需 banner，单独生成并注明来源/授权。
- CurseForge 图片与 README 复用同一套素材，避免版本漂移。

## 9. 落地步骤

1. **README + 兼容性矩阵**：先写英文，再同步中文；补 3-5 张截图/GIF。
2. **管理员手册**：以 `ServerConfig` 现有键为骨架，P2.1/P2.2 的新键随实现追加。
3. **Issue/PR 模板**：bug 模板先上线，减少无效报告。
4. **发布 checklist**：与 CI/CurseForge 流程对齐。
5. **Crowdin/翻译**：先整理术语表和键清单，再开翻译项目。
6. **Profiling 文档**：与 P2.5 的 JFR/Spark 文档合并。

## 10. 验收

- GitHub 首页能直接看到功能、安装步骤、截图、兼容性和文档入口。
- 管理员能在 `server-config.md` 找到每个配置键的默认值、范围和示例。
- Bug 模板能收集到版本、加载器、FFmpeg、光影、日志、复现步骤。
- 中英文 README 与语言文件键保持一致；无缺失/多余键。
- 发布 checklist 可被另一个维护者按步骤执行。

## 11. 风险

- **文档与实现漂移**：P2 功能未实现前不写成“已支持”；实现后同一 PR 更新文档。
- **截图版权**：演示视频可能涉及第三方版权；README 注明仅作演示，不随模组分发。
- **翻译质量**：机器翻译直接上线会损害体验；保留审阅环节。
- **模板过重**：Bug 模板字段太多会吓退用户；必填只保留定位问题的最小集合。
