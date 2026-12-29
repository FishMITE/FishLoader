package net.minecraft.client.particle;

import net.minecraft.*;
import net.minecraft.resources.Identifier;
import java.util.*;
import java.util.function.Function;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class ParticleSprites implements SpriteSet {
    private static final Map<Identifier,ParticleSprites> sets = new HashMap<>();
    private List<Icon> frames = List.of();

    public static SpriteSet bind(Identifier id) {
        return sets.computeIfAbsent(id, ignored -> new ParticleSprites());
    }
    public Icon get(int age, int lifetime) {
        return frames.isEmpty() ? null : frames.get((int)Math.clamp((long)age * frames.size() / Math.max(1, lifetime), 0, frames.size()-1));
    }
    public Icon get(Random random) { return frames.isEmpty() ? null : frames.get(random.nextInt(frames.size())); }

    public static Runnable checkpoint() {
        var previous=new IdentityHashMap<ParticleSprites,List<Icon>>();
        sets.values().forEach(set -> previous.put(set,set.frames));
        return () -> previous.forEach((set,list) -> set.frames=list);
    }

    public static Runnable prepare(ResourceManager manager, IconRegister atlas, Function<String,Icon> lookup) {
        Map<ParticleSprites,List<String>> pending = new HashMap<>();
        sets.forEach((id, set) -> {
            var file = new ResourceLocation(id.getNamespace(), "particles/" + id.getPath() + ".json", false);
            try (var reader = new InputStreamReader(manager.getResource(file).getInputStream(), StandardCharsets.UTF_8)) {
                var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("textures");
                if (json.size() < 1 || json.size() > 256) throw new IllegalArgumentException("Invalid frame count");
                var names = new ArrayList<String>();
                for (var entry : json) {
                    var key = Identifier.parse(entry.getAsString());
                    if (key.getPath().contains("..") || key.getPath().startsWith("/")) throw new IllegalArgumentException("Unsafe frame");
                    names.add(key.getNamespace() + ":__fish_particle/" + key.getPath());
                }
                names.forEach(atlas::registerIcon);
                pending.put(set, names);
            } catch (Exception ex) { System.err.println("[Highway] " + file + ": " + ex); }
        });
        return () -> sets.values().forEach(set -> set.frames = pending.getOrDefault(set, List.of())
                .stream().map(lookup).filter(Objects::nonNull).toList());
    }
}
