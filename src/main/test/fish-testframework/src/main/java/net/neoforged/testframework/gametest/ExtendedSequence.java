package net.neoforged.testframework.gametest;

import java.util.function.*;
import net.minecraft.gametest.framework.*;

public final class ExtendedSequence extends GameTestSequence {
    public ExtendedSequence(GameTestHelper helper) { super(helper); }
    public <T> ParametrizedGameTestSequence<T> thenMap(Supplier<T> source) {
        return new ParametrizedGameTestSequence<>(this, source);
    }
    public ExtendedSequence thenSequence(Consumer<ExtendedSequence> steps) {
        steps.accept(this);
        return this;
    }
    @Override public ExtendedSequence thenIdle(int ticks) {
        super.thenIdle(ticks);
        return this;
    }
    @Override public ExtendedSequence thenWaitUntil(Runnable action) {
        super.thenWaitUntil(action);
        return this;
    }
    @Override public ExtendedSequence thenWaitUntil(long ticks, Runnable action) {
        super.thenWaitUntil(ticks, action);
        return this;
    }
    @Override public ExtendedSequence thenExecute(Runnable action) {
        super.thenExecute(action);
        return this;
    }
    @Override public ExtendedSequence thenExecuteAfter(int ticks, Runnable action) {
        super.thenExecuteAfter(ticks, action);
        return this;
    }
    @Override public ExtendedSequence thenExecuteFor(int ticks, Runnable action) {
        super.thenExecuteFor(ticks, action);
        return this;
    }
}
