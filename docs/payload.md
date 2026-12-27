# FishLoader Payload 接入指南

适用于 R196 的 FishLoader。两端通过 Fish 的登录扩展协商消息。API 沿用 NeoForge 26.4.x 的包名，网络传输使用 R196 的 Packet250。联机双方仍要符合 Fish 的模组和注册表检查。

## 跑通一条请求

[可编译的示例](../tests/mods/worldgen/PayloadExample.java) 在 [WorldgenMod](../tests/mods/worldgen/WorldgenMod.java) 初始化时注册。把示例复制到自己的模组后，将 `worldgen_example` 改为自己的模组 ID。客户端按键回调里调用 `PayloadExample.ping(42)`，服务端回复后，客户端日志会显示 `Pong 42`。

1. 用 `CustomPacketPayload.Type<T>` 和 `Identifier` 定义消息。不同模组可以使用相同路径，例如 `dimension_live:notice` 与 `payload_peer:notice`。
2. 用 `StreamCodec.composite` 描述字段，框架写入消息 ID。字符串和集合应指定上限。双方改变字段顺序或含义时同步更新消息版本。
3. 在模组总线上监听 `RegisterPayloadHandlersEvent`，创建 `event.registrar("1")`。选择 `playToServer`、`playToClient` 或 `playBidirectional`。双向注册的处理器顺序为服务端、客户端。
4. 处理器需要访问 HUD 等客户端类时，公共入口只声明客户端消息的类型和编解码器，在客户端入口监听 `RegisterClientPayloadHandlersEvent` 并调用 `event.register(TYPE, handler)`。专服不会触发客户端注册事件。
5. 服务端从 `ctx.player()` 获取发起人。涉及物品、菜单和方块的操作还应检查权限、距离、目标是否已加载及当前菜单。用 `ctx.reply(payload)` 回给同一连接。

### 兼容与广播

`optional()`、`versioned(...)`、`executesOn(...)` 和 Fish 扩展 `largeClientbound()` 返回独立的注册器副本。双方都有同一个通道时，阶段、方向、版本与大包设置需要一致。可选通道允许单边缺失，原有模组安装检查仍生效。注册冻结后无法再添加消息。

```java
var network = player.playerNetServerHandler.getNetManager();
if (NetworkRegistry.hasChannel(network, Notice.TYPE.id())) {
    PacketDistributor.sendToPlayer(player, new Notice(721));
}
```

客户端调用 `ClientPacketDistributor.sendToServer`。服务端可用 `PacketDistributor` 的全服、维度、附近玩家、实体追踪或区块追踪方法。广播逐连接跳过未协商消息。单发时先检查可选通道。R196 侧分别使用 `ServerPlayer`、`WorldServer` 和 `ChunkCoordIntPair`，Yarn 环境使用对应映射名。

### 线程和大小

默认在接收方游戏主线程处理。使用 `HandlerThread.NETWORK` 时，处理器在每连接独立的串行工作线程执行，解码仍由游戏线程完成。修改世界或玩家前调用 `ctx.enqueueWork(...)`。断线会取消尚未执行的排队任务。不同线程策略之间没有完成顺序保证。

单帧上限 30000 字节，包含内部头和消息 ID。客户端上行和配置期只支持单帧。需要大型下行时，双方使用 `registrar.largeClientbound().playToClient(...)` 注册，单条最多 1 MiB。框架处理分片与重组。字段自己的编码上限仍然生效。详细限额见[阶段设计](payload-plan.md)。

## 配置期

`configurationToClient`、`configurationToServer` 和 `configurationBidirectional` 使用 `FriendlyByteBuf`。需要两个阶段共用时使用 `common*` 方法。配置阶段通过 `ctx.protocol()` 判断，调用 `ctx.player()` 会抛出异常。

在 `RegisterConfigurationTasksEvent` 注册每连接独立的 `ICustomConfigurationTask`。每项提供唯一的 `ConfigurationTask.Type`。在 `run(sender)` 发送配置消息，收到并验证回复后，在服务端主线程调用 `ctx.finishCurrentTask(TYPE)`。单项 15 秒超时，登录总时限仍然生效。可选任务可通过 `NetworkRegistry.hasChannel(event.getListener(), TYPE.id())` 判断配置通道是否可用，这里的 TYPE 指消息类型。

[联机测试模组](../tests/probes/java/smoke/DimensionLive.java) 展示两个顺序配置任务、游戏期复用 ID 和多种广播方式。[客户端示例](../tests/probes/java/smoke/HudLive.java) 展示单独绑定和线程切换。

## 管理员排查

| 命令 | 用途 |
| --- | --- |
| `/fish payload list` | 查看本地消息、所属模组、协议阶段、方向与版本 |
| `/fish payload inspect example:ping` | 查看这个 ID 在各阶段的声明及本地处理线程 |
| `/fish payload connection Steve` | 查看在线玩家的协商结果、排队字节和各消息收发次数 |
| `/fish payload dump` | 导出通道、在线连接及失败统计 |

默认目录为 `debug/payload/`，通过 `-Dfish.payload.reportDir=路径` 调整。报告不保存消息正文。分享前注意 `connections.json` 含在线玩家名。

- `channels.json` 记录本地注册表，线程值 `-` 表示本端没有绑定该处理器。
- `connections.json` 按玩家列出当前连接。连接重建后计数重新开始。消息发送按成功提交计数，接收按完整解码计数。帧字节包含清单和分片头，排队字节只统计 Payload 队列。
- `failures.json` 按类别累计当前游戏实例观察到的错误，包含协商、配置任务、收发与处理器异常。没有错误时是空对象。

## 验证

在 FishLoader 仓库运行 `sh gradlew checkPayloadRelease` 检查发布物、注册、编解码和本机双客户端。运行 `sh tests/worldgen-loom/release.sh` 还会在临时工程中使用 intermediary 和 Yarn 执行数据生成、编译、remap 和双端启动。默认从相邻的 `../fish-loom` 加载插件，也可以设置 `LOOM_DIR`。测试需要可用的图形环境，使用临时存档和本机回环连接。
