package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.Block;
import net.minecraft.ServerPlayer;
import net.minecraft.StatBase;
import net.minecraft.AchievementList;
import org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.block.HarvestExperience;
import net.minecraft.BlockBreakInfo;
import net.minecraft.ItemInWorldManager;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInWorldManager.class)
public abstract class HarvestLootMixin {
    @WrapOperation(method = "tryHarvestBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ServerPlayer;triggerAchievement(Lnet/minecraft/StatBase;)V"))
    private void highway$mantle(ServerPlayer player, StatBase stat, Operation<Void> original) {
        if (stat == AchievementList.portalToNether) MiteAdvancements.mantleExposed(player);
        else original.call(player, stat);
    }

    @WrapOperation(method = "tryHarvestBlock", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/Block;dropBlockAsItself(Lnet/minecraft/BlockBreakInfo;)I"),
            @At(value = "INVOKE", target = "Lnet/minecraft/Block;dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I")})
    private int highway$dispatchLoot(Block block, BlockBreakInfo info, Operation<Integer> original) {
        var state = ((LootPacks.BreakAccess)info).highway$lootState();
        int xp = state == null || info.world.isRemote ? -1 : state.getExpDrop(info.world,
                new BlockPos(info.x,info.y,info.z),info.tile_entity,info.responsible_entity,info.responsible_item_stack);
        return HarvestExperience.harvest(info,xp,() -> {
            Integer count = LootPacks.dropBlock(block,info);
            return count == null ? LootPacks.nativeBlock(block, info, () -> original.call(block,info)) : count;
        });
    }
}
