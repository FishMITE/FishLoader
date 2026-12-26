package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Chunk;
import net.minecraft.Packet51MapChunk;
import org.moddedmite.fishloader.builtin.highway.game.network.ChunkPalettes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

@Mixin(Packet51MapChunk.class)
public abstract class SingleChunkMixin implements ChunkPalettes.Carrier {
    @Shadow public int yChMin;
    @Unique private ChunkPalettes highway$sections;

    @Override public ChunkPalettes highway$palettes(int index) {
        if (index != 0) throw new IndexOutOfBoundsException(index);
        return highway$sections;
    }

    @Inject(method = "<init>(Lnet/minecraft/Chunk;ZI)V", at = @At("RETURN"))
    private void highway$capture(Chunk chunk, boolean full, int requested, CallbackInfo ci) {
        highway$sections = ChunkPalettes.capture(chunk, yChMin);
    }

    @Inject(method = "writePacketData", at = @At("RETURN"))
    private void highway$write(DataOutput output, CallbackInfo ci) throws IOException {
        highway$sections.write(output);
    }

    @Inject(method = "readPacketData", at = @At("RETURN"))
    private void highway$read(DataInput input, CallbackInfo ci) throws IOException {
        highway$sections = ChunkPalettes.read(input, yChMin);
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> result) {
        if (highway$sections != null) result.setReturnValue(result.getReturnValue() + highway$sections.size());
    }
}
