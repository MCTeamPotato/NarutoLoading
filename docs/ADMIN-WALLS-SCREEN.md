# 管理员墙体管理屏幕 · UI 设计稿

> 状态：**M1 已实现**（2026-12-17），M2/M3 未实现。
> 实现备注：入口 `/narutoloading admin`，列表使用 NarutoUI 的 `MuiLazyList`（固定高度、行复用），动作使用 `WallClaimRequestMessage` / `WallTeleportRequestMessage`，不走客户端执行服务端命令。协议已升到 `4`。NarutoUI 依赖基线升到 `1.20.1-1.11.0`。
> 配套：P1 墙治理（`WallPolicy`、`WallAudit`、`WallPolicyMessage`）、NarutoUI（`MuiLazyList`、`MuiSettingsPage`、`MuiDialog`）。
> 目标读者：维护者本人；实现时按"M1 → M2 → M3"分步落地，每步可独立发布。

---

## 1. 定位与边界

**做什么**：给服务器管理员一个集中的墙体检与处置界面——浏览、定位、改片、清理、删除、认领，一步到位，而不是靠 `/narutoloading wall list` 刷聊天框。

**不做什么**：

- 不做服务器配置编辑器（`narutoloading-server.properties` 仍由文件 + `/narutoloading reload` 管理）。
- 不做媒体分发、缩略图生成（属于 P5）。
- 不做审计流回看（P1 的审计只写日志文件，本屏幕只展示"我这次会话操作过什么"）。
- 不替代普通玩家的 `WallsPage`；两者共用数据，但入口与权限不同。

**原则**：

1. 管理屏幕只是"更好用的入口"，任何操作最终仍由服务端 `WallPolicy` 校验。
2. 非管理员看不到入口，也打不开屏幕（服务端拒绝打开请求）。
3. 数据只读优先：先让管理员"看得清"，再逐步开放"改得动"。

---

## 2. 入口与权限

| 入口 | 行为 |
| --- | --- |
| `/narutoloading admin`（服务端命令，权限等级 ≥ `adminPermissionLevel`） | 服务端校验后发 `OpenAdminWallScreenMessage`，客户端打开 `NarutoScreen` 并停在管理页 |
| NarutoScreen 左侧导航 | 仅当 `ClientWallPolicy.isAdmin()` 为真时，动态插入"墙管理"导航项；否则整项不渲染 |

- 复用 P1 已有的 `WallPolicyMessage.admin` 字段，不新增权限通道。
- 打开消息本身不带数据，避免旧客户端/伪造包拿到额外信息：客户端收到后只负责 `setScreen`，数据仍走正常同步。
- 若管理员在屏幕打开期间被降权（`/narutoloading reload` 后策略变化），收到新的 `WallPolicyMessage` 时自动退出管理页并提示。

---

## 3. 信息架构

页面标题：`世界视频墙 · 管理`；副标题显示当前维度与墙总数。

```
┌─────────────────────────────────────────────────────────────────────┐
│ 世界视频墙 · 管理            overworld · 共 42 面 · 你拥有 7 面      │
├─────────────────────────────────────────────────────────────────────┤
│ [搜索媒体/坐标/玩家…]   [维度: 当前 ▾]  [排序: 距离 ▾]  [刷新]      │
├───────────────────────────────┬─────────────────────────────────────┤
│ ● #1  32×18  12m  stone…      │  墙 #1                              │
│   owner: Steve  media: a.mp4  │  位置   120, 64, -330 → 152, 82 …   │
│ ● #2  16×9   40m  quartz…     │  尺寸   32×18 · 面积 576            │
│   owner: 无主   media: 跟随    │  维度   overworld                   │
│ ● #3 …                        │  所有者 Steve                       │
│                               │  创建   2026-12-17 21:04            │
│                               │  修改   Alex（2026-12-17 21:10）    │
│                               │  媒体   a.mp4   音量 100%           │
│                               │  [传送] [改片…] [清空…] [删除…]     │
│                               │  [认领]（仅无主墙）                  │
├───────────────────────────────┴─────────────────────────────────────┤
│ 本次会话：改片 x2 · 清空 x1 · 删除 x1（最近 10 条，仅本地）          │
└─────────────────────────────────────────────────────────────────────┘
```

- **左栏**：`MuiLazyList<Wall>`，固定高度（约 360dp，随窗口高度 `0.55×`），自身滚动，避免与外层页面滚动嵌套冲突。
- **右栏**：选中墙的详情卡片；宽屏并排，窄屏（< 900dp）上下堆叠，列表在上。
- **底部**：会话操作回执（本地内存，10 条），不请求服务器审计。

---

## 4. 各区域设计

### 4.1 工具栏

| 控件 | 类型 | 说明 |
| --- | --- | --- |
| 搜索 | `textField` | 匹配媒体名、owner 名、`x,z` 坐标前缀；空串显示全部；防抖 200ms |
| 维度 | `dropdown` | M1 只有"当前维度"（数据来源限制，见 §6）；M2 接全维度列表后启用 |
| 排序 | `dropdown` | 距离（默认）/ 面积 / 创建时间 / 所有者 / 媒体名 |
| 刷新 | `button` | 客户端本地重排 + 请求一次同步；不重启任何播放 |

