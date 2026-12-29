# Fish Highway 迁移审查

基线为 FishLoader `159a53fd`、R196 生成包和 NeoForge 26.4.x 本地源码。按可在 R196 实现的行为比较，排除高版本专属工具和 DataMap 内容。检查范围为七个系统的关键路径，未逐一验证全部 Mod 组合。只有第一项做了独立运行复现，其余结论来自源码、Mixin 位置和原版字节码。P1 表示优先处理运行错误或扩展契约失效，P2 表示局部行为或查询不完整。

下面的 G 指 `src/main/java/org/moddedmite/fishloader/builtin/highway/game`，F 指 `src/main/java/net/neoforged/neoforge`，R 指 `src/main/java/net/minecraft/world/item/crafting`，均相对于本目录。

## 优先修复

### 1. P1 扩展维度长途探索耗尽订阅表（已复现）

`G/network/ChunkSubscriptions.java#apply` 在 DROP 后仍写入 dropped 状态，只在 reset 清表。限制检查使用历史坐标总数。服务端 `WorldgenStream.drop` 已移除 watch，客户端却持续积累。仅涉及使用这条扩展区块流的维度和同一轮订阅，不能据此推断普通世界也受影响。

复现使用原类，Ready 用同字段记录代替，prepare 返回空提交操作。固定 session=1、epoch=1、dimension=2，按 x=0..65536、z=0 顺序发送 FULL 和 DROP，watch=x+1，seq 分别为 1 和 2，base=0。每对之后 activeWatch 均为 0。x=65536 的 FULL 抛出 `IllegalStateException: Too many chunk subscriptions`。未复现完整网络断开过程。

修复需将活跃订阅与旧包过滤分离。利用有序流和 watch 分配规则限制历史状态，保留对过期 FULL、延迟 DELTA、重复 DROP 和 prepare 重入的保护。验收时连续切换十万个坐标，重访旧坐标并投递上一轮的包。

### 2. P1 自定义非生物实体的子部件 ID 未同步

`G/mixin/EntitySpawnMixin.java:17–21` 接管 Packet23 并取消原版处理。`G/network/EntitySpawn.java:45–52` 对新建实体直接覆盖主 ID。R196 的 NetClientHandler.handleVehicleSpawn 从字节码偏移 1179 起会把主 ID 差值加到 getParts() 的每个部件。SpawnPayload 只自动处理属主和额外数据。客户端分配序列不同且 Mod 未手动修正时，命中的部件 ID 可能指向错误目标。

保留初始 ID，按原版规则统一重映射。用不同客户端分配序列验收生成、命中、移除、重新追踪。WorldServer 和 Chunk 本就调用 getParts，不能将整个多部件系统判为缺失。

### 3. P1 刷怪上限忽略动态分类

`F/common/extensions/IEntityExtension.java:84` 提供 getClassification，但 `G/mixin/dimensions/SpawningMixin.java` 只调整候选区块和生成预算。R196 SpawnerAnimals 使用 World.countMobs 的 IMob 判断和 countEntities 的类判断。26.4 的 NaturalSpawner.java.patch 调用 getClassification(true)。注册分类与 Java 继承关系不一致时，Mod 无法通过该钩子控制计数。

只改生成统计入口，保留 R196 地上地下分组、持久实体排除与原生类别映射。验收动态切换分类、未注册原版子类、普通类查询不受影响。

### 4. P1 自定义流体运动无法完整接管移动

`F/common/extensions/ILivingEntityExtension.java` 将 moveInFluid 的 true 定义为已完成移动。`G/mixin/LiquidContact.java:14–16` 在 Entity.onEntityUpdate 末端调用 `F/fluids/FluidContact.java:77`，true 仅跳过此处的推力和阻力。EntityLivingBase.onLivingUpdate 后续仍调用 moveEntityWithHeading（偏移 972）。26.4 LivingEntity.java.patch 在移动分支内使用返回值。

分离接触效果与位移，在实际移动入口提供输入，并让成功接管的分支只执行一次移动。验收主动移动、无输入、混合流体和返回 false 回退，检查客户端与服务端位移。

### 5. P1 网络处理失败时断开请求可能丢失

