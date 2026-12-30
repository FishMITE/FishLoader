package net.minecraft.data;

import java.nio.file.Path;
import java.util.List;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.minecraft.resources.Identifier;

@FunctionalInterface
public interface CachedOutput {
    CachedOutput NO_CACHE = (path, bytes) -> {
        try {
            java.nio.file.Files.createDirectories(path.getParent());
            java.nio.file.Files.write(path, bytes);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    };

    void writeIfNeeded(Path path, byte[] bytes);
    default CachedOutput withConditions(List<ICondition> conditions) { return this; }
    default void file(Identifier source, String field, Path path) {}
    default void file(ExistingFileHelper files, Identifier source, String field, Path path) {
        files.require(path);
    }
    default void registry(Identifier source, String field, String registry, Identifier id, boolean tag, boolean optional) {}
    default void item(Identifier source, String field, Identifier id) {
        registry(source, field, "item", id, false, false);
    }
}