工具行放在一个 `section` 里，左对齐；搜索框占剩余宽度。

### 4.2 墙列表行

每行单行紧凑布局（高度约 44dp）：

- 状态点：正常 / 缺媒体（P3 后接入）/ 无主 / 播放失败（P6 后接入）。M1 只用"无主"一种颜色。
- `#序号`、`宽×高`、`距离`、媒体名（空串显示"跟随素材库"）。
- `owner: 名字 / 无主`，过长截断。
- 选中行高亮（`MuiLazyList.selected`）。

行内不放操作按钮，避免误触；所有动作集中在右栏。

### 4.3 详情卡片

字段只读展示 + 动作按钮：

- 位置：左下角与世界坐标；提供"复制坐标"（复制到剪贴板）。
- 所有者：解析 UUID → 在线/离线玩家名；解析不到显示 UUID 前 8 位。
- 创建/修改时间：`CreatedAt`/`UpdatedBy`，无值显示"—"。
- 媒体与音量：直接显示，不在管理页内联编辑（改片跳到 `WallsPage` 或弹 `MuiDialog` 选择媒体，见 4.4）。
- 面积：来自 `wall.shape().areaInvolved().size()`。

### 4.4 动作

| 动作 | 交互 | 服务端 |
| --- | --- | --- |
| 传送 | 直接发命令请求（新增 `/narutoloading wall tp <pos>`，管理员权限） | 传送到墙中心上方，落地保护 |
| 改片 | `MuiDialog` + 素材下拉（复用 `MediaRepository`），确认后发 `WallUpdateMessage` | 走 P1 `EDIT` 校验 |
| 清空 | 二次确认 `MuiDialog.confirm`，文案同玩家页 | 走 P1 `CLEAN` 校验 |
| 删除 | 二次确认，说明"只删定义，保留框架" | 走 P1 `REMOVE` 校验 |
| 认领 | 仅 `Owner == null` 时显示；二次确认 | 新增 `WallClaimRequestMessage`（管理员），或直接复用命令语义 |
| 批量 | M3：多选模式 + 底部"对 N 面执行…" | 逐条请求，逐条审计 |

失败时统一：右侧详情卡顶部出现红色提示条（`section.note` 样式），文本用服务端返回的拒绝原因；同时底部会话回执追加一条失败记录。

### 4.5 空态与异常态

| 状态 | 表现 |
| --- | --- |
| 未连接服务器 | 整页提示"进入装有 NarutoLoading 服务端的世界后可管理墙体"，禁用工具栏 |
| 无墙 | 工具栏下方空态卡片，附建造提示 |
| 搜索无结果 | 列表区空态"没有匹配的墙"，保留搜索框 |
| 非管理员误开 | 不应发生；若发生，显示"你没有管理权限"并自动返回上一页 |
| 同步中 | 列表保留旧数据 + 顶部细进度条；不整页 shimmer，避免每次操作闪屏 |

---

## 5. NarutoUI 落地方式

- 新建 `AdminWallsPage implements SettingsPageBuilder`，挂在 `NarutoScreen` 的新页面 `PAGE_ADMIN = "narutoloading.nav.admin"`。
- 页面主体用 `page.customLayout(...)` 构建两栏 `LinearLayout`：
  - 左栏固定高度容器内放 `MuiLazyList<Wall>`（`rowFactory` / `rowBinder` / `items` / `onRowClicked` / `selected`）。
  - 右栏用 `MuiSettingsSection` 的只读行（`description`/`value`）+ `button`，复用现有主题与 shimmer。
- 工具栏用一个 `section`，控件用 `MuiSettingsSection` 自带方法，保持与其他页面一致。
- 详情区动作按钮用 `MuiControls.button(...)`；确认弹窗用 `MuiDialog.confirm`。
- 列表数据变化后调用 `MuiLazyList.items(...)` + `selected(...)` 重新绑定；单墙更新优先 `refreshRow(wall)`，保持滚动位置。
- 屏幕注册：`NarutoScreen.build` 里仅在 `ClientWallPolicy.isAdmin()` 时 `.page(PAGE_ADMIN, ...)`；导航项由 NarutoUI 的页面注册自动出现。

---

## 6. 数据与协议

### M1（当前维度，零新增数据）

- 数据源：`WallManager.getIn(level.dimension().location())`，与 `WallsPage` 完全相同。
- 复用 `WallSyncMessage` / `WallPutMessage` / `WallRemoveMessage`。
- 局限：只能管理当前维度的墙。文档与 UI 上都显式标注"当前维度"。

### M2（全维度列表，需新增协议）

