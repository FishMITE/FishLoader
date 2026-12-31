# Fish Highway 环境属性 EA0–EA10

## EA0 审计与边界

参照本地 NeoForge 26.4 的 `net.minecraft.world.attribute`、`world.timeline`、`data.worldgen.DimensionTypes` 和 26.4.1 内置数据。R196 原有的客户端维度外观投影只含天空、雾和太阳等静态值。此前 `WorldMixin` 只在服务端创建采样器，时间轴和时钟注册表未加入网络传输。

现在两端都能查询环境。R196 自然刷怪、区块初始动物和使用环境日程的 Brain 已经消费相应属性。读取天空光照不会改写方块光照。原生生物继续沿用自身 AI。EA6–EA9 接入了镜头、音效、粒子和部分宿主玩法。下表列出实际消费范围。

## EA1–EA3 属性与采样

[EnvironmentAttributes](src/main/java/net/minecraft/world/attribute/EnvironmentAttributes.java) 定义 52 个内置属性，[AttributeTypes](src/main/java/net/minecraft/world/attribute/AttributeTypes.java) 定义 15 种值类型。RGB 和 ARGB 分别使用 JOML 的 `Vector3fc` 和 `Vector4fc`。数据包可继续用十六进制颜色。整数类型为 `AttributeTypes.INTEGER`。

```java
var level = (ILevelExtension) world;
var environment = level.environmentAttributes();
float light = environment.getDimensionValue(EnvironmentAttributes.SKY_LIGHT_LEVEL);
var fog = environment.getValue(EnvironmentAttributes.FOG_COLOR, new BlockPos(x, y, z));
```

[EnvironmentAttributeSystem](src/main/java/net/minecraft/world/attribute/EnvironmentAttributeSystem.java) 在构建时折叠开头连续的常量层。维度值按 Tick 缓存，有位置层的属性按坐标采样。位置层后的时间轴仍会按 Tick 缓存关键帧参数。值域在解码时校验，在整条链计算后限制。重载或重新绑定会更换采样器，Mod 应在使用时从世界取当前实例。

维度与群系共用 `EnvironmentAttributeMap`。群系只接受位置属性。示例为维度定义中的两个字段。

```json
{
  "attributes": {
    "minecraft:visual/fog_color": "#305080",
    "minecraft:visual/cloud_height": {"modifier": "add", "argument": 16.0}
  },
  "timelines": "#minecraft:in_overworld"
}
```

Java 生成维度时使用 `DimensionType.Builder.attributes(EnvironmentAttributeMap)`。自定义粒子类型需实现 `ParticleType.codec()` 以解析环境属性中的选项。内置滴水和滴岩浆使用宿主的 `EntityDropParticleFX`。R196 的音效引用可按 ID 直读，床规则保留完整错误消息数据，黑暗条件沿用宿主昼夜判断。

## EA4 维度、时间轴与天气

[TimelineReload](src/main/java/org/moddedmite/fishloader/builtin/highway/game/reload/TimelineReload.java) 依次应用属性默认值、维度、当前位置的群系、选中时间轴和天气。可降水世界读取宿主雨量与加权雷暴强度。直接查询使用所在位置的群系。传入空间权重时，仅声明空间插值的属性使用加权结果。

| 世界 | 默认时间轴 |
| --- | --- |
| R196 主世界 | `#minecraft:in_overworld` |
| 地狱 | `#minecraft:in_nether` |
| 末地 | `#minecraft:in_end` |
| MITE 地下世界 | 保持宿主行为，无 26.4 对应维度 |
| Highway 自定义维度 | 维度声明的时间轴 ID、列表或标签 |

[内置数据](src/main/data/minecraft) 包含两个时钟、四条时间轴和四个时间轴标签。给主世界追加时间轴时，可在 `data/minecraft/tags/timeline/in_overworld.json` 写入 `{"values":["example:season"]}`，并在 `data/example/timeline/season.json` 提供定义。服务端显式调用 `bindTimelines` 会替换该世界的选择。维度定义和可重载注册表分阶段加载，因此维度保存标识符或标签，重载后重新解析 Holder。

## EA5 同步

世界时钟和时间轴随现有注册表快照一起替换。群系、时间轴、维度只传输标为 `syncable` 的属性。集成客户端共享进程，也在构建采样器时过滤。客户端请求未同步属性会读到默认值。

