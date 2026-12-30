package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Entity.class, TileEntity.class})
abstract class WorldComponentsMixin implements WorldComponents.Carrier {
    @Unique private WorldComponents highway$values;

    @Override public WorldComponents highway$existingComponents() { return highway$values; }

    @Override public WorldComponents highway$worldComponents() {
        if (highway$values == null) highway$values = new WorldComponents(this);
        return highway$values;
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void highway$saveComponents(NBTTagCompound tag, CallbackInfo ci) {
        if (highway$values != null) highway$values.save(tag);
        else tag.removeTag("HighwayComponents");
    }

    @Inject(method = "readFromNBT", at = @At("RETURN"))
    private void highway$loadComponents(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey("HighwayComponents")) highway$worldComponents().load(tag);
        else if (highway$values != null) {
            Object owner = this;
            var level = owner instanceof Entity e ? e.worldObj : ((TileEntity)owner).getWorldObj();
            if (level == null || !level.isRemote) highway$values.load(tag);
        }
    }
}
