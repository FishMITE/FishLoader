package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.Block;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagString;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;

import java.util.ArrayList;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** The native array leaves air empty. Its registered state still owns ID zero. */
public final class BlockSerialization {
    public static final String AIR = "minecraft:air";

    private BlockSerialization() {}

    private static boolean canonical(Block block) {
        int id = block.blockID;
        if (id == 0) return block == net.minecraft.Blocks.AIR && Block.blocksList[0] == null
                && BLOCK.get(0).orElse(null) == block.builtInRegistryHolder();
        return id > 0 && id < RuntimeSlots.BLOCK_LIMIT && id < Block.blocksList.length
                && Block.blocksList[id] == block && BLOCK.get(id).orElse(null) == block.builtInRegistryHolder();
    }

    private static boolean valid(int slot) {
        if (slot < 0 || slot >= RuntimeSlots.BLOCK_LIMIT || slot >= Block.blocksList.length) return false;
        Block block = Block.blocksList[slot];
        if (slot == 0) return canonical(net.minecraft.Blocks.AIR);
        var registered = BLOCK.get(slot);
        return block != null && (registered.isEmpty() || registered.get().value() == block) && canonical(block);
    }

    public static String name(int slot) {
        if (!valid(slot)) throw new MissingRegistryEntryException("No stable minecraft:block key for slot " + slot);
        return BLOCK.getKey(slot == 0 ? net.minecraft.Blocks.AIR : Block.blocksList[slot]).toString();
    }

    public static int readId(String name) {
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
            if ((slot == 0 || Block.blocksList[slot] != null || BLOCK.get(slot).isPresent()) && !valid(slot)) {
                missing.add(slot);
            }
        }
        if (!missing.isEmpty()) {
            throw new MissingRegistryEntryException("Cannot open world with unresolved block slots " + missing
                    + ". Register the blocks or configure config/fish-highway/legacy-blocks.json with fish-legacy.");
        }
    }
}
