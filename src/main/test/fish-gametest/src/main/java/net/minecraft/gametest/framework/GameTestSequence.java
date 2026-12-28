package net.minecraft.gametest.framework;

public final class GameTestSequence {
    private final GameTestHelper helper;
    private long at;
    GameTestSequence(GameTestHelper helper) { this.helper=helper; at=helper.getTick(); }
    public GameTestSequence thenIdle(int ticks) { at+=ticks; return this; }
    public GameTestSequence thenExecute(Runnable action) { helper.runAtTickTime(at,action); return this; }
    public void thenSucceed() { thenExecute(helper::succeed); }
}
