package org.moddedmite.fishloader.builtin.highway.game.crafting;

import java.util.Arrays;
import net.minecraft.InventoryCrafting;
import net.minecraft.world.item.crafting.Ingredient;

public final class RecipeMatcher {
    private RecipeMatcher() {}

    // Augment the current matching so a broad tag can give its slot to a narrower predicate.
    public static boolean shapeless(InventoryCrafting grid, Ingredient[] slots) {
        int[] edges = new int[slots.length], owners = new int[slots.length];
        Arrays.fill(owners, -1);
        int count = 0;
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            var stack = grid.getStackInSlot(i);
            if (stack == null || stack.stackSize <= 0) continue;
            if (count == slots.length) return false;
            for (int j = 0; j < slots.length; j++) if (slots[j].test(stack)) edges[count] |= 1 << j;
            if (!assign(count++, edges, owners, new boolean[slots.length])) return false;
        }
        return count == slots.length;
    }

    private static boolean assign(int input, int[] edges, int[] owners, boolean[] seen) {
        for (int j = 0; j < owners.length; j++) {
            if (seen[j] || (edges[input] & (1 << j)) == 0) continue;
            seen[j] = true;
            if (owners[j] == -1 || assign(owners[j], edges, owners, seen)) {
                owners[j] = input;
                return true;
            }
        }
        return false;
    }
}
