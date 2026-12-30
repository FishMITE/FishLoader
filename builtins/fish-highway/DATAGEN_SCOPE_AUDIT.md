# Datagen 迁移范围审计

以 FishLoader 4919fe0b、fish-loom 3d89b6b0 和本地 NeoForge 26.4.x 为基准。检查了本轮新增 Java 类型的仓库内引用、构建入口、导出清单、测试与下列运行路径。外部 Mod 和反射调用不在静态引用的证明范围内。

## 本轮收缩

| 类型 | 调用关系与决定 |
| --- | --- |
| ChatFormatting、TextColor | 只有类型之间的依赖、导出与颜色测试。包描述仍保留原始结构，尚无 Component 展示链。移除两类及其导出。保留 R196 EnumChatFormatting 和原映射。 |
| FilePackResources | 上游 DataGeneratorConfig.createResourceManager 对 existingPacks 使用 PathPackResources。这里 Loader 也已提供挂载根。移除独立打开 ZIP 的类、导出和专属测试。目录与无目录项 JAR 共用的读包测试保留，并验证管理器关闭后文件系统仍归 Loader 所有。 |
| ExistingFileHelper | 以前只有真实注册入口传入资源管理器。独立入口会把被高优先级包过滤的文件当成存在。拆开资源管理器和注册表的设置，两个入口均先查本批产物，再通过对应端的管理器查资源。协议 3 统一启动后，两种入口都使用真实注册表和 Loader。 |

上述三个删除的类型属于公开 API 差异。直接依赖这些类型的第三方源码和二进制需要调整。若将来支持包标题或独立归档，按实际调用点重新对照上游实现。没有改变游戏侧资源加载方式。

## 已有消费者的重构判断

### 资源和版本

- [ResourcePackLoader](src/main/java/net/neoforged/neoforge/resource/ResourcePackLoader.java) 对单根用 PathPackResources，多根用 FixedPathPackResources。多根表达同一个包，覆盖层和过滤规则按包生效。拆成多个包会改变资源栈。保留两种读取器。
- StringRepresentable 还被 PermissionLevel、EnumArgument、StringRepresentableArgument 使用。保留公共类型和名称、压缩 ID 编解码。不要让 fish-resource 反向依赖 Highway 的注册表编解码器。
- SharedConstants 的当前版本供覆盖层选择、KnownPack.vanilla 和 Cached 使用。DetectedVersion 提供 R196 默认值与专用元数据读取。保留统一入口，暂不扩展世界版本迁移。若要与 Loader 合并，先核对版本 ID、协议、数据系列及包格式四项来源，不能用 Mod 版本号代替包格式。
- 游戏重载另有世界包选择、读取限制、来源诊断和失败回滚。暂不与生成流程合并，详见[资源审计](RESOURCE_LOADING_AUDIT.md)。

### 注册表和组件

- [RegistryBootstrap.begin](src/main/java/org/moddedmite/fishloader/builtin/highway/game/registry/RegistryBootstrap.java) 共享注册、冻结和状态初始化。上游 CommonModLoader.begin 中 runPostRegistrationTasks 位于 datagen 分支之前，其中包括 RecipePropertySetManager.init。保留生成时的配方属性事件。游戏重载、网络和默认组件首次应用仍留在 startGame。
- [NativeItemDefaults](src/main/java/org/moddedmite/fishloader/builtin/highway/game/item/NativeItemDefaults.java) 的原生值、显式声明和应用后的 Holder 组件分别供原版变体、修改器和物品栈使用。RegistryLayout 和 ItemStackMixin 也依赖该区分。合并成单张当前值表会丢失变体继承信息。保留绑定前可编码的 ItemStackTemplate，避免生成时提前绑定。
- FishLoom 的注册检查、生成及复验已共用真实注册环境，各自启动独立进程。删除 registrationLookup、依赖清单和按命名空间推断 Mod 存在的分支。外部验证结果见[迁移进度](DATAGEN_MIGRATION.md)。

### 生成与发布

- [DataMain](src/main/java/org/moddedmite/fishloader/builtin/highway/game/datagen/DataMain.java) 负责一端的启动、目标选择和事件派发。生成器统一交给 DataGeneratorConfig.makeGenerator 和 runAll。Cached 与 Uncached 都把实际 PackOutput 交给 WorkerOutput，保留条件、子包引用和文件归属。已删除独立的 runProviders 调度。
- HashCache 只清理单端工作目录。每次执行 Provider 都收集本批引用，即使没有写入。合并两个 Mod 的缓存测试在第二次运行前移除依赖，验证引用检查仍会失败。缓存命中时核对磁盘内容，用于恢复无缓存运行或生成中断后的旧哈希。
- SharedOutput 不再缓冲每个 Provider 的生成内容，只按已校验的清单读取双端产物。保留冲突检测、手写文件保护及失败回滚。检查任务不写发布目录。
- 注册项按 R196 已声明的层进行多表检查。完整分层依赖实际的世界与可重载 bootstrap，差异见[迁移进度](DATAGEN_MIGRATION.md)。
