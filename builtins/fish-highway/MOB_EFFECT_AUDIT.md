# 状态效果与药水

## ME1–ME9 使用方式

`Registries.MOB_EFFECT` 的注册值是 `net.minecraft.world.effect.MobEffect`。通过普通 DeferredRegister 注册，不再传入数字 ID。内置的 25 个 Holder 在 MobEffects 中，MobEffectIds 还列出上游尚未实现的键。只有已注册的 Holder 可以构造实例。

```java
var effects = DeferredRegister.create(Registries.MOB_EFFECT, "example");
var focus = effects.register("focus", () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0x559933) {
    @Override public boolean shouldApplyEffectTickThisTick(int ticks, int amplifier) {
        return ticks % 20 == 0;
    }

    @Override public boolean applyEffectTick(WorldServer world, EntityLivingBase mob, int amplifier) {
        // 在服务端执行。返回 false 会结束效果。
        return true;
    }
});
effects.register(modBus);
```

注册完成后，在服务端使用 `((ILivingEntityExtension) living).addEffect(new MobEffectInstance(focus, 200), source)`。同一实例会随实体计时，给多个实体施加时分别构造。普通施加允许合并，forceAddEffect 允许权威状态替换。removeEffectNoUpdate 只从容器取出实例，不撤销属性，常规移除请用 removeEffect。

- **ME1** 将 R196 内置槽位 1–23 绑定到现代名称。旧档中的三个 mite 键仅作为读取别名。模组使用剩余宿主槽位，当前上限仍为 255。
- **ME2** 使用 MobEffectInstance 的递归 Details、CODEC、STREAM_CODEC、隐藏链和无限时长。实例直接继承 R196 PotionEffect，时长与等级使用原生字段。新写入的实体 ActiveEffects 使用具名实例 NBT，保存隐藏层和可见性。旧数字 1–23 可读。旧数字模组效果没有可信映射时会报错，不按当前顺序猜测。不要用旧版程序回写新档。
- **ME3** EntityLivingBase 中保留一份活动效果。服务端处理适用性、来源、合并、回退和过期，客户端只递减、回退与混合。Added 在合并前派发。Expired 使用可变实例和取消语义，旧 setExtension 已移除。客户端对原生包按无符号读取效果编号与等级，使用强制替换，避免保留过期强度。
- **ME4** 通过 `Holder<Attribute>` 和 Identifier 创建属性修改器，运算类型复用 ItemAttributeModifiers.Operation。宿主属性仍用 UUID。原生效果保留 R196 的属性、抗毒、伤害与饱和逻辑。伤害回调以实际损失生命为准，离开世界回调无现代 RemovalReason。喷溅瞬时效果同时接收投射物和投掷者。批量清除逐项询问 Remove。

### 其他调用方

`/effect give` 和 `/effect clear` 使用 MOB_EFFECT，支持具名效果和 infinite。hideParticles 控制可见性，不改变 ambient。客户端通过 RegisterClientExtensionsEvent.registerMobEffect 接收 MobEffect 或 Holder，绘制回调接收 MobEffectInstance。切换这些签名后，使用旧 Potion 或 PotionEffect 参数的模组需要重新编译。

### ME5 同步与存档

Fish Highway 握手协议为 **21**，客户端和服务端须一起升级。握手核对效果槽位与药水定义。Packet41 在宿主网络层承载 ClientboundUpdateMobEffectPacket。实体编号、注册槽位、等级、时长均用 VarInt，标志位依次为 ambient、visible、showIcon、blend。首次施加开始混合，登录、维度切换、初次跟踪和后续刷新使用当前层快照。Packet42 用 VarInt 传递实体和效果编号。隐藏链仅写入完整实例存档，不随实体更新包发送。

旧版数字模组效果不可凭当前槽位还原。迁移前备份世界，并在原环境记录原始槽位映射。数字 1–23 仍对应原生效果。新物品投影通过注册名识别药水和自定义效果。

### ME6–ME7 药水与酿造

