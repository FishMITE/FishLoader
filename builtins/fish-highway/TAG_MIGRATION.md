# Fish Highway 标签系统迁移至 NeoForge 26.4.1

**状态**　分支 `feat/neoforge-26.4-tags` 已完成阶段 7 的宿主适配与回归，见 §8.7。严格签名仍有两处差异，完整 NeoForge 运行时互联尚未验收。

**目标**　以 NeoForge 26.4.1 补丁生效后的实现为唯一规范。迁移公开 API、资源解析、注册表绑定、重载、网络、数据生成和游戏调用链。同一段标签代码、同一份数据包在两个环境中应产生相同的可观察结果。

**范围**　排除公共标签库的整理与补齐，包括公共标签常量清单、默认成员、`c:` 材料分类和别名。任意合法命名空间仍可读写。保留项目现有内容作为输入，测试使用自建注册表和标签。NBT 的 `Tag`、实体记分板标签不属于本次迁移。

**兼容策略**　允许破坏旧源码、二进制、标签扩展格式和网络协议。直接移除旧入口，所有调用者、示例、测试、导出声明和文档同步迁移。只保留 26.4.1 自身仍公开的重载及弃用成员。禁止双读、双写、旧签名转发、影子注册表和失败时回退旧实现。测试在隔离世界中运行，不自动改写用户存档。

## 1. 基准与实施方法

本地参照目录为 `NeoForge-26.4.x`，`gradle.properties` 指定 `minecraft_version=26.4.1`、`neoform_version=1`、Java 25。下文路径以该目录为根。

| 简写 | 位置 | 用途 |
| --- | --- | --- |
| MC | `projects/neoforge/src/main/java/net/minecraft` | 补丁生效后的运行时和 Datagen |
| Client | `projects/neoforge/src/client/java/net/minecraft/client` | 配置、游戏阶段的客户端处理 |
| Neo | `src/main/java/net/neoforged/neoforge` | 扩展、条件、事件、数据映射、命令 |
| Test | `tests/src/main/java/net/neoforged/neoforge` | 上游测试与用法 |

参照目录没有 Git 元数据。按下列顺序拼接 12 个 Java 文件原始字节，SHA-256 为 `6cfdbb73e57d2767772f2df5278039dbd473e480282fb7905305aca9d1bb3610`。比较脚本在编译前校验此摘要。若核心源码发生变化，先核对变更并更新参照记录。

1. MC 的 `tags/` 下依次为 `TagKey`、`TagEntry`、`TagBuilder`、`TagFile`、`TagLoader`、`TagNetworkSerialization`。
2. MC 下依次为 `core/MappedRegistry`、`core/HolderSet`、`data/tags/TagsProvider`、`server/ReloadableServerResources`。
3. Neo 下依次为 `event/TagsUpdatedEvent`、`common/conditions/ConditionContext`。

网络对照另校验一组 SHA-256，值为 `d6edd280c0269256d64cd40eed70ee0b4f0175d0f9ade567cf3996d3d1e04bac`。依次拼接 MC 的 `network/codec/ByteBufCodecs.java`、`network/RegistryFriendlyByteBuf.java`、Neo 的 `network/connection/ConnectionType.java`、`common/NeoForgeMod.java` 和按文件名排序的 `registries/holdersets/*Set*.java`。上游更新后须复核集合类型注册顺序，它直接决定负数 VarInt 中的类型 ID。

### 1.1 移植原则

- 按上游类、嵌套类型、方法和调用点逐项移植。将 MC 的结果与 `patches/net/minecraft` 核对，避免遗漏原版分支或重复应用补丁。移植 NeoForge 源文件时保留原始声明和来源记录。禁止只按本文示例重写功能子集。
- 先建立互相隔离的参照工程与 Highway 工程。相同输入分别产生 API 清单、资源、运行轨迹和网络字节。两个工程有同名类，禁止混用类路径。
- 依赖缺失时先迁移依赖。禁止用 Map 查询、字符串协议、空实现、固定返回值或反射探测代替上游类型。资源由 `TagLoader` 解析，注册表拥有 Named 和 Holder 反向成员关系，待应用内容由 `Registry.PendingTags` 提供。
- R196 差异集中在游戏对象映射、资源发现、线程调度和底层发包。对外类型按 26.4.1 暴露。`net.minecraft.Item` 与 `net.minecraft.world.item.Item` 等差异须在构建映射和运行期链接层统一到同一游戏对象。核验类型身份和描述符。未解决的映射是对齐阻塞项，不能从签名差异中删去。
- 本次不迁移整套现代游戏连接协议。标签包及相关字段的类型、编码、分发、阶段和可观察行为全部纳入对齐。宿主分帧只运输目标 Codec 已编码的字节。

### 1.2 先处理构建边界

`TagLoader`、`ResourceManager`、注册表契约和 Codec 位于 `src/api/java`。`StreamCodec` 沿用合并前 master（`dd500b8b`）的受检 `IOException` 和 `StreamCodec.IO`。登录与重载通过现有流接口编解码。Netty 仅在上游对照进程使用，不随标签模块打包。

1. 从目标签名计算依赖闭包。将无需游戏实例的资源接口、注册表契约、缓冲区和编解码基础放入独立可编译的公共源集。依赖游戏实例的代码放入具备映射宿主的编译单元。调整源集归属时保持上游包名和方法归属。
2. 核对 `gradle/dependencies.gradle`、`gradle/modules/builtin-access.gradle`、`gradle/dev/datagen.gradle`、`gradle/dev/tests.gradle` 及模块构建脚本。核实 Guava、DFU、fastutil 的可见性和类身份，杜绝重复打包同名类型。
3. 同步 `src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java`。分别在普通 jar、shadow jar、独立 Datagen 和增强游戏环境编译外部调用样例。检查嵌套类型、protected 扩展点、泛型签名、异常声明、默认方法和客户端类泄漏。

## 2. 类型和注册表契约

