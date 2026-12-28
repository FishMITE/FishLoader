package smoke.mixin;

import net.minecraft.Chunk;
import net.minecraft.World;
import net.minecraft.WorldProvider;
import net.minecraft.WorldProviderSurface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Construct ChunkProviderServer's empty fallback in a headless test with no World. */
@Mixin(Chunk.class)
public class EmptyChunkFixture {
    @Redirect(method = "fillChunk", at = @At(value = "FIELD",
            target = "Lnet/minecraft/World;provider:Lnet/minecraft/WorldProvider;"))
    private WorldProvider provider(World world) { return new WorldProviderSurface(); }

    @Redirect(method = "<init>(Lnet/minecraft/World;II)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;isChunkWithinBlockDomain(II)Z"))
    private boolean inBounds(World world, int x, int z) {
        return true;
    }

    @Redirect(method = "<init>(Lnet/minecraft/World;II)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;hasSkylight()Z"))
    private boolean hasSky(World world) {
        return true;
    }
}
