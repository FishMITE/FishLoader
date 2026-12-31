package net.neoforged.neoforge.common;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import static org.junit.jupiter.api.Assertions.*;

class CommonTagsTest {
    private static Path highwayRoot() {
        for (Path candidate : List.of(
                Path.of("builtins/fish-highway"),
                Path.of("."),
                Path.of("../../../../builtins/fish-highway"))) {
            if (Files.isRegularFile(candidate.resolve("vanilla.tsv"))
                    && Files.isDirectory(candidate.resolve("src/main/data"))) {
                return candidate;
            }
        }
        throw new IllegalStateException("Cannot locate builtins/fish-highway from " + Path.of("").toAbsolutePath());
    }

    private static MappedRegistry<String> createRegistry(
            ResourceKey<Registry<String>> key, Set<String> ids) {
        var registry = new MappedRegistry<>(key);
        for (String id : ids) {
            Registry.register(registry, Identifier.parse(id), id);
        }
        registry.freeze();
        return registry;
    }

    private record VanillaIds(Set<String> blocks, Set<String> items) {}

    private static VanillaIds loadVanillaIds(Path root) throws IOException {
        Set<String> blocks = new TreeSet<>();
        Set<String> items = new TreeSet<>();
        List<String> lines = Files.readAllLines(root.resolve("vanilla.tsv"));
        assertEquals("field\tidentifier\titem_override", lines.getFirst());
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) continue;
            String[] row = line.split("\t", -1);
            if (row[0].startsWith("Block.")) {
                blocks.add(row[1]);
                items.add(row[row.length - 1]);
            } else {
                items.add(row[1]);
            }
        }
        return new VanillaIds(blocks, items);
    }

    private static List<TagKey<?>> declaredTags(Class<?> holder) throws IllegalAccessException {
        List<TagKey<?>> tags = new ArrayList<>();
        for (Field field : holder.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && Modifier.isFinal(field.getModifiers())
                    && TagKey.class.isAssignableFrom(field.getType())) {
                tags.add((TagKey<?>) field.get(null));
            }
        }
        assertFalse(tags.isEmpty(), "Expected TagKey constants in " + holder.getName());
        return tags;
    }

    private static Map<TagKey<String>, List<String>> loadTags(
            Path dataRoot, MappedRegistry<String> registry, String dirName) throws IOException {
        var resources = HighwayResourceManager.read(Map.of("fish-highway", List.of(dataRoot.getParent())), List.of(), null);
        // HighwayResourceManager expects a pack root containing data/
        var loader = new TagLoader<Holder<String>>(
                (id, required) -> registry.get(id),
                "tags/" + dirName);
        var definitions = loader.load(resources);
        var built = loader.build(definitions);
        Map<TagKey<String>, List<String>> result = new LinkedHashMap<>();
        built.forEach((id, holders) -> result.put(
                TagKey.create(registry.key(), id),
                holders.stream().map(Holder::value).toList()));
        return result;
    }

    private static Set<String> tagMembers(Map<TagKey<String>, List<String>> loaded, TagKey<?> key) {
        var typed = TagKey.create(ResourceKey.<Registry<String>>createRegistryKey(key.registry().identifier()), key.location());
        List<String> members = loaded.get(typed);
        assertNotNull(members, "Tag failed to resolve or is missing: " + key);
        return Set.copyOf(members);
    }

    @Test
    void allDeclaredTagsExistAndHaveValidEntries() throws Exception {
        Path root = highwayRoot();
        Path data = root.resolve("src/main/data");
        VanillaIds vanilla = loadVanillaIds(root);

        assertDeclaredTagFilesAndEntries(data, Tags.Blocks.class, "block", vanilla.blocks());
        assertDeclaredTagFilesAndEntries(data, BlockTags.class, "block", vanilla.blocks());
        assertDeclaredTagFilesAndEntries(data, Tags.Items.class, "item", vanilla.items());
        assertDeclaredTagFilesAndEntries(data, ItemTags.class, "item", vanilla.items());
        assertDeclaredTagFilesAndEntries(data, Tags.Fluids.class, "fluid",
                Set.of("minecraft:water", "minecraft:flowing_water", "minecraft:lava", "minecraft:flowing_lava"));

        // Verify full TagLoader resolution with zero unresolved references or cycles
        var blockRegistry = createRegistry(ResourceKey.createRegistryKey(Registries.BLOCK.identifier()), vanilla.blocks());
        var itemRegistry = createRegistry(ResourceKey.createRegistryKey(Registries.ITEM.identifier()), vanilla.items());
        var fluidRegistry = createRegistry(ResourceKey.createRegistryKey(Registries.FLUID.identifier()),
                Set.of("minecraft:water", "minecraft:flowing_water", "minecraft:lava", "minecraft:flowing_lava"));

        var blocks = loadTags(data, blockRegistry, "block");
        var items = loadTags(data, itemRegistry, "item");
        var fluids = loadTags(data, fluidRegistry, "fluid");

        assertEquals(Set.of("mite:copper_ore"), tagMembers(blocks, Tags.Blocks.ORES_COPPER));
        assertEquals(Set.of("mite:copper_ore"), tagMembers(items, Tags.Items.ORES_COPPER));
        assertEquals(Set.of("mite:copper_ingot"), tagMembers(items, Tags.Items.INGOTS_COPPER));

        assertTrue(tagMembers(blocks, Tags.Blocks.ORES).contains("minecraft:lit_redstone_ore"));
        assertFalse(tagMembers(items, Tags.Items.ORES).contains("minecraft:lit_redstone_ore"));
        assertTrue(tagMembers(blocks, Tags.Blocks.ORES).contains("mite:adamantium_ore"));
        assertTrue(tagMembers(items, Tags.Items.INGOTS).contains("mite:ancient_metal_ingot"));
        assertTrue(tagMembers(items, Tags.Items.NUGGETS).contains("mite:mithril_nugget"));
        assertTrue(tagMembers(items, Tags.Items.STORAGE_BLOCKS).contains("mite:ancient_metal_block"));
        assertEquals(Set.of(
                "mite:copper_coin", "mite:silver_coin", "mite:gold_coin",
                "mite:mithril_coin", "mite:adamantium_coin", "mite:ancient_metal_coin"),
                tagMembers(items, Tags.Items.COINS));

        assertTrue(tagMembers(blocks, Tags.Blocks.PLAYER_WORKSTATIONS_FURNACES).contains("mite:lit_clay_furnace"));
        assertFalse(tagMembers(items, Tags.Items.PLAYER_WORKSTATIONS_FURNACES).contains("mite:lit_clay_furnace"));
        assertTrue(tagMembers(items, Tags.Items.PLAYER_WORKSTATIONS_FURNACES).contains("mite:obsidian_furnace"));

        assertTrue(tagMembers(items, Tags.Items.TOOLS).containsAll(Set.of(
                "mite:flint_hatchet", "mite:copper_war_hammer", "mite:adamantium_dagger",
                "mite:ancient_metal_mattock", "mite:mithril_bow")));
        assertTrue(tagMembers(items, Tags.Items.ARMORS).containsAll(Set.of(
                "minecraft:iron_helmet", "mite:mithril_chainmail_chestplate", "mite:ancient_metal_boots")));
        assertTrue(tagMembers(items, Tags.Items.FOODS).containsAll(Set.of(
                "minecraft:bread", "mite:lambchop", "mite:orange", "mite:cheese")));

        assertEquals(Set.of(
                "minecraft:emerald_block", "minecraft:diamond_block",
                "mite:copper_block", "mite:silver_block",
                "minecraft:gold_block", "minecraft:iron_block",
                "mite:mithril_block", "mite:adamantium_block"),
                tagMembers(blocks, BlockTags.BEACON_BASE_BLOCKS));
        assertEquals(Set.of(
                "minecraft:emerald", "minecraft:diamond",
                "minecraft:gold_ingot", "minecraft:iron_ingot"),
                tagMembers(items, ItemTags.BEACON_PAYMENT_ITEMS));
        assertEquals(Set.of("minecraft:cactus"), tagMembers(blocks, BlockTags.PATHFINDING_DAMAGING));
        assertEquals(Set.of("minecraft:cobweb"), tagMembers(blocks, BlockTags.PATHFINDING_STICKY));
        assertEquals(Set.of("minecraft:oak_trapdoor"), tagMembers(blocks, BlockTags.PATHFINDING_DROP_DOWN));
        assertEquals(Set.of("minecraft:leaves"), tagMembers(blocks, BlockTags.PATHFINDING_LEAVES));
        assertEquals(Set.of("minecraft:rail", "minecraft:powered_rail", "minecraft:detector_rail", "minecraft:activator_rail"),
                tagMembers(blocks, BlockTags.PATHFINDING_RAILS));

        assertEquals(Set.of("minecraft:water", "minecraft:flowing_water"), tagMembers(fluids, Tags.Fluids.WATER));
        assertEquals(Set.of("minecraft:lava", "minecraft:flowing_lava"), tagMembers(fluids, Tags.Fluids.LAVA));
        assertEquals(Set.of("minecraft:water", "minecraft:flowing_water"), tagMembers(fluids, Tags.Fluids.SWIMMABLE));

        // Plate armor tags exclude leather and chainmail
        var plateArmor = tagMembers(items, Tags.Items.ARMORS_PLATE);
        assertEquals(32, plateArmor.size());
        assertFalse(plateArmor.contains("minecraft:leather_chestplate"));
        assertFalse(plateArmor.contains("minecraft:chainmail_helmet"));
        assertFalse(plateArmor.contains("mite:mithril_chainmail_leggings"));
        assertTrue(plateArmor.contains("mite:ancient_metal_chestplate"));

        // Verify all 38 enchantments reference valid #enchantable/* and #exclusive_set/* tags
        Set<String> enchantmentIds = new TreeSet<>();
        for (String ns : List.of("minecraft", "mite")) {
            Path enchDir = data.resolve(ns).resolve("enchantment");
            try (var stream = Files.list(enchDir)) {
                stream.filter(p -> p.toString().endsWith(".json"))
                        .forEach(p -> {
                            String name = p.getFileName().toString();
                            enchantmentIds.add(ns + ":" + name.substring(0, name.length() - 5));
                        });
            }
        }
        assertEquals(38, enchantmentIds.size());
        var enchRegistry = createRegistry(ResourceKey.createRegistryKey(Registries.ENCHANTMENT.identifier()), enchantmentIds);
        var enchTags = loadTags(data, enchRegistry, "enchantment");

        for (String enchId : enchantmentIds) {
            Identifier id = Identifier.parse(enchId);
            Path file = data.resolve(id.getNamespace()).resolve("enchantment").resolve(id.getPath() + ".json");
            var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String supported = json.get("supported_items").getAsString();
            assertTrue(supported.startsWith("#"), "Expected tag reference for supported_items in " + enchId);
            Identifier tagLoc = Identifier.parse(supported.substring(1));
            var supportedKey = TagKey.create(Registries.ITEM, tagLoc);
            assertFalse(tagMembers(items, supportedKey).isEmpty(), "Empty supported_items tag " + supported + " for " + enchId);
            if (json.has("exclusive_set") && json.get("exclusive_set").isJsonPrimitive()) {
                String ex = json.get("exclusive_set").getAsString();
                assertTrue(ex.startsWith("#"), "Expected tag reference for exclusive_set in " + enchId);
                var exKey = TagKey.create(Registries.ENCHANTMENT, Identifier.parse(ex.substring(1)));
                assertTrue(tagMembers(enchTags, exKey).contains(enchId),
                        "exclusive_set tag " + ex + " does not contain " + enchId);
            }
        }

        // Verify vampiric excludes silver and mithril weapons while retaining other blades/scythes
        var vampiric = tagMembers(items, TagKey.create(Registries.ITEM, Identifier.parse("mite:enchantable/vampiric")));
        assertEquals(26, vampiric.size());
        assertFalse(vampiric.contains("mite:silver_sword"));
        assertFalse(vampiric.contains("mite:mithril_dagger"));
        assertFalse(vampiric.contains("mite:silver_scythe"));
        assertFalse(vampiric.contains("mite:mithril_knife"));
        assertTrue(vampiric.contains("mite:ancient_metal_sword"));
        assertTrue(vampiric.contains("mite:obsidian_knife"));

        // Verify plate_torso and durability sizes and exclusive_set memberships
        assertEquals(16, tagMembers(items, TagKey.create(Registries.ITEM, Identifier.parse("mite:enchantable/plate_torso"))).size());
        assertEquals(117, tagMembers(items, TagKey.create(Registries.ITEM, Identifier.parse("minecraft:enchantable/durability"))).size());
        assertEquals(Set.of("minecraft:sharpness", "minecraft:smite", "minecraft:bane_of_arthropods"),
                tagMembers(enchTags, TagKey.create(Registries.ENCHANTMENT, Identifier.parse("minecraft:exclusive_set/damage"))));
        assertEquals(Set.of("mite:protect_all", "mite:protect_fire", "mite:protect_explosion", "mite:protect_projectile"),
                tagMembers(enchTags, TagKey.create(Registries.ENCHANTMENT, Identifier.parse("mite:exclusive_set/armor"))));
    }

    private static void assertDeclaredTagFilesAndEntries(
            Path data, Class<?> holder, String dirName, Set<String> validIds) throws Exception {
        for (TagKey<?> tag : declaredTags(holder)) {
            Path file = data.resolve(tag.location().getNamespace())
                    .resolve("tags")
                    .resolve(dirName)
                    .resolve(tag.location().getPath() + ".json");
            assertTrue(Files.isRegularFile(file), "Missing tag JSON for " + tag + ": " + file);
            var json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            assertTrue(json.has("values") && json.get("values").isJsonArray(),
                    "Missing values array in " + file);
            for (var el : json.getAsJsonArray("values")) {
                String value = el.getAsString();
                if (value.startsWith("#")) {
                    Identifier ref = Identifier.parse(value.substring(1));
                    Path refFile = data.resolve(ref.getNamespace())
                            .resolve("tags")
                            .resolve(dirName)
                            .resolve(ref.getPath() + ".json");
                    assertTrue(Files.isRegularFile(refFile),
                            "Missing referenced tag " + value + " in " + file);
                } else {
                    assertTrue(validIds.contains(value),
                            "Unknown registry id " + value + " in " + file);
                }
            }
        }
        // Also ensure no orphan c: tag JSON files exist without matching constants
        if (holder.getEnclosingClass() == Tags.class) {
            Path cDir = data.resolve("c/tags").resolve(dirName);
            Set<String> declared = declaredTags(holder).stream()
                    .map(t -> t.location().getPath())
                    .collect(Collectors.toSet());
            try (var stream = Files.walk(cDir)) {
                List<String> orphans = stream
                        .filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".json"))
                        .map(p -> cDir.relativize(p).toString().replace('\\', '/'))
                        .map(s -> s.substring(0, s.length() - 5))
                        .filter(s -> !declared.contains(s))
                        .sorted()
                        .toList();
                assertTrue(orphans.isEmpty(), "Orphan c:" + dirName + " tags without Tags constant: " + orphans);
            }
        }
    }
}
