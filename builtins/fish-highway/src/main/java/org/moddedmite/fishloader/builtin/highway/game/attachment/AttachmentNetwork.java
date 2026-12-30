package org.moddedmite.fishloader.builtin.highway.game.attachment;

import java.io.*;
import net.minecraft.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.attachment.*;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import static net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES;

/** One bounded, server-authored update per payload. */
public final class AttachmentNetwork {
    public static final String CHANNEL = "fish:attachments";
    private static final int MAX_BYTES = 1048400;
    private static final int LEGACY_MAX_BYTES = 30000;
    private static final int SESSION = 0, LEVEL = 1, SELF = 2, ENTITY = 3, CHUNK = 4, TILE = 5;
    private AttachmentNetwork() {}

    public interface Tracking {
        boolean highway$tracks(Entity entity, ServerPlayer player);
    }

    public static void snapshot(ServerPlayer player, Object holder) {
        if (holder instanceof org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.Carrier carrier)
            carrier.highway$worldComponents().snapshot(player);
        var storage = ((AttachmentStorage.Access) holder).highway$attachments(false);
        if (storage != null) storage.initial(player);
    }

    public static void join(ServerPlayer player, boolean login) {
        if (login) snapshot(player, player.worldObj.getSessionData());
        snapshot(player, player.worldObj);
        snapshot(player, player);
        net.minecraft.world.item.ItemCooldowns.of(player).sync();
    }

    static void initial(ServerPlayer player, IAttachmentHolder owner, AttachmentType<?> type) {
        new Update<>(owner, type, true).send(player);
    }

    public static void update(IAttachmentHolder owner, AttachmentType<?> type) {
        if (type.syncHandler() == null) return;
        var update = new Update<>(owner, type, false);
        if (owner instanceof AttachmentStorage.Session session) {
            if (session.server != null)
                for (Object p : session.server.getMinecraftServer().getConfigurationManager().playerEntityList)
                    update.send((ServerPlayer) p);
            return;
        }
        World level = owner instanceof Entity e ? e.worldObj : owner instanceof Chunk c ? c.worldObj
                : owner instanceof TileEntity t ? t.getWorldObj() : (World) owner;
        if (!(level instanceof WorldServer world)) return;
        for (Object candidate : world.playerEntities) {
            if (!(candidate instanceof ServerPlayer player)) continue;
            if (owner instanceof Entity e && player != e &&
                    !((Tracking) world.getEntityTracker()).highway$tracks(e, player)) continue;
            if (owner instanceof Chunk c && !world.getPlayerManager().isPlayerWatchingChunk(player, c.xPosition, c.zPosition)) continue;
            if (owner instanceof TileEntity t && !world.getPlayerManager().isPlayerWatchingChunk(player, t.xCoord >> 4, t.zCoord >> 4)) continue;
            update.send(player);
        }
    }

    // Delta writers can consume dirty flags. Encode once for all eligible recipients.
    private static final class Update<T> {
        private final IAttachmentHolder owner;
        private final AttachmentType<T> type;
        private final boolean initial;
        private byte[] payload;

        Update(IAttachmentHolder owner, AttachmentType<T> type, boolean initial) {
            this.owner = owner;
            this.type = type;
            this.initial = initial;
        }

        void send(ServerPlayer player) {
            var handler = type.syncHandler();
            if (handler == null || player.playerNetServerHandler == null || !handler.sendToPlayer(owner, player)) return;
            try {
                if (payload == null) {
                    var buffer = new ByteArrayOutputStream();
                    var output = new DataOutputStream(buffer);
                    T value = owner.getExistingDataOrNull(type);
                    output.writeBoolean(value != null);
                    if (value != null) {
                        handler.write(new RegistryFriendlyByteBuf(output, HighwayResourceReload.currentRegistries(),
                                ConnectionType.NEOFORGE), value, initial);
                    }
                    payload = value != null && buffer.size() == 1 ? new byte[0] : buffer.toByteArray();
                }
                if (payload.length != 0) transmit(player, owner, type, payload);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }
    }

