package smoke;

import net.minecraft.ChunkProviderGenerate;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import java.util.Arrays;
import org.moddedmite.fishloader.builtin.BuiltinExports;

public final class WorldgenProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.WorldgenProbe$Target", args, "server".equals(args[0]));
    }

    public static final class Target {
        @SuppressWarnings({"unchecked","rawtypes"})
        private static void checkCut(int count) {
            var manager = net.minecraft.server.ReloadableServerResources.current().getRecipeManager();
            var id = net.minecraft.resources.Identifier.parse("example:cut_copper");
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

            if (Boolean.getBoolean("probe.reloadExternal")) {
                net.minecraft.core.registries.BuiltInRegistries.freeze();
                var save = java.nio.file.Path.of("external-save");
                var file = java.nio.file.Files.createDirectories(save.resolve("datapacks/test/data/example/probe")).resolve("reload.json");
                java.nio.file.Files.writeString(file, "{\"revision\":1}");
                var price = java.nio.file.Files.createDirectories(save.resolve("datapacks/test/data/example/worldgen_example/price"))
                        .resolve("copper.json");
                var root = price.getParent().getParent();
                var material = java.nio.file.Files.createDirectories(root.resolve("material")).resolve("copper.json");
                java.nio.file.Files.writeString(material, "8");
                var offer = java.nio.file.Files.createDirectories(root.resolve("offer")).resolve("copper.json");
                java.nio.file.Files.writeString(offer, "\"example:copper\"");
                java.nio.file.Files.writeString(price, "1");
                var tag = java.nio.file.Files.createDirectories(root.getParent().resolve("tags/worldgen_example/price"))
                        .resolve("common.json");
                java.nio.file.Files.writeString(tag, "{\"values\":[\"example:copper\"]}");
                var map = java.nio.file.Files.createDirectories(root.getParent().resolve("data_maps/worldgen_example/price"))
                        .resolve("cost.json");
                java.nio.file.Files.writeString(map, "{\"values\":{\"#example:common\":10}}");
                var recipes = java.nio.file.Files.createDirectories(root.getParent().resolve("recipe"));
                try (var generated = Target.class.getResourceAsStream("/fixtures/cut_copper.json")) {
                    java.nio.file.Files.copy(generated, recipes.resolve("cut_copper.json"));
                }
                java.nio.file.Files.writeString(recipes.resolve("trim_copper.json"), """
                        {"type":"workshop:trim","rate":"example:copper","input":{
                         "neoforge:ingredient_type":"neoforge:intersection","children":[
                         {"neoforge:ingredient_type":"workshop:batch","minimum":2},
                         {"neoforge:ingredient_type":"neoforge:compound","children":["mite:copper_ingot","minecraft:iron_ingot"]}]}}
                        """);
                var owner = new Object();
                org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload.open(owner, save);
                checkCut(1);
                if (org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.manifest().contains("example:cut_copper"))
                    throw new AssertionError("Machine in public manifest");
                var nativeVersion = org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.version();
                java.nio.file.Files.writeString(file, "{\"revision\":2}");
                var prices = net.minecraft.resources.ResourceKey.<Integer>createRegistryKey(
                        net.minecraft.resources.Identifier.parse("worldgen_example:price"));
                var cost = net.neoforged.neoforge.registries.RegistryManager.getDataMap(prices,
                        net.minecraft.resources.Identifier.parse("example:cost"));
                var copper = net.minecraft.resources.Identifier.parse("example:copper");
                var previous = net.minecraft.server.ReloadableServerResources.current().getConditionContext()
                        .registries().registryOrThrow(prices).getHolder(copper).orElseThrow();
                java.nio.file.Files.writeString(map, "{\"values\":{\"#example:common\":20}}");
                java.nio.file.Files.writeString(material, "9");
                java.nio.file.Files.writeString(price, "2");
                ReloadChecks.reload(owner);
                checkCut(2);
                if (nativeVersion != org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.version())
                    throw new AssertionError("Reinstalled native recipes");
                var batch = recipes.resolve("batch.json");
                java.nio.file.Files.writeString(batch, """
                        {"type":"minecraft:crafting_shapeless","ingredients":["mite:copper_ingot",
                        {"neoforge:ingredient_type":"workshop:batch","minimum":2}],"result":{"id":"minecraft:stick"}}
                        """);
                var priority = java.nio.file.Files.createDirectories(recipes.getParent().getParent().resolve("neoforge"))
                        .resolve("recipe_priorities.json");
                java.nio.file.Files.writeString(priority, """
                        {"entries":{"example:trim_copper":5,"example:batch":10}}
                        """);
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
                var machines = net.minecraft.server.ReloadableServerResources.current().getRecipeManager();
                var trim = net.minecraft.resources.Identifier.parse("example:trim_copper");
                if (!machines.getAllRecipesFor(machines.byKey(trim).orElseThrow().value().getType()).getFirst().id().equals(trim))
                    throw new AssertionError("Ignored machine priority");
                java.nio.file.Files.delete(priority);
                java.nio.file.Files.delete(batch);
                ReloadChecks.reload(owner);
                checkCut(2);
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
                var current = committed.getConditionContext().registries().registryOrThrow(prices)
                        .getHolder(copper).orElseThrow();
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
                java.nio.file.Files.writeString(offer, "\"example:copper\"");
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
                if (net.minecraft.server.ReloadableServerResources.current().getConditionContext().registries()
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
