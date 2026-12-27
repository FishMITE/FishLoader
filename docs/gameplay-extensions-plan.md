# 阶段 47 · 补齐游戏事件、附魔、酿造、铁砧与钓鱼

**状态　47A–O 已接入 master 工作区，跳过阶段 46。** 直接承接[阶段 45 首版](gameplay-plan.md)，沿用现有注册表、事件总线和存档。目标是让模组能区分「准备执行」「成功生效」和「玩家领取」，并让同一操作在普通点击、快移、自动化和读档后保持一致。

## 已有能力与本轮验收重点

| 范围 | 45 已接入 | 47 要回答的问题 |
| --- | --- | --- |
| 游戏事件 | 物品使用、抛物、经验拾取、世界通知 | 效果被拒绝或自然到期时怎么区分？方块破坏后还能读到原状态吗？ |
| 附魔 | 有效等级、附魔台报价、替换候选 | 能否只提高这次挖矿的时运？模组何时能读到附魔书的实际结果？ |
| 酿造 | `fish:brewing`、整批 Pre/Post、成品领取标记 | 换配方、读档、漏斗取走再补瓶时，进度与领取记录是否仍对应原物品？ |
| 铁砧 | 预览、取出前检查、材料和空瓶返还 | 材料用量与铁砧损耗是否正确？快移失败能否保证零消耗？ |
| 钓鱼 | 持竿能力、水域判定、可改钓获 | 自定义竿如何复用抛收竿？追加奖励、替换和取消怎样影响比赛？ |

## 47A–C · 游戏事件与世界通知

**47A　补物品与经验事件。** 在 `EntityItem` 通过原生寿命和比赛规则检查、即将因超时消失时发 `ItemExpireEvent`。允许通过 `addExtraLife` 延寿，拾取、合并、受损销毁不触发。在 `EntityLivingBase.onDeathUpdate` 通过掉落条件后、拆分经验球前发一次 `LivingExperienceDropEvent`。可取消或改非负总量，保留原生经验球归属。与 45 的拾取和正数入账分别计次。

**47B　补拉弓与放箭。** 在 `ItemBow.onItemRightClick` 和 `onPlayerStoppedUsing` 接入 `ArrowNockEvent`、`ArrowLooseEvent`。提供弓、弹药状态和实际蓄力刻数。搭箭判定先于通用 Start，若 Start 拒绝则清理已设置的 `nocked_arrow` 并纠正同步。通用 Stop 被取消时跳过 Loose。放箭被拦截时不生成箭、不扣弹药和耐久，按 R196 清理拉弓状态。保留 MITE 箭材质和原生威力计算。

**47C　完善 GameEvent。** 给 [HarvestEvents](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/HarvestEvents.java) 增加本次调用范围内的原方块快照，仅在破坏成功后携带原状态通知。补进食、箭成功射出、实体受伤和死亡通知。沿用 `GameEvent.CAST` 已使用的 `minecraft:projectile_shoot` 键，避免重复发射通知。容器能定位方块时使用方块坐标，否则回退玩家位置。世界卸载清理监听，取消 `VanillaGameEvent` 只阻止传播。

## 47D–F · 附魔结算与掉落

**47D　按掉落场景调整等级。** 接入 `EnchantedBlockLootEvent` 与 `EnchantedEntityLootEvent`。分别跟踪 `BlockBreakInfo.getHarvesterFortune()` 和生物掉落中通过伤害来源或攻击者读取抢夺的路径。先取得 45 的有效等级，再按方块、工具、死者或伤害来源调整本次掉落使用的等级。同一查询经过多个辅助方法仅调整一次。装备掉率另算，禁止写回工具、附魔书和铁砧输入。

**47E　附魔事件。** 取消和候选替换迁到 `PlayerEnchantItemEvent.Pre`。成功后派发一次 `PlayerEnchantedItemEvent`，父类 `PlayerEnchantItemEvent` 也收到通知。最终附魔从成品或书的存储标签读取，水瓶与金苹果保留特殊转换。

**47F　报价与扣费。** 用 EnchantmentLevelSetEvent 调整展示价格。Pre 修改的等级交还 R196 当次校验与扣费，无二次确认。