`Potion(String name, MobEffectInstance... effects)` 定义基础效果。Potions 提供 41 个具名药水。PotionContents 保持本项目的 component 包路径，使用 `withPotion`、`withEffectAdded`、`forEachEffect` 和 `applyToLivingEntity`。自定义效果直接使用 MobEffectInstance。饮用和喷溅沿用 R196 物品和命中流程。旧瓶子、喷溅位与未命名中间态由 NativePotions 和宿主物品子类型处理。新增药水没有原生数字公式时需通过数据配方酿造。

`minecraft:brewing` 使用 PotionIngredient 作为 input 和 reagent，output 使用 ItemStackTemplate。下面示例把水瓶和木棍酿成缓降药水，仅演示格式。

```json
{
  "type": "minecraft:brewing",
  "input": {"item": "minecraft:potion", "potion_contents": {"potions": "minecraft:water"}},
  "reagent": {"item": "minecraft:stick"},
  "output": {"id": "minecraft:potion", "components": {"minecraft:potion_contents": "minecraft:slow_falling"}}
}
```

Datagen 使用 `BrewingRecipeBuilder.brewingMix(Item.potion, Potions.WATER, Item.stick, Potions.SLOW_FALLING).save(output)`。容器转换用 `brewingContainerTransform`。没有配方解锁。旧 fish:brewing 的 subtype、time、remainder 不再接受。宿主按 400 tick 处理一批，最多三瓶，共用一份原料。余物来自原料自身的 crafting remainder。菜单仅同步候选物品，服务端核对完整谓词。

### ME8 显示与数据生成

visible 控制实体粒子和调色参与，showIcon 控制 HUD 与背包图标。客户端扩展仍可分别控制背包条目和 HUD 显示。原生效果使用 R196 图集，缺少原生图标的效果可通过扩展绘制，未引入现代图集。LanguageProvider 支持 addEffect 和 add(MobEffect, String)。PotionsPredicate 同时检查基础和附加效果。

### ME9 宿主边界

已注册 26.4 的 41 个效果中的 25 个，包含 R196 的 23 个和飘浮、缓降。新增两项接入空气运动和摔落距离，保留宿主水中、梯子与其他移动分支。41 个已注册药水包含神龟、跳跃、水肺和缓降的对应变体。PotionIds 与 MobEffectIds 是完整键目录，实际可用性以注册表为准。

| 暂未注册的效果 | 缺少或尚未接入的能力 |
| --- | --- |
| glowing、darkness | 实体轮廓渲染与现代暗度混合 |
| luck、unluck | 幸运属性及其掉落运算 |
| conduit_power、dolphins_grace、breath_of_the_nautilus | 水下视野、呼吸、挖掘和游泳，与坐骑相关的状态 |
| bad_omen、raid_omen、hero_of_the_village、trial_omen | 袭击、村庄奖励、试炼状态转换 |
| wind_charged、weaving、oozing、infested | 风弹、结网、死亡分裂及受伤生成的完整规则，含生成条件与游戏规则 |
| freezing | 实体冻结计数、免疫与伤害流程 |

未注册的 7 个药水为 luck、wind_charged、weaving、oozing、infested、freezing 和 long_freezing。没有为这些键注册空行为。

示例与验证见 [MobEffectHostTest](src/worldgenHost/java/example/MobEffectHostTest.java) 和 [LiveClient](src/worldgenHost/java/example/LiveClient.java)。

## ME0 审计基线（以下为迁移前记录）

以下记录为迁移前状态，当前行为见上文。

基线为 FishLoader `198ddf3a`、R196 fish3 映射宿主和本地 NeoForge 26.4 的 patched 源码。ME0 仅记录现状、风险和迁移边界。以下“效果”指实体上的状态，“药水”指瓶内的基础配方。R196 的 `net.minecraft.Potion` 表示前者，26.4 的 `world.item.alchemy.Potion` 表示后者。

**优先处理实体效果的标识、存档和同步。** 现有组件能表达的状态多于实体能保留的状态。直接增加药水配方或扩大数组都会把这个差距带给更多调用方。

## 证据与范围