| 目标源码 | 必须迁移的行为 | 退出的旧路径 |
| --- | --- | --- |
| MC `tags/TagKey` | record 组件 `registry`、`location`，弱驻留，协变 `create`，身份判断，`cast`、三种 Codec、字符串表示和上游弃用构造器 | `TagKey.identifier()`、额外校验和每次创建新实例。保留 `ResourceKey.identifier()` |
| MC `tags/TagEntry`、`TagFile`、`TagBuilder` | 顶层条目类、四种工厂、`Lookup`、构建、依赖访问、校验和 Neo 访问器。文件为 `entries/replace/remove` 三字段，保留上游两参构造器。Builder 分开存储增加和移除序列 | `TagFile.TagEntry`、`TagFile.values()` 和 Appender 自建条目模型 |
| MC `core/HolderOwner`、`HolderGetter`、`HolderLookup` | 元素与标签的 `get/getOrThrow`、随机成员、枚举、Provider、RegistryLookup、Delegate、过滤、序列化上下文及 Neo 的 Getter、Provider、Lookup 扩展 | 仅能解析元素的函数式 lookup、全局表查询 |
| MC `core/Registry`、`WritableRegistry`、`MappedRegistry` | `get(TagKey)`、`getTags()`、`listTags()`、`listTagIds()`、`createRegistrationLookup()`、`bindTags`、`prepareTagReload`、`PendingTags` | `Registry.getTag/getTagNames`、`bindStartupTags` 专用路径和手工维护的可打标签表白名单 |
| MC `core/Holder`、`HolderSet`，Neo `common/extensions/IHolderSetExtension` | Direct、Reference、ListBacked、Named 的绑定、owner 校验、`unwrap`、`isBound`、`serializationType`、`isImmediatelyResolvable` 和失效通知 | `Named.contents()` 每次按键回查当前表，缺失自动变空 |
| MC `core/RegistryAccess`、`LayeredRegistryAccess` 与 `server/RegistryLayer` | 冻结访问、分层替换、复合访问和加载上下文。由注册表声明决定参与加载与同步的集合 | 在事件和网络接口中以 `HolderLookup.Provider` 替代 `RegistryAccess` |

### 2.1 身份与生命周期

- `TagKey.create` 通过弱驻留返回规范实例。相同 registry 与 location 在强引用存在时得到同一实例。普通、带井号和网络解码均走工厂。跨表同名键不可混用。不得假定直接构造也会驻留。
- 可写表的注册 lookup 可预建引用和未绑定的 Named。按 MC `core/registries/BuiltinRegistryBuilder` 与 Neo `registries/RegistryManager` 在静态引导阶段把预声明标签绑定为空。动态表仍执行未绑定元素、标签及 intrusive holder 的冻结检查。快照重新冻结走保留已有标签的上游分支。
- `MappedRegistry` 区分预声明的 `frozenTags` 和当前 `allTags`。准备重载时从前者复用 Named，其他键创建新 Named。旧的运行期 Named 被调用者持有时，其 `contents()` 与当前注册表查到的新集合可能不同。`contains` 通过 `Holder.is(key)` 判断，单独测试两种观察方式。
- `Named.bind` 复制内容并触发失效回调。此刻其他集合或反向索引可能尚未更新，回调只清缓存并向外传播失效。绑定后重新构建每个 Reference 的标签集合，包括失去全部标签的元素。拒绝直接 Holder 和不属于该 owner 的引用。

### 2.2 HolderSet 和 Codec

移植 MC `core/registries/codec/{RegistryCodecs,RegistryFixedCodec,RegistryFileCodec,HolderSetCodec}`、`resources/RegistryOps` 及 Neo `registries/holdersets`。移除 `RegistryCodecs.homogeneousList`。提供 `holder` 和 `holderSet` 全部重载、内联元素开关与 `alwaysUseList`。

- 以注册表上下文解析 `#tag`，区分缺少上下文、缺少注册表和标签不存在。编码时校验 owner。无注册表上下文的编码按上游分支处理，禁止无条件保留或展开标签。
- `ICustomHolderSet` 通过 `NeoForgeRegistries.HOLDER_SET_TYPES` 和 `HolderSetType` 分派数据与网络 Codec。完整移植 Any、And、Or、Not、Composite 的构造、集合运算、缓存和依赖失效。第三方类型走同一注册入口。
- 验证单项、空列表、强制列表、内联值、引用、命名集合、嵌套自定义集合和不同 owner。区分可立即求值和需要等待标签绑定的集合。

## 3. 统一资源解析

参照 MC `tags/TagLoader`、`util/DependencySorter`、`resources/FileToIdConverter`、`core/registries/Registries` 和 Neo `common/CommonHooks.prefixNamespace`。

### 3.1 资源入口

`Registries.tagsDirPath` 统一计算目录，`PackOutput.createRegistryTagsPathProvider` 和资源加载共用它。`minecraft` 注册表省略注册表命名空间，其他表保留。标签自己的命名空间始终在 `data/` 下。修复生成器和引用验证各自拼接 `getPath()` 的问题。

| 注册表 | 标签 | 唯一资源路径 |
| --- | --- | --- |
| `minecraft:item` | `demo:tools/axes` | `data/demo/tags/item/tools/axes.json` |
| `minecraft:worldgen/biome` | `demo:cold` | `data/demo/tags/worldgen/biome/cold.json` |
| `example:magic` | `demo:basic` | `data/demo/tags/example/magic/basic.json` |

`HighwayResourceManager` 负责把宿主资源暴露给标准 `ResourceManager`。迁移 `ResourceProvider`、`ResourceManager.Selector`、`Empty`、命名空间和资源包枚举。将现有 `Resource` 接口迁移为上游类，按目标构造方式接入资源包和输入流。通过 `FileToIdConverter.json(directory).listMatchingResourceStacks` 取得所有层，保留同名文件的包顺序和 `sourcePackId`。补齐 `Resource.openAsReader`、严格 JSON 解析及资源关闭。诊断可附带宿主路径，不能改变解析或优先级。

已删除 `HighwayTags` 和 `TagFileReader`。[StartupTags](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/StartupTags.java) 负责启动记录和宿主衔接，[WorldgenTags](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/modifier/WorldgenTags.java) 负责投影为选择器集合。两处均调用 [TagLoader](src/api/java/net/minecraft/tags/TagLoader.java)。`is_overworld` 的 R196 默认成员作为最低优先级资源输入。世界生成表在冻结前通过可写查询绑定标签。R196 修饰器按原生 ID 和资源目录检查目标，缺失的必需引用会使对应标签构建失败。

### 3.2 必须保留的算法

1. 保留 `TagLoader<T>(ElementLookup<T>, String)` 的泛型能力。`load` 产生按 Identifier 分组的 `EntryWithSource` 序列，`build` 产生 `Map<Identifier,List<T>>`。注册表入口再包装为 `TagKey<T>` 与 `Holder<T>`。函数标签按 MC `server/ServerFunctionLibrary` 直接解析函数对象，验证加载器不依赖 Registry 实例。
2. 每层按 `StrictJsonParser` → `TagFile.CODEC` 和 `JsonOps` 解码。要求 `values`，缺省 `replace=false`、`remove=[]`。允许字符串或带 `id/required` 的条目。额外字段和类型转换遵循上游 Codec。标签文件不进入 `ConditionalOps.filter`，不解释 `fish:conditions` 或 `neoforge:conditions`。其他资源通过条件读取标签的能力保留。
3. 解码成功后，`replace` 清空此前的增加和移除操作。随后追加本层 `values`，再追加本层 `remove`。运行时移除项统一 `withRequired(false)`，记录移除标志和来源。这样缺失移除目标不会创建占位 Holder。后续包可重新添加已移除成员。
4. `TagEntry` 分别访问必需和可选依赖。移植 `DependencySorter` 两轮建边、环检测和遍历顺序。先建必需边，再建可选边。跳过会形成环的边，仍由条目构建阶段判定实际缺失。禁止遇环统一抛错或对所有循环强行求闭包。
5. 按操作序列对有序集合逐项增加或移除。嵌套引用展开已解析成员，按成员去重。移除某个标签会删除它展开的全部对应成员，即使其中一些由其他条目引入。再次加入时排在末尾。
6. `ElementLookup.fromFrozenRegistry` 只查询既有值。`fromWritableRegistry/fromGetters` 对必需元素使用可写 getter，对可选元素使用只读 getter。保留全部静态入口、`EntryWithSource` 两种构造器、`LoadResult`、`loadTagsFromNetwork` 与 `buildUpdatedLookups`。

