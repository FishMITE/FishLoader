package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.AnvilChunkLoader;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ScheduledTickSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(AnvilChunkLoader.class)
public abstract class AnvilTickMixin {
    @Redirect(method = "writeChunkToNBT",
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/NextTickListEntry;blockID:I")),
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"))
    private void highway$writeTick(NBTTagCompound tick, String field, int slot) {
        if (!"i".equals(field)) throw new RegistrySerializationException("Unexpected tick field " + field);
        tick.setString(field, BlockSerialization.name(slot));
    }

    @Redirect(method = "readChunkFromNBT",
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=TileTicks", ordinal = 0)),
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/NBTTagCompound;getTagList(Ljava/lang/String;)Lnet/minecraft/NBTTagList;"))
    private NBTTagList highway$readTicks(NBTTagCompound level, String key) {
        if (!"TileTicks".equals(key)) throw new RegistrySerializationException("Unexpected tick list " + key);
        return ScheduledTickSerialization.read(level);
    }
}
