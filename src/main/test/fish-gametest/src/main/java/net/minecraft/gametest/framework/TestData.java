package net.minecraft.gametest.framework;

import java.util.*;
import net.minecraft.resources.Identifier;

/** A null template selects a server-only test without a world fixture. */
public record TestData(Identifier environment, GameTestTemplate template, Set<String> groups,
                       int setupTicks, int timeoutTicks, int rotationSteps, boolean required,
                       boolean manualOnly, int attempts, int requiredSuccesses) {
    public static final Identifier DEFAULT = Identifier.parse("fish-gametest:default");

    public TestData {
        Objects.requireNonNull(environment);
        groups = Set.copyOf(groups);
        if (setupTicks < 0 || timeoutTicks < 1 || rotationSteps < 0 || rotationSteps > 3
                || requiredSuccesses < 1 || requiredSuccesses > attempts)
            throw new IllegalArgumentException("Invalid tick, rotation or attempt settings");
    }

    public TestData(GameTestTemplate template, int timeoutTicks) {
        this(DEFAULT, template, Set.of(), 0, timeoutTicks, 0, true, false, 1, 1);
    }
}
