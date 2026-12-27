# 阶段 43 · 生物属性、伤害类型、装备与战斗扩展

**状态　43A–O 已接入 master 工作区。** 首版用[阶段 42](extensions-plan.md) 的双模式工具演示耐腐蚀属性。玩家主手持有维护模式的工具时获得 2 点抗性，切回剪切模式或换走工具后恢复原值。测试模组发起一次 6 点腐蚀伤害，监听器把进入原生防御计算的伤害降到 4 点。普通近战不受影响。数据包移除腐蚀标签成员后，下一击恢复 6 点，工具无需重新装备。

这里的 6 和 4 都是防御前的数值。实际扣血以 `LivingDamageEvent.Post.getHealthDamage()` 为准。耐腐蚀公式属于示例模组，加载器只提供注册、计算、查询和事件入口。

## 沿用哪些机制

| 模组要做的事 | 阶段 43 入口 | R196 继续负责 |
| --- | --- | --- |
| 声明属性并指定哪些生物拥有它 | `Registries.ATTRIBUTE`、属性创建与修改事件 | `AttributeInstance`、上下限、运算、存档和 `Packet44UpdateAttributes` |
| 让装备按槽位和栈状态提供加成 | `EquipmentSlot`、`ItemAttributeModifiers`、装备变更事件 | 五槽比较、物品同步、旧 NBT 和工具攻击力 |
| 增加伤害种类，识别原版与 MITE 伤害 | `Registries.DAMAGE_TYPE`、类型键、标签、`DamageSources` | `DamageSource` 保存来源，`Damage` 保存本次攻击的可变数据 |
| 改暴击、格挡、护甲磨损或最终扣血 | `CriticalHitEvent`、格挡与磨损事件、`DamageContainer` | 技能、材质、穿刺、保护、吸收、死亡及掉落 |

参照本地 NeoForge 26.4.x 的 `EntityAttributeCreationEvent`、`EntityAttributeModificationEvent`、`ItemAttributeModifierEvent` 和 `common.damagesource.DamageContainer`。注册与游戏类型放在 `fish-highway`，在 `fish-events` 原有攻击和受伤入口上补战斗事件。对外保留 R196 的 `net.minecraft.Attribute`、`AttributeModifier`、`DamageSource` 和 `EntityDamageResult`。旧模组无需迁移即可继续使用。

沿用 [HighwayConstructors](../src/main/java/org/moddedmite/fishloader/builtin/HighwayConstructors.java) 的开发包与运行时转换，为 `EntityLivingBase` 和 `DamageSource` 补接口。物品与栈方法加入阶段 42 的现有接口。涉及游戏类型的公共类随 [HighwayExports](../src/main/java/org/moddedmite/fishloader/builtin/HighwayExports.java) 在 Knot 加载。伤害事件对外继续接收原生来源，避免事件模块依赖注册表的初始化顺序。

## 43A–C · 属性注册、实体默认值与同步

**43A　属性表。** 在 [Registries](../builtins/fish-highway/src/main/java/net/minecraft/core/registries/Registries.java) 和 `BuiltInRegistries` 增加静态表 `ATTRIBUTE`。将 `SharedMonsterAttributes` 的五个对象原样注册，提供 `Attributes` 的 Holder 常量。接入 `DeferredRegister`、冻结、诊断和公共 API 导出。定义属性时不创建实体。

| 注册键 | 现有对象和存档名 |
| --- | --- |
| `minecraft:max_health` | `maxHealth` → `generic.maxHealth` |
| `minecraft:follow_range` | `followRange` → `generic.followRange` |
| `minecraft:knockback_resistance` | `knockbackResistance` → `generic.knockbackResistance` |
| `minecraft:movement_speed` | `movementSpeed` → `generic.movementSpeed` |
| `minecraft:attack_damage` | `attackDamage` → `generic.attackDamage` |

新增属性建议用注册 ID 作为 `RangedAttribute` 的原生名称。按原生 `LowerStringMap` 的查找规则检查名字与别名冲突，保留旧大小写。拒绝非有限默认值和非法范围。受监视属性的原生名须符合包 44 读取上限 64 个字符。不同表键共用同一原生名时，启动错误列出两方来源。

