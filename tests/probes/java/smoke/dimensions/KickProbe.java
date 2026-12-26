package smoke.dimensions;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(NetClientHandler.class)
public class KickProbe {
    @Inject(method="handleKickDisconnect",at=@At("RETURN"))
    private void rejected(Packet255KickDisconnect packet, CallbackInfo ci) {
        if (packet.reason.contains("Missing dimension 3")) {
            System.out.println("Refusal verified");
            Minecraft.getMinecraft().shutdown();
        }
    }
}
