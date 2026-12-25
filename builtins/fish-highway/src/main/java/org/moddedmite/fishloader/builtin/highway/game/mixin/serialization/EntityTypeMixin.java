package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.Entity;
import org.moddedmite.fishloader.builtin.highway.game.serialization.EntityTypeSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Entity.class)
public abstract class EntityTypeMixin {
    @ModifyArg(method = {"writeToNBTOptional", "writeMountToNBT"}, index = 1, require = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/NBTTagCompound;setString(Ljava/lang/String;Ljava/lang/String;)V"))
    private String highway$saveType(String original) {
        return EntityTypeSerialization.name((Entity) (Object) this);
    }
}
