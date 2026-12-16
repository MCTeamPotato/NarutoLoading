# P2.1 服务端治理：所有权、权限、配额、限流与同步分页

> 目标：让公开服可以放心开启视频墙，同时不破坏已有存档和现有玩家习惯。
>
> 管理员专用交互屏幕（Naruto UI）的完整设计见 [01a-admin-screen.md](01a-admin-screen.md)。

## 1. 现状审阅

### 1.1 建墙与编辑

- `wall/server/WallInteractions.java`：潜行 + 空手右键任意墙，直接把 `wall.toTag()` 发给该玩家并打开配置界面；手持 builder item 右键进入选角。
- `wall/server/WallBuilder.java`：选角状态在静态 `CORNERS`/`LAST_CLICK` 中，点击冷却硬编码 10 tick；`build/find` 校验边框方块、最大边长、最大面积，但没有检查是谁在操作。
- `wall/server/ServerPacketHandler.java`：`update/remove/clean` 只检查墙是否存在、玩家距离、媒体名长度；没有 owner 或权限检查。`clean` 会对墙内方块执行 `level.destroyBlock(..., true, player)`，是真正的破坏行为。
- `wall/server/WallCommands.java`：命令需要权限等级 2，但玩家通过右键 UI 不需要。

### 1.2 配置与存储

- `wall/server/ServerConfig.java` 当前只有 `wallBlocks`、`builderItem`、`wallMaxSide`、`wallMaxArea`、`editDistance`，在类加载时读取一次。
- `wall/Wall.java` 只有角落、维度、媒体、音量、发光；没有 owner、创建时间、版本号。
- `wall/data/WallStorage.java` 每维度一个 `SavedData`，`LinkedHashMap<Wall, Wall>` + 位置索引；没有按玩家计数。
- `network/message/WallSyncMessage.java` 一次发送该维度全部墙的 `ListTag`，没有分页和包大小预算；`WallPutMessage` 每次发送完整墙 tag。

### 1.3 生命周期

- `bootstrap/NarutoLoadingServer.java` 已有登录/换维度/重生同步，以及登出时 `WallBuilder.forget` 清理选角状态；P2 的每玩家状态应沿用这个入口。
- `wall/server/WallValidation.java` 每 40 tick 重建边框检查队列，每 tick 最多 256 次检查；这是“方块被破坏后自动删墙”的兜底，不是权限系统。

## 2. 问题清单

1. **任意玩家可改任意墙**：包括改媒体、音量、发光、删除定义、清空墙内方块。
2. **没有所有权**：无法回答“这面墙是谁建的”，也无法做配额、申诉、审计。
3. **没有配额/限流**：一个玩家可以在一个区域刷大量墙，或高频发送 `WallUpdateMessage`。
4. **同步不可扩展**：墙多时 `WallSyncMessage` 超过网络包上限，或被拆成不可控的大包。
5. **配置改一次要重启**：`ServerConfig` 是静态终值，管理员调整上限需要重启服务器。
6. **拒绝没有反馈**：`ServerPacketHandler.reject` 只写 debug 日志，玩家不知道操作为什么失败。

## 3. 数据模型

### 3.1 Wall 扩展字段

在 `Wall` 上新增三个可选字段，保持旧构造器兼容：

```java
public @Nullable UUID owner;
public long createdAt;
public int version;
```

- `owner == null` 表示旧存档或系统/命令创建的墙；这类墙沿用“任何人可编辑”的旧行为，由配置 `legacyWallsOpen` 控制。
- `createdAt` 是 epoch 秒，用于审计和 UI 排序；旧墙加载时为 `0`。
- `version` 是乐观并发版本号，每次 update 加 1；不同客户端同时改同一面墙时，服务端拒绝旧版本。

NBT 写入 `wall/Wall.toTag()`：

```text
Owner     string  (UUID.toString，可缺省)
CreatedAt long
Version   int
```

`Wall.fromTag` 读取缺省值：`owner = null`、`createdAt = 0`、`version = 0`。现有存档无需迁移即可加载。

构造器建议增加一个带完整参数的重载，旧构造器委托到它：

```java
public Wall(..., @Nullable UUID owner, long createdAt, int version)
```

### 3.2 WallStorage 索引

`WallStorage` 增加：

```java
private final Map<UUID, Integer> ownerCounts = new HashMap<>();
private int total;
```

