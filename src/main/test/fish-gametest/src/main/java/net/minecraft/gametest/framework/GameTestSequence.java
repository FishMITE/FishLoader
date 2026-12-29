package net.minecraft.gametest.framework;

import java.util.ArrayDeque;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

/** Delays are measured from actual completion of the preceding step. */
public class GameTestSequence {
    protected final GameTestHelper helper;
    private final ArrayDeque<LongPredicate> steps = new ArrayDeque<>();
    private long start;
    private boolean scheduled;

    public GameTestSequence(GameTestHelper helper) { this.helper = helper; }

    private GameTestSequence step(LongPredicate action) {
        steps.add(action);
        if (!scheduled) {
            scheduled = true;
            start = helper.getTick();
            helper.runAfterDelay(0, this::advance);
        }
        return this;
    }

    private void advance() {
        while (!steps.isEmpty()) {
            if (!steps.element().test(helper.getTick() - start)) {
                helper.runAfterDelay(1, this::advance);
                return;
            }
            steps.remove();
            start = helper.getTick();
        }
        scheduled = false;
    }

    public GameTestSequence thenIdle(int ticks) {
        if (ticks < 0) throw new IllegalArgumentException("Negative delay");
        return step(elapsed -> elapsed >= ticks);
    }
    public GameTestSequence thenExecute(Runnable action) {
        return step(elapsed -> { action.run(); return true; });
    }
    public GameTestSequence thenExecuteAfter(int ticks, Runnable action) {
        return thenIdle(ticks).thenExecute(action);
    }
    public GameTestSequence thenExecuteFor(int ticks, Runnable action) {
        if (ticks < 0) throw new IllegalArgumentException("Negative duration");
        return step(elapsed -> {
            if (elapsed >= ticks) return true;
            action.run();
            return false;
        });
    }
    public GameTestSequence thenWaitUntil(Runnable assertion) { return waitFor(-1, assertion); }
    public GameTestSequence thenWaitUntil(long expected, Runnable assertion) {
        if (expected < 0) throw new IllegalArgumentException("Negative delay");
        return waitFor(expected, assertion);
    }
    private GameTestSequence waitFor(long expected, Runnable assertion) {
        return step(elapsed -> {
            try { assertion.run(); }
            catch (GameTestAssertException pending) {
                if (expected >= 0 && elapsed >= expected) throw pending;
                helper.retry(pending);
                return false;
            }
            if (expected >= 0 && elapsed != expected)
                helper.fail("Condition passed after " + elapsed + " ticks, expected " + expected);
            return true;
        });
    }
    public void thenSucceed() { thenExecute(helper::succeed); }
    public void thenFail(Supplier<? extends RuntimeException> failure) {
        thenExecute(() -> { throw failure.get(); });
    }
    public Condition thenTrigger() {
        var condition = new Condition();
        thenExecute(() -> condition.triggered = helper.getTick());
        return condition;
    }
    public final class Condition {
        private long triggered = -1;
        public void assertTriggeredThisTick() {
            helper.assertTrue(triggered == helper.getTick(), "Expected trigger at tick " + helper.getTick() + ", got " + triggered);
        }
    }
}