**43B　按类型声明。** 在 [RegistryBootstrap](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/RegistryBootstrap.java) 完成旧实体绑定和静态表冻结后、生成登录布局和派发 `FMLCommonSetupEvent` 前，两端按顺序各派发一次模组总线事件。

1. `EntityAttributeCreationEvent.put(type, AttributeSupplier.builder().add(...).build())` 为模组自己的生物声明初值。每种类型只允许提交一份。未声明的类型继续由原生方法初始化。创建阶段可以为自有类型明确设置原生属性的初值。
2. `EntityAttributeModificationEvent.getTypes()/has/add` 给已有类型补属性。只补缺项，不能通过监听顺序覆盖已有值。`has` 查询已经收集的声明，无法预知任意子类在构造时动态添加的属性。相同声明合并，不同初值报出类型、属性和来源。派发结束后冻结为不可变模板。

用 [EntityBindings](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/EntityBindings.java) 汇总原版、旧模组和已绑定实现类的类型，单独纳入 `EntityTypes.PLAYER`。玩家没有普通生成 ID。不能只看 `EntityType.implementation()`，原版类型也可能返回 `null`。拒绝给非生物或无类绑定的声明套模板。未绑定的旧实体照常构造。

**43C　应用、保存和联机。** 在 `EntityLivingBase` 构造器调用虚方法 `applyEntityAttributes()` 之后、首次 `getMaxHealth()` 之前应用模板。这样可以先看到子类原生初值，也能在读 NBT 前建立自定义实例。避免在基类方法尾部和工厂重复应用。再次执行 `reapplyEntityAttributes()` 时仅补缺，保留已加载的基础值和修饰符。通过 `ILivingEntityExtension` 提供 `getAttribute(holder)`、`getAttributeValue(holder)`、`getAttributeBaseValue(holder)`。实例查询可返回 `null`，数值查询缺失时报出实体类型和属性键。

- 原有 `Attributes` NBT 保存基础值和可保存的修饰符。未安装模组的旧属性沿用原生缺失处理。玩家的 `getMaxHealth()` 走 `EntityPlayer.getHealthLimit()`，移动速度也会由玩家逻辑更新。首版保留等级、技能和速度规则，不能把修改玩家 `MAX_HEALTH` 当作加血上限的入口。
- 只同步 `getShouldWatch()` 为真的属性。复用 `EntityTrackerEntry` 的首次追踪和脏值更新，核对玩家本人登录及重生时的初值。本次联机验证可收到本人和其他玩家的更新，未另加同步包。客户端按注册对象建立实例，避免为已知属性临时创建无正确上下限的 `RangedAttribute`。未注册旧属性保留原有兼容路径。
- [RegistryLayout](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/RegistryLayout.java) 按稳定顺序检查同步属性的键、原生名、默认值、范围和适用类型。服务端私有属性不加入握手。不再把同一数值复制到附件或 `SynchedEntityData`。

**验收**　玩家和一种测试生物分别拥有独立实例。自定义生物首次血量正确，保存后再加载保留改过的基础值，未声明该属性的生物不受影响。

## 43D–F · 装备槽、修饰符与变更通知

**43D　统一槽位。** 首版覆盖 R196 的五个槽。读取通过 `getCurrentItemOrArmor`，对外提供 `getItemBySlot`，空槽沿用 `null`。对玩家写装备时区分手持和 `setWornItem`，不能把读取用的数字直接传给 `EntityPlayer.setCurrentItemOrArmor`。

| `EquipmentSlot` | 实体槽 / 包 5 | `armorInventory` 下标 | `ItemArmor.armorType` |
| --- | --- | --- | --- |
| `MAINHAND` | 0 | — | — |
| `FEET` | 1 | 0 | 3 |
| `LEGS` | 2 | 1 | 2 |
| `CHEST` | 3 | 2 | 1 |
| `HEAD` | 4 | 3 | 0 |

`stack.canEquip(slot, entity)` 委托 `IItemExtension.canEquip`。默认保留护甲部位、南瓜和头颅规则。手动放入、玩家容器快捷移动和护甲右键装备使用同一判断，继续检查禁穿诅咒、空槽、数量和容器权限。只允许放入某槽不会赋予物品原生护甲防御。副手、饰品、马铠和额外背包槽留给后续阶段。

