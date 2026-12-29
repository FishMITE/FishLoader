package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TileEntityChest.class)
abstract class ChestLootMixin extends TileEntity implements RandomizableContainer {
    @Unique private ResourceKey<LootTable> highway$lootTable;
    @Unique private long highway$lootTableSeed;

    @Override public ResourceKey<LootTable> getLootTable() { return highway$lootTable; }
    @Override public void setLootTable(ResourceKey<LootTable> lootTable) { highway$lootTable = lootTable; }
    @Override public long getLootTableSeed() { return highway$lootTableSeed; }
    @Override public void setLootTableSeed(long seed) { highway$lootTableSeed = seed; }

    @Override
    public void unpackLootTable(EntityPlayer player) {
        if (highway$lootTable == null) return;
        if (worldObj != null && worldObj.isRemote) return;
        var key = highway$lootTable;
        long seed = highway$lootTableSeed;
        // Clear before filling so IInventory calls inside fill() never re-enter.
        highway$lootTable = null;
        highway$lootTableSeed = 0L;
        var table = LootPacks.table(key).orElse(null);
        if (table == null) return;
        var builder = new LootParams.Builder(worldObj)
                .withParameter(LootContextParams.ORIGIN,
                        Vec3.createVectorHelper(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5));
        if (player != null) builder.withParameter(LootContextParams.THIS_ENTITY, player);
        table.fill((IInventory) (Object) this, builder.create(LootContextParamSets.CHEST), seed);
    }

    @Unique
    private void highway$autoUnpack() {
        if (highway$lootTable != null && worldObj != null && !worldObj.isRemote) {
            unpackLootTable(null);
        }
    }

    @Inject(method = "readFromNBT", at = @At("TAIL"))
    private void highway$readLootTable(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey(LOOT_TABLE_TAG)) {
            String raw = tag.getString(LOOT_TABLE_TAG);
            highway$lootTable = raw == null || raw.isEmpty() ? null
                    : ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(raw));
            highway$lootTableSeed = tag.getLong(LOOT_TABLE_SEED_TAG);
        } else {
            highway$lootTable = null;
            highway$lootTableSeed = 0L;
        }
    }

    @Inject(method = "writeToNBT", at = @At("TAIL"))
    private void highway$writeLootTable(NBTTagCompound tag, CallbackInfo ci) {
        if (highway$lootTable != null) {
            tag.setString(LOOT_TABLE_TAG, highway$lootTable.identifier().toString());
            if (highway$lootTableSeed != 0L) {
                tag.setLong(LOOT_TABLE_SEED_TAG, highway$lootTableSeed);
            }
        }
    }

    @Inject(method = {
            "openChest",
            "setInventorySlotContents",
            "destroyInventory"
    }, at = @At("HEAD"))
    private void highway$unpackOnVoidAccess(CallbackInfo ci) {
        highway$autoUnpack();
    }

    @Inject(method = {
            "getStackInSlot",
            "decrStackSize",
            "getStackInSlotOnClosing"
    }, at = @At("HEAD"))
    private void highway$unpackOnSlotRead(CallbackInfoReturnable<ItemStack> cir) {
        highway$autoUnpack();
    }
}
