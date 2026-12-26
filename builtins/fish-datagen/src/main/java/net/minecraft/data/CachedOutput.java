package net.minecraft.data;

import java.nio.file.Path;

@FunctionalInterface
public interface CachedOutput {
    void writeIfNeeded(Path path, byte[] bytes);
}
