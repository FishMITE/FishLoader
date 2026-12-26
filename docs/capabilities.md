# Capabilities 能力系统

模组通过共享接口向其他模组开放功能。能力位于 `net.neoforged.neoforge.capabilities`，由 fish-highway 提供。外部项目需使用支持 FishLoader 接口注入的 fish-loom，并开启接口注入。游戏对象仍使用 MITE 的 World、WorldServer、Entity、TileEntity 和 ItemStack。以下示例使用 intermediary 名称。

## 定义和注册

将接口和能力常量放进双方都依赖的 API。下面的示例允许其他模组从指定方向读取熔炉的燃烧状态。

```java
import net.minecraft.Block;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.capabilities.*;

public final class HeatApi {
    public interface HeatView {
        boolean burning();
    }

    public static final BlockCapability<HeatView, Direction> HEAT =
            BlockCapability.createSided(Identifier.parse("example:heat"), HeatView.class);

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlock(HEAT, (world, pos, state, tile, side) -> {
            if (side == Direction.DOWN) return null;
            return () -> state.getBlock() == Block.furnaceBurning;
        }, Block.furnaceIdle, Block.furnaceBurning);
    }
}
```

在初始化时调用 `modBus.addListener(RegisterCapabilitiesEvent.class, HeatApi::register)`。注册表冻结后、公共初始化前，加载器按模组顺序派发事件。只能在派发期间的初始化线程注册提供者。

- 使用 `createVoid(id, type)` 定义无上下文能力，使用 `create(id, type, contextType)` 自定义上下文。方块和实体还支持 `createSided`，方向使用现代 `Direction`，可通过 `fromLegacy` 和 `toLegacy` 转换。约定 null 表示未指定方向。
- 同一类别和 ID 复用同一实例，返回类型与上下文类型必须完全一致。不同类别允许使用同一 ID。
- `registerBlockEntity` 需要已绑定的方块实体类型及其有效方块集合。只提供旧式工厂的定义可用 `registerBlock` 手动检查 tile。
- `registerEntity` 按实体类型匹配，玩家使用 `net.minecraft.world.entity.EntityTypes.PLAYER`。玩家由登录流程创建。物品使用 `registerItem` 和 MITE Item 实例。
- 提供者按注册顺序执行，首个非 null 结果生效。返回 null 允许后续模组接管。异常会保留原始原因并附上能力和目标信息。
- 方块能力默认禁止通用代理转发。`setProxyable` 声明可转发，`setNonProxyable` 优先。代理模组应检查 `isProxyable()` 并自行避免循环。

## 查询和缓存

```java
var heat = world.getCapability(HeatApi.HEAT, pos, Direction.UP);
boolean burning = heat != null && heat.burning();
```

实体和物品使用 `entity.getCapability(cap)`、`stack.getCapability(cap)`，有上下文时再传入第二个参数。持久化和同步由 [Attachments](attachments.md) 管理。例如注册玩家只读能力时，可返回一个每次读取都调用 `player.getExistingData(MANA).orElse(0)` 的视图。

高频查询在服务端创建一次缓存，保存在使用者的字段中。以下代码假设使用者为 TileEntity，target 为邻居坐标。

```java
var cache = BlockCapabilityCache.create(HeatApi.HEAT, serverWorld, target,
        Direction.UP, () -> !this.isInvalid(), () -> this.connectionDirty = true);
```

在所属世界线程调用 `cache.getCapability()`。未加载区块返回 null，空结果也会缓存。区块装卸、方块或元数据变更、方块实体替换会使缓存失效。如果模组自身状态变化使原视图不可用或新增了可用能力，调用 `world.invalidateCapabilities(pos)`。附件数值更新不会自动发出失效通知。

首次查询后才开始通知。重复失效只通知一次，下次查询后重新启用。回调中只标记状态，等下一次 tick 再查询。有效性检查返回 false 后缓存永久失效。世界仅弱引用监听器，直接使用 `registerCapabilityListener` 时需自行保存监听器。

## 管理员排查

```text
/fish capabilities list
/fish capabilities providers example:heat
/fish capabilities inspect block 8 64 8
/fish capabilities inspect player LampProbe
/fish capabilities inspect entity 42
/fish capabilities inspect hand
/fish capabilities dump
```

inspect 仅列出目标对应的注册候选，不执行提供者，也无法判断特定方向是否可用。方块查询限已加载位置。hand 需要玩家持有物品。

dump 默认写入 `debug/capabilities/`，可用 `-Dfish.capabilities.reportDir=路径` 调整。index.json 记录类别、ID、接口、上下文和代理标记。providers.json 按目标列出模组和从 1 开始的顺序。conflicts.json 列出同一目标、同一能力的第二个及后续提供者。多方注册可以是正常的回退链，结合 providers.json 查看完整顺序。

## 验收

`sh gradlew checkCapabilitiesRelease` 覆盖模组共存、临时存档重开和本机双客户端连接。使用 `sh tests/worldgen-loom/release.sh` 追加 intermediary 和 Yarn 两种映射的外部工程编译、数据生成、打包及启动验证。测试使用临时游戏目录，双客户端需要图形环境。