## 47G–I · 酿造、药效与自动化

**47G　补药效生命周期。** 围绕 `EntityLivingBase.addPotionEffect`、`removePotionEffect`、`clearActivePotions` 和 `updatePotionEffects` 补 `MobEffectEvent.Applicable / Added / Remove / Expired`。适用性支持默认、允许、拒绝。新增和合并提供前后快照，主动清除与自然过期分开处理。取消过期时明确延续时长，避免零时长效果每刻重复通知。原生无法追踪来源时允许为空。读档和客户端同步不重复发事件。

**47H　补配方生成和批次恢复。** 基于 [BrewingRecipe](../builtins/fish-highway/src/main/java/net/minecraft/world/item/crafting/BrewingRecipe.java) 现有 Codec 增加数据生成构建器，兼容 45 的 JSON。让 `BrewingBatch` 保存各瓶命中的配方键、输入快照、产物、材料余物和总时长。读档或重载时用当前配方重新计算，内容一致才沿用剩余时间。旧档缺少批次记录时保留有效的原版进度，自定义批次重新计时。取消的批次等输入变化或配方重载后再尝试。

**47I　同步与领取。** 保留 400 刻进度条换算，同时同步实际总时长与剩余刻数。客户端提示覆盖可表达的物品和子类型，复杂组件条件由服务端复核。给成品槽的领取标记关联实际产物，统一处理普通点击、快移、漏斗、替换、清空及 NBT 恢复。玩家成功拿到时只发一次 `PlayerBrewedPotionEvent`，漏斗取走清标记，补入相同物品也不能补领。三瓶混酿只消耗一份材料，冲突瓶留在原槽。

## 47J–L · 铁砧预览、取出与同步

**47J　按 R196 核对材料用量与铁砧损耗。** 原生铁砧不扣经验。`getRepairCost` 参与修复材料用量计算，`stackSizeToBeUsedInRepair` 指示右槽消耗，`TileEntityAnvil.addDamage` 处理砧体损耗。保留材质、技能和修理失败条件，核对修理、改名、合并和附魔书各自的输入与输出。预览失效时同步清空结果，不添加经验费用界面。已删除阶段 45 引入的 `getXpCost`、`setXpCost` 及构造器中的经验参数，调用方需移除对应调用。

**47K　取出。** 在普通点击、数字键交换、丢弃或快移前执行可取消的 Pre，快移在 transferStackInSlot 检查。原生容器决定实际移动，完成后才发 Post。

**47L　区分取出前后。** 保留 45 的 `AnvilCraftEvent` 构造器和可取消语义。让 `AnvilCraftEvent.Pre` 继承旧事件，父类监听器只收到一次前置事件。`Post` 使用独立的不可取消类型，在原生或自定义操作完成后提供取出物、材料消耗量、返还物和铁砧损耗。空瓶优先回材料槽，其次背包，最后按原版退物。取消、背包满且无法移入产物、预览或关窗都不触发 Post。

## 47M–O · 钓鱼与示例交付

**47M　复用抛竿和收竿。** 为具备 `FISHING_ROD_CAST` 的物品提供公共操作入口，原版鱼竿和示例自定义竿共用持竿资格、钩材质、生成、收回和耐久逻辑。生成失败时恢复玩家的鱼钩引用。沿用 `FishingBiteEvent` 做水域查询，提供独立的一次性咬钩通知，限于从不可收获进入可收获的时刻。普通查询不消耗鱼饵，也不额外抽随机数。

**47N　明确钓获结算。** 保留 `ItemFishedEvent` 可编辑列表，补上游 `damageRodBy` 的设置语义。记录本次原生渔获，按物品、子类型和必要组件判定是否保留，不能只比较物品 ID。原生抽取一次，清理鱼钩和收竿通知各一次。下表约定服务端结果。

| 收竿结果 | 物品、经验与鱼饵 | 统计与比赛 |
| --- | --- | --- |
| 原渔获保留，可追加盐晶 | 发最终列表和指定经验，按原规则扣一次饵 | 未修改时沿用 R196，修改后仅成功生成的原渔获计一次 |
| 全部替换为模组奖励 | 发替换物和指定经验，成功后按原规则扣一次饵 | 不计原生渔获 |
| 取消、空列表或修改后全部生成失败 | 不发经验，不扣饵，仍按确认的损耗收竿 | 不计分 |
| 空竿、挂地、拉实体 | 走 R196 对应分支，不发物品钓获事件 | 保留原逻辑 |

