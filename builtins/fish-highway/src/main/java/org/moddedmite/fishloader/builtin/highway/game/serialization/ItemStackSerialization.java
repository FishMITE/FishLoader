package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.core.component.DataComponentPatch;
import static net.minecraft.core.component.DataComponents.MAP_ID;
import static net.minecraft.core.component.MiteDataComponents.SUBTYPE;
import net.minecraft.Item;
import net.minecraft.ItemMonsterPlacer;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;

import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Only the root id of a known stack is an item key. Embedded enchantment ids remain numeric. */
public final class ItemStackSerialization {
    private ItemStackSerialization() {}

    // First use after freeze publishes the cache safely without touching game classes during bootstrap.
    private static final class FrozenNames {
        private static final String[] BY_SLOT = new String[Item.itemsList.length];
        static {
            for (var item : ITEM) BY_SLOT[ITEM.getIdOrThrow(item)] = ITEM.getKey(item).toString();
        }
    }

    public static int checksumIdentity(ItemStack stack) {
        return name(stack.itemID).hashCode();
    }

    public static String name(int slot) {
        Item item = slot >= 0 && slot < Item.itemsList.length ? Item.itemsList[slot] : null;
        if (item == null || !matches(slot, item)) {
            throw new MissingRegistryEntryException("No stable minecraft:item key for slot " + slot);
        }
        return BuiltInRegistries.isFrozen() ? FrozenNames.BY_SLOT[item.itemID] : ITEM.getKey(item).toString();
    }

    private static boolean matches(int slot, Item item) {
        // A secondary slot may point to the primary object, but cannot replace a registered entry.
        var registered = ITEM.get(slot);
        return (registered.isEmpty() || registered.get().value() == item) && canonical(item);
    }

    private static boolean canonical(Item item) {
        int slot = item.itemID;
        return slot >= 0 && slot < Item.itemsList.length && Item.itemsList[slot] == item
                && ITEM.get(slot).orElse(null) == item.builtInRegistryHolder();
    }

    public static int readId(NBTTagCompound tag) {
        int slot = readId(tag, "id");
        if (Item.itemsList[slot] instanceof ItemMonsterPlacer && !(tag.getTag("subtype") instanceof NBTTagString)) {
            throw new MissingRegistryEntryException("Missing or invalid spawn egg subtype");
        }
        return slot;
    }

    public static int readId(NBTTagCompound tag, String key) {
        if (!(tag.getTag(key) instanceof NBTTagString value)) {
            throw new MissingRegistryEntryException("Expected a string item key in " + key + ". Numeric saves are unsupported");
        }
        Item item = RegistrySerialization.resolve(ITEM, value.data);
        if (!canonical(item)) {
            throw new MissingRegistryEntryException("Invalid runtime slot for " + value.data);
        }
        return item.itemID;
    }

    /** Decode the complete inventory before R196 clears the current slots. */
    public static ItemStack[] validateInventory(NBTTagList inventory) {
        var decoded = new ItemStack[inventory.tagCount()];
        for (int i = 0; i < decoded.length; i++) {
            if (!(inventory.tagAt(i) instanceof NBTTagCompound stack))
                throw new MissingRegistryEntryException("Invalid inventory entry at index " + i);
            try {
                decoded[i] = ItemStack.loadItemStackFromNBT(stack);
                if (decoded[i] == null) throw new MissingRegistryEntryException("Missing inventory item");
            } catch (MissingRegistryEntryException e) {
                throw new MissingRegistryEntryException("Inventory[" + i + "]: " + e.getMessage(), e);
            } catch (RuntimeException e) {
                throw new RegistrySerializationException("Inventory[" + i + "]: " + e.getMessage(), e);
            }
        }
        return decoded;
    }

    /** Inspect aliases by object identity. They do not need additional keys. */
    public static void requireWorldReady() {
        if (!BuiltInRegistries.isFrozen()) throw new IllegalStateException("Item registry is not frozen");
        var missing = new ArrayList<Integer>();
        if (Item.itemsList[0] != null || ITEM.get(0).orElse(null) != net.minecraft.Items.AIR.builtInRegistryHolder()) missing.add(0);
        for (int slot = 1; slot < Item.itemsList.length; slot++) {
            Item item = Item.itemsList[slot];
            if (item == null ? ITEM.get(slot).isPresent() : !matches(slot, item)) missing.add(slot);
        }
        if (!missing.isEmpty()) {
            throw new MissingRegistryEntryException("Cannot open world with unresolved item slots " + missing
                    + ". Register the items or configure config/fish-highway/legacy-items.json with fish-legacy.");
        }
    }

    // The header owns variant values (spawn eggs need registry remapping). A removal
    // still belongs in the patch: absent and explicitly removed are distinct.
    public static DataComponentPatch payload(ItemStack stack) {
        var patch = stack.getComponentsPatch();
        var key = stack.getItem() instanceof net.minecraft.ItemMap ? MAP_ID : SUBTYPE;
        return patch.isPatched(key) && patch.get(key).isPresent() ? patch.without(key) : patch;
    }

    public static void validateHeader(int subtype, DataComponentPatch patch) {
        var variant = patch.get(SUBTYPE);
        var map = patch.get(MAP_ID);
        if (subtype < 0 || subtype > Short.MAX_VALUE
                || variant != null && (variant.isPresent() || subtype != 0)
                || map != null && (map.isPresent() || subtype != 0))
            throw new IllegalArgumentException("Conflicting stack subtype " + subtype);
    }
}
