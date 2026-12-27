# 阶段 50 · GameTest 与模组测试框架

阶段 50 实现与设计目标。目标是让模组作者能在独立测试模组里写一个用例，通过 Gradle 启动 R196 测试服，得到可定位到模组、用例、tick 和坐标的结果。首版面向专用服务端，普通启动不发现用例、不创建测试世界。沿用现有 launch、live 测试。

## 两种入口，一个执行器

- **GameTest** 负责环境、场地、时间和断言。测试模组可以直接监听 Mod 总线的 RegisterGameTestsEvent，登记环境与世界用例，无需依赖上层框架。
- **模组测试框架** 负责发现、分组、启停、事件监听和结果。参考 NeoForge 26.4.x 的 Test.asGameTest() 与 GameTestRegistration.register，把带世界逻辑的测试转换成同一批 GameTest。普通断言和纯事件用例无需申请场地。
- 底层和上层分别打包成开发依赖 fish-gametest、fish-testframework，后者依赖前者。用例放在单独的测试模组或源码集，避免正式模组入口在缺少开发依赖时引用测试类。正式发行包不捆绑示例或测试执行器。

## A–C 注册与启动

- **A** 从 tasks.gradle 的 prepareHighwayLive 复用服务端类路径和游戏路径准备，按 tools/dimensions_live.py 的方式启动独立进程，使用全新工作目录、回环地址、临时端口和固定种子。启动器显式开启测试模式，禁止复用玩家存档。首个里程碑是运行一个空场地用例并自动停服。
- **B** 在测试模组初始化完成后、首次执行前通过 Mod 总线发布一次 RegisterGameTestsEvent。支持 registerEnvironment、registerTest，保存来源模组和命名空间 ID。收集后统一校验重复 ID、环境引用、模板和参数并冻结。R196 首版用会话内注册表，不将测试 ID 写入存档或联机注册表。
- **C** 以 GameTestInstance、TestData 描述执行函数、环境、场地、setupTicks、timeoutTicks、required、manualOnly、attempts 和 requiredSuccesses。区分组与批次，组用于筛选，批次控制环境准备与还原。固定批次和用例顺序，显式拒绝不支持的参数。

## D–F 场地与调度

- **D** 提供 EmptyTemplate（默认 3x3x3，可选地板）与 Java 模板构建器。统一相对坐标、绝对坐标、四向旋转和边界检查。先支持方块与元数据，方向性方块需有对应旋转规则。首版暂缓现代结构文件、结构方块和可视化编辑。
- **E** 在 ServerStartedEvent 后准备队列，通过 ServerTickEvent.Post 在主线程串行推进。按准备场地、等待 setupTicks、调用用例、逐 tick 检查、清理的顺序执行。timeoutTicks 从调用用例开始计算，进程另设超时，防止服务端卡死。
- **F** 复用阶段 49 临时区块票。每次尝试分配新场地并留缓冲区，释放测试实体、掉落物、模拟玩家状态、延迟回调、事件监听和区块票。批次结束还原环境，清理失败中止进程。新场地无法隔离全局静态状态，需重启、存档重开或跨维度的场景继续使用现有 live 探针。

## G–I GameTestHelper 与执行语义

- **G** GameTestHelper 支持 absolutePos、relativePos、setBlock、assertBlockPresent、读取方块实体、生成与查找实体。ExtendedGameTestHelper 增加容器内容、掉落物和玩家交互断言。采掘、使用和攻击走阶段 49 FakePlayer 的真实操作路径，涉及在线玩家连接的测试保留在登录探针。
- **H** 支持 runAfterDelay、runAtTickTime、succeedWhen、succeed、fail 和 startSequence。用例函数返回后继续等待显式结果。只有等待条件中的 GameTestAssertException 可以下一 tick 重试，其他异常立即失败。失败记录最后一次断言、相对及绝对位置与异常栈。
- **I** 默认一次尝试、一次成功，校验 1 ≤ requiredSuccesses ≤ attempts。成功数达标或剩余次数已无法达标时结束。重试重建场地和监听范围，保留每次结果。manualOnly 默认跳过，非必测用例失败仍出现在报告中。

## J–L 模组测试框架

