# R196 原生主世界群系替换

在 Mod 的共同初始化入口注册，客户端和服务端使用相同的标识符、原生槽位和替换规则。下面的示例让森林候选格有 15% 的概率变成林地，10% 变成平原。剩下 75% 保留森林。

```java
import net.fabricmc.api.ModInitializer;
import net.minecraft.BiomeGenBase;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;

public final class ExampleMod implements ModInitializer {
    static final class Grove extends BiomeGenBase {
        Grove(int slot) {
            super(slot);
            temperature = 0.7F;
            rainfall = 0.8F;
            minHeight = 0.1F;
            maxHeight = 0.3F;
        }
    }

    @Override public void onInitialize() {
        var grove = OverworldBiomes.register(Identifier.parse("example:grove"), 120, Grove::new);
        OverworldBiomes.replace(BiomeGenBase.forest, grove, 0.15F);
        OverworldBiomes.replace(BiomeGenBase.forest, BiomeGenBase.plains, 0.10F);
    }
}
```

- 120 是示例。请选用 0 到 254 中未占用的固定槽位，255 是 R196 的未初始化标记。工厂必须使用传入的槽位构造群系。存档在 `Data.FishHighway.OverworldBiomes` 中保存标识符到槽位的映射。删除已注册的群系或更换它的槽位会阻止该存档加载。
- 注册会提供最低优先级的 `worldgen/biome` 定义，并加入 `#minecraft:is_overworld`。可以用 Biome Modifier 调整生成列表。原生高度、表层、装饰器等由 `BiomeGenBase` 子类提供。单独添加群系 JSON 不会把它放进原生主世界。
- 来源限于 `GenLayerBiome` 输出的海洋、雪原、沙漠、森林、山地、沼泽、平原、针叶林和丛林。河流、岸边与丘陵在后续层生成。替换发生在放大前，最终面积比例会受后续层影响。
- 同一来源的目标按标识符排序，共享一次抽取，概率之和最多为 1。目标不会再次替换。种子和群系层坐标确定结果，不消耗原生随机数。修改规则需重启，已保存的区块保留原有群系，新旧区块交界可能有变化。