**错误边界**　单个文件读取或解析异常按来源记录并继续。保留上游在 JSON 解析成功后、文件 Codec 解码前建立条目列表的时机，区分语法错误和结构错误。构建失败收集全部缺失必需引用及来源，省略该标签，继续独立标签。可写表占位引用未绑定、冻结失败、下游资源校验失败仍可能导致整轮失败。禁止统一吞掉异常或把任意坏标签提升为整轮失败。

### 3.3 可复现样例

令 `#demo:group` 的成员依次为 `demo:b`、`demo:c`。下表三层均定义 `#demo:result`。

| 优先级 | 文件内容 | 处理到该层的成员顺序 |
| --- | --- | --- |
| 低 | `{"values":["demo:a","#demo:group","demo:b"]}` | a, b, c |
| 中 | `{"values":["demo:d"],"remove":["#demo:group","demo:missing"]}` | a, d |
| 高 | `{"values":["demo:b","demo:c"],"remove":["demo:b"]}` | a, d, c |

把高层改为 `{"replace":true,"values":["#demo:group"]}`，结果应为 b, c。另测仅移除的文件须写 `"values":[]`，以及低层缺失必需引用被高层 replace 清除的情况。

## 4. 绑定、重载和事件顺序

参照 MC `server/{WorldLoader,MinecraftServer,ReloadableServerRegistries,ReloadableServerResources}`、`resources/{RegistryDataLoader,RegistryLoadTask,ResourceManagerRegistryLoadTask}`、Neo `common/conditions/ConditionContext`、`common/NeoForgeEventHandler` 与 `registries/DataMapLoader`。

### 4.1 三条入口

| 入口 | 目标调用链 |
| --- | --- |
| 首次打开世界 | 建立 STATIC 层 → 为既有表获取 PendingTags → 构造更新后的 lookup → 加载 WORLD 与 DIMENSION → 构建 RELOADABLE → 准备资源和组件 → 主线程应用 |
| 服务端重载 | 对当前 composite access 调用 `loadTagsForExistingRegistries` → `buildUpdatedLookups` → 重建可重载注册表及监听器 → 成功后应用。世界表条目与其标签区分处理 |
| 新建可写表 | 按注册表任务解码和注册元素 → 以可写和只读 getter 加载标签 → `registerTags` → `WritableRegistry.bindTags` → 冻结和校验。网络新表对应 `NetworkRegistryLoadTask` |

注意参照版本的 `loadTagsForRegistry(ResourceManager, WritableRegistry)` 两参重载没有执行绑定。真实加载任务使用返回 Map 的三参重载再调用 `registerTags`。两处行为须分别核对，禁止根据方法名推断副作用。

### 4.2 PendingTags 的可见性

`Registry.PendingTags<T>` 继承 `PendingTagsExtension<T>`。完整提供 `key()`、`size()`、`lookup()`、`contents()`、`apply()`。

| 时点 | 名称与对象 | 成员与反向查询 |
| --- | --- | --- |
| 准备前 | 已提交的 Registry | 当前已绑定成员 |
| 准备后 | `lookup().get(tag)` 和 `listTags()` 反映候选集合 | 用只读的 `contents()` 获取候选成员。Named 可能尚未绑定或仍有旧内容。`Holder.is` 不能提前切换 |
| 应用时 | 逐项 bind，并通知失效 | 替换 `allTags` 后刷新 Holder 反向关系 |
| 应用后 | 从当前 Registry 获取已提交集合 | 查询、条件和后续事件按对应时点观察结果 |

**空结果有三种情况。** 既有表加载结果整张 Map 为空时，上游不产生 PendingTags。显式定义空标签时，Map 有键，产生一个空集合。一次非空更新省略某个旧键时，旧键从当前查找视图消失。还要单独验证显式调用 `prepareTagReload` 并传入空 Map 的行为。不能用“删除文件就清空全部标签”概括这些路径。

### 4.3 条件、数据映射与组件

1. 由 `ConditionContext(pendingTags, registries, enabledFeatures)` 持有候选内容。`isTagLoaded` 检查 lookup 是否存在键。`getTag` 优先读候选成员，再读已绑定的 Named，否则返回空。`TagEmptyCondition` 对缺失和空集合均成立。覆盖静态、世界、可重载表及监听器的分层可见性。
2. 使用更新后的 lookup 准备 `DataComponentInitializers.PendingComponents`、配方、命令、进度和函数。按上游注册并排序监听器，向 `ContextAwareReloadListener` 注入上下文，完成后清理候选内容和监听器引用。
3. 主线程调用 `updateComponentsAndStaticRegistryTags()`。依次应用 postponed tags，发布 `TagsUpdatedEvent.ServerDataLoad(resources, registryAccess)`，应用待绑定组件，发布 `DefaultDataComponentsBoundEvent(false, false)`。
4. 数据映射由 Neo 的 `NeoForgeEventHandler.tagsUpdated` 在服务端标签事件内取出 `DATA_MAPS_KEY` 监听器并执行 `apply`。按事件优先级核对观察结果和 `DataMapsUpdatedEvent`。移除 Highway 预先合并标签和数据映射并统一发布的行为。关闭世界清理宿主状态时不得伪造带 null 资源的服务端事件。
5. 删除 `MappedRegistry.DataMaps.Batch` 中的标签所有权、`withTags` 隐式视图切换和 `HighwayResourceReload` 的平行绑定路径。准备阶段失败不得调用 apply 或发布成功事件。对应用中及事件中抛出的异常按上游逐点验证，不能额外承诺跨注册表、监听器与组件的全局回滚。

## 5. 网络和客户端

基准为 MC `tags/TagNetworkSerialization`、`network/protocol/common/ClientboundUpdateTagsPacket`、`network/codec/ByteBufCodecs`、`core/RegistrySynchronization`、`server/network/config/SynchronizeRegistriesTask`、`server/players/PlayerList` 和 Client `multiplayer/`。

### 5.1 三种不同的编码

