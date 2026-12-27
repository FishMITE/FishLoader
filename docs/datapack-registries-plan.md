# 阶段 38 · 数据包注册表

**当前进度　38A–O 已接入。** 模组总线可用 `worldRegistry(key, codec)` 和 `reloadableRegistry(key, codec)`。前者在打开存档时加载，后者在完整重载时也会重建。支持 Consumer 构建器、maxId、校验器和同层向前引用。先选出有效键，再解码整层，全部绑定后执行校验。世界表只在开服时校验。动态标签和服务端 Data Maps 已随完整重载提交，静态映射单独刷新时保留。世界表通过第三个 Codec 参数选择同步。可运行的跨表引用示例见 [WorldgenMod](../tests/mods/worldgen/WorldgenMod.java)。

### 客户端查询

模组总线用 `event.worldRegistry(MATERIAL, Material.CODEC, Material.NETWORK_CODEC)` 声明同步表。两端都需要声明同一个键，客户端不需要安装存档包。登录协商使用 `fish-registry/1/<表键>`，条目只通过网络 Codec 编解码。服务端专用表和可重载表不参与。网络表示在会话内必须稳定，引用只能指向静态表和已同步的世界表。

远端客户端可订阅游戏总线的 `TagsUpdatedEvent.ClientPacketReceived`，通过 `event.getRegistries()` 查询本次发布的表、标签和映射。其他时间使用 `RegistryManager.clientRegistries().registryOrThrow(MATERIAL)`。退出连接后重新查询只会得到本地静态表。内存连接共享服务端实例，不重复解码，网络 Codec 的字段裁剪只适用于远端。

下文列出阶段目标。阶段 37 已能重载固定注册表上的标签和 Data Maps，也允许模组用监听器自行解析 JSON。阶段 38 让模组只需声明注册表键和 Codec，就能让其他模组与存档包添加、覆盖、引用条目。

## 第一条可用链路

模组 A 定义材料和收购价两张表。模组 B 提供铜的定义和一条报价，监听器按材料建立价格索引。存档作者只改 JSON 就能调整价格。

```java
// 模组总线上的 NewDatapackRegistryEvent，示意代码
event.worldRegistry(MATERIAL, Material.CODEC, Material.NETWORK_CODEC);
event.reloadableRegistry(OFFER, Offer.CODEC);
```

| 注册表 | 文件 | 内容 |
| --- | --- | --- |
| `market:material` | `data/metals/market/material/copper.json` | `{"color":12088123,"base_cost":8}` |
| `market:offer` | `data/metals/market/offer/buy_copper.json` | `{"material":"metals:copper","price":12}` |
| 报价标签 | `data/metals/tags/market/offer/common.json` | `{"values":["metals:buy_copper"]}` |

1. 打开存档，`Offer` 通过 `RegistryFixedCodec.create(MATERIAL)` 取得 `Holder<Material>`。监听器读到价格 12。远端客户端只收到材料的公开颜色，网络 Codec 解码时为私有字段提供默认值。
2. 存档包把价格改为 16，同时修改材料颜色。执行 `/reload`，监听器和游戏查询都看到 16，材料 Holder 身份和颜色保持不变，诊断列出待重开世界的材料文件。
3. 将报价指向不存在的材料。重载失败，价格仍为 16，标签、监听器、客户端版本都不变。修复后重开存档，新颜色生效。切到没有覆盖包的存档，价格恢复 12。

这条链路先用测试模组实现。交易玩法不进入 FishLoader 本体。

## 生命周期与兼容范围

对照本地 NeoForge 26.4.x 的 `NewDatapackRegistryEvent`、`DatapackRegistryBuilder`、`RegistryValidator` 和 `ReloadableServerRegistries`。区分表的声明、条目和附属数据。

| 类别 | 条目何时创建 | 条目可以引用 | 远端客户端 |
| --- | --- | --- | --- |
| 静态表，现有 `NewRegistryEvent` | 进程启动 | 保留现有行为 | 沿用启动布局校验 |
| 世界表，`worldRegistry` | 每次打开存档，所有维度共用 | 静态表、世界表 | 仅显式提供 `networkCodec` 的表 |
| 可重载表，`reloadableRegistry` | 打开存档及每次完整重载 | 静态表、世界表、本轮可重载表 | 仅服务端 |

- 世界表的条目固定，普通标签和 Data Maps 可随完整重载刷新。运行中的生成计划继续使用开服数据。`DataMapLoader.reload()` 只刷新静态映射。
- 模组长期持有 `ResourceKey<T>`。可重载表每轮生成新实例，即使 ID 相同，旧 Holder 也不自动指向新值。世界表 Holder 在同一存档会话内稳定。数字 ID 只在所属表实例内有效，存档和跨版本通信使用资源 ID。
- 首版保留 `WorldgenPacks` 对维度与 `minecraft:worldgen/*` 的所有权，保留阶段 36–37 修改器、掉落、配方、成就的专用加载器。尤其不能将群系和结构修改器整体改成开服固定，否则会丢失刷怪热更新。新配方类型和 Ingredient 见[阶段 39 设计](recipes-plan.md)。

