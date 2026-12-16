# P2.1a 管理员交互屏幕（Naruto UI）

> 结论：可以做，而且适合用 Naruto UI 做。它是纯客户端屏幕，数据由服务端按权限提供；现有 `/narutoloading wall ...` 命令继续保留，作为无客户端模组/自动化场景的兜底。
>
> 当前落地：`/narutoloading admin` 已能打开 Overview / Walls / Policy / Audit / About；墙列表已改为服务端分页/搜索，详情、打开编辑器、删除、清空、chown、传送、审计筛选已接入；Policy 已支持写入（字段校验 + 乐观版本 + 审计）；墙同步已分页，协议版本 `5`。剩余：配置编辑防抖和 admin 文案本地化。

## 1. 为什么适合 Naruto UI

Naruto UI 已经具备做管理面板需要的组件：

- `MuiSettingsScreen`：左侧导航/标题/页脚/动作栏，适合 Overview、Walls、Policy、Audit 多页。
- `MuiSettingsPage` / `MuiSettingsSection`：`textField`、`number`、`toggle`、`dropdown`、`list`、`button`、`enabledWhen`、`customLayout`，适合服务器配置表单。
- `MuiMasterDetail`：左列表 + 右详情，窄窗口自动上下堆叠，适合墙列表。
- `MuiLazyList`：按需创建行，适合几千面墙的列表。
- `MuiSearchField`：带防抖的搜索框，适合按 owner/媒体/位置筛选。
- `MuiBadge` / `MuiChip`：状态标签、维度/权限筛选。
- `MuiDialog`：删除/清空/转移 owner 的二次确认。
- 现有主题/流光/背景/Logo 体系可直接复用，管理界面不会和玩家设置界面割裂。

参考实例：

- `D:\ModDev\NarutoOverlay\src\main\java\me\kall\narutooverlay\config\ui\NarutoConfigScreen.java`：多页 `MuiSettingsScreen`、collapsible card、`MuiDialog`、主题/背景接入。
- `D:\ModDev\ModernEmb\src\main\java\me\kall\modernemb\compat\embeddium\EmbeddiumMuiScreen.java`：把外部 option 页面映射成 Naruto UI 页面、导航样式切换、actionBar/onCloseRequested。
- 现有 `NarutoScreen`（`client/ui/NarutoScreen.java`）本身就是多页设置屏幕，管理屏幕可以复用同一套 builder 和页面构造方式。

## 2. 定位与边界

**定位**

- 面向服务器管理员（权限等级可配置）的只读/可写面板。
- 一个屏幕内完成：查看服务器墙/配额/最近审计、搜索墙、查看详情、转移 owner、删除/清空、传送到墙、编辑墙媒体。
- 配置编辑只覆盖服务端墙策略（`ServerConfig`），不把客户端媒体/加载屏设置混进来。

**边界**

- 客户端必须有 NarutoLoading + Naruto UI；纯原版客户端/无 UI 的自动化仍用命令。
- 屏幕不是安全边界：每个操作都由服务端重新校验权限、距离、配额、版本。
- 不通过屏幕上传/下载视频；媒体分发仍按 P2.2 的独立开关。
- 不在管理屏幕里做完整的世界编辑器；墙的几何仍由建墙流程决定。

## 3. 页面结构

```text
+--------------------------------------------------------------------------+
| NarutoLoading Admin        [VIEW / EDIT]   server: xxx   protocol: 2     |
|--------------------------------------------------------------------------|
| Overview | Walls | Policy | Audit | About                                |
|--------------------------------------------------------------------------|
| [search..............] [dimension v] [owner v] [media v]                 |
| +----------------------+  +--------------------------------------------+ |
| | #a1b2  naruto        |  | Wall #a1b2            [owner] [OP]         | |
| | owner: Steve         |  | 12,64,-3 -> 27,79,-3   16x16              | |
| | 48m  [active]        |  | media: naruto  volume: 100%  glow: on     | |
| | #c3d4  opening       |  | owner: Steve  [transfer] [teleport]       | |
| | owner: Alex          |  | [open editor] [clear] [remove]            | |
| | 120m [dormant]       |  | recent: BUILD 2026-12-16 by Steve         | |
| +----------------------+  +--------------------------------------------+ |
|--------------------------------------------------------------------------|
| [reload] [save policy] [reload config]              status / errors     |
+--------------------------------------------------------------------------+
```