| 数据 | 上游线路格式 | 核验点 |
| --- | --- | --- |
| 已知表的单个键 | `TagKey.streamCodec(registry)` 使用 `Identifier.STREAM_CODEC`，表由上下文给定 | 只写 location，解码经 create，无井号。宿主沿用 master 的跨表编码检查 |
| 标签全集更新 | 外层为 RegistryKey 到 `NetworkPayload` 的 Map。内层为 Identifier 到 fastutil `IntList` 的 Map。成员按当前注册表数字 ID 和顺序写 VarInt | 只取 Reference。接收时 `resolve` 使用目标表 `get(int)`，未知成员 ID 按上游过滤。未知注册表单独处理 |
| 单个 HolderSet | 首个 VarInt 为 0 时跟标签名，为正数时是直接列表长度加一，负数时为 `-1 - holderSetTypeId` | NeoForge 连接对自定义类型调用其 StreamCodec，其他连接按上游 unwrapKey 或列表分支处理。空列表首值是 1 |

Highway 的 `ByteBufCodecs.holderSet` 从当前连接查询注册表，通过 `asHolderIdMap()` 和 `idMapper()` 读写直接集合中的数字 ID。通用 `holderRegistry()` 保持 master 的 Identifier 编码。自定义集合的默认注册顺序与 NeoForgeMod 一致，依次为 any、and、or、not，实际编码取注册表当前 ID。集合递归沿用每个缓冲区的深度限制。

- 序列化枚举 `networkSafeRegistries`，合并静态表和可同步的动态表。跳过没有标签键的表，保留空成员标签。同步表由 `RegistryDataLoader.SYNCHRONIZED_REGISTRIES` 与 Neo 注册钩子确定。对非 NeoForge 连接按 `VanillaConnectionNetworkFilter` 过滤注册表。
- 调整 [ReloadWire](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/ReloadWire.java)、`DatapackRegistries`、`DataMapSync`、`ReloadSync` 和登录握手。删除标签名到成员字符串数组的 JSON 段，移除旧客户端仅使用启动布局的标签降级逻辑。同步注册表 ID 后再解析依赖它的标签。更新 Highway 协议版本，在解码前拒绝旧格式。
- 对照相同注册表布局做双向交叉解码。固定单键样本逐字节比较。多键 Map 无顺序承诺时比较键集合和各值的有序字节，禁止排序成员掩盖差异。另测网络 ID 重排、空载荷、损坏数据和跨连接状态隔离。

### 5.2 事件与连接阶段

移植 Neo `event/TagsUpdatedEvent` 的密封层级、构造器及 `RegistryAccess` 返回类型。根事件用于静态数据刷新，子事件分别提供服务端资源和客户端连接语义。

| 场景 | 行为及验证 |
| --- | --- |
| 配置阶段 | `ClientConfigurationPacketListenerImpl` 收集数据，`RegistryDataCollector` 分开处理新动态表、静态 PendingTags 和只收标签的分支。完成注册表冻结、组件更新和协议切换的对应步骤后发布客户端事件。逐包收集时不提前发布 |
| 远程游戏中重载 | `ClientPacketListener.handleUpdateTags` 在正确线程先准备全部 PendingTags，再应用并发布 `ClientPacketReceived(access, false)`。随后更新带搜索栏的创造标签索引 |
| 单人内存连接 | 配置阶段按上游共享注册表过滤。游戏中仍准备标签，跳过重复 apply，发布 `ClientPacketReceived(access, true)`。客户端 `shouldUpdateStaticData()` 为 false，服务端为 true |
| 断开与重连 | 清理连接持有的注册表、待收数据、搜索缓存和宿主投影。不同服务器同名标签成员不同，重连后不得读到上一连接的 Holder |

## 6. Datagen 直接使用 26.4.1 模型

参照 MC `data/tags`、`data/PackOutput`、`references/BlockItemId`、`tags/BlockItemTagId` 和 Neo `common/{data,extensions}`。

1. `TagBuilder` 实现 `ITagBuilderExtension`。移植 `create/build/shouldReplace/setReplace`、全部 add 方法、`remove/getRemoveEntries` 和扩展的 `removeElement/removeTag/replace`。构建增加项不消耗移除项。
2. `TagAppender<T>` 改为继承 `ITagAppenderExtension<T>` 的接口。`forBuilder` 包装同一 Builder。完整迁移 ResourceKey、TagKey、TagEntry、可选项、变参、集合、流、replace 和 remove 重载。删除 Identifier 快捷入口与标签专用 `withConditions`。
3. `TagsProvider<T>` 按上游实现两个构造器、受保护字段、`getOrCreateRawBuilder`、两种 `tag`、`createContentsProvider`、`contentsGetter`、`TagLookup` 和父 provider。先完成 addTags，按上游时机开放内容，再组合父 lookup、校验和写出。允许覆盖 `getPath`，返回 null 时仍构建及验证，只跳过写盘。
4. `modId` 来自 PackOutput，缺省为 `vanilla`。对新增和移除两份条目中引用命名空间等于 modId 的必需引用做检查。元素查目标注册表，标签查当前 builders 或父 lookup。跨命名空间及可选引用遵守上游放行规则。移除项只在运行时降为可选。禁止 `ExistingFileHelper` 再用旧路径和不同规则二次否决。
5. 使用 `DataProvider.saveStable` 和 `TagFile.CODEC` 写出。生成物由真实 `ResourceManager` 和同一个 `TagLoader` 回读。验证覆盖两个命名空间下同路径注册表，且两个输出互不覆盖。
6. Neo 的 `BlockTagsProvider` 和 `ItemTagsProvider` 使用具体游戏类型。上游 `BlockItemTagsProvider` 为独立抽象类，构造参数是 `Function<BlockItemTagId, CombinedAppender>`。通过 `run`、`wrapForBlocks`、`wrapForItems` 将同一声明分别投影到两侧。完整移植 `BlockItemTagAppender`、`CombinedAppender` 和 `ICombinedAppenderExtension`。删除 Highway 的继承式 `copy/copyTo/itemTag`。
7. 使用 block 与 item ID 不同的自建样例，标签两侧的 ID 也要不同。对照 Test `oldtest/RemoveTagDatagenTest` 验证成对添加、可选嵌套、替换、批量移除和单侧追加。只复用测试行为，不引入公共标签数据。

## 7. 游戏消费端必须同步切换

按 26.4.1 对应类型、字段名、Codec 和运行入口逐项核对。以下为已确定的关键改动。以全仓引用扫描补全清单，包含源集外的生成器、混入、增强类、独立示例 Mod 和探针。