    private static void transmit(ServerPlayer player, IAttachmentHolder owner, AttachmentType<?> type,
                                 byte[] payload) throws IOException {
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeInt(player.dimension);
        if (owner instanceof SessionData) out.writeByte(SESSION);
        else if (owner instanceof World) out.writeByte(LEVEL);
        else if (owner == player) out.writeByte(SELF);
        else if (owner instanceof Entity entity) {
            out.writeByte(ENTITY);
            out.writeInt(entity.entityId);
        } else if (owner instanceof Chunk chunk) {
            out.writeByte(CHUNK);
            out.writeInt(chunk.xPosition);
            out.writeInt(chunk.zPosition);
        } else if (owner instanceof TileEntity tile) {
            out.writeByte(TILE);
            out.writeInt(tile.xCoord);
            out.writeInt(tile.yCoord);
            out.writeInt(tile.zCoord);
        } else return;
        out.writeUTF(type == null ? "" : ATTACHMENT_TYPES.getKey(type).toString());
        out.write(payload);
        if (bytes.size() > MAX_BYTES) throw new IOException("Attachment exceeds " + MAX_BYTES + " bytes");
        var data = bytes.toByteArray();
        var sender = (org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender) player.playerNetServerHandler.netManager;
        if (!sender.highway$sendBuiltin(CHANNEL, data)) {
            if (data.length > LEGACY_MAX_BYTES) throw new IOException("Attachment exceeds legacy " + LEGACY_MAX_BYTES + " bytes");
            player.playerNetServerHandler.sendPacketToPlayer(new Packet250CustomPayload(CHANNEL, data));
        }
    }

    public static void receive(World world, Entity self, byte[] bytes) {
        if (world == null || bytes == null || bytes.length > MAX_BYTES) return;
        try {
            var in = new DataInputStream(new ByteArrayInputStream(bytes));
            int dimension = in.readInt();
            int kind = in.readUnsignedByte();
            if (kind != SESSION && world.getDimensionId() != dimension) return;
            IAttachmentHolder target = switch (kind) {
                case SESSION -> world.getSessionData();
                case LEVEL -> world;
                case SELF -> self;
                case ENTITY -> world.getEntityByID(in.readInt());
                case CHUNK -> {
                    int x = in.readInt(), z = in.readInt();
                    yield world.getChunkProvider().chunkExists(x, z) ? world.getChunkFromChunkCoords(x, z) : null;
                }
                case TILE -> {
                    int x = in.readInt(), y = in.readInt(), z = in.readInt();
                    yield world.blockExists(x,y,z) ? world.getBlockTileEntity(x,y,z) : null;
                }
                default -> throw new IOException("Unknown attachment target");
            };
            if (target == null) return;
            var key = in.readUTF();
            if (key.isEmpty() && target instanceof org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.Carrier carrier) {
                if (!world.isRemote) throw new IOException("Server-only component update");
                boolean initial = in.readBoolean();
                var patch = org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork.read(in);
                if (in.available() != 0) throw new IOException("Trailing world components");
                carrier.highway$worldComponents().receive(patch, initial);
                return;
            }
            var type = ATTACHMENT_TYPES.getValue(Identifier.parse(key));
            if (type == null || type.syncHandler() == null) throw new IOException("Unknown synced attachment");
            apply(target, type, in);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static <T> void apply(IAttachmentHolder target, AttachmentType<T> type, DataInputStream in) throws IOException {
        T value = in.readBoolean() ? type.syncHandler().read(target,
                new RegistryFriendlyByteBuf(in, HighwayResourceReload.clientRegistries(), ConnectionType.NEOFORGE),
                target.getExistingDataOrNull(type)) : null;
        if (in.available() != 0) throw new IOException("Trailing attachment bytes");
        if (value == null) target.removeData(type);
        else target.setData(type, value);
    }

    public static void components(Object target, ServerPlayer recipient, net.minecraft.core.component.DataComponentPatch patch) {
        World level = target instanceof Entity e ? e.worldObj : ((TileEntity)target).getWorldObj();
        if (!(level instanceof WorldServer world)) return;
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            out.writeBoolean(recipient != null);
            org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork.write(out, patch);
            var payload = bytes.toByteArray();
            for (Object candidate : recipient == null ? world.playerEntities : java.util.List.of(recipient)) {
                if (!(candidate instanceof ServerPlayer player) || player.playerNetServerHandler == null) continue;
                if (recipient == null && target instanceof Entity e && player != e &&
                        !((Tracking)world.getEntityTracker()).highway$tracks(e, player)) continue;
                if (recipient == null && target instanceof TileEntity t &&
                        !world.getPlayerManager().isPlayerWatchingChunk(player, t.xCoord >> 4, t.zCoord >> 4)) continue;
                transmit(player, (IAttachmentHolder)target, null, payload);
            }
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}
