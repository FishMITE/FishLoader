package smoke.dimensions;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ServerConfigurationManager.class)
public class JoinProbe {
    @Inject(method="readPlayerDataFromFile",at=@At("RETURN"))
    private void join(ServerPlayer player, CallbackInfoReturnable<NBTTagCompound> ci) {
        if (System.getProperty("probe.liveDir")==null) return;
        if (Boolean.getBoolean("probe.reload")) {
            if (ci.getReturnValue()==null || player.dimension!=3) throw new AssertionError("Lost player dimension");
            System.out.println("Restored dimension from player data");
            return;
        }
        if (ci.getReturnValue()!=null) throw new AssertionError("Expected new player");
        player.dimension = 3;
        int x = player.hasUsername("BasinProbe") ? 11 : 8;
        player.setPosition(x+.5,161,8.5);
        org.moddedmite.fishloader.builtin.dimensions.game.Dimensions.layout().server()
                .worldServerForDimension(3).setBlock(x,160,8,Block.brick.blockID,0,2);
    }
}
