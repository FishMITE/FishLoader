package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.*;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

/** Per-owner recovery data. Never replace the entire map because one mod failed to decode. */
public final class BrainSerialization {
    private final Map<String, NBTBase> retained = new HashMap<>();
    private final Map<String, NBTBase> backup = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private final Map<String, MemoryModuleType<?>> recoverable = new HashMap<>();
    private final Set<MemoryModuleType<?>> decoded = new HashSet<>();
    private NBTBase malformed;

    private static NbtOps ops() {
        return NbtOps.withRegistries(RegistryOps.forLookup(HighwayResourceReload.currentRegistries()));
    }

    private void warn(String key, Exception error) {
        if (warned.add(key)) System.getLogger("FishLoader").log(System.Logger.Level.WARNING,
                "Brain memory " + key + ": " + error.getMessage());
    }

    private static <T> void decode(MemoryMap.Builder builder, MemoryModuleType<T> type, NBTBase tag, NbtOps ops) {
        builder.add(type, type.getCodec().orElseThrow().parse(ops, tag).getOrThrow());
    }

    public Brain.Packed read(NBTTagCompound entity) {
        if (entity.hasKey("fish:malformed_brain")) malformed = entity.getTag("fish:malformed_brain").copy();
        var raw = entity.getTag("Brain");
        if (raw == null) return Brain.Packed.EMPTY;
        if (!(raw instanceof NBTTagCompound root) || !(root.getTag("memories") instanceof NBTTagCompound memories)) {
            malformed = raw.copy();
            warn("Brain", new IllegalArgumentException("Malformed compound retained"));
            return Brain.Packed.EMPTY;
        }
        var builder = new MemoryMap.Builder();
        var ops = ops();
        for (Object entry : memories.getTags()) {
            var tag = (NBTBase) entry;
            String key = tag.getName();
            retained.put(key, tag.copy());
            try {
                var id = Identifier.parse(key);
                var type = BuiltInRegistries.MEMORY_MODULE_TYPE.getValueOrThrow(id);
                if (!id.toString().equals(key)) throw new IllegalArgumentException("Noncanonical key");
                recoverable.put(key, type);
                decode(builder, type, tag, ops);
                decoded.add(type);
            } catch (RuntimeException failure) {
                warn(key, failure);
            }
        }
        return new Brain.Packed(builder.build());
    }

    public void accept(Brain<?> brain) {
        for (var type : decoded) {
            if (brain.checkMemory(type, MemoryStatus.REGISTERED)) {
                String key = type.toString();
                backup.put(key, retained.remove(key));
                recoverable.remove(key);
            }
        }
        decoded.clear();
    }

    private static <T> NBTBase encode(MemoryMap.Value<T> entry, NbtOps ops) {
        return entry.type().getCodec().orElseThrow().encodeStart(ops, entry.value()).getOrThrow();
    }

    public void write(NBTTagCompound entity, Brain<?> brain) {
        var memories = new NBTTagCompound();
        var ops = ops();
        var live = new HashSet<String>();
        for (var entry : brain.pack().memories()) {
            String key = entry.type().toString();
            live.add(key);
            try {
                if (BuiltInRegistries.MEMORY_MODULE_TYPE.getKey(entry.type()) == null)
                    throw new IllegalArgumentException("Unregistered memory in Brain");
                var value = encode(entry, ops);
                memories.setTag(key, value);
                backup.put(key, value.copy());
                retained.remove(key);
            } catch (RuntimeException failure) {
                warn(key, failure);
                if (backup.containsKey(key)) memories.setTag(key, backup.get(key).copy());
            }
        }
        backup.keySet().retainAll(live);
        retained.keySet().removeIf(key -> !live.contains(key) && recoverable.containsKey(key)
                && brain.wasMemoryWritten(recoverable.get(key)));
        retained.forEach((key, tag) -> memories.setTag(key, tag.copy()));
        if (malformed != null) entity.setTag("fish:malformed_brain", malformed.copy());
        var root = new NBTTagCompound();
        root.setCompoundTag("memories", memories);
        entity.setCompoundTag("Brain", root);
    }
}
