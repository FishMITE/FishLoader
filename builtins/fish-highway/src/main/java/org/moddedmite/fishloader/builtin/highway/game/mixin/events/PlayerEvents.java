package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.TabNames;
import org.moddedmite.fishloader.builtin.highway.game.events.PlayerFiles;
import org.moddedmite.fishloader.builtin.highway.game.events.JoinAdmission;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ServerConfigurationManager.class)
public abstract class PlayerEvents {
    @Unique private final TabNames highway$names = new TabNames();

    @Inject(method = "sendPlayerInfoToAllPlayers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ServerConfigurationManager;sendPacketToAllPlayers(Lnet/minecraft/Packet;)V",
            shift = At.Shift.AFTER))
    private void highway$refresh(boolean force, CallbackInfo ci, @Local ServerPlayer player) {
        highway$names.refresh(player);
    }

    @WrapMethod(method="initializeConnectionToPlayer")
    private void fish$connect(INetworkManager connection, ServerPlayer player, Operation<Void> original) {
        ScopedValue.where(JoinAdmission.CURRENT, new JoinAdmission()).run(() -> original.call(connection, player));
    }

    // Saved dimension recovery and world assignment have finished. No login packets have been sent.
    @Inject(method="initializeConnectionToPlayer", at=@At(value="INVOKE", shift=At.Shift.AFTER,
            target="Lnet/minecraft/ItemInWorldManager;setWorld(Lnet/minecraft/WorldServer;)V"), cancellable=true)
    private void fish$admit(INetworkManager connection, ServerPlayer player, CallbackInfo ci) {
        if (JoinAdmission.CURRENT.get().admit(player, player.worldObj)) return;
        connection.addToSendQueue(new Packet255KickDisconnect("World join cancelled", false));
        connection.serverShutdown();
        ci.cancel();
    }

    @WrapMethod(method="playerLoggedIn")
    private void fish$register(ServerPlayer player, Operation<Void> original) {
        if (JoinAdmission.approved(player, player.worldObj)) {
            original.call(player);
            return;
        }
        var admission = new JoinAdmission();
        if (admission.admit(player, player.worldObj))
            ScopedValue.where(JoinAdmission.CURRENT, admission).run(() -> original.call(player));
    }

    // R196 normally removes the old player before constructing its replacement.
    @WrapMethod(method="respawnPlayer")
    private ServerPlayer fish$prepare(ServerPlayer old, int id, boolean keep, Operation<ServerPlayer> original) {
        return ScopedValue.where(JoinAdmission.CURRENT, new JoinAdmission()).call(() -> original.call(old, id, keep));
    }

    @Inject(method="respawnPlayer", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/ServerPlayer;getServerForPlayer()Lnet/minecraft/WorldServer;"), cancellable=true)
    private void fish$candidate(ServerPlayer old, int id, boolean keep, CallbackInfoReturnable<ServerPlayer> ci) {
        var server = old.mcServer;
        var level = server.worldServerForDimension(id);
        var manager = server.isDemo() ? new DemoWorldManager(level) : new ItemInWorldManager(level);
        var next = new ServerPlayer(server, level, old.getCommandSenderName(), manager);
        next.entityId = old.entityId;
        next.playerNetServerHandler = old.playerNetServerHandler;
        if (!JoinAdmission.CURRENT.get().admit(next, level)) ci.setReturnValue(old);
    }

    @Redirect(method="respawnPlayer", at=@At(value="NEW", target="net/minecraft/ServerPlayer"))
    private ServerPlayer fish$reuse(MinecraftServer server, World level, String name, ItemInWorldManager manager) {
        return JoinAdmission.CURRENT.get().replacement();
    }

    @Inject(method="playerLoggedIn", at=@At("RETURN"))
    private void fish$login(ServerPlayer player, CallbackInfo ci) {
        EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
        highway$names.login(player);
    }

    @Inject(method="playerLoggedOut", at=@At("HEAD"))
    private void fish$logout(ServerPlayer player, CallbackInfo ci) {
        EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
        highway$names.set(player.getCommandSenderName(), null);
    }

    @Inject(method="respawnPlayer", at=@At("RETURN"))
    private void fish$respawn(ServerPlayer old, int id, boolean keep, CallbackInfoReturnable<ServerPlayer> ci) {
        ServerPlayer player = ci.getReturnValue();
        if (player == null || player == old) return;
        EVENT_BUS.post(new PlayerEvent.Clone(player, old, !keep));
        EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, keep));
    }

    @WrapMethod(method="transferPlayerToDimension")
    private void fish$travel(ServerPlayer player, int id, Operation<Void> original) {
        int from = player.dimension;
        JoinAdmission.travel(player, id, () -> original.call(player, id));
        if (from != player.dimension)
            EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, from, player.dimension));
    }

    @Shadow private IPlayerFileData playerNBTManagerObj;

    // Integrated server owners can load directly from level.dat without visiting SaveHandler.readPlayerData.
    @Inject(method = "readPlayerDataFromFile", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ServerPlayer;readFromNBT(Lnet/minecraft/NBTTagCompound;)V", shift = At.Shift.AFTER))
    private void highway$owner(ServerPlayer player, CallbackInfoReturnable<NBTTagCompound> ci) {
        if (playerNBTManagerObj instanceof PlayerFiles files) files.highway$loaded(player);
    }
}
