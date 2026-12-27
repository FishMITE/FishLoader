package net.neoforged.neoforge.event;

import java.util.*;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.neoforged.bus.api.Event;

/** Registration is confined to the thread dispatching the event. */
public abstract class SortedReloadListenerEvent extends Event {
    private final Map<Identifier, PreparableReloadListener> listeners = new LinkedHashMap<>();
    private final Map<PreparableReloadListener, Identifier> names = new IdentityHashMap<>();
    private final Map<Identifier, Set<Identifier>> predecessors = new LinkedHashMap<>();
    final Map<Identifier,List<Identifier>> dependencies = new LinkedHashMap<>();
    private Thread owner = Thread.currentThread();

    public final void addListener(Identifier key, PreparableReloadListener listener) {
        checkOpen();
        Objects.requireNonNull(key);
        Objects.requireNonNull(listener);
        if (key.getPath().isEmpty() || key.getNamespace().isEmpty())
            throw new IllegalArgumentException("Empty reload listener ID " + key);
        if (listeners.containsKey(key)) throw new IllegalArgumentException("Duplicate reload listener " + key);
        if (names.containsKey(listener))
            throw new IllegalArgumentException("Same reload listener instance for " + names.get(listener) + " and " + key);
        listeners.put(key, listener);
        names.put(listener, key);
        predecessors.put(key, new LinkedHashSet<>());
    }

    public final void addDependency(Identifier first, Identifier second) {
        checkOpen();
        if (!listeners.containsKey(first) || !listeners.containsKey(second))
            throw new IllegalArgumentException("Unknown reload listener in " + first + " -> " + second);
        predecessors.get(second).add(first);
    }

    public final Map<Identifier, PreparableReloadListener> getRegistry() {
        return Collections.unmodifiableMap(listeners);
    }

    @FunctionalInterface
    public interface NameLookup extends Function<PreparableReloadListener, Identifier> {}

    public final NameLookup getNameLookup() {
        return listener -> {
            var name = names.get(listener);
            if (name == null) throw new IllegalArgumentException("Unknown reload listener " + listener);
            return name;
        };
    }

    private void checkOpen() {
        if (owner != Thread.currentThread()) throw new IllegalStateException("Reload listener registration closed or off-thread");
    }

    final void closeRegistration() { owner = null; }

    /** Explicit predecessors of the built-in loader may run first. Everything else defaults to after it. */
    final Map<Identifier, PreparableReloadListener> sorted(Identifier builtin) {
        var ancestors = new HashSet<Identifier>();
        var pending = new ArrayDeque<Identifier>();
        pending.add(builtin);
        while (!pending.isEmpty()) {
            var id = pending.removeFirst();
            if (ancestors.add(id)) pending.addAll(predecessors.get(id));
        }
        var rank = new HashMap<Identifier, Integer>();
        var successors = new HashMap<Identifier, List<Identifier>>();
        var ready = new PriorityQueue<Identifier>(Comparator.comparingInt(rank::get));
        predecessors.forEach((id, required) -> {
            rank.put(id, rank.size());
            if (!ancestors.contains(id)) required.add(builtin);
            dependencies.put(id, List.copyOf(required));
            if (required.isEmpty()) ready.add(id);
            for (var parent : required) successors.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(id);
        });
        var order = new LinkedHashMap<Identifier, PreparableReloadListener>();
        while (!ready.isEmpty()) {
            var id = ready.remove();
            order.put(id, listeners.get(id));
            for (var child : successors.getOrDefault(id, List.of())) {
                var required = predecessors.get(child);
                required.remove(id);
                if (required.isEmpty()) ready.add(child);
            }
        }
        if (order.size() != listeners.size()) {
            // Follow remaining predecessors to extract a real cycle, excluding downstream nodes.
            var id = listeners.keySet().stream().filter(key -> !order.containsKey(key)).findFirst().orElseThrow();
            var path = new LinkedHashSet<Identifier>();
            while (path.add(id)) id = predecessors.get(id).iterator().next();
            var cycle = new ArrayList<Identifier>();
            while (!path.getLast().equals(id)) cycle.add(path.removeLast());
            cycle.add(id);
            cycle.addFirst(id);
            throw new IllegalArgumentException("Reload listener cycle: " +
                    String.join(" -> ", cycle.stream().map(Identifier::toString).toList()));
        }
        return Collections.unmodifiableMap(order);
    }
}
