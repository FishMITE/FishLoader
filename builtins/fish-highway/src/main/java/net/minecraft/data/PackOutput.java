package net.minecraft.data;

import java.nio.file.Path;
import java.util.Objects;
import net.minecraft.resources.Identifier;

public class PackOutput implements net.neoforged.neoforge.common.extensions.PackOutputExtension {
    public enum Target { DATA_PACK, RESOURCE_PACK, REPORTS }

    private final Path root;

    public PackOutput(Path root) {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
    }

    public Path root() { return root; }
    public Path getOutputFolder() { return root; }
    public Path getOutputFolder(Target target) { return root.resolve(switch (target) { case DATA_PACK -> "data"; case RESOURCE_PACK -> "assets"; case REPORTS -> "reports"; }); }

    public PackOutput subpack(String relativePath) {
        Objects.requireNonNull(relativePath, "relativePath");
        Path rel = Path.of(relativePath);
        if (rel.isAbsolute()) {
            throw new IllegalArgumentException("Subpack path must be relative: " + relativePath);
        }
        Path subRoot = root.resolve(rel).normalize();
        if (!subRoot.startsWith(root) || subRoot.equals(root)) {
            throw new IllegalArgumentException("Unsafe subpack path: " + relativePath);
        }
        var output = new PackOutput(subRoot);
        return getModId() == null ? output : output.withModId(getModId());
    }

    public PathProvider createRegistryElementsPathProvider(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> key) {
        return createPathProvider(Target.DATA_PACK, net.minecraft.core.registries.Registries.elementsDirPath(key));
    }

    public PathProvider createRegistryComponentPathProvider(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> key) {
        return createPathProvider(Target.REPORTS, net.minecraft.core.registries.Registries.componentsDirPath(key));
    }

    public PathProvider createRegistryTagsPathProvider(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<?>> key) {
        return createPathProvider(Target.DATA_PACK, net.minecraft.core.registries.Registries.tagsDirPath(key));
    }

    public PathProvider createPathProvider(Target target, String kind) {
        return new PathProvider(getOutputFolder(target), kind);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PackOutput other && root.equals(other.root) && Objects.equals(getModId(), other.getModId());
    }

    @Override
    public int hashCode() {
        return Objects.hash(root, getModId());
    }

    @Override
    public String toString() {
        return getModId() == null ? "PackOutput[" + root + "]" : "PackOutput[" + getModId() + "@" + root + "]";
    }

    public record PathProvider(Path base, String kind) {
        public Path json(net.minecraft.resources.ResourceKey<?> key) { return json(key.identifier()); }
        public Path json(Identifier id) { return file(id, "json"); }
        public Path file(Identifier id, String extension) {
            Path namespace = base.resolve(id.getNamespace()).normalize();
            Path path = namespace.resolve(kind).resolve(id.getPath() + "." + extension).normalize();
            if (!namespace.startsWith(base) || namespace.equals(base) || !path.startsWith(namespace))
                throw new IllegalArgumentException("Unsafe resource " + id);
            return path;
        }
    }
}
