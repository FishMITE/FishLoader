package smoke;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.block.state.BlockState;
import java.nio.file.Files;
import java.nio.file.Path;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import org.moddedmite.fishloader.builtin.highway.game.reload.DataMapSync;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import com.mojang.serialization.JsonOps;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.EnumRarity;
import net.minecraft.CreativeTabs;
import net.minecraft.StatList;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.CustomCraftingRecipeBuilder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import static net.neoforged.neoforge.common.conditions.NeoForgeConditions.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import org.moddedmite.fishloader.builtin.HighwayExports;
import org.moddedmite.fishloader.builtin.resource.game.AtlasTextures;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

public final class HighwayProbe {
    private HighwayProbe() {}

    public static void main(String[] args) throws Exception {
        if (args.length > 1 && "datagen".equals(args[1]))
            Bootstrap.launchData("smoke.HighwayProbe$Target", args, "server".equals(args[0]));
        else Bootstrap.launch("smoke.HighwayProbe$Target", args, "server".equals(args[0]));
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            if (args.length > 1 && "datagen".equals(args[1])) {
                checkDataRegistration(args[0]);
                return;
            }
            if (args.length > 1 && "automatic".equals(args[1])) {
                checkAutomaticFreeze(args[0]);
                return;
            }
            if (args.length > 1 && "failure".equals(args[1])) {
                checkFactoryFailure();
                return;
            }
            var earlyStone = "server".equals(args[0]) ? Block.stone.builtInRegistryHolder() : null;
            var earlyShovel = "client".equals(args[0]) ? Item.shovelAdamantium.builtInRegistryHolder() : null;
            if (earlyStone != null && earlyStone.isBound() || earlyShovel != null && earlyShovel.isBound())
                throw new AssertionError("Premature holder binding");
            BuiltInRegistries.bootStrap();
            if (earlyStone != null && earlyStone != BuiltInRegistries.BLOCK.get(Identifier.parse("stone")).orElseThrow())
                throw new AssertionError("Replaced early stone holder");
            if (earlyShovel != null && earlyShovel != BuiltInRegistries.ITEM.get(Identifier.parse("mite:adamantium_shovel")).orElseThrow())
                throw new AssertionError("Replaced early shovel holder");
            if (BuiltInRegistries.BLOCK.getValue(Identifier.parse("stone")) == null) {
                throw new AssertionError("Empty registry on first lookup");
            }
            if (!"server".equals(args[0])) checkLoaders();
            checkGameSlots();
            checkBuiltinTypes();
            checkBuiltinEffects();
            var packedPos = new BlockPos(-12345, -2048, 67890);
            if (!BlockPos.of(packedPos.asLong()).equals(packedPos)
                    || !packedPos.above(3).equals(new BlockPos(-12345, -2045, 67890))
                    || !packedPos.relative(net.minecraft.EnumDirection.WEST, 2).equals(new BlockPos(-12347, -2048, 67890))) {
                throw new AssertionError("BlockPos coordinate operations");
            }
            var powered = net.minecraft.world.level.block.state.properties.BooleanProperty.create("powered");
            var age = net.minecraft.world.level.block.state.properties.IntegerProperty.create("age", 0, 3);
            var properties = net.minecraft.world.level.block.state.StateDefinition.builder(new Object()).add(powered, age).create();
            if (properties.getMetadata(java.util.Map.of(powered, true, age, 2)) != 6) {
                throw new AssertionError("Deterministic property metadata mapping");
            }
            var color = net.minecraft.world.level.block.state.properties.IntegerProperty.create("color", 0, 31);
            var lamp = net.minecraft.world.level.block.state.StateDefinition.builder(new Object())
                    .add(powered, age).addExtended(color).create();
            int blue = lamp.withValue(color, 23, 6 * 32);
            if (lamp.getStateCount() != 256 || blue != 215 || lamp.getMetadata(lamp.getValues(blue)) != 6
                    || lamp.getStateIndex(lamp.getValues(blue)) != blue || lamp.cycle(color, 255) != 224)
                throw new AssertionError("Extended property indexing");
            reject(() -> lamp.withValue(color, 32, blue));
            reject(() -> net.minecraft.world.level.block.state.StateDefinition.builder(new Object()).add(color).create());
            var large = net.minecraft.world.level.block.state.properties.IntegerProperty.create("large", 0, 100000000);
            reject(() -> net.minecraft.world.level.block.state.StateDefinition.builder(new Object())
                    .addExtended(color, large).create());
            var typeName = Identifier.parse("probe:shared");
            var entityKey = Highway.entityTypeKey(typeName);
            var builder = EntityType.Builder.of((type, world) -> {
                throw new AssertionError("Eager entity creation");
            }, MobCategory.MISC).sized(1, 2);
            var entity = Registry.register(BuiltInRegistries.ENTITY_TYPE, entityKey, builder.build(entityKey));
            builder.sized(3, 4);
            var tileKey = Highway.blockEntityTypeKey(typeName);
            var chest = BuiltInRegistries.BLOCK.getValueOrThrow(Identifier.parse("minecraft:chest"));
            var tile = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, tileKey,
                    BlockEntityType.Builder.of(net.minecraft.TileEntityChest::new, chest).build(tileKey));
            if (entity.getWidth() != 1 || !tile.isValid(chest) || tile.create() == tile.create()
                    || BuiltInRegistries.ENTITY_TYPE.getValue(entityKey) != entity
                    || !tileKey.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getResourceKeyOrThrow(tile))) {
                throw new AssertionError("Type bindings");
            }
            reject(() -> Registry.register(BuiltInRegistries.ENTITY_TYPE, "probe:wrong", builder.build(entityKey)));
            reject(BuiltInRegistries.BLOCK_ENTITY_TYPE::freeze);
            reject(BuiltInRegistries::freeze);
            reject(BuiltInRegistries.BLOCK::freeze);
            // This JVM exits here. Exercise registration after bootstrap without modifying a world.
            if (Item.itemsList[5000] != null) throw new AssertionError("Occupied probe slot");
            var key = ResourceKey.create(Registries.ITEM, Identifier.parse("probe:custom_item"));
            ProbeItem item = Registry.register(BuiltInRegistries.ITEM, key, new ProbeItem());
            if (BuiltInRegistries.ITEM.byId(5000) != item || BuiltInRegistries.ITEM.getValue(key) != item
                    || BuiltInRegistries.ITEM.getId(item) != 5000) {
                throw new AssertionError("Incorrect custom item slot");
            }
            var potion = net.minecraft.core.Registry.register(BuiltInRegistries.MOB_EFFECT, Identifier.parse("probe:effect"), new ProbePotion());
            var enchantment = Highway.registerNativeEnchantment(Identifier.parse("probe:enchantment"), ProbeEnchantment::new);
            var curse = Highway.registerCurse(Identifier.parse("probe:curse"), id -> new net.minecraft.Curse(id, "probe.curse"));
            var material = Highway.registerMaterial(Identifier.parse("probe:alloy"), new net.minecraft.Material("probe.alloy").setDurability(12));
            if (BuiltInRegistries.MOB_EFFECT.getResourceKeyOrThrow(potion).identifier().toString().equals("probe:effect") == false
                    || BuiltInRegistries.NATIVE_ENCHANTMENT.getResourceKeyOrThrow(enchantment).identifier().toString().equals("probe:enchantment") == false
                    || BuiltInRegistries.CURSE.getResourceKeyOrThrow(curse).identifier().toString().equals("probe:curse") == false
                    || BuiltInRegistries.MATERIAL.getResourceKeyOrThrow(material).identifier().toString().equals("probe:alloy") == false) {
                throw new AssertionError("Custom effect registry keys");
            }
            System.out.println("Highway custom item verified");
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else {
                ModEntrypoints.initializeClient();
                checkTranslations();
                checkAtlas();
            }
            if (System.getProperty("probe.registryFailure") != null) {
                try {
                    RegistryBootstrap.finish();
                    throw new AssertionError("Registry failure accepted");
                } catch (RuntimeException expected) {
                    expected.printStackTrace();
                }
                reject(RegistryBootstrap::finish);
                if (BuiltInRegistries.isFrozen()) throw new AssertionError("Frozen after failure");
                System.out.println("REGISTRY_REJECTED");
                return;
            }
            StatList.nopInit();
            checkGameSlots();
            if (args.length > 1 && ("corrupt".equals(args[1]) || "corruptEntity".equals(args[1]))) {
                boolean corruptEntity = "corruptEntity".equals(args[1]);
                if (corruptEntity) {
                    var names = net.minecraft.EntityList.class.getDeclaredField("classToStringMapping");
                    names.setAccessible(true);
                    ((java.util.Map<?, ?>) names.get(null)).remove(net.minecraft.EntityPig.class);
                } else {
                    Item.itemsList[5000] = null;
                }
                try {
                    RegistryBootstrap.finish();
                    throw new AssertionError("Accepted a broken registry mapping");
                } catch (IllegalStateException expected) {
                    if (!expected.getMessage().contains(corruptEntity ? "minecraft:pig" : "probe:custom_item")) throw expected;
                }
                Item.itemsList[5000] = item;
                reject(RegistryBootstrap::finish);
                reject(() -> new ProbeItem(6001));
                if (BuiltInRegistries.isFrozen()) throw new AssertionError("Published failed registry");
                System.out.println("Highway rejected corrupted registry");
                return;
            }
            if (args.length > 1 && "furnaceConflict".equals(args[1])) {
                SmeltingChecks.conflict();
                return;
            }
            checkSafeguards();
            if (System.getProperty("probe.packRoot") != null) checkServerData();
            if ("client".equals(args[0])) {
                ClientPackChecks.verify();
                SoundChecks.verify();
                AdvancementScreenChecks.verify();
                CreativeTabChecks.verify();
                ModelChecks.renderers();
            }
            if ("server".equals(args[0])) {
                for (String name : java.util.List.of("org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels",
                        "org.moddedmite.fishloader.builtin.highway.game.client.sound.ClientSounds",
                        "org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs",
                        "net.minecraft.client.particle.ClientParticles", "net.minecraft.client.particle.ParticleResources",
                        "net.minecraft.client.particle.ParticleDescription", "example.HighwayClient",
                        "net.minecraft.client.core.registries.BuiltInClientRegistries",
                        "org.moddedmite.fishloader.builtin.resource.game.language.LanguageLoader",
                        "net.minecraft.LanguageManager",
                        "net.minecraft.GuiAchievements",
                        "net.minecraft.GuiAchievement",
                        "org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementToast",
                        "org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementsScreen",
                        "net.minecraft.TextureMap", "net.minecraft.RenderBlocks")) {
                    if (net.xiaoyu233.fml.relaunch.Launch.knotLoader.isClassLoaded(name))
                        throw new AssertionError("Server loaded " + name);
                }
                // The ownership check deliberately loads every exported client class.
                checkLoaders();
            }
        }
    }

    private static void checkSharpness(net.minecraft.core.HolderLookup.Provider lookup, float expected) {
        var definition = lookup.registryOrThrow(Registries.ENCHANTMENT)
                .getValueOrThrow(Identifier.parse("minecraft:sharpness"));
        var effects = definition.effects().get(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.DAMAGE);
        if (effects == null || effects.size() != 1 || !(effects.get(0).effect() instanceof
                net.minecraft.world.item.enchantment.EnchantmentValueEffect.Add add) || add.value().calculate(2) != expected)
            throw new AssertionError("Expected sharpness II bonus " + expected);
    }

    private static void checkServerData() throws Exception {
        var items = BuiltInRegistries.ITEM;
        var key = net.minecraft.tags.TagKey.create(items.key(), Identifier.parse("probe:reload"));
        var handle = items.get(key).orElseThrow();
        var tin = items.get(Identifier.parse("example:tin")).orElseThrow();
        var zinc = items.get(Identifier.parse("example:zinc")).orElseThrow();
        if (!handle.contains(tin) || handle.contains(zinc)) throw new AssertionError("Extra mod pack");
        MiteMapChecks.verify();
        SmeltingChecks.technology();
        var languageKey = "item.example.copper_ingot";
        if (!"Assets only".equals(net.minecraft.StatCollector.translateToLocal("probe.only_assets")))
            throw new AssertionError("Missing server locale from asset-only mod");
        if (!"Copper Ingot".equals(net.minecraft.StatCollector.translateToLocal(languageKey)))
            throw new AssertionError("Missing dedicated server mod language");
        var save = Path.of("world-a");
        var data = save.resolve("datapacks/overlay/data");
        var override = Files.createDirectories(data.resolve("minecraft/enchantment")).resolve("sharpness.json");
        Files.deleteIfExists(override);
        var lang = Files.createDirectories(data.resolveSibling("assets/example/lang"));
        var english = lang.resolve("en_us.json");
        Files.writeString(english, """
                {"item.example.copper_ingot":"Ingot %1$d","probe.save_only":"save"}
                """);
        Files.writeString(lang.resolve("zh_cn.json"), "{\"probe.save_only\":\"wrong locale\"}");
        var tag = Files.createDirectories(data.resolve("probe/tags/item")).resolve("reload.json");
        var map = Files.createDirectories(data.resolve("mite/data_maps/item")).resolve("fuel.json");
        Files.writeString(tag, "{\"replace\":true,\"values\":[\"example:zinc\"]}");
        Files.writeString(map, """
                {"values":{"#probe:reload":{"burn_time":432,"heat_level":2}}}
                """);
        var marked = Files.createDirectories(data.resolve("probe/recipe")).resolve("special_copper.json");
        Files.writeString(marked, """
                {"type":"minecraft:smelting","ingredient":{"neoforge:ingredient_type":"neoforge:components",
                 "items":"mite:copper_ingot","components":{"example:maintenance":true}},"result":{"id":"minecraft:stick"}}
                """);
        var priorities = Files.createDirectories(data.resolve("neoforge")).resolve("recipe_priorities.json");
        Files.writeString(priorities, """
                {"entries":{"probe:special_copper":8}}
                """);
        var definitions = Files.createDirectories(data.resolve("probe/enchantment"));
        Files.writeString(definitions.resolve("sample.json"), """
                {"description":"enchantment.probe.sample","supported_items":"#probe:reload",
                 "exclusive_set":["minecraft:sharpness"],"weight":2,"min_cost":{"base":1,"per_level_above_first":10},
                 "max_cost":{"base":100,"per_level_above_first":10},"anvil_cost":2,
                 "max_level":3,"slots":["mainhand"],"effects":{"example:sample":[{"effect":2,
                 "requirements":{"condition":"minecraft:random_chance","chance":1.0}}]}}
                """);
        var server = new Object();
        // Pending lookups expose tag names. Holder membership changes only when tags are applied.
        var overlay = Files.copy(tag, tag.resolveSibling("component_overlay.json"));
        var form = items.getValueOrThrow(Identifier.parse("example:separate_form"));
        var level = BuiltInRegistries.DATA_COMPONENT_TYPE.getValueOrThrow(Identifier.parse("example:deferred_level"));
        HighwayResourceReload.open(server, save);
        if (!"Ingot 3".equals(net.minecraft.StatCollector.translateToLocalFormatted(languageKey, 3))
                || !"save".equals(net.minecraft.StatCollector.translateToLocal("probe.save_only")))
            throw new AssertionError("Server language priority or formatting");
        if (!Integer.valueOf(13).equals(form.components().get(level)))
            throw new AssertionError("Delayed components missed pending overlay tag or modifier ordering");
        var localEvents = new java.util.ArrayList<net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived>();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived.class, localEvents::add);
        var lifecycle = new java.util.ArrayList<String>();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent.class, event -> {
                    if (event.getUpdateCause() == net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent.UpdateCause.CLIENT_PACKET_RECEIVED)
                        lifecycle.add(event.shouldUpdateStaticData() ? "remote defaults" : "local defaults");
                });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived.class,
                event -> lifecycle.add(event.shouldUpdateStaticData() ? "remote tags" : "local tags"));
        var integrated = new DataMapSync(() -> lifecycle.add("local search"));
        integrated.integratedTags();
        if (localEvents.size() != 1 || localEvents.getFirst().shouldUpdateStaticData()
                || localEvents.getFirst().getRegistries().lookupOrThrow(Registries.ITEM).getOrThrow(key) != items.getOrThrow(key)
                || !zinc.is(key)) throw new AssertionError("Integrated tag notification");
        var registries = HighwayResourceReload.currentRegistries();
        var bytes = new java.io.ByteArrayOutputStream();
        var out = new RegistryFriendlyByteBuf(new java.io.DataOutputStream(bytes), registries);
        Ingredient.CONTENTS_STREAM_CODEC.encode(out, Ingredient.of(handle));
        Ingredient.OPTIONAL_CONTENTS_STREAM_CODEC.encode(out, java.util.Optional.of(Ingredient.of(handle)));
        var input = new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()));
        var in = new RegistryFriendlyByteBuf(input, registries);
        var named = Ingredient.CONTENTS_STREAM_CODEC.decode(in);
        // A runtime tag is looked up by name on decode. Only predeclared tags retain object identity.
        var currentTag = items.getOrThrow(key);
        var optionalNamed = Ingredient.OPTIONAL_CONTENTS_STREAM_CODEC.decode(in).orElseThrow();
        if (currentTag == handle || named.getValues() != currentTag || optionalNamed.getValues() != currentTag
                || input.available() != 0 || !named.acceptsItem(zinc) || named.acceptsItem(tin))
            throw new AssertionError("Ingredient did not resolve the current tag");
        var first = ReloadableServerResources.current();
        var id = Identifier.parse("probe:sample");
        var definition = first.registries().registryOrThrow(Registries.ENCHANTMENT)
                .getValueOrThrow(id);
        var sharpness = Identifier.parse("minecraft:sharpness");
        if (!first.registries().registryOrThrow(Registries.ENCHANTMENT).containsKey(sharpness)
                || net.minecraft.world.item.enchantment.EnchantmentHelper.compatible(first.registries(), id, sharpness))
            throw new AssertionError("Native and pack definitions must share the enchantment registry");
        if (!definition.supportedItems().contains(zinc)
                || definition.effects().size() != 1) throw new AssertionError("World enchantment");
        if (!HighwayResourceReload.requiresTagSync() || !handle.contains(zinc) || handle.contains(tin)
                || zinc.getData(MiteDataMaps.FUEL).burnTime() != 432) throw new AssertionError("Missing save overlay");
        var diagnostics = org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics.of(net.minecraft.Packet.class);
        // The first line is session status and changes on every successful reload.
        var mapDetails = diagnostics.execute("explain", "data_maps mite:item/fuel").stream().skip(1).toList();
        var tagDetails = diagnostics.execute("explain", "tags/item probe:reload").stream().skip(1).toList();
        Files.writeString(tag, "{\"values\":[]}");
        Files.writeString(map, """
                {"values":{"#probe:reload":{"burn_time":555,"heat_level":2}}}
                """);
        // A map-only reload must keep the active pack order until a full rediscovery.
        Files.writeString(save.resolve("fish-datapacks.json"), "{\"enabled\":[]}");
        net.neoforged.neoforge.registries.DataMapLoader.reload();
        if (!"save".equals(net.minecraft.StatCollector.translateToLocal("probe.save_only")))
            throw new AssertionError("Map-only reload cleared language");
        Files.delete(save.resolve("fish-datapacks.json"));
        if (ReloadableServerResources.current() != first) throw new AssertionError("Rebuilt listeners during map-only reload");
        if (zinc.getData(MiteDataMaps.FUEL).burnTime() != 555) throw new AssertionError("Map-only reload");
        if (mapDetails.isEmpty() || tagDetails.isEmpty() || mapDetails.equals(diagnostics.execute("explain", "data_maps mite:item/fuel").stream().skip(1).toList())
                || !tagDetails.equals(diagnostics.execute("explain", "tags/item probe:reload").stream().skip(1).toList()))
            throw new AssertionError("Map-only diagnostics did not follow the committed resources");
        var wire = HighwayResourceReload.class.getDeclaredMethod("wire");
        wire.setAccessible(true);
        var original = wire.invoke(null);
        checkSharpness(first.registries(), 2);
        SmeltingChecks.marked(true);
        Files.delete(overlay);
        Files.delete(priorities);
        var file = definitions.resolve("sample.json");
        var source = Files.readString(file);
        Files.writeString(override, """
                {"description":"Sharpness","supported_items":"minecraft:iron_sword","weight":2,
                 "min_cost":{"base":1,"per_level_above_first":10},"max_cost":{"base":100,"per_level_above_first":10},
                 "anvil_cost":2,"max_level":3,"slots":["mainhand"],
                 "effects":{"minecraft:damage":[{"effect":{"type":"minecraft:add","value":7}}]}}
                """);
        Files.writeString(file, source.replace("\"max_level\":3", "\"max_level\":2"));
        ReloadChecks.reload(server);
        if (!Integer.valueOf(11).equals(form.components().get(level)))
            throw new AssertionError("Stale delayed components after tag reload");
        var updated = wire.invoke(null);
        integrated.integratedTags();
        integrated.close();
        if (items.getOrThrow(key) == currentTag || currentTag.get(0) != zinc
                || !named.acceptsItem(tin) || named.acceptsItem(zinc))
            throw new AssertionError("Decoded ingredient missed tag reload");
        SmeltingChecks.marked(false);
        Files.delete(marked);
        var active = HighwayResourceReload.currentRegistries();
        checkSharpness(active, 7);
        if (active.registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(id).maxLevel() != 2)
            throw new AssertionError("Stale enchantment definition");
        Files.writeString(english, "{\"probe.new_key\":\"success\"}");
        for (var invalid : java.util.List.of("{}", source.replace("example:sample", "missing:effect"),
                source.substring(0, source.indexOf("\"effects\"")) + "\"effects\":{\"mite:host_level\":1}}",
                source.replace("#probe:reload", "#probe:missing"),
                source.replace("[\"minecraft:sharpness\"]", "\"#probe:missing\""))) {
            Files.writeString(file, invalid);
            try {
                ReloadChecks.reload(server);
                throw new AssertionError("Accepted invalid enchantment " + invalid);
            } catch (java.io.IOException expected) {
                if (HighwayResourceReload.currentRegistries() != active) throw new AssertionError("Failed rollback");
                checkSharpness(active, 7);
            }
        }
        if (!net.minecraft.StatCollector.func_94522_b("probe.save_only") || net.minecraft.StatCollector.func_94522_b("probe.new_key"))
            throw new AssertionError("Failed reload published translations");
        Files.delete(file);
        Files.delete(override);
        ReloadChecks.reload(server);
        if (net.minecraft.StatCollector.func_94522_b("probe.save_only") || !net.minecraft.StatCollector.func_94522_b("probe.new_key")
                || !"Copper Ingot".equals(net.minecraft.StatCollector.translateToLocal(languageKey)))
            throw new AssertionError("Stale server translations after reload");
        var removed = wire.invoke(null);
        checkSharpness(HighwayResourceReload.currentRegistries(), 2);
        Files.writeString(file, source);
        HighwayResourceReload.close(server);
        if (net.minecraft.StatCollector.func_94522_b("probe.new_key")) throw new AssertionError("Save translations leaked");
        // Replay the encoded server snapshots through the client receiver, including deletion.
        var receive = HighwayResourceReload.class.getDeclaredMethod("receive", DataMapSync.class, original.getClass());
        receive.setAccessible(true);
        var connection = new DataMapSync(() -> lifecycle.add("remote search"));
        try {
            receive.invoke(null, connection, original);
            checkSharpness(HighwayResourceReload.clientRegistries(), 2);
            SmeltingChecks.marked(true);
            var client = HighwayResourceReload.clientRegistries();
            var fixed = client.registryOrThrow(Registries.DAMAGE_TYPE);
            if (!localEvents.getLast().shouldUpdateStaticData()
                    || !client.registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(id).supportedItems().contains(zinc)
                    || client.registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(id).maxLevel() != 3)
                throw new AssertionError("Initial sync");
            receive.invoke(null, connection, updated);
            checkSharpness(HighwayResourceReload.clientRegistries(), 7);
            SmeltingChecks.marked(false);
            client = HighwayResourceReload.clientRegistries();
            // The empty overlay has no replace flag, so the lower mod pack contributes tin.
            var supported = client.registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(id).supportedItems();
            if (supported.size() != 1 || supported.get(0) != tin || !tin.is(key) || zinc.is(key)
                    || client.registryOrThrow(Registries.DAMAGE_TYPE) != fixed
                    || client.registryOrThrow(Registries.ENCHANTMENT).getValueOrThrow(id).maxLevel() != 2)
                throw new AssertionError("Client registry replacement");
            receive.invoke(null, connection, removed);
            checkSharpness(HighwayResourceReload.clientRegistries(), 2);
            if (HighwayResourceReload.clientRegistries().registryOrThrow(Registries.ENCHANTMENT).containsKey(id))
                throw new AssertionError("Client retained deleted entry");
        } finally {
            connection.close();
        }
        // A later connection starts at the current version without seeing the initial snapshot.
        var late = new DataMapSync(() -> lifecycle.add("remote search"));
        try {
            receive.invoke(null, late, updated);
            checkSharpness(HighwayResourceReload.clientRegistries(), 7);
            if (HighwayResourceReload.clientRegistries().registryOrThrow(Registries.ENCHANTMENT)
                    .getValueOrThrow(id).maxLevel() != 2) throw new AssertionError("Late join");
            try {
                receive.invoke(null, connection, original);
                throw new AssertionError("Accepted disconnected client's snapshot");
            } catch (java.lang.reflect.InvocationTargetException expected) {
                if (!(expected.getCause() instanceof java.io.IOException)) throw expected;
            }
            receive.invoke(null, late, removed);
            checkSharpness(HighwayResourceReload.clientRegistries(), 2);
            if (HighwayResourceReload.clientRegistries().registryOrThrow(Registries.ENCHANTMENT).containsKey(id))
                throw new AssertionError("Late client retained deleted entry");
        } finally {
            late.close();
        }
        if (!lifecycle.equals(java.util.List.of("local defaults", "local tags", "local search", "local tags", "local search",
                "remote defaults", "remote tags", "remote search", "remote tags", "remote search", "remote tags", "remote search",
                "remote defaults", "remote tags", "remote search", "remote tags", "remote search")))
            throw new AssertionError("Unexpected client lifecycle " + lifecycle);
        if (HighwayResourceReload.requiresTagSync() || !handle.contains(tin) || zinc.getData(MiteDataMaps.FUEL) != null)
            throw new AssertionError("Baseline not restored");
        reject(ReloadableServerResources::current);
        var invalid = Files.writeString(data.resolve("probe/reject.json"), "{}");
        try {
            HighwayResourceReload.open(server, save);
            throw new AssertionError("Listener failure was ignored");
        } catch (java.io.IOException expected) {
            if (!expected.getMessage().contains("event_peer:check")) throw expected;
        }
        reject(ReloadableServerResources::current);
        if (tin.getData(MiteDataMaps.FUEL) != null) throw new AssertionError("Published maps from failed listener");
        Files.delete(invalid);
        Files.writeString(map, "{");
        try {
            HighwayResourceReload.open(server, save);
            throw new AssertionError("Opened an invalid pack");
        } catch (java.io.IOException expected) {
            if (!expected.getMessage().contains("fuel.json")) throw expected;
        }
        Files.delete(map);
        var ingredient = Files.createDirectories(data.resolve("c/tags/item/ingots")).resolve("copper.json");
        Files.writeString(ingredient, "{\"values\":[\"example:zinc\"]}");
        ReloadChecks.verify(server, save, data, ingredient);
        var secondSave = Path.of("world-b");
        var zip = Files.createDirectories(secondSave.resolve("datapacks")).resolve("language.zip");
        try (var archive = new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))) {
            archive.putNextEntry(new java.util.zip.ZipEntry("data/"));
            archive.putNextEntry(new java.util.zip.ZipEntry("pack.mcmeta"));
            archive.write("""
                    {"filter":{"block":[{"namespace":"example","path":"lang/en_us.json"}]}}
                    """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            archive.putNextEntry(new java.util.zip.ZipEntry("assets/example/lang/en_us.json"));
            archive.write("{\"probe.zip\":\"ZIP\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        HighwayResourceReload.open(server, secondSave);
        if (!"ZIP".equals(net.minecraft.StatCollector.translateToLocal("probe.zip"))
                || net.minecraft.StatCollector.func_94522_b(languageKey))
            throw new AssertionError("ZIP translations or pack filter ignored");
        Files.writeString(secondSave.resolve("fish-datapacks.json"), "{\"enabled\":[]}");
        ReloadChecks.reload(server);
        if (net.minecraft.StatCollector.func_94522_b("probe.zip")
                || !"Copper Ingot".equals(net.minecraft.StatCollector.translateToLocal(languageKey)))
            throw new AssertionError("Disabled language pack retained");
        if (ReloadableServerResources.current().registries()
                .registryOrThrow(Registries.ENCHANTMENT).containsKey(id))
            throw new AssertionError("Leaked world enchantment");
        if (ReloadableServerResources.current() == first) throw new AssertionError("Retained previous session");
        if (HighwayResourceReload.requiresTagSync() || !handle.contains(tin) || handle.contains(zinc))
            throw new AssertionError("Leaked data from world-a");
        HighwayResourceReload.close(server);
        System.out.println("Server data sessions verified");
    }

    private static void checkBuiltinEffects() {
        var swiftness = BuiltInRegistries.POTION.get(Identifier.parse("minecraft:swiftness")).orElseThrow();
        if (!swiftness.value().getEffects().getFirst().getEffect().equals(net.minecraft.world.effect.MobEffects.SPEED) || BuiltInRegistries.POTION.containsKey(Identifier.parse("minecraft:speed")))
            throw new AssertionError("Potion formulas and mob effects must have distinct keys");
        var effectNames = java.util.List.of("speed", "slowness", "haste", "mining_fatigue", "strength",
                "instant_health", "instant_damage", "jump_boost", "nausea");
        for (int slot = 1; slot <= effectNames.size(); slot++) {
            var name = Identifier.withDefaultNamespace(effectNames.get(slot - 1));
            if (BuiltInRegistries.MOB_EFFECT.getValueOrThrow(name) != BuiltInRegistries.MOB_EFFECT.byId(slot))
                throw new AssertionError("Wrong mob effect slot for " + name);
        }
        var speed = BuiltInRegistries.MOB_EFFECT.getValueOrThrow(Identifier.parse("minecraft:speed"));
        var drink = BuiltInRegistries.CURSE.getValueOrThrow(Identifier.parse("mite:cannot_drink"));
        var iron = BuiltInRegistries.MATERIAL.getValueOrThrow(Identifier.parse("mite:iron"));
        if (speed != net.minecraft.world.effect.MobEffects.SPEED.value() || BuiltInRegistries.MOB_EFFECT.byId(Potion.moveSpeed.id) != speed
                || BuiltInRegistries.NATIVE_ENCHANTMENT.getValueOrThrow(Identifier.parse("minecraft:sharpness")) != Enchantment.sharpness
                || drink != net.minecraft.Curse.cannot_drink || BuiltInRegistries.CURSE.byId(drink.id) != drink
                || iron != net.minecraft.Material.iron
                || BuiltInRegistries.MATERIAL.getValueOrThrow(Identifier.parse("mite:carpet")) != net.minecraft.Material.materialCarpet
                || BuiltInRegistries.MATERIAL.getValue(Identifier.parse("fish:liquid")) == null
                || BuiltInRegistries.MOB_EFFECT.size() < 20 || BuiltInRegistries.NATIVE_ENCHANTMENT.size() < 20
                || BuiltInRegistries.CURSE.size() < 16 || BuiltInRegistries.MATERIAL.size() < 90) {
            throw new AssertionError("Incomplete Potion, Enchantment, Curse or Material registry");
        }
    }

    private static final class ProbePotion extends net.minecraft.world.effect.MobEffect {
        private ProbePotion() { super(net.minecraft.world.effect.MobEffectCategory.BENEFICIAL, 0x123456); }
    }

    private static final class ProbeEnchantment extends Enchantment {
        private ProbeEnchantment(int id) { super(id, EnumRarity.common, 1); }
        @Override public String getNameSuffix() { return "probe"; }
        @Override public boolean canEnchantItem(Item item) { return true; }
        @Override public boolean isOnCreativeTab(CreativeTabs tab) { return false; }
    }

    private static void checkBuiltinTypes() {
        var entities = BuiltInRegistries.ENTITY_TYPE;
        var tiles = BuiltInRegistries.BLOCK_ENTITY_TYPE;
        if (entities.size() != 85 || tiles.size() != 21 || net.minecraft.EntityList.entries.size() != 85) {
            throw new AssertionError("Incomplete R196 type tables");
        }
        for (Object raw : net.minecraft.EntityList.entries) {
            var entry = (net.minecraft.EntityListEntry) raw;
            Class<?> clazz = entry._class;
            var type = Highway.getEntityType(clazz.asSubclass(net.minecraft.Entity.class)).orElseThrow();
            if (entities.byId(entry.id) != type || entities.getId(type) != entry.id
                    || net.minecraft.EntityList.getClassFromID(entry.id) != clazz) {
                throw new AssertionError("Incorrect entity slot for " + entry.name);
            }
        }
        if (entities.byId(200) != entities.getValueOrThrow(Identifier.parse("minecraft:end_crystal"))
                || entities.byId(512) != entities.getValueOrThrow(Identifier.parse("mite:ghoul"))) {
            throw new AssertionError("Incorrect built-in entity names");
        }
        for (var type : tiles) {
            var instance = type.create();
            if (Highway.getBlockEntityType(instance.getClass()).orElseThrow() != type) {
                throw new AssertionError("Incorrect factory for " + type.key());
            }
        }
        var strongbox = tiles.getValueOrThrow(Identifier.parse("mite:strongbox"));
        if (!strongbox.isValid(Block.chestCopper) || strongbox.isValid(Block.chest)) {
            throw new AssertionError("Incorrect strongbox blocks");
        }
        var customStrongboxId = Identifier.parse("example:titanium_strongbox");
        var explicitStrongboxId = Identifier.parse("example:explicit_strongbox");
        if (BuiltInRegistries.BLOCK.containsKey(customStrongboxId)) {
            var titaniumStrongbox = (net.minecraft.world.level.block.StrongboxBlock)
                    BuiltInRegistries.BLOCK.getValueOrThrow(customStrongboxId);
            var explicitStrongbox = (net.minecraft.BlockStrongbox) BuiltInRegistries.BLOCK.getValueOrThrow(explicitStrongboxId);
            if (!strongbox.isValid(titaniumStrongbox) || !strongbox.isValid(explicitStrongbox)
                    || Highway.getBlockEntityType(titaniumStrongbox).orElseThrow() != strongbox
                    || Highway.getBlockEntityType(explicitStrongbox).orElseThrow() != strongbox) {
                throw new AssertionError("Custom strongbox blocks missing from mite:strongbox");
            }
            if (!titaniumStrongbox.chestTexture().equals(
                    Identifier.parse("example:textures/entity/chest/titanium_strongbox.png"))) {
                throw new AssertionError("Unexpected strongbox chest texture " + titaniumStrongbox.chestTexture());
            }
            var customTile = (net.minecraft.TileEntityStrongbox) titaniumStrongbox.createNewTileEntity(null);
            if (!"container.example.titanium_strongbox".equals(customTile.getUnlocalizedInvName())) {
                throw new AssertionError("Unexpected custom strongbox title " + customTile.getUnlocalizedInvName());
            }
            var explicitTile = (net.minecraft.TileEntityStrongbox) explicitStrongbox.createNewTileEntity(null);
            var titanium = BuiltInRegistries.MATERIAL.getValueOrThrow(Identifier.parse("example:titanium"));
            try {
                var materialNameField = net.minecraft.Material.class.getDeclaredField("name");
                materialNameField.setAccessible(true);
                String expectedDefaultTitle = "container.strongbox." + materialNameField.get(titanium);
                if (!expectedDefaultTitle.equals(explicitTile.getUnlocalizedInvName())) {
                    throw new AssertionError("Unexpected default strongbox title " + explicitTile.getUnlocalizedInvName());
                }
                var providersField = net.neoforged.neoforge.capabilities.BlockCapability.class.getDeclaredField("providers");
                providersField.setAccessible(true);
                @SuppressWarnings("unchecked")
                var providers = (java.util.Map<Block, ?>) providersField.get(
                        net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK);
                if (!providers.containsKey(titaniumStrongbox) || !providers.containsKey(explicitStrongbox)) {
                    throw new AssertionError("Missing item capability for custom strongbox blocks");
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            var wrapper = net.neoforged.neoforge.transfer.item.VanillaContainerWrapper.of(customTile);
            customTile.setInventorySlotContents(0, new net.minecraft.ItemStack(Item.stick, 2));
            try (var tx = net.neoforged.neoforge.transfer.transaction.Transaction.openRoot()) {
                int extracted = wrapper.extract(0, net.neoforged.neoforge.transfer.item.ItemResource.of(Item.stick), 1, tx);
                if (extracted != 0) throw new AssertionError("Strongbox allowed capability extraction: " + extracted);
            }
        }
    }

    record TestPack(String domain, java.util.Map<String, String> files) implements net.minecraft.ResourcePack {
        TestPack(java.util.Map<String, String> files) { this("example", files); }
        public String getPackName() { return domain; }
        public java.util.Set<String> getResourceDomains() { return java.util.Set.of(domain); }
        public boolean resourceExists(net.minecraft.ResourceLocation file) {
            return files.containsKey(file.getResourcePath());
        }
        public java.io.InputStream getInputStream(net.minecraft.ResourceLocation file) {
            if (file.getResourcePath().equals("sounds/copper.ogg"))
                return getClass().getClassLoader().getResourceAsStream("assets/example/sounds/copper.ogg");
            return new java.io.ByteArrayInputStream(files.get(file.getResourcePath()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        public java.awt.image.BufferedImage getPackImage() { return null; }
        public net.minecraft.MetadataSection getPackMetadata(net.minecraft.MetadataSerializer serializer, String name) {
            return null;
        }
    }

    private static void checkAtlas() throws Exception {
        var manager = new net.minecraft.SimpleReloadableResourceManager(null);
        var base = new TestPack(java.util.Map.of(
                "textures/item/metals/test.png", "modern",
                "textures/item/metals/test.png.mcmeta", "{}",
                "textures/items/metals/test.png", "old",
                "textures/block/ore.png", "ore"));
        var override = new TestPack(java.util.Map.of("textures/items/metals/test.png", "override"));
        var item = new net.minecraft.ResourceLocation("example", "textures/items/metals/test.png", false);
        var block = new net.minecraft.ResourceLocation("example", "textures/blocks/ore.png", false);
        manager.reloadResourcePack(base);
        var sprite = manager.getResource(AtlasTextures.resolve(manager, item));
        try (var stream = sprite.getInputStream()) {
            if (!sprite.hasMetadata() || !"modern".equals(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))) {
                throw new AssertionError("Sprite image and metadata");
            }
        }
        if (!"textures/block/ore.png".equals(AtlasTextures.resolve(manager, block).getResourcePath())
                || !"x".equals(AtlasTextures.sprite("x:ore", false).getResourceDomain())) {
            throw new AssertionError("Block path or short namespace");
        }
        manager.reloadResourcePack(override);
        var replacement = manager.getResource(AtlasTextures.resolve(manager, item));
        try (var stream = replacement.getInputStream()) {
            if (replacement.hasMetadata() || !"override".equals(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))) {
                throw new AssertionError("Higher priority legacy pack must win");
            }
        }
    }

    private static void checkRecipes(Item ingot) {
        var recipes = net.minecraft.CraftingManager.getInstance().getRecipeList();
        var grid = new net.minecraft.InventoryCrafting(null, 3, 3);
        for (Item[] pair : new Item[][]{{ingot, Item.stick}, {Item.stick, Item.ingotCopper},
                {Item.ingotCopper, ingot}, {ingot, Item.ingotCopper}, {Item.ingotIron, Item.stick}, {ingot, ingot}}) {
            var slots = new net.minecraft.ItemStack[9];
            slots[0] = new net.minecraft.ItemStack(pair[0]);
            slots[1] = new net.minecraft.ItemStack(pair[1]);
            grid.setInventory(slots);
            int count = 0;
            for (Object entry : recipes) {
                var recipe = (net.minecraft.IRecipe) entry;
                if (org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks.recipeId(recipe) != null
                        && recipe.matches(grid, null)) {
                    var result = recipe.getCraftingResult(grid);
                    if (result.item_stack.getItem() != Item.copperNugget || result.getUnmodifiedDifficulty() <= 0)
                        throw new AssertionError("Incorrect result or missing MITE difficulty");
                    count += result.item_stack.stackSize;
                }
            }
            int expected = pair[0] == Item.ingotIron || pair[0] == ingot && pair[1] == ingot ? 0
                    : pair[0] == Item.stick || pair[1] == Item.stick ? 2 : 3;
            if (count != expected) throw new AssertionError("Crafting output " + count + " expected " + expected);
        }
    }

    private static void checkTranslations() throws Exception {
        var generated = new java.util.HashMap<String, String>();
        for (String name : java.util.List.of("lang/en_us.json", "lang/zh_cn.json")) {
            try (var stream = HighwayProbe.class.getClassLoader().getResourceAsStream("assets/example/" + name)) {
                generated.put(name, new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        var resources = new net.minecraft.SimpleReloadableResourceManager(null);
        resources.reloadResourcePack(new TestPack(generated));
        var translations = new java.util.HashMap<String,String>();
        org.moddedmite.fishloader.builtin.resource.game.language.LanguageLoader.load(resources, java.util.List.of("en_US", "zh_CN"), translations);
        if (!"基础".equals(translations.get("example.base"))
                || !"铜锭".equals(translations.get("item.example.copper_ingot"))
                || !"铜矿石".equals(translations.get("block.example.copper_ore"))
                || !"铜弹".equals(translations.get("entity.example.shared_type"))
                || !"铜锭碰撞".equals(translations.get("subtitles.example.copper")))
            throw new AssertionError("Generated Chinese translation");
        resources.reloadResourcePack(new TestPack(java.util.Map.of("lang/en_us.json", """
                {"example.format":"%1$s %2$d %.2f %%","menu.custom_options.title":"override",
                 "menu.custom_screen_info":"override"}
                """)));
        org.moddedmite.fishloader.builtin.resource.game.language.LanguageLoader.load(resources, java.util.List.of("en_US", "zh_CN"), translations);
        if (!"%1$s %2$s %s %%".equals(translations.get("example.format"))
                || "override".equals(translations.get("menu.custom_options.title"))
                || "override".equals(translations.get("menu.custom_screen_info")))
            throw new AssertionError("Language fallback or numeric placeholder conversion");
        var base = new java.util.HashMap<String, String>();
        base.put("lang/en_us.json", """
                {"item.example.copper_ingot":"Copper","block.example.copper_ore":"Ore"}
                """);
        base.put("lang/zh_CN.lang", "item.example.copper_ingot.name=旧名\n");
        base.put("lang/zh_cn.json", """
                {"item.example.copper_ingot":"铜锭","block.example.copper_ore":"铜矿","entity.example.shared_type":"铜弹"}
                """);
        var manager = new net.minecraft.SimpleReloadableResourceManager(null);
        var assets = Files.createTempDirectory(Path.of("."), "language-assets");
        try {
            manager.reloadResourcePack(new net.minecraft.DefaultResourcePack(assets.toFile()));
        } finally {
            Files.delete(assets);
        }
        manager.reloadResourcePack(new TestPack(base));
        manager.reloadResourcePack(new TestPack(java.util.Map.of("lang/zh_CN.lang", "block.example.copper_ore=铜矿石\n")));
        var language = new net.minecraft.LanguageManager(null, "zh_CN");
        language.onResourceManagerReload(manager);
        var ore = BuiltInRegistries.BLOCK.getValue(Identifier.parse("example:copper_ore"));
        var ingot = BuiltInRegistries.ITEM.getValue(Identifier.parse("example:copper_ingot"));
        if (!"铜矿石".equals(ore.getLocalizedName()) || !"铜矿石".equals(new net.minecraft.ItemStack(ore).getDisplayName())
                || !"铜锭".equals(ingot.getItemDisplayName())) throw new AssertionError("Modern display names");
        var projectile = BuiltInRegistries.ENTITY_TYPE.getValueOrThrow(Identifier.parse("example:shared_type")).create(null);
        if (!"铜弹".equals(projectile.getEntityName())) throw new AssertionError("Modern entity name");
        base.remove("lang/zh_cn.json");
        base.remove("lang/en_us.json");
        language.onResourceManagerReload(manager);
        if (!"旧名".equals(ingot.getItemDisplayName())) throw new AssertionError("Legacy name after reload");
    }

    /** Fixtures stop the actual game methods immediately after the expected freeze point. */
    public static final class StartupBoundary extends Error {}

    private static void checkDataRegistration(String side) throws java.io.IOException {
        RegistryBootstrap.beginDataGeneration();
        var version = net.minecraft.SharedConstants.getCurrentVersion();
        if (!version.id().equals(KnownPack.vanilla("core").version()) || version.protocolVersion() != 78
                || version.packVersion(PackType.SERVER_DATA).major() != 129
                || version.packVersion(PackType.CLIENT_RESOURCES).major() != 104)
            throw new AssertionError("Wrong R196 version or pack formats on " + side);
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA,
                ResourcePackLoader.openModPacks(PackType.SERVER_DATA, java.util.Set.of("highway_example")))) {
            var recipe = manager.getResourceOrThrow(Identifier.parse("example:recipe/peer.json"));
            var copper = manager.getResourceOrThrow(Identifier.parse("c:tags/item/ingots/copper.json"));
            if (!recipe.sourcePackId().equals("mod/event_peer") || recipe.readAllAsString().isBlank()
                    || !copper.sourcePackId().equals("mod/fish-highway") || !copper.readAllAsString().contains("copper_ingot")
                    || manager.listPacks().anyMatch(pack -> pack.packId().equals("mod/only_data")))
                throw new AssertionError("Incorrect dependency packs on " + side);
        }
        try (var client = new MultiPackResourceManager(PackType.CLIENT_RESOURCES,
                ResourcePackLoader.openModPacks(PackType.CLIENT_RESOURCES, java.util.Set.of("highway_example")))) {
            var sound = client.getResourceOrThrow(Identifier.parse("only_assets:sounds.json"));
            if (!sound.sourcePackId().equals("mod/only_assets") || !sound.readAllAsString().equals("{}")
                    || client.getResource(Identifier.parse("example:recipe/peer.json")).isPresent())
                throw new AssertionError("Incorrect client dependency pack on " + side);
        }
        try (var excluded = new MultiPackResourceManager(PackType.SERVER_DATA,
                ResourcePackLoader.openModPacks(PackType.SERVER_DATA, java.util.Set.of("event_peer")))) {
            if (excluded.getResource(Identifier.parse("example:recipe/peer.json")).isPresent())
                throw new AssertionError("Generation target exposed its old pack");
        }
        var repository = new net.minecraft.server.packs.repository.PackRepository(
                ResourcePackLoader.buildPackFinder(net.xiaoyu233.fml.ModResourceManager.packRoots(), PackType.SERVER_DATA));
        repository.reload();
        if (!java.util.List.copyOf(repository.getSelectedIds()).equals(java.util.List.of(ResourcePackLoader.MOD_DATA_ID))
                || repository.isAvailable("mod/minecraft")) throw new AssertionError("Invalid visible mod packs");
        try (var dataPacks = new MultiPackResourceManager(PackType.SERVER_DATA, repository.openAllSelected())) {
            var borrowed = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, dataPacks.listPacks().toList());
            if (!dataPacks.getResourceOrThrow(Identifier.parse("only_data:hidden.json")).sourcePackId().equals("mod/only_data")
                    || !borrowed.getResourceOrThrow(Identifier.parse("only_assets:sounds.json")).sourcePackId().equals("mod/only_assets"))
                throw new AssertionError("Runtime discovery lost a single-tree mod on " + side);
        }
        var roots = net.xiaoyu233.fml.ModResourceManager.packRoots();
        if (!roots.keySet().containsAll(java.util.List.of("only_assets", "only_data", "fishloader", "fish-highway"))
                || roots.get("only_assets").stream().noneMatch(root -> Files.isDirectory(root.resolve("assets")))
                || roots.get("only_data").stream().noneMatch(root -> Files.isDirectory(root.resolve("data"))))
            throw new AssertionError("Wrong pack roots on " + side + ": " + roots);
        var order = net.xiaoyu233.fml.ModResourceManager.resourceSources().stream()
                .map(mod -> mod.getMetadata().getId()).filter(roots::containsKey).toList();
        if (!order.equals(java.util.List.copyOf(roots.keySet())))
            throw new AssertionError("Resource priority changed on " + side);
        if (!net.neoforged.neoforge.data.loading.DatagenModLoader.isRunningDataGen()
                || !RegistryBootstrap.frozen() || HighwayResourceReload.game() != null
                || !RegistryBootstrap.dataMaps().isEmpty())
            throw new AssertionError("Incorrect registration boundary");
        var lookup = net.minecraft.core.HolderLookup.Provider.builtins();
        var items = lookup.lookupOrThrow(Registries.ITEM);
        var blocks = lookup.lookupOrThrow(Registries.BLOCK);
        var air = Identifier.parse("minecraft:air");
        var airBlock = blocks.getOrThrow(ResourceKey.create(Registries.BLOCK, air));
        var airItem = items.getOrThrow(ResourceKey.create(Registries.ITEM, air));
        if (airBlock != net.minecraft.Blocks.AIR.builtInRegistryHolder() || airItem != net.minecraft.Items.AIR.builtInRegistryHolder()
                || Item.byBlock(airBlock.value()) != airItem.value() || Item.byBlock(Block.bed) != Item.itemsList[Block.bed.blockID]
                || Block.blocksList[0] != null || Item.itemsList[0] != null
                || ((net.minecraft.world.level.block.state.BlockStateAccess) airBlock.value()).defaultBlockState()
                        != net.minecraft.world.level.block.state.BlockState.AIR)
            throw new AssertionError("Invalid AIR registration");
        var airBytes = new java.io.ByteArrayOutputStream();
        BlockState.STREAM_CODEC.encode(StreamCodec.IO.writing(new java.io.DataOutputStream(airBytes)), BlockState.AIR);
        var airInput = new java.io.DataInputStream(new java.io.ByteArrayInputStream(airBytes.toByteArray()));
        if (BlockState.STREAM_CODEC.decode(StreamCodec.IO.reading(airInput)) != BlockState.AIR || airInput.available() != 0)
            throw new AssertionError("Invalid AIR block state round trip");
        for (var name : java.util.List.of("minecraft:air", "minecraft:stone", "mite:adamantium_shovel",
                "example:new_chip", "example:separate_form", "event_peer:token")) {
            var key = ResourceKey.create(Registries.ITEM, Identifier.parse(name));
            var ref = items.getOrThrow(key);
            var deferred = net.neoforged.neoforge.registries.DeferredItem.createItem(key);
            if (!ref.isBound() || ref.areComponentsBound() || deferred.getDelegate() != ref
                    || ref.value() != BuiltInRegistries.ITEM.getValue(key.identifier())
                    || ref.value().builtInRegistryHolder() != ref || ref.value() != deferred.get() || items.listElements().noneMatch(h -> h == ref))
                throw new AssertionError("Invalid datagen item " + key);
        }
        var chip = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("example:new_chip")));
        net.minecraft.world.level.ItemLike deferredChip = net.neoforged.neoforge.registries.DeferredItem.createItem(chip.key());
        if (deferredChip.asItem() != chip.value() || chip.value().asItem() != chip.value()
                || Block.bed.asItem() != Item.itemsList[Block.bed.blockID] || net.minecraft.Blocks.AIR.asItem() != net.minecraft.Items.AIR)
            throw new AssertionError("ItemLike resolution before component binding");
        try {
            deferredChip.asItem().getDefaultInstance();
            throw new AssertionError("Constructed a default stack before components were bound");
        } catch (NullPointerException expected) {
            // A real stack reads the holder's component prototype.
        }
        var patch = DataComponentPatch.builder().set(DataComponents.MAX_STACK_SIZE, 7)
                .remove(DataComponents.REPAIR_COST).build();
        var template = new ItemStackTemplate(chip, 3, patch);
        var recipeKey = ResourceKey.create(Registries.RECIPE, Identifier.parse("example:template_probe"));
        var explicit = ResourceKey.create(Registries.RECIPE, Identifier.parse("other:explicit"));
        var scoped = ResourceKey.create(Registries.RECIPE, Identifier.parse("nested:new_chip"));
        var bootstrap = RecipeProvider.asBootstrap(ctx -> new RecipeProvider(ctx, "example", always()) {
            @Override protected void buildRecipes() {
                var input = Ingredient.of(chip);
                CustomCraftingRecipeBuilder.customCrafting(RecipeCategory.REDSTONE,
                        (info, book) -> new ShapelessRecipe(info, book, template, java.util.List.of(input)))
                        .group("custom").save(output, "other:custom");
                twoByTwoPacker(RecipeCategory.BUILDING_BLOCKS, Item.ingotCopper, chip.value());
                var builder = shaped(RecipeCategory.TOOLS, template).group("probe").showNotification(false)
                        .define('C', input).pattern("   ").pattern(" CC").pattern("   ");
                reject(() -> builder.define('C', input));
                reject(() -> builder.define(' ', input));
                reject(() -> builder.pattern("CC"));
                reject(() -> builder.save(output, "new_chip"));
                try (var outer = output.withContext(b -> b.forMod("nested").withConditions(modLoaded("peer")))) {
                    var copy = output.withConditions(itemRegistered(chip.key().identifier()));
                    try (var inner = outer.withContext(b -> b.forMod(null))) {
                        builder.save(output, explicit);
                        builder.save(output, "retained:original");
                        builder.save(copy);
                    }
                }
                builder.save(output, "ignored:template_probe");
                reject(() -> new SmeltingRecipe(input, template, 0));
                reject(() -> new SmeltingRecipe(input, template, 128));
                output.accept(ResourceKey.create(Registries.RECIPE, Identifier.parse("example:heat")),
                        new SmeltingRecipe(input, template, 127));
            }
        });
        var cloner = new net.minecraft.core.Cloner.Factory().addCodec(Registries.RECIPE, Recipe.DIRECT_CODEC);
        var registryPatch = new net.minecraft.core.RegistrySetBuilder().add(Registries.RECIPE, bootstrap)
                .buildPatch(lookup, lookup, cloner);
        var recipes = registryPatch.full();
        var guards = registryPatch.conditionsByRegistry().get(Registries.RECIPE);
        if (!java.util.List.of(always()).equals(guards.get(recipeKey))
                || !java.util.List.of(always(), modLoaded("peer")).equals(guards.get(explicit))
                || !guards.containsKey(ResourceKey.create(Registries.RECIPE, Identifier.parse("retained:original")))
                || !java.util.List.of(always(), modLoaded("peer"), itemRegistered(chip.key().identifier())).equals(guards.get(scoped)))
            throw new AssertionError("Recipe scope or condition order " + guards);
        if (!(recipes.getOrThrow(ResourceKey.create(Registries.RECIPE, Identifier.parse("example:heat"))).value()
                instanceof SmeltingRecipe smelting) || smelting.heatLevel() != 127 || smelting.resultCount() != 3)
            throw new AssertionError("Smelting recipe patch");
        if (!(recipes.getOrThrow(ResourceKey.create(Registries.RECIPE, Identifier.parse("other:custom"))).value()
                instanceof ShapelessRecipe custom) || custom.category() != CraftingBookCategory.REDSTONE
                || !custom.group().equals("custom") || !custom.showNotification())
            throw new AssertionError("Custom crafting factory lost category, group or notification");
        if (!(recipes.getOrThrow(ResourceKey.create(Registries.RECIPE, Identifier.parse("example:copper_ingot"))).value()
                instanceof ShapedRecipe packed) || packed.getWidth() != 2 || packed.getHeight() != 2
                || packed.category() != CraftingBookCategory.BUILDING)
            throw new AssertionError("Packing recipe lost dimensions or default namespace");
        var shaped = registryPatch.patches().getOrThrow(recipeKey).value();
        reject(() -> new net.minecraft.core.RegistrySetBuilder().add(Registries.RECIPE, ctx -> {
            ctx.register(recipeKey, shaped);
            ctx.register(recipeKey, shaped);
        }).buildPatch(lookup, lookup, cloner));
        var ops = recipes.jsonOps();
        var recipeHolder = Recipe.CODEC.parse(ops, Recipe.KEY_CODEC.encodeStart(ops, recipeKey).getOrThrow()).getOrThrow();
        var body = Recipe.DIRECT_CODEC.encodeStart(ops, recipeHolder.value()).getOrThrow().getAsJsonObject();
        if (!(recipeHolder.value() instanceof ShapedRecipe clone) || clone == shaped || clone.getWidth() != 2
                || clone.getHeight() != 1 || clone.showNotification() || !clone.group().equals("probe")
                || clone.category() != CraftingBookCategory.EQUIPMENT || chip.areComponentsBound()
                || !ItemStackTemplate.CODEC.parse(ops, body.get("result")).getOrThrow().equals(template))
            throw new AssertionError("Recipe patch changed unbound template, pattern or book info");
        var templates = ResourceKey.<ItemStackTemplate>createRegistryKey(Identifier.parse("example:templates"));
        var entry = ResourceKey.create(templates, Identifier.parse("example:chip"));
        var patched = new net.minecraft.core.RegistrySetBuilder().add(templates, ctx -> {
            if (ctx.lookup(Registries.ITEM).getOrThrow(chip.key()) != chip
                    || ctx.lookup(Registries.BLOCK).getOrThrow(airBlock.key()) != airBlock)
                throw new AssertionError("Bootstrap lost static holder identity");
            ctx.register(entry, template);
        }).buildPatch(lookup, lookup, new net.minecraft.core.Cloner.Factory().addCodec(templates, ItemStackTemplate.CODEC));
        var cloned = patched.full().lookupOrThrow(templates).getOrThrow(entry).value();
        if (cloned == template || cloned.typeHolder() != chip || cloned.typeHolder().areComponentsBound()
                || cloned.count() != 3 || !cloned.equals(template))
            throw new AssertionError("Registry patch changed the unbound item template");
        var remainder = template.getCraftingRemainder();
        if (remainder == null || remainder.count() != 2 || remainder.typeHolder().areComponentsBound()
                || !remainder.canPerformAction(net.minecraft.world.item.MiteItemAbilities.ARROW_AMMO))
            throw new AssertionError("Template queries must work before component binding");
        try {
            new ItemStackTemplate(airItem);
            throw new AssertionError("Accepted AIR template");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("non-empty")) throw expected;
        }
        try {
            template.withCount(0);
            throw new AssertionError("Accepted zero count template");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("non-empty")) throw expected;
        }
        try {
            template.get(DataComponents.MAX_STACK_SIZE);
            throw new AssertionError("Read unbound prototype through patch");
        } catch (NullPointerException expected) {
            // The prototype is required even when the requested value is patched.
        }
        var encoded = ItemStackTemplate.CODEC.encodeStart(JsonOps.INSTANCE, template).getOrThrow();
        var simple = ItemStackTemplate.CODEC.encodeStart(JsonOps.INSTANCE, new ItemStackTemplate(chip)).getOrThrow();
        if (!ItemStackTemplate.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow().equals(template)
                || !encoded.getAsJsonObject().getAsJsonObject("components").has("!minecraft:repair_cost")
                || simple.getAsJsonObject().size() != 1
                || ItemStackTemplate.CODEC.parse(JsonOps.INSTANCE, simple.getAsJsonObject().get("id")).getOrThrow().item() != chip
                || ItemStackTemplate.CODEC.encodeStart(JsonOps.INSTANCE, template.withCount(100)).isSuccess()
                || Item.CODEC.encodeStart(JsonOps.INSTANCE, airItem).isSuccess()
                || Item.CODEC_WITH_BOUND_COMPONENTS.encodeStart(JsonOps.INSTANCE, chip).isSuccess())
            throw new AssertionError("Template codec before binding: " + encoded);
        var bytes = new java.io.ByteArrayOutputStream();
        ItemStackTemplate.STREAM_CODEC.encode(new RegistryFriendlyByteBuf(new java.io.DataOutputStream(bytes), lookup), template);
        var input = new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()));
        if (!ItemStackTemplate.STREAM_CODEC.decode(new RegistryFriendlyByteBuf(input, lookup)).equals(template)
                || input.available() != 0) throw new AssertionError("Template stream round trip");
        try {
            template.create();
            throw new AssertionError("Created template stack before binding");
        } catch (NullPointerException expected) {
            // Only encoding is available here.
        }
        var pending = BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).stream()
                .filter(batch -> batch.key().equals(Registries.ITEM)).findFirst().orElseThrow();
        var defaults = new java.util.IdentityHashMap<Object, net.minecraft.core.component.DataComponentMap>();
        pending.forEach(defaults::put);
        var level = BuiltInRegistries.DATA_COMPONENT_TYPE.getValueOrThrow(Identifier.parse("example:deferred_level"));
        if (defaults.size() != BuiltInRegistries.ITEM.size()
                || !Integer.valueOf(4).equals(defaults.get(chip).get(level))
                || defaults.get(chip).get(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE) != 16
                || items.listElements().anyMatch(holder -> holder.areComponentsBound()))
            throw new AssertionError("Preparing component defaults must not bind items");
        try {
            chip.value().components();
            throw new AssertionError("Unbound components were readable");
        } catch (NullPointerException expected) {
            // Only PendingComponents.apply() publishes these values.
        }
        var source = blocks.getOrThrow(ResourceKey.create(Registries.BLOCK, Identifier.parse("example:separate_source")));
        var form = items.getOrThrow(ResourceKey.create(Registries.ITEM, Identifier.parse("example:separate_form")));
        if (!Integer.valueOf(1).equals(defaults.get(form).get(level)))
            throw new AssertionError("Game modifiers ran during data generation");
        if (!source.isBound() || source.value().builtInRegistryHolder() != source || Item.BY_BLOCK.get(source.value()) != form.value()
                || ((ItemBlock) form.value()).getBlock() != source.value()
                || ((net.minecraft.world.level.block.state.BlockStateAccess) source.value()).defaultBlockState().getBlock() != source.value())
            throw new AssertionError("Block identity or default state");
        if ("server".equals(side)) {
            if (net.xiaoyu233.fml.relaunch.Launch.knotLoader.isClassLoaded("net.minecraft.client.core.registries.BuiltInClientRegistries")
                    || net.xiaoyu233.fml.relaunch.Launch.knotLoader.isClassLoaded("net.neoforged.neoforge.client.registries.ClientRegistryManager"))
                throw new AssertionError("Server loaded client registries");
            System.out.println("SERVER_REGISTRIES_VERIFIED");
        } else if (!net.minecraft.client.core.registries.BuiltInClientRegistries.PARTICLE_PROVIDER
                .containsKey(Identifier.parse("example:copper_spark"))) {
            throw new AssertionError("Client registration missing");
        }
        reject(RegistryBootstrap::beginDataGeneration);
        reject(RegistryBootstrap::finish);
        System.out.println("DATA_REGISTRATION_VERIFIED " + side);
    }

    private static void checkAutomaticFreeze(String side) throws Exception {
        try {
            if ("server".equals(side)) {
                net.minecraft.server.MinecraftServer.main(new String[0]);
            } else {
                ModEntrypoints.initializeClient();
                var dir = new java.io.File(".");
                new net.minecraft.Minecraft(new net.minecraft.Session("Probe", "test"), 800, 600, false,
                        false, dir, dir, dir, java.net.Proxy.NO_PROXY, "probe");
            }
            throw new AssertionError("Missing startup boundary fixture");
        } catch (StartupBoundary expected) {
            if (!BuiltInRegistries.isFrozen()) throw new AssertionError("Automatic registry freeze missing");
            var states = org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates.get();
            var stone = net.minecraft.world.level.block.state.BlockState.of(Block.stone, 15);
            if (!states.decode(0).isAir() || !states.decode(states.encode(stone)).equals(stone))
                throw new AssertionError("Frozen state ranges");
            var copper = net.neoforged.neoforge.common.Tags.Blocks.ORES_COPPER;
            if (!net.minecraft.world.level.block.state.BlockState.of(Block.oreCopper, 0).is(copper)
                    || states.decode(0).is(copper) || stone.is(copper)) throw new AssertionError("Block tags");
            checkGameSlots();
            if (Item.shovelAdamantium.components() != Item.shovelAdamantium.builtInRegistryHolder().components()
                    || Item.shovelAdamantium.getDefaultMaxStackSize() != 1)
                throw new AssertionError("Bound default components");
            WorldEventChecks.mealsAfterFreeze();
            reject(() -> new ProbeItem(6001));
            System.out.println("Highway automatic freeze verified on " + side);
        }
    }

    private static void checkFactoryFailure() {
        var first = Identifier.parse("probe:first");
        var second = Identifier.parse("probe:second");
        var batch = Highway.batch();
        var handle = batch.item(first, AutoItem::new);
        var failure = new IllegalStateException("Test factory failure");
        batch.item(second, () -> {
            new AutoItem();
            throw failure;
        });
        try {
            batch.register();
            throw new AssertionError("Failed construction was accepted");
        } catch (IllegalStateException expected) {
            if (expected != failure) throw expected;
        }
        if (BuiltInRegistries.ITEM.containsKey(first) || BuiltInRegistries.ITEM.containsKey(second)) {
            throw new AssertionError("Published a partial batch");
        }
        reject(handle::get);
        reject(AutoItem::new);
        reject(() -> Highway.registerItem(first, AutoItem::new));
        reject(RegistryBootstrap::finish);
        reject(() -> new ProbeItem(6001));
        System.out.println("Highway failed batch isolated");
    }

    private static void checkSafeguards() {
        var name = Identifier.parse("example:copper_ore");
        Block ore = BuiltInRegistries.BLOCK.getValue(name);
        Item form = BuiltInRegistries.ITEM.getValue(name);
        Item ingot = BuiltInRegistries.ITEM.getValue(Identifier.parse("example:copper_ingot"));
        if (ore.blockID < 256 || ore.blockID > 4095 || ore.blockID != form.itemID || ingot.itemID < 4096
                || ingot.itemID >= 32000 || ore.getItemStackLimit() != form.getItemStackLimit(0, 0)) {
            throw new AssertionError("Highway runtime slot or stack limit mismatch");
        }
        var foreign = ResourceKey.<Item>createRegistryKey(Identifier.parse("probe:foreign"));
        var wrong = ResourceKey.create(foreign, Identifier.parse("probe:unknown"));
        reject(() -> Highway.registerItem(wrong, AutoItem::new));
        reject(() -> Highway.batch().item(wrong, AutoItem::new));
        reject(() -> BuiltInRegistries.ITEM.getValueOrThrow(wrong.identifier()));
        var items = BuiltInRegistries.ITEM;
        int coal = items.getIdOrThrow(items.getValue(Identifier.parse("example:coal")));
        int tin = items.getIdOrThrow(items.getValue(Identifier.parse("example:tin")));
        int zinc = items.getIdOrThrow(items.getValue(Identifier.parse("example:zinc")));
        if (!(coal < tin && tin < zinc)) throw new AssertionError("Wrong batch order");
        reject(() -> new ProbeItem(form.itemID));
        reject(() -> new ProbeItem(ingot.itemID));
        reject(AutoItem::new);
        reject(() -> Highway.registerItem(name, () -> { throw new AssertionError("Duplicate factory ran"); }));
        var batch = Highway.batch();
        var early = batch.item(Identifier.parse("probe:a"), () -> { throw new AssertionError("Early factory"); });
        reject(early::get);
        batch.item(name, AutoItem::new);
        reject(batch::register);
        if (Item.itemsList[form.itemID] != form || Item.itemsList[ingot.itemID] != ingot) {
            throw new AssertionError("Existing item overwritten");
        }
        var nested = Identifier.parse("probe:nested");
        Highway.registerItem(nested, () -> {
            reject(() -> Highway.registerItem(Identifier.parse("probe:inner"), AutoItem::new));
            reject(BuiltInRegistries.ITEM::freeze);
            reject(RegistryBootstrap::finish);
            reject(() -> Registry.register(BuiltInRegistries.ITEM, nested, ingot));
            var value = new AutoItem();
            reject(AutoItem::new);
            return value;
        });
        if (BuiltInRegistries.isFrozen()) throw new AssertionError("Premature freeze");
        RegistryBootstrap.finish();
        BuiltInRegistries.freeze();
        if (!BuiltInRegistries.isFrozen()) throw new AssertionError("Failed to freeze both registries");
        var flowing = net.minecraft.world.level.material.Fluids.FLOWING_LAVA;
        if (flowing.getTemperature() != 1300 || !flowing.is(net.minecraft.tags.FluidTags.LAVA)
                || !net.minecraft.world.level.material.Fluids.FLOWING_WATER.is(net.minecraft.tags.FluidTags.SWIMMABLE))
            throw new AssertionError("Flowing fluid tags or temperatures");
        var copper = net.neoforged.neoforge.common.Tags.Items.INGOTS_COPPER;
        if (BuiltInRegistries.ITEM.get(copper).orElseThrow().size() != 2
                || !new net.minecraft.ItemStack(ingot).is(copper)
                || !new net.minecraft.ItemStack(Item.ingotCopper).is(copper)
                || new net.minecraft.ItemStack(Item.ingotIron).is(copper)) throw new AssertionError("Copper tags");
        checkRecipes(ingot);
        SmeltingChecks.verify();
        LootChecks.verify();
        try { AdvancementChecks.verify(ingot); } catch (Exception e) { throw new AssertionError(e); }
        BuiltInRegistries.ENTITY_TYPE.freeze();
        BuiltInRegistries.BLOCK_ENTITY_TYPE.freeze();
        reject(() -> new ProbeItem(6001));
        reject(ProbeItem::new);
        reject(() -> Registry.register(items, "probe:late", ingot));
        reject(() -> Registry.register(BuiltInRegistries.BLOCK, "probe:late", ore));
        if (Item.itemsList[6001] != null || Item.itemsList[5000] != items.byId(5000)) {
            throw new AssertionError("Late numeric constructor modified a slot");
        }
        reject(() -> Highway.registerBlock(Identifier.parse("probe:frozen"), () -> {
            throw new AssertionError("Block factory ran after ITEM freeze");
        }));
        System.out.println("Highway registration safeguards verified");
    }

    private static void reject(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected registration failure");
        } catch (IllegalArgumentException | IllegalStateException expected) {
            // Expected.
        }
    }

    private static final class AutoItem extends Item {
        private AutoItem() { super("probe", 1); }
    }

    private static final class ProbeItem extends Item {
        @Override public float getCraftingDifficultyAsComponent(net.minecraft.ItemStack stack) {
            if (ReloadChecks.failConstructor) throw new IllegalStateException("probe constructor failure");
            return super.getCraftingDifficultyAsComponent(stack);
        }

        private ProbeItem() {
            this(5000);
        }

        private ProbeItem(int slot) {
            super(slot - 256, "probe", 1);
        }
    }

    static void checkLoaders() throws ClassNotFoundException {
        ClassLoader game = HighwayProbe.class.getClassLoader();
        for (var type : java.util.List.of(MultiPackResourceManager.class,
                net.minecraft.server.packs.resources.ResourceFilterSection.class,
                net.minecraft.util.IdentifierPattern.class,
                net.neoforged.neoforge.data.loading.DatagenModLoader.class)) {
            if (type.getClassLoader() != HighwayExports.class.getClassLoader())
                throw new AssertionError("Resource API must be shared with the loader: " + type);
        }
        for (String name : HighwayExports.names().toList()) {
            var type = Class.forName(name, false, game);
            ClassLoader expected = HighwayExports.PARENT.contains(name) ? HighwayExports.class.getClassLoader() : game;
            if (type.getClassLoader() != expected) throw new AssertionError("Wrong class loader for " + name);
        }
    }

    static void checkGameSlots() {
        if (Block.blocksList.length != 4096 || Block.lightOpacity.length != 4096
                || Block.useNeighborBrightness.length != 4096 || Item.itemsList.length != 32000) {
            throw new AssertionError("Unexpected R196 runtime table capacity");
        }
        if (BuiltInRegistries.BLOCK.key() != Registries.BLOCK || BuiltInRegistries.ITEM.key() != Registries.ITEM) {
            throw new AssertionError("Mismatched registry keys");
        }
        var stone = Identifier.withDefaultNamespace("stone");
        var blocks = BuiltInRegistries.BLOCK;
        var items = BuiltInRegistries.ITEM;
        checkSlots(blocks, Block.blocksList);
        blocks.listElements().forEach(holder -> {
            if (!holder.isBound() || holder.value().builtInRegistryHolder() != holder)
                throw new AssertionError("Block holder identity " + holder.key());
        });
        checkSlots(items, Item.itemsList);
        items.listElements().forEach(holder -> {
            if (!holder.isBound() || holder.value().builtInRegistryHolder() != holder)
                throw new AssertionError("Item holder identity " + holder.key());
        });
        var shovel = ResourceKey.create(Registries.ITEM, Identifier.parse("mite:adamantium_shovel"));
        var air = net.minecraft.Blocks.AIR;
        if (!air.isAlwaysReplaceable() || air.isSolid(0) || air.getEnableStats()
                || air.getCollisionBounds(null, 0, 0, 0, null) != null || air.getRenderType() != -1
                || net.minecraft.Block.opaqueCubeLookup[0] || net.minecraft.Block.lightOpacity[0] != 0)
            throw new AssertionError("Native AIR properties");
        if (blocks.getValue(stone) != Block.stone || blocks.byId(0) != net.minecraft.Blocks.AIR
                || items.byId(0) != net.minecraft.Items.AIR || Block.blocksList[0] != null || Item.itemsList[0] != null
                || blocks.getValue(Identifier.parse("example:absent")) != net.minecraft.Blocks.AIR
                || items.getValue(Identifier.parse("example:absent")) != net.minecraft.Items.AIR
                || net.minecraft.world.level.block.state.BlockState.AIR.getBlock() != net.minecraft.Blocks.AIR
                || !(items.getValue(stone) instanceof ItemBlock form) || form.getBlock() != Block.stone
                || items.getValueOrThrow(shovel) != Item.shovelAdamantium
                || items.getResourceKey(Item.shovelAdamantium).orElseThrow() != shovel
                || items.getValue(Identifier.parse("bed")) != Item.bed
                || items.getValue(Identifier.parse("bed_block")) != Item.itemsList[Block.bed.blockID]) {
            throw new AssertionError("Highway built-in names do not match MITE");
        }
    }

    private static <T> void checkSlots(Registry<T> registry, T[] slots) {
        int count = 0;
        for (int id = 0; id < slots.length; id++) {
            T value = slots[id];
            if (value == null) continue;
            count++;
            var name = registry.getKey(value);
            if (name == null || registry.byId(id) != value || registry.getId(value) != id
                    || registry.getValue(name) != value) {
                throw new AssertionError("Incorrect binding in " + registry.key() + " at slot " + id);
            }
        }
        if (count + 1 != registry.size()) throw new AssertionError("Unexpected extra entries in " + registry.key());
        System.out.println("Highway verified " + registry.key().identifier() + " slots=" + count);
    }
}
