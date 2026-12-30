package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import net.neoforged.neoforge.common.ToolUseContext;
import net.neoforged.neoforge.common.ToolUseResult;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
import org.moddedmite.fishloader.builtin.highway.game.item.Shearing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityPlayer.class)
abstract class ToolInteraction {
    @WrapOperation(method = "onPlayerRightClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Item;onItemRightClick(Lnet/minecraft/EntityPlayer;FZ)Z"))
    private boolean highway$use(Item item, EntityPlayer player, float partial, boolean ctrl,
                               Operation<Boolean> original, @Local(argsOnly = true) RaycastCollision hit) {
        return org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.run(player, player.getHeldItemStack(), false,
                () -> highway$perform(item, player, partial, ctrl, original, hit));
    }

    @org.spongepowered.asm.mixin.Unique
    private boolean highway$perform(Item item, EntityPlayer player, float partial, boolean ctrl,
                                    Operation<Boolean> original, RaycastCollision hit) {
        if (player.getHeldItemStack() != null) {
            var held = player.getHeldItemStack();
            if ((hit == null || !hit.isBlock()) && EquipmentRules.equip(player, player, held)) return true;
            if (held.has(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS)
                    && !held.has(net.minecraft.core.component.DataComponents.CONSUMABLE)) return player.setHeldItemInUse();
            if (hit != null && hit.isBlock() && !EquipmentRules.mayUseOn(player, held, hit)) {
                if (EquipmentRules.equip(player, player, held)) return true;
                // R196 uses one callback for both block edits and air actions such as drawing a bow.
                if (!(item instanceof ItemBlock || item instanceof ItemBucket)) {
                    var fallback = Placement.useWithoutEdits(player, hit.face_hit, () -> original.call(item,player,partial,ctrl));
                    if (fallback != ToolUseResult.DENY) return fallback == ToolUseResult.SUCCESS;
                }
                player.cancelRightClick();
                return false;
            }
            Boolean bucket = net.neoforged.neoforge.transfer.fluid.FluidUtil.useBucket(player,partial,ctrl);
            if (bucket != null) return bucket;
            if (hit == null || !hit.isBlock()) return original.call(item,player,partial,ctrl);
            if (item instanceof ItemBucket) return original.call(item,player,partial,ctrl);
            var result = ToolUseContext.dispatch(player, hit, partial);
            if (result == ToolUseResult.PASS) {
                result = Placement.use(player.worldObj,player,hit.face_hit,() ->
                        original.call(item,player,partial,ctrl) ? ToolUseResult.SUCCESS : ToolUseResult.PASS);
            }
            switch (result) {
                case SUCCESS -> { return true; }
                case DENY -> { player.cancelRightClick(); return true; }
                case PASS -> { return EquipmentRules.equip(player, player, held); }
            }
        }
        return original.call(item, player, partial, ctrl);
    }

    @WrapOperation(method = "checkForEntityInteraction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityPlayer;canReachEntity(Lnet/minecraft/RaycastCollision;Lnet/minecraft/EnumEntityReachContext;)Z"))
    private boolean highway$reach(EntityPlayer player, RaycastCollision hit, EnumEntityReachContext context,
                                 Operation<Boolean> original) {
        return (player.ridingEntity != hit.getEntityHit() || ((IEntityExtension) player.ridingEntity).canRiderInteract())
                && original.call(player, hit, context);
    }

    @WrapOperation(method = "checkForEntityInteraction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;tryEntityInteraction(Lnet/minecraft/Entity;Lnet/minecraft/EntityPlayer;)Z"))
    private boolean highway$interact(ItemStack stack, Entity target, EntityPlayer player, Operation<Boolean> original) {
        if (net.minecraft.world.item.ItemCooldowns.of(player).isOnCooldown(stack)) return false;
        return org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.run(player, stack, false,
                () -> highway$performInteraction(stack, target, player, original));
    }

    @org.spongepowered.asm.mixin.Unique
    private boolean highway$performInteraction(ItemStack stack, Entity target, EntityPlayer player, Operation<Boolean> original) {
        var result = ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack)
                .onEntityInteract(player, target);
        if (result == ToolUseResult.DENY) player.cancelRightClick();
        if (result != ToolUseResult.PASS) return true;
        if (target instanceof EntityLivingBase living
                && org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules.equip(player, living, stack)) return true;
        Item item = stack.getItem();
        return original.call(stack, target, player) || (!(item instanceof ItemShears)
                && stack.getItem() == item && Shearing.attempt(target, player, stack));
    }

    @WrapOperation(method = "checkForEntityInteraction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Entity;onEntityRightClicked(Lnet/minecraft/EntityPlayer;Lnet/minecraft/ItemStack;)Z"))
    private boolean highway$entityUse(Entity target, EntityPlayer player, ItemStack stack, Operation<Boolean> original) {
        return org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.run(player, stack, false,
                () -> original.call(target, player, stack));
    }
}
