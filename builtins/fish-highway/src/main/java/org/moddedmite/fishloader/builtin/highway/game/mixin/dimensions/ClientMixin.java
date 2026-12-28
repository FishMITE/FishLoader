package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData.ClientColumns;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionLogin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(NetClientHandler.class)
public abstract class ClientMixin implements DimensionLogin.Access, WorldgenChunkData.Listener {
    @Shadow private WorldClient worldClient;

    @Unique private final ClientColumns highway$columns = new ClientColumns();

    @Override public void highway$clearColumns() { highway$columns.clear(); }

    @Override public WorldgenChunkData.Cache highway$cache(World world) {
        if (worldClient!=world) throw new IllegalStateException("Stale chunk publication");
        return highway$columns.bind((WorldgenChunkData.Cache)world.getChunkProvider());
    }

    @Unique private DimensionLogin dimensions$table;
    @Override public DimensionLogin dimensions$table() { return dimensions$table; }

    @Inject(method="handleLogin",at=@At("HEAD"),cancellable=true)
    private void dimensions$login(Packet1Login packet, CallbackInfo ci) {
        var network = ((NetClientHandler)(Object)this).getNetManager();
        try {
            var layout = PayloadSession.of(network).worldgenLayout();
            if (layout!=null && !layout.dimensions().isEmpty()
                    && org.moddedmite.fishloader.api.Loader.getInstance().getModContainer("fish_client_performance").isPresent()
                    && org.moddedmite.fishloader.builtin.highway.game.client.renderer.RenderSections.fixedRayGrid(
                            System.getProperty("fish.renderer","opengl"),System.getProperty("fish.rt.mode","off")))
                throw new IllegalStateException("Extended terrain requires fish.rt.mode=off (16-section ray grid)");
            dimensions$table = ((DimensionLogin.Access)packet).dimensions$table().bind(layout);
        } catch (IllegalStateException ex) {
            network.networkShutdown("disconnect.genericReason",ex.getMessage());
            ci.cancel();
        }
    }

    @Inject(method={"handleMapChunk","handleMapChunks","handleTileEntityData","handleUpdateSign"},
            at=@At("HEAD"),cancellable=true,require=4)
    private void highway$legacyColumns(CallbackInfo ci) {
        if (worldClient!=null && worldClient.provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider)
            ci.cancel();
    }

    @Inject(method={"handleRespawn","cleanup","disconnect","handleErrorMessage","handleKickDisconnect"},at=@At("HEAD"),require=5)
    private void highway$retire(CallbackInfo ci) {
        highway$clearColumns();
        var network = ((NetClientHandler)(Object)this).getNetManager();
        if (network!=null) PayloadSession.of(network).retireColumns();
    }

    @Inject(method="cleanup",at=@At("HEAD"))
    private void dimensions$clear(CallbackInfo ci) { dimensions$table = null; }
}
