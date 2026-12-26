# 11J Fish Loom 的 runData 接入

目标是让使用 `fish-loom` 的外部模组工程直接运行 FishLoader 的数据生成器。先用一个普通 JSON 提供器验证，再接入 11F 地形数据。整个流程无需启动 MITE 或创建世界。

## 模组端

在现有 `fishLoom` 扩展上提供可选的 `dataGeneration(Action)`。调用后注册任务和源集。单模组工程无需填写 ID，默认运行发现的全部入口。下面是Groovy DSL。

```groovy
fishLoom {
    dataGeneration {
        modId = 'example'
    }
}
```

- `src/main/java` 放运行时使用的 ID、类型和公共定义。
- `src/datagen/java` 放 DataEntrypoint 实现和提供器。首版沿用 [现有服务文件约定](datagen.md#接入)，服务文件放在 `src/datagen/resources/META-INF/services/`。
- `src/main/resources` 放手写资源，同时作为默认的 --existing 根。
- `build/generated/datagen` 放生成资源。打包仅合并其中的 data/ 和 assets/，与手写资源重名时报告冲突。生成器类、服务文件和缓存不进入模组 JAR。

| 任务 | DataMain 参数 | 行为 |
| --- | --- | --- |
| runData | --all | 同时生成两侧资源 |
| runServerData | --server | 只运行服务端提供器，包括 worldgen |
| runClientData | --client | 只运行客户端提供器，包括语言文件 |
| checkGeneratedResources | --all --validate | 只读验证已有输出，缺失或过期时报错 |

沿用 FishLoader 的 -PdataMod、-PdataOutput、-PdataExisting。命令行优先于 DSL。支持额外的 existingResources 目录列表，逐个传 --existing。筛选模组只限制 gatherData，所有已发现入口仍会 bootstrap。指定临时输出或单模组筛选时，避免用局部结果替换默认发行资源。

## 接入位置

1. **Loader 元数据**。在 FishLoader 的 gradle/runtime-metadata.gradle 里为 runtime.json 增加可选顶层对象 `datagen`，含协议版本 1 和 DataMain 全类名。保留现有 client/server 主类及能力字段。验证发行 JAR 有对应入口。Fish Loom 的 FishLoaderRuntime 和 FishLoaderProvider 解析此对象。旧 Loader 缺字段时仍可普通构建和运行，显式启用数据生成时在编译提供器前提示所选版本缺少该能力。协议版本独立于 Loader 版本。
2. **Loom 任务**。由 FishLoomExtension 启用独立 FishDataGeneration 配置，用 Java 工具链和 JavaExec 直接调用 metadata 指定的主类，开启 java.awt.headless。FishLaunchConfiguration 对非客户端默认选择服务器，FabricApiDataGeneration 依赖 Fabric API 专有参数，两个入口都不用于 Fish 数据生成。IDE 首版直接运行 Gradle 任务。
3. **依赖隔离**。使用 fishLoaderNamed 和 fishRuntimeLibraries，后者已有 fastutil 处理。另加 datagen 输出、main 编译类目录和显式 datagen 依赖。首版未自动加入游戏类，提供器应使用独立数据定义。避免混入原始 Loader、图形原生库、游戏启动器及其余模组的开发服务。主工程的静态初始化若依赖游戏环境，应把数据定义拆到无游戏副作用的公共类。
4. **构建顺序**。启用后默认让 processResources 依赖全量生成。datagen 只依赖 main 的编译类目录，不能依赖 main.output、classes 或完整 main.runtimeClasspath，否则会经 processResources 形成环。手写资源直接读源目录。预期顺序如下。

```text
compileJava → compileDatagenJava ─┐
processDatagenResources ─────────┴→ datagenClasses → runData → processResources → jar → remapJar
                                                 └→ checkGeneratedResources
```

同一输出目录的任务应串行。单侧运行后，全量构建仍须补齐两侧。若启用临时输出或筛选参数，会拒绝同次请求发行打包并提示分开调用。校验不依赖生成，CI 检查已提交资源时单独调用校验任务。生成和校验同时请求时明确执行顺序。

## 边界与验收

- 首版默认使用 build 目录，clean 后能从零重建。若项目选择提交 src/generated/resources，需考虑 HashCache 的同级清单。未带清单的不同内容文件会被视为非托管文件，禁止静默覆盖。只读验证在无清单时也不能识别所有废弃文件。
- L1 验证元数据兼容性和入口类存在性。L2 用 Fish Loom 的 Gradle 测试工程验证四个任务、服务发现、缺失入口和单侧隔离。L3 验证 clean build、重复构建、修改提供器、资源冲突、校验失败不写盘，以及最终 remapJar 内容。
- L4 使用本地发布的 Loader 和 includeBuild 引入 Fish Loom，在 MCP 与 Yarn 开发环境各跑一个外部模组。复用世界生成示例，读取发行模组 JAR 的数据并执行内存区块测试。检查 runData 任务图不依赖 prepareFishClientRuntime、prepareFishServerRuntime 和客户端资源包准备。保留原有 runClient、runServer 和 Fabric API 的 runDatagen 行为。

## 12E 独立模组综合验收

在 FishLoader 根目录执行 `sh tests/worldgen-loom/check.sh --offline`。默认使用同级 fish-loom，可通过 LOOM_DIR 指定绝对路径。离线执行需要缓存两套映射和构建依赖。首次准备依赖时可去掉 --offline。

脚本在 build/worldgen-loom.* 下创建独立 Gradle 工程和临时 Maven 仓库，仓库只放本次构建的 Loader 发行 JAR 和 POM。示例的四个扩展、PackCheck 与模组入口放在 main，数据提供器和服务声明放在 datagen。对 intermediary:196 和 yarn:196+build.1 分别执行 clean remapJar，保留 worldgen-intermediary.jar 和 worldgen-yarn.jar 供检查。该脚本不向远程仓库发布。

每轮用 -PworldgenModJar 指定本次打包的模组执行 worldgen 启动测试。检查 JAR 包含四个扩展及对应 JSON，排除数据提供器和服务声明。客户端、服务端和双模组探针通过 ModContainer 读取资源并生成内存区块。无模组探针检查 MITE 原生成器采样。这里没有建立游戏存档，采样也不代表完整存档对比。

日常可用 `sh gradlew checkWorldgenPacks launchTest --tests 'org.moddedmite.fishloader.LaunchTest.worldgen*'` 验证目录重载和本地测试模组。该命令无需独立 Loom 工程。

## 双维度示例

[WorldgenData](../../src/datagen/java/example/WorldgenData.java) 将两个类型和两个维度交给同一个服务端注册表提供器。每个注册表调用一次 `builder.add`，在回调内部调用多次 `ctx.register`。生成路径为 `data/example/dimension/{basin,ridge}.json` 和 `data/example/dimension_type/{midnight,sky}.json`。打包时需要包含这两个顶层目录以及 `worldgen/`。环境色、天体角和环境亮度由登录协议同步。

`sh tests/worldgen-loom/check.sh --offline` 会比较两种映射的输出字节、检查服务端提供器归属，并在双端运行重映射后的模组。要验证真实区块、传送和重连，使用[完整发行检查](release.md)。要让模组实际创建维度，请按[维度接入说明](dimensions.md) 注册存档工厂。
