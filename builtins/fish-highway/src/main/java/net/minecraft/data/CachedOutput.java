package net.minecraft.data;

import com.google.common.hash.HashCode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.util.FileUtil;
import java.util.List;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.minecraft.resources.Identifier;

public interface CachedOutput {
    CachedOutput NO_CACHE = (path, input, hash) -> {
        FileUtil.createDirectoriesSafe(path.getParent());
        Files.write(path, input);
    };

    void writeIfNeeded(Path path, byte[] input, HashCode hash) throws IOException;

    default CachedOutput withConditions(List<ICondition> conditions) { return this; }
    default void file(Identifier source, String field, Path path) {}
    default void registry(Identifier source, String field, String registry, Identifier id, boolean tag, boolean optional) {}
    default void item(Identifier source, String field, Identifier id) {
        registry(source, field, "item", id, false, false);
    }
}
