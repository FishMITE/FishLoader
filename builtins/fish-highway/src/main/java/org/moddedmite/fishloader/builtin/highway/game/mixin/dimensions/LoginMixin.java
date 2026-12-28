package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.io.*;
import net.minecraft.Packet1Login;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionLogin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Packet1Login.class)
public abstract class LoginMixin implements DimensionLogin.Access {
    @Unique private DimensionLogin dimensions$table;

    @Override public DimensionLogin dimensions$table() {
        if (dimensions$table == null) dimensions$table = DimensionLogin.snapshot();
        return dimensions$table;
    }

    @Inject(method="writePacketData",at=@At("RETURN"))
    private void dimensions$write(DataOutput out, CallbackInfo ci) throws IOException {
        dimensions$table().write(out);
    }

    @Inject(method="readPacketData",at=@At("RETURN"))
    private void dimensions$read(DataInput in, CallbackInfo ci) throws IOException {
        dimensions$table = DimensionLogin.read(in);
    }

    @Inject(method="getPacketSize",at=@At("RETURN"),cancellable=true)
    private void dimensions$size(CallbackInfoReturnable<Integer> ci) {
        ci.setReturnValue(ci.getReturnValue()+dimensions$table().size());
    }
}