| 调用链 | 迁移要求 | 验收场景 |
| --- | --- | --- |
| 物品栈、方块状态、流体、实体与伤害 | 按 MC `core/TypedInstance` 及各具体类型接入 `typeHolder`、`tags`、`is` 等接口。去掉 `Highway.is(stack, tag)` 专用入口。只在宿主边界把原生对象转换为对应 Holder | 原生物品、方块及自定义类型的正反查一致，同名跨表不串用 |
| 配方与原料 | `Ingredient` 保存 `HolderSet<Item>`，按 `isImmediatelyResolvable` 处理即时校验。接入 `IngredientCodecs`、自定义原料及同步分支。`BlockTagIngredient` 按上游单独投影物品形态并排除 AIR | 数据包配方、工作台、熔炉、配方展示和网络往返。验证新一轮重载重新生成的原料及缓存 |
| 战利品 | MC `world/level/storage/loot/entries/TagEntry` 使用 `MAP_CODEC`、`items`、`HolderSet<Item>`、`ExpandableContainerBase` 及对应 Builder。替换旧 `name` 字段和 TagKey 构造链。与顶层 `net.minecraft.tags.TagEntry` 区分 | expand 两种模式、条件、权重、修饰器和空集合。同步改写 `LootChecks` |
| 数据组件 | `Tool.Rule.blocks` 用方块集合，`world.item.enchantment.Repairable.items` 用物品集合。`DamageResistant.types`、`BlocksAttacks` 的伤害过滤使用伤害类型集合。`Equippable.allowedEntities` 使用实体类型集合 | 自定义标签实际影响挖掘、掉落、修理、抗性、格挡、装备。覆盖默认组件、栈补丁、存档与同步 |
| 进度、谓词、附魔、世界生成 | 将 `advancements.criterion.TagPredicate` 迁入 MC `advancements.predicates`，字段 `id` 通过 HolderSet Codec 读写，按上游提供 lookup 与集合两组工厂。原有字符串匹配、硬编码伤害别名、独立 biome 和 structure 集合退出 | 修改标签后检查真实谓词、附魔判定和群系或结构选择。排除用于 NBT 的同名组件谓词 |
| 命令和客户端 | 沿用 master 的 `ResourceOrTagArgument` 和序列化协议，使用 `RegisterCommandsEvent` 注册 Neo `server/command/TagsCommand`，在 `/neoforge tags <registry>` 下注册 `list`、`get`、`query`，保留权限、分页、补全、错误及翻译。核对语言键和创造搜索 | 两个注册表同名标签，分别查询成员和元素所属标签。重载后检查建议与搜索结果 |

**注册表归属是前置条件。** 对照 MC `resources/RegistryDataLoader` 的 WORLD、DIMENSION、RELOADABLE 和 SYNCHRONIZED 清单及 Neo 注册钩子。逐表登记当前实现与目标层。重点处理现有静态附魔和独立附魔定义的双重身份、群系与结构投影、伤害类型以及配方、进度、战利品等可重载表。若仍仅由业务 Map 持有，先完成表注册、加载和生命周期迁移。禁止为标签查询另造只含 ID 的假表。

## 8. 交付顺序和验收

阶段按依赖排序。允许同一阶段同时改动多个模块，禁止为了让中间提交编译通过而保留旧 API。每个阶段都需要对应的外部调用或行为证据。

| 阶段 | 交付物 | 通过条件 |
| --- | --- | --- |
| 0　固定参照 | 记录源码版本与构建依赖，建立两个独立运行目录、公共测试输入、API 和行为差异报告 | 两边分别报告实际加载的类来源，能复现下列已知差异 |
| 1　类型与依赖 | 构建映射、资源接口、网络基础、TagKey、TagEntry、TagFile、TagBuilder、Holder 与 Registry 契约 | 公开签名和扩展点比对，外部 Mod 编译，键身份与未绑定行为一致 |
| 2　加载与绑定 | 通用 TagLoader、依赖排序、可写表任务、冻结、PendingTags、HolderSet Codec 和失效传播 | 包叠加、缺失引用、循环、空表、持有旧对象和跨表测试全部与参照一致 |
| 3　服务端生命周期 | 分层注册表、条件、监听器、数据映射、默认组件、世界生成和真实重载 | 首次开服、连续重载、准备失败、关闭再开均有事件轨迹，旧解析器和隐式标签视图已删除 |
| 4　数据生成 | Provider、所有 Appender、双侧投影和独立生成器 | 同一外部 Provider 在两端生成相同相对路径和 JSON 结构，能在另一端加载 |
| 5　消费端和网络 | 游戏入口、标签更新包、登录、游戏中重载、命令及客户端缓存 | 交叉编解码、单人和专服联机均通过，实际游戏结果与查询一致 |
| 6　清理与发布 | 删除剩余旧符号、配置与测试依赖，更新 [注册说明](REGISTRIES.md)、[配方说明](RECIPES.md)、[组件迁移](COMPONENT_MIGRATION.md) 和协议记录 | 全仓编译、打包、独立调用、数据生成和宿主测试完成。未对齐项及未验证项均为零才能宣布完全对齐 |

### 8.1 回归样例和旧测试改写

[ConditionalTagsTest](src/test/java/org/moddedmite/fishloader/builtin/highway/game/resources/ConditionalTagsTest.java) 已覆盖两个初始故障。自定义注册表 `example:magic` 的 `demo:basic` 从 `data/demo/tags/example/magic/basic.json` 回读，`remove` 按资源层顺序作用于直接与嵌套成员。

| 现有入口 | 对齐后应验证的内容 |
| --- | --- |
| `ConditionalTagsTest`、`ConditionalDataTest`、`without_peer.json` | 对照严格 JSON 与 TagFile Codec 的实际行为。移除依赖标签文件条件来决定是否 replace 的旧断言。需要有条件提供整份资源时迁移到上游支持的包选择机制 |
| `RegistryTest`、`ServerDataReloadTest` | 分别验证预声明 Named 和运行期新建 Named。记录 prepare 前、pending lookup、失效回调、apply 后的身份与内容。区分标签构建失败和下游失败 |
| `ServerListenersTest`、`HighwayResourceReloadTest`、`EventProbe`、`WorldgenMod` | 移除准备线程提前通过 Holder 读新成员的要求。验证候选键、候选成员、旧 Holder、事件顺序、数据映射应用时点及上下文清理 |
| `ContentProviderTest`、`Datagen264Test`、`ExampleContent`、`ExampleData` | 替换旧 `copy`、Identifier 快捷方法和旧键访问器。覆盖父 Provider、无写盘、同域错误、外域放行、可选引用、移除和命名空间路径 |
| `HighwayProbe`、`HighwayNetworkProbe`、`LoginProbe`、`LootChecks` | 实测登录、重载、数据包删除与替换、重连、协议拒绝、配方匹配和战利品展开。不得仅断言事件次数或启动成功 |

新增参照测试覆盖 Test `debug/resources/LoadingConditionsTest` 的分层条件矩阵及 `oldtest/RemoveTagDatagenTest` 的移除矩阵。为直接、嵌套、可选、自引用、纯必需环、含可选边的环、覆盖、无效高层文件、缺失元素、空集合和跨表同名键分别留样。对有多种可能遍历顺序的环，记录上游实际建边与结果，禁止自行指定一套排序规则。

### 8.2 如何判定完成

