package net.minecraft.network.syncher;

import net.minecraft.DataWatcher;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.UUID;

public final class EntityDataSerializers {
    public static final EntityDataSerializer<Byte> BYTE =
            new EntityDataSerializer<>("byte", v -> v, DataWatcher::getWatchableObjectByte);
    public static final EntityDataSerializer<Boolean> BOOLEAN =
            new EntityDataSerializer<>("boolean", v -> (byte) (v ? 1 : 0), (w, i) -> w.getWatchableObjectByte(i) != 0);
    public static final EntityDataSerializer<Short> SHORT =
            new EntityDataSerializer<>("short", v -> v, DataWatcher::getWatchableObjectShort);
    public static final EntityDataSerializer<Integer> INT =
            new EntityDataSerializer<>("int", v -> v, DataWatcher::getWatchableObjectInt);
    public static final EntityDataSerializer<Float> FLOAT =
            new EntityDataSerializer<>("float", v -> v, DataWatcher::getWatchableObjectFloat);
    public static final EntityDataSerializer<String> STRING =
            new EntityDataSerializer<>("string", v -> {
                if (v.length() > 64) throw new IllegalArgumentException("R196 metadata string exceeds 64 characters");
                return v;
            }, DataWatcher::getWatchableObjectString);

    public static final EntityDataSerializer<Identifier> IDENTIFIER =
            new EntityDataSerializer<>("identifier", id -> STRING.encode(id.toString()), (w, i) -> {
                String raw = w.getWatchableObjectString(i);
                Identifier id = Identifier.parse(raw);
                if (!id.toString().equals(raw)) throw new IllegalArgumentException("Noncanonical metadata identifier " + raw);
                return id;
            });

    public static final EntityDataSerializer<BlockState> BLOCK_STATE =
            new EntityDataSerializer<>("block_state",
                    state -> (short) (state.isAir() ? 0 : (state.getBlock().blockID << 4) | state.getMetadata()),
                    (w, i) -> {
                        int packed = Short.toUnsignedInt(w.getWatchableObjectShort(i));
                        if (packed == 0) return BlockState.AIR;
                        var block = BuiltInRegistries.BLOCK.byId(packed >>> 4);
                        if (block == null) throw new IllegalArgumentException("Invalid block state " + packed);
                        return BlockState.of(block, packed & 15);
                    });

    public static final EntityDataSerializer<ItemStack> ITEM_STACK =
            new EntityDataSerializer<>("item_stack", ItemStack::copyItemStack,
                    (w, i) -> ItemStack.copyItemStack(w.getWatchableObjectItemStack(i)));
    public static final EntityDataSerializer<Optional<UUID>> OPTIONAL_UUID =
            new EntityDataSerializer<>("optional_uuid", value -> value.map(UUID::toString).orElse(""), (w, i) -> {
                String raw = w.getWatchableObjectString(i);
                if (raw.isEmpty()) return Optional.empty();
                UUID id = UUID.fromString(raw);
                if (!id.toString().equals(raw)) throw new IllegalArgumentException("Noncanonical metadata UUID");
                return Optional.of(id);
            });

    private EntityDataSerializers() {}
}
