package smoke;

import java.util.*;
import net.minecraft.GameSettings;
import net.minecraft.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import paulscode.sound.SoundSystem;
import static smoke.WorldEventChecks.shell;
import net.minecraft.SimpleReloadableResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.client.sound.ClientSounds;

final class SoundChecks {
    static void verify() throws Exception {
        Class.forName("net.minecraft.SoundManager", false, SoundChecks.class.getClassLoader());
        var manager = new SimpleReloadableResourceManager(null);
        var files = new HashMap<String,String>();
        for (var path : List.of("sounds.json", "lang/en_us.json", "lang/zh_cn.json")) {
            try (var input = SoundChecks.class.getClassLoader().getResourceAsStream("assets/example/" + path)) {
                files.put(path, new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        files.put("sounds/copper.ogg", "");
        manager.reloadResourcePack(new HighwayProbe.TestPack(files));
        for (int i = 0; i < 2; i++) {
            ClientSounds.reload(manager);
            var sound = ClientSounds.select("example:tap");
            if (sound == null || sound.volume() != 0.4f || (sound.pitch() != 1 && sound.pitch() != 1.1f)
                    || sound.subtitle() != null || !"subtitles.example.copper".equals(ClientSounds.select("example:copper").subtitle()) || ClientSounds.select("random.click") != null)
                throw new AssertionError("Sound resolution " + sound);
            var translations = new HashMap<String, String>();
            var languages = i == 0 ? List.of("en_US") : List.of("en_US", "zh_CN");
            org.moddedmite.fishloader.builtin.resource.game.language.LanguageLoader.load(manager, languages, translations);
            String subtitle = translations.get(ClientSounds.select("example:copper").subtitle());
            if (!(i == 0 ? "Copper clinks" : "铜锭碰撞").equals(subtitle))
                throw new AssertionError("Sound subtitle for " + languages + ": " + subtitle);
            var decoder = new paulscode.sound.codecs.CodecJOrbis();
            try {
                if (!decoder.initialize(sound.entry().getSoundUrl()) || decoder.readAll() == null)
                    throw new AssertionError("Cannot decode OGG");
            } finally { decoder.cleanup(); }
            try (var stream = sound.entry().getSoundUrl().openStream()) {
                if (stream.readAllBytes().length < 100) throw new AssertionError("OGG URL");
            }
        }
        checkLayers(manager);
        var url = ClientSounds.select("example:tap").entry().getSoundUrl();
        var clear = SimpleReloadableResourceManager.class.getDeclaredMethod("clearResources");
        clear.setAccessible(true);
        clear.invoke(manager);
        try (var ignored = url.openStream()) {
            throw new AssertionError("Sound URL retained a removed pack");
        } catch (java.io.FileNotFoundException expected) {
            // No audio may be opened from the retired view.
        }
        manager.reloadResourcePack(new HighwayProbe.TestPack(files));
        files.put("sounds.json", "{}");
        ClientSounds.reload(manager);
        if (ClientSounds.select("example:tap") != null) throw new AssertionError("Stale sound");
    }

    private static void checkLayers(SimpleReloadableResourceManager manager) throws Exception {
        manager.reloadResourcePack(new HighwayProbe.TestPack(Map.of("sounds.json", """
                {
                  "copper":{"subtitle":"ignored","sounds":["example:copper"]},
                  "chain":{"sounds":[{"name":"peer:bell","type":"event","volume":0.5,"pitch":2,"weight":12,"stream":true}]},
                  "cycle":{"sounds":[{"name":"example:cycle","type":"event"},"example:copper"]},
                  "missing":{"sounds":["example:none",{"name":"example:nothing","type":"event"}]}
                }
                """)));
        manager.reloadResourcePack(new HighwayProbe.TestPack("peer", Map.of("sounds.json", """
                {"bell":{"sounds":[{"name":"example:copper","weight":3,"volume":0.5,"pitch":0.75,
                   "preload":true,"attenuation_distance":24}]}}
                """)));
        ClientSounds.reload(manager);
        var last = new LegacyRandomSource(0) {
            @Override public int nextInt(int bound) {
                if (bound != 4) throw new AssertionError("Appended weights " + bound);
                return bound - 1;
            }
        };
        var appended = ClientSounds.select(Identifier.parse("example:copper"), last);
        if (!"subtitles.example.copper".equals(appended.subtitle()) || appended.volume() != 1)
            throw new AssertionError("Append replaced subtitle or changed order");
        var chain = ClientSounds.select(Identifier.parse("example:chain"), new LegacyRandomSource(0) {
            @Override public int nextInt(int bound) {
                if (bound != 3) throw new AssertionError("Event weight should use target sum " + bound);
                return 0;
            }
        });
        if (!chain.sound().shouldPreload() || !chain.sound().shouldStream() || chain.sound().getWeight() != 12
                || chain.volume() != .25f || chain.pitch() != 1.5f || chain.sound().getAttenuationDistance() != 24
                || ClientSounds.select("example:cycle") == null || ClientSounds.select("example:missing") != null)
            throw new AssertionError("Referenced sound " + chain);
        checkBackend();
        manager.reloadResourcePack(new HighwayProbe.TestPack(Map.of("sounds.json", """
                {"copper":{"replace":true,"subtitle":"new","sounds":["example:copper"]}}
                """)));
        ClientSounds.reload(manager);
        if (!"new".equals(ClientSounds.select("example:copper").subtitle())
                || ClientSounds.select("example:tap").volume() != .5f)
            throw new AssertionError("Replacement not visible to earlier reference");
    }

    private static class Backend extends SoundSystem {
        int preloads;
        float volume, pitch, distance;
        boolean played;

        @Override public void loadSound(java.net.URL url, String file) { preloads++; }
        @Override public void newStreamingSource(boolean priority, String source, java.net.URL url, String file,
                boolean loop, float x, float y, float z, int attenuation, float distance) {
            this.distance = distance;
        }
        @Override public void setVolume(String source, float value) { volume = value; }
        @Override public void setPitch(String source, float value) { pitch = value; }
        @Override public void play(String source) { played = true; }
    }

    private static void checkBackend() throws Exception {
        var manager = shell(SoundManager.class);
        var backend = shell(Backend.class);
        var options = new GameSettings();
        options.soundVolume = 1;
        for (var entry : Map.of("loaded", true, "options", options).entrySet()) {
            var field = SoundManager.class.getDeclaredField(entry.getKey());
            field.setAccessible(true);
            field.set(manager, entry.getValue());
        }
        var setSystem = SoundManager.class.getDeclaredMethod("func_130080_a", SoundManager.class, SoundSystem.class);
        setSystem.setAccessible(true);
        setSystem.invoke(null, manager, backend);
        manager.playSound("example:chain", 0, 0, 0, 2, 1);
        if (backend.preloads != 1 || !backend.played || backend.distance != 24 || backend.volume != .5f || backend.pitch != 1.5f)
            throw new AssertionError("Backend " + backend.preloads + "/" + backend.played + "/"
                    + backend.distance + "/" + backend.volume + "/" + backend.pitch);
        manager.playSound("example:chain", 0, 0, 0, 8, 2);
        if (backend.distance != 48 || backend.volume != 1 || backend.pitch != 2)
            throw new AssertionError("Volume scaling and pitch clamp");
    }
}
