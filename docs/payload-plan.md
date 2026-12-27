# 阶段 35 · 现代网络通信 Payload

35A–P 已实现。模组开发请先读 [Payload 接入指南](payload.md)。目标是让 Fish 模组按 NeoForge 26.4.x 的写法定义、注册和收发消息。底层继续使用 MITE R196 的连接和封包，联机双方仍需兼容的 FishLoader。兼容范围以源码示例和双端测试为准，不承诺直接加载高版本模组二进制或连接 26.4 服务端。

## 模组侧用法

第一条验收链路用一个按键查询玩家自己的能量。客户端只发送请求序号，服务端从当前连接取得玩家，读取服务端数据并回复。两个玩家同时查询时，各自只收到自己的数值。

```java
public record QueryEnergy(int requestId) implements CustomPacketPayload {
    public static final Type<QueryEnergy> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("example", "query_energy"));
    public static final StreamCodec<RegistryFriendlyByteBuf, QueryEnergy> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, QueryEnergy::requestId, QueryEnergy::new);

    @Override
    public Type<QueryEnergy> type() { return TYPE; }
}
```

下面展示三个独立位置的调用。回复类型 `EnergyInfo` 含请求序号和能量值。示例中的 `Energy` 和 `EnergyHud` 由模组提供。

```java
// 公共入口订阅 RegisterPayloadHandlersEvent
var registrar = event.registrar("1");
registrar.playToServer(QueryEnergy.TYPE, QueryEnergy.STREAM_CODEC, (query, ctx) -> {
    ctx.reply(new EnergyInfo(query.requestId(), Energy.read(ctx.player())));
});
registrar.playToClient(EnergyInfo.TYPE, EnergyInfo.STREAM_CODEC);

// 客户端入口订阅 RegisterClientPayloadHandlersEvent
clientEvent.register(EnergyInfo.TYPE, EnergyHud::receive);

// 客户端按键回调
ClientPacketDistributor.sendToServer(new QueryEnergy(requestId));
```

消息 ID 由框架写一次。模组只编码消息字段。服务端处理涉及方块或菜单的请求时，仍需检查权限、距离、已加载区块和当前菜单，不能把网络输入视为已授权操作。

## 包和模块分工

| 包 | 主要类型 |
| --- | --- |
| `net.minecraft.network.protocol.common.custom` | `CustomPacketPayload`、`Type<T>`、`TypeAndCodec` |
| `net.minecraft.network`、`.protocol`、`.codec` | `FriendlyByteBuf`、`RegistryFriendlyByteBuf`、`ConnectionProtocol`、`PacketFlow`、`StreamCodec`、`ByteBufCodecs` |
| `net.neoforged.neoforge.network.event` | `RegisterPayloadHandlersEvent`、`RegisterConfigurationTasksEvent` |
| `net.neoforged.neoforge.network.registration`、`.handling` | `PayloadRegistrar`、`NetworkRegistry`、`HandlerThread`、`IPayloadHandler`、`IPayloadContext` |
| `net.neoforged.neoforge.network`、`.configuration` | `PacketDistributor`、`ICustomConfigurationTask` |
| `net.neoforged.neoforge.client.network`、`.event` | `ClientPacketDistributor`、`RegisterClientPayloadHandlersEvent` |

- **fish-highway** 持有公共 API、注册表、会话与 R196 适配。在现有 `org.moddedmite.fishloader.builtin.highway.game.network` 下实现传输细节。沿用 `HighwayExports` 的精确类导出，纯编解码类型放 PARENT，引用游戏类型的类放 KNOT，客户端初始化仅在客户端加载。
- **fish-handshake** 通过已有登录扩展声明 Payload 协议支持，协调认证完成到创建玩家之间的协商。沿用原有模组、注册表、Data Map 和 Attachment 校验。
- **fish-commands** 提供管理员诊断并逐步迁移命令消息。**fish-legacy** 保留 `PacketRegisterEvent`、数字包号和第三方原始通道。

## 阶段群 1 · 35A–C 定义和注册

| 阶段 | 实现 | 验收 |
| --- | --- | --- |
| 35A | 补齐类型、方向、阶段和缓冲区。扩展 `StreamCodec.ofMember/composite` 与有界字符串、集合、可选值、Identifier 编解码。 | 示例直接编译。原有 `StreamCodec.IO`、组件、附件、命令编解码调用和字节格式保持兼容。 |
| 35B | 注册表冻结后、公共初始化前按模组派发注册事件。支持 `playToServer`、`playToClient`、`playBidirectional`，以及返回独立副本的 `optional()` 和 `versioned()`。 | 同一阶段同一 ID 只能注册一次。重复时同时给出双方模组名。拒绝空版本、保留命名空间、缺失服务端处理器和迟注册。 |
| 35C | 客户端单独绑定处理器，校验方向和缺失项后冻结。记录注册来源、版本和线程策略。 | 两个模组可使用不同命名空间下的同名路径。专服启动无客户端链接。注册顺序变化不影响清单。 |

