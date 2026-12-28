package net.neoforged.neoforge.event;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class RegisterGameTestsEvent extends Event implements IModBusEvent {
    public record Entry(String owner, Identifier id, GameTestInstance test) {}
    public record Registry(Map<Identifier, TestEnvironmentDefinition> environments, List<Entry> tests) {}

    private final String owner;
    private final Map<Identifier, TestEnvironmentDefinition> environments;
    private final Map<Identifier, Entry> tests;
    private boolean frozen;

    private RegisterGameTestsEvent(String owner, Map<Identifier, TestEnvironmentDefinition> environments,
                                   Map<Identifier, Entry> tests) {
        this.owner = owner;
        this.environments = environments;
        this.tests = tests;
    }

    public Identifier registerEnvironment(Identifier id, TestEnvironmentDefinition environment) {
        if (frozen) throw new IllegalStateException("Registration finished");
        if (environments.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(environment)) != null)
            throw new IllegalArgumentException("Duplicate environment " + id);
        return id;
    }

    public void registerTest(Identifier id, GameTestInstance test) {
        if (frozen) throw new IllegalStateException("Registration finished");
        var previous = tests.putIfAbsent(Objects.requireNonNull(id), new Entry(owner, id, Objects.requireNonNull(test)));
        if (previous != null) throw new IllegalArgumentException("Duplicate test " + id + " from " + previous.owner() + " and " + owner);
    }

    public void registerTest(Identifier id, TestData data, Consumer<GameTestHelper> body) {
        registerTest(id, new GameTestInstance(data, body));
    }

    public static Registry collect() {
        var environments = new TreeMap<Identifier, TestEnvironmentDefinition>();
        environments.put(TestData.DEFAULT, level -> () -> {});
        var tests = new TreeMap<Identifier, Entry>();
        var events = new ArrayList<RegisterGameTestsEvent>();
        try {
            ModEvents.broadcastWithOwner(owner -> {
                var event = new RegisterGameTestsEvent(owner, environments, tests);
                events.add(event);
                return event;
            });
        } finally {
            events.forEach(event -> event.frozen = true);
        }
        for (var entry : tests.values()) {
            var id = entry.test().data().environment();
            if (!environments.containsKey(id)) throw new IllegalArgumentException(entry.id() + " missing environment " + id);
        }
        return new Registry(Map.copyOf(environments), List.copyOf(tests.values()));
    }
}
