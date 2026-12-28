package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.NBTTagCompound;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.serialization.EntityTypeSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Locale;

@Mixin(EntityList.class)
public abstract class EntityListFactoryMixin {
    @Inject(method = "createEntityByID", at = @At("HEAD"), cancellable = true)
    private static void highway$create(int id, World world, CallbackInfoReturnable<Entity> ci) {
        var type = EntityBindings.factory(EntityList.getClassFromID(id));
        if (type != null) ci.setReturnValue(type.create(world));
    }

    @Inject(method = "createEntityByName", at = @At("HEAD"), cancellable = true)
    private static void highway$create(String name, World world, CallbackInfoReturnable<Entity> ci) {
        var type = EntityBindings.factory(EntityListAccessor.names().get(name));
        if (type != null) ci.setReturnValue(type.create(world));
    }

    @Inject(method = "getEntityInstanceByNameCaseInsensitive", at = @At("HEAD"), cancellable = true)
    private static void highway$lookup(String name, World world, CallbackInfoReturnable<Entity> ci) {
        if (name != null) highway$create(name.toLowerCase(Locale.ROOT), world, ci);
    }

    @Inject(method = "createEntityFromNBT", at = @At("HEAD"), cancellable = true)
    private static void highway$load(NBTTagCompound tag, World world, CallbackInfoReturnable<Entity> ci) {
        ci.setReturnValue(EntityTypeSerialization.load(tag, world));
    }
}
