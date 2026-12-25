package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.ComponentVillageField;
import net.minecraft.ComponentVillageField2;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ComponentVillageField.class, ComponentVillageField2.class})
public abstract class VillageFieldMixin {
    // Only the crop fields in the two concrete pieces are block IDs. The superclass owns HPos and VCount.
    @Redirect(method = "func_143012_a", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"), require = 2, allow = 4)
    private void highway$writeCrop(NBTTagCompound tag, String key, int slot) {
        switch (key) {
            case "CA", "CB", "CC", "CD" -> tag.setString(key, BlockSerialization.name(slot));
            default -> tag.setInteger(key, slot);
        }
    }

    @Redirect(method = "func_143011_b", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;getInteger(Ljava/lang/String;)I"), require = 2, allow = 4)
    private int highway$readCrop(NBTTagCompound tag, String key) {
        return switch (key) {
            case "CA", "CB", "CC", "CD" -> BlockSerialization.readId(tag, key);
            default -> tag.getInteger(key);
        };
    }
}
