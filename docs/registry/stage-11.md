# 第十一阶段 · 注册表编解码

目标是让模组用同一份类型声明读写 JSON，并在当前注册表中取得阶段 10 已绑定的引用。11.0–11.4 已实现，11.5 已接入注册表协议头。当前只提供 JSON 上下文，未更改协议 9 或世界格式 8。

## 从铜锭开始

用一个测试模组声明材料需求。只验证解析和匹配，暂不改动 MITE 合成逻辑。

```json
{
  "input": "#mite:ingots/copper",
  "count": 2
}
```

```java
record MaterialRequirement(HolderSet<Item> input, int count) {
    static final MapCodec<MaterialRequirement> CODEC = RecordCodecBuilder.mapCodec(instance ->
        instance.group(
            RegistryCodecs.homogeneousList(Registries.ITEM)
                .fieldOf("input").forGetter(MaterialRequirement::input),
            Codec.intRange(1, 64).fieldOf("count").forGetter(MaterialRequirement::count)
        ).apply(instance, MaterialRequirement::new));
}
```

1–64 仅为测试规则。用同一份 JSON 分别在仅有内置铜锭和装有外部铜锭模组的环境中解析。第二次应同时匹配两种铜锭。写回时保留标签名，再次加载时按当时的成员解析。显式列表 `["mite:copper_ingot"]` 始终只匹配内置铜锭。

## 来源和边界

| 来源 | 采用范围 |
| --- | --- |
| Mojang DataFixerUpper（DFU） | 直接使用 Codec、MapCodec、RecordCodecBuilder、DataResult、JsonOps。暂不启用世界数据升级 |
| 1.21.1 原版 resources、tags、core | ResourceLocation 沿用本项目的 Identifier 名称。参考 ResourceKey、TagKey、Registry、RegistryOps、RegistryFixedCodec 和 RegistryCodecs |
| 1.21.1 原版 network.codec | StreamCodec 和组合方法。先适配现有包读写，暂不移植整套缓冲区 |
| NeoForge | NeoForgeStreamCodecs 的连接感知、扩展组合等按后续调用需求引入。本阶段无 NeoForge 运行时依赖 |
| FishLoader | 父加载器与 Knot 隔离、资源来源诊断、协议 9 和世界格式 8 的兼容测试 |

## 实施顺序

### 11.0 先验证依赖与分发

分发包引入 DFU 8.0.16 和 SLF4J API，复用已打包的 Gson、Guava 和启动库 fastutil。LaunchClassBlocker 将 com.mojang.serialization 和 com.mojang.datafixers 交给父加载器。独立编译的外部测试模组在客户端和服务端检查 Codec 的类加载器，并通过 MapCodec 读写材料规则。

### 11.1 只解析名字

增加 Identifier.CODEC、ResourceKey.codec、TagKey.codec 和 TagKey.hashedCodec。普通标签键使用裸名称，带井号的形式要求一个前导 #。沿用 Identifier 的默认命名空间。非法输入返回 DataResult 错误。此层可在注册前使用，不查游戏静态表。

### 11.2 解析注册项

在 Registry 增加 byNameCodec() 和 holderByNameCodec()。绑定具体表时可直接使用 JsonOps。解码按名称查表，必须返回已有对象或已有引用。编码拒绝未注册值、无键的直接 Holder 和来自其他表实例的引用。用同键但不同实例的两个表验证归属。持久化始终写名称，禁止回退到运行时数字 ID。

### 11.3 解析集合并完成材料示例

为只持有注册表键的静态声明提供最小 RegistryOps 查询上下文。由调用者通过 `RegistryOps.json(BuiltInRegistries.ITEM)` 显式注入已冻结且完成标签绑定的表。先支持 RegistryFixedCodec 和 RegistryCodecs.homogeneousList(key) 的引用形式。暂缓内联对象和动态注册表。

| input | 预期 |
| --- | --- |
| `"#mite:ingots/copper"` | 返回现有 Named 集合，保留标签身份 |
| `"mite:copper_ingot"` | 单成员直接集合 |
| `["mite:copper_ingot", "example:copper_ingot"]` | 按输入顺序解析引用 |
| 缺少上下文、未知条目、未知标签、数组中混入标签 | 返回错误，拒绝整条材料规则 |

区分已绑定的空标签和不存在的标签。编解码器报告缺失的注册项及其列表下标。资源读取方负责补充模组、文件和字段路径。测试 count 缺失、越界和列表中第二项不存在。消费方拒绝部分成功结果。

### 11.4 对照现有标签加载器

标签定义文件和材料规则处于不同生命周期。TagLoader 必须先读出未解析的名称，再合并多个来源、检查嵌套和循环，最后统一绑定。不能在读定义时调用依赖已绑定标签的集合 Codec。

TagFile.read 使用严格的 JsonReader 检查重复字段、未知字段和布尔类型，再使用 TagFile.CODEC 与 TagEntry.CODEC 解码。失败时重新定位到具体的 $.values[i]，由 TagLoader 补充模组和文件。切换前后使用同一批合法与非法样例回归，覆盖 replace、required、可选缺失项、嵌套循环和来源定位。

### 11.5 独立验证网络编解码

协议 9 的 RegistryLayout 通过 StreamCodec.IO 适配 DataInput 和 DataOutput，保留 IOException。前四字节是大端协议标识 0x46485709，随后是 32 字节原始摘要。读取时先检查协议号，再读取并检查摘要。此处没有字符串和对端提供的长度。后面的方块、物品、统计与实体槽位仍沿用原来的顺序和边界检查。

StreamCodec 提供 of、ofIO 和 map。当前没有 Netty 缓冲区或完整的原版 ByteBufCodecs。HighwayNetworkProbe 对照旧写法检查协议头字节，覆盖截断、错误版本、摘要差异及非法槽位。

## 回归命令

```sh
sh gradlew --offline :builtins:fish-highway:test :checkBuiltinIndex :checkDistribution
sh gradlew --offline :launchTest --tests '*LaunchTest.highway*'
```

保留现有配置系统、存档、合成和熔炼行为。材料规则只存在于外部测试模组中。