- 从已有 `build/smoke/highway/server-main/debug/registries/{mob_effect,potion}.json` 去除示例模组，与 26.4 的 `world/effect/MobEffectIds.java`、`world/item/alchemy/PotionIds.java` 比较完整注册名。该报告是已有启动产物，未重跑客户端。
- 扫描 R196 jar 中的类常量引用，使用 `javap -p -c` 核对关键方法。下文的宿主类名可直接用于映射后的 jar。Fish Highway 路径中 [game](src/main/java/org/moddedmite/fishloader/builtin/highway/game) 指注册、事件、物品与网络接入目录。
- 用临时 Java 探针直接调用 R196 的效果构造、复制、NBT 和 41/42 号包读写。未启动已注入的双端游戏，没有用旧世界做迁移试验。下文区分了探针结果和静态推断。

| 表 | R196 已绑定 | 26.4 定义 | 完整同名 | 目前承载类型 |
| --- | ---: | ---: | ---: | --- |
| minecraft:mob_effect | 23 | 41 | 20 | 原生 Potion，对象必须和数组槽位一致 |
| minecraft:potion | 30 | 48 | 30 | alchemy.Potion(int formula)，底层为旧版酿造值 |

[VanillaEffectBindings](src/main/java/org/moddedmite/fishloader/builtin/highway/game/registry/VanillaEffectBindings.java) 将前 20 项映射到 minecraft。21、22、23 对应的 health_boost、absorption、saturation 已有行为，命名空间为 mite。另缺 18 个效果。基础药水及变体合计缺 18 项，例如已有跳跃提升和水下呼吸效果，却没有 leaping 和 water_breathing 基础药水。名称相同也不能证明持续时间、强度或行为相同。

## P0 可复现的传输损失

构造 `new PotionEffect(id, 40000, id, true)`，以同一数值同时测试 ID 和 amplifier。用 `writeCustomPotionEffectToNBT` 和 `readCustomPotionEffectFromNBT` 往返，再将两个包依次写入 DataOutputStream，使用空构造包从 DataInputStream 读回。此探针不要求对应槽位已经注册。

| 输入 ID 和 amplifier | 实体 NBT 读回两值 | Packet41 两值 | Packet41 时长 | Packet42 ID |
| ---: | --- | --- | ---: | ---: |
| 127 | 127 / 127 | 127 / 127 | 32767 | 127 |
| 128 | -128 / -128 | -128 / -128 | 32767 | -128 |
| 255 | -1 / -1 | -1 / -1 | 32767 | -1 |

三组的 `new PotionEffect(original).getIsAmbient()` 均为 false。NBT 的时长字段为 int。Packet41 在构造时把超长效果标成 32767，客户端通过 isDurationMax 标识，无法还原原值。此处损失的是客户端信息，服务端原始时间仍在。

- fish-mite 的 PotionMixin 把数组从 32 扩到 256。Highway.registerMobEffect 和 LegacyEffectSlots 从 24 分配。按连续分配计算，第 105 个新增效果就进入 128。即使只用原生效果，附魔 ApplyMobEffect 和组件也允许 amplifier 达到 255。
- NetClientHandler.handleEntityEffect 和 handleRemoveEntityEffect 直接把 byte 提升为 int。实体读档也把有符号值直接作为 activePotionsMap 的键。负数继续传给 PotionEffect.onUpdate 的数组索引可能导致越界。此风险由字节码推断，未复现游戏崩溃。
- 物品路径有区别。SpecialItems 读取 CustomPotionEffects 的 Id 时做了无符号转换。修正物品读取无法覆盖实体 ActiveEffects、客户端添加和移除。

## P0 存档身份与改名

[RegistrySnapshot](src/main/java/org/moddedmite/fishloader/builtin/highway/game/serialization/RegistrySnapshot.java) 保存排序后的效果名称列表，用于检测缺项。EntityLivingBase.writeEntityToNBT 将 ActiveEffects 写成数字 Id、Amplifier、Duration、Ambient，读取时直接放入 map，绕过 addPotionEffect。若两个模组改变注册顺序，名称集合可完全一致，旧槽位却可能指向另一效果。仅凭此快照无法重建旧 ID 映射。RegistryLayout 对联机双方校验固定 ID 和药水公式，不能恢复历史映射。

**迁移前置条件**。新存档使用注册键和实例详情。旧世界中 1–23 可按已核实的宿主槽位解释。改动三个 mite 名称前必须同时处理世界缺项检查和物品、实体引用，否则预检可能先拒绝世界。模组槽位需要可信的旧映射。缺少映射时应报告无法确定的对象并阻止错误改写，不能按字母序或当前加载顺序猜测。是否提供一次性旧档转换需在切换写入格式前决定。这里不要求保留旧模组 API。

