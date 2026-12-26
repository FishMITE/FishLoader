# 数据附件（32A–L）

附件按持有者实例保存数据。当前可在 Java 对象上继承 `AttachmentHolder`，已有父类的对象可实现 `IAttachmentHolder` 并委托给 `AttachmentHolder.AsField(this)`。Entity（含玩家）、TileEntity、Chunk 和 World 都能直接调用附件方法。外部模组需要同时更新 FishLoader 和 fish-loom，并保持 Loom 接口注入开启。

在模组初始化阶段将以下注册器通过 `TYPES.register(modBus)` 绑定到模组事件总线。

```java
static final DeferredRegister<AttachmentType<?>> TYPES =
    DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "example");
static final Supplier<AttachmentType<Integer>> ENERGY =
    TYPES.register("energy", () -> AttachmentType.builder(() -> 100).build());
```

注册完成后才能使用附件。不同模组可在各自命名空间使用相同路径。

```java
var holder = new AttachmentHolder() {};
holder.getExistingData(ENERGY); // Optional.empty()
holder.getData(ENERGY);         // 创建并保存 100
holder.setData(ENERGY, 80);     // 返回 100
holder.removeData(ENERGY);      // 返回 80
```

默认值工厂应为每个持有者创建独立的可变对象。访问应在持有者所属线程进行。仅查询时使用 `hasData`、`getExistingData` 或 `getExistingDataOrNull`，这些方法不会触发默认值工厂。

## 持久化与重建

需要持久化的类型可以在注册时声明 MapCodec。下面的附件在玩家死亡重建时保留。

```java
static final Supplier<AttachmentType<Integer>> MANA =
    TYPES.register("mana", () -> AttachmentType.builder(() -> 100)
        .serialize(Codec.INT.fieldOf("value"))
        .copyOnDeath()
        .build());
```

在服务端调用 `player.setData(MANA, 80)`。实体、方块实体与区块数据写入各自 NBT 的 `neoforge:attachments`。维度数据在首次访问时加载，使用存档内的维度编号区分 `fish_attachments_<id>`。迁移存档时保留维度映射文件。

- 未配置序列化的附件只保存在当前对象上。非死亡重建复制可序列化附件，死亡重建只复制启用 `copyOnDeath()` 的类型。默认通过序列化往返复制，也可以声明 `copyHandler`。
- 对区块和方块实体调用 `setData` 或 `removeData` 会标记持久化修改。原地修改可变对象后应显式调用 `setData`。
- 自定义序列化器目前可使用 `ValueInput.read(MapCodec)` 和 `ValueOutput.store(MapCodec, value)`。原版方块实体更新包会过滤附件。

## 跨维度会话

同一存档内的各个服务端世界共享 `world.getSessionData()`。可序列化的会话附件在首次访问时从主世界的 `data/fish_session_attachments.dat` 加载，随世界保存。客户端按连接持有独立会话，切换维度时继续使用。客户端仅在连接结束时保存可序列化且未启用同步的附件，位于游戏目录的 `fish/client_session_attachments/`，按服务器地址和端口或单人存档名隔离。

## 服务端同步

```java
static final Supplier<AttachmentType<Integer>> PERSONAL =
    TYPES.register("personal", () -> AttachmentType.builder(() -> 0)
        .serialize(Codec.INT.fieldOf("value"))
        .sync((holder, recipient) -> holder == recipient, ByteBufCodecs.VAR_INT)
        .build());
```

示例仅将玩家自己的值发给本人。过滤器两个参数的静态类型均为 `IAttachmentHolder`，第二个参数实际为服务端玩家。过滤条件应保持稳定，改变过滤条件不会撤回已发出的数据。

- 使用 `sync(ByteBufCodecs.VAR_INT)` 向所有相关客户端发送。会话面向全服，世界面向本维度，实体面向追踪者和玩家本人，区块与方块实体面向已订阅该区块的玩家。
- 同步附件 ID 在登录时校验。两端必须约定相同的编码格式。未配置同步的类型不参加校验。
- 默认值首次创建、设置和移除都会触发更新。可变对象原地修改后可调用 `syncData` 通知客户端。仅调用同步不会标记存档修改。
- 自定义 `AttachmentSyncHandler` 使用 Fish 的 `StreamCodec.IO`。首次发送须写入完整值，更新时可写增量，每次更新在接收者之间共享同一份编码结果。写入零字节跳过发送。读取时可访问旧值，返回 null 表示删除。
- 每个附件单独发包，含目标信息及类型名最多 30,000 字节，超出会报错。客户端忽略目标未加载或维度不匹配的更新。客户端修改不会回传服务端。

## 异常恢复

- 无法识别或解码的附件字段按原始 NBT 保留。调用 `getData` 得到的默认值不会覆盖损坏字段。确认迁移策略后，使用 `setData` 明确替换，或用 `removeData` 清除。未知类型无法推断死亡复制策略，死亡重建时不继承。
- 单个序列化器抛出运行时异常时，其余字段继续保存。持有者在内存中保留各持久化字段上一次成功读取或编码的 NBT 供回退。首次写入就失败的字段没有旧值可用，本次跳过。序列化器主动返回 false 会清除旧值。
- 自定义复制器抛出运行时异常时，会尽可能保留旧 NBT，供后续重新加载。日志标明操作、附件 ID 和异常类型。

## 管理员排查

```text
/fish attachments list
/fish attachments inspect player LampProbe
/fish attachments inspect entity 42
/fish attachments inspect block 8 64 8
/fish attachments inspect chunk 0 0
/fish attachments inspect level
/fish attachments inspect session
/fish attachments dump
```

`list` 列出类型 ID、注册模组、持久化、同步与死亡复制设置。直接注册且无法确认来源时，模组显示为 unknown。`dump` 将同一份类型信息写入 `debug/attachments/index.json`，可用 `-Dfish.attachments.reportDir=路径` 调整目录。

`inspect` 在命令来源的维度查询已加载对象。玩家按在线名称查找，区块参数使用区块坐标。active 表示内存中存在附件，preserved 表示保留了无法解码的字段。nbtBytes 是最近一次成功编码、载入或保留的单个命名 NBT 字段的未压缩字节数，尚未编码时省略。检查不会调用默认值工厂或重新序列化附件。命令和报告都不输出附件值。

## 发布验收

运行 `sh gradlew checkAttachmentsRelease` 验证注册、异常恢复、命令、真实存档与双客户端同步。运行 `sh tests/worldgen-loom/release.sh` 还会验证外部模组的两套映射、数据生成与启动。测试使用临时存档。
