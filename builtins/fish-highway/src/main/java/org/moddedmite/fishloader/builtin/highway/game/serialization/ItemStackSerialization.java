package org.moddedmite.fishloader.builtin.highway.game.serialization;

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
        Item registered = ITEM.byId(slot);
        return (registered == null || registered == item) && canonical(item);
    }

    private static boolean canonical(Item item) {
        int slot = ITEM.getId(item);
        return slot >= 0 && slot == item.itemID && slot < Item.itemsList.length && Item.itemsList[slot] == item;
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

    public static void validateInventory(NBTTagList inventory) {
        for (int i = 0; i < inventory.tagCount(); i++) {
            if (!(inventory.tagAt(i) instanceof NBTTagCompound stack)) {
                throw new MissingRegistryEntryException("Invalid inventory entry at index " + i);
            }
            if (Item.itemsList[readId(stack)] instanceof ItemMonsterPlacer) {
                SpawnSerialization.entitySlot(stack.getString("subtype"));
            }
            // Validate all overrides before R196 replaces the first inventory slot.
            try {
                ComponentSerialization.read(stack);
            } catch (RegistrySerializationException e) {
                throw new RegistrySerializationException("Inventory[" + i + "]: " + e.getMessage(), e);
            }
        }
    }

    /** Inspect aliases by object identity. They do not need additional keys. */
    public static void requireWorldReady() {
        if (!BuiltInRegistries.isFrozen()) throw new IllegalStateException("Item registry is not frozen");
        var missing = new ArrayList<Integer>();
        for (int slot = 0; slot < Item.itemsList.length; slot++) {
            Item item = Item.itemsList[slot];
            if (item == null ? ITEM.byId(slot) != null : !matches(slot, item)) missing.add(slot);
        }
        if (!missing.isEmpty()) {
            throw new MissingRegistryEntryException("Cannot open world with unresolved item slots " + missing
                    + ". Register the items or configure config/fish-highway/legacy-items.json with fish-legacy.");
        }
    }
}