## 运行时调用与必须保留的行为

| 路径 | R196 与 Highway 现状 | 迁移检查点 |
| --- | --- | --- |
| 注册 | BuiltInRegistries.MOB_EFFECT、DeferredRegister.MobEffects、Highway、LegacyEffectSlots、RegistryReport 共同依赖原生对象和槽位 | 注册表泛型、工厂、冻结、报告、RegistryLayout、HighwayExports 及测试模组同批检查 |
| 施加 | 食物、金苹果、药水、信标、箭、蜘蛛、女巫、僵尸、凋灵、玩家等调用 addPotionEffect。组件 ConsumeEffect、ItemUse 和附魔 EntityEffects.ApplyMobEffect 也进入此处 | 在统一入口处理适用性和来源。保留宿主对 regeneration、poison、wither 的 isEntityBiologicallyAlive 判定。服务端中毒按 1 − getResistanceToPoison() 缩放一次 |
| 合并与计时 | EntityLivingBase 按 ID 查找，PotionEffect.combine 强覆盖弱，同级可续时。onUpdate 按 isReady、performEffect 和减时执行。剩余时间每 600 tick 调用 onChangedPotionEffect(false) | 26.4 的 update、tickServer、tickClient 分离。隐藏实例同步递减，恢复时不得重新施加抗性。无限时长使用 -1，按实体 tick 计周期 |
| 属性及战斗 | onNewPotionEffect、onChangedPotionEffect(true)、onFinishedPotionEffect 负责属性增删。客户端移除另受 MITEConstant.sync_client_potion_attribute_modifiers_with_server 控制 | 合并、恢复和加载不能重复叠属性。保留生命提升、伤害吸收、抗性防御、摔落与跳跃、HighwayConstructors 接入的 MealValues 饱和结算 |
| 清除 | WorldServer、ItemBowl、ItemBucketMilk、ItemBottleOfDisenchanting 引用 clearActivePotions。僵尸也会单独移除。EffectLifecycle 将服务端批量清除拆为逐项移除 | 允许逐项取消。自然过期和主动移除分别处理。检查批量移除期间回调修改集合的情况 |
| 同步 | ServerPlayer 的新增、更新、结束回调向本人发包。ServerConfigurationManager 在登录、换维度重发。EntityTrackerEntry 对新跟踪者发初始效果 | 同时覆盖本人和观察者。初次跟踪不能证明后续增删也已广播。核对颜色、粒子、隐身等实体追踪数据，避免重复发送 |
| 查询 | activePotionsMap 字段仅在 EntityLivingBase 中直接引用。getActivePotionEffects 返回 map.values()，另有按整数和原生 Potion 查询的路径 | 只保留一份活动状态。审查旧调用对实时集合和可变实例的依赖，不能将两套可写容器定期互拷 |
| 客户端 | InventoryEffectRenderer、CreativeEffectsMixin、EquipmentOverlay 和 IClientMobEffectExtensions 依赖原生实例。HUD 只处理注册了扩展的效果 | 分别核对背包、HUD、粒子、图标和提示。保留夜视、失明、隐身等实体渲染查询 |

### 事件时序

[EffectLifecycle](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/events/EffectLifecycle.java) 当前只在服务端派发这四类事件。对照 26.4 的 LivingEntity、CommonHooks 和 MobEffectEvent，有以下差异。

- Applicable 当前通过 isPotionApplicable 重定向，事件拿到原生实例副本，没有来源。26.4 会传递可空的 source。
- Added 当前在调用后比较新旧值，变化才发。26.4 在允许施加后、放入或合并前派发，传入旧实例和新请求。较弱请求未改变当前强度也可能触发。onEffectAdded 和 onEffectStarted 需要分别处理。
- Remove 当前只在有活动实例时发。26.4 允许按 Holder 请求移除，事件可有类型而无实例。批量清除逐项询问后再移除获准项。
- Expired 当前可取消并用 setExtension 续时。仅取消且未设时长时会留下零时长实例，下一 tick 可再次触发。26.4 事件没有该扩展方法。迁移时按上游实例与取消语义处理，移除旧重定向，避免重复派发。