`G/network/PayloadSession.java:333–346,399–424` 的后台处理器异常会调用 Context.disconnect。该方法通过普通 enqueueWork 排队且忽略返回值。后台线程遇到 256 个待处理任务时只得到失败的 Future，关闭和断开回调均不会执行。仅针对后台线程且队列已满的路径。

让终止请求使用独立、幂等的主线程通道。验收队列满时后台失败仍能关闭一次，未执行任务完成取消，正常关服不重复回调。

## 局部行为及查询限制

| 项目 | 证据和影响 | 修复验收 |
| --- | --- | --- |
| P2 浅液体与下潜 | `F/common/extensions/IEntityExtension.java:79` 只比较眼部和身体流体，脚部接触熔岩也可为真。26.4 有可游泳条件。goDownInLiquid 缺少内置调用。R196 ClientPlayer 的潜行下降受 isFlying 限制，属于飞行 | 明确定义可游泳条件，单独决定是否增加下潜操作，保留飞行和骑乘 |
| P2 合成余物 | `G/mixin/events/CraftEvents.java:23–32` 使用局部变量 6。SlotCrafting 在偏移 109 已执行 decrStackSize，120 才查询余物。部分扣减时传入的可能是扣减后的原对象。`R/Recipe.java:10–17` 则直接读查询栈 | 使用扣减前的稳定副本，按数量和组件返回不同余物时，预览与实际一致 |
| P2 原版配方索引 | `R/CraftingRecipe.java:39–44` 用 getItem 构建原料，丢弃子类型。matchesGrid 仍调用原配方。影响 byInput 和 displays，不能据此断言实际能用错误材料合成 | 保留具体子类型和通配语义，分别验收候选查询与真实匹配 |
| P2 熔炼产物检索 | `R/RecipeManager.java:54–59` 只查 displayResult，`R/SmeltingRecipe.java#assemble` 的低温沙子可产砂岩。按砂岩反查会漏掉该熔炼配方 | 支持枚举已知产物并按 ID 去重，覆盖低温和高温 |
| P2 熔炼模拟 | `R/SingleRecipeInput.java` 只有输入和温度。黏土按最多四个计算，原版 TileEntityFurnace.smeltItem 还看输出空间。RECIPES.md 已声明空槽假设 | 提供带炉型、输出和容量的执行预览。仅剩一个空位时只消耗一个黏土 |
| P2 透明排序 | `G/client/model/TerrainFaces.java:52–81` 只对自定义面排序，原版水体由另一批显示列表绘制 | 实机检查水前、水后、穿插和转动视角，再决定是否重建透明批次。尚未确认具体画面瑕疵 |

## 需要针对性验证的边界

- 世界事务。`G/events/WorldChanges.java:121–150` 顶层提交先 detach，随后执行方块实体回调、通知和 effects。任一回调抛异常可阻断后续发布，close 已无法回滚。明确提交后异常策略，优先保证剩余通知完成，避免重复执行已发布的副作用。
- 区块与维度。`G/dimensions/PlayerTravel.java:98–117` 同步载入整个视距方阵，半径 r 最多调用 (2r+1)² 次 loadChunk。需实测冷区块传送耗时。骑乘拒绝是显式策略。未验证异常停服、跨版本存档恢复和异步预取竞争。
- 菜单与运输。核对 HopperTransferMixin、InventoryTransfers、VanillaContainerWrapper 的能力优先、方向、原版回退及根事务提交。ItemAccessResourceHandler 的整组取整与 26.4 同源，不能因 TODO 就判为漏迁移。仍需实测双箱拆分、嵌套事务和提交时邻居重入。
- 网络与配置。检查了 ConfigSync 的登录基线、版本追赶、回执以及 PayloadSession.close 清理。仍需真双端验证登录中重载、断线重连及注册表映射变化。
- 客户端。ModelRefresh.flush 取当前世界后清空全部 pending。单活动世界下可能符合预期，需要切换世界时验证。未做真实 OpenGL、资源重载并发或 GUI 操作测试。
- MITE 机制。FoodEvents 已覆盖营养和饱食变更，CraftingPacks.Variant.result 按实际矩阵计算难度，StackRules 和 CraftingRepair 已接入维修费用。材料等级、工作台耗时、技能和全部特殊维修分支仍需独立逐项核查。

建议先处理订阅表和断开请求，再处理实体 ID、刷怪分类与流体移动，随后统一合成和熔炼查询，最后根据实际画面决定透明渲染改动范围。
