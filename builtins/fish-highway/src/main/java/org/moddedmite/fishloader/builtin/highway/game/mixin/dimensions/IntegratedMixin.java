package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.io.IOException;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(IntegratedServer.class)
public abstract class IntegratedMixin {
    @Inject(method="loadAllWorlds", at=@At("RETURN"))
    private void highway$privateSettings(CallbackInfo ci) {
        var server = (IntegratedServer)(Object)this;
        org.moddedmite.fishloader.config.ConfigAccess.localWorld(() -> !server.getPublic());
    }

    @Inject(method="tick", at=@At("HEAD"))
    private void highway$saveSettings(CallbackInfo ci) {
        // The integrated server skips MinecraftServer.tick while the menu pauses the world.
        org.moddedmite.fishloader.config.ConfigAccess.tick(true);
    }

    @ModifyVariable(method="loadAllWorlds",at=@At("STORE"),ordinal=0)
    private ISaveHandler dimensions$open(ISaveHandler storage) throws IOException {
        Dimensions.open((MinecraftServer)(Object)this,storage);
        return storage;
    }

    @Inject(method="loadAllWorlds",at=@At(value="INVOKE",
            target="Lnet/minecraft/WorldServer;addWorldAccess(Lnet/minecraft/IWorldAccess;)V"),require=1)
    private void dimensions$bind(CallbackInfo ci) throws IOException {
        Dimensions.bind((net.minecraft.server.MinecraftServer)(Object)this);
    }
}
