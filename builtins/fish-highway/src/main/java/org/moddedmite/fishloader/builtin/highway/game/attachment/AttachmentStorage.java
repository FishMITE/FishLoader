package org.moddedmite.fishloader.builtin.highway.game.attachment;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.storage.*;
import net.neoforged.neoforge.attachment.*;
import static net.neoforged.neoforge.registries.NeoForgeRegistries.ATTACHMENT_TYPES;

public final class AttachmentStorage extends AttachmentHolder.AsField {
    public interface Access extends IAttachmentHolder.Delegate {
        AttachmentStorage highway$attachments(boolean create);
        default IAttachmentHolder attachmentDelegate() { return highway$attachments(true); }
    }

    private final IAttachmentHolder owner;
    private NBTTagCompound unknown;
    // Last successfully encoded fields, used only if a later serializer fails.
    private NBTTagCompound previous;

    @Override public <T> T setData(AttachmentType<T> type, T value) {
        T old = super.setData(type, value);
        if (unknown != null) unknown.removeTag(ATTACHMENT_TYPES.getKey(type).toString());
        return old;
    }

    @Override public <T> T removeData(AttachmentType<T> type) {
        T old = super.removeData(type);
        String key = ATTACHMENT_TYPES.getKey(type).toString();
        if (previous != null) previous.removeTag(key);
        if (unknown != null && unknown.getTag(key) != null) {
            unknown.removeTag(key);
            if (old == null) syncData(type);
        }
        return old;
    }

    private static void warn(String operation, String key, RuntimeException failure) {
        System.getLogger("FishLoader").log(System.Logger.Level.WARNING,
                operation + " attachment " + key + " failed (" + failure.getClass().getSimpleName() + ")");
    }


    public AttachmentStorage(IAttachmentHolder owner) {
        super(owner);
        this.owner = owner;
    }

    @Override public void syncData(AttachmentType<?> type) {
        AttachmentNetwork.update(owner, type);
        if (type.serializer() == null) return;
        if (owner instanceof Chunk chunk) chunk.setChunkModified();
        if (owner instanceof TileEntity tile && tile.hasWorldObj())
            tile.getWorldObj().markTileEntityChunkModified(tile.xCoord, tile.yCoord, tile.zCoord, tile);
    }

    void initial(ServerPlayer player) {
        visit((type, value) -> AttachmentNetwork.initial(player, owner, type));
    }

    public static final class Session extends SessionData implements Access {
        final WorldServer server;
        private final AttachmentStorage data = new AttachmentStorage(this);
        public Session(WorldServer server) {
            this.server = server;
            if (server != null) LevelData.bind(server, this, "fish_session_attachments");
        }
        public AttachmentStorage highway$attachments(boolean create) { return data; }
        @Override public void syncData(AttachmentType<?> type) { AttachmentNetwork.update(this, type); }
    }

    private static final class Fields implements ValueInput, ValueOutput {
        final NBTTagCompound tag;
        final NbtOps ops = NbtOps.withRegistries(RegistryOps.forLookup(HolderLookup.Provider.builtins()));
        Fields(NBTTagCompound tag) { this.tag = tag; }

        public <T> Optional<T> read(MapCodec<T> codec) {
            return codec.codec().parse(ops, tag).result();
        }

        public <T> void store(MapCodec<T> codec, T value) {
            var encoded = (NBTTagCompound) codec.codec().encodeStart(ops, value).getOrThrow();
            for (Object child : encoded.getTags()) {
                var field = (NBTBase) child;
                tag.setTag(field.getName(), field.copy());
            }
        }
    }

    public static void save(Object target, NBTTagCompound root) {
        var storage = ((Access) target).highway$attachments(false);
        root.removeTag(ATTACHMENTS_NBT_KEY);
        if (storage == null) return;
        if (!storage.hasAttachments() && storage.unknown == null) return;
        var data = storage.unknown == null ? new NBTTagCompound() : (NBTTagCompound) storage.unknown.copy();
        storage.visit((type, value) -> {
            if (type.serializer() == null || target instanceof Session s && s.server == null && type.syncHandler() != null)
                return;
            String key = ATTACHMENT_TYPES.getKey(type).toString();
            // Lazy default reads must not replace a field that failed decoding.
            if (data.getTag(key) != null) return;
            try {
                var tag = encode(type, value);
                if (tag != null) {
                    if (storage.previous == null) storage.previous = new NBTTagCompound();
                    storage.previous.setTag(key, tag.copy());
                    data.setCompoundTag(key, tag);
                } else if (storage.previous != null) storage.previous.removeTag(key);
            } catch (RuntimeException failure) {
                warn("Writing", key, failure);
                if (storage.previous != null && storage.previous.getTag(key) != null)
                    data.setTag(key, storage.previous.getTag(key).copy());
            }
        });
        if (!data.hasNoTags()) root.setCompoundTag(ATTACHMENTS_NBT_KEY, data);
    }