`StreamCodec.IO` 已由 record 改为可继承类，保留构造器和输入输出访问器。新缓冲区与旧组件、附件共用 `ByteBufCodecs`。配置期只用 `FriendlyByteBuf`，游戏期才允许依赖连接注册表映射。

## 阶段群 2 · 35D–F 跑通双向通信

| 阶段 | 实现 | 验收 |
| --- | --- | --- |
| 35D | `Packet250CustomPayload` 只占用短通道 `fish:payload`，帧内携带版本、帧类型、完整 Identifier 和消息体。先支持单帧。 | 可收发超过 20 字符的 ID。拒绝越界、截断、未知类型、错误方向和剩余字节。其他通道照常派发。 |
| 35E | 按连接交换有界清单，双方确认后才能进入游戏期。先实现内部协商，给 35J 留出配置任务位置。 | 缺少必需消息、同名版本或方向不符时显示具体差异。可选消息单边缺失时禁用，两个连接的可用集合互相独立。 |
| 35F | 实现 `ctx.player/flow/protocol/reply/disconnect/enqueueWork`、`ClientPacketDistributor.sendToServer` 和 `PacketDistributor.sendToPlayer`。默认在接收端逻辑主线程执行。 | 能量查询在内存连接和专服 TCP 上都走编解码。双客户端并发、断线重连、玩家重生后都能正确回复。 |

R196 的 Packet250 读端限制通道名 20 字符，且只读取长度大于 0、小于 32767 的正文。每帧连同内部头最多 30000 字节。注册顺序和本地数字 ID 不参与协议匹配。单机也编码成独立字节，防止共享可变对象。

## 阶段群 3 · 35G–I 多模组分发和资源限制

| 阶段 | 实现 | 验收 |
| --- | --- | --- |
| 35G | 补齐全服、维度、附近玩家、追踪实体、追踪实体含自身、追踪区块分发。复用现有实体追踪和区块观察逻辑，提供 `hasChannel` 查询。 | 跨维度、取消追踪、可选通道缺失和自身去重均正确，不为广播加载区块。 |
| 35H | 分片按连接、方向与消息序号重组。限制单条大小、并发数、总缓存、速率和超时。默认客户端上行限制为单帧，大型下行按类型放行。 | 测试交错、重复、乱序、超限、超时和断线。未完成或非法消息不进入模组处理器，释放全部缓存。 |
| 35I | 为显式 `executesOn(HandlerThread.NETWORK)` 建立有序调度，明确 TCP 和内存连接执行线程。主线程任务绑定连接生命周期，捕获编解码与处理器异常。 | 默认线程、显式网络线程和 `enqueueWork` 可实测。旧连接排队任务无法操作新会话。故障定位到模组和消息，其他连接持续可用。 |

### 35G–I 接入说明

- `PacketDistributor` 使用 R196 的 `ServerPlayer`、`WorldServer`、`Entity` 和 `ChunkCoordIntPair`。可调用 `sendToAllPlayers`、`sendToPlayersInDimension`、`sendToPlayersNear`、`sendToPlayersTrackingEntity`、`sendToPlayersTrackingEntityAndSelf` 和 `sendToPlayersTrackingChunk`。广播跳过未协商的消息。单发前可用 `NetworkRegistry.hasChannel(player.playerNetServerHandler.netManager, TYPE.id())` 检查。
- 双端用 `event.registrar("1").largeClientbound().playToClient(TYPE, STREAM_CODEC)` 显式允许大型下行。这个 Fish 扩展按注册器副本生效，双方设置须一致。单帧 30000 字节，大型下行每条最多 1 MiB，含消息头和 ID。上行和协商清单仍限单帧。字段编解码器自己的长度限制仍有效。
- 每次处理收包队列时最多发出 4 个排队帧。每条连接的排队数据上限 2 MiB 或 256 条，接收端同时最多重组 4 条、共 2 MiB，15 秒过期。每秒接收最多 512 帧，上行 1 MiB、下行 8 MiB。超限或非法帧会断开当前连接。
- 默认处理器在接收方游戏主线程执行。`registrar.executesOn(HandlerThread.NETWORK)` 给该注册器副本指定每连接串行的后台工作线程。客户端独立绑定可调用 `event.register(TYPE, HandlerThread.NETWORK, handler)`。R196 仍在游戏线程解码，后台处理器用 `ctx.enqueueWork(...)` 回到游戏线程再访问世界和玩家。不同线程策略之间没有完成顺序保证。断开连接会取消尚未执行的排队任务，运行中的后台任务需响应中断。

## 阶段群 4 · 35J–M 配置期和内置迁移