**43E　按栈计算。** `IItemExtension.getDefaultAttributeModifiers(stack)` 返回不可变的 `ItemAttributeModifiers`，默认空集。栈用新入口 `getEquipmentModifiers()` 取得默认值，在游戏总线派发 `ItemAttributeModifierEvent` 后返回最终列表。事件提供增、删、替换和查看默认值。两端可查询，监听器只计算数据，不写实体，不递归查询当前栈。

- 每项包含属性 Holder、稳定的修饰符 ID、有限数值、运算和槽位。将 `ItemAttributeModifiers.Operation` 的 `ADD_VALUE`、`ADD_MULTIPLIED_BASE`、`ADD_MULTIPLIED_TOTAL` 分别映射为原生 0、1、2。交给原生实例先加固定值，再以这一步的结果计算比例加成，最后逐项乘总倍率并限制范围。按属性键、修饰符 ID 和槽位生成稳定 UUID，同槽同一属性下的重复 ID 必须显式替换。监听器用 `addModifier(entry)` 或 `replaceModifier(entry)` 操作单槽，`removeModifier(attribute, id)` 移除所有匹配槽。不同槽可独立叠加。
- 此事件首版只修改新增列表。无参 `ItemStack.getAttributeModifiers()` 仍返回旧 `Multimap`，旧 `AttributeModifiers` NBT 对物品默认值的覆盖继续有效。`ItemTool` 的攻击力只走旧路径一次。附加列表也用于物品提示，按槽位展示，避免再次显示旧加成。

**43F　换装只结算一次。** 复用 `EntityLivingBase.onUpdate` 的 `previousEquipment` 比较和包 5。[ItemStackMixin](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/serialization/ItemStackMixin.java) 已将组件纳入复制与比较，原地切模式也可被检测。服务端按槽记录上次实际装入的修饰符，先撤销旧项，再装入新项。缺少对应属性时跳过，UUID 冲突不得移除其他系统的修饰符。新项使用 `setSaved(false)`，避免读档或重生后叠加。

所有变化槽结算完后，按槽序派发不可取消的 `LivingEquipmentChangeEvent(entity, slot, from, to)`，传入旧、新栈副本。首次有装备也算变化。回调再次换装留到下一轮。仅查提示、写存档、收同步包均不派发。特别注意原生存档会临时移除并恢复装备修饰符，玩家的 `getLastActiveItems()` 只含护甲。新增主手项也必须靠瞬时标记排除，不能依赖这个数组。客户端以包 44 为准，不能再为同步属性叠一次加成。

**验收**　同种工具两份栈可以有不同加成。切模式、放回背包和重新登录后数值能回到基线。普通武器的攻击力、原版护甲、禁穿诅咒和南瓜头行为不变。

## 43G–I · 伤害类型、来源和标签

**43G　世界表。** 将 `minecraft:damage_type` 声明为[阶段 38](datapack-registries-plan.md) 的同步世界表。由 Highway 提供最低优先级的内置定义和标签，复用 `DatapackRegistries`、条件、覆盖、校验、诊断和 `ReloadWire`。模组提供 `data/<namespace>/damage_type/<path>.json`。首版 `DamageType` 支持死亡消息 `message_id` 和有限非负的 `exhaustion`，后者对应新来源的 `getHungerDamage()`，不额外扣饥饿值。暂不引入现代难度缩放或死亡特效。

**43H　识别旧来源。** 在 `DamageSource` 注入 `IDamageSourceExtension`，提供 `typeKey()`、`is(key)`、`typeHolder(world)`、`is(world, tag)`。先识别显式创建的类型键，再按静态对象身份和已知工厂分支匹配。保留旧 `getDamageType()`、来源实体、原生标志、死亡文案和引用比较。未知旧来源可查到空结果，匹配返回 `false`，不强行归到 `generic`。