- **API**　用编译产物提取目标类和嵌套类的可见成员、访问标志、父类与接口、泛型 Signature、record 组件、密封子类、受检异常、弃用与相关注解。按类型核对缺失项和额外旧入口。再用未经 Highway 专用改写的同一份外部代码分别编译和执行。
- **数据**　交换生成目录并回读。比较相对路径、字段缺省、数组顺序、成员顺序、缺失引用来源、失败阶段及其对其他标签的影响。诊断日志可以记录宿主路径，不能改变资源结果。
- **生命周期**　记录注册表键、标签键、对象身份关系、是否已绑定、候选成员、正反向成员、回调和事件顺序。身份在单次运行内比对复用关系，不能比较跨 JVM 的对象地址。
- **网络和实机**　记录两个解码方向、注册表 ID 布局、连接类型、阶段及实际结果。覆盖单人、专服加远程客户端、二次重载、断开后加入不同世界和错误输入。
- **清理**　按符号扫描 `TagFile.TagEntry`、`TagKey.identifier`、`Registry.getTagNames`、`RegistryCodecs.homogeneousList`、旧 Appender、独立解析器、批次标签存储和 JSON 同步入口。区分同名的 NBT 方法、`ConditionContext.getTag` 与战利品条目，避免误删。

现有 Gradle 入口可用于项目侧回归。以下命令不包含双端差异测试或真实客户端操作，实施阶段须另外保留这些证据。

```sh
sh gradlew :builtins:fish-highway:test jar shadowJar
sh gradlew runData checkGeneratedResources -PdataOutput=build/generated/tag-migration -PdataDependencies=src/main/test/datagen/dependencies.txt
sh gradlew checkWorldgenPacks gameTest
```

最终报告对每项列出上游入口、Highway 入口、执行样例、预期、实际和证据位置。缺少上游运行结果、第三方调用验证或实机证据时明确标记未验证。禁止用既有测试通过率推断完整对齐。

### 8.3 阶段 0 至 4 的实现和验证

| 阶段 | 代码与证据 | 已验证的行为 |
| --- | --- | --- |
| 0 | [比较脚本](src/tagParity/compare.py) 和 [双端样例](src/tagParity/java/TagParity.java) | 两个隔离目录分别编译并启动 JVM，输出实际类来源。`javap -protected` 声明或样例输出有差异时返回失败 |
| 1 | [TagKey](src/api/java/net/minecraft/tags/TagKey.java)、[TagNetworkSerialization](src/api/java/net/minecraft/tags/TagNetworkSerialization.java)、[Resource](src/api/java/net/minecraft/server/packs/resources/Resource.java) | 键驻留、文件编解码、资源栈、键与网络载荷的字节、解码时跳过无效元素 ID。外部 Highway 和 Worldgen 示例可编译 |
| 2 | [TagLoader](src/api/java/net/minecraft/tags/TagLoader.java)、[MappedRegistry](src/api/java/net/minecraft/core/MappedRegistry.java)、[TagBindingTest](src/test/java/net/minecraft/core/TagBindingTest.java) | 必需和可选引用、移除后重新加入、循环、空更新、跨表拒绝、预声明集合复用、运行期集合替换与旧引用、回调时序。宿主单测另覆盖可写占位、冻结、嵌套集合失效和 HolderSet 编解码 |
| 3 | [服务端资源](src/main/java/net/minecraft/server/ReloadableServerResources.java)、[事件处理](src/main/java/net/neoforged/neoforge/common/NeoForgeEventHandler.java)、[时序测试](src/test/java/org/moddedmite/fishloader/builtin/highway/game/reload/ServerListenersTest.java) | 静态表和世界表延后绑定，重建可重载表。监听器完成后依次应用标签、在标签事件内应用数据映射、绑定组件、发布组件事件。关闭世界恢复启动标签 |
| 4 | [TagsProvider](src/main/java/net/minecraft/data/tags/TagsProvider.java)、[双侧投影](src/main/java/net/minecraft/data/tags/BlockItemTagsProvider.java)、[双端样例](src/tagParity/java/ProviderParity.java) | 父内容就绪、无写盘校验、同域必需引用、外域引用、成对添加与移除、生成结果交换回读。两个自定义注册表使用相同路径时分别写入各自命名空间 |

参照端编译 §1 的六个标签类、带补丁的 Holder 和查询接口、HolderSet、网络编解码器、七个集合相关源文件及其扩展。数据生成另编译补丁版 Provider、Appender、成对 ID、PackOutput 和相应扩展。脚本解包原版客户端的同包依赖，跳过将由源码生成的类及嵌套类。其余依赖来自 26.4.1 客户端、清单依赖和 JetBrains annotations 26.0.2。Highway 端使用 shadow jar、增强后的 R196 游戏 jar 和 fastutil。

[参照端测试夹具](src/tagParity/reference/fixtures) 在原版 MappedRegistry 上提供完整集合，按 NeoForgeMod 的注册顺序引导四个类型，并提供样例注册表查询及数据映射类型。ConnectionType 仅移除两个文档链接所用的导入。两端分别通过 [Netty](src/tagParity/reference/ParityBuffer.java) 和 [宿主流](src/tagParity/highway/ParityBuffer.java) 创建缓冲区。夹具只参与独立对照进程，不进入 Highway 发布包。

使用 Java 25 和两个工程的本地 Gradle 缓存，在 FishLoader 根目录运行。按实际版本调整 jar 文件名。

```sh
sh gradlew --offline :builtins:fish-highway:test shadowJar compileHighwayMod compileWorldgenMod
python3 builtins/fish-highway/src/tagParity/compare.py ../../NeoForge-26.4.x build/libs/fishloader-4.2.2.1-all.jar --host-io
sh gradlew --offline checkWorldgenPacks runData checkGeneratedResources -PdataOutput=build/generated/tag-migration -PdataDependencies=src/main/test/datagen/dependencies.txt
sh gradlew --offline launchTest --tests '*LaunchTest.registryServerData' --tests '*LaunchTest.highwayAutomaticFreeze' --tests '*LaunchTest.highwayNetworkRoundTrip' --tests '*LaunchTest.registryOrder' --tests '*LaunchTest.worldgenExternalMod' --tests '*LaunchTest.worldgenDistribution'
```

**对照结果**　双端样例输出一致。脚本检查的 49 个类型中，`TagKey.streamCodec` 和 `TagNetworkSerialization.NetworkPayload.STREAM_CODEC` 的缓冲区类型参数在 Highway 为 `StreamCodec.IO`，在上游为 `ByteBuf`。默认的严格签名检查会报告这两处差异并返回失败。`--host-io` 模式仍输出完整差异，只接受上述两个类型参数的变化。缺失必需成员和必需环会产生预期的加载错误日志。比较范围包括标签类及其嵌套类型、部分注册表契约、资源接口、注册表 Codec、HolderSet、自定义集合及其嵌套 Type、TagsProvider、TagLookup、TagAppender、BlockItemTagAppender、CombinedAppender、TagPredicate 和相关扩展。完整的 `HolderLookup.Provider`、`Registry` 和 `MappedRegistry` 声明、注解与全部二进制属性尚未逐项验收。

**宿主验证**　服务端用例覆盖 100 次重载、失败恢复和存档切换。启动资源应用后记录初始标签，关闭会话时恢复。准备阶段的配方和条件显式读取 `PendingTags.contents()`，`Holder.is` 到应用时才切换。另测自动冻结、注册顺序与网络往返。