| 阶段 | 实现 | 验收 |
| --- | --- | --- |
| 35J | 支持 `configurationTo*`、`configurationBidirectional`、`commonTo*`、`commonBidirectional`。Common 将同一类型原子注册到配置期与游戏期。 | 配置期访问 `player()` 明确报错。错阶段拒收，任一阶段冲突均不留下半条注册。 |
| 35K | 接入 `RegisterConfigurationTasksEvent`、`ICustomConfigurationTask`、`finishCurrentTask`，逐项执行、校验回执和超时。 | 创建玩家前完成配置。错误回执、重复完成、断线、超时均不入服，不重复创建玩家。 |
| 35L | 从成就进度试迁移，再接附件与 Data Maps。保留重载还原、维度过滤、追踪范围、附件差量只编码一次和 Data Maps 的 8 MiB 快照上限。 | 逐项验证新旧结果一致。首次同步、重生、换维度和重连均无漏发与双发。 |
| 35M | 迁移命令树、补全请求和响应。复用统一分片，保留请求序号、权限过滤和压缩，限制解压后大小。 | 大命令树可用，过期补全不覆盖新结果。新旧通道按协商结果择一发送。 |

专服和集成服使用的登录顺序为 `原有登录检查 → 清单协商 → 配置任务 → Packet1Login 与注册表映射 → PLAY`。R196 的 `NetLoginHandler` 继承了空的 `handleCustomPayload`，需要专门接收协商与配置帧，并让登录循环继续处理网络。内存连接单独覆盖相同状态转换。依赖 Packet1 映射的首次同步留在 PLAY。

### 配置任务与旧通道

注册配置期消息使用 `configurationToClient`、`configurationToServer` 或 `configurationBidirectional`。需要两个阶段都能收发时使用对应的 `common*` 方法。配置期使用 `FriendlyByteBuf`，每条消息限制在单帧内。协商清单内部用 `fish_config` 命名空间区分配置期，同一个模组可在不同阶段复用同一消息 ID。

服务端监听 `RegisterConfigurationTasksEvent`，为每条连接注册独立的 `ICustomConfigurationTask`。每项任务通过 `type()` 提供唯一 ID，框架按注册顺序调用 `run(sender)`。客户端用 `ctx.reply(...)` 回复。服务端验证内容后在主线程调用 `ctx.finishCurrentTask(TYPE)`。每项限时 15 秒，同时受原登录总时限约束。错误、重复的回执会中止登录。配置期不能调用 `ctx.player()`。R196 的事件 `getListener()` 返回 `INetworkManager`，处理器的 `ctx.listener()` 返回 `NetHandler`。

内置成就、附件、Data Maps、命令树和命令补全均按可选通道协商。优先通过 Payload 传输，接收端把已校验的消息交给现有处理器。缺少对应通道时沿用旧格式。Data Maps 保留原始快照分段和 8 MiB 上限，发送快照期间队列允许扩至 10 MiB。命令树压缩后超过 1048400 字节时回退到旧分块传输。命令树和补全响应的解压上限为 16 MiB。

## 阶段群 5 · 35N–P 诊断和发布验收

| 阶段 | 实现 | 验收 |
| --- | --- | --- |
| 35N | 管理员命令 `/fish payload list`、`inspect <id>`、`connection <player>`、`dump`。 | 输出归属、版本、方向、阶段、协商结果、收发计数和失败类别。默认不记录正文。 |
| 35O | 增加示例模组、两个独立模组的联机测试、缺失可选通道的客户端和旧通道回归。 | 覆盖专服、内存连接、重连、配置超时、冲突和不合法数据。验证专服不加载 HUD 类。 |
| 35P | 新增 `checkPayloadRelease`，继承 `checkTransferRelease`。将完整示例加入 Loom 的 intermediary、Yarn 编译与 remap 测试，补模组接入文档。 | 发布脚本覆盖现有回归与 Payload，示例从公开依赖编译并启动，不引用 Fish 内部实现。 |

## 兼容决策

- 登录签名只声明框架版本，完整清单单独交换。Payload 清单不并入强制一致的注册表摘要，以便可选通道按连接协商。双方都有同名可选消息但版本或方向不兼容时，按 26.4 规则拒绝连接。
- `optional()` 只影响消息协商。原有 `LoginModCheck` 对双端模组的安装和版本检查仍生效。
- 已通过原有登录检查但缺少 Payload 支持的对端，仅在本端没有必需的新消息时走旧通道。服务端在创建玩家前检查，客户端收到未完成协商的登录包时先检查再进入世界。旧协议回退只覆盖保留了旧实现的功能。
- 成就、附件、Data Maps 和命令优先使用已协商的 Payload。涉及旧通道移除或 Highway 协议版本变化时单独评估升级范围。