- **J** 提供 TestFramework、Test、DynamicTest、TestListener。每个框架按模组显式登记测试类，支持 @TestHolder、@ForEachTest、@GameTest、@EmptyTemplate。先按侧过滤再加载类，校验方法签名及重复 ID。优先支持静态方法接收 DynamicTest 或 GameTestHelper，避免扫描整个类路径。
- **K** 区分启用状态与 Test.Status（NOT_PROCESSED、PASSED、FAILED）。whenEnabled、whenDisabled、eventListeners、pass、fail 管理一次运行。普通断言可立即完成，事件用例必须有截止 tick。让运行期监听器在用例结束时注销，注册阶段事件沿用启动探针，不重放。
- **L** DynamicTest.onGameTest 通过 asGameTest 转换并在 B 阶段登记。执行前启用，完成后禁用，重试期间只记录尝试结果，最终结果只发布一次。临时监听器在触发实际操作前安装。若用例已报告失败，后续成功回调不能覆盖失败。

## M–O 工具链与交付

- **M** FishLoader 仓库提供 gameTest 任务，支持按模组、组、用例 ID 筛选与仅列举。外部模组复用 fish-loom 的 FabricApiTesting 服务端 runGameTest 配置与独立源码集，明确适配现有 fabric-api.gametest 开关，额外校验测试运行时和隔离目录。关闭客户端测试，避免重复定义任务。仓库验证与外部模组示例分别验收。
- **N** 输出控制台摘要和 JUnit XML，保留失败日志与临时目录。必测失败、筛选无匹配、启动异常、进程超时、清理失败或缺少完整报告都返回非零。区分测试失败、跳过与运行器故障。按用例计数，重试信息附在同一个用例下。
- **O** 最小示例覆盖直接注册的延迟方块断言、注解注册的 FakePlayer 采掘与事件观察。额外用一次预期超时验证下一例没有残留监听或延迟任务，故障示例不进入默认成功套件。检查普通启动和发行包不携带测试模组，补充开发依赖、任务与迁移说明。

## 目标写法

示例展示同一用例如何组合框架分组、空场地和延迟断言。

```java
@TestHolder(value = "stone_after_delay", groups = "blocks")
@GameTest(timeoutTicks = 40)
@EmptyTemplate("3x3x3")
static void stoneAfterDelay(DynamicTest test) {
    test.onGameTest(helper -> {
        helper.setBlock(1, 1, 1, Block.stone);
        helper.runAfterDelay(2, () -> {
            helper.assertBlockPresent(Block.stone, 1, 1, 1);
            helper.succeed();
        });
    });
}
```

实施顺序为 A–I 先跑通直接注册，再由 J–L 接入注解与动态用例，最后 M–O 验证外部模组接入及报告。客户端 GUI 自动化、人工确认界面和完整 NeoForge 测试管理界面留待后续。

## 运行与接入

在 FishLoader 根目录执行 `sh gradlew gameTest`。可选参数为 `-PgameTest.mod=game_example`、`-PgameTest.group=interaction`、`-PgameTest.id=game_example:harvest`、`-PgameTest.list=true`。每次运行使用 build/gametest/runs 下的新目录，保留 results.xml、日志和世界。手动用例通过完整 ID 选择。

外部项目使用包含 gameTests 方法的 fish-loom，将 build/gametest/mods 下两个 fish-*.jar 放入项目 libs，按 tests/gametest-loom/build.gradle 配置 fishLoom.gameTests 和 gametestImplementation。测试模组放入 src/gametest/java 与 src/gametest/resources，声明 fish.mod.json 和 main 入口。在入口中调用 new TestFramework("模组ID").register(测试类.class)。执行 runGameTest，启用此配置后 check 也会执行。完整示例可运行 sh tests/gametest-loom/check.sh，使用 R196 intermediary 映射。

首版边界如下。

- 旋转作用于坐标，方块元数据由模板作者按朝向提供。Java 模板由 GameTestTemplate 的构建回调实现。自定义批次必须显式注册环境。
- 只登记专服可加载的测试类。TestHolder.server=false 跳过方法，无法屏蔽类加载时引用的客户端类型。ExtendedGameTestHelper 通过 helper() 访问基础能力。
- DynamicTest 的启停跟随每次尝试。普通测试需显式 pass 或 fail。使用 eventListeners().addTemporaryListener 添加本次运行的监听器。超时清理示例以第一次必然超时、第二次成功验证重试隔离。
- 场地按次分配，玩家使用独立实例，清理追踪的生成实体与附近掉落物。直接修改世界全局状态的测试需要自行登记 onEnd 或环境还原动作。当前没有全世界快照回滚。
