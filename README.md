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
| `-Dfish.rt.mode=<mode>` | Ray-tracing/lighting mode flag checked against extended-terrain dimensions (defaults to `off`; implementation provided by the external `fish_client_performance` extension). |
| `-Dfish.debug.disableModIds=<ids>` | Disable mods by ID, separated by commas. |
| `-Dfish.debug.highway=<categories>` | Enable `events`, `conditions`, or `registries` diagnostics. Combine with commas or use `all`. |
| `-Dfishloader.profileStartup=<bool>` | Override the startup profiler setting from the loader config. |
| `-Dfishloader.builtinResources=<dir>` | Override the `META-INF/fishloader/builtins` resource root during development when the loader runs from a directory. |
| `-Dfish.dimensions.recoverPlayer=<name>` | Return a player whose saved dimension is missing to the Overworld spawn. |
| `-Dfish.dimensions.preserveMissing=true` | Retain missing third-party registry keys and dimension files in a save (supported for `minecraft:block`, `item`, `entity_type`, and `block_entity_type`). |
| `-Dfish.dimensions.upgrade.<dimensionKey>=<policy>` | Override a dimension's upgrade policy (`KEEP_EXISTING` or `NEW_CHUNKS_ONLY`). `MIGRATE` is rejected at runtime; use `DimensionMigration.copy` offline. |
| `-Dfish.highway.terrainPrefetch=true` | Enable terrain prefetching for extended dimensions. |
| `-Dfish.gameRelease=<release>` | Select MITE `195` or `196` for development. |
| `-Dfish.runtimeNamespace=<namespace>` | Use `intermediary` in production or `named` with `-Dfabric.development=true`. |
| `-Dfish.compileBuiltins=true` | Internal build-time flag used when compiling built-in modules. |
| `-Dfish.gametest=true` | Enable the GameTest runner on a test server. |
| `-Dfish.gametest.mod=<id>` | Filter tests by mod ID. |
| `-Dfish.gametest.group=<group>` | Filter tests by group. |
| `-Dfish.gametest.id=<id>` | Run a specific test by ID. |
| `-Dfish.gametest.list=true` | List matching tests without running them. |

## License

FishLoader is licensed under the [GNU General Public License v3.0](LICENSE) (GPL-3.0-only). Third-party components retain their respective licenses.
