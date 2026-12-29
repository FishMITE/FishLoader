package net.neoforged.neoforge.common.data;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.SoundDefinition;

public abstract class SoundDefinitionsProvider implements DataProvider {
    private final PackOutput output;
    private final String namespace;
    private final ExistingFileHelper files;
    private final Map<Identifier, SoundDefinition> events = new TreeMap<>();

    protected SoundDefinitionsProvider(PackOutput output, ExistingFileHelper files) {
        this(output, output.getModIdOrThrow(), files);
    }

    protected SoundDefinitionsProvider(PackOutput output, String namespace, ExistingFileHelper files) {
        this.output = output;
        this.namespace = namespace;
        this.files = files;
    }

    protected abstract void registerSounds();

    protected final void add(String path, SoundDefinition event) {
        var id = Identifier.fromNamespaceAndPath(namespace, path);
        if (events.putIfAbsent(id, event) != null) throw new IllegalArgumentException("Duplicate sound " + id);
    }

    protected final void add(String path, SoundDefinition.Builder builder) {
        add(path, builder.build());
    }

    public String getName() { return "Sounds " + namespace; }

    public final CompletableFuture<?> run(CachedOutput cache) {
        events.clear();
        registerSounds();
        if (events.isEmpty()) throw new IllegalArgumentException("No sounds for " + namespace);
        SoundDefinition.validate(events);
        var json = new JsonObject();
        events.forEach((id, event) -> {
            for (int i = 0; i < event.sounds().size(); i++) {
                var sound = event.sounds().get(i);
                if (sound.type().equals("file")) cache.file(files, id, "sounds[" + i + "].name",
                        Path.of("assets", sound.name().getNamespace(), "sounds", sound.name().getPath() + ".ogg"));
            }
            json.add(id.getPath(), SoundDefinition.CODEC.encodeStart(JsonOps.INSTANCE, event).getOrThrow());
        });
        return DataProvider.saveStable(cache, json, output.getOutputFolder(PackOutput.Target.RESOURCE_PACK)
                .resolve(namespace).resolve("sounds.json"));
    }
}
