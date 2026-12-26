package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Packet20NamedEntitySpawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Packet20NamedEntitySpawn.class)
public abstract class PlayerSpawnSizeMixin {
    @ModifyConstant(method = "getPacketSize", constant = @Constant(intValue = 16), require = 1)
    private int highway$wideField(int original) {
        return 18;
    }
}