### 3.1 Overview

- 服务器维度、总墙数、各维度墙数、owner 数、当前配额使用、审计条数。
- 配置版本、协议版本、NarutoLoading/Naruto UI/Modern UI 版本。
- 只读；数据来自 `AdminSnapshotMessage`。

### 3.2 Walls

- 左侧 `MuiMasterDetail.master`：`MuiSearchField` + `MuiLazyList<AdminWallSummary>`。
- 右侧 `detail`：选中墙的详情、owner、位置/尺寸、媒体、音量、发光、最近审计、操作按钮。
- 搜索/筛选在服务端执行（分页），不把全部墙下发；客户端只保留当前页和已选详情。
- 行内用 `MuiBadge` 显示 `OWNER`/`OP`/`LEGACY`、`ACTIVE`/`DORMANT`、`MISSING_MEDIA`；`MuiChip` 做维度/owner 快捷筛选。
- 操作：
  - `Transfer owner`：输入玩家名或从在线玩家列表选择；`MuiDialog.confirm`。
  - `Teleport`：服务端校验权限/维度，传送到墙前方安全位置。
  - `Open editor`：复用现有 `OpenWallConfigMessage`，打开 `WallEditorPage`（媒体/音量/发光）。
  - `Clear interior` / `Remove`：`MuiDialog.confirm`，服务端再次校验 owner/OP、面积、距离。
- 旧墙 `owner=null` 用 `LEGACY` 徽标；`legacyWallsOpen` 控制可编辑性。

### 3.3 Policy

- 用 `MuiSettingsPage.section` 分组：
  - Build rules：`wallBlocks`（`MuiListEditor`/多行文本）、`builderItem`、`wallMaxSide`、`wallMaxArea`、`editDistance`。
  - Permissions：`allowPlayerBuild`、`playerBuildPermissionLevel`、`opBypassLevel`、`allowAnyoneEdit`、`legacyWallsOpen`。
  - Quotas/rate：`maxWallsPerPlayer`、`maxWallsPerDimension`、`buildCooldownTicks`、`maxUpdatesPerMinute`。
  - Dimensions：`allowedDimensions`、`blockedDimensions`（列表编辑，校验 `ResourceLocation`）。
  - Sync/audit：`syncWallsPerPage`、`auditLog`。
- 字段级校验：数字范围、方块/物品 id 是否存在于注册表、维度 id 格式；非法值不发送。
- `restart required` 的键用 `MuiBadge` 标记，保存到文件但不立即生效。
- 底部/动作栏：`Reload`（重新读文件）、`Save`（写文件并热应用）、`Undo`（恢复到打开屏幕时的快照）。写入用版本号防止两个管理员互相覆盖。
- 只读角色禁用所有输入（`enabledWhen`），但仍可查看。

### 3.4 Audit

- `MuiSearchField` + `MuiLazyList<AdminAuditEntry>`，按时间倒序；筛选 player/action/result/dimension。
- 每行：时间、actor、action、wall id、result、reason；点击可定位到 Wall 详情。
- 服务端只保留最近 N 条（例如 512）+ 磁盘日志；屏幕默认请求最近 100 条，分页加载。
- 不显示媒体绝对路径、IP、聊天内容。

### 3.5 About

- 服务器配置路径、协议版本、命令速查、文档链接、权限节点说明。
- 提供 `Copy command` 文本按钮（如 `/narutoloading admin`）方便分享。

## 4. 数据与协议

### 4.1 打开屏幕