    @SuppressWarnings("unchecked")
    private static <T> NBTTagCompound encode(AttachmentType<T> type, Object value) {
        var fields = new Fields(new NBTTagCompound());
        return type.serializer().write((T) value, fields) ? fields.tag : null;
    }

    void inspect(java.util.Map<String, String> rows) {
        visit((type, value) -> {
            String key = ATTACHMENT_TYPES.getKey(type).toString();
            var tag = previous == null ? null : previous.getTag(key);
            rows.put(key, "active" + size(tag));
        });
        if (unknown != null) for (Object child : unknown.getTags()) {
            var field = (NBTBase) child;
            rows.put(field.getName(), "preserved" + size(field));
        }
    }

    private static String size(NBTBase tag) {
        if (tag == null) return "";
        try {
            var bytes = new java.io.ByteArrayOutputStream();
            NBTBase.writeNamedTag(tag, new java.io.DataOutputStream(bytes));
            return " nbtBytes=" + bytes.size();
        } catch (java.io.IOException | RuntimeException ignored) {
            return " nbtBytes=unknown";
        }
    }

    public static void load(Object target, NBTTagCompound root) {
        if (!(root.getTag(ATTACHMENTS_NBT_KEY) instanceof NBTTagCompound data)) return;
        var storage = ((Access) target).highway$attachments(true);
        for (Object child : data.getTags()) {
            var field = (NBTBase) child;
            try {
                var type = ATTACHMENT_TYPES.getValue(Identifier.parse(field.getName()));
                if (target instanceof Session s && s.server == null && type != null && type.syncHandler() != null) continue;
                if (type != null && type.serializer() != null && field instanceof NBTTagCompound tag) {
                    storage.restore(type, type.serializer().read(storage.owner, new Fields(tag)));
                    if (storage.previous == null) storage.previous = new NBTTagCompound();
                    storage.previous.setTag(field.getName(), tag.copy());
                    if (storage.unknown != null) storage.unknown.removeTag(field.getName());
                    continue;
                }
            } catch (RuntimeException ex) {
                warn("Reading", field.getName(), ex);
            }
            if (storage.unknown == null) storage.unknown = new NBTTagCompound();
            storage.unknown.setTag(field.getName(), field.copy());
        }
    }

    public static void copy(Object from, Object to, boolean death) {
        var source = ((Access) from).highway$attachments(false);
        if (source == null || from == to) return;
        var dest = ((Access) to).highway$attachments(true);
        if (!death && source.unknown != null) dest.unknown = (NBTTagCompound) source.unknown.copy();
        source.visit((type, value) -> {
            if (type.serializer() == null || death && !type.copiesOnDeath()) return;
            String key = ATTACHMENT_TYPES.getKey(type).toString();
            try {
                dest.copyOne(type, value);
            } catch (RuntimeException failure) {
                warn("Copying", key, failure);
                if (source.previous != null && source.previous.getTag(key) != null) {
                    if (dest.unknown == null) dest.unknown = new NBTTagCompound();
                    dest.unknown.setTag(key, source.previous.getTag(key).copy());
                }
            }
        });
    }

    @SuppressWarnings("unchecked")
    private <T> void copyOne(AttachmentType<T> type, Object value) {
        T result;
        if (type.copyHandler() != null) {
            result = type.copyHandler().copy((T) value, owner, HolderLookup.Provider.builtins());
        } else {
            var fields = new Fields(new NBTTagCompound());
            if (!type.serializer().write((T) value, fields)) return;
            result = type.serializer().read(owner, fields);
        }
        if (result != null) restore(type, result);
    }

    public static final class LevelData extends WorldSavedData {
        private NBTTagCompound pending;
        private Object target;
        public LevelData(String key) { super(key); }
        public void readFromNBT(NBTTagCompound tag) { pending = tag; }
        public void writeToNBT(NBTTagCompound tag) { save(target, tag); }
        public boolean isDirty() { return true; }

        public static void bind(World world) {
            bind(world, world, "fish_attachments_" + world.provider.dimensionId);
        }

        static void bind(World world, Object target, String key) {
            var data = (LevelData) world.loadItemData(LevelData.class, key);
            if (data == null) {
                data = new LevelData(key);
                world.setItemData(key, data);
            }
            data.target = target;
            if (data.pending != null) load(target, data.pending);
            data.pending = null;
        }
    }
}
