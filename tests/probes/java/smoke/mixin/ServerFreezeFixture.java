package smoke.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smoke.HighwayProbe;

@Mixin(value = MinecraftServer.class, priority = 900)
public class ServerFreezeFixture {
    @Inject(method = "main", at = @At(value = "INVOKE", target = "Ljava/awt/GraphicsEnvironment;isHeadless()Z"))
    private static void stopAfterFreeze(CallbackInfo ci) {
        throw new HighwayProbe.StartupBoundary();
    }
}
