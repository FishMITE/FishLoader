# 创造物品栏

Fish Highway 为 R196 提供 `Registries.CREATIVE_MODE_TAB`。分类在模组初始化时注册，图标和物品列表在客户端首次打开创造物品栏时构建。切换世界或重新加载资源后，下次初始化界面时重新构建。生成函数和事件监听器应当允许重复执行。

## 注册分类

下面的代码放在模组的 `onInitialize()` 中，`example` 替换为实际模组 ID。标题使用语言文件中的翻译键，图标支持带有子类型或 NBT 的物品栈。

```java
var bus = ModEvents.get("example");
var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "example");
var parts = tabs.register("parts", () -> CreativeModeTab.builder()
        .title("itemGroup.example.parts")
        .icon(() -> new ItemStack(Item.ingotIron))
        .withTabsBefore(CreativeModeTabs.TOOLS)
        .withTabsAfter(CreativeModeTabs.COMBAT)
        .displayItems((parameters, output) -> {
            output.accept(Item.ingotIron);
            output.accept(Item.redstone);
        }).build());
tabs.register(bus);

bus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
    if (event.getTabKey().equals(parts.key())) {
        event.insertAfter(new ItemStack(Item.ingotIron), new ItemStack(Item.diamond));
    }
    if (event.getTabKey().equals(CreativeModeTabs.TOOLS)) {
        event.accept(Item.redstone);
    }
});
```

示例在工具和战斗之间添加一个零件栏。沿用 NeoForge 命名，`withTabsBefore` 指定排在本栏前面的分类，`withTabsAfter` 指定排在本栏后面的分类。参数可用 `ResourceKey<CreativeModeTab>` 或 `Identifier`。默认按注册顺序追加。未安装的分类及固定的搜索、背包不参与排序。相互矛盾的约束会在客户端启动时报告涉及的分类。

原版分类的键见 [CreativeModeTabs](../builtins/fish-highway/src/main/java/net/minecraft/world/item/CreativeModeTabs.java)。原有 `setCreativeTab` 仍然有效。使用注册键引用分类，避免保存运行时索引。

## 修改内容

在模组事件总线上监听 `BuildCreativeModeTabContentsEvent`。每个普通分类先生成内容，再按模组顺序修改。搜索和背包保留原版控件。分类为空时左栏自动隐藏它，搜索仍可收录它贡献的物品。

- `accept` 接收物品、带物品形式的方块，或数量为 1 的物品栈。`acceptAll` 接收物品栈集合。
- `insertBefore`、`insertAfter` 和 `replace` 的第一个参数是定位用的物品栈，第二个参数是新栈。目标列表缺少定位栈时跳过该列表。`remove` 删除指定栈。
- `getParentEntries()` 和 `getSearchEntries()` 返回当前分类贡献的快照。修改快照中的栈不会改变分类内容。
- 可在操作的最后传入 `CreativeModeTab.TabVisibility`。范围仅影响本栏贡献，另一栏仍可单独收录相同物品。

| 可见范围 | 当前分类 | 搜索 |
| --- | --- | --- |
| `PARENT_AND_SEARCH_TABS`（默认） | 显示 | 显示 |
| `PARENT_TAB_ONLY` | 显示 | 隐藏 |
| `SEARCH_TAB_ONLY` | 隐藏 | 显示 |

跨栏搜索通过 `ItemResource` 去重，区分子类型、损伤、品质、神器标记、NBT 和数据组件。保留原版搜索独有的物品变体和附魔书等级。

[测试模组](../tests/mods/highway/HighwayMod.java) 演示了延迟注册物品、方块、仅搜索可见的内容和多个 NBT 变体。
