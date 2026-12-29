package net.minecraft.data;

import java.nio.file.Path;
import java.util.Objects;
import net.minecraft.resources.Identifier;

public final class PackOutput {
    public enum Target { DATA_PACK, RESOURCE_PACK }

    private final Path root;
    private final String modId;

    public PackOutput(Path root) {
        this(root, null);
    }

    public PackOutput(Path root, String modId) {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        if (modId != null && (modId.isEmpty() || !Identifier.isValidNamespace(modId))) {
            throw new IllegalArgumentException("Invalid mod id: " + modId);
        }
        this.modId = modId;
    }

    public Path root() { return root; }
    public Path getOutputFolder() { return root; }
    public Path getOutputFolder(Target target) { return root.resolve(target == Target.DATA_PACK ? "data" : "assets"); }

    public String getModId() { return modId; }

    public String getModIdOrThrow() {
        if (modId == null) {
            throw new IllegalStateException("PackOutput does not have a mod id");
        }
        return modId;
    }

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
        return new PackOutput(subRoot, modId);
    }

    public PathProvider createPathProvider(Target target, String kind) {
        return new PathProvider(getOutputFolder(target), kind);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PackOutput other && root.equals(other.root) && Objects.equals(modId, other.modId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(root, modId);
    }

    @Override
    public String toString() {
        return modId == null ? "PackOutput[" + root + "]" : "PackOutput[" + modId + "@" + root + "]";
    }

    public record PathProvider(Path base, String kind) {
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
