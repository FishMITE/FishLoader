package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Block;
import net.minecraft.BlockBreakInfo;
import net.minecraft.Entity;
import net.minecraft.EnumFace;
import net.minecraft.SignalData;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Block.class)
public abstract class BlockEffectsMixin {
    // Two 12-bit block IDs, each followed by its own 4-bit metadata.
    @Redirect(method = "tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/SignalData;setInteger(I)Lnet/minecraft/SignalData;"))
    private SignalData highway$destroyEffect(SignalData data, int packed, World world, int x, int y, int z,
            EnumFace face, int metadata, Entity placer, boolean check, boolean drop, boolean test,
            @Local Block original, @Local BlockBreakInfo info) {
        int placed = ((Block) (Object) this).blockID;
        return data.setInteger(original.blockID | info.getMetadata() << 12 | placed << 16 | metadata << 28);
    }
}