[EnvironmentSync](src/main/java/org/moddedmite/fishloader/builtin/highway/game/network/EnvironmentSync.java) 通过 Highway 的 `fish:environment` 在登录、切维度、重绑和重载后发送当前维度的基础属性、天气开关、时间轴选择及钟值。之后每 20 Tick 校正钟值。客户端按本地世界时间差与速率推进，暂停的时钟速率为零。宿主仍负责天气与世界时间。默认时钟跟随宿主时间，Mod 可用 `bindClock` 绑定自己的 `ClockInstance`，通过 `clockManager()` 读取。自定义时钟的持久化由提供方管理。

## EA6 空间和帧间采样

[EnvironmentAttributeProbe](src/main/java/net/minecraft/world/attribute/EnvironmentAttributeProbe.java) 每个视点保留一个实例。在客户端 Tick 更新位置，在渲染帧按 partial tick 取值。位置使用不可变的现代 Vec3，坐标为相机眼睛位置。

```java
var probe = new EnvironmentAttributeProbe();
// 每个逻辑 Tick
probe.tick(world, new net.minecraft.world.phys.Vec3(x, eyeY, z));
// 每帧
var sky = probe.getValue(EnvironmentAttributes.SKY_COLOR, partialTick);
// 不再使用这个视点时
probe.reset();
```

`GaussianSampler` 在四格网格上采样 6×6×6 个点。`SpatialAttributeInterpolator` 按来源对象合并权重，每个来源对同一基础值单独应用修改器，再依属性类型插值。R196 没有统一的现代 BiomeResolver，采样回调直接返回群系属性表。客户端未加载的位置使用空属性表。换世界、切换镜头或重建采样器时丢弃旧帧数据。

## EA7–EA9 宿主消费范围

| 入口 | 已接入的行为 | R196 边界 |
| --- | --- | --- |
| [EnvironmentSky](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/EnvironmentSky.java) | 天空色、晨昏色、日月星角度、月相、星光亮度、云高度和 RGBA | 继续使用宿主天空几何、特殊月亮贴图和天气遮挡 |
| [EnvironmentLight](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/EnvironmentLight.java) 和 LiquidFog | 空气雾色和起止距离、天空雾终点、水下雾色和距离、天空光照强度 | 空气雾受原有视距上限约束。配置水下雾距后用线性雾。保留流体、方块和事件回调 |
| [ClientEnvironment](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/ClientEnvironment.java) | 环境粒子每 Tick 在半径 16 和 32 各采样 667 次，按位置和概率选择粒子 | 复用 ClientParticles、粒子设置和已注册的工厂 |
| [EnvironmentAudio](src/main/java/org/moddedmite/fishloader/builtin/highway/game/client/sound/EnvironmentAudio.java) | 循环音 40 Tick 淡入淡出、随机附加音、亮度累积的情绪音、创造和水下音乐选择、曲间延迟及音量 | 使用现有 sounds.json 和 Paulscode。默认洞穴音由宿主播放。未提供对应资源的现代曲目不会自动获得声音 |
| World 与 [流体](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/EnvironmentFluids.java) | 有天光维度的天空暗度取整为 15 减 SKY_LIGHT_LEVEL，水桶放水蒸发，岩浆调度和流动步长 | 保留宿主单独计算的晴天暗度，不改写区块光数据 |
| [玩法](src/main/java/org/moddedmite/fishloader/builtin/highway/game/mixin/EnvironmentGameplay.java) | 怪物日晒判定、火焰烧尽和蔓延、雪傀儡热伤害、床使用爆炸和入睡及设置重生点 | 保留头盔、雨水、雪迹、床附近敌人、饥饿、室外和地狱群系检查。主世界原生床仍允许白天躺下 |

未配置相关属性时保留宿主判断。R196 没有对应的现代光照着色器、独立云雾通道、草床、重生锚、袭击与多种现代生物。这些属性仍可供 Mod 查询。尚未接入独立光源染色、天空遮挡器、滴水石与萤火虫灌木、床离开销毁及现代错误组件显示。自定义音乐不代替旧版音频引擎，未迁移现代音乐偏好菜单。

## EA10 验证入口

- `EnvironmentAttributeSystemTest` 和 `EnvironmentSyncTest` 覆盖高斯权重、负坐标采样、独立修改器混合、Probe 重置、常量折叠、缓存、值域、颜色与修改器、天气、网络过滤及分数速率。
- `worldgenRoundTrip` 在新建和重开世界时验证主世界时间轴，另有自定义 Brain 日程重载检查。
- `worldgenMultiplayer --args=integrated` 与 `worldgenMultiplayer` 将主世界时钟暂停在 18000，检查客户端天空光照为 4、宿主天空暗度为 11、外部 Mod 的 Probe 太阳角为 180 度，服务端专属的巡逻属性保持客户端默认值。