`add/remove/update` 同步维护计数，提供：

```java
public int count()
public int countOwnedBy(UUID owner)
```

计数只用于配额和 UI，不进入 NBT；加载时重建。墙的 `owner` 变化（管理员转移）时先减旧 owner 再加新 owner。

## 4. 权限模型

新增 `wall/server/WallPolicy.java`，把判断集中在一处：

```java
public enum WallAction { BUILD, EDIT, REMOVE, CLEAN, OPEN_CONFIG }

public static boolean allowed(ServerPlayer player, @Nullable Wall wall, WallAction action)
```

规则顺序：

1. `player.hasPermissions(ServerConfig.opBypassLevel())` → 除显式禁止外全部允许。
2. `OPEN_CONFIG`：默认允许所有玩家查看；编辑功能由 `EDIT` 单独判断。
3. `BUILD`：`allowPlayerBuild` 为 true，维度在允许列表内，且玩家配额/全服配额未满。
4. `EDIT` / `REMOVE` / `CLEAN`：
   - 墙有 owner：只有 owner 或 OP。
   - 墙没有 owner：`legacyWallsOpen` 为 true 时允许，否则只有 OP。
   - `allowAnyoneEdit` 为 true 时放宽为所有人（兼容旧服务器，默认 false）。
5. `CLEAN` 额外要求墙面积不超过 `wallMaxArea`，并要求客户端确认（现有 UI 已有确认对话框）。

`WallInteractions.interact` 改为：

- 空手右键：先判断 `OPEN_CONFIG`；如果只读，仍可打开界面，但客户端根据 `owner`/权限禁用编辑控件。
- builder item：先判断 `BUILD`，失败时发一条本地化提示，而不是静默取消。

`ServerPacketHandler.update/remove/clean` 在现有距离检查之后统一调用 `WallPolicy.allowed`，拒绝时返回可读原因。

## 5. 配置项

在 `ServerConfig` 增加（前缀 `narutoloading.server.`）：

| 键 | 默认 | 说明 |
| --- | --- | --- |
| `allowPlayerBuild` | `true` | 是否允许非 OP 建墙 |
| `playerBuildPermissionLevel` | `0` | 建墙所需权限等级 |
| `opBypassLevel` | `2` | 视为管理员的权限等级 |
| `allowAnyoneEdit` | `false` | 是否允许任何人编辑任意墙 |
| `legacyWallsOpen` | `true` | 无 owner 的旧墙是否允许任何人编辑 |
| `maxWallsPerPlayer` | `32` | 每玩家墙数上限；0 表示不限制 |
| `maxWallsPerDimension` | `512` | 每维度墙数上限；0 表示不限制 |
| `buildCooldownTicks` | `20` | 两次选角之间的冷却 |
| `maxUpdatesPerMinute` | `30` | 每玩家写操作令牌桶速率 |
| `allowedDimensions` | 空 | 空表示全部；逗号分隔维度 id |
| `blockedDimensions` | 空 | 优先于 allowed |
| `syncWallsPerPage` | `64` | 同步分页大小 |
| `auditLog` | `true` | 是否记录墙操作审计 |

`ServerConfig` 目前是静态终值；P2 建议保留启动时读取，但增加 `/narutoloading config reload`（权限 2）重新构建配置。若不想做热重载，至少在文档里写清楚“改配置需重启”。

## 6. 限流与状态清理

新增 `wall/server/WallRateLimiter.java`：

- 每玩家一个令牌桶：`maxUpdatesPerMinute`，`update/remove/clean` 共用。
- 选角冷却从 `WallBuilder` 的硬编码 10 tick 改为 `buildCooldownTicks`。
- 状态在 `PlayerLoggedOutEvent` 清理（沿用 `NarutoLoadingServer.logout`）；服务器停止时清空。
- 拒绝时记录 `player name/uuid + action + wall id + dimension + reason`，并给玩家一条本地化提示（避免刷屏可加 1 秒节流）。

## 7. 同步分页

> 已落地：`WallSyncMessage` 现在携带 `syncId/page/pages`，服务端 `WallSync` 按 `syncWallsPerPage` 切页发送，客户端 `ClientPacketHandler` 累积后一次性应用；协议版本 `4`。

原实现是单包全量；分页协议按下面的语义设计并已落地：