| R196 来源 | 首版映射举例 | 需要保留的区别 |
| --- | --- | --- |
| `DamageSource.water`、`drown` | `mite:water`、`minecraft:drown` | 原生消息名都是 `drown` |
| `causePlayerDamage`、`causeMobDamage` | `minecraft:player_attack`、`minecraft:mob_attack` | 攻击者和手持武器 |
| `causeArrowDamage`、`causeThrownDamage` | `minecraft:arrow`、`minecraft:thrown` | 直接命中物与责任实体 |
| `acid`、`pepsin`、`sunlight`、`absolute` | 同名 `mite:*` | MITE 的免疫与防御分支 |

覆盖全部原生静态来源与工厂，含无发射者的火球、爆炸和荆棘。表中列出容易混淆的几项。内置必需键缺失时在开服阶段报错。静态单例只关联键，不能缓存某个存档的 Holder，也不能写入本次命中的攻击者或减伤信息。

**43I　创建与查询。** `DamageSources.forWorld(world).source(key)` 提供环境、直接实体、直接实体加责任实体三种重载。按当前世界查询，新建独立来源，缺键时在造成伤害前明确失败。保留 `EntityDamageSource` 对投射物、材质与附魔的识别。模组仍通过 `target.attackEntityFrom(new Damage(source, amount))` 进入原生流程。通过键创建的来源使用条目名称和饥饿值。需要原生火焰、绝对伤害或 MITE 专有身份判断时继续使用原生单例和工厂。类型键和翻译键分开，死亡消息沿用 `death.attack.<message_id>` 系列。

- 通过 `DamageTypeTags.IS_FIRE`、`IS_PROJECTILE`、`IS_EXPLOSION`、`BYPASSES_ARMOR` 分组查询。首版标签只参与查询，原生 `isFireDamage()`、`bypassesMundaneArmor()`、`isUnblockable()` 和 `isAbsolute()` 仍按来源自身判断。标签不会赋予穿甲、绕过创造模式或特殊免疫的能力。
- 类型定义随开档固定，标签随完整 `/reload` 提交。服务端使用已发布查询，远端使用 `DataMapPacks.clientRegistries()`。失败保留旧标签，断线和换档丢弃旧引用。没有世界时仍可按键识别旧来源。新增同步世界表需要双方支持，缺表由现有登录协商指出。

**验收**　能区分同名的两种水伤害。箭矢保留射手归属。数据包修改标签在下一击生效，改类型定义则提示重开存档。错误标签不替换当前结果。

## 43J–L · 攻击、格挡与受伤

```text
玩家主动攻击 → AttackEntityEvent → 原生攻击资格 → CriticalHitEvent → 原生近战计算
目标进入 EntityLivingBase.attackEntityFrom → LivingIncomingDamageEvent
  → 原生检查、击退、无敌帧差额 → 格挡 → 保护、护甲磨损、穿刺 → 吸收与最低伤害
  → LivingDamageEvent.Pre → 必要时 LivingDeathEvent → 实际扣血 → LivingDamageEvent.Post
  → 原生后续处理，死亡时沿用已有掉落捕获
```

这是走到扣血点的路径。环境伤害直接进入目标侧。免疫、仅击退或无敌帧提前返回时，不补发没有发生的 Pre、Post 或死亡事件。

**43J　主动攻击与暴击。** 保留 [AttackEvents](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/AttackEvents.java) 的入口取消。仅在 `attackTargetEntityWithCurrentItem` 实际调用 `willDeliverCriticalStrike()` 后派发一次 `CriticalHitEvent`。暴露目标、原始判定和倍率，允许修改是否暴击与有限非负倍率。原生暴击为 1.5，普通为 1。强制暴击时需明确给出想要的倍率。判定同时传给伤害计算及原生暴击反馈。

只替换本次 `calcRawMeleeDamageVs` 中基础攻击力的暴击倍率。保留等级、战斗技能、银质对亡灵、钝器对骷髅、附魔附加值与水中惩罚的原有顺序。预览和独立调用不发事件。保留双端预测，服务端独立结算。暂不增加横扫和攻击冷却。

**43K　一次受伤的上下文。** 扩展 [LivingEvents](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/LivingEvents.java)，沿用已有 `LivingIncomingDamageEvent`、`LivingDamageEvent.Pre/Post`、击退、治疗、死亡和掉落事件。每次进入受伤方法创建独立的 `DamageContainer`，覆盖取消、提前返回、异常与荆棘嵌套伤害。使用调用范围内的局部数据，跨方法传递用实体字段临时保存当前上下文，在 `finally` 恢复外层引用。不能根据可复用的 `DamageSource` 查找当前攻击。

