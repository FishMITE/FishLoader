package smoke;

import java.util.*;
import net.minecraft.SimpleReloadableResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.client.sound.ClientSounds;

final class SoundChecks {
    static void verify() throws Exception {
        Class.forName("net.minecraft.SoundManager", false, SoundChecks.class.getClassLoader());
        var manager = new SimpleReloadableResourceManager(null);
        var files = new HashMap<String,String>();
        try (var input = SoundChecks.class.getClassLoader().getResourceAsStream("assets/example/sounds.json")) {
            files.put("sounds.json", new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        }
        files.put("sounds/copper.ogg", "");
        manager.reloadResourcePack(new HighwayProbe.TestPack(files));
        for (int i = 0; i < 2; i++) {
            ClientSounds.reload(manager);
            var sound = ClientSounds.select("example:tap");
            if (sound == null || sound.volume() != 0.4f || (sound.pitch() != 1 && sound.pitch() != 1.1f)
                    || !"subtitles.example.copper".equals(sound.subtitle()) || ClientSounds.select("random.click") != null)
                throw new AssertionError("Sound resolution " + sound);
            var decoder = new paulscode.sound.codecs.CodecJOrbis();
            try {
                if (!decoder.initialize(sound.entry().getSoundUrl()) || decoder.readAll() == null)
                    throw new AssertionError("Cannot decode OGG");
            } finally { decoder.cleanup(); }
            try (var stream = sound.entry().getSoundUrl().openStream()) {
                if (stream.readAllBytes().length < 100) throw new AssertionError("OGG URL");
            }
        }
        files.put("sounds.json", "{}");
        ClientSounds.reload(manager);
        if (ClientSounds.select("example:tap") != null) throw new AssertionError("Stale sound");
    }
}
