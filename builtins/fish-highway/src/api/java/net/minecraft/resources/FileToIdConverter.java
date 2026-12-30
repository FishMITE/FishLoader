package net.minecraft.resources;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;

import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import net.neoforged.neoforge.common.extensions.FileToIdConverterExtension;

public record FileToIdConverter(String prefix, String extension) implements FileToIdConverterExtension {
    public static FileToIdConverter json(String prefix) {
        return new FileToIdConverter(prefix, ".json");
    }

    public static FileToIdConverter registry(ResourceKey<? extends Registry<?>> registry) {
        var id = registry.identifier();
        return json(id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
                ? id.getPath() : id.getNamespace() + "/" + id.getPath());
    }

    public Identifier idToFile(Identifier id) {
        return id.withPath(this.prefix + "/" + id.getPath() + this.extension);
    }

    public Identifier fileToId(Identifier file) {
        String path = file.getPath();
        return file.withPath(path.substring(this.prefix.length() + 1, path.length() - this.extension.length()));
    }

    public boolean extensionMatches(Identifier id) {
        return id.getPath().endsWith(this.extension);
    }

    public boolean prefixMatches(Identifier id) {
        return id.getPath().startsWith(this.prefix);
    }

    public boolean matches(Identifier id) {
        return this.prefixMatches(id) && this.extensionMatches(id);
    }

    private ResourceManager.Selector extensionSelector() {
        return this::extensionMatches;
    }

    public Map<Identifier, Resource> listMatchingResources(ResourceManager manager) {
        return manager.listResources(this.prefix, this.extensionSelector());
    }

    public Map<Identifier, List<Resource>> listMatchingResourceStacks(ResourceManager manager) {
        return manager.listResourceStacks(this.prefix, this.extensionSelector());
    }
}
