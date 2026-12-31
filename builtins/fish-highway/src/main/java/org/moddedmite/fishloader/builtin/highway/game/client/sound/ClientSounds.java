package org.moddedmite.fishloader.builtin.highway.game.client.sound;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ResourceManager;
import net.minecraft.SoundPoolEntry;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundEventRegistration;
import net.minecraft.client.resources.sounds.SoundEventRegistrationSerializer;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.client.sounds.Weighted;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.MultipliedFloats;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;
import paulscode.sound.SoundSystem;

/** SoundManager.Preparations with R196 SoundPoolEntry and Paulscode output. */
public final class ClientSounds {
    private static final System.Logger LOGGER = System.getLogger("fish-highway");
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(SoundEventRegistration.class, new SoundEventRegistrationSerializer()).create();
    private static final TypeToken<Map<String, SoundEventRegistration>> REGISTRATIONS = new TypeToken<>() {};
    private static final ThreadLocal<RandomSource> RANDOM = ThreadLocal.withInitial(
            () -> RandomSource.createThreadLocalInstance(ThreadLocalRandom.current().nextLong()));

    private record Event(WeighedSoundEvents sounds, String subtitle) {}
    private record Bank(Map<Identifier, Event> events, Map<Identifier, SoundPoolEntry> clips, Set<Identifier> preload) {}
    private static volatile Bank bank = new Bank(Map.of(), Map.of(), Set.of());
    public record Playback(SoundPoolEntry entry, float volume, float pitch, String subtitle, Sound sound) {}

    private ClientSounds() {}

    public static void reload(ResourceManager manager) {
        var resources = ClientResources.of(manager);
        var files = Sound.SOUND_LISTER.listMatchingResources(resources);
        var merged = new LinkedHashMap<Identifier, SoundEventRegistration>();
        for (String namespace : resources.getNamespaces()) {
            var path = Identifier.fromNamespaceAndPath(namespace, "sounds.json");
            for (var resource : resources.getResourceStack(path)) {
                try (var reader = resource.openAsReader()) {
                    GsonHelper.fromJson(GSON, reader, REGISTRATIONS).forEach((name, registration) -> {
                        var id = Identifier.fromNamespaceAndPath(namespace, name);
                        var previous = merged.get(id);
                        if (previous == null || registration.isReplace()) merged.put(id, registration);
                        else previous.getSounds().addAll(registration.getSounds());
                    });
                } catch (IOException | RuntimeException ex) {
                    LOGGER.log(System.Logger.Level.WARNING, "Invalid " + path + " in " + resource.sourcePackId(), ex);
                }
            }
        }

        var events = new HashMap<Identifier, Event>();
        var clips = new HashMap<Identifier, SoundPoolEntry>();
        var preload = new HashSet<Identifier>();
        // Resolve only after replace and append across all namespaces. A back edge
        // would otherwise recurse forever during weight evaluation.
        var visiting = new LinkedHashSet<Identifier>();
        class Resolver {
            Event resolve(Identifier id) {
                var existing = events.get(id);
                if (existing != null) return existing;
                var registration = merged.get(id);
                if (registration == null) {
                    LOGGER.log(System.Logger.Level.WARNING, "Missing sound event {0} referenced by {1}", id, visiting);
                    return null;
                }
                if (!visiting.add(id)) {
                    LOGGER.log(System.Logger.Level.WARNING, "Cyclic sound reference {0} -> {1}", visiting, id);
                    return null;
                }
                var choices = new WeighedSoundEvents();
                for (var sound : registration.getSounds()) {
                    if (sound.getType() == Sound.Type.SOUND_EVENT) {
                        var target = resolve(sound.getLocation());
                        if (target != null) choices.addSound(new Reference(sound, target.sounds, target.sounds.getWeight()));
                    } else {
                        var path = sound.getPath();
                        // Some native packs support direct lookup only.
                        if (!files.containsKey(path) && resources.getResource(path).isEmpty()) {
                            LOGGER.log(System.Logger.Level.WARNING, "Missing sound file {0} for {1}", path, id);
                            continue;
                        }
                        clips.computeIfAbsent(sound.getLocation(), key -> clip(manager, key, path));
                        if (sound.shouldPreload()) preload.add(sound.getLocation());
                        choices.addSound(sound);
                    }
                }
                visiting.remove(id);
                var event = new Event(choices, registration.subtitle);
                events.put(id, event);
                return event;
            }
        }
        var resolver = new Resolver();
        merged.keySet().forEach(resolver::resolve);
        bank = new Bank(Map.copyOf(events), Map.copyOf(clips), Set.copyOf(preload));
    }

    private record Reference(Sound sound, WeighedSoundEvents target, int weight) implements Weighted<Sound> {
        @Override public int getWeight() { return weight; }

        @Override public Sound getSound(RandomSource random) {
            Sound child = target.getSound(random);
            return child == null ? null : new Sound(child.getLocation(),
                    new MultipliedFloats(child.getVolume(), sound.getVolume()),
                    new MultipliedFloats(child.getPitch(), sound.getPitch()),
                    sound.getWeight(), Sound.Type.FILE, child.shouldStream() || sound.shouldStream(),
                    child.shouldPreload(), child.getAttenuationDistance());
        }
    }

    public static void preload(SoundSystem system) {
        var current = bank;
        for (var id : current.preload) {
            var clip = current.clips.get(id);
            system.loadSound(clip.getSoundUrl(), clip.getSoundName());
        }
    }

    // Paulscode can reopen a URL after the previous ZIP has been retired.
    private static SoundPoolEntry clip(ResourceManager manager, Identifier id, Identifier path) {
        try {
            var url = URL.of(URI.create("fishsound:/" + id.getNamespace() + "/" + id.getPath() + ".ogg"), new URLStreamHandler() {
                protected URLConnection openConnection(URL url) {
                    return new URLConnection(url) {
                        public void connect() { connected = true; }
                        public InputStream getInputStream() throws IOException { return ClientResources.of(manager).open(path); }
                    };
                }
            });
            return new SoundPoolEntry(id + ".ogg", url);
        } catch (java.net.MalformedURLException ex) {
            throw new IllegalArgumentException(id.toString(), ex);
        }
    }

    public static Playback select(String name) {
        if (name == null || name.indexOf(':') < 1) return null;
        return select(Identifier.tryParse(name), RANDOM.get());
    }

    public static Playback select(Identifier id, RandomSource random) {
        if (id == null) return null;
        var current = bank;
        var event = current.events.get(id);
        if (event == null) return null;
        var sound = event.sounds.getSound(random);
        return sound == null ? null : new Playback(current.clips.get(sound.getLocation()),
                sound.getVolume().sample(random), sound.getPitch().sample(random), event.subtitle, sound);
    }
}