## 38A–C · 声明和最小闭环

**38A　声明表。** 在 `RegistryBootstrap` 已收齐静态表、派发 `RegisterDataMapTypesEvent` 之前，在两端模组总线各派发一次 `NewDatapackRegistryEvent`。收集键、所属模组、生命周期、磁盘 Codec 和可选网络 Codec。声明结束后封闭写入口。拒绝与静态表、专用目录、其他动态表冲突的声明，包含目录前缀重叠造成的重复扫描。错误列出双方来源。动态条目不派发 `RegisterEvent`。

**38B　读文件。** 复用 `PackResources` 的覆盖链与严格 JSON 读取。目录沿用 `DataMapLoader.getFolderLocation`，条目命名空间取自 `data/` 下的第一段。按包优先级取同 ID 最高层，再判断 `fish:conditions`，条件为假时屏蔽低层。不要求资源提供者调用 `enable`。按条目 ID 排序后注册，错误带表键、条目 ID、包和相对路径。磁盘 Codec 支持对象、数组和标量，保留对象入口原有检查，给动态条目增加严格的任意 JSON 值入口。

**38C　先跑通一张表。** 先用只含整数价格的 `reloadableRegistry`。在 `DataMapPacks.apply` 收集监听器前构建候选表，冻结后把组合查询传给 `ReloadableServerResources.prepare`，随 `DataMapPacks.Snapshot` 发布。监听器通过 `getRegistryLookup()` 读候选值。运行时通过 `ReloadableServerResources.current().getConditionContext().registries()` 读已提交值。打开、覆盖、失败保留旧价、关服清理跑通后再加入跨表引用。

## 38D–F · 分层查询和引用

**38D　会话查询。** `HolderLookup.Provider.builtins()` 永远只返回静态表。打开存档时创建世界层，完整重载时沿用这层并替换可重载层。组合前检查键冲突，避免 `withFallback` 无声遮蔽另一张表。给 `DataFiles.conditions` 增加显式 Provider 参数，条件、Codec、监听器和发布后事件共用相应阶段的查询。保留旧入口处理进程基线。无存档时只保存声明，不要求模组基线满足依赖存档条目的校验器。

**38E　向前引用。** 现有 `MappedRegistry.reserve` 能预留 Holder，但 `RegistryFixedCodec` 最终调用的 `getHolder` 只能找到已绑定值。加载同一层时先选定全部有效 ID，再预留 Holder，通过加载期专用查询解码，最后逐一绑定和冻结。加载期查询只允许引用已选中的 ID，不开放运行时写入口。普通 `RegistryOps` 和编码时的 Holder 所有权检查保持严格。

- 支持同层跨文件、跨表的 Holder 引用，不依赖文件排序。解码期间不能对未绑定 Holder 调用 `value()`。只有键引用构成的环可绑定，需要无环的业务图由校验器检查。
- `RegistryCodecs.homogeneousList` 的显式成员列表沿用相同查询。首版允许引用已经绑定的下层标签，同层标签在条目完成后才可用。禁止在条件或 Codec 中读取上一轮同层表来补缺失引用。

**38F　构建器和校验。** 补齐两种事件方法的 Consumer 重载，支持 `key`、`codec`、`networkCodec`、`validator`、`configurator`。可重载表设置网络 Codec 立即报错。`configurator` 使用 Fish 已支持的 `RegistryBuilder` 能力，如 `maxId`。实现 `RegistryValidator.none()`、`nonEmpty()` 与自定义错误收集。同层全部绑定、冻结并解析标签后执行校验器，失败不进入监听器。补齐公共 API 导出和事件清单。

## 38G–I · 标签、映射和提交

```text
包索引 → 候选静态标签 → 创建或复用世界表 → 候选世界表标签
       → 构建可重载表及标签 → 收集监听器 → Data Maps 与有序监听器
       → 游戏数据、网络预编码、可撤销的原生写入 → 发布快照 → 事件与同步
```

**38G　标签和条件。** 复用 `TagLoader` 的嵌套、可选项、替换与循环检查。标签文件的条件仍禁止查标签。世界表条目在开服时可用静态标签，可重载条目可用本轮静态及世界表标签。通过 `storage.withTags` 限定可见范围。若世界表新增条目尚待重开，热更新的标签或报价强引用该条目，整轮明确失败并提示重开。不能借用磁盘上尚未生效的条目。

