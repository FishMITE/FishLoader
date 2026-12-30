# FishLoader

FishLoader is a Mixin-based mod loader for Minecraft 1.6.4 with MITE R195 or R196. It requires **Java 25** and supports both the LWJGL 3 / SDL3 client and headless dedicated servers.

## Launch options

Add these options to your launcher's JVM arguments, for example `-Dfish.renderer=vulkan`.

| JVM argument | Purpose |
| --- | --- |
| `-Dfish.renderer=<mode>` | Select `opengl`, `vulkan`, or `auto` (Vulkan with OpenGL fallback). |
| `-Dfish.lwjgl3.hidpi=false` | Disable HiDPI rendering on macOS. |
| `-Dfish.vulkan.validation=true` | Enable Vulkan validation for debugging. |
| `-Dfish.vulkan.macPresenter=true` | Use Metal to present Vulkan frames on macOS. |
| `-Dfish.vulkan.offscreen=true` | Test offscreen Vulkan rendering on macOS with VSync off. |
| `-Dfish.debug.disableModIds=<ids>` | Disable mods by ID, separated by commas. |
| `-Dfish.debug.highway=<categories>` | Enable `events`, `conditions`, or `registries` diagnostics. Combine with commas or use `all`. |
| `-Dfish.dimensions.recoverPlayer=<name>` | Return a player whose saved dimension is missing to the Overworld spawn. |
| `-Dfish.gameRelease=<release>` | Select MITE `195` or `196` for development. |
| `-Dfish.runtimeNamespace=<namespace>` | Use `intermediary` in production or `named` with `-Dfabric.development=true`. |
| `-Dfish.gametest=true` | Enable the GameTest runner on a test server. |
| `-Dfish.gametest.mod=<id>` | Filter tests by mod ID. |
| `-Dfish.gametest.group=<group>` | Filter tests by group. |
| `-Dfish.gametest.id=<id>` | Run a specific test by ID. |
| `-Dfish.gametest.list=true` | List matching tests without running them. |

## Mod development

[FishHighway screen events (中文)](builtins/fish-highway/SCREEN_EVENTS.md) covers client extensions, screen input, tooltips and HUD layers.

[FishHighway world events (中文)](builtins/fish-highway/WORLD_EVENTS.md) covers server commands, world and entity lifecycles, player files and display names, containers, interactions, spawning, combat and tracking.

[FishHighway item transfers (中文)](builtins/fish-highway/ITEM_TRANSFERS.md) covers entity inventories, equipment slots and transactional item returns.

[FishHighway datagen migration (中文)](builtins/fish-highway/DATAGEN_MIGRATION.md) describes the 26.4 migration. Run `./gradlew checkDataRegistration` to compare the client and server static registries without generating resources. Datagen protocol 3 requires a matching Fish Loom plugin. `runData` loads the actual mod and its dependencies through Knot in isolated server and client JVMs and publishes their combined files. `checkGeneratedResources` compares independently generated output without modifying the published tree.

[FishHighway registries (中文)](builtins/fish-highway/REGISTRIES.md) covers registration, synchronization, holder sets and data maps.

[FishHighway game object extensions (中文)](builtins/fish-highway/EXTENSIONS.md) covers block, item, entity and player hooks.

[FishHighway recipes (中文)](builtins/fish-highway/RECIPES.md) covers matching, priorities, slot filters and network codecs.

## License

FishLoader is licensed under the [GNU General Public License v3.0](LICENSE) (GPL-3.0-only). Third-party components retain their respective licenses.
