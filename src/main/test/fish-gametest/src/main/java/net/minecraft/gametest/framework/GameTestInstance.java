package net.minecraft.gametest.framework;

import java.util.Objects;
import java.util.function.Consumer;

public record GameTestInstance(TestData data, Consumer<GameTestHelper> function, Consumer<Throwable> finished) {
    public GameTestInstance {
        Objects.requireNonNull(data);
        Objects.requireNonNull(function);
        Objects.requireNonNull(finished);
    }
    public GameTestInstance(TestData data, Consumer<GameTestHelper> function) {
        this(data, function, failure -> {});
    }
}
