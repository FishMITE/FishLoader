/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common;

import net.minecraft.Block;
import net.minecraft.Item;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

public final class Tags {
    private Tags() {}

    public static final class Blocks {
        private Blocks() {}
        public static final TagKey<Block> ORES = tag("ores");
        public static final TagKey<Block> ORES_COAL = tag("ores/coal");
        public static final TagKey<Block> ORES_COPPER = tag("ores/copper");
        public static final TagKey<Block> ORES_DIAMOND = tag("ores/diamond");
        public static final TagKey<Block> ORES_EMERALD = tag("ores/emerald");
        public static final TagKey<Block> ORES_GOLD = tag("ores/gold");
        public static final TagKey<Block> ORES_IRON = tag("ores/iron");
        public static final TagKey<Block> ORES_LAPIS = tag("ores/lapis");
        public static final TagKey<Block> ORES_QUARTZ = tag("ores/quartz");
        public static final TagKey<Block> ORES_REDSTONE = tag("ores/redstone");
        public static final TagKey<Block> ORES_SILVER = tag("ores/silver");
        public static final TagKey<Block> ORES_MITHRIL = tag("ores/mithril");
        public static final TagKey<Block> ORES_ADAMANTIUM = tag("ores/adamantium");
        public static final TagKey<Block> STORAGE_BLOCKS = tag("storage_blocks");
        public static final TagKey<Block> STORAGE_BLOCKS_COAL = tag("storage_blocks/coal");
        public static final TagKey<Block> STORAGE_BLOCKS_COPPER = tag("storage_blocks/copper");
        public static final TagKey<Block> STORAGE_BLOCKS_DIAMOND = tag("storage_blocks/diamond");
        public static final TagKey<Block> STORAGE_BLOCKS_EMERALD = tag("storage_blocks/emerald");
        public static final TagKey<Block> STORAGE_BLOCKS_GOLD = tag("storage_blocks/gold");
        public static final TagKey<Block> STORAGE_BLOCKS_IRON = tag("storage_blocks/iron");
        public static final TagKey<Block> STORAGE_BLOCKS_LAPIS = tag("storage_blocks/lapis");
        public static final TagKey<Block> STORAGE_BLOCKS_QUARTZ = tag("storage_blocks/quartz");
        public static final TagKey<Block> STORAGE_BLOCKS_REDSTONE = tag("storage_blocks/redstone");
        public static final TagKey<Block> STORAGE_BLOCKS_SILVER = tag("storage_blocks/silver");
        public static final TagKey<Block> STORAGE_BLOCKS_MITHRIL = tag("storage_blocks/mithril");
        public static final TagKey<Block> STORAGE_BLOCKS_ADAMANTIUM = tag("storage_blocks/adamantium");
        public static final TagKey<Block> STORAGE_BLOCKS_ANCIENT_METAL = tag("storage_blocks/ancient_metal");
        public static final TagKey<Block> STORAGE_BLOCKS_WHEAT = tag("storage_blocks/wheat");
        public static final TagKey<Block> STONES = tag("stones");
        public static final TagKey<Block> COBBLESTONES = tag("cobblestones");
        public static final TagKey<Block> COBBLESTONES_NORMAL = tag("cobblestones/normal");
        public static final TagKey<Block> COBBLESTONES_MOSSY = tag("cobblestones/mossy");
        public static final TagKey<Block> SANDS = tag("sands");
        public static final TagKey<Block> SANDSTONE_BLOCKS = tag("sandstone/blocks");
        public static final TagKey<Block> GRAVELS = tag("gravels");
        public static final TagKey<Block> GLASS_BLOCKS = tag("glass_blocks");
        public static final TagKey<Block> GLASS_PANES = tag("glass_panes");
        public static final TagKey<Block> OBSIDIANS = tag("obsidians");
        public static final TagKey<Block> NETHERRACKS = tag("netherracks");
        public static final TagKey<Block> END_STONES = tag("end_stones");
        public static final TagKey<Block> BOOKSHELVES = tag("bookshelves");
        public static final TagKey<Block> PUMPKINS = tag("pumpkins");
        public static final TagKey<Block> PUMPKINS_NORMAL = tag("pumpkins/normal");
        public static final TagKey<Block> PUMPKINS_JACK_O_LANTERNS = tag("pumpkins/jack_o_lanterns");
        public static final TagKey<Block> LOGS = tag("logs");
        public static final TagKey<Block> PLANKS = tag("planks");
        public static final TagKey<Block> WOOLS = tag("wools");
        public static final TagKey<Block> CARPETS = tag("carpets");
        public static final TagKey<Block> TERRACOTTAS = tag("terracottas");
        public static final TagKey<Block> RUNESTONES = tag("runestones");
        public static final TagKey<Block> FENCES = tag("fences");
        public static final TagKey<Block> FENCES_WOODEN = tag("fences/wooden");
        public static final TagKey<Block> FENCES_NETHER_BRICK = tag("fences/nether_brick");
        public static final TagKey<Block> FENCES_METAL = tag("fences/metal");
        public static final TagKey<Block> FENCE_GATES = tag("fence_gates");
        public static final TagKey<Block> DOORS = tag("doors");
        public static final TagKey<Block> DOORS_WOODEN = tag("doors/wooden");
        public static final TagKey<Block> DOORS_METAL = tag("doors/metal");
        public static final TagKey<Block> CHESTS = tag("chests");
        public static final TagKey<Block> CHESTS_WOODEN = tag("chests/wooden");
        public static final TagKey<Block> CHESTS_ENDER = tag("chests/ender");
        public static final TagKey<Block> CHESTS_TRAPPED = tag("chests/trapped");
        public static final TagKey<Block> CHESTS_METAL = tag("chests/metal");
        public static final TagKey<Block> PLAYER_WORKSTATIONS_CRAFTING_TABLES = tag("player_workstations/crafting_tables");
        public static final TagKey<Block> PLAYER_WORKSTATIONS_FURNACES = tag("player_workstations/furnaces");
        public static final TagKey<Block> ANVILS = tag("anvils");
        public static final TagKey<Block> ENCHANTING_TABLES = tag("enchanting_tables");

