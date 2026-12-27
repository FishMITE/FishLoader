package smoke.mixin;

import net.minecraft.TileEntityBeacon;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TileEntityBeacon.class)
abstract class BeaconWorldFixture {
    @Redirect(method = "updateState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;canBlockSeeTheSky(III)Z"))
    private boolean sky(World world, int x, int y, int z) { return true; }

    @Redirect(method = "updateState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;getBlockId(III)I"))
    private int base(World world, int x, int y, int z) { return smoke.MiteMapChecks.base; }
}