**38H　Data Maps。** 将当前按“静态查询是否缺失”分流的逻辑拆成静态、专用世界生成、通用动态三类。仅专用生成映射交给 `DataMapLayers.dynamic()` 和 `WorldgenPacks`。通用表复用 `DataMapLayers.Layer` 和内置 `DATA_MAPS` 监听器。仅允许为可同步的世界表声明需要网络同步的动态映射。

**38I　所有权和回滚。** 当前 `MappedRegistry.DataMaps` 只接受构造时挂接的表，批次的值按映射类型索引。支持新表加入同一发布点时，必须同时校验表实例与映射类型，防止旧 Holder 从新表读到同键映射。映射单独刷新时保留动态表、动态标签、动态映射和监听器。失败不更新活动查询，不发事件，不推进版本。关服、断线、切档后从活动查询移除对应层。

## 38J–L · 世界表联机

**38J　协商。** 保留 `RegistryLayout` 对启动布局的校验。另行协商动态表能力和需同步的世界表键集合。缺少必需表时在登录阶段指出缺失键。没有同步表时保持阶段 37 的兼容路径。服务端专用表不增加客户端依赖。

**38K　编码。** 扩展 `ReloadWire` 的版本化快照，首版随完整快照发送世界表的公开投影、相应标签和允许同步的映射。只调用网络 Codec，编码查询只暴露静态表与已同步世界表，禁止回退到磁盘 Codec 或发送服务端专用表。沿用现有分片、总量限制和确认机制，预编码失败阻止提交。

**38L　接收。** 客户端先按键构建世界表，再解析依赖它们的标签和映射，整包成功后发布并确认。相同会话内复用已安装的世界表实例，核对条目投影一致性。提供连接范围的查询入口和客户端标签更新通知。内存连接共享服务端实例，不重复安装。断线恢复启动基线。

## 38M–O · 模组接入和验收

- **38M　数据生成。** 复用 `RegistrySetBuilder` 和 `DatapackBuiltinEntriesProvider.add(key, codec)` 生成材料与报价。用同一份输出演示自定义命名空间、条件、引用和存档覆盖。为阶段 39 留出在候选查询下解码配方的入口。
- **38N　诊断。** 扩展 `/fish reload explain market/offer metals:buy_copper` 与 `dump`，列出表键、所属模组、生命周期、条目数、同步策略和错误来源。世界表文件与开服时的有效来源比较，分别展示当前生效值的来源和待重开变更，撤回修改后清除提示。
- **38O　轻量验收。** 复用现有启动探针跑一次材料和报价示例，覆盖成功、缺失引用回滚、切档。网络部分只补一次远端登录，核对公开字段、私有字段缺失及未同步表不可见。开发中按改动运行对应检查，完整发布任务留给发布时执行。

## 生成示例与管理命令

[MarketData](../tests/fixtures/datagen/java/example/MarketData.java) 用 `market` 声明表，用 `example` 提供条目。执行 `sh gradlew --offline runServerData` 后，在 `build/generated/datagen/data/example/market/` 下查看 `material/copper.json` 和 `offer/buy_copper.json`。示例只负责生成文件。运行时需要模组通过事件注册这两张表及对应 Codec。

在已安装该模组的存档内，将报价复制到 `datapacks/balance/data/example/market/offer/buy_copper.json`，保留材料引用和条件，把 `price` 改为 16。执行 `/reload` 后按以下方式查看结果。

| 命令 | 输出 |
| --- | --- |
| `/fish reload registries` | 表键、声明模组、生命周期、当前条目数、同步状态和待重开数 |
| `/fish reload explain market/offer example:buy_copper` | 覆盖链、条件结果和本轮来源 |
| `/fish reload explain market/material example:copper` | 开服来源和摘要，若有变更则另列 `pending_reopen` |
| `/fish reload dump` | 在 `debug/reload/current.json` 的 `registries` 中查看各表的 `effective`、`selected` 和 `pending` |

世界表按最高层来源和文件内容摘要比较。只有被覆盖的低层文件改变时不会提示重开。把文件和来源恢复到开服状态，再执行完整重载就会清除提示。待重开的文件尚未解码，重开时仍须通过校验。失败时保留上次成功的表及报告。

轻量检查用 `sh gradlew --offline checkDatapackRegistries`，生成示例到 `build/worldgen-pack-test`，再运行两个外部模组启动探针。运行时探针使用独立的价格、报价和材料文件，覆盖重载、错误回滚、诊断与切档。双客户端联机检查单独使用 `checkReloadLogin`。

相关约定见[阶段 37](reload-plan.md)、[服务端重载监听器](reload-listeners.md)和 [Data Maps](data-maps.md)。
