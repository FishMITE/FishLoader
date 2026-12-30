package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/** R196 derives StatCrafting IDs from slots. The disk identity is a category and a resource name. */
public final class StatSerialization {
    private static final String CUSTOM = "minecraft:custom";
    private static final String ACHIEVEMENT = "mite:achievement";
    private static volatile Map<Key, StatBase> named = Map.of();

    // The four vanilla categories each own 65536 IDs. Allocate additions outside those ranges.
    private static int nextStat = 0x1040000;

    private static int allocateStat() {
        while (StatList.getStat(nextStat) != null) nextStat = Math.incrementExact(nextStat);
        int id = nextStat;
        nextStat = Math.incrementExact(nextStat);
        return id;
    }

    private StatSerialization() {}

    private record Key(String category, String name) {
        String flat() { return category + "|" + name; }
    }

    private enum Action {
        MINED("minecraft:mined", 0x1000000, "stat.mineBlock", StatList.mineBlockStatArray),
        CRAFTED("minecraft:crafted", 0x1010000, "stat.craftItem", StatList.objectCraftStats),
        USED("minecraft:used", 0x1020000, "stat.useItem", StatList.objectUseStats),
        BROKEN("minecraft:broken", 0x1030000, "stat.breakItem", StatList.objectBreakStats);

        final String category;
        final int base;
        final String translation;
        final StatBase[] stats;

        Action(String category, int base, String translation, StatBase[] stats) {
            this.category = category;
            this.base = base;
            this.translation = translation;
            this.stats = stats;
        }

        @SuppressWarnings("unchecked")
        void ensure(int slot) {
            // R196 has no mining, usage or crafting statistic for the empty slot.
            if (slot == 0) return;
            // Preserve vanilla's shared statistics for related blocks (lit/unlit etc.).
            if (stats[slot] != null) return;
            String display = this == MINED ? Block.blocksList[slot].getLocalizedName() : Item.itemsList[slot].getStatName();
            int legacyLimit = this == MINED ? 4096 : 32000;
            int id = slot < legacyLimit && StatList.getStat(base + slot) == null ? base + slot : allocateStat();
            var stat = new StatCrafting(id, StatCollector.translateToLocalFormatted(translation, display), slot);
            stats[slot] = stat.registerStat();
            if (this == MINED) StatList.objectMineStats.add(stat);
            if (this == USED && !(Item.itemsList[slot] instanceof ItemBlock)) StatList.itemStats.add(stat);
        }

        String name(int slot) {
            return this == MINED ? BlockSerialization.name(slot) : ItemStackSerialization.name(slot);
        }

        int slot(String name) {
            return this == MINED ? BlockSerialization.readId(name) :
                    RegistrySerialization.resolve(BuiltInRegistries.ITEM, name).itemID;
        }
    }

