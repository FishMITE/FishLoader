package smoke.mixin;

import net.minecraft.EntityTracker;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.WorldServer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** Run the actual tracking dispatch and entry constructor with an empty server view. */
@Mixin(EntityTracker.class)
public abstract class TrackerWorldFixture {
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/WorldServer;getMinecraftServer()Lnet/minecraft/server/MinecraftServer;"))
    private MinecraftServer server(WorldServer world) { return null; }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;getConfigurationManager()Lnet/minecraft/ServerConfigurationManager;"))
    private ServerConfigurationManager manager(MinecraftServer server) { return null; }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ServerConfigurationManager;getEntityViewDistance()I"))
    private int viewDistance(ServerConfigurationManager manager) { return 96; }

    @Redirect(method = "addEntityToTracker(Lnet/minecraft/Entity;IIZ)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/WorldServer;playerEntities:Ljava/util/List;"))
    private List<?> players(WorldServer world) { return List.of(); }
}
