package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import net.minecraft.core.component.DataComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemMonsterPlacer.class)
abstract class EggPayload {
    @Unique private static final ScopedValue<ItemStack> highway$egg = ScopedValue.newInstance();

    @WrapOperation(method = "onItemRightClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemMonsterPlacer;spawnCreature(Lnet/minecraft/World;IDDDZLnet/minecraft/EnumFace;)Lnet/minecraft/Entity;"))
    private Entity highway$spawn(World world, int id, double x, double y, double z, boolean check, EnumFace face,
                                 Operation<Entity> original, @Local(argsOnly = true) EntityPlayer player) {
        return ScopedValue.where(highway$egg, player.getHeldItemStack())
                .call(() -> original.call(world, id, x, y, z, check, face));
    }

    @WrapOperation(method = "spawnCreature", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private static boolean highway$adult(World world, Entity mob, Operation<Boolean> original) {
        highway$configure(mob, highway$egg.isBound() ? highway$egg.get() : null);
        return original.call(world, mob);
    }

    @WrapOperation(method = "tryEntityInteraction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean highway$child(World world, Entity mob, Operation<Boolean> original,
                                  @Local(argsOnly = true) ItemStack stack) {
        highway$configure(mob, stack);
        return original.call(world, mob);
    }

    @Unique private static void highway$configure(Entity mob, ItemStack stack) {
        if (stack == null || !(mob instanceof EntityLiving living)) return;
        var data = stack.get(DataComponents.ENTITY_DATA);
        if (data == null) return;
        var tag = data.copyTag();
        if (tag.hasKey("CustomName")) living.setCustomNameTag(tag.getString("CustomName"));
        org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.applyMobData(living, data);
    }
}