- 新请求：`AdminWallsRequestMessage{dimensionFilter, token}`。服务端校验 `WallPolicy.isAdmin` 后回 `AdminWallsMessage{token, dimension, ListTag, pageIndex, totalPages}`。
- 分页沿用 P2 的字节预算思路（16–32 KB/页），避免大服一次全量。
- 客户端聚合后填充列表；切换维度筛选时重新请求，并显示加载态。
- 协议版本再 bump 一次；旧客户端连新服务端不受影响（旧客户端不会发这个请求），但新客户端连旧服务端需要降级为 M1 行为。

### 认领与传送

- 传送：新增服务端命令子节点 `wall tp`，管理页按钮通过 `sendCommand`（客户端命令发送通道）触发；不引入新包。
- 认领：优先复用命令（`/narutoloading wall claim <pos>`，已存在）通过 `sendCommand` 触发；若交互体验需要即时回执，再评估加 `WallClaimRequestMessage`。

> 说明：Minecraft 客户端没有直接执行服务端命令的公开便捷 API，实际实现时可在 `ClientPacketHandler` 增加 `RunServerCommandMessage` 的通用通道，或让按钮触发一个轻量请求包。**这一点在实现前需要先验证 Forge 1.20.1 下的可行路径，写进实现备注。**

---

## 7. 状态与刷新

- 页面持有：`search`、`dimensionFilter`、`sort`、`selectedWall`、`sessionLog`。
- `NarutoScreen.remoteChanged()` 已经会在同步/增删改时刷新页面；管理页重排时保持 `selectedWall`（按四角 + 维度匹配），找不到则回退第一条。
- 操作成功后本地立即更新（乐观更新），服务端广播到达后以服务端数据覆盖。
- 所有服务端结果（成功/拒绝）都追加到 `sessionLog`，最多 10 条，仅本地。

---

## 8. i18n 键（新增，zh_cn / en_us 同步）

```text
narutoloading.nav.admin              墙管理 / Wall admin
narutoloading.admin.title            世界视频墙 · 管理
narutoloading.admin.subtitle         浏览、定位与处置服务器上的视频墙
narutoloading.admin.search           搜索
narutoloading.admin.search.desc      按媒体名、所有者或坐标筛选
narutoloading.admin.dimension        维度
narutoloading.admin.sort             排序
narutoloading.admin.sort.distance    距离
narutoloading.admin.sort.area        面积
narutoloading.admin.sort.created     创建时间
narutoloading.admin.sort.owner       所有者
narutoloading.admin.sort.media       媒体名
narutoloading.admin.refresh          刷新
narutoloading.admin.count            %s 面墙
narutoloading.admin.empty            这个维度还没有视频墙
narutoloading.admin.noResult         没有匹配的墙
narutoloading.admin.unavailable      现在无法管理墙体
narutoloading.admin.unavailable.desc 进入装有 NarutoLoading 服务端的世界后才能管理墙体。
narutoloading.admin.detail           墙详情
narutoloading.admin.copy             复制坐标
narutoloading.admin.copy.done        坐标已复制
narutoloading.admin.teleport         传送
narutoloading.admin.claim            认领这面墙…
narutoloading.admin.claim.message    把一面无主墙登记到你名下；之后只有你或管理员可以修改。
narutoloading.admin.session          本次会话
narutoloading.admin.session.none     还没有操作
narutoloading.admin.denied           你没有管理权限
narutoloading.admin.owner.legacy     无主
narutoloading.admin.dimension.current 当前维度
narutoloading.admin.tooMany          墙数量较多，已按页加载
```

---

## 9. 实施步骤

### M1 · 只读浏览 + 单墙处置（当前维度）

1. `NarutoScreen` 增加 `PAGE_ADMIN`，仅管理员可见；新增 `AdminWallsPage`。
2. 工具栏（搜索/排序/刷新）+ `MuiLazyList` + 详情卡。
3. 改片 / 清空 / 删除 / 认领，复用 P1 消息与命令。
4. 会话回执与空态。
5. 验证：非管理员看不到入口；越权操作被拒并有提示；列表 200+ 面滚动流畅。

### M2 · 全维度与分页

1. `AdminWallsRequestMessage` / `AdminWallsMessage`（分页）。
2. 维度筛选生效；新客户端连旧服务端降级为 M1。
3. 验证：1000 面墙跨维度加载不超包、不卡客户端 tick。

### M3 · 批量与体验闭环

1. 多选模式 + 批量清理/删除（逐条请求，逐条审计）。
2. 详情跳动定位（点击坐标高亮/准星提示，不强制传送）。
3. 验证：批量删除 50 面墙后客户端与服务端一致，无残留索引。

---

## 10. 验收标准

- 只有服务端判定为管理员时，导航项和命令入口才可用；伪造消息无法打开。
- 列表 200 面墙滚动稳定，无逐帧重建；选中状态在同步刷新后不丢失。
- 改片/清空/删除/认领均能看到明确成功或拒绝原因；拒绝原因与服务端文案一致。
- 所有操作在 `[AUDIT]` 日志中可还原玩家、墙、操作、结果。
- 窄窗口布局不重叠；主题切换、shimmer 与其他页面一致。
- 不新增任何自动媒体传输，不影响普通玩家页面与播放行为。
