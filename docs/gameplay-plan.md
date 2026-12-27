# 阶段 45 · 游戏事件、附魔、酿造、铁砧与钓鱼

**状态　45A–O 首版已接入 master 工作区。** 以下保留设计目标，具体入口、适配边界与验证记录见文末。 目标是让模组通过公开事件和配方扩展原版玩法。贯穿示例为「钓具养护」　玩家给鱼竿附上「寻宝」，在有鱼的水域额外钓到盐晶，用盐晶酿出养护剂，在铁砧上消耗一瓶修复鱼竿并返还玻璃瓶。所有示例放在 Highway 测试模组，核心不认识任何示例 ID。

## 45A–C · 游戏事件基础

**45A　核对事件和触发点。** 对照本地 NeoForge 26.4.x 与 R196，按触发方法、逻辑端、可改字段、取消后果整理事件表，纳入 [API 清单](../tests/events/api.tsv)。复用已有交互、拾取、容器、掉落、装备和 [战斗事件](combat-plan.md)。通用事件留在 fish-events，依赖注册表、配方和组件的扩展放在 fish-highway。检查 HighwayExports、专服加载和旧订阅者兼容性。

**45B　补玩家行为。** 优先补 LivingEntityUseItemEvent 的 Start、Tick、Stop、Finish，PlayerDestroyItemEvent、ItemTossEvent、PlayerXpEvent 的经验拾取和数值变化。区分主动丢弃、死亡掉落、容器退回，丢弃取消要保留原堆栈。使用完成允许替换剩余物，提前停止不再发完成事件。经验事件使用 MITE 实际经验单位，避免拾取和入账重复修改同一笔奖励。

**45C　补世界行为通知。** 增加 GameEvent 键、来源实体、位置、可选方块状态和 VanillaGameEvent 桥接。首批覆盖方块放置、破坏、容器开关、饮用、抛竿与收竿。服务端成功后分发，取消只阻止后续世界监听器接收通知。限定半径，跳过未加载区块，监听器随区块卸载解绑。R196 没有对应的幽匿生态，本阶段不引入相关方块。需要阻止动作时使用各玩法自己的前置事件。

## 45D–F · 附魔

**45D　统一附魔查询。** 沿用 BuiltInRegistries.ENCHANTMENT、DeferredRegister.Enchantments、effectId 与旧 NBT，保留旧注册入口。扩展 IEnchantmentExtension 和物品栈查询，区分存储等级与 GetEnchantmentLevelEvent 返回的有效等级。单项和批量查询一致，同一栈同一附魔递归查询返回原值。临时加成不得写回存档、附魔书或铁砧产物。

**45E　附魔台候选与费用。** 在 ContainerEnchantment.calcEnchantmentLevelsForSlot 接入 EnchantmentLevelSetEvent，提供书架数、槽位、输入副本与原始报价。用物品适用性、附魔兼容性和原生权重筛选候选。保留 MITE 特殊物品分支和随机数顺序，客户端只展示服务端报价。禁止在 GUI 绘制或同步时重抽。

**45F　附魔提交。** 在 enchantItem 处理 Packet108EnchantItem 时验证窗口、选项、输入、资源与报价。PlayerEnchantItemEvent.Pre 在扣费前允许调整结果或取消，修改后再次检查等级、冲突和费用。取消时保留输入与报价，成功只扣一次并刷新。示例用有效等级影响钓获，用存储等级验证修复后附魔未变。

## 45G–I · 酿造

**45G　酿造配方。** 复用 [阶段 39](recipes-plan.md) 的 RecipeManager、Ingredient 和序列化入口，增加 brewing 配方及构建器。定义单瓶输入、催化材料、输出、耗时和可选材料剩余物。支持物品、标签、药水元数据及组件条件。显式配方优先，同优先级按资源键稳定选择，未命中回退原生 getPotionResult。沿用 POTION 注册表，区分效果 ID 与药水物品的损伤值。

**45H　酿造台与自动化。** TileEntityBrewingStand.canBrew、brewPotions、槽位校验、容器快速移动与漏斗共用匹配逻辑。按瓶独立求结果，一批只消耗一份材料。自定义配方耗时或剩余物冲突时按槽序选首个有效批次，其他瓶不动。保留原生计时与存档，输入变化、重载或读档后复核配方及进度，失效就清除旧进度。同步总时长与剩余时间。

