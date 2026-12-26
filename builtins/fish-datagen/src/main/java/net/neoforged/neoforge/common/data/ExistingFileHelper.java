package net.neoforged.neoforge.common.data;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.data.PackOutput;

/** References are relative to a resource root, e.g. data/example/links/a.json. */
public final class ExistingFileHelper {
    private final List<Path> roots;
    private final Set<Path> required = ConcurrentHashMap.newKeySet();

    public ExistingFileHelper(List<Path> roots) { this.roots = List.copyOf(roots); }

    public void require(Path relative) {
        Path path = relative.normalize();
        if (path.isAbsolute() || path.startsWith("..") || path.toString().isEmpty())
            throw new IllegalArgumentException("Invalid reference " + relative);
        required.add(path);
    }

    public void validate(PackOutput output, Set<Path> generated) {
        for (Path path : required) {
            if (!generated.contains(output.root().resolve(path))
                    && roots.stream().noneMatch(root -> Files.isRegularFile(root.resolve(path))))
                throw new IllegalStateException("Missing resource " + path);
        }
    }
}
