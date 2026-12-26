package smoke.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Packet51MapChunk.class)
public abstract class MapChunkFixture {
    @Redirect(method = "getMapChunkData", at = @At(value = "FIELD",
            target = "Lnet/minecraft/World;provider:Lnet/minecraft/WorldProvider;"))
    private static WorldProvider provider(World world) { return new WorldProviderSurface(); }

    @Redirect(method = "getMapChunkData", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;hasSkylight()Z"))
    private static boolean sky(World world) { return true; }
}
