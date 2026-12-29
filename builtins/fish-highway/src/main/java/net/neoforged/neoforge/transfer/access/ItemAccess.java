/*
 * Copyright (c) NeoForged and contributors
 * Adapted for FishLoader on 2026-12-27.
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.transfer.access;

import net.minecraft.Container;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.transfer.RangedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Transactional access to an item and its replacement destination. */
public interface ItemAccess {
    static ItemAccess forPlayerInteraction(EntityPlayer player, InteractionHand hand) {
        var inventory = PlayerInventoryWrapper.of(player);
        var slot = inventory.getHandSlot(hand);
        return player.capabilities.isCreativeMode
                ? forInfiniteMaterials(player, player.inventory.getCurrentItemStack())
                : new PlayerItemAccess(inventory, slot);
    }

    static ItemAccess forInfiniteMaterials(EntityPlayer player, ItemStack contents) {
        if (!player.capabilities.isCreativeMode) throw new IllegalArgumentException("Expected creative player");
        return PlayerItemAccess.infinite(player.inventory, contents);
    }

    static ItemAccess forPlayerCursor(EntityPlayer player, Container menu) {
        if (menu == null || menu != player.openContainer) throw new IllegalArgumentException("Inactive menu");
        var inventory = PlayerInventoryWrapper.of(player);
        return new PlayerItemAccess(inventory, inventory.getCursorSlot());
    }

    static ItemAccess forPlayerSlot(EntityPlayer player, int slot) {
        var inventory = PlayerInventoryWrapper.of(player);
        return new PlayerItemAccess(inventory, inventory.getSlot(slot));
    }

    static ItemAccess forHandlerIndex(ResourceHandler<ItemResource> handler, int index) {
        return new HandlerItemAccess(handler, index);
    }

    static ItemAccess forHandlerIndexStrict(ResourceHandler<ItemResource> handler, int index) {
        return new HandlerItemAccess(RangedResourceHandler.ofSingleIndex(handler, index), 0);
    }

    static ItemAccess forStack(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            throw new IllegalArgumentException("Expected stack to be non-empty.");
        }
        return StackItemAccess.of(stack);
    }

    default ItemAccess oneByOne() {
        return new OneByOneItemAccess(this);
    }

    default <T> T getCapability(ItemCapability<T, ItemAccess> capability) {
        return capability.getCapability(getResource().toStack(), this);
    }

    ItemResource getResource();

    int getAmount();

    int insert(ItemResource resource, int amount, TransactionContext transaction);

    int extract(ItemResource resource, int amount, TransactionContext transaction);

    default int exchange(ItemResource newResource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(newResource, amount);
        var currentResource = getResource();
        TransferPreconditions.checkNonEmpty(currentResource);

        try (Transaction subTransaction = Transaction.open(transaction)) {
            int extracted = extract(currentResource, amount, subTransaction);
            if (extracted > 0) {
                var inserted = insert(newResource, extracted, subTransaction);
                if (inserted == extracted) {
                    subTransaction.commit();
                    return extracted;
                }
            }
        }

        return 0;
    }
}