```text
WallSyncStartMessage  (syncId, totalPages, totalWalls)
WallSyncChunkMessage  (syncId, pageIndex, ListTag walls)
WallSyncEndMessage    (syncId)
```

- 客户端按 `syncId` 累积，收到 `End` 后一次性 `WallManager.applyRemote`；中途超时/换维度则丢弃旧 `syncId`。
- 每页按 `syncWallsPerPage` 或字节预算（建议 256 KB 上限）切分；`WallPutMessage` 保持单墙增量。
- 协议版本 `NarutoNetwork.PROTOCOL_VERSION` 提升；旧客户端连新服务器时在握手/登录阶段给出“需要更新”的提示。
- 1.21 分支的网络 API 不同，分页逻辑放在 `network` 兼容层，服务端逻辑共用。

## 8. 审计

新增 `wall/server/WallAudit.java`，统一输出结构化日志：

```text
action=BUILD result=OK player=<uuid> name=<name> wall=<id> dim=<dimension> pos=<x,y,z> media=<name> size=<w x h>
action=CLEAN result=DENY reason=NOT_OWNER ...
```

- 默认 `INFO`，走 `NarutoLog`；`auditLog=false` 时关闭。
- 不记录完整媒体路径（避免泄露本机目录），只记录媒体名/hash 前缀。
- 命令 `/narutoloading wall info` 增加 owner、创建时间、版本。

## 9. 落地步骤

1. **数据层**：Wall 三字段 + NBT 读写 + WallStorage 计数；旧存档回归（加载、编辑、删除）。
2. **策略层**：WallPolicy + ServerConfig 新键；先在 `ServerPacketHandler` 接入，行为保持旧默认。
3. **交互层**：`WallInteractions` 的 BUILD/OPEN_CONFIG 检查；UI 根据 owner/权限禁用控件并显示原因。
4. **配额/限流**：令牌桶、冷却、登出清理；补服务端提示。
5. **同步分页**：新协议 + 客户端累积器 + 版本提升；用 1k/10k 墙做包大小验证。
6. **审计与文档**：审计日志、管理员文档、迁移说明。

## 10. 验收

- 非 owner 的普通玩家无法 update/remove/clean；owner 和 OP 可以。
- 旧存档中的无 owner 墙仍可按 `legacyWallsOpen` 编辑；新建墙自动带 owner。
- 超过 `maxWallsPerPlayer` / `maxWallsPerDimension` 时建墙失败并有提示。
- 高频 update 被限流，不导致服务端卡顿。
- 1 万面墙的同步不会超过单包上限，客户端最终状态完整。
- 审计日志能回答“谁在什么时候改了什么”。

## 11. 风险与回滚

- **默认行为变化**：`allowAnyoneEdit=false` 会让新墙只有 owner 能改；上线前在 changelog/服务器文档中明确。旧墙用 `legacyWallsOpen=true` 保持兼容。
- **误判 owner**：旧墙 `owner=null` 时无法追溯；提供 `/narutoloading wall chown <pos> <player>` 给管理员补登记。
- **协议分页**：旧客户端不兼容；通过协议版本与登录提示处理，服务器可临时关闭分页（退回旧全量包）作为回滚开关。
- **审计刷屏**：拒绝日志按玩家节流，避免恶意刷屏拖慢主线程。

## 12. 管理员交互屏幕（Naruto UI）

P2.1 的权限、配额、审计如果只能靠命令，管理员体验会很差。建议同时做一个纯客户端的管理屏幕：

- 入口：`/narutoloading admin`（服务端校验 `adminReadPermissionLevel` 后发送 `AdminOpenMessage`）。
- 页面：Overview、Walls、Policy、Audit、About。
- 组件：`MuiSettingsScreen` 多页导航，`MuiMasterDetail` + `MuiLazyList` + `MuiSearchField` 做墙列表，`MuiSettingsSection` 做配置表单，`MuiBadge`/`MuiChip` 做状态与筛选，`MuiDialog` 做删除/清空确认。
- 数据：服务端分页/过滤，不一次性下发全部墙；所有写操作仍由服务端按 P2.1 的策略二次校验。
- 无 Naruto UI/原版客户端：继续使用现有命令，管理屏幕不是唯一入口。

详细页面、消息草案、配置热重载和落地阶段见 [01a-admin-screen.md](01a-admin-screen.md)。
