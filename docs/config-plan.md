# 阶段 40 · ModConfigSpec、配置事件与服务端配置同步

**40A–O 已接入。** 对照本地 NeoForge 26.4.x 的 `ModConfigSpec`、`CommonModLoader`、`ServerLifecycleHooks` 和 `ConfigSync`。对齐常用声明方式、事件与作用域。FishLoader 保留 JSON 和 R196 Payload 协议，首版不承诺 NightConfig、TOML 或 NeoForge 二进制兼容。

## 第一条可用链路

延续阶段 39 的切割机示例。模组用 `SYNCED` 定义每批消耗和加工时长，用 `CLIENT` 定义是否显示预览。服务器执行加工时读取本服生效值，客户端只用同步值做预览。配置不参与静态注册表布局，也不要求配方重新解码。

以下为 API 用法示意，预览方法由模组提供。新 `ModConfig` 指 `net.neoforged.fml.config.ModConfig`，描述一份已注册配置。旧 `net.xiaoyu233.fml.config.ModConfig` 仍负责旧式声明和读写。

```java
static final ModConfigSpec.IntValue COST;
static final ModConfigSpec.IntValue TICKS;
static final ModConfigSpec SPEC;

static {
    var b = new ModConfigSpec.Builder();
    b.push("cutting");
    COST = b.comment("每批消耗").defineInRange("cost", 2, 1, 64);
    TICKS = b.worldRestart().defineInRange("ticks", 80, 1, 1200);
    b.pop();
    SPEC = b.build();
}

@Override
public void onInitialize() {
    var container = ModEvents.container("worldgen_example");
    container.getEventBus().addListener(ModConfigEvent.Loading.class, e -> {
        if (e.getConfig().getSpec() == SPEC) refreshPreview(COST.get(), TICKS.get());
    });
    container.getEventBus().addListener(ModConfigEvent.Reloading.class, e -> {
        if (e.getConfig().getSpec() == SPEC) refreshPreview(COST.get(), TICKS.get());
    });
    container.getEventBus().addListener(ModConfigEvent.Unloading.class, e -> {
        if (e.getConfig().getSpec() == SPEC) clearPreview();
    });
    container.registerConfig(ModConfig.Type.SYNCED, SPEC);
}
```

示例中的预览缓存只保存数字，公共监听器不引用客户端类。连接 A 服得到 `2 / 80`，管理员把文件改为 `3 / 100` 并重载，在线玩家和刚加入的玩家都看到 `3 / 80`。重开世界后才得到 `3 / 100`。退出后清空缓存，连接 B 服重新加载。客户端本地文件全程不变。

## 配置归谁，何时可读

| 类型 | 默认路径与生效范围 | 加载与卸载 |
| --- | --- | --- |
| `CLIENT` | `config/<modid>-client.json`，仅物理客户端 | 客户端初始化完成后、公共 setup 前加载。专服允许声明，跳过读写和事件 |
| `LOCAL` | `config/<modid>-local.json`，两端各用自己的文件 | 初始化完成后、公共 setup 前加载。切换服务器不卸载 |
| `SYNCED` | 服务端 `config/<modid>-synced.json` 为基准，已存在的 `<save>/syncedconfig/<同名文件>` 整份覆盖 | 开服时加载，停服卸载。远端客户端仅在连接内持有内存副本 |

新存档默认使用基准文件，缺失则创建默认值。只有显式放入存档覆盖文件才分服保存。每次打开世界选定写入目标，重载沿用该目标，覆盖文件损坏时报告错误，不静默切换来源。此处是 Fish 的路径策略。旧教程中的 `COMMON`、`SERVER` 分别按 `LOCAL`、`SYNCED` 迁移。仅供服务器内部使用的密钥、路径、管理选项应保留为服务端本地配置。

## 40A–C · 声明与文件

- **40A** 在独立的 `:config` 实现 `ModConfigSpec.Builder` 和值句柄。支持 `push/pop`、`comment/translation`、`define`、`defineInRange`、`defineEnum`、`defineList[AllowEmpty]`、`build/configure`。首批支持布尔、字符串、整数、长整数、双精度、枚举和同类标量列表。构建时拒绝重复键、叶子与分组冲突、无效默认值和保留键。构建后冻结定义。
- **40B** 实现 `get/getDefault/getRaw/set/save/isLoaded`、`worldRestart/gameRestart`。未加载时只有默认值可读。区分编辑值、已保存值和运行值。Fish 的 `set` 先暂存，`getRaw` 可见，`save` 成功后才发布。这与上游普通键 `set` 立即改变缓存有差异，可保证失败编辑不会泄漏到在线玩家。世界重启项下次开世界生效，游戏重启项下次启动生效。`SYNCED` 禁用 `gameRestart`。
- **40C** 复用 [ConfigFile](../src/config/java/net/xiaoyu233/fml/config/ConfigFile.java)、[ConfigRoot](../src/config/java/net/xiaoyu233/fml/config/ConfigRoot.java) 和 `ValueCodec`，抽取标准键的解码、校验、合并、写盘流程。新 Spec 按文件生成不可变值表。保留 `config_version`、`_comment/value`、未知键和高版本防覆盖。旧范围裁剪规则保留。语法或类型错误不覆盖原文件。新 Spec 首次无法加载时明确失败，重载失败继续使用上一版。