**45I　酿造事件。** PotionBrewEvent.Pre 对整批副本修改或取消，通过校验后统一写槽，再发 Post。取消不消耗、不返瓶，不在每刻反复触发同一被拒批次。PlayerBrewedPotionEvent 仅在玩家真正拿走成品时发出，漏斗取出不冒充玩家。示例用水瓶和盐晶生成单瓶养护剂，验证三瓶同酿与混放。

## 45J–L · 铁砧

**45J　预览。** 在 ContainerRepair.updateRepairOutput 统一处理 AnvilUpdateEvent，提供左右输入副本、名称、玩家、铁砧材质与原生结果。区分沿用、禁止、替换三种结果。允许指定右槽消耗量和剩余物。保留 R196 修理、改名、合并和材料限制，不引入固定的现代等级上限。

**45K　取出。** 在输出槽实际转移前复核窗口、输入指纹、名称、资源和背包空间。AnvilCraftEvent 处理本次制作及铁砧损耗，取消必须发生在移动输出之前。ContainerRepairINNER2.onPickupFromSlot 按已确认方案结算一次，覆盖普通点击与 Shift 快移。沿用原生音效、方块损耗和 fish-fixes 的 FixAnvilStackCrash。

**45L　同步与返还。** 复用 [阶段 41](menus-plan.md) 的同步能力，在输入变化时清除过期预览。养护剂只修复受损鱼竿，保留名称、存储附魔与组件。空瓶优先回空出的材料槽，再入背包，无法容纳时按原生退物路径处理。预览、关闭窗口或取消均不生成空瓶。

## 45M–O · 钓鱼与交付

**45M　抛竿与咬钩。** 复用 [阶段 42](extensions-plan.md) 的物品能力，检查 ItemFishingRod 与 EntityFishHook 对鱼竿、钩材质和持有物的判断。保留 isFishInhabitedWaterBlock、checkForBite、原生鱼饵和 FishingFortune。提供 Fish 专用咬钩条件扩展，允许按 [流体](fluids-plan.md) 键或标签显式开放水域，默认自定义液体不能钓鱼。

**45N　钓获结算。** 在 catchFish 的成功钓获分支保留一次 getFishType 抽取，生成可编辑的 ItemFishedEvent 掉落列表，提供鱼钩、玩家、鱼竿、经验及耐久损耗。发事件时尚未生成物品、经验球或修改统计。取消后仍清理鱼钩，按事件指定值损耗鱼竿，跳过鱼饵、掉落、经验、统计和比赛积分。正常时仅原生有效渔获可按原规则计分，追加盐晶不重复计分。空竿、挂地和拉实体分别走原逻辑。

**45O　示例与验收。** 在 tests/mods/highway 完成示例注册、资源、配方和订阅，补充对外用法与 Fish 差异表。最小验证包括 API 清单与 Mixin 应用、一次服务端示例链路、一次取消及重载检查。手动重点看附魔报价、铁砧快移和收竿表现。未实际跑过的路径单列。

## 实施顺序与边界

先做 A–C 与 D–F，随后 G–I 与 J–L，最后 M–O 串联。各组保留无监听器时的原生路径。服务端负责所有物品和经验变化，事件修改只在当次操作有效。复用已有网络、标签和重载机制。本阶段不迁移整套现代数据驱动附魔、通用战利品表或现代药水组件。文中事件名为拟采用的 API，落地时按 R196 能提供的上下文记录差异。

## 45A–O 首版交付与适配边界

[事件清单](../tests/events/api.tsv) 增加 19 个具体事件。[Mixin 清单](../tests/probes/resources/org/moddedmite/fishloader/smoke/mixins.tsv) 增加 17 个注入类。事件通过 `NeoForge.EVENT_BUS` 订阅，沿用 R196 的玩家、物品栈、实体和容器类型。空槽值为 `null`。

