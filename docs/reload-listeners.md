# 服务端重载监听器

模组可以在游戏事件总线上订阅 `AddServerReloadListenersEvent`，读取模组和存档数据包中的自定义 JSON。打开存档和管理员执行 `/reload` 时都会运行。`DataMapLoader.reload()` 只刷新静态映射，不重新运行这些监听器。控制台也可用 `fish reload`，详见[管理和诊断](reload-plan.md#当前进度)。

## 读取一个价格表

在模组或[存档数据包](data-maps.md#存档数据包)中创建 `data/example/prices/copper.json`，写入 `{"price":12}`。下例读取最高优先级的定义。第一项监听器构建价格表，第二项检查价格是否在允许范围内。任何一步抛错都会中止本轮提交。

```java
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.resource.ContextAwareReloadListener;
import net.neoforged.neoforge.resource.ListenerKey;

@EventBusSubscriber(modid = "example")
public final class Prices extends ContextAwareReloadListener {
    public static final ListenerKey<Prices> KEY =
            ListenerKey.create(Identifier.parse("example:prices"));
    private static final Identifier CHECK = Identifier.parse("example:check_prices");
    private Map<Identifier, Integer> values = Map.of();

    @Override
    public void reload(ResourceManager manager) throws IOException {
        var ops = makeConditionalOps();
        var next = new HashMap<Identifier, Integer>();
        var files = manager.listResources("prices", id -> id.getNamespace().equals("example"));
        for (var entry : files.entrySet()) {
            var body = ops.filter(entry.getValue().readJson());
            if (body.isEmpty()) continue;
            var price = body.get().getAsJsonObject().get("price");
            if (price == null || !price.isJsonPrimitive() || !price.getAsJsonPrimitive().isNumber())
                throw new IOException("Missing numeric price in " + entry.getKey());
            next.put(entry.getKey(), price.getAsBigDecimal().intValueExact());
        }
        values = Map.copyOf(next);
    }

    @SubscribeEvent
    public static void register(AddServerReloadListenersEvent event) {
        var candidate = event.getServerResources();
        event.addRetainedListener(KEY, new Prices());
        event.addListener(CHECK, manager -> {
            for (var entry : candidate.getListener(KEY).values.entrySet()) {
                if (entry.getValue() < 0) throw new IOException("Negative price in " + entry.getKey());
            }
        });
        event.addDependency(KEY.getListenerId(), CHECK);
    }

    public static int price(Identifier file) {
        return ReloadableServerResources.current().getListener(KEY).values.getOrDefault(file, 0);
    }
}
```

在服务端进入世界后，调用 `Prices.price(Identifier.parse("example:prices/copper.json"))` 可得到 12。资源 ID 包含目录和扩展名。最高层的条件不成立时，示例跳过该文件。要自定义多层合并，可用 `getResourceStack(id)` 或 `listResourceStacks(directory, filter)` 从低到高遍历。每个资源提供 `sourcePackId()`、`open()` 和严格解析 JSON 对象的 `readJson()`。

## 顺序和可见性

- 每轮新建需要保留的监听器，使用同一个 `ListenerKey<T>` 查询。注册普通监听器用 `addListener`，它的实例不会保存在新版本中。重复 ID、重复实例、复用上一轮仍在使用的保留实例都会报错。
- `addDependency(first, second)` 要求两端已注册。跨模组依赖可以在较低事件优先级声明，先用 `getRegistry()` 检查可选依赖。检测到环会在执行前报告路径。同一时刻可执行的监听器按注册顺序运行。
- 默认在 `NeoForgeReloadListeners.DATA_MAPS` 之后执行。通过依赖排在它之前的监听器可以读取候选标签，此时静态映射尚未构建。标签文件自己的条件仍不能查询标签。
- 本轮的修改器、掉落表、原生配方和成就在所有监听器完成后统一编译。监听器内调用这些模块的运行时查询方法，会读到上次提交的结果。需要新定义时可在 `TagsUpdatedEvent.ServerDataLoad` 中读取。
- 注册阶段用 `event.getConditionContext()`。继承 `ContextAwareReloadListener` 后，`reload` 内可调用 `getContext()`、`getRegistryLookup()` 和 `makeConditionalOps()`。本轮查询在服务端线程有效，回调退出后这些辅助方法恢复空上下文。
- 在回调中用 `event.getServerResources()` 取得候选对象，只能查询已执行成功的保留项。游戏逻辑用 `ReloadableServerResources.current()` 查询已发布结果。没有活动存档时调用会抛出异常。关闭存档恢复基线时，`TagsUpdatedEvent.ServerDataLoad.getServerResources()` 返回 `null`。
- 监听器失败时框架丢弃候选标签、映射及监听器结果。请把构建中的结果保存在本轮实例里。框架无法撤销模组自行写入的静态变量、文件或外部服务。

Fish 当前使用同步的 `void reload(ResourceManager) throws IOException` 和只读 JSON 资源视图。NeoForge 的异步执行器、准备屏障和客户端资源监听器尚未接入。双模组示例见 [EventProbe](../tests/mods/highway/EventProbe.java) 和 [EventPeer](../tests/mods/event-peer/EventPeer.java)。


## 联机通知

订阅 `net.neoforged.neoforge.event.OnDatapackSyncEvent`。登录时 `getPlayer()` 返回加入的玩家，全服同步时返回 `null`。用 `getRelevantPlayers()` 遍历本次目标。事件在服务端安排同步后触发，客户端此时可能尚未确认。私有进度只发给所属玩家。不要在通知里再次触发重载。