### 物品、酿造与数据

- 旧 StatusEffect 接受 show_particles、show_icon，create 时丢弃两者并将 -1 改成 Integer.MAX_VALUE。of 固定回填两个 true。MobEffectsPredicate 解码 visible 后未参与实体匹配。事件副本还会丢失 ambient。
- PotionContents.effects 将基础公式交给 PotionHelper，再追加自定义效果。ItemPotion 已在原生结束使用时施加，ItemUse 跳过该分支，对其他消耗品另行应用内容和消费效果。EntityPotion.onImpact 另有瞬时效果及距离衰减路径。验证饮用和喷溅各只结算一次。
- Potion.fromNative 处理 0x4000 喷溅位和未命名中间态。SplashPotion 通过 DataWatcher 8 发布单瓶副本，并用事件 2002 携带自定义颜色与瞬时标志。保留旧瓶投射方式和中间态读取边界，避免把数字公式暴露给新效果定义。
- BrewStand 和 BrewingBatch 处理三瓶批次、原生模拟、配方重载、催化剂余物、取消和领取事件。现有 BrewingRecipe 的 resultSubtype 不能表达任意输出组件。迁移输出时必须同时处理 ItemStackTemplate 和配方同步。

## 对齐 26.4 的顺序与验收条件

本地参照目录为 `projects/neoforge/src/main/java/net/minecraft` 和 `src/main/java/net/neoforged/neoforge`。本版本没有找到 EffectCure 或 PotionBrewing。清除走 world/item/consume_effects 下的 ClearAllStatusEffectsConsumeEffect、RemoveStatusEffectsConsumeEffect 和实体移除事件。酿造使用 world/item/crafting 下的 BrewingRecipe、BrewingInput、PotionIngredient。

| 阶段 | 工作与通过条件 |
| --- | --- |
| ME1 | 对照 world/effect 的 MobEffect、MobEffectCategory、MobEffectIds、MobEffects。明确宿主 23 项对象与 Holder 的唯一对应，先验证冻结和注册引用。交换两个模组的注册顺序，确认具名效果仍能正确解析，无法确认映射的旧档不会被静默改写。三个改名与存档预检一同切换 |
| ME2 | MobEffectInstance、Details、CODEC 和 STREAM_CODEC。覆盖无限、ambient、粒子、图标和递归 hidden_effect。120 秒速度 I 被 10 秒速度 II 覆盖后应恢复 110 秒 |
| ME3 | 接入实体单一容器、来源、事件、服务端与客户端 tick。验证拒绝施加、弱效果、过期取消、批量清除和中毒缩时 |
| ME4 | 属性、瞬时效果、受伤与移除回调、消费清除。验证等级切换、吸收上限、饱和与奶桶，属性无残留 |
| ME5 | 完成具名存档和同步切换。按 ClientboundUpdateMobEffectPacket 使用 Holder、VarInt 等级和时长、ambient/visible/showIcon/blend 标志。更新包仅发当前层，完整实例存档保留隐藏链。覆盖 127、128、255、40000 tick、-1、重登、换维度、开始跟踪和移除 |
| ME6 | Potion、PotionIds、Potions、PotionContents 改用效果实例集合，验证多效果基础药水、旧瓶、物品复制和附魔施加 |
| ME7 | 对齐 BrewingRecipe 的 input、reagent、output 与 BrewingRecipeBuilder，检查饮用、喷溅、三瓶酿造、重载和余物 |
| ME8 | 客户端显示、粒子、语言、谓词、Datagen。测试 visible=false、隐藏图标和自定义客户端扩展独立生效 |
| ME9 | 按宿主能力逐项评估缺失效果与药水。缺少袭击、试炼等前置系统的项目明确列为未支持，不注册空行为占位 |

**发布边界**。ME1 就要确定身份映射和旧档策略。ME5 的存档及协议验证通过前，不对外开放新的高编号范围，也不单独发布改变注册键或实体写盘格式的中间版本。若 R196 的原生数组、属性或网络调用无法通过有限的宿主接入完成，先列出具体阻塞，再决定范围。