| 观察点 | 读写约定 |
| --- | --- |
| Incoming | 记录进入基类时的原始量。`setAmount` 更新本次输入。取消沿用返回 `null` 的语义，无法撤销攻击方此前已做的点燃等操作 |
| 防御 | 单独记录无敌帧差额、格挡量、原生综合保护前后值、吸收量与最低伤害补正。护甲耐久不计入生命减伤 |
| Pre | `getOriginalDamage()` 仍是进入 helper 时的数值，可能已被 Incoming 修改。`setNewDamage` 只改待扣生命，不回滚击退、吸收和装备损耗 |
| Post | 在 `finishTrackingHealth` 后发布只读快照，用 `EntityDamageResult.getAmountOfHealthLost()` 记录实际扣血，包含致死取消和生命下限的影响 |

保留现有事件构造器和方法。Incoming 与 Pre 新增 `getContainer()`，旧事件 setter 和容器读写同一份当前值。首版仅在明确的事件阶段开放修改。R196 将多种保护合并后再扣穿刺，并可能随机完全免伤。只报告真实观察到的综合结果，不按比例推算各件护甲或药水的减伤。

**43L　格挡与护甲损耗。** 在 `Damage.applyTargetDefenseModifiers` 的原生格挡分支接入 `LivingShieldBlockEvent`。R196 使用正在格挡的主手物品。保留 `isBlocking()`、绕过普通护甲判断、伤害减半且最低为 1、`ItemTool` 磨损公式。允许用 `setBlocked(false)` 取消格挡、用 `setBlockedDamage` 和 `setShieldDamage` 调整格挡量和工具磨损，不能凭空为未格挡的玩家开启防御。回调换手后不损伤新栈。不要求旧工具新增动作声明。

在 `InventoryPlayer.tryDamageArmor` 选中要损伤的护甲并分配本次整数磨损后、调用 `ItemStack.tryDamageItem` 前派发 `ArmorHurtEvent`。**同一击可能多次命中同一槽。** Fish 按本次分配提供护甲数组下标（`getArmorIndex()` 从靴子 0 到头盔 3）、栈、来源、原始和新磨损。取消只跳过这笔磨损，循环仍按原分配额消耗预算，避免无限重试或转嫁给另一件护甲。复核槽内还是原栈后才扣耐久，保留原生损坏移除和结果标记。与上游一次给出整套护甲的事件有差异。

## 43M–O · 示例、验证与迁移

**43M　外部模组示例。** 在 [HighwayMod](../tests/mods/highway/HighwayMod.java) 中复用 `example:tool` 的 `MAINTENANCE` 组件。以下摘录演示调用方式，注册和监听分别接到模组总线与游戏总线。

```java
static final DeferredRegister<Attribute> ATTRIBUTES =
        DeferredRegister.create(Registries.ATTRIBUTE, "example");
static final DeferredHolder<Attribute, Attribute> RESISTANCE =
        ATTRIBUTES.register("corrosion_resistance", id ->
                new RangedAttribute(id.toString(), 0, 0, 16).setShouldWatch(true));
static final TagKey<DamageType> CORROSIVE =
        TagKey.create(Registries.DAMAGE_TYPE, Identifier.parse("example:corrosive"));

static final ResourceKey<DamageType> CORROSION =
        ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.parse("example:corrosion"));

static void registerCombat(IEventBus modBus) {
    ATTRIBUTES.register(modBus);
    modBus.addListener(EntityAttributeModificationEvent.class,
            event -> event.add(EntityTypes.PLAYER, RESISTANCE));
    NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
        var target = event.getEntity();
        if (target.worldObj.isRemote || !event.getSource().is(target.worldObj, CORROSIVE)) return;
        var resistance = target.getAttribute(RESISTANCE);
        if (resistance != null) {
            event.setAmount(Math.max(0, event.getAmount() - (float) resistance.getAttributeValue()));
        }
    });
}

// 测试命令只在服务端调用
static EntityDamageResult testCorrosion(ServerPlayer player) {
    var source = DamageSources.forWorld(player.worldObj).source(CORROSION);
    return player.attackEntityFrom(new Damage(source, 6));
}
```

