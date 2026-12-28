package net.minecraft.world.entity.ai.behavior.declarative;

import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.kinds.Applicative;
import com.mojang.datafixers.kinds.Const;
import com.mojang.datafixers.kinds.IdF;
import com.mojang.datafixers.kinds.K1;
import com.mojang.datafixers.kinds.OptionalBox;
import com.mojang.datafixers.util.Function3;
import com.mojang.datafixers.util.Function4;
import com.mojang.datafixers.util.Unit;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

/** A typed expression evaluated against the current brain. A null result short-circuits the enclosing group. */
public final class BehaviorBuilder<E extends EntityLivingBase, M> implements App<BehaviorBuilder.Mu<E>, M> {
    public static final class Mu<E extends EntityLivingBase> implements K1 {}

    @FunctionalInterface
    private interface Evaluate<E, T> {
        T run(WorldServer level, E body, long time);
    }

    private final Evaluate<E, M> evaluate;
    private final Set<MemoryModuleType<?>> memories;
    private final Supplier<String> description;

    private BehaviorBuilder(Evaluate<E, M> evaluate, Set<MemoryModuleType<?>> memories, Supplier<String> description) {
        this.evaluate = evaluate;
        this.memories = memories;
        this.description = description;
    }

    @SafeVarargs
    private static <E extends EntityLivingBase, R> BehaviorBuilder<E, R> group(
            Evaluate<E, R> evaluate, BehaviorBuilder<E, ?>... inputs) {
        var required = new HashSet<MemoryModuleType<?>>();
        for (var input : inputs) required.addAll(input.memories);
        return new BehaviorBuilder<>(evaluate, Set.copyOf(required),
                () -> java.util.Arrays.toString(inputs));
    }

    @Override public String toString() { return description.get(); }

    public static <E extends EntityLivingBase, M> BehaviorBuilder<E, M> unbox(App<BehaviorBuilder.Mu<E>, M> box) {
        return (BehaviorBuilder<E, M>)box;
    }

    public static <E extends EntityLivingBase> BehaviorBuilder.Instance<E> instance() {
        return new BehaviorBuilder.Instance<>();
    }

    public static <E extends EntityLivingBase> OneShot<E> create(Function<BehaviorBuilder.Instance<E>, ? extends App<BehaviorBuilder.Mu<E>, Trigger<E>>> builder) {
        var expression = unbox(builder.apply(instance()));
        return new OneShot<>() {
            @Override public boolean trigger(WorldServer level, E body, long time) {
                var action = expression.evaluate.run(level, body, time);
                return action != null && action.trigger(level, body, time);
            }
            @Override public Set<MemoryModuleType<?>> getRequiredMemories() { return expression.memories; }
            @Override public String debugString() { return "OneShot[" + expression + "]"; }
            @Override public String toString() { return debugString(); }
        };
    }

    public static <E extends EntityLivingBase> OneShot<E> sequence(Trigger<? super E> first, OneShot<? super E> second) {
        return create(i -> i.group(i.ifTriggered(first), i.ifTriggered(second))
                .apply(i, (a, b) -> (level, body, time) -> true));
    }

    public static <E extends EntityLivingBase> OneShot<E> triggerIf(Predicate<E> predicate, OneShot<? super E> behavior) {
        return sequence(triggerIf(predicate), behavior);
    }

    public static <E extends EntityLivingBase> OneShot<E> triggerIf(Predicate<E> predicate) {
        return create(i -> i.point((level, body, timestamp) -> predicate.test(body)));
    }

    public static <E extends EntityLivingBase> OneShot<E> triggerIf(BiPredicate<WorldServer, E> predicate) {
        return create(i -> i.point((level, body, timestamp) -> predicate.test(level, body)));
    }

    public static final class Instance<E extends EntityLivingBase> implements Applicative<BehaviorBuilder.Mu<E>, BehaviorBuilder.Instance.Mu<E>> {
        public <Value> Optional<Value> tryGet(MemoryAccessor<OptionalBox.Mu, Value> box) {
            return OptionalBox.unbox(box.value());
        }

        public <Value> Value get(MemoryAccessor<IdF.Mu, Value> box) {
            return IdF.get(box.value());
        }

        public <Value> BehaviorBuilder<E, MemoryAccessor<OptionalBox.Mu, Value>> registered(MemoryModuleType<Value> memory) {
            return memory(new MemoryCondition.Registered<>(memory));
        }

        public <Value> BehaviorBuilder<E, MemoryAccessor<IdF.Mu, Value>> present(MemoryModuleType<Value> memory) {
            return memory(new MemoryCondition.Present<>(memory));
        }

        public <Value> BehaviorBuilder<E, MemoryAccessor<Const.Mu<Unit>, Value>> absent(MemoryModuleType<Value> memory) {
            return memory(new MemoryCondition.Absent<>(memory));
        }

        private static final class Mu<E extends EntityLivingBase> implements Applicative.Mu {}

