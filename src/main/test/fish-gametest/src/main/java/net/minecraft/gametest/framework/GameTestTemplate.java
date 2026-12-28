package net.minecraft.gametest.framework;

import java.util.Objects;
import java.util.function.Consumer;

public record GameTestTemplate(int width, int height, int depth, boolean floor, Consumer<GameTestHelper> build) {
    public GameTestTemplate {
        if (width < 1 || depth < 1 || height < 1 || width > 32 || depth > 32 || height > 48)
            throw new IllegalArgumentException("Expected template within 32x48x32");
        Objects.requireNonNull(build);
    }

    public static GameTestTemplate empty(int width, int height, int depth, boolean floor) {
        return new GameTestTemplate(width, height, depth, floor, helper -> {});
    }
}