    /** StatList runs inside Block and Item initialization, before mods finish registering. */
    public static void initialize() {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block.getEnableStats()) Action.MINED.ensure(block.blockID);
        }
        for (Item item : BuiltInRegistries.ITEM) {
            Action.USED.ensure(item.itemID);
            if (item.isDamageable()) Action.BROKEN.ensure(item.itemID);
        }
        for (Object recipe : CraftingManager.getInstance().getRecipeList()) {
            ensureOutput(((IRecipe) recipe).getRecipeOutput());
        }
        for (Object output : FurnaceRecipes.smelting().getSmeltingList().values()) {
            ensureOutput((ItemStack) output);
        }
        for (var holder : net.minecraft.world.item.crafting.RecipeManager.current()
                .getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.SMELTING))
            ensureOutput(holder.value().result());
        var customBound = new HashMap<Identifier, StatBase>();
        for (Identifier key : BuiltInRegistries.CUSTOM_STAT.keySet()) {
            Identifier value = BuiltInRegistries.CUSTOM_STAT.getValue(key);
            if (!key.equals(value)) {
                throw new RegistrySerializationException("Custom stat key " + key + " must match value " + value);
            }
            var stat = new StatBasic(allocateStat(), "stat." + value).registerStat();
            customBound.put(value, stat);
        }
        net.minecraft.stats.CustomStats.bind(customBound);
        var index = new HashMap<Key, StatBase>();
        for (Object entry : StatList.allStats) {
            if (entry instanceof StatBase stat && !(stat instanceof StatCrafting)) {
                Key key = namedKey(stat);
                if (index.putIfAbsent(key, stat) != null) {
                    throw new RegistrySerializationException("Duplicate statistic " + key.flat());
                }
            }
        }
        named = Map.copyOf(index);
    }

    private static void ensureOutput(ItemStack stack) {
        if (stack != null && BuiltInRegistries.ITEM.get(stack.itemID).isPresent()) Action.CRAFTED.ensure(stack.itemID);
    }

    private static Key namedKey(StatBase stat) {
        boolean achievement = stat instanceof Achievement;
        String raw = stat.getName();
        String prefix = achievement ? "achievement." : "stat.";
        String path = raw.startsWith(prefix) ? raw.substring(prefix.length()) : raw;
        var id = Identifier.tryParse(path);
        if (id != null && !id.getPath().isEmpty() && path.equals(id.toString())) {
            return new Key(achievement ? ACHIEVEMENT : CUSTOM, path);
        }
        // R196 supplies untranslated camelCase keys. Preserve non-standard legacy names losslessly.
        String name = path.matches("[a-z][a-zA-Z0-9]*")
                ? (achievement ? "mite:" : "minecraft:") + path.replaceAll("([A-Z])", "_$1").toLowerCase(java.util.Locale.ROOT)
                : "fish_legacy:" + HexFormat.of().formatHex(raw.getBytes(StandardCharsets.UTF_8));
        return new Key(achievement ? ACHIEVEMENT : CUSTOM, name);
    }

    private static Key key(StatBase stat) {
        if (stat == null || StatList.getStat(stat.statId) != stat) {
            throw new RegistrySerializationException("Unregistered statistic");
        }
        if (stat instanceof StatCrafting crafting) {
            int slot = crafting.getItemID();
            for (Action action : Action.values()) {
                if (slot >= 0 && slot < action.stats.length
                        && action.stats[slot] == stat) {
                    return new Key(action.category, action.name(slot));
                }
            }
        } else {
            var key = namedKey(stat);
            if (named.get(key) == stat) return key;
        }
        throw new RegistrySerializationException("No stable key for statistic " + stat.statId);
    }

    private static StatBase resolve(Key key) {
        if (key.category.equals(CUSTOM) || key.category.equals(ACHIEVEMENT)) {
            StatBase stat = named.get(key);
            if (stat != null && StatList.getStat(stat.statId) == stat) return stat;
        } else {
            for (Action action : Action.values()) {
                if (!action.category.equals(key.category)) continue;
                int slot = action.slot(key.name);
                StatBase stat = slot >= 0 && slot < action.stats.length ? action.stats[slot] : null;
                if (stat != null && key.equals(key(stat))) return stat;
            }
        }
        throw new MissingRegistryEntryException("Unknown statistic " + key.flat());
    }

    public static String clientKey(StatBase stat) {
        return key(stat).flat();
    }

    /** Only send active stats. R196 can retain superseded aliases in oneShotStats. */
    public static Map<String, Integer> networkEntries() {
        var entries = new java.util.TreeMap<String, Integer>();
        named.forEach((key, stat) -> {
            String width = StatList.isEitherZeroOrOne(stat) ? "byte" : StatList.hasLongValue(stat) ? "long" : "int";
            entries.put(key.flat() + "|" + width, stat.statId);
        });
        for (Action action : Action.values()) {
            for (int slot = 0; slot < action.stats.length; slot++) {
                var stat = action.stats[slot];
                if (!(stat instanceof StatCrafting crafting) || crafting.getItemID() != slot
                        || StatList.getStat(stat.statId) != stat) continue;
                if (action == Action.MINED ? BuiltInRegistries.BLOCK.get(slot).isEmpty() :
                        BuiltInRegistries.ITEM.get(slot).isEmpty()) continue;
                entries.put(action.category + "|" + action.name(slot), stat.statId);
            }
        }
        return entries;
    }

    public static int clientId(String value) {
        int split = value.indexOf('|');
        if (split < 1) throw new RegistrySerializationException("Invalid statistic " + value);
        return resolve(new Key(value.substring(0, split), value.substring(split + 1))).statId;
    }

    public static String achievementName(int id) {
        StatBase stat = StatList.getStat(id);
        if (!(stat instanceof Achievement)) throw new RegistrySerializationException("Invalid achievement " + id);
        return key(stat).name;
    }

    public static int achievementId(NBTTagCompound tag) {
        if (!(tag.getTag("stat_id") instanceof NBTTagString value)) {
            throw new RegistrySerializationException("Expected a string achievement stat_id");
        }
        return resolve(new Key(ACHIEVEMENT, value.data)).statId;
    }

    public static void write(NBTTagCompound target, Map<Integer, Number> stats) {
        var groups = new HashMap<String, NBTTagCompound>();
        stats.forEach((id, value) -> {
            var stat = StatList.getStat(id);
            var key = key(stat);
            var tag = groups.computeIfAbsent(key.category, ignored -> new NBTTagCompound());
            if (StatList.isEitherZeroOrOne(stat) && value instanceof Byte b && (b == 0 || b == 1)) {
                tag.setByte(key.name, b);
            } else if (StatList.hasLongValue(stat) && value instanceof Long l) {
                tag.setLong(key.name, l);
            } else if (!StatList.isEitherZeroOrOne(stat) && !StatList.hasLongValue(stat) && value instanceof Integer i) {
                tag.setInteger(key.name, i);
            } else {
                throw new RegistrySerializationException("Invalid statistic value for " + key.flat());
            }
        });
        target.getTags().clear();
        groups.forEach(target::setCompoundTag);
    }

    public static void read(NBTTagCompound source, Map<Integer, Number> stats) {
        var decoded = new HashMap<Integer, Number>();
        for (Object entry : source.getTags()) {
            if (!(entry instanceof NBTTagCompound group) || group.getTags().isEmpty()) {
                throw new RegistrySerializationException("Expected a nonempty statistic group");
            }
            for (Object field : group.getTags()) {
                var tag = (NBTBase) field;
                var key = new Key(group.getName(), tag.getName());
                var stat = resolve(key);
                Number value;
                if (StatList.isEitherZeroOrOne(stat) && tag instanceof NBTTagByte b && (b.data == 0 || b.data == 1)) {
                    value = b.data;
                } else if (StatList.hasLongValue(stat) && tag instanceof NBTTagLong l) {
                    value = l.data;
                } else if (!StatList.isEitherZeroOrOne(stat) && !StatList.hasLongValue(stat) && tag instanceof NBTTagInt i) {
                    value = i.data;
                } else {
                    throw new RegistrySerializationException("Invalid statistic value for " + key.flat());
                }
                decoded.put(stat.statId, value);
            }
        }
        stats.putAll(decoded);
    }
}
