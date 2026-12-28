package smoke.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Packet56MapChunks.class)
public abstract class MapBulkFixture {
    @Redirect(method = "<init>(Ljava/util/List;)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/World;provider:Lnet/minecraft/WorldProvider;"))
    private WorldProvider provider(World world) { return new WorldProviderSurface(); }
}
