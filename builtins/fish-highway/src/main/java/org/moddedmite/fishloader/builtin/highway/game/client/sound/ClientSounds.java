package org.moddedmite.fishloader.builtin.highway.game.client.sound;

import org.moddedmite.fishloader.builtin.highway.game.resources.SoundBindings;

import com.google.gson.*;
import com.google.gson.stream.*;
import com.mojang.serialization.JsonOps;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourceManager;
import net.minecraft.SoundPoolEntry;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.SoundDefinition;

public final class ClientSounds {
    private record Bank(Map<Identifier,SoundDefinition> events, Map<Identifier,SoundPoolEntry> clips) {}
    public record Playback(SoundPoolEntry entry, float volume, float pitch, String subtitle) {}
    private static volatile Map<String,Bank> banks = Map.of();

    private ClientSounds() {}

    public static void reload(ResourceManager manager) {
        var result = new HashMap<String,Bank>();
        for (String ns : SoundBindings.namespaces()) {
            try (var reader = new JsonReader(new InputStreamReader(manager.getResource(
                    new ResourceLocation(ns, "sounds.json", false)).getInputStream(), StandardCharsets.UTF_8))) {
                reader.setStrictness(Strictness.STRICT);
                var events = new HashMap<Identifier,SoundDefinition>();
                var clips = new HashMap<Identifier,SoundPoolEntry>();
                reader.beginObject();
                while (reader.hasNext()) {
                    var key = Identifier.fromNamespaceAndPath(ns, reader.nextName());
                    var value = SoundDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
                    if (events.putIfAbsent(key, value) != null) throw new IOException("Duplicate sound " + key);
                }
                reader.endObject();
                if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing sounds.json data");
                SoundDefinition.validate(events);
                for (var event : events.values()) for (var sound : event.sounds())
                    if (sound.type().equals("file") && !clips.containsKey(sound.name()))
                        clips.put(sound.name(), clip(manager, sound.name()));
                result.put(ns, new Bank(events, clips));
            } catch (Exception ex) {
                System.getLogger("fish-highway").log(System.Logger.Level.WARNING, "Skipping sounds for " + ns, ex);
            }
        }
        banks = Map.copyOf(result);
    }

    // Paulscode expects a URL it can reopen. Keep the resource pack lookup lazy for the decoder.
    private static SoundPoolEntry clip(ResourceManager manager, Identifier id) throws IOException {
        var path = new ResourceLocation(id.getNamespace(), "sounds/" + id.getPath() + ".ogg", false);
        try (var stream = manager.getResource(path).getInputStream()) {
            if (!Arrays.equals(stream.readNBytes(4), new byte[]{'O','g','g','S'})) throw new IOException("Invalid OGG " + path);
        }
        var url = URL.of(URI.create("fishsound:/" + id.getNamespace() + "/" + id.getPath() + ".ogg"), new URLStreamHandler() {
            protected URLConnection openConnection(URL url) {
                return new URLConnection(url) {
                    public void connect() { connected = true; }
                    public InputStream getInputStream() { return manager.getResource(path).getInputStream(); }
                };
            }
        });
        return new SoundPoolEntry(id + ".ogg", url);
    }

    public static Playback select(String name) {
        if (name == null || name.indexOf(':') < 1) return null;
        var id = Identifier.tryParse(name);
        if (id == null) return null;
        var bank = banks.get(id.getNamespace());
        if (bank == null || !bank.events.containsKey(id)) return null;
        float volume = 1, pitch = 1;
        String subtitle = null;
        while (true) {
            var event = bank.events.get(id);
            if (subtitle == null) subtitle = event.subtitle().orElse(null);
            var sound = event.choose(ThreadLocalRandom.current());
            volume *= sound.volume();
            pitch *= sound.pitch();
            if (!Float.isFinite(volume) || !Float.isFinite(pitch)) return null;
            id = sound.name();
            if (sound.type().equals("file")) return new Playback(bank.clips.get(id), volume, pitch, subtitle);
        }
    }
}
