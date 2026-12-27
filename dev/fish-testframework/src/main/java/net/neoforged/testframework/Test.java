package net.neoforged.testframework;

import net.minecraft.gametest.framework.GameTestInstance;

public interface Test {
    enum Result { NOT_PROCESSED, PASSED, FAILED }
    record Status(Result result,String message) {}
    String id();
    Status status();
    boolean enabled();
    GameTestInstance asGameTest();
}
