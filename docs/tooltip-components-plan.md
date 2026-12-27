# 阶段 46 · Tooltip 与物品默认数据组件事件

实现与迁移说明。以本地 NeoForge 26.4.x 的事件语义为参考，保留 R196 的文本、槽位和显示规则。

## A–C 默认值生命周期

- **A** 梳理 HighwayConstructors 注入的 final highway$defaults、原版 Item 构造路径、Item$Properties 和 RegistryBootstrap 时序。构造快照保留，物品和组件类型注册完成后、首次 RegistryLayout 计算与依赖最终默认值的缓存构建前，统一绑定一次。资源重载和切换世界不重复执行。
- **B** 在双方 Mod 总线发布 ModifyDefaultComponentsEvent。modify(item, initializer) 依监听顺序组合，全部定向修改完成后运行 modifyMatching(predicate, initializer)。谓词读取该物品当前快照，能看到此前规则的修改。初始化器接收 builder、注册表上下文和物品。
- **C** 支持读取、覆盖与移除默认值，拒绝未注册目标和事件结束后的写入。先构建所有不可变快照，成功后统一发布，失败报告模组、物品和规则。通过 Item.getComponents() 统一读取绑定结果，避免反射修改 final 字段。

## D–F 栈、存档与联机

- **D** ItemStackMixin 对提前创建且已有 PatchedDataComponentMap 的栈，在首次发现原型变化时将旧 patch 应用到新原型。保留显式覆盖和删除，与旧默认值相等的写入及删除原本不存在的组件已经归一化为空操作，无法从 patch 恢复。没有 patch 的栈直接走新默认值。
- **E** 存档与网络继续只写差异。旧存档缺省项继承新默认值，显式移除保持缺失。核对复制、拆分、合并、ItemResource 和创造栏预构建栈，避免原型变化破坏缓存键。
- **F** 复用 RegistryLayout 和 ComponentNetwork.defaults 校验双方默认值，按现有编码范围比较。检查构建顺序和首次缓存时间，禁止客户端显示注册影响握手。默认值事件不读客户端状态。

## G–I Tooltip 注册与插入

- **G** fish-highway 提供 RegisterTooltipAppendersEvent、TooltipAppender 和 TooltipLocation。显示上下文保留 ItemStack、可空玩家、advanced、可空 Slot 和文本输出。专服可加载公共 API，渲染依赖留在客户端。
- **H** 支持 registerAppender、组件 BeforeAll / Before / After / AfterAll 及 Supplier 类型引用（注册回调执行时解析）。注册结束后按约束稳定排序，同级保持注册顺序。报告缺失锚点与循环。显示时仅处理栈上存在且允许显示的组件，不能依赖 map 遍历顺序。
- **I** R196 的 ID 已在标题中生成。HEAD 放在 addInformationBeforeEnchantments 前，POST_CUSTOM 放在 addInformation 后，再输出组件，PRE_ITEM_INFO 放在组件后、原版后续信息前，TAIL 放在返回前。核实条件分支，确保跳过原版方法时扩展仍按可见性规则执行一次。保留 ItemTooltipMixin 的资源名替换，不移动标题。

## J–L 属性与最终事件

- **J** 将 EquipmentTooltip 的独立 RETURN 注入移入统一流程。GatherSkippedAttributeTooltipsEvent 控制扩展属性行跳过，AddAttributeTooltipsEvent 追加属性说明。保留现有槽位、翻译和百分比格式，不按字符串删除 MITE 原生行。
- **K** fish-events 保留 ItemTooltipEvent 旧构造器、getToolTip() 和 isAdvanced()，补充 Slot 与上下文。保证顺序为组件、扩展属性、PRE_ITEM_INFO、原版后续信息、TAIL、最终可变列表事件。通过 Mixin 注入顺序保证只派发一次，fish-events 单独加载仍可用。
- **L** FluidTooltipEvent 接入已有流体显示入口或提供显式构建入口，复用文本上下文；容器自行决定是否展示流体，避免重复。组件隐藏仅影响显示，不改变存档。自定义图形组件、字体与屏幕布局另列客户端工作。

## M–O 验收

- **M** 示例模组给原版物品添加一个默认组件，按谓词调整它，注册对应提示行，演示单栈移除与最终事件改写。
- **N** 轻量验证定向与匹配顺序、早建栈覆盖和删除、存档往返、双方默认值不一致、提示顺序和单次派发。复用现有启动探针，检查专服类加载。
- **O** 更新 API 基线、示例和迁移说明，记录 R196 插入点、存档继承规则与旧监听器兼容范围。阶段 46 仅补物品默认值，流体栈保持现有独立组件模型。

## 模组接入

在 Mod 总线订阅两个注册事件。示例中的 LEVEL 是已经注册的整数类型，两个逻辑端都要注册默认值规则。提示注册只在客户端派发。

```java
bus.addListener(ModifyDefaultComponentsEvent.class, event -> {
    event.modify(Item.ingotSilver, (builder, lookup, item) -> builder.set(LEVEL, 1));
    event.modifyMatching((item, data) -> item == Item.ingotSilver && data.has(LEVEL),
            (builder, lookup, item) -> builder.set(LEVEL, builder.get(LEVEL) + 1));
});
bus.addListener(RegisterTooltipAppendersEvent.class, event ->
        event.registerComponentAppenderAfterAll(LEVEL, (stack, context, out) ->
                out.accept("Level " + stack.get(LEVEL))));
```

- 对所有物品移除某个默认值可在匹配规则中调用 builder.remove(type)。只改当前栈时使用 stack.remove(type)。仅隐藏本次提示时，在 HEAD 或 POST_CUSTOM 的位置回调中调用 context.hide(type)。
- R196 使用 Item、EquipmentSlot 和 String。属性事件的 skipGroup 接受单个装备槽。最终 ItemTooltipEvent.getContext() 是 fish-events 提供的只读玩家、高级模式和槽位信息。旧 getToolTip() 仍可直接编辑列表。TAIL 的注入 order 为 900，最终事件沿用 1000。
- 流体容器可在提示回调中调用 fluidStack.getTooltip(context).forEach(out)。非空流体默认显示注册名和 mB 数量，游戏总线的 FluidTooltipEvent 可以替换整份列表。
- 新默认值在构造快照上叠加，握手仅比较带 streamCodec 的组件。仅持久化的组件不会随网络同步。配方、创造栏等代码应在绑定后生成依赖最终默认值的缓存键，已复制出的不可变资源快照不会被回写。
- 示例和启动断言见 tests/mods/highway/HighwayMod.java。无图形启动检查覆盖组件排序、隐藏、早建栈及删除存档往返，原生 GUI 的最终显示需要游戏内观察。
