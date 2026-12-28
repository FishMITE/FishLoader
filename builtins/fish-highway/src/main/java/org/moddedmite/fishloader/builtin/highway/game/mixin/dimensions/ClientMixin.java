package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionLogin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(NetClientHandler.class)
public abstract class ClientMixin implements DimensionLogin.Access {
    @Unique private DimensionLogin dimensions$table;
    @Override public DimensionLogin dimensions$table() { return dimensions$table; }

    @Inject(method="handleLogin",at=@At("HEAD"))
    private void dimensions$login(Packet1Login packet, CallbackInfo ci) {
        dimensions$table = ((DimensionLogin.Access)packet).dimensions$table();
    }

    @Inject(method="cleanup",at=@At("HEAD"))
    private void dimensions$clear(CallbackInfo ci) { dimensions$table = null; }
}