| 入口 | 触发点与修改方式 |
| --- | --- |
| [PlayerActions](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/PlayerActions.java) | 服务端玩家开始使用、逐刻、提前停止与完成。Start、Tick 可调时长，Stop 取消会跳过物品停止动作并清理使用状态，Finish 可替换手中结果。ItemTossEvent 只拦截 dropOneItem。PlayerDestroyItemEvent 提供玩家损坏物品前的快照 |
| PlayerXpEvent | PickupXp 在拾取冷却前可取消并保留经验球。XpChange 修改正数入账，取消入账不返还已拾取的球。负数消费保留原生扣费 |
| [GameEvent](../builtins/fish-highway/src/main/java/net/minecraft/world/level/gameevent/GameEvent.java) | 用 Identifier 创建键，emit 发出通知，listen 返回可关闭的监听句柄。GameEvent(id, radius) 指定传播距离，单参数构造默认 16 格，VanillaGameEvent 可按次调整。阶段 47 在方块破坏通知中保留破坏前状态 |
| IEnchantmentExtension、IItemStackExtension | canApplyAtEnchantingTable 按栈筛选。getEnchantmentLevel、getAllEnchantments 读取事件调整后的等级。原生标签读写及铁砧合并仍使用存储值 |
| EnchantmentLevelSetEvent、PlayerEnchantItemEvent.Pre | 前者改报价，后者可取消或修改实际使用的等级。getEnchantments() 留空沿用原生抽取，填入附魔与等级会替换普通候选。附魔书仍执行原生选取，金苹果和水瓶走特殊分支 |
| PotionBrewEvent.Pre / Post | getInputs() 与 getOutputs() 均为四个槽位的副本，前三格是瓶，末格是材料。Pre 可改输出或取消，取消后输入改变或配方重载才重试。Post 只通知。玩家从标记过的成品槽拿取时发 PlayerBrewedPotionEvent |
| AnvilUpdateEvent、AnvilCraftEvent | 预览事件可重复触发，只修改结果。单件左槽和单件自定义产物支持 setMaterialCost 与 setRemainder。自定义右槽物品覆写 isAnvilIngredient。取出事件可取消或设置铁砧损耗，负数沿用原生值。[阶段 47](gameplay-extensions-plan.md) 已移除额外的经验费用字段和扣费逻辑 |
| FishingBiteEvent、ItemFishedEvent | 前者可按 getFluid().is(tag) 开放自定义流体，可能每刻多次查询。后者允许改掉落列表、经验和耐久损耗。取消或清空掉落时不消耗鱼饵，仍收钩并按 rodDamage 损耗。FISHING_ROD_CAST 控制持竿资格，普通物品仍需自行实现抛竿动作 |

### 示例与验证

- [HighwayMod](../tests/mods/highway/HighwayMod.java) 注册 `example:treasure`、盐晶与养护剂。物品沿用示例模组的共享贴图。通过 `CraftingPacks.enable(modId)` 启用模组配方目录后，参考 [rod_tonic.json](../tests/mods/highway/data/example/recipe/rod_tonic.json) 定义 `fish:brewing`。水瓶的 subtype 为 0，耗时 200 刻。同批催化材料只减一份。若配方指定 remainder，材料槽只能放一份，避免覆盖余料。
- [BrewingRecipe](../builtins/fish-highway/src/main/java/net/minecraft/world/item/crafting/BrewingRecipe.java) 提供 of 工厂、完整构造器和序列化器。多配方按资源键排序。原版窗口进度折算为 400 刻刻度，阶段 47 增加实际刻数和子类型提示，组件条件以服务端判定为准。重载后重新核对配方与批次。
- `checkEventApi`、`MixinTest.appliesBuiltinMixins`、`registryServerData` 通过。[EventProbe](../tests/mods/highway/EventProbe.java) 用合成钓获和铁砧事件串联示例配方，检查修复结果、原栈、附魔和空瓶。
- [DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 在临时服务端用独立的短配方检查取消、两瓶同酿、铁砧普通点击取消后再提交、收竿取消与鱼钩清理。钓鱼通过设置可收竿状态触发。尚未手动验证真实远程 GUI、Shift 快移、自然咬钩、比赛积分或跨重启的成品领取。
