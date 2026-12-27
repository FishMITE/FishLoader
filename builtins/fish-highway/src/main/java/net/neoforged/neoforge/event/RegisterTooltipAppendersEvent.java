package net.neoforged.neoforge.event;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponentType;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.common.tooltip.*;
import org.moddedmite.fishloader.api.event.ModEvents;
import static net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE;

public final class RegisterTooltipAppendersEvent extends Event implements IModBusEvent {
    private record Entry(DataComponentType<?> type, DataComponentType<?> anchor, int position, TooltipAppender fn) {}
    private static final class Plan {
        final Map<TooltipLocation, List<TooltipAppender>> locations = new EnumMap<>(TooltipLocation.class);
        final List<Entry> entries = new ArrayList<>();
        boolean closed;

        void sort() {
            var pending = new ArrayList<>(entries);
            entries.clear();
            for (var e : pending) {
                if (e.anchor != null && pending.stream().noneMatch(a -> a.type == e.anchor))
                    throw new IllegalArgumentException("Missing tooltip anchor " + DATA_COMPONENT_TYPE.getKey(e.anchor));
            }
            while (!pending.isEmpty()) {
                var next = pending.stream().filter(e -> pending.stream().noneMatch(a ->
                        (a.anchor == e.type && a.position < 0) || (e.anchor == a.type && e.position > 0)))
                        .min(Comparator.comparingInt(e -> e.anchor == null ? e.position : 0))
                        .orElseThrow(() -> new IllegalArgumentException("Tooltip ordering cycle " + pending));
                pending.remove(next);
                entries.add(next);
            }
        }
    }
    private static Plan active = new Plan();
    private final Plan plan;
    private RegisterTooltipAppendersEvent(Plan plan) { this.plan = plan; }
    public static void install() {
        if (active.closed) throw new IllegalStateException("Tooltip appenders installed");
        var next = new Plan();
        try {
            ModEvents.broadcast(() -> new RegisterTooltipAppendersEvent(next));
        } finally {
            next.closed = true;
        }
        next.sort();
        active = next;
    }
    private void checkOpen() {
        if (plan.closed) throw new IllegalStateException("Tooltip registration closed");
    }
    public void registerAppender(TooltipLocation location, TooltipAppender fn) {
        checkOpen();
        plan.locations.computeIfAbsent(location, k -> new ArrayList<>()).add(Objects.requireNonNull(fn));
    }
    private void add(DataComponentType<?> type, DataComponentType<?> anchor, int position, TooltipAppender fn) {
        checkOpen();
        if (DATA_COMPONENT_TYPE.getKey(Objects.requireNonNull(type)) == null)
            throw new IllegalArgumentException("Unregistered tooltip component " + type);
        plan.entries.add(new Entry(type, anchor, position, Objects.requireNonNull(fn)));
    }
    public void registerComponentAppenderBeforeAll(DataComponentType<?> type, TooltipAppender fn) {
        add(type, null, -1, fn);
    }
    public void registerComponentAppenderBeforeAll(Supplier<? extends DataComponentType<?>> type, TooltipAppender fn) {
        registerComponentAppenderBeforeAll(type.get(), fn);
    }
    public void registerComponentAppenderBefore(DataComponentType<?> type, DataComponentType<?> anchor, TooltipAppender fn) {
        add(type, Objects.requireNonNull(anchor), -1, fn);
    }
    public void registerComponentAppenderBefore(Supplier<? extends DataComponentType<?>> type, DataComponentType<?> anchor, TooltipAppender fn) {
        registerComponentAppenderBefore(type.get(), anchor, fn);
    }
    public void registerComponentAppenderAfterAll(DataComponentType<?> type, TooltipAppender fn) {
        add(type, null, 1, fn);
    }
    public void registerComponentAppenderAfterAll(Supplier<? extends DataComponentType<?>> type, TooltipAppender fn) {
        registerComponentAppenderAfterAll(type.get(), fn);
    }
    public void registerComponentAppenderAfter(DataComponentType<?> type, DataComponentType<?> anchor, TooltipAppender fn) {
        add(type, Objects.requireNonNull(anchor), 1, fn);
    }
    public void registerComponentAppenderAfter(Supplier<? extends DataComponentType<?>> type, DataComponentType<?> anchor, TooltipAppender fn) {
        registerComponentAppenderAfter(type.get(), anchor, fn);
    }
    public static void append(TooltipLocation location, ItemStack stack, TooltipContext context, List<String> lines) {
        for (var fn : active.locations.getOrDefault(location, List.of())) fn.append(stack, context, lines::add);
        if (location == TooltipLocation.POST_CUSTOM) {
            for (var e : active.entries)
                if (context.shows(e.type) && stack.has(e.type)) e.fn.append(stack, context, lines::add);
        }
    }
}
