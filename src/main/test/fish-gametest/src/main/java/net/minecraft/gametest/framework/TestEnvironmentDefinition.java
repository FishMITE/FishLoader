package net.minecraft.gametest.framework;

import net.minecraft.WorldServer;

@FunctionalInterface
public interface TestEnvironmentDefinition {
    /** Called once per batch. Return an action that restores the previous environment. */
    AutoCloseable setup(WorldServer level) throws Exception;
}
