package org.moddedmite.fishloader.builtin.highway.api;

import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.resources.Identifier;
import static com.mojang.datafixers.util.Pair.of;

public record SoundDefinition(Optional<String> subtitle, List<Sound> sounds) {
    public record Sound(Identifier name, String type, int weight, float volume, float pitch) {
        public Sound {
            if (!Set.of("file", "event").contains(type) || weight <= 0 || !Float.isFinite(volume)
                    || !Float.isFinite(pitch) || volume <= 0 || pitch <= 0)
                throw new IllegalArgumentException("Invalid sound " + name);
            checkPath(name);
        }
        static final Codec<Sound> CODEC = Codec.mapPair(
                Codec.mapPair(Identifier.CODEC.fieldOf("name"), Codec.STRING.optionalFieldOf("type", "file")),
                Codec.mapPair(Codec.INT.optionalFieldOf("weight", 1),
                        Codec.mapPair(Codec.FLOAT.optionalFieldOf("volume", 1f), Codec.FLOAT.optionalFieldOf("pitch", 1f))))
                .codec().xmap(p -> new Sound(p.getFirst().getFirst(), p.getFirst().getSecond(), p.getSecond().getFirst(),
                        p.getSecond().getSecond().getFirst(), p.getSecond().getSecond().getSecond()),
                        s -> of(of(s.name, s.type), of(s.weight, of(s.volume, s.pitch))));
    }

    public SoundDefinition {
        sounds = List.copyOf(sounds);
        if (sounds.isEmpty() || subtitle.filter(String::isBlank).isPresent()) throw new IllegalArgumentException("Invalid sound event");
    }

    public static final Codec<SoundDefinition> CODEC = Codec.mapPair(Codec.STRING.optionalFieldOf("subtitle"),
            Sound.CODEC.listOf().fieldOf("sounds")).codec().xmap(p -> new SoundDefinition(p.getFirst(), p.getSecond()),
                    d -> of(d.subtitle, d.sounds));

    private static void checkPath(Identifier id) {
        for (String part : (id.getNamespace() + "/" + id.getPath()).split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IllegalArgumentException("Invalid sound " + id);
    }

    public static void validate(Map<Identifier, SoundDefinition> events) {
        var depths = new HashMap<Identifier,Integer>();
        for (var id : events.keySet()) depth(events, id, depths, new HashSet<>());
    }

    private static int depth(Map<Identifier, SoundDefinition> events, Identifier id, Map<Identifier,Integer> depths,
                             Set<Identifier> visiting) {
        checkPath(id);
        if (depths.containsKey(id)) return depths.get(id);
        if (!events.containsKey(id) || visiting.size() >= 32 || !visiting.add(id))
            throw new IllegalArgumentException("Missing, recursive or deep sound event " + id);
        int depth = 1;
        for (var sound : events.get(id).sounds)
            if (sound.type.equals("event")) depth = Math.max(depth, 1 + depth(events, sound.name, depths, visiting));
        if (depth > 32) throw new IllegalArgumentException("Deep sound event " + id);
        visiting.remove(id);
        depths.put(id, depth);
        return depth;
    }

    public Sound choose(java.util.random.RandomGenerator random) {
        long roll = random.nextLong(sounds.stream().mapToLong(Sound::weight).sum());
        for (var sound : sounds) if ((roll -= sound.weight) < 0) return sound;
        throw new AssertionError();
    }

    public static Builder definition() { return new Builder(); }
    public static SoundBuilder sound(Identifier name) { return new SoundBuilder(name, "file"); }
    public static SoundBuilder sound(Identifier name, String type) { return new SoundBuilder(name, type); }

    public static final class Builder {
        private Optional<String> subtitle = Optional.empty();
        private final List<Sound> sounds = new ArrayList<>();

        public Builder subtitle(String subtitle) {
            this.subtitle = Optional.of(subtitle);
            return this;
        }

        public Builder with(Sound... values) {
            sounds.addAll(List.of(values));
            return this;
        }

        public Builder with(SoundBuilder... builders) {
            for (var builder : builders) sounds.add(builder.build());
            return this;
        }

        public SoundDefinition build() {
            return new SoundDefinition(subtitle, sounds);
        }
    }

    public static final class SoundBuilder {
        private final Identifier name;
        private String type;
        private int weight = 1;
        private float volume = 1f;
        private float pitch = 1f;

        private SoundBuilder(Identifier name, String type) {
            this.name = Objects.requireNonNull(name, "name");
            this.type = Objects.requireNonNull(type, "type");
        }

        public SoundBuilder event() { this.type = "event"; return this; }
        public SoundBuilder weight(int weight) { this.weight = weight; return this; }
        public SoundBuilder volume(float volume) { this.volume = volume; return this; }
        public SoundBuilder pitch(float pitch) { this.pitch = pitch; return this; }
        public Sound build() { return new Sound(name, type, weight, volume, pitch); }
    }
}