**剩余边界**

- 阶段 1 仍有宿主依赖。`PackResources` 的数据快照未覆盖完整根资源与元数据，`RegistryFriendlyByteBuf` 仍接入 R196 流。注册表查询有宿主扩展入口，现代游戏类映射和完整特性开关仍需验证。
- 阶段 2 的双端测试未启动完整 NeoForge 服务端。需在打过补丁的完整注册表运行时再次验证快照恢复、数据映射及组件关联。
- 阶段 3 的完整 NeoForge 事件总线与实机联机轨迹尚未对跑。R196 在独立维度存档中维护世界生成表，通用注册表分层中的 DIMENSIONS 层仍为空。特性开关沿用宿主空集合。命令、函数等现代服务端子系统没有全量移植。
- 阶段 4 的方块与物品使用宿主类型 `net.minecraft.Block` 和 `net.minecraft.Item`。双侧测试比较相同声明的投影结果，含这两个游戏类型的完整二进制描述符仍有差异。独立生成器从依赖清单预留物品和方块的键，不实例化游戏对象。自定义注册表命名空间分流在 Highway 侧验证。
- 阶段 5 至 6 的宿主差异见 §8.6。

### 8.4 服务端观察点

1. [DatapackRegistries](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/DatapackRegistries.java) 通过 `LayeredRegistryAccess` 分离静态、世界和可重载表。每一层使用已完成层的条件上下文，新表解码后先绑定再冻结。世界表条目在重载中保留。
2. [ReloadConditions](src/main/java/org/moddedmite/fishloader/builtin/highway/game/resources/ReloadConditions.java) 为上游 `ConditionContext` 接入宿主 Mod 查询和本轮 lookup。准备期可以通过 `getTag` 读取新成员。需要检查注册项时用 `registries().get(key)`。已有 Holder 的反向索引和数据映射在准备期保持已提交状态。准备结束或失败时释放候选查询。
3. [HighwayResourceReload](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/HighwayResourceReload.java) 通过校验后发布资源。`DataMaps.Batch` 只管理映射和数字 ID。`updateComponentsAndStaticRegistryTags` 应用延期标签后发布 `TagsUpdatedEvent.ServerDataLoad`。`NeoForgeEventHandler` 通过保留的 `DATA_MAPS_KEY` 调用 `DataMapLoader.apply`。事件返回后应用 `PendingComponents` 并发布 `DefaultDataComponentsBoundEvent`。应用或事件失败时不承诺回滚已发生的操作。
4. [WorldgenPacks](src/main/java/org/moddedmite/fishloader/builtin/highway/game/worldgen/WorldgenPacks.java) 保存世界生成标签的有序资源层，重开时由 `TagLoader` 重新解析。验证覆盖可选缺失成员、反向查询、快照编解码和缺失结构引用。关闭世界恢复启动时的成员与默认组件，不构造空资源的服务端标签事件。

### 8.5 数据生成迁移

`PackOutput.withModId` 确定校验域。用 `TagKey` 选择目标，元素使用 `ResourceKey`。`getPath` 返回 null 时仍参与父子查询与校验。`BlockItemTagsProvider` 负责共享声明，分别用 `wrapForBlocks` 和 `wrapForItems` 绑定具体 Provider。示例见 [ContentProviderTest](src/test/java/net/minecraft/data/ContentProviderTest.java)。

[ProviderParity](src/tagParity/java/ProviderParity.java) 将同一份源码分别编译和运行，比较相对路径、JSON 字段与数组顺序、缺失引用错误以及不同 ID 的方块和物品投影。随后交换生成目录中的文件，分别由另一端的 `TagLoader` 加载。比较忽略 JSON 对象字段顺序及空白。

### 8.6 消费端、网络与验收范围