```java
// HighwayMod.Tool
@Override
public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
    if (!stack.getOrDefault(MAINTENANCE, false)) return ItemAttributeModifiers.EMPTY;
    return ItemAttributeModifiers.builder()
            .add(RESISTANCE, Identifier.parse("example:tool_guard"), 2,
                    ItemAttributeModifiers.Operation.ADD_VALUE, EquipmentSlot.MAINHAND)
            .build();
}
```

| 示例资源 | 内容 |
| --- | --- |
| `data/example/damage_type/corrosion.json` | `{"message_id":"example.corrosion","exhaustion":0.1}` |
| `data/example/tags/damage_type/corrosive.json` | `{"values":["example:corrosion","mite:acid"]}` |

测试模组提供仅供操作者对自身使用的示例命令 `/testcorrosion`，服务端按键创建一次 `example:corrosion` 来源。输出本次抗性、示例公式计算的预期伤害和实际失血。其他监听器仍可调整或取消本次伤害。示例命令与抗性公式均不进入加载器。两击之间等无敌帧结束，切换工具后等一次装备更新。

**43N　轻量验收。** 更新[事件清单](../tests/events/api.tsv)和[混入清单](../tests/probes/resources/org/moddedmite/fishloader/smoke/mixins.tsv)。复用外部模组编译、`registryLaunchTest --tests "*registryServerData"` 与 `checkEventApi`，集中检查属性模板、类型映射和两份栈。战斗注入完成后跑一次 `eventLaunchTest --tests "*MixinTest.appliesBuiltinMixins"`。在 [EventLive.combat](../tests/probes/java/smoke/EventLive.java) 已有的取消、改伤、免死和掉落示例中补一次嵌套受伤，核对前后两次上下文互不覆盖。联机复用 `checkReloadLogin` 检查同步属性与伤害标签。游戏内短测换装、标签重载与格挡磨损，记录实际覆盖范围。

**43O　迁移说明。** 旧模组按需求逐项迁移，不统一标记弃用。

| 原写法 | 迁移建议 |
| --- | --- |
| 在每种生物的构造器里注册同一属性 | 用属性修改事件指定类型。生成时的随机个体值仍在生成逻辑里设置 |
| 每 tick 按手持物添加、移除 UUID | 改为按槽声明稳定 ID，删除重复结算。原生工具攻击力保留 |
| 比较 `damageType` 文本 | 精确判断使用类型键，允许数据包调整的分组使用标签。攻击归属继续读取直接实体和责任实体 |
| 在攻击入口自行再次调用 `attackEntityFrom` 改伤害 | 防御前用 Incoming，最终扣血用 Pre，统计用 Post。需要阻止整次玩家攻击时取消 AttackEntityEvent |


## 交付与验证

- [属性模板](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/LivingAttributes.java)、[装备结算](../builtins/fish-highway/src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/LivingEquipment.java)、[伤害来源](../builtins/fish-highway/src/main/java/net/minecraft/world/damagesource/DamageSources.java) 与 [受伤事件](../builtins/fish-events/src/main/java/org/moddedmite/fishloader/builtin/events/game/mixin/LivingEvents.java) 已接入。内置 34 个伤害类型键。
- `registryLaunchTest --tests "*registryServerData"`、`checkEventApi` 和 `eventLaunchTest --tests "*MixinTest.appliesBuiltinMixins"` 通过。覆盖外部 API 编译、双端注入、两份工具栈的瞬时修饰符、同名水伤害区分。
- `prepareHighwayLive` 后运行 `tools/dimensions_live.py`。临时专服首次打开和重开时都检查测试猪的属性 1 → 3 → 1、嵌套攻击取消、外层改伤和原有免死掉落流程。
- `checkReloadLogin` 通过。登录后服务端把测试属性设为 7，观察者客户端同时核对本人和另一名玩家的值。客户端也在世界表同步时核对箭矢的投射物标签。
- 尚未手动验证示例命令、修改腐蚀标签后的实战、暴击倍率和格挡磨损。登录探针未单独检查重生瞬间的属性首包。
