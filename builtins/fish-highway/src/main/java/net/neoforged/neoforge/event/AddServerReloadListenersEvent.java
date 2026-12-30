package net.neoforged.neoforge.event;

import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.resource.ListenerKey;
import static net.neoforged.neoforge.resource.NeoForgeReloadListeners.DATA_MAPS;

/** Fired on NeoForge.EVENT_BUS with the pending server tags already available. */
public final class AddServerReloadListenersEvent extends SortedReloadListenerEvent {
    private final ReloadableServerResources resources;
    private final Set<Identifier> retained;

    private AddServerReloadListenersEvent(ReloadableServerResources resources, Set<Identifier> retained) {
        this.resources = resources;
        this.retained = retained;
    }

    public <T extends PreparableReloadListener> void addRetainedListener(ListenerKey<T> key, T listener) {
        addListener(key.getListenerId(), listener);
        retained.add(key.getListenerId());
    }

    public ReloadableServerResources getServerResources() { return resources; }
    public ICondition.IContext getConditionContext() { return resources.getConditionContext(); }

    public static Map<Identifier, PreparableReloadListener> collect(ReloadableServerResources resources,
            Set<Identifier> retained, net.neoforged.neoforge.registries.DataMapLoader maps, Consumer<AddServerReloadListenersEvent> post, List<String> trace) {
        var event = new AddServerReloadListenersEvent(resources, retained);
        event.addRetainedListener(net.neoforged.neoforge.resource.NeoForgeReloadListeners.DATA_MAPS_KEY, maps);
        try { post.accept(event); }
        finally { event.closeRegistration(); }
        var order = event.sorted(DATA_MAPS);
        order.keySet().forEach(id -> trace.add(id + " after " + event.dependencies.get(id)));
        return order;
    }
}