        private <F extends K1, V> BehaviorBuilder<E, MemoryAccessor<F, V>> memory(MemoryCondition<F, V> condition) {
            return new BehaviorBuilder<>((level, body, time) -> {
                var brain = Brain.of(body);
                var value = brain.getMemoryInternal(condition.memory());
                return value == null ? null : condition.createAccessor(brain, value);
            }, Set.of(condition.memory()), () -> condition.toString());
        }

        public BehaviorBuilder<E, Unit> ifTriggered(Trigger<? super E> trigger) {
            var required = trigger instanceof OneShot<?> shot ? shot.getRequiredMemories() : Set.<MemoryModuleType<?>>of();
            return new BehaviorBuilder<>((level, body, time) -> trigger.trigger(level, body, time) ? Unit.INSTANCE : null,
                    required, trigger::toString);
        }

        @Override public <A> BehaviorBuilder<E, A> point(A value) {
            return point(() -> String.valueOf(value), value);
        }

        public <A> BehaviorBuilder<E, A> point(Supplier<String> debug, A value) {
            return new BehaviorBuilder<>((level, body, time) -> value, Set.of(), debug);
        }

        @Override public <T, R> BehaviorBuilder<E, R> map(Function<? super T, ? extends R> fn, App<BehaviorBuilder.Mu<E>, T> input) {
            var source = unbox(input);
            return new BehaviorBuilder<>((level, body, time) -> {
                var value = source.evaluate.run(level, body, time);
                return value == null ? null : fn.apply(value);
            }, source.memories, source.description);
        }

        @Override public <A, R> Function<App<BehaviorBuilder.Mu<E>, A>, App<BehaviorBuilder.Mu<E>, R>> lift1(
                App<BehaviorBuilder.Mu<E>, Function<A, R>> function) {
            var f = unbox(function);
            return input -> {
                var a = unbox(input);
                return BehaviorBuilder.group((level, body, time) -> {
                    var value = a.evaluate.run(level, body, time);
                    if (value == null) return null;
                    var fn = f.evaluate.run(level, body, time);
                    return fn == null ? null : fn.apply(value);
                }, a, f);
            };
        }

        @Override public <A, B, R> BehaviorBuilder<E, R> ap2(
                App<BehaviorBuilder.Mu<E>, BiFunction<A, B, R>> function,
                App<BehaviorBuilder.Mu<E>, A> aInput,
                App<BehaviorBuilder.Mu<E>, B> bInput) {
            var f = unbox(function);
            var a = unbox(aInput);
            var b = unbox(bInput);
            return BehaviorBuilder.group((level, body, time) -> {
                var aValue = a.evaluate.run(level, body, time);
                if (aValue == null) return null;
                var bValue = b.evaluate.run(level, body, time);
                if (bValue == null) return null;
                var fn = f.evaluate.run(level, body, time);
                return fn == null ? null : fn.apply(aValue, bValue);
            }, a, b, f);
        }

        @Override public <A, B, C, R> BehaviorBuilder<E, R> ap3(
                App<BehaviorBuilder.Mu<E>, Function3<A, B, C, R>> function,
                App<BehaviorBuilder.Mu<E>, A> aInput,
                App<BehaviorBuilder.Mu<E>, B> bInput,
                App<BehaviorBuilder.Mu<E>, C> cInput) {
            var f = unbox(function);
            var a = unbox(aInput);
            var b = unbox(bInput);
            var c = unbox(cInput);
            return BehaviorBuilder.group((level, body, time) -> {
                var aValue = a.evaluate.run(level, body, time);
                if (aValue == null) return null;
                var bValue = b.evaluate.run(level, body, time);
                if (bValue == null) return null;
                var cValue = c.evaluate.run(level, body, time);
                if (cValue == null) return null;
                var fn = f.evaluate.run(level, body, time);
                return fn == null ? null : fn.apply(aValue, bValue, cValue);
            }, a, b, c, f);
        }

        @Override public <A, B, C, D, R> BehaviorBuilder<E, R> ap4(
                App<BehaviorBuilder.Mu<E>, Function4<A, B, C, D, R>> function,
                App<BehaviorBuilder.Mu<E>, A> aInput,
                App<BehaviorBuilder.Mu<E>, B> bInput,
                App<BehaviorBuilder.Mu<E>, C> cInput,
                App<BehaviorBuilder.Mu<E>, D> dInput) {
            var f = unbox(function);
            var a = unbox(aInput);
            var b = unbox(bInput);
            var c = unbox(cInput);
            var d = unbox(dInput);
            return BehaviorBuilder.group((level, body, time) -> {
                var aValue = a.evaluate.run(level, body, time);
                if (aValue == null) return null;
                var bValue = b.evaluate.run(level, body, time);
                if (bValue == null) return null;
                var cValue = c.evaluate.run(level, body, time);
                if (cValue == null) return null;
                var dValue = d.evaluate.run(level, body, time);
                if (dValue == null) return null;
                var fn = f.evaluate.run(level, body, time);
                return fn == null ? null : fn.apply(aValue, bValue, cValue, dValue);
            }, a, b, c, d, f);
        }
    }
}