        private static TagKey<Block> tag(String path) {
            return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", path));
        }
    }

    public static final class Items {
        private Items() {}
        public static final TagKey<Item> ORES = tag("ores");
        public static final TagKey<Item> ORES_COAL = tag("ores/coal");
        public static final TagKey<Item> ORES_COPPER = tag("ores/copper");
        public static final TagKey<Item> ORES_DIAMOND = tag("ores/diamond");
        public static final TagKey<Item> ORES_EMERALD = tag("ores/emerald");
        public static final TagKey<Item> ORES_GOLD = tag("ores/gold");
        public static final TagKey<Item> ORES_IRON = tag("ores/iron");
        public static final TagKey<Item> ORES_LAPIS = tag("ores/lapis");
        public static final TagKey<Item> ORES_QUARTZ = tag("ores/quartz");
        public static final TagKey<Item> ORES_REDSTONE = tag("ores/redstone");
        public static final TagKey<Item> ORES_SILVER = tag("ores/silver");
        public static final TagKey<Item> ORES_MITHRIL = tag("ores/mithril");
        public static final TagKey<Item> ORES_ADAMANTIUM = tag("ores/adamantium");
        public static final TagKey<Item> INGOTS = tag("ingots");
        public static final TagKey<Item> INGOTS_COPPER = tag("ingots/copper");
        public static final TagKey<Item> INGOTS_IRON = tag("ingots/iron");
        public static final TagKey<Item> INGOTS_GOLD = tag("ingots/gold");
        public static final TagKey<Item> INGOTS_SILVER = tag("ingots/silver");
        public static final TagKey<Item> INGOTS_MITHRIL = tag("ingots/mithril");
        public static final TagKey<Item> INGOTS_ADAMANTIUM = tag("ingots/adamantium");
        public static final TagKey<Item> INGOTS_ANCIENT_METAL = tag("ingots/ancient_metal");
        public static final TagKey<Item> NUGGETS = tag("nuggets");
        public static final TagKey<Item> NUGGETS_COPPER = tag("nuggets/copper");
        public static final TagKey<Item> NUGGETS_IRON = tag("nuggets/iron");
        public static final TagKey<Item> NUGGETS_GOLD = tag("nuggets/gold");
        public static final TagKey<Item> NUGGETS_SILVER = tag("nuggets/silver");
        public static final TagKey<Item> NUGGETS_MITHRIL = tag("nuggets/mithril");
        public static final TagKey<Item> NUGGETS_ADAMANTIUM = tag("nuggets/adamantium");
        public static final TagKey<Item> NUGGETS_ANCIENT_METAL = tag("nuggets/ancient_metal");
        public static final TagKey<Item> COINS = tag("coins");
        public static final TagKey<Item> COINS_COPPER = tag("coins/copper");
        public static final TagKey<Item> COINS_SILVER = tag("coins/silver");
        public static final TagKey<Item> COINS_GOLD = tag("coins/gold");
        public static final TagKey<Item> COINS_MITHRIL = tag("coins/mithril");
        public static final TagKey<Item> COINS_ADAMANTIUM = tag("coins/adamantium");
        public static final TagKey<Item> COINS_ANCIENT_METAL = tag("coins/ancient_metal");
        public static final TagKey<Item> CHAINS = tag("chains");
        public static final TagKey<Item> SHARDS = tag("shards");
        public static final TagKey<Item> STORAGE_BLOCKS = tag("storage_blocks");
        public static final TagKey<Item> STORAGE_BLOCKS_COAL = tag("storage_blocks/coal");
        public static final TagKey<Item> STORAGE_BLOCKS_COPPER = tag("storage_blocks/copper");
        public static final TagKey<Item> STORAGE_BLOCKS_DIAMOND = tag("storage_blocks/diamond");
        public static final TagKey<Item> STORAGE_BLOCKS_EMERALD = tag("storage_blocks/emerald");
        public static final TagKey<Item> STORAGE_BLOCKS_GOLD = tag("storage_blocks/gold");
        public static final TagKey<Item> STORAGE_BLOCKS_IRON = tag("storage_blocks/iron");
        public static final TagKey<Item> STORAGE_BLOCKS_LAPIS = tag("storage_blocks/lapis");
        public static final TagKey<Item> STORAGE_BLOCKS_QUARTZ = tag("storage_blocks/quartz");
        public static final TagKey<Item> STORAGE_BLOCKS_REDSTONE = tag("storage_blocks/redstone");
        public static final TagKey<Item> STORAGE_BLOCKS_SILVER = tag("storage_blocks/silver");
        public static final TagKey<Item> STORAGE_BLOCKS_MITHRIL = tag("storage_blocks/mithril");
        public static final TagKey<Item> STORAGE_BLOCKS_ADAMANTIUM = tag("storage_blocks/adamantium");
        public static final TagKey<Item> STORAGE_BLOCKS_ANCIENT_METAL = tag("storage_blocks/ancient_metal");
        public static final TagKey<Item> STORAGE_BLOCKS_WHEAT = tag("storage_blocks/wheat");
        public static final TagKey<Item> GEMS = tag("gems");
        public static final TagKey<Item> GEMS_DIAMOND = tag("gems/diamond");
        public static final TagKey<Item> GEMS_EMERALD = tag("gems/emerald");
        public static final TagKey<Item> GEMS_QUARTZ = tag("gems/quartz");
        public static final TagKey<Item> DUSTS = tag("dusts");
        public static final TagKey<Item> DUSTS_REDSTONE = tag("dusts/redstone");
        public static final TagKey<Item> DUSTS_GLOWSTONE = tag("dusts/glowstone");
        public static final TagKey<Item> BRICKS = tag("bricks");
        public static final TagKey<Item> BRICKS_NORMAL = tag("bricks/normal");
        public static final TagKey<Item> BRICKS_NETHER = tag("bricks/nether");
        public static final TagKey<Item> RODS = tag("rods");
        public static final TagKey<Item> RODS_WOODEN = tag("rods/wooden");
        public static final TagKey<Item> RODS_BLAZE = tag("rods/blaze");
        public static final TagKey<Item> STRINGS = tag("strings");
        public static final TagKey<Item> FEATHERS = tag("feathers");
        public static final TagKey<Item> LEATHERS = tag("leathers");
        public static final TagKey<Item> BONES = tag("bones");
        public static final TagKey<Item> FLINTS = tag("flints");
        public static final TagKey<Item> SLIME_BALLS = tag("slime_balls");
        public static final TagKey<Item> ENDER_PEARLS = tag("ender_pearls");
        public static final TagKey<Item> GUNPOWDERS = tag("gunpowders");
        public static final TagKey<Item> CLAY_BALLS = tag("clay_balls");
        public static final TagKey<Item> DYES = tag("dyes");
        public static final TagKey<Item> EGGS = tag("eggs");
        public static final TagKey<Item> NETHER_STARS = tag("nether_stars");
        public static final TagKey<Item> FERTILIZERS = tag("fertilizers");
        public static final TagKey<Item> MUSIC_DISCS = tag("music_discs");
        public static final TagKey<Item> BUCKETS = tag("buckets");
        public static final TagKey<Item> BUCKETS_EMPTY = tag("buckets/empty");
        public static final TagKey<Item> BUCKETS_WATER = tag("buckets/water");
        public static final TagKey<Item> BUCKETS_LAVA = tag("buckets/lava");
        public static final TagKey<Item> BUCKETS_MILK = tag("buckets/milk");
        public static final TagKey<Item> BUCKETS_STONE = tag("buckets/stone");
        public static final TagKey<Item> STONES = tag("stones");
        public static final TagKey<Item> COBBLESTONES = tag("cobblestones");
        public static final TagKey<Item> COBBLESTONES_NORMAL = tag("cobblestones/normal");
        public static final TagKey<Item> COBBLESTONES_MOSSY = tag("cobblestones/mossy");
        public static final TagKey<Item> SANDS = tag("sands");
        public static final TagKey<Item> SANDSTONE_BLOCKS = tag("sandstone/blocks");
        public static final TagKey<Item> GRAVELS = tag("gravels");
        public static final TagKey<Item> GLASS_BLOCKS = tag("glass_blocks");
        public static final TagKey<Item> GLASS_PANES = tag("glass_panes");
        public static final TagKey<Item> OBSIDIANS = tag("obsidians");
        public static final TagKey<Item> NETHERRACKS = tag("netherracks");
        public static final TagKey<Item> END_STONES = tag("end_stones");
        public static final TagKey<Item> BOOKSHELVES = tag("bookshelves");
        public static final TagKey<Item> PUMPKINS = tag("pumpkins");
        public static final TagKey<Item> PUMPKINS_NORMAL = tag("pumpkins/normal");
        public static final TagKey<Item> PUMPKINS_JACK_O_LANTERNS = tag("pumpkins/jack_o_lanterns");
        public static final TagKey<Item> LOGS = tag("logs");
        public static final TagKey<Item> PLANKS = tag("planks");
        public static final TagKey<Item> WOOLS = tag("wools");
        public static final TagKey<Item> CARPETS = tag("carpets");
        public static final TagKey<Item> TERRACOTTAS = tag("terracottas");
        public static final TagKey<Item> RUNESTONES = tag("runestones");
        public static final TagKey<Item> FENCES = tag("fences");
        public static final TagKey<Item> FENCES_WOODEN = tag("fences/wooden");
        public static final TagKey<Item> FENCES_NETHER_BRICK = tag("fences/nether_brick");
        public static final TagKey<Item> FENCES_METAL = tag("fences/metal");
        public static final TagKey<Item> FENCE_GATES = tag("fence_gates");
        public static final TagKey<Item> DOORS = tag("doors");
        public static final TagKey<Item> DOORS_WOODEN = tag("doors/wooden");
        public static final TagKey<Item> DOORS_METAL = tag("doors/metal");
        public static final TagKey<Item> CHESTS = tag("chests");
        public static final TagKey<Item> CHESTS_WOODEN = tag("chests/wooden");
        public static final TagKey<Item> CHESTS_ENDER = tag("chests/ender");
        public static final TagKey<Item> CHESTS_TRAPPED = tag("chests/trapped");
        public static final TagKey<Item> CHESTS_METAL = tag("chests/metal");
        public static final TagKey<Item> PLAYER_WORKSTATIONS_CRAFTING_TABLES = tag("player_workstations/crafting_tables");
        public static final TagKey<Item> PLAYER_WORKSTATIONS_FURNACES = tag("player_workstations/furnaces");
        public static final TagKey<Item> ANVILS = tag("anvils");
        public static final TagKey<Item> ENCHANTING_TABLES = tag("enchanting_tables");
        public static final TagKey<Item> TOOLS = tag("tools");
        public static final TagKey<Item> TOOLS_PICKAXES = tag("tools/pickaxes");
        public static final TagKey<Item> TOOLS_AXES = tag("tools/axes");
        public static final TagKey<Item> TOOLS_SHOVELS = tag("tools/shovels");
        public static final TagKey<Item> TOOLS_HOES = tag("tools/hoes");
        public static final TagKey<Item> TOOLS_HATCHETS = tag("tools/hatchets");
        public static final TagKey<Item> TOOLS_WAR_HAMMERS = tag("tools/war_hammers");
        public static final TagKey<Item> TOOLS_MATTOCKS = tag("tools/mattocks");
        public static final TagKey<Item> TOOLS_BATTLE_AXES = tag("tools/battle_axes");
        public static final TagKey<Item> TOOLS_SCYTHES = tag("tools/scythes");
        public static final TagKey<Item> TOOLS_SHEARS = tag("tools/shears");
        public static final TagKey<Item> TOOLS_KNIVES = tag("tools/knives");
        public static final TagKey<Item> TOOLS_DAGGERS = tag("tools/daggers");
        public static final TagKey<Item> TOOLS_SWORDS = tag("tools/swords");
        public static final TagKey<Item> TOOLS_CLUBS = tag("tools/clubs");
        public static final TagKey<Item> TOOLS_BOWS = tag("tools/bows");
        public static final TagKey<Item> TOOLS_FISHING_RODS = tag("tools/fishing_rods");
        public static final TagKey<Item> TOOLS_IGNITERS = tag("tools/igniters");
        public static final TagKey<Item> TOOLS_MELEE_WEAPON = tag("tools/melee_weapon");
        public static final TagKey<Item> TOOLS_RANGED_WEAPON = tag("tools/ranged_weapon");
        public static final TagKey<Item> TOOLS_MINING_TOOL = tag("tools/mining_tool");
        public static final TagKey<Item> ARROWS = tag("arrows");
        public static final TagKey<Item> ARMORS = tag("armors");
        public static final TagKey<Item> ARMORS_HELMETS = tag("armors/helmets");
        public static final TagKey<Item> ARMORS_CHESTPLATES = tag("armors/chestplates");
        public static final TagKey<Item> ARMORS_LEGGINGS = tag("armors/leggings");
        public static final TagKey<Item> ARMORS_BOOTS = tag("armors/boots");
        public static final TagKey<Item> ARMORS_PLATE = tag("armors/plate");
        public static final TagKey<Item> ARMORS_PLATE_HELMETS = tag("armors/plate/helmets");
        public static final TagKey<Item> ARMORS_PLATE_CHESTPLATES = tag("armors/plate/chestplates");
        public static final TagKey<Item> ARMORS_PLATE_LEGGINGS = tag("armors/plate/leggings");
        public static final TagKey<Item> ARMORS_PLATE_BOOTS = tag("armors/plate/boots");
        public static final TagKey<Item> HORSE_ARMORS = tag("horse_armors");
        public static final TagKey<Item> CROPS = tag("crops");
        public static final TagKey<Item> CROPS_WHEAT = tag("crops/wheat");
        public static final TagKey<Item> CROPS_CARROT = tag("crops/carrot");
        public static final TagKey<Item> CROPS_POTATO = tag("crops/potato");
        public static final TagKey<Item> CROPS_ONION = tag("crops/onion");
        public static final TagKey<Item> CROPS_NETHER_WART = tag("crops/nether_wart");
        public static final TagKey<Item> CROPS_SUGAR_CANE = tag("crops/sugar_cane");
        public static final TagKey<Item> CROPS_PUMPKIN = tag("crops/pumpkin");
        public static final TagKey<Item> CROPS_MELON = tag("crops/melon");
        public static final TagKey<Item> SEEDS = tag("seeds");
        public static final TagKey<Item> SEEDS_WHEAT = tag("seeds/wheat");
        public static final TagKey<Item> SEEDS_PUMPKIN = tag("seeds/pumpkin");
        public static final TagKey<Item> SEEDS_MELON = tag("seeds/melon");
        public static final TagKey<Item> FOODS = tag("foods");
        public static final TagKey<Item> FOODS_RAW_MEAT = tag("foods/raw_meat");
        public static final TagKey<Item> FOODS_COOKED_MEAT = tag("foods/cooked_meat");
        public static final TagKey<Item> FOODS_RAW_FISH = tag("foods/raw_fish");
        public static final TagKey<Item> FOODS_COOKED_FISH = tag("foods/cooked_fish");
        public static final TagKey<Item> FOODS_FRUIT = tag("foods/fruit");
        public static final TagKey<Item> FOODS_VEGETABLE = tag("foods/vegetable");
        public static final TagKey<Item> FOODS_BREAD = tag("foods/bread");
        public static final TagKey<Item> FOODS_SOUP = tag("foods/soup");
        public static final TagKey<Item> FOODS_GOLDEN = tag("foods/golden");
        public static final TagKey<Item> FOODS_SWEET = tag("foods/sweet");
        public static final TagKey<Item> FOODS_DAIRY = tag("foods/dairy");
        public static final TagKey<Item> FLOURS = tag("flours");
        public static final TagKey<Item> DOUGHS = tag("doughs");

        private static TagKey<Item> tag(String path) {
            return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
        }
    }

    public static final class Fluids {
        private Fluids() {}
        public static final TagKey<Fluid> WATER = tag("water");
        public static final TagKey<Fluid> LAVA = tag("lava");
        public static final TagKey<Fluid> SWIMMABLE = tag("swimmable");

        private static TagKey<Fluid> tag(String path) {
            return TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", path));
        }
    }

    public static String getTagTranslationKey(TagKey<?> tagKey) {
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("tag.");

        Identifier registryIdentifier = tagKey.registry().identifier();
        Identifier tagIdentifier = tagKey.location();

        stringBuilder.append(registryIdentifier.toShortLanguageKey().replace("/", "."))
                .append(".")
                .append(tagIdentifier.getNamespace())
                .append(".")
                .append(tagIdentifier.getPath().replace("/", "."));

        return stringBuilder.toString();
    }
}
