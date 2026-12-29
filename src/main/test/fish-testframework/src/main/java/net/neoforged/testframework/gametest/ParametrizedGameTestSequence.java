package net.neoforged.testframework.gametest;

import java.util.function.*;
import net.minecraft.gametest.framework.*;

public final class ParametrizedGameTestSequence<T> {
    private final ExtendedSequence sequence;
    private T value;
    private boolean ready;

    ParametrizedGameTestSequence(ExtendedSequence sequence, Supplier<T> source) {
        this.sequence = sequence;
        sequence.thenExecute(() -> {
            value = source.get();
            ready = true;
        });
    }

    private T current() {
        if (!ready) throw new IllegalStateException("Sequence value requested before its step");
        return value;
    }

    public ParametrizedGameTestSequence<T> thenIdle(int ticks) {
        sequence.thenIdle(ticks);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenWaitUntil(Runnable action) {
        sequence.thenWaitUntil(action);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenWaitUntil(Consumer<T> action) {
        sequence.thenWaitUntil(() -> action.accept(current()));
        return this;
    }
    public ParametrizedGameTestSequence<T> thenWaitUntil(long ticks, Runnable action) {
        sequence.thenWaitUntil(ticks, action);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenWaitUntil(long ticks, Consumer<T> action) {
        sequence.thenWaitUntil(ticks, () -> action.accept(current()));
        return this;
    }
    public ParametrizedGameTestSequence<T> thenExecute(Runnable action) {
        sequence.thenExecute(action);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenExecute(Consumer<T> action) {
        sequence.thenExecute(() -> action.accept(current()));
        return this;
    }
    public ParametrizedGameTestSequence<T> thenExecuteAfter(int ticks, Runnable action) {
        sequence.thenExecuteAfter(ticks, action);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenExecuteAfter(int ticks, Consumer<T> action) {
        sequence.thenExecuteAfter(ticks, () -> action.accept(current()));
        return this;
    }
    public ParametrizedGameTestSequence<T> thenExecuteFor(int ticks, Runnable action) {
        sequence.thenExecuteFor(ticks, action);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenExecuteFor(int ticks, Consumer<T> action) {
        sequence.thenExecuteFor(ticks, () -> action.accept(current()));
        return this;
    }
    public <R> ParametrizedGameTestSequence<R> thenMap(Function<T,R> mapper) {
        return sequence.thenMap(() -> mapper.apply(current()));
    }
    public <R> ParametrizedGameTestSequence<R> thenMap(Supplier<R> source) { return sequence.thenMap(source); }
    public <R> ParametrizedGameTestSequence<R> thenMapAfter(int ticks, Function<T,R> mapper) {
        return thenIdle(ticks).thenMap(mapper);
    }
    public <R> ParametrizedGameTestSequence<R> thenMapAfter(int ticks, Supplier<R> source) {
        return thenIdle(ticks).thenMap(source);
    }
    public ParametrizedGameTestSequence<T> thenSequence(Consumer<ParametrizedGameTestSequence<T>> steps) {
        steps.accept(this);
        return this;
    }
    public ParametrizedGameTestSequence<T> thenSequence(BiConsumer<ParametrizedGameTestSequence<T>,Supplier<T>> steps) {
        steps.accept(this, this::current);
        return this;
    }
    public <R> ParametrizedGameTestSequence<R> thenMapToSequence(
            BiFunction<ParametrizedGameTestSequence<T>,Supplier<T>,ParametrizedGameTestSequence<R>> steps) {
        return thenMapToSequence(source -> steps.apply(this, source));
    }
    public <R> ParametrizedGameTestSequence<R> thenMapToSequence(Function<Supplier<T>,ParametrizedGameTestSequence<R>> steps) {
        var result = steps.apply(this::current);
        if (result.sequence != sequence) sequence.thenWaitUntil(() -> {
            if (!result.ready) throw new GameTestAssertException("Waiting for sequence result");
        });
        return sequence.thenMap(result::current);
    }
    public GameTestSequence.Condition thenTrigger() { return sequence.thenTrigger(); }
    public void thenFail(Function<T,? extends RuntimeException> failure) { sequence.thenFail(() -> failure.apply(current())); }
    public void thenFail(Supplier<? extends RuntimeException> failure) { sequence.thenFail(failure); }
    public void thenSucceed() { sequence.thenSucceed(); }
}
