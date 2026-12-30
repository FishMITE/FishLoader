package smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import net.minecraft.server.ReloadableServerResources;
import org.moddedmite.fishloader.builtin.highway.game.reload.DataMapSync;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.Potion;
import net.minecraft.Enchantment;
import net.minecraft.EnumRarity;
import net.minecraft.CreativeTabs;
import net.minecraft.StatList;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.crafting.Ingredient;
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
        Bootstrap.launch("smoke.HighwayProbe$Target", args, "server".equals(args[0]));
    }

    public static final class Target {
        public static void main(String[] args) throws Exception {
            if (args.length > 1 && "automatic".equals(args[1])) {
                checkAutomaticFreeze(args[0]);
                return;
            }
            if (args.length > 1 && "failure".equals(args[1])) {
                checkFactoryFailure();
                return;
            }
            // No prior game field access or legacy events should be required.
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
            var potion = Highway.registerPotion(Identifier.parse("probe:effect"), ProbePotion::new);
            var enchantment = Highway.registerEnchantment(Identifier.parse("probe:enchantment"), ProbeEnchantment::new);
            var curse = Highway.registerCurse(Identifier.parse("probe:curse"), id -> new net.minecraft.Curse(id, "probe.curse"));
            var material = Highway.registerMaterial(Identifier.parse("probe:alloy"), new net.minecraft.Material("probe.alloy").setDurability(12));
            if (BuiltInRegistries.POTION.getResourceKeyOrThrow(potion).identifier().toString().equals("probe:effect") == false
                    || BuiltInRegistries.ENCHANTMENT.getResourceKeyOrThrow(enchantment).identifier().toString().equals("probe:enchantment") == false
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
                ModelChecks.verify();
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
                SoundChecks.verify();
                AdvancementScreenChecks.verify();
                CreativeTabChecks.verify();
                ModelChecks.renderers();
            }
            if ("server".equals(args[0])) {
                for (String name : java.util.List.of("org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels",
                        "org.moddedmite.fishloader.builtin.highway.game.client.sound.ClientSounds",
                        "org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs",
                        "net.minecraft.client.particle.ClientParticles", "example.HighwayClient",
                        "net.minecraft.client.core.registries.BuiltInClientRegistries",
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

    private static void checkServerData() throws Exception {
        var items = BuiltInRegistries.ITEM;
        var key = net.minecraft.tags.TagKey.create(items.key(), Identifier.parse("probe:reload"));
        var handle = items.get(key).orElseThrow();
        var tin = items.get(Identifier.parse("example:tin")).orElseThrow();
        var zinc = items.get(Identifier.parse("example:zinc")).orElseThrow();
        if (!handle.contains(tin) || handle.contains(zinc)) throw new AssertionError("Extra mod pack");
        MiteMapChecks.verify();
        SmeltingChecks.technology();
        var save = Path.of("world-a");
        var data = save.resolve("datapacks/overlay/data");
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
        var definitions = Files.createDirectories(data.resolve("probe/fish/enchantment"));
        Files.writeString(definitions.resolve("sample.json"), """
                {"description":"enchantment.probe.sample","supported_items":"#probe:reload",
                 "exclusive_set":["minecraft:sharpness"],"rarity":"rare","difficulty":10,
                 "max_level":3,"slots":["mainhand"],"effects":{"example:sample":[{"effect":2}]}}
                """);
        var server = new Object();
        HighwayResourceReload.open(server, save);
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
        var definition = first.registries().registryOrThrow(Registries.ENCHANTMENT_DEFINITION)
                .getValueOrThrow(id);
        if (!definition.supportedItems().contains(zinc)
                || definition.effects().size() != 1) throw new AssertionError("World enchantment");
        if (!HighwayResourceReload.requiresTagSync() || !handle.contains(zinc) || handle.contains(tin)
                || zinc.getData(MiteDataMaps.FUEL).burnTime() != 432) throw new AssertionError("Missing save overlay");
        Files.writeString(tag, "{\"values\":[]}");
        Files.writeString(map, """
                {"values":{"#probe:reload":{"burn_time":555,"heat_level":2}}}
                """);
        // A map-only reload must keep the active pack order until a full rediscovery.
        Files.writeString(save.resolve("fish-datapacks.json"), "{\"enabled\":[]}");
        net.neoforged.neoforge.registries.DataMapLoader.reload();
        Files.delete(save.resolve("fish-datapacks.json"));
        if (ReloadableServerResources.current() != first) throw new AssertionError("Rebuilt listeners during map-only reload");
        if (zinc.getData(MiteDataMaps.FUEL).burnTime() != 555) throw new AssertionError("Map-only reload");
        var wire = HighwayResourceReload.class.getDeclaredMethod("wire");
        wire.setAccessible(true);
        var original = wire.invoke(null);
        SmeltingChecks.marked(true);
        Files.delete(priorities);
        var file = definitions.resolve("sample.json");
        var source = Files.readString(file);
        Files.writeString(file, source.replace("\"max_level\":3", "\"max_level\":2"));
        ReloadChecks.reload(server);
        var updated = wire.invoke(null);
        integrated.integratedTags();
        integrated.close();
        if (items.getOrThrow(key) == currentTag || currentTag.get(0) != zinc
                || !named.acceptsItem(tin) || named.acceptsItem(zinc))
            throw new AssertionError("Decoded ingredient missed tag reload");
        SmeltingChecks.marked(false);
        Files.delete(marked);
        var active = HighwayResourceReload.currentRegistries();
        if (active.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).getValueOrThrow(id).maxLevel() != 2)
            throw new AssertionError("Stale enchantment definition");
        for (var invalid : java.util.List.of("{}", source.replace("#probe:reload", "#probe:missing"),
                source.replace("[\"minecraft:sharpness\"]", "\"#probe:missing\""))) {
            Files.writeString(file, invalid);
            try {
                ReloadChecks.reload(server);
                throw new AssertionError("Accepted invalid enchantment " + invalid);
            } catch (java.io.IOException expected) {
                if (HighwayResourceReload.currentRegistries() != active) throw new AssertionError("Failed rollback");
            }
        }
        Files.delete(file);
        ReloadChecks.reload(server);
        var removed = wire.invoke(null);
        Files.writeString(file, source);
        HighwayResourceReload.close(server);
        // Replay the encoded server snapshots through the client receiver, including deletion.
        var receive = HighwayResourceReload.class.getDeclaredMethod("receive", DataMapSync.class, original.getClass());
        receive.setAccessible(true);
        var connection = new DataMapSync(() -> lifecycle.add("remote search"));
        try {
            receive.invoke(null, connection, original);
            SmeltingChecks.marked(true);
            var client = HighwayResourceReload.clientRegistries();
            var fixed = client.registryOrThrow(Registries.DAMAGE_TYPE);
            if (!localEvents.getLast().shouldUpdateStaticData()
                    || !client.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).getValueOrThrow(id).supportedItems().contains(zinc)
                    || client.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).getValueOrThrow(id).maxLevel() != 3)
                throw new AssertionError("Initial sync");
            receive.invoke(null, connection, updated);
            SmeltingChecks.marked(false);
            client = HighwayResourceReload.clientRegistries();
            // The empty overlay has no replace flag, so the lower mod pack contributes tin.
            var supported = client.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).getValueOrThrow(id).supportedItems();
            if (supported.size() != 1 || supported.get(0) != tin || !tin.is(key) || zinc.is(key)
                    || client.registryOrThrow(Registries.DAMAGE_TYPE) != fixed
                    || client.registryOrThrow(Registries.ENCHANTMENT_DEFINITION).getValueOrThrow(id).maxLevel() != 2)
                throw new AssertionError("Client registry replacement");
            receive.invoke(null, connection, removed);
            if (HighwayResourceReload.clientRegistries().registryOrThrow(Registries.ENCHANTMENT_DEFINITION).containsKey(id))
                throw new AssertionError("Client retained deleted entry");
        } finally {
            connection.close();
        }
        // A later connection starts at the current version without seeing the initial snapshot.
        var late = new DataMapSync(() -> lifecycle.add("remote search"));
        try {
            receive.invoke(null, late, updated);
            if (HighwayResourceReload.clientRegistries().registryOrThrow(Registries.ENCHANTMENT_DEFINITION)
                    .getValueOrThrow(id).maxLevel() != 2) throw new AssertionError("Late join");
            try {
                receive.invoke(null, connection, original);
                throw new AssertionError("Accepted disconnected client's snapshot");
            } catch (java.lang.reflect.InvocationTargetException expected) {
                if (!(expected.getCause() instanceof java.io.IOException)) throw expected;
            }
            receive.invoke(null, late, removed);
            if (HighwayResourceReload.clientRegistries().registryOrThrow(Registries.ENCHANTMENT_DEFINITION).containsKey(id))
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
        var ingredient = Files.createDirectories(data.resolve("mite/tags/item/ingots")).resolve("copper.json");
        Files.writeString(ingredient, "{\"values\":[\"example:zinc\"]}");
        ReloadChecks.verify(server, save, data, ingredient);
        HighwayResourceReload.open(server, Path.of("world-b"));
        if (ReloadableServerResources.current().registries()
                .registryOrThrow(Registries.ENCHANTMENT_DEFINITION).containsKey(id))
            throw new AssertionError("Leaked world enchantment");
        if (ReloadableServerResources.current() == first) throw new AssertionError("Retained previous session");
        if (HighwayResourceReload.requiresTagSync() || !handle.contains(tin) || handle.contains(zinc))
            throw new AssertionError("Leaked data from world-a");
        HighwayResourceReload.close(server);
        System.out.println("Server data sessions verified");
    }

    private static void checkBuiltinEffects() {
        var speed = BuiltInRegistries.POTION.getValueOrThrow(Identifier.parse("minecraft:move_speed"));
        var drink = BuiltInRegistries.CURSE.getValueOrThrow(Identifier.parse("mite:cannot_drink"));
        var iron = BuiltInRegistries.MATERIAL.getValueOrThrow(Identifier.parse("mite:iron"));
        if (speed != Potion.moveSpeed || BuiltInRegistries.POTION.byId(speed.getId()) != speed
                || BuiltInRegistries.ENCHANTMENT.getValueOrThrow(Identifier.parse("minecraft:sharpness")) != Enchantment.sharpness
                || drink != net.minecraft.Curse.cannot_drink || BuiltInRegistries.CURSE.byId(drink.id) != drink
                || iron != net.minecraft.Material.iron
                || BuiltInRegistries.MATERIAL.getValueOrThrow(Identifier.parse("mite:carpet")) != net.minecraft.Material.materialCarpet
                || BuiltInRegistries.MATERIAL.getValue(Identifier.parse("fish:liquid")) == null
                || BuiltInRegistries.POTION.size() < 20 || BuiltInRegistries.ENCHANTMENT.size() < 20
                || BuiltInRegistries.CURSE.size() < 16 || BuiltInRegistries.MATERIAL.size() < 90) {
            throw new AssertionError("Incomplete Potion, Enchantment, Curse or Material registry");
        }
    }

    private static final class ProbePotion extends Potion {
        private ProbePotion(int id) { super(id, false, 0x123456); setPotionName("potion.probe"); }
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
    }

    record TestPack(java.util.Map<String, String> files) implements net.minecraft.ResourcePack {
        public String getPackName() { return "example"; }
        public java.util.Set<String> getResourceDomains() { return java.util.Set.of("example"); }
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
        net.xiaoyu233.fml.reload.utils.LanguageLoader.load(resources, java.util.List.of("en_US", "zh_CN"), translations);
        if (!"基础".equals(translations.get("example.base"))) throw new AssertionError("Generated Chinese translation");
        var base = new java.util.HashMap<String, String>();
        base.put("lang/en_us.json", """
                {"item.example.copper_ingot":"Copper","block.example.copper_ore":"Ore"}
                """);
        base.put("lang/zh_CN.lang", "item.example.copper_ingot.name=旧名\n");
        base.put("lang/zh_cn.json", """
                {"item.example.copper_ingot":"铜锭","block.example.copper_ore":"铜矿","entity.example.shared_type":"铜弹"}
                """);
        var manager = new net.minecraft.SimpleReloadableResourceManager(null);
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

    private static void checkAutomaticFreeze(String side) {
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
            var copper = net.minecraft.tags.TagKey.create(BuiltInRegistries.BLOCK.key(), Identifier.parse("mite:ores/copper"));
            if (!net.minecraft.world.level.block.state.BlockState.of(Block.oreCopper, 0).is(copper)
                    || states.decode(0).is(copper) || stone.is(copper)) throw new AssertionError("Block tags");
            checkGameSlots();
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
        var copper = net.minecraft.tags.TagKey.create(BuiltInRegistries.ITEM.key(), Identifier.parse("mite:ingots/copper"));
        if (BuiltInRegistries.ITEM.get(copper).orElseThrow().size() != 2
                || !((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)new net.minecraft.ItemStack(ingot)).is(copper)
                || !((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)new net.minecraft.ItemStack(Item.ingotCopper)).is(copper)
                || ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)new net.minecraft.ItemStack(Item.ingotIron)).is(copper)) throw new AssertionError("Copper tags");
        checkRecipes(ingot);
        SmeltingChecks.verify();
        LootChecks.verify();
        AdvancementChecks.verify(ingot);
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
        checkSlots(items, Item.itemsList);
        var shovel = ResourceKey.create(Registries.ITEM, Identifier.parse("mite:adamantium_shovel"));
        if (blocks.getValue(stone) != Block.stone || blocks.byId(0) != null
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
        if (count != registry.size()) throw new AssertionError("Unexpected extra entries in " + registry.key());
        System.out.println("Highway verified " + registry.key().identifier() + " slots=" + count);
    }
}