| 入口 | 当前实现 |
| --- | --- |
| 原生对象与战利品 | 栈、方块状态、实体和流体通过 TypedInstance 查询。战利品条目用 `{"type":"minecraft:tag","items":"#example:ores","expand":true}`。校验、展开和直接发放都读取物品集合 |
| 配方、组件与附魔 | 见 [配方](RECIPES.md) 与 [组件](COMPONENT_MIGRATION.md)。附魔的 supported_items 和 primary_items 使用物品 HolderSet。原生附魔与数据定义仍分属 minecraft:enchantment 和 fish:enchantment，exclusive_set 保留跨表判定 |
| 世界生成与谓词 | 移除 WorldgenTags。BIOME 和 STRUCTURE 的实际值进入可重载表，群系同步至客户端，结构留在服务端。修饰器和位置谓词使用注册表解析。伤害谓词使用 advancements.predicates.TagPredicate |
| 命令和界面 | [注册说明](REGISTRIES.md#标签重载和数据生成) 列出命令与搜索。R196 聊天仅显示分页文本，未实现现代悬浮和点击复制 |

**合并后适配第 4 至 6 阶段**

- **原料编码**　[IngredientCodecs](src/main/java/net/neoforged/neoforge/common/crafting/IngredientCodecs.java) 为普通和可选原料共用一处分派。NeoForge 连接以 `-1000` 后接类型 ID 和自定义数据。其他连接发送展开后的物品集合。普通集合走原有 HolderSet 编码。可回退的输入流通过 mark/reset 回到首个 VarInt，单向输入流只重放该字段，后续字节继续从原输入流读取。两种分支都保留连接类型和注册表。外部 Mod 样例串联嵌套原料、空值、自定义原料、普通原料和尾部校验值，覆盖三种连接与两种输入流。
- **命令注册**　注册表启动时将 [NeoForgeEventHandler](src/main/java/net/neoforged/neoforge/common/NeoForgeEventHandler.java) 接入已有事件总线。每次命令树重建都通过 `RegisterCommandsEvent → NeoForgeCommand.register → TagsCommand.register` 挂载标签子命令。权限使用宿主的 `LEVEL_GAMEMASTERS`，补全读取当前建议上下文的注册表。[TagsCommandTest](src/test/java/net/minecraft/commands/TagsCommandTest.java) 检查同根命令共存、权限、注册表名、标签名和元素名，并在替换标签后再次补全。
- **客户端时序**　每个连接的首份完整快照发布后，先发送客户端 `DefaultDataComponentsBoundEvent`，再发送 `TagsUpdatedEvent.ClientPacketReceived`。后续更新只发送标签事件。内存连接复用服务端已绑定的集合，两个事件均返回 `shouldUpdateStaticData() == false`。事件分发完成后由客户端连接刷新创造栏搜索，公共重载逻辑不加载客户端类。断开远程连接时恢复启动绑定及组件默认值。

**协议 20**　[ReloadWire](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/ReloadWire.java) 保留宿主的分段、版本和确认。正文依次为大端 int32 元数据字节数、UTF-8 JSON 元数据和 ClientboundUpdateTagsPacket.STREAM_CODEC 的二进制输出。标签成员不进入 JSON 或握手布局摘要。以注册表键分组，每个标签的成员按顺序编码为 VarInt ID。完整快照中缺席的表清除旧绑定，具有名称的空标签保留。客户端先应用静态 ID 布局和原生槽位映射，再解析动态表和待应用标签，完成发布后发送客户端事件。内存连接通过本地消息通知客户端，跳过重复应用。

**差异测试**　两个 JVM 交换生成文件、标签键、网络载荷、更新包和空集合、直接集合、命名集合，检查编码字节与反向解码。两端使用各自的 ByteBufCodecs。NEOFORGE 连接额外编码 `and(any, or(not(direct(first)), #runtime))`，逐字节比较整包后交换解码，核对嵌套类型、命名集合身份、成员及剩余字节。OTHER 连接在两端均将该集合展开为 `02 01`。参照端和宿主端没有互相登录。R196 使用自己的登录、传输和监听器，未移植现代 Packet 类型分发和整套配置协议。公开签名比对范围以 §8.3 为准。

**复验**　在根目录依次运行，避免两次构建同时写入 shadow jar。

```sh
sh gradlew --offline checkBuiltinBoundaries test jar shadowJar compileHighwayMod compileWorldgenMod checkWorldgenPacks runData checkGeneratedResources -PdataOutput=build/generated/tag-migration -PdataDependencies=src/main/test/datagen/dependencies.txt --continue gameTest :builtins:fish-highway:worldgenRoundTrip launchTest
python3 builtins/fish-highway/src/tagParity/compare.py ../../NeoForge-26.4.x build/libs/fishloader-4.2.2.1-all.jar --host-io
sh gradlew --offline worldgenMultiplayer --args=integrated
sh gradlew --offline worldgenMultiplayer
```

单人测试启动图形客户端，创建隔离世界 TagTest，在 ServerStartedEvent 写入数据包并触发首次重载。收到登录通知后再执行两次重载。校验客户端线程、`shouldUpdateStaticData() == false`、正反查以及三轮顺序。等服务端完成存档并退出后才写入 `LocalTags/tags-passed`。单人连接复用已应用的表，没有再次准备标签包。

专服测试通过 [LiveServer](src/worldgenHost/java/example/LiveServer.java) 切换 test:live，每次执行 list、get、query 并断言返回值。两个 [LiveClient](src/worldgenHost/java/example/LiveClient.java) 检查事件标志、集合和反向成员。预期轨迹为 in_fire → drown → in_fire，GridOne 重连后仍为 in_fire。结果写入 `build/smoke/worldgen-multiplayer/run-*/` 各客户端的 `tags-*` 文件。

**回归覆盖**　`LaunchTest.registryServerData` 用同一条附魔定义检查服务端与远程快照。上层包以 replace 将锡换为锌，随后仅写入空 values 且省略 replace，恢复下层锡成员。命名集合按当前表查找，反向索引也必须一致。`highwayNetworkRoundTrip` 接受仅启动标签不同的客户端，继续拒绝组件或方块状态布局不一致的客户端。`highwaySectionRoundTrip` 检查物品携带的方块状态在迁移后能够从组件恢复。

**尚未覆盖**　创造物品栏的标签筛选、命令补全、错误文案和分页边界未做图形交互验收。宿主测试没有覆盖非 Fish 客户端、完整 NeoForge 服务器及所有可重载表的描述符。公共标签库按范围排除。

**最初标签迁移的 R196 验收记录（合并后适配前）**

| 检查 | 结果 |
| --- | --- |
| Highway 单测 | 245 通过，未提供 R195 映射包，跳过 mapped195 |
| launchTest | 46 通过，未提供可选的 RustedIronCore 包，跳过 legacyRic |
| GameTest | 7 通过 |
| 单人图形客户端 | 在主线程收到三次通知，依次为 minecraft:in_fire、minecraft:drown、minecraft:in_fire，退出前完成存档 |
| 本机专服与两个图形客户端 | OpenGL 与 Vulkan 客户端同序收到三个版本，GridOne 重连后仍为 minecraft:in_fire。三个版本均通过服务端命令断言 |
| 外部 Mod 与数据生成 | 编译 Highway、Worldgen 示例，通过 runData、checkGeneratedResources 和 checkWorldgenPacks |

**合并后适配第 4 至 6 阶段复验**

| 检查 | 结果 |
| --- | --- |
| 构建、模块边界及 Highway 单测 | 276 项通过，缺少可选 R195 映射包的 mapped195 跳过 |
| 指定启动回归 | highwayWithLegacy、registryServerData、highwayNetworkRoundTrip 共 8 项通过。验证原料流边界、当前标签对象身份、旧引用反查、事件顺序、断线恢复及服务端类隔离 |
| GameTest | 7 项通过，retry_cleanup 按用例设计在第二次尝试通过 |
| 单人、专服与双客户端 | 登录时先收到一次默认组件事件，再收到标签事件。两次重载均只收到标签更新。两种连接分别检查主线程和静态更新标志，专服重连后读到最新版本 |
| 双端对照 | 宿主模式下标签数据和普通 HolderSet 互读通过。严格签名差异仍见 §8.3 |

### 8.7 阶段 7 收尾

**合并边界**　以合并前的 `dd500b8b` 为基准，FriendlyByteBuf、RegistryFriendlyByteBuf、StreamCodec、NeoForgeStreamCodecs、NetworkRegistry、PayloadWire、PayloadSession、Commands 和 CommandBridge 文件无差异。ByteBufCodecs 的标签路径使用宿主流和注册表数值 ID。标签命令经注册事件接入。公共标签库不在范围内。

**注册入口**　[NeoForgeMod](src/api/java/net/neoforged/neoforge/common/NeoForgeMod.java) 只暴露本次涉及的四个 `Holder<HolderSetType>`。集合的 `type()` 通过相应注册引用取值，移除四个额外的静态 `TYPE` 字段。§8.3 的声明检查新增七个集合相关类型及四个嵌套 Type。

**复核方法**　运行 §8.3 的比较命令，再去掉 `--host-io` 重跑。两次都检查行为与字节，宿主模式退出码为 0，严格模式为 1。严格模式报告的两处泛型差异保留在输出中。宿主模式遇到其他声明差异仍返回失败。此结果不涵盖整套 FML 引导、跨实现登录或 §8.3、§8.6 所列未验收项。

**最终回归**　§8.6 的离线构建通过模块边界、打包、示例 Mod 编译、数据生成与资源核验、世界生成包检查和存档往返。Highway 单测 276 项通过，启动测试 46 项通过，GameTest 7 项通过。缺少可选的 R195 映射包与 RustedIronCore 包，分别跳过 `mapped195` 和 `legacyRic`。

**图形客户端复验**　单人 LocalTags 和专服 GridOne、GridTwo 在登录及两次重载中依次读到 `minecraft:in_fire → minecraft:drown → minecraft:in_fire`。GridOne 断开后重新加入仍读到 `minecraft:in_fire`。两次 worldgenMultiplayer 任务均正常结束。
