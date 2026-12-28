package smoke.mixin;

import net.minecraft.AnvilSaveConverter;
import net.minecraft.GuiErrorScreen;
import net.minecraft.GuiScreen;
import net.minecraft.ISaveFormat;
import net.minecraft.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smoke.HighwayProbe;

@Mixin(value = Minecraft.class, priority = 900)
public class ClientFreezeFixture {
    @Shadow private ISaveFormat saveLoader;
    @Unique private boolean probe$errorScreen;

    @Inject(method = "loadWorld(Lnet/minecraft/WorldClient;)V", at = @At("HEAD"), cancellable = true)
    private void skipRenderer(CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "displayGuiScreen", at = @At("HEAD"), cancellable = true)
    private void recordError(GuiScreen screen, CallbackInfo ci) {
        if (!(screen instanceof GuiErrorScreen)) throw new AssertionError("Expected world error screen");
        probe$errorScreen = true;
        ci.cancel();
    }

    @Inject(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/Minecraft;hit_list:[Ljava/lang/String;", ordinal = 0))
    private void stopAfterFreeze(CallbackInfo ci) {
        saveLoader = new AnvilSaveConverter(new java.io.File("saves"));
        ((Minecraft) (Object) this).launchIntegratedServer("interrupted", "test", null);
        if (!probe$errorScreen) throw new AssertionError("Client did not show the rejected world");
        throw new HighwayProbe.StartupBoundary();
    }
}
