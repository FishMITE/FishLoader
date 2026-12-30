package net.neoforged.neoforge.registries;

import java.io.IOException;
import java.util.*;
import net.minecraft.core.MappedRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** A synchronized static registry has dense IDs. Values remain owned by the local registry. */
public record RegistrySnapshot(List<Identifier> names, Map<Identifier, Identifier> aliases) {
    public RegistrySnapshot {
        names = List.copyOf(names);
        aliases = Collections.unmodifiableMap(new TreeMap<>(aliases));
        if (new HashSet<>(names).size() != names.size()) throw new IllegalArgumentException("Duplicate registry ID");
        var checked = new HashSet<Identifier>();
        for (var start : aliases.keySet()) {
            var path = new HashSet<Identifier>();
            for (var id = start; id != null && !checked.contains(id); id = aliases.get(id)) {
                if (!path.add(id)) throw new IllegalArgumentException("Alias cycle at " + id);
            }
            checked.addAll(path);
        }
    }

    public static RegistrySnapshot capture(MappedRegistry<?> registry) {
        var names = new ArrayList<Identifier>();
        for (int i = 0; i < registry.size(); i++) names.add(registry.get(i).orElseThrow().key().identifier());
        return new RegistrySnapshot(names, registry.aliases());
    }

    public Map<Integer, Identifier> getIds() {
        var ids = new LinkedHashMap<Integer, Identifier>();
        for (int i = 0; i < names.size(); i++) ids.put(i, names.get(i));
        return Collections.unmodifiableMap(ids);
    }

    public Map<Identifier, Identifier> getAliases() { return aliases; }

    private static int count(FriendlyByteBuf buf) throws IOException {
        int count = buf.readVarInt();
        if (count < 0 || count > 1_048_576) throw new IOException("Invalid registry snapshot size");
        return count;
    }

    public static final StreamCodec<FriendlyByteBuf, RegistrySnapshot> STREAM_CODEC = StreamCodec.ofChecked((buf, snapshot) -> {
        buf.writeVarInt(snapshot.names.size());
        for (var id : snapshot.names) buf.writeIdentifier(id);
        buf.writeVarInt(snapshot.aliases.size());
        for (var alias : snapshot.aliases.entrySet()) {
            buf.writeIdentifier(alias.getKey());
            buf.writeIdentifier(alias.getValue());
        }
    }, buf -> {
        var names = new ArrayList<Identifier>();
        for (int i = count(buf); i > 0; i--) names.add(buf.readIdentifier());
        var aliases = new TreeMap<Identifier, Identifier>();
        for (int i = count(buf); i > 0; i--)
            if (aliases.put(buf.readIdentifier(), buf.readIdentifier()) != null) throw new IOException("Duplicate alias");
        return new RegistrySnapshot(names, aliases);
    });
}
