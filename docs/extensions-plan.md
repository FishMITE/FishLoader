# 阶段 42 · Item、Block、Entity 扩展接口及 ItemAbilities

**状态　设计中，42A–O 尚未实施。** 验收用一个非 ItemShears 子类的多功能工具。剪切模式可剪成年羊，维护模式可调整示例方块的 metadata。切换模式后，同一个物品的另一份栈保持原样。原版剪刀和未声明动作的模组物品继续走 R196 逻辑。

## 模组怎么用

以下为拟议 API。对照本地 NeoForge 26.4.x 的 common.ItemAbility、ItemAbilities 和 common.extensions 下的接口。保留动作名和查询习惯。R196 使用 ItemStack 代替 ItemInstance，用 World、坐标和 metadata 表达方块状态。

```java
// 模组公共类
public static final ItemAbility ADJUST = ItemAbility.get("workshop:adjust");

// 自定义 Item 子类
@Override
public boolean canPerformAction(ItemStack stack, ItemAbility action) {
    if (action == ADJUST) return isMaintenanceMode(stack);
    if (action == ItemAbilities.SHEARS_HARVEST) return !isMaintenanceMode(stack);
    return super.canPerformAction(stack, action);
}

// 调用方已取得非空工具栈
if (stack.canPerformAction(ADJUST)) {
    // 用同一个动作询问目标方块
}
```

动作只描述工具能做什么。目标决定当前是否可操作，服务端决定是否执行。自定义动作由模组在已有交互入口显式发起，框架不遍历全部动作。工具模式使用已有栈数据及同步路径。Capability 仍用于查询对象提供的服务，附件仍负责额外状态。

## 42A–C · 接口与加载

- **A**　核对 R196 Item、Block、Entity、ItemStack 的同名方法、继承关系和现有事件注入顺序。记录剪刀实体交互、方块使用及骑乘渲染的实际调用点。
- **B**　HighwayConstructors 给 Item、Block 加入 IItemExtension、IBlockExtension。扩展现有 IItemStackExtension、IEntityExtension，保留 getCapability。同步核对 HighwayExports、开发编译 jar 和运行时转换。公共接口不引用客户端类。
- **C**　用外部模组编译上述 override、super 调用和栈查询。验证直接继承与间接继承都能分派，避免接口默认方法互调递归。

## 42D–F · 动作与默认工具

- **D**　ItemAbility.get(String) 按名称驻留，提供 name()、getActions() 只读快照。保留 axe_dig 等上游裸名，模组使用 modid:path。拒绝空名，大小写不做隐式转换。无需数字 ID、注册冻结或登录握手。首版不接收网络传来的任意动作名。
- **E**　ItemAbilities 提供 AXE_DIG、PICKAXE_DIG、SHOVEL_DIG、HOE_DIG、SWORD_DIG、SHEARS_DIG、SHEARS_HARVEST。按 R196 对应工具类提供默认值，检查子类交叉继承。DEFAULT_SHEARS_ACTIONS 为不可变集合。暂缓无消费点的现代工具动作。
- **F**　stack.canPerformAction(action) 单向委托给 stack.getItem().canPerformAction(stack, action)。空手在入口短路，无效栈返回 false。允许按栈动态增减动作，不按物品 ID 缓存结果。DIG 首版供查询，保留原有材质、效率、采掘等级和磨损算法。

## 42G–I · 方块交互

- **G**　设计只读 ToolUseContext，携带世界、坐标、面、玩家、实际栈及原方块与 metadata 快照。IBlockExtension.getToolModifiedState(context, action, simulate) 默认无结果。首版返回可选的新 metadata，仅允许修改同一方块，排除方块实体替换和库存迁移。
- **H**　提供公共 tryModifyBlock 入口。先尊重交互取消、编辑权限和工具声明，再询问方块。钩子只计算结果，模拟阶段无写入、掉落或磨损。服务端复核目标和手中栈，拒绝越界值及无变化结果，写入成功后才通知客户端并结算一次工具消耗。明确区分未处理、拒绝与成功，拒绝时禁止回退绕过权限。
- **I**　示例工具在原有右键入口发起 ADJUST，示例方块只翻转约定的一位，保留其他位。验证未声明动作仍可正常激活方块。破坏路径如需查询工具，读取 BlockBreakInfo.responsible_item_stack，避免事后重新读取玩家手持物。

## 42J–L · 实体与剪切

- **J**　IEntityExtension 增加 shouldRiderSit()、canRiderInteract()。分别接入骑手姿态和骑乘时指向目标的判定，默认复现 R196 分支。客户端选择目标不能放宽服务端距离与交互校验。
- **K**　从 ItemShears.tryEntityInteraction 核对并提取成年羊剪毛分支。用独立的可剪切目标接口承载资格判断和服务端执行，普通实体默认不参与。保留羊毛颜色、数量、声音、剪毛标记和原有磨损规则。其他剪刀专属行为保留原路径。
- **L**　原版剪刀与声明 SHEARS_HARVEST 的工具共享剪毛实现。保留已有事件取消和自定义物品优先级，原版分支与通用回退只执行一次。幼羊、已剪羊、切换工具后失效的操作均不消耗。禁止构造临时剪刀代替真实工具。

## 42M–O · 示例与验收

- **M**　外部测试模组提供双模式工具和可调整方块。用两份栈演示自定义动作与内置动作独立查询，示例不依赖阶段 41 机器、配方或额外配置。
- **N**　一次针对性编译与启动冒烟覆盖接口注入、默认工具、按栈覆写及专服加载。游戏内短测方块模拟与提交、剪羊一次与重复操作、原版剪刀回归。骑乘只检查默认行为和一次覆写。
- **O**　补齐可复制示例、已接入的原版调用点和仅支持查询的常量清单，记录实际验证范围。旧模组按需把具体类型判断迁到动作查询，仍依赖特定工具材质或算法的代码保留原判断。原有 ItemTool API 不标弃用。