## 40D–F · 注册与事件

- **40D** 在 `fish-events` 的公共 API 增加轻量 `net.neoforged.fml.ModContainer` 视图，`ModEvents.container(id)` 绑定已有总线。提供 `getModId/getEventBus/registerConfig(type, spec[, fileName])`。保留 Fabric 容器接口。以所有者、类型、相对文件名标识配置，同类型允许多文件。统一检查旧注册表的路径占用、路径越界与 Spec 重复绑定。补齐 `gradle/builtin-access.gradle`、父加载器导出与 API 清单。`:config` 仍可脱离 Loader、事件总线和游戏运行。
- **40E** 在 [RegistryBootstrap.finish](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 进入注册流程时关闭声明窗口，冻结完成后、`FMLCommonSetupEvent` 前加载本地 Spec。配置事件仅派发至所属模组总线，使用具体的 `ModConfigEvent.Loading/Reloading/Unloading`。首次成功可读后发 Loading，成功重载或保存后发 Reloading，卸载前发 Unloading 并在 finally 中清理。失败不发成功事件。回调在所属游戏线程执行，不持有文件锁。已提交后的监听器异常单独报告。
- **40F** 专服和集成服共用 [DataMapPacks.open/close](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/DataMapPacks.java) 所在的存档生命周期。首次数据加载前打开 `SYNCED`，打开失败回收已加载的配置，关闭时按服务器身份卸载一次。多维度共享一份。配置重载和 `/fish reload` 分开，缓存配置结果的业务由模组在事件里更新。

## 40G–I · 原 config 怎么适配

旧声明类、字段引用及两个初始化配置钩子均标为弃用。旧类保留原包名与原源码位置，关闭可选模组也能链接。新模组使用上面的 ModConfigSpec。管理入口 [ConfigAccess](../src/config/java/net/xiaoyu233/fml/config/ConfigAccess.java) 只列出活跃文件。编辑器逐文件提交，前面已保存的文件不会因后续文件失败而回滚。

| 原有入口 | 40 的处理 | 模组要做什么 |
| --- | --- | --- |
| `createModConfig()`、旧 `ModConfig.register()` | 保留立即加载、`onReload`、`save`、`savedValue` 和 `requiresRestart`。原入口仍在 `onInitialize` 前加载 | 继续使用时零修改 |
| `createConfig()`、`ConfigRegistry/ConfigRoot/ConfigEntry`、`FieldReference` | 保留旧入口优先级、字段引用身份、旧回调和自定义 `Config.read/write` | 不反射复制字段，不尝试同步任意自定义对象 |
| `fishmodloader.json`、`fish-video.json`、旧 ID 映射 | 保持启动顺序、原路径和专用读写。Loader 配置早于模组发现，视频配置留在客户端 | 不迁文件，不推断 `Server.*` 为可同步项 |
| 想给旧 JSON 换声明 API | 用同名 `LOCAL` Spec，显式指定旧 schema 版本，沿用键路径、类型和默认值。停用原注册入口 | 同一文件只注册一次，保留原存档和未知字段 |
| 想把个别玩法规则同步 | 新建独立 `SYNCED` Spec，明确列出可公开键 | 提供一次性按键导入，目标不存在才执行，旧文件只读保留。以后只读新句柄 |

- **40G** [ConfigRegistries](../src/config/java/org/moddedmite/fishloader/config/ConfigRegistries.java) 统一维护路径占用和可管理配置清单。`snapshot()` 继续返回旧 `List<ConfigRegistry>`。新增管理视图供编辑器和命令枚举。旧回调照常执行，默认不补发新事件。旧式注册需要新事件时，先将该文件迁到 Spec，避免补发历史事件或二次加载。保持旧行为，`load` 成功和 `saveEdits` 成功调用旧回调，`saveConfig()` 仍只保存。
- **40H** 同文件迁移提供 Fish 扩展 `Builder.schemaVersion(int)`。例如旧 `ModConfig.create("workshop.json", 3)` 的 `cutting.cost` 原位改用 `schemaVersion(3)`、相同范围和 `registerConfig(LOCAL, spec, "workshop.json")`。旧 `requiresRestart()` 对应 `gameRestart()`。原来在 `onInitialize` 读取的值改在 Loading 或 setup 读取。若需维持旧时序，继续用旧入口。
- **40I** 更新 `fish-config-ui` 和 `fish-legacy` 的 `/configs edit|reload`。当前远端玩家的 `/configs reload` 会被客户端拦截，保留本地语义。专服控制台和单机主机重载其有权管理的文件。远端副本在 UI、句柄和保存入口一律只读。Swing 提交交给所属游戏线程，拒绝过期会话的编辑。按文件报告成功、失败和待重启项。

## 40J–L · 服务端同步

- **40J** 在 Highway 注册独立的配置 Payload。只有显式声明的 `SYNCED` 参加。按文件身份、协议版本和有序键定义核对双方声明。只编码当前生效的已知键值，排除注释、额外字段、编辑草稿、待重启值和机器路径。首版限制为可验证的标量、枚举和列表，限制字节、文件数、键数及列表长度。接收端按本地声明严格校验，拒绝重复键、缺项、额外键、非法范围和类型。服务端不接受客户端配置值。
- **40K** 复用 [PayloadSession](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/PayloadSession.java) 和 `ConfigurationQueue`。有同步需求时在模组配置任务之前发送全量快照，客户端校验整批后一次发布，再发 Loading 并确认会话与版本。缺通道、声明不匹配或超时则拒绝进入 PLAY。无同步声明时不增加必需通道。集成服 `MemoryConnection` 直接读本服快照，不做回传，不重复发事件。
- **40L** 每个世界独立会话，生效值变化才递增版本。同一 tick 聚合为一份最新全量快照。登录期间发生重载，在 `PayloadSession.begin` 完成队列、调用 `activate` 前核对已确认的版本，有变化则补发最新快照并等待确认。在线客户端一次替换后仅对变化文件发 Reloading。旧版本忽略，非法更新拒绝整批并断开。登录取消、超时、断线、换服都按连接身份卸载，旧连接的迟到消息不能修改新会话。客户端不按网络文件名访问磁盘。

## 40M–O · 示例与验收

- **40M** 增加 `/fish config list|inspect|reload`，服务端改动沿用控制台和集成服主机权限。显示 owner、类型、来源、版本、待重启数量和最近一次错误的键名。默认不打印值、配置正文或绝对路径。
- **40N** 在外部测试模组接入上述切割机示例，附同文件原位迁移和拆分公开键两种写法。明确仅将允许所有玩家看到的内容放入 `SYNCED`。
- **40O** 复用现有检查。用 `:config:test` 覆盖旧文件往返、写失败和重启语义。用启动探针检查 owner 与旧回调只触发一次。扩展现有双客户端登录场景，验证首次同步、在线更新、待重启值、断开清理和本地文件不变。无需为每个 Builder 重载单独启动游戏。

## 实际使用与限制

[DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 注册了同步文件 `dimension_live-synced.json`。在专服控制台执行以下命令，查看来源和待重启项。

```text
fish config list
fish config inspect dimension_live
fish config reload
```

`inspect` 也接受相对文件名。前两个命令列出新 Spec，重载覆盖新旧文件。管理员可查询，重载限服务端控制台或集成服主机。手改文件后执行重载，程序内调用 `save()` 成功后自动通知。配置独立于数据包重载。

有 SYNCED 声明的两端协商 `fish:settings` 和 `fish:settings_ack`。声明须匹配，包括模组、文件、键顺序、值类型和重启策略。登录先确认首份快照，再运行模组任务。进入 PLAY 前检查是否需要补发。在线更新走同一个下行通道。单份全量快照上限 28,000 字节、128 个文件、每文件 512 项、每列表 1,024 项。客户端仅持有内存视图。远端 `getFullPath()` 返回 null，断线后 `get()` 恢复为未加载状态。

### 旧文件迁移示例

旧 `workshop.json` 版本为 3 时，删除该文件原来的注册代码，在初始化方法中使用下列写法。原 JSON 保留在原位置。

```java
var builder = new ModConfigSpec.Builder().schemaVersion(3);
var cost = builder.defineInRange("cutting.cost", 2, 1, 64);
var container = ModEvents.container("workshop");
container.registerConfig(ModConfig.Type.LOCAL, builder.build(), "workshop.json");
```

若只公开消耗值，可以保留旧入口读取其他私有配置，首次部署时单独创建 `config/workshop-synced.json`，只拷贝旧文件中 `cutting.cost` 的数值。已有目标文件时跳过此步骤。模组改用独立的 SYNCED 声明，玩法代码只读新句柄。不要同时将该键作为可编辑的本地玩法选项。

```json
{"config_version": 1, "cutting": {"cost": 3}}
```
