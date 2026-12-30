package smoke;

import net.minecraft.ChunkProviderGenerate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import java.util.Arrays;
import org.moddedmite.fishloader.builtin.BuiltinExports;

public final class WorldgenProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.WorldgenProbe$Target", args, "server".equals(args[0]));
    }

    public static final class Target {
        private static void copyGenerated(String name, java.nio.file.Path destination) throws java.io.IOException {
            try (var generated = Target.class.getResourceAsStream("/fixtures/" + name)) {
                if (generated == null) throw new AssertionError("Missing generated fixture " + name);
                java.nio.file.Files.copy(generated, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }

        @SuppressWarnings({"unchecked","rawtypes"})
        private static void checkCut(int count, String expected) {
            var manager = net.minecraft.server.ReloadableServerResources.current().getRecipeManager();
            var id = net.minecraft.resources.Identifier.parse(expected);
            var type = (net.minecraft.world.item.crafting.RecipeType)manager.byKey(id).orElseThrow().value().getType();
            if (manager.getAllRecipesFor(type).size() != 2) throw new AssertionError("Missing alternative");
            var stack = new net.minecraft.ItemStack(net.minecraft.Item.ingotCopper, 1);
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(stack);
            if (manager.getRecipeFor(type, input, null).isPresent()) throw new AssertionError("Ignored batch size");
            stack.stackSize = 2;
            var hit = (net.minecraft.world.item.crafting.RecipeHolder)manager.getRecipeFor(type, input, null).orElseThrow();
            if (!hit.id().equals(id) || hit.value().assemble(input).stackSize != count || stack.stackSize != 2)
                throw new AssertionError("Stale machine recipe");
        }

        public static void main(String[] args) throws Exception {
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else {
                ModEntrypoints.initializeClient();
                Class.forName("net.minecraft.PlayerControllerMP",false,Target.class.getClassLoader()).getDeclaredMethods();
                Class.forName("net.minecraft.Minecraft",false,Target.class.getClassLoader()).getDeclaredMethods();
                Class.forName("net.minecraft.NetClientHandler",false,Target.class.getClassLoader()).getDeclaredMethods();
                Class.forName("net.minecraft.ChunkProviderClient",false,Target.class.getClassLoader()).getDeclaredMethods();
                Class.forName("net.minecraft.RenderGlobal",false,Target.class.getClassLoader()).getDeclaredMethods();
            }

            if (System.getProperty("fabric.addMods") != null) {
                var game = Target.class.getClassLoader();
                for (var name : BuiltinExports.names()) {
                    var owner = BuiltinExports.owner(name);
                    if (!owner.module().equals("fish-highway")) continue;
                    ClassLoader expected = owner.parent() ? BuiltinExports.class.getClassLoader() : game;
                    if (Class.forName(name, false, game).getClassLoader() != expected) {
                        throw new AssertionError("Wrong loader for " + name);
                    }
                }
            }

            if (System.getProperty("fabric.addMods") != null) net.minecraft.core.registries.BuiltInRegistries.freeze();
            if (Boolean.getBoolean("probe.reloadExternal")) {
                var save = java.nio.file.Path.of("external-save");
                var file = java.nio.file.Files.createDirectories(save.resolve("datapacks/test/data/example/probe")).resolve("reload.json");
                java.nio.file.Files.writeString(file, "{\"revision\":1}");
                var price = java.nio.file.Files.createDirectories(save.resolve("datapacks/test/data/example/worldgen_example/price"))
                        .resolve("copper.json");
                var root = price.getParent().getParent();
                var material = java.nio.file.Files.createDirectories(root.resolve("material")).resolve("copper.json");
                java.nio.file.Files.writeString(material, "8");
                var offer = java.nio.file.Files.createDirectories(root.resolve("offer")).resolve("copper.json");
                copyGenerated("offer/copper.json", offer);
                copyGenerated("price/copper.json", price);
                var tag = java.nio.file.Files.createDirectories(root.getParent().resolve("tags/worldgen_example/price"))
                        .resolve("common.json");
                java.nio.file.Files.writeString(tag, "{\"values\":[\"example:copper\"]}");
                var map = java.nio.file.Files.createDirectories(root.getParent().resolve("data_maps/worldgen_example/price"))
                        .resolve("cost.json");
                java.nio.file.Files.writeString(map, "{\"values\":{\"#example:common\":10}}");
                var recipes = java.nio.file.Files.createDirectories(root.getParent().resolve("recipe"));
                for (var name : java.util.List.of("cut_copper.json", "trim_copper.json"))
                    copyGenerated(name, recipes.resolve(name));
                var owner = new Object();
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.open(owner, save);
                checkCut(1, "example:cut_copper");
                if (org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.manifest().contains("example:cut_copper"))
                    throw new AssertionError("Machine in public manifest");
                var nativeVersion = org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.version();
                java.nio.file.Files.writeString(file, "{\"revision\":2}");
                var prices = net.minecraft.resources.ResourceKey.<Integer>createRegistryKey(
                        net.minecraft.resources.Identifier.parse("worldgen_example:price"));
                var cost = net.neoforged.neoforge.registries.RegistryManager.getDataMap(prices,
                        net.minecraft.resources.Identifier.parse("example:cost"));
                var copper = net.minecraft.resources.Identifier.parse("example:copper");
                var previous = net.minecraft.server.ReloadableServerResources.current().registries().registryOrThrow(prices).get(copper).orElseThrow();
                java.nio.file.Files.writeString(map, "{\"values\":{\"#example:common\":20}}");
                java.nio.file.Files.writeString(material, "9");
                java.nio.file.Files.writeString(price, "2");
                ReloadChecks.reload(owner);
                checkCut(2, "example:cut_copper");
                if (nativeVersion != org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.version())
                    throw new AssertionError("Reinstalled native recipes");
                var batch = recipes.resolve("batch.json");
                java.nio.file.Files.writeString(batch, """
                        {"type":"minecraft:crafting_shapeless","ingredients":["mite:copper_ingot",
                        {"neoforge:ingredient_type":"workshop:batch","minimum":2}],"result":{"id":"minecraft:stick"}}
                        """);
                var priority = java.nio.file.Files.createDirectories(recipes.getParent().getParent().resolve("neoforge"))
                        .resolve("recipe_priorities.json");
                try (var generated = Target.class.getResourceAsStream("/fixtures/recipe_priorities.json")) {
                    java.nio.file.Files.copy(generated, priority);
                }
                ReloadChecks.reload(owner);
                var grid = new net.minecraft.InventoryCrafting(null, 2, 2);
                var big = new net.minecraft.ItemStack(net.minecraft.Item.ingotCopper, 2);
                grid.setInventory(new net.minecraft.ItemStack[]{big, new net.minecraft.ItemStack(net.minecraft.Item.ingotCopper), null, null});
                var nativeRecipe = (net.minecraft.IRecipe)net.minecraft.CraftingManager.getInstance().getRecipeList().get(0);
                if (!nativeRecipe.matches(grid, null)) throw new AssertionError("Failed to reassign overlapping predicates");
                var typedManager = net.minecraft.server.ReloadableServerResources.current().getRecipeManager();
                var match = typedManager.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                        new net.minecraft.world.item.crafting.CraftingInput(grid), null).orElseThrow();
                if (!match.id().toString().equals("example:batch")) throw new AssertionError("Native recipe not indexed");
                big.stackSize = 1;
                if (nativeRecipe.matches(grid, null)) throw new AssertionError("Ignored stack predicate");
                checkCut(2, "example:trim_copper");
                java.nio.file.Files.delete(priority);
                java.nio.file.Files.delete(batch);
                ReloadChecks.reload(owner);
                checkCut(2, "example:cut_copper");
                var diagnostics = org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics.of(net.minecraft.Packet.class);
                if (diagnostics.execute("explain", "recipe example:cut_copper").stream()
                        .noneMatch(line -> line.contains("workshop:cutting"))) throw new AssertionError("Missing machine details");
                var target = "worldgen_example/material example:copper";
                if (diagnostics.execute("explain", target).stream().noneMatch(line -> line.startsWith("pending_reopen=")))
                    throw new AssertionError("Missing pending material change");
                diagnostics.execute("dump", "");
                java.nio.file.Files.writeString(material, "8");
                ReloadChecks.reload(owner);
                if (diagnostics.execute("registries", "").stream().noneMatch(line ->
                        line.contains("worldgen_example:material") && line.contains("restart=0")))
                    throw new AssertionError("Stale pending material change");
                var committed = net.minecraft.server.ReloadableServerResources.current();
                var providers = committed.registries().registryOrThrow(net.minecraft.core.registries.Registries.BLOCK_STATE_PROVIDER);
                var copy = providers.getValueOrThrow(net.minecraft.resources.Identifier.parse("example:copy_stone"));
                if (!(copy instanceof net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider copied)
                        || copied.source().value() != providers.getValueOrThrow(net.minecraft.resources.Identifier.parse("example:stone")))
                    throw new AssertionError("Provider reference did not resolve against reloaded registry");
                var column = providers.getValueOrThrow(net.minecraft.resources.Identifier.parse("example:clear_column"));
                var random = new net.minecraft.world.level.levelgen.LegacyRandomSource(12);
                var stoneState = copied.source().value().getState(null, random, BlockPos.ZERO);
                var region = new RegionView<BlockState>() {
                    public HeightRange heights() { return new HeightRange(0, 16); }
                    public BlockState get(int x, int y, int z) { return y == 2 ? stoneState : BlockState.AIR; }
                };
                if (!column.getState(region, random, BlockPos.ZERO).equals(stoneState)
                        || column.getOptionalState(region, random, BlockPos.ZERO.above()) != null
                        || !column.getState(region, random, BlockPos.ZERO.above()).isAir())
                    throw new AssertionError("Rule-based provider did not respect volume or fallback");
                var current = committed.registries().registryOrThrow(prices)
                        .get(copper).orElseThrow();
                if (previous.getData(cost) != null) throw new AssertionError("Stale holder read replacement map");
                java.nio.file.Files.writeString(map, "{\"values\":{\"example:copper\":false}}");
                net.neoforged.neoforge.registries.DataMapLoader.reload();
                try {
                    ReloadChecks.reload(owner);
                    throw new AssertionError("Invalid dynamic map accepted");
                } catch (java.io.IOException expected) {
                    if (!expected.getMessage().contains("cost.json") || !Integer.valueOf(20).equals(current.getData(cost)))
                        throw expected;
                }
                java.nio.file.Files.writeString(offer, "\"example:missing\"");
                try {
                    ReloadChecks.reload(owner);
                    throw new AssertionError("Unknown price accepted");
                } catch (java.io.IOException expected) {
                    if (!expected.getMessage().contains("example:missing")
                            || net.minecraft.server.ReloadableServerResources.current() != committed) throw expected;
                }
                copyGenerated("offer/copper.json", offer);
                java.nio.file.Files.writeString(price, "-1");
                try {
                    ReloadChecks.reload(owner);
                    throw new AssertionError("Negative price accepted");
                } catch (java.io.IOException expected) {
                    if (!expected.getMessage().contains("Negative price")
                            || net.minecraft.server.ReloadableServerResources.current() != committed) throw expected;
                }
                java.nio.file.Files.writeString(price, "false");
                try {
                    ReloadChecks.reload(owner);
                    throw new AssertionError("Invalid price accepted");
                } catch (java.io.IOException expected) {
                    if (!expected.getMessage().contains("copper.json")
                            || net.minecraft.server.ReloadableServerResources.current() != committed) throw expected;
                }
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.close(owner);
                if (current.getData(cost) != null) throw new AssertionError("Closed save retained dynamic data");
                var other = java.nio.file.Path.of("other-save");
                var otherRoot = java.nio.file.Files.createDirectories(
                        other.resolve("datapacks/second/data/example/worldgen_example/material"));
                java.nio.file.Files.writeString(otherRoot.resolve("tin.json"), "5");
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.open(owner, other);
                if (net.minecraft.server.ReloadableServerResources.current().registries()
                        .registryOrThrow(prices).size() != 0) throw new AssertionError("Previous save leaked prices");
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.close(owner);
            }

            if ("client".equals(args[0]) && (System.getProperty("fabric.addMods")==null || Boolean.getBoolean("probe.worldgenGrid"))) ClientColumnProbe.run();

            // R196 generator sample taken before custom world generation was added. No World or saved chunk needed.
            var generator = new ChunkProviderGenerate(null, 24680L, false);
            double[] actual = generator.noiseGen6.generateNoiseOctaves(null, -17, 0, 15, 2, 1, 3, 200, 1, 200);
            double[] expected = {1155.1672952065492, 1804.338822643219, 2336.9252201215704,
                    1484.0408127612272, 1918.5191706799103, 2634.780697750015};
            if (!Arrays.equals(actual, expected)) throw new AssertionError(Arrays.toString(actual));
            System.out.println("MITE generator sample verified");
        }
    }
}
