package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.ServerPlayer;
import net.minecraft.server.permissions.PermissionResolver;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.PermissionSetSupplier;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerPermissionsMixin implements PermissionSetSupplier {
    @Override
    public PermissionSet permissions() {
        return PermissionResolver.resolve((ServerPlayer) (Object) this);
    }
}