```text
/narutoloading admin
  server: 检查 adminReadPermissionLevel
  -> AdminOpenMessage(readOnly, serverName, protocolVersion)
  client: NarutoAdminScreen.create(parent, state)
```

- 命令注册在 `WallCommands` 旁边；服务端命令仍以权限 2 为基础，读取/写入权限可分开。
- 客户端也可以从 `NarutoScreen` 的“服务器管理”入口打开，但仍需服务端回包确认权限。
- 没有服务端模组时：客户端提示“服务器未安装 NarutoLoading 或不支持管理屏幕”，命令不可用。

### 4.2 消息草案

| 消息 | 方向 | 内容 |
| --- | --- | --- |
| `AdminOpenMessage` | S→C | `readOnly`、服务器名、协议版本、配置版本 |
| `AdminSnapshotRequestMessage` | C→S | 请求 Overview |
| `AdminSnapshotMessage` | S→C | 维度/墙数/owner 数/配额/审计数/版本 |
| `AdminWallPageRequestMessage` | C→S | page、size、query、dimension、owner、media |
| `AdminWallPageMessage` | S→C | `List<AdminWallSummary>`、total、page、configVersion |
| `AdminWallDetailRequestMessage` | C→S | wall id/corners |
| `AdminWallDetailMessage` | S→C | 详情 + 最近审计 |
| `AdminConfigUpdateMessage` | C→S | key、value、expectedVersion |
| `AdminWallActionMessage` | C→S | action、corners、targetPlayer（chown/teleport/remove/clean） |
| `AdminActionResultMessage` | S→C | success、reason、newConfigVersion、updated wall |
| `AdminAuditRequestMessage` | C→S | 过滤条件、page、size |
| `AdminAuditMessage` | S→C | `List<AdminAuditEntry>`、total |
| `AdminDataChangedMessage` | S→C | 墙/配置变化，客户端节流刷新 |

- 所有 C→S 消息在服务端线程校验权限、参数、版本；`AdminActionResultMessage` 返回可读失败原因。
- `AdminDataChangedMessage` 只发给有读权限的玩家；屏幕关闭后不再处理。
- 协议版本提升；1.20.1/1.21 的网络注册差异放到 P2.5 的 `NetworkCompat`。
- 分页大小沿用 P2.1 的 `syncWallsPerPage` 或单独 `adminPageSize`；单包目标 < 128 KB。

### 4.3 服务端配置存储

`ServerConfig` 目前是静态终值。管理屏幕需要：

- 新增 `ServerSettings`（可变快照）：
  - `from(Config)` 读取并校验；
  - `apply(key, value)` 返回 `Result`；
  - `save()` 原子写 `config/narutoloading-server.properties`；
  - `reload()` 重读文件；
  - `version` 自增，供乐观并发。
- `ServerConfig` 的静态方法改为读 `ServerSettings.current()`，保持现有调用方不变。
- 可热应用：权限/配额/冷却/审计/分页/维度；需要重启：`wallBlocks`/`builderItem` 如果涉及注册表缓存，可在 reload 时重建缓存并热应用，否则标记重启。
- 写文件时保留未知键与注释（现有 `Config` 会重写；P2.1 可先接受重写，文档注明）。
- 两个管理员同时保存：版本不匹配 → 返回 `STALE_CONFIG`，屏幕提示刷新后重试。

## 5. 权限与安全

- `adminReadPermissionLevel` 默认 1，`adminWritePermissionLevel` 默认 2；OP 可配置。
- 服务端每条消息都重新检查，不依赖客户端 `readOnly` 标志。
- `teleport` 只允许到当前维度已加载/可加载的安全位置；限制距离/冷却；不对普通玩家开放。
- `chown` 目标必须是已知玩家（在线或缓存），记录审计；不能把墙转给不存在的 UUID。
- `remove/clean` 复用 P2.1 的 owner/OP/距离/面积校验；`clean` 仍然只删墙内非边框方块。
- 配置值白名单：方块/物品必须存在于注册表，维度 id 必须合法；数字范围在客户端和服务端各校验一次。
- 审计记录 actor、action、wall id、result、reason；失败也记录（限速）。

