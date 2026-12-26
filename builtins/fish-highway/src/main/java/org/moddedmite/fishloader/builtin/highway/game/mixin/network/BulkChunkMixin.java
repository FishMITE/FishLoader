package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Chunk;
import net.minecraft.Packet56MapChunks;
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

@Mixin(Packet56MapChunks.class)
public abstract class BulkChunkMixin implements ChunkPalettes.Carrier {
    @Shadow public int[] field_73590_a;
    @Unique private ChunkPalettes[] highway$sections;

    @Override public ChunkPalettes highway$palettes(int index) {
        return highway$sections[index];
    }

    @Inject(method = "<init>(Ljava/util/List;)V", at = @At("RETURN"))
    private void highway$capture(java.util.List<?> chunks, CallbackInfo ci) {
        highway$sections = new ChunkPalettes[field_73590_a.length];
        for (int i = 0; i < highway$sections.length; i++) {
            highway$sections[i] = ChunkPalettes.capture((Chunk) chunks.get(i), field_73590_a[i]);
        }
    }

    @Inject(method = "writePacketData", at = @At("RETURN"))
    private void highway$write(DataOutput output, CallbackInfo ci) throws IOException {
        for (var sections : highway$sections) sections.write(output);
    }

    @Inject(method = "readPacketData", at = @At("RETURN"))
    private void highway$read(DataInput input, CallbackInfo ci) throws IOException {
        highway$sections = new ChunkPalettes[field_73590_a.length];
        for (int i = 0; i < highway$sections.length; i++) {
            highway$sections[i] = ChunkPalettes.read(input, field_73590_a[i]);
        }
    }

    @Inject(method = "getPacketSize", at = @At("RETURN"), cancellable = true)
    private void highway$size(CallbackInfoReturnable<Integer> result) {
        int bytes = result.getReturnValue() + 1; // R196 omits the skylight flag.
        if (highway$sections != null) for (var sections : highway$sections) bytes += sections.size();
        result.setReturnValue(bytes);
    }
}
