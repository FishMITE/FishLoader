package net.neoforged.neoforge.client.data;

import com.google.gson.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.*;
import net.minecraft.resources.Identifier;

public abstract class ParticleDescriptionProvider implements DataProvider {
    private final PackOutput output;
    private final Map<Identifier,List<Identifier>> descriptions = new LinkedHashMap<>();

    protected ParticleDescriptionProvider(PackOutput output) { this.output = output; }
    protected abstract void addDescriptions();
    protected final void sprite(Identifier id, Identifier texture) { spriteSet(id, List.of(texture)); }
    protected final void spriteSet(Identifier id, List<Identifier> textures) {
        if (textures.isEmpty() || textures.size() > 256 || descriptions.putIfAbsent(id, List.copyOf(textures)) != null)
            throw new IllegalArgumentException("Invalid or duplicate particle " + id);
    }

    public String getName() { return "Particle Descriptions"; }

    public final CompletableFuture<?> run(CachedOutput cache) {
        descriptions.clear();
        addDescriptions();
        var paths = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "particles");
        var writes = new ArrayList<CompletableFuture<?>>();
        descriptions.forEach((id, textures) -> {
            var frames = new JsonArray();
            for (var texture : textures) {
                frames.add(texture.toString());
                if (!texture.getNamespace().equals("minecraft"))
                    cache.file(id, "textures", Path.of("assets", texture.getNamespace(), "textures/particle", texture.getPath()+".png"));
            }
            var json = new JsonObject();
            json.add("textures", frames);
            writes.add(DataProvider.saveStable(cache, json, paths.json(id)));
        });
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }
}
