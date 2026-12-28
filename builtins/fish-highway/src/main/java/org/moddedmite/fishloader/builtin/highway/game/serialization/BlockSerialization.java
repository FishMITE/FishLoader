package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.Block;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagString;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;

import java.util.ArrayList;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** Air has no Block instance in MITE. All other slots must resolve to a registered primary object. */
public final class BlockSerialization {
    public static final String AIR = "minecraft:air";

    private BlockSerialization() {}

    private static boolean canonical(Block block) {
        int id = block.blockID;
        return id > 0 && id < RuntimeSlots.BLOCK_LIMIT && id < Block.blocksList.length
                && Block.blocksList[id] == block && BLOCK.getId(block) == id;
    }

    private static boolean valid(int slot) {
        if (slot < 0 || slot >= RuntimeSlots.BLOCK_LIMIT || slot >= Block.blocksList.length) return false;
        Block block = Block.blocksList[slot];
        if (slot == 0) return block == null;
        Block registered = BLOCK.byId(slot);
        return block != null && (registered == null || registered == block) && canonical(block);
    }

    public static String name(int slot) {
        if (!valid(slot)) throw new MissingRegistryEntryException("No stable minecraft:block key for slot " + slot);
        return slot == 0 ? AIR : BLOCK.getKey(Block.blocksList[slot]).toString();
    }

    public static int readId(String name) {
        if (AIR.equals(name) && valid(0)) return 0;
        Block block = RegistrySerialization.resolve(BLOCK, name);
        if (!canonical(block)) throw new MissingRegistryEntryException("Invalid runtime slot for " + name);
        return block.blockID;
    }

    /** Only for fields known to contain a block reference. Do not coerce missing or numeric tags to air. */
    public static int readId(NBTTagCompound tag, String key) {
        if (!(tag.getTag(key) instanceof NBTTagString name)) {
            throw new RegistrySerializationException("Expected a string block key in " + key);
        }
        try {
            return readId(name.data);
        } catch (MissingRegistryEntryException failure) {
            throw new MissingRegistryEntryException(key + ": " + failure.getMessage(), failure);
        }
    }

    public static void requireWorldReady() {
        if (!BuiltInRegistries.isFrozen()) throw new IllegalStateException("Block registry is not frozen");
        var missing = new ArrayList<Integer>();
        for (int slot = 0; slot < Block.blocksList.length; slot++) {
            if ((slot == 0 || Block.blocksList[slot] != null || BLOCK.byId(slot) != null) && !valid(slot)) {
                missing.add(slot);
            }
        }
        if (!missing.isEmpty()) {
            throw new MissingRegistryEntryException("Cannot open world with unresolved block slots " + missing
                    + ". Register the blocks or configure config/fish-highway/legacy-blocks.json with fish-legacy.");
        }
    }
}
