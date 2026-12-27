package smoke.mixin;

import java.util.Random;
import net.minecraft.TileEntityChest;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TileEntityChest.class)
abstract class WormWorldFixture {
    @Redirect(method = {"getIndexOfRandomWormFood", "checkForWormComposting"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/World;rand:Ljava/util/Random;"), require = 2)
    private Random random(World world) {
        return smoke.MiteMapChecks.RANDOM;
    }
}
