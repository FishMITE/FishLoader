package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork;
import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import net.minecraft.*;
import net.minecraft.network.protocol.PacketFlow;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.moddedmite.fishloader.builtin.highway.game.client.attachment.ClientAttachmentFile;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs;
import net.neoforged.neoforge.attachment.SessionData;
import org.moddedmite.fishloader.builtin.highway.game.reload.DataMapSync;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import org.spongepowered.asm.mixin.Unique;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.moddedmite.fishloader.builtin.highway.game.network.ChunkPalettes;
import org.moddedmite.fishloader.builtin.highway.game.network.MapItemSlot;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(NetClientHandler.class)
public abstract class ClientMappingMixin implements AdvancementSync.Connection, SessionData.Provider {
    // A server update is authoritative even when the new amplifier or duration is smaller.
    @Redirect(method = "handleEntityEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityLivingBase;addPotionEffect(Lnet/minecraft/PotionEffect;)V"))
    private void highway$effect(EntityLivingBase living, PotionEffect ignored, Packet41EntityEffect packet) {
        var update = ((net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket.Access)packet).highway$update();
        var instance = update.instance();
        ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)living).forceAddEffect(instance, null);
        if (!update.shouldBlend()) instance.skipBlending();
    }

    @ModifyArg(method = "handleRemoveEntityEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityLivingBase;removePotionEffectClient(I)V"), index = 0)
    private int highway$removeEffect(int slot) { return slot & 255; }

    @Unique private final ClientAttachmentFile highway$session = new ClientAttachmentFile();
    public SessionData getSessionData() { return highway$session.get(); }

    @Inject(method = "<init>(Lnet/minecraft/Minecraft;Ljava/lang/String;I)V", at = @At("RETURN"))
    private void highway$remote(Minecraft mc, String host, int port, CallbackInfo ci) {
        highway$session.bind(mc.mcDataDir.toPath(), "server/" + host + ":" + port);
    }

    @Inject(method = "<init>(Lnet/minecraft/Minecraft;Ljava/lang/String;ILnet/minecraft/GuiScreen;)V", at = @At("RETURN"))
    private void highway$remoteScreen(Minecraft mc, String host, int port, GuiScreen screen, CallbackInfo ci) {
        highway$session.bind(mc.mcDataDir.toPath(), "server/" + host + ":" + port);
    }

    @Inject(method = "<init>(Lnet/minecraft/Minecraft;Lnet/minecraft/IntegratedServer;)V", at = @At("RETURN"))
    private void highway$local(Minecraft mc, IntegratedServer server, CallbackInfo ci) {
        highway$session.bind(mc.mcDataDir.toPath(), "world/" + server.getFolderName());
    }

    @Unique private final DataMapSync highway$maps = new DataMapSync(ClientCreativeTabs::tagsUpdated);

    @Inject(method = {"cleanup", "disconnect", "handleErrorMessage", "handleKickDisconnect"}, at = @At("HEAD"))
    private void highway$restore(CallbackInfo ci) { highway$session.close(); highway$maps.close(); }

    @Unique private final AdvancementSync highway$advancements = new AdvancementSync();
    public AdvancementSync highway$advancements() { return highway$advancements; }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void highway$progress(Packet250CustomPayload packet, CallbackInfo ci) {
        if (ReloadSync.LOCAL_TAGS.equals(packet.channel)) {
            if (((NetClientHandler)(Object)this).getNetManager() instanceof MemoryConnection)
                highway$maps.integratedTags();
            ci.cancel();
            return;
        }
        if (PayloadSession.CHANNEL.equals(packet.channel)) {
            var network = ((NetClientHandler)(Object)this).getNetManager();
            PayloadSession.of(network).receive(packet.data, PacketFlow.CLIENTBOUND, Minecraft.getMinecraft().thePlayer,
                    reason -> network.networkShutdown("disconnect.genericReason", reason), (NetClientHandler)(Object)this);
            ci.cancel();
            return;
        }
        if (AttachmentNetwork.CHANNEL.equals(packet.channel)) {
            AttachmentNetwork.receive(worldClient, Minecraft.getMinecraft().thePlayer, packet.data);
            ci.cancel();
            return;
        }
        if (ReloadSync.DATA.equals(packet.channel) || ReloadSync.PROGRESS.equals(packet.channel)) {
            ci.cancel();
            var network = ((NetClientHandler)(Object)this).getNetManager();
            try { highway$maps.receiveVersion(network, packet, highway$advancements); }
            catch (Exception error) { network.networkShutdown("disconnect.genericReason", "Server data: " + error.getMessage()); }
            return;
        }
        if (highway$maps.versioned() && "fish:advancements".equals(packet.channel)) {
            ci.cancel();
            return;
        }
        if (highway$advancements.receive(packet)) ci.cancel();
    }

    @Inject(method = "handleLogin", at = @At("HEAD"), cancellable = true)
    private void highway$play(Packet1Login login, CallbackInfo ci) {
        var network = ((NetClientHandler)(Object)this).getNetManager();
        try {
            PayloadSession.of(network).activate();
            net.neoforged.fml.config.ModConfig.joinedRemoteWorld();
        } catch (IllegalStateException | IllegalArgumentException ex) {
            network.networkShutdown("disconnect.genericReason", ex.getMessage());
            ci.cancel();
        }
    }

    @Shadow private WorldClient worldClient;

    @Redirect(method = "handleMapData", at = @At(value = "FIELD", target = "Lnet/minecraft/Packet131MapData;itemID:S"))
    private short highway$mapType(Packet131MapData packet) {
        int slot = ((MapItemSlot) packet).highway$mapItem();
        // R196 only uses this field for its comparison with the fixed vanilla map slot.
        return Item.getItem(slot) instanceof ItemMap ? (short) Item.map.itemID : -1;
    }

    @Redirect(method = "handleMapChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Chunk;fillChunk([BIIZ)V"))
    private void highway$chunk(Chunk chunk, byte[] bytes, int mask, int extra, boolean full, Packet51MapChunk packet) {
        ((ChunkPalettes.Carrier) packet).highway$palettes(0).fill(chunk, bytes, mask, extra, full);
    }

    @Redirect(method = "handleMapChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Chunk;fillChunk([BIIZ)V"))
    private void highway$chunks(Chunk chunk, byte[] bytes, int mask, int extra, boolean full, Packet56MapChunks packet,
                                @Local(index = 2) int index) {
        ((ChunkPalettes.Carrier) packet).highway$palettes(index).fill(chunk, bytes, mask, extra, full);
    }

    @Inject(method = "handleMultiBlockChange(Lnet/minecraft/Packet97MultiBlockChange;)V",
            at = @At("HEAD"), cancellable = true)
    private void highway$changes(Packet97MultiBlockChange packet, CallbackInfo ci) {
        if (org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.layout(worldClient)!=null) {
            ci.cancel();
            return;
        }
        StateChanges.decode(packet.getBytes(), packet.num_blocks, packet.chunk_x, packet.chunk_z,
                (x, y, z, state) -> {
                    highway$apply(x, y, z, state);
                    if (worldClient.hasSkylight()) {
                        worldClient.getChunkFromBlockCoords(x, z).addPendingSkylightUpdate(x, y, z);
                    }
                });
        ci.cancel();
    }

    @Inject(method = "handleMultiBlockChange(Lnet/minecraft/Packet52MultiBlockChange;)V",
            at = @At("HEAD"), cancellable = true)
    private void highway$packedChanges(Packet52MultiBlockChange packet, CallbackInfo ci) {
        if (org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.layout(worldClient)!=null) {
            ci.cancel();
            return;
        }
        ci.cancel();
        StateChanges.decode(packet.metadataArray, packet.size, packet.xPosition, packet.zPosition, this::highway$apply);
    }

    @Inject(method = "handleBlockChange", at = @At("HEAD"), cancellable = true)
    private void highway$single(Packet53BlockChange packet, CallbackInfo ci) {
        if (org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.layout(worldClient)!=null) {
            ci.cancel();
            return;
        }
        highway$apply(packet.xPosition, packet.yPosition, packet.zPosition, ((StateChanges.Single) packet).highway$state());
        ci.cancel();
    }

    @Unique private void highway$apply(int x, int y, int z, BlockState state) {
        int id = state.isAir() ? 0 : state.getBlock().blockID;
        StateWrite.apply(worldClient, new BlockPos(x, y, z), state,
                () -> worldClient.setBlockAndMetadataAndInvalidate(x, y, z, id, state.getMetadata()));
    }

    // Signal payloads are polymorphic. Translate only the typed consumers, never arbitrary shorts or ints.
    @ModifyArg(method = {"handleSimpleSignal", "handleEntityFX"}, index = 0, require = 4, allow = 4,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Item;getItem(I)Lnet/minecraft/Item;"))
    private int highway$signalItem(int slot) {
        return slot <= 0 ? slot : RegistryConnection.ids().item(slot);
    }

    @ModifyArg(method = "handleSimpleSignal", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/StatList;getStat(I)Lnet/minecraft/StatBase;"))
    private int highway$achievement(int stat) {
        return RegistryConnection.ids().stat(stat);
    }

    @Redirect(method = "handleBlockFX", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EffectRenderer;addBlockDestroyEffectsForReplace(IIIIIII)V"))
    private void highway$destroyEffect(EffectRenderer renderer, int x, int y, int z,
            int oldBlock, int oldMeta, int newBlock, int newMeta, Packet85SimpleSignal packet) {
        var ids = RegistryConnection.ids();
        int packed = packet.getInteger();
        int metadata = packet.getByte() & 255;
        int upper = packet.getShort() & 65535;
        renderer.addBlockDestroyEffectsForReplace(x, y, z, ids.block((packed & 65535) | (upper & 127) << 16),
                metadata & 15, ids.block((packed >>> 16) | (upper >>> 7) << 16), metadata >>> 4);
    }

    @ModifyArg(method = "handleEntityMetadata", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/DataWatcher;updateWatchedObjectsFromList(Ljava/util/List;)V"))
    private List<?> highway$metadata(List<?> entries, @Local(index = 2) Entity entity) {
        return RegistryConnection.ids().metadata(entity, entries);
    }

    @ModifyArg(method = "handleMobSpawn", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/DataWatcher;updateWatchedObjectsFromList(Ljava/util/List;)V"))
    private List<?> highway$spawn(List<?> entries, @Local(index = 10) EntityLiving entity) {
        return RegistryConnection.ids().metadata(entity, entries);
    }
}
