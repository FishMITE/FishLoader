# 阶段 41A–H · 主菜单模组列表与配置入口

客户端内置模块 `fish-menu` 在主菜单第三行显示模组数量。统计来自 `Loader.getInstance().getAllMods()`，按注册顺序列出每个活跃容器一次，包含平台和内置组件，不重复计算别名。内置组件默认收起。搜索会自动包含收起的条目，可匹配名称、ID 或作者。方向键选择模组，Ctrl+F 聚焦搜索，Esc 依次退出配置列表、清除搜索或返回主页。

## 自定义配置界面

只在模组的客户端入口注册。示例中的 `WorkshopScreen` 由模组提供，继承 R196 的 `net.minecraft.GuiScreen`，关闭时调用 `mc.displayGuiScreen(parent)` 返回原列表。

```java
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.moddedmite.fishloader.api.event.ModEvents;

@Override
public void onInitializeClient() {
    ModEvents.container("workshop").registerExtensionPoint(
            IConfigScreenFactory.class,
            () -> (container, parent) -> new WorkshopScreen(parent));
}
```

每个模组对同一扩展类型只能注册一次。`hasExtensionPoint` 不会创建实例，`getCustomExtension` 首次查询时才调用提供者并缓存成功结果。每次点击配置按钮都会调用 `createScreen`，传入当前模组容器和列表页。自定义界面优先于文件列表，无须同时注册配置文件。

## 配置归属

- `ModEvents.container(id).getConfigs()` 列出该模组声明的所有新配置，包含未加载的 `SYNCED`。文件名、类型和已加载路径分别由 `getFileName()`、`getType()` 和 `getFullPath()` 提供。浏览不会加载或写入配置。
- `ConfigAccess.legacyFiles(id)` 列出加载器调用模组入口时同步注册的旧配置，包括 `createModConfig()` 和 `createConfig()`。入口外注册且归属未知的文件仍保留在全局 `ConfigAccess.files()`，不会根据文件名猜测归属。
- 未提供自定义界面时，单个可编辑文件直接进入编辑器。多个文件会先列出文件名、作用域和编辑入口。主菜单允许编辑已加载的 `CLIENT`、`LOCAL` 和旧配置。`SYNCED` 仅显示归属。没有配置的模组按钮置灰。

## 游戏内编辑器

原生页面复用 `fish-menu` 的背景、滚动条和输入控件，不依赖 Swing。原有 `fish-config-ui` 的命令入口保持独立。新配置自动使用 `ModConfigSpec` 的分组、翻译键、说明、范围及重启策略。旧配置遍历 `ConfigCategory` 和标准 `ConfigEntry`，包括范围项和需要重启的设置。自行实现读写的非标准 `Config` 节点不生成控件。

- Ctrl+F 可按名称、完整键路径或说明搜索。悬停查看默认值和生效条件。星号标记修改项。
- 点击布尔或枚举值切换选项，数字和文本打开输入页。列表页支持添加、选择替换、删除、移动和撤销。空列表建议使用带元素示例的 `defineListAllowEmpty` 重载，让编辑器区分数字和仅含数字的字符串。
- 单项重置和全部重置仅修改草稿。全部重置影响整个文件，包括搜索隐藏的项目。Ctrl+Z 或撤销按钮按操作回退。子页取消放弃本次输入，文件页有改动时退出会要求确认。
- 保存时仅提交当前文件变化的键。校验或写盘失败时保留草稿。生效顺序沿用[阶段 40](config-plan.md)，游戏重启提示优先于重新进入世界。

自动化覆盖见 `ConfigDraftTest` 和客户端启动探针 `ModListChecks`。实机验证使用隔离目录中的测试模组，覆盖中文自动缩放和英文 GUI 缩放 1。