## 6. 屏幕实现建议

- 新增 `client/ui/admin/NarutoAdminScreen.java`，不塞进现有 `NarutoScreen`，避免玩家设置页变重。
- 复用 `NarutoTheme.resolve(...)`、`MuiWidgetFactory.shimmer()`、`MuiShimmerProfile`、`MuiLogo`，保持视觉一致；管理员用红色/琥珀色徽标区分角色。
- `MuiSettingsScreen.builder("NarutoLoading Admin")`
  - `.page("narutoloading.admin.nav.overview", ...)`
  - `.page("narutoloading.admin.nav.walls", ...)`
  - `.page("narutoloading.admin.nav.policy", ...)`
  - `.page("narutoloading.admin.nav.audit", ...)`
  - `.page("narutoloading.admin.nav.about", ...)`
  - `.actionBar(this::buildActionBar)` 放 Save/Reload/Status。
- Walls 页使用 `MuiMasterDetail` + `MuiLazyList` + `MuiSearchField`；Policy 页使用 `MuiSettingsSection` 表单；Audit 页使用 `MuiLazyList`。
- 状态对象 `AdminScreenState` 持有：snapshot、当前页、筛选、选中墙、配置版本、readOnly；数据消息只更新状态并 `reloadCurrentPage()`，不重建整个屏幕。
- 所有网络请求在客户端异步发送；返回前按钮显示 loading/disabled，避免重复提交。
- 本地化键独立命名：`narutoloading.admin.*`，中英文同步；命令/配置键不翻译。

## 7. 落地阶段

1. **只读面板**：`AdminOpen`/`Snapshot`/Walls 分页/Detail/Audit；服务端权限校验；UI 入口命令。验证 1k/10k 墙分页和搜索。
2. **配置读取与热重载**：`ServerSettings` + Policy 页只读 + Reload；先不做写入。
3. **配置写入**：字段校验、版本并发、Save/Undo、审计；逐项开放。
4. **墙操作**：chown/teleport/open editor/remove/clean；全部二次确认 + 审计。
5. **实时刷新**：`AdminDataChangedMessage` + 节流；多管理员同时操作。
6. **体验打磨**：角色徽标、错误提示、快捷键、About/文档链接。

## 8. 验收

- OP 通过 `/narutoloading admin` 打开面板；无读权限玩家被拒绝，且客户端不显示入口。
- 1 万面墙按页/搜索/筛选可用，不一次性下发完整列表。
- 配置修改有校验、版本冲突提示、保存后热应用/标记重启；旧配置文件仍可加载。
- chown/remove/clean/teleport 全部经过服务端二次校验，并出现在审计页。
- 只读管理员看不到可写的按钮/输入；普通玩家无法通过伪造消息执行管理操作。
- 关闭屏幕后不再收/处理管理数据包；服务器重启后配置与审计仍可查。

## 9. 风险

- **客户端依赖**：Naruto UI 是客户端模组；纯原版管理员只能用命令。文档需明确。
- **权限系统差异**：Forge 只有权限等级；LuckPerms 等权限节点需要通过可选 compat 反射，缺失时退回等级判断。
- **配置热重载**：`ServerConfig` 的静态缓存/方块注册表缓存可能持有旧值；逐项标记“需重启”，不要假装全部热生效。
- **数据量**：墙列表必须服务端分页/过滤，不能把 P2.1 的全量同步问题复制到管理屏幕。
- **误操作**：chown/clean 破坏性高；二次确认 + 审计 + 权限分离，必要时加“只读模式”默认。
- **UI 体量**：管理屏幕是一个较大的新页面；先做只读面板，确认 Naruto UI 的列表/详情在低 GUI 缩放/窄窗口下表现，再扩展写操作。