**47O　交付与轻量验收。** 复用 [HighwayMod](../tests/mods/highway/HighwayMod.java) 的寻宝鱼竿、盐晶和养护剂，加入可直接抛竿的自定义竿。通过真实操作串起附魔、钓获、酿造、铁砧快移和空瓶返还。更新[事件清单](../tests/events/api.tsv)、[注入清单](../tests/probes/resources/org/moddedmite/fishloader/smoke/mixins.tsv) 与 45/47 差异说明。运行一次 API 和 Mixin 检查，复用 [DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 重点检查读档领取、快移失败与成功、钓获替换与取消。远程界面、自然咬钩和比赛只记录实际验证结果，不以强制可收竿状态代替自然咬钩。

## 实施边界

按 A–C、D–F、G–I、J–L、M–O 推进。通用事件放在 `fish-events`，依赖注册表、物品扩展、配方和菜单的逻辑放在 `fish-highway`。客户端界面单独加载。以本地 NeoForge 26.4.x 的事件语义为参考，保留 R196 的静态附魔与药效 ID、物品 NBT、经验点和比赛规则。暂不扩展通用战利品表、整套数据驱动附魔或 R196 没有的工作站。

## 47A–O 实施记录

在阶段 45 的基础上新增 14 个具体事件、8 个 Mixin。通用事件订阅 `NeoForge.EVENT_BUS`。新增和变更的签名见[事件清单](../tests/events/api.tsv)。

- **物品与效果**　`ItemExpireEvent.addExtraLife` 按刻延寿。取消过期只阻止本次移除，未用 `setExtension` 续期时下一刻可能再次触发。主动移除、自然过期与读档分开处理。
- **附魔**　`PlayerEnchantedItemEvent.getEnchantments()` 从成品或附魔书的存储标签读取等级。时运作用于 `getHarvesterFortune`，抢夺仅在 `dropFewItems` 内按当前伤害来源查询。事件回调再次查询时返回原值。
- **酿造**　[BrewingRecipeBuilder](../builtins/fish-datagen/src/main/java/net/minecraft/data/recipes/BrewingRecipeBuilder.java) 支持物品、标签、备选物品和子类型。复杂条件沿用手写配方。原版酿造中途补瓶时沿用原生进度判断。成品和进行中的批次分别写入 NBT。自定义配方键、输入、结果或时长变化会使旧进度失效。
- **铁砧**　[AnvilUpdateEvent](../builtins/fish-highway/src/main/java/net/neoforged/neoforge/event/AnvilUpdateEvent.java) 仅指定结果、右槽用量与返还物。旧 `AnvilCraftEvent` 订阅者收到 Pre，成功后另发 Post。保留 R196 的取出方式。自定义结果沿用原生修理判定与砧体损耗，非原生修理可在 Pre 显式设置损耗。
- **钓鱼**　示例 `example:river_rod` 在 `onItemRightClick` 调用 `useFishingRod`，复用 R196 铁鱼竿的操作逻辑，实际持有物决定钩材质和耐久。水域查询用 `FishingBiteEvent`，咬钩通知用 `FishingHookBiteEvent`。

### 验证范围

`checkEventApi`、双端 Mixin 应用和 `registryServerData` 通过。[EventProbe](../tests/mods/highway/EventProbe.java) 以自定义竿和合成事件验证附魔、盐晶、真实酿造配方、修复与返瓶。[DimensionLive](../tests/probes/java/smoke/DimensionLive.java) 在临时服创建与重开存档两轮通过，覆盖剩余一刻的批次 NBT 恢复、成品读取后快移、模拟自动取走后补瓶、铁砧取消和普通取出、满背包拒绝、Shift 快移与经验不变，以及强制可收竿时的取消和替换。

尚未用真实远程客户端走完整示例，未手动验证自然咬钩、比赛计分、实物漏斗或跨进程保留同一酿造台。批次与领取测试使用同一进程内的 NBT 写入和读取。
