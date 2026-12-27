package net.minecraft.data;

import java.nio.file.Path;
import net.minecraft.resources.Identifier;

public record PackOutput(Path root) {
    public enum Target { DATA_PACK, RESOURCE_PACK }
    public PackOutput { root = root.toAbsolutePath().normalize(); }
    public Path getOutputFolder() { return root; }
    public Path getOutputFolder(Target target) { return root.resolve(target == Target.DATA_PACK ? "data" : "assets"); }
    public PathProvider createPathProvider(Target target, String kind) {
        return new PathProvider(getOutputFolder(target),kind);
    }
    public record PathProvider(Path base, String kind) {
        public Path json(Identifier id) { return file(id,"json"); }
        public Path file(Identifier id, String extension) {
            Path namespace = base.resolve(id.getNamespace()).normalize();
            Path path = namespace.resolve(kind).resolve(id.getPath()+"."+extension).normalize();
            if (!namespace.startsWith(base) || namespace.equals(base) || !path.startsWith(namespace))
                throw new IllegalArgumentException("Unsafe resource " + id);
            return path;
        }
    }
}
