package smoke.mixin;

import net.minecraft.Minecraft;
import net.minecraft.StatFileWriter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Run the actual world switch without a stats file, local player or renderer. */
@Mixin(Minecraft.class)
abstract class ClientLevelFixture {
    @Redirect(method="loadWorld(Lnet/minecraft/WorldClient;Ljava/lang/String;)V",
            at=@At(value="INVOKE", target="Lnet/minecraft/StatFileWriter;syncStats()V"))
    private void skipStats(StatFileWriter writer) {}

    @Inject(method="loadWorld(Lnet/minecraft/WorldClient;Ljava/lang/String;)V", cancellable=true,
            at={@At(value="FIELD", target="Lnet/minecraft/Minecraft;renderGlobal:Lnet/minecraft/RenderGlobal;"),
                @At(value="FIELD", target="Lnet/minecraft/Minecraft;saveLoader:Lnet/minecraft/ISaveFormat;")})
    private void skipPlayerSetup(CallbackInfo ci) { ci.cancel(); }
}
