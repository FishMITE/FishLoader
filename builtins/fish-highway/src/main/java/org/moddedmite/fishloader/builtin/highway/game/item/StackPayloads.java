package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.CustomData;
import java.util.*;
import static net.minecraft.core.component.DataComponents.*;

/** Native editors (books, dye recipes, fireworks) mutate these fields in place. */
public final class StackPayloads {
    private StackPayloads() {}

    private static final Map<String, DataComponentType<CustomData>> COMPOUNDS = Map.of(
            "EntityTag", ENTITY_DATA, "BlockEntityTag", BLOCK_ENTITY_DATA, BlockItemState.TAG, BLOCK_STATE);
    private static final List<DataComponentType<?>> TYPES = List.of(LORE, DYED_COLOR, PROFILE, FIREWORKS,
            FIREWORK_EXPLOSION, ENTITY_DATA, BLOCK_ENTITY_DATA, BLOCK_STATE, POTION_CONTENTS,
            MAP_DECORATIONS, WRITABLE_BOOK_CONTENT, WRITTEN_BOOK_CONTENT);

    public static DataComponentMap read(NBTTagCompound root, int potionSubtype) {
        if (root == null) return DataComponentMap.EMPTY;
        var result = DataComponentMap.builder();
        if (root.hasKey("display") && root.getCompoundTag("display").hasKey("color"))
            result.set(DYED_COLOR, root.getCompoundTag("display").getInteger("color") & 0xffffff);
        if (root.hasKey("display") && root.getCompoundTag("display").hasKey("Lore")) {
            var list = root.getCompoundTag("display").getTagList("Lore");
            var lines = new ArrayList<String>();
            for (int i = 0; i < list.tagCount(); i++)
                if (list.tagAt(i) instanceof NBTTagString line) lines.add(line.data);
            result.set(LORE, new ItemLore(lines));
        }
        if (root.hasKey("SkullOwner")) result.set(PROFILE, root.getString("SkullOwner"));
        COMPOUNDS.forEach((key, type) -> {
            if (root.getTag(key) instanceof NBTTagCompound tag) result.set(type, CustomData.of(tag));
        });
        SpecialItems.read(root, result, potionSubtype);
        return result.build();
    }

    public static boolean changed(DataComponentMap current, DataComponentMap nativeValues) {
        for (var type : TYPES) if (!Objects.equals(current.get(type), nativeValues.get(type))) return true;
        return false;
    }

    public static void importInto(DataComponentPatch.Builder patch, DataComponentMap current, DataComponentMap nativeValues) {
        for (var type : TYPES) {
            if (Objects.equals(current.get(type), nativeValues.get(type))) continue;
            var entry = nativeValues.getTyped(type);
            if (entry == null) patch.remove(type);
            else patch.set(entry);
        }
    }

    public static void strip(NBTTagCompound root) {
        if (root.hasKey("display")) {
            var display = root.getCompoundTag("display");
            display.removeTag("color");
            display.removeTag("Lore");
            if (display.hasNoTags()) root.removeTag("display");
        }
        root.removeTag("SkullOwner");
        COMPOUNDS.forEach((key, type) -> {
            if (root.getTag(key) instanceof NBTTagCompound) root.removeTag(key);
        });
        SpecialItems.strip(root);
    }

    public static void write(NBTTagCompound root, DataComponentMap map, int potionSubtype) {
        if (map.has(LORE)) {
            var display = root.getCompoundTag("display");
            var list = new NBTTagList("Lore");
            for (String line : map.get(LORE).lines()) list.appendTag(new NBTTagString("", line));
            display.setTag("Lore", list);
            root.setCompoundTag("display", display);
        }
        if (map.has(DYED_COLOR)) {
            var display = root.getCompoundTag("display");
            display.setInteger("color", map.get(DYED_COLOR));
            root.setCompoundTag("display", display);
        }
        if (map.has(PROFILE)) root.setString("SkullOwner", map.get(PROFILE));
        COMPOUNDS.forEach((key, type) -> {
            if (map.has(type)) root.setCompoundTag(key, map.get(type).copyTag());
        });
        SpecialItems.write(root, map, potionSubtype);
    }

    private static final Set<String> PROTECTED = Set.of("id", "x", "y", "z", "HighwayComponents", "Items",
            "NeoForgeData", net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY);
    static boolean protectedField(String key) { return PROTECTED.contains(key); }

    public static void place(World world, int x, int y, int z, ItemStack stack, Entity placer) {
        var data = stack.get(BLOCK_ENTITY_DATA);
        var contents = stack.get(CONTAINER);
        var tile = world.getBlockTileEntity(x, y, z);
        if (tile == null) {
            if (contents != null || stack.has(CONTAINER_LOOT) || data != null)
                throw new IllegalArgumentException("Missing placement tile");
            return;
        }
        if (data != null) {
            var merged = new NBTTagCompound();
            tile.writeToNBT(merged);
            boolean privileged = placer instanceof ServerPlayer player
                    && net.minecraft.server.permissions.PermissionResolver.hasDev(player);
            for (Object field : data.copyTag().getTags()) {
                var tag = (NBTBase) field;
                String key = tag.getName();
                if (protectedField(key)) continue;
                if (privileged || key.equals("CustomName") || tile instanceof TileEntitySign && key.matches("Text[1-4]")
                        || (tile instanceof TileEntityChest && contents == null
                        && (key.equals("LootTable") || key.equals("LootTableSeed"))))
                    merged.setTag(key, tag);
            }
            tile.readFromNBT(merged);
        }
        WorldComponents.place(tile, stack);
        tile.onInventoryChanged();
        world.markBlockForUpdate(x, y, z);
    }

    public static void validate(DataComponentMap map) {
        var consumable = map.get(CONSUMABLE);
        if (consumable != null) for (var effect : consumable.onConsumeEffects()) effect.validate();
        var protection = map.get(DEATH_PROTECTION);
        if (protection != null) for (var effect : protection.deathEffects()) effect.validate();
        var potion = map.get(POTION_CONTENTS);
        if (potion != null) for (var effect : potion.customEffects()) effect.create();
    }
}
