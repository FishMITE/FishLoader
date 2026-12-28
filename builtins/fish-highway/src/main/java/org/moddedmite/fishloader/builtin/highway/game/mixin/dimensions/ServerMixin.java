package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.io.IOException;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(MinecraftServer.class)
public abstract class ServerMixin {
    @Inject(method="tick",at=@At("HEAD"))
    private void dimensions$prefetch(CallbackInfo ci) {
        Dimensions.tick((MinecraftServer)(Object)this);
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

    @Inject(method="getWorldDimensionIdFromIndex",at=@At("HEAD"),cancellable=true)
    private static void dimensions$id(int index, CallbackInfoReturnable<Integer> ci) {
        var layout = Dimensions.layout();
        if (layout != null && index >= 4) ci.setReturnValue(layout.ids().get(index-4));
    }

    @Inject(method="getWorldIndexForDimensionId",at=@At("HEAD"),cancellable=true)
    private static void dimensions$index(int id, CallbackInfoReturnable<Integer> ci) {
        var layout = Dimensions.layout();
        if (layout == null || id >= -2 && id <= 1) return;
        int slot = layout.ids().indexOf(id);
        if (slot < 0) throw new IllegalArgumentException("Unknown dimension "+id);
        ci.setReturnValue(slot+4);
    }

    // R196 can call stopServer again from the shutdown hook after the dimension layout is gone.
    @org.spongepowered.asm.mixin.Unique private volatile boolean dimensions$closed;

    // Failed startup can leave null slots. R196 flushes every entry without a null check.
    @Inject(method="stopServer",at=@At("HEAD"),cancellable=true)
    private void dimensions$abort(CallbackInfo ci) {
        if (dimensions$closed) {
            ci.cancel();
            return;
        }
        var server = (MinecraftServer)(Object)this;
        var layout = Dimensions.starting(server);
        if (layout == null || layout.server() != server) return;
        for (var world : server.worldServers) {
            if (world != null) continue;
            try {
                layout.storage().flush();
            } finally {
                server.worldServers = new WorldServer[0];
                server.timeOfLastDimensionTick = new long[0][100];
                Dimensions.close(server);
            }
            break;
        }
    }

    // Also release the writer and cached readers if the host's final save throws.
    @WrapMethod(method="stopServer")
    private void dimensions$close(Operation<Void> original) {
        var server = (MinecraftServer)(Object)this;
        var layout = Dimensions.starting(server);
        if (layout==null || layout.server()!=server) {
            original.call();
            return;
        }
        try {
            original.call();
        } finally {
            dimensions$closed = true;
            Dimensions.close(server);
        }
    }
}
