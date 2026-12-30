package net.minecraft.server;

import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.resource.ContextAwareReloadListener;
import net.neoforged.neoforge.resource.ListenerKey;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

/** Only listeners that completed successfully can be queried by a later listener. */
public final class ReloadableServerResources {
    private net.minecraft.world.item.crafting.RecipeManager recipes;
    private Map<String,String> details = Map.of();
    private net.minecraft.core.Registry<net.minecraft.world.level.storage.loot.LootTable> lootTables;
    private ReloadableRegistries.Holder reloadableRegistries = ReloadableRegistries.Holder.EMPTY;

    public void installLootTables(net.minecraft.core.Registry<net.minecraft.world.level.storage.loot.LootTable> tables) {
        this.lootTables = Objects.requireNonNull(tables);
    }

    public void installReloadableRegistries(ReloadableRegistries.Holder holder) {
        this.reloadableRegistries = Objects.requireNonNull(holder);
    }

    public ReloadableRegistries.Holder reloadableRegistries() {
        return reloadableRegistries;
    }

    public net.minecraft.core.RegistryAccess registries() { return registries; }

    public net.minecraft.core.HolderLookup.Provider fullRegistries() {
        return reloadableRegistries != ReloadableRegistries.Holder.EMPTY
                ? reloadableRegistries.lookup()
                : registries;
    }

    public net.minecraft.core.Registry<net.minecraft.world.level.storage.loot.LootTable> lootTables() {
        return lootTables;
    }

    public net.minecraft.world.level.storage.loot.LootTable getLootTable(
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> key) {
        return lootTables == null ? null : lootTables.getValue(key.identifier());
    }

    public void installRecipes(net.minecraft.world.item.crafting.RecipeManager recipes, Map<String,String> details) {
        if (this.recipes != null) throw new IllegalStateException("Recipes already installed");
        this.recipes = Objects.requireNonNull(recipes);
        this.details = Map.copyOf(details);
    }

    public net.minecraft.world.item.crafting.RecipeManager getRecipeManager() {
        if (recipes == null) throw new IllegalStateException("Recipes not prepared yet");
        return recipes;
    }

    public Map<String,String> recipeDetails() { return details; }

    private final List<String> trace = new ArrayList<>();
    public List<String> listenerOrder() { return List.copyOf(trace); }
    private final ICondition.IContext conditions;
    private List<net.minecraft.core.Registry.PendingTags<?>> postponedTags;
    private List<net.minecraft.core.component.DataComponentInitializers.PendingComponents<?>> components;
    private Runnable bindDefaults;
    private net.minecraft.core.RegistryAccess registries;
    private Consumer<net.neoforged.bus.api.Event> events;

    public void updateComponentsAndStaticRegistryTags() {
        if (events == null) throw new IllegalStateException("Already applied");
        var post = events;
        events = null;
        var tags = postponedTags;
        var pending = components;
        var bind = bindDefaults;
        bindDefaults = null;
        postponedTags = null;
        components = null;
        tags.forEach(net.minecraft.core.Registry.PendingTags::apply);
        post.accept(new net.neoforged.neoforge.event.TagsUpdatedEvent.ServerDataLoad(this, registries));
        pending.forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
        bind.run();
        post.accept(new net.neoforged.neoforge.event.DefaultDataComponentsBoundEvent(false, false));
    }

    private final Map<Identifier, PreparableReloadListener> completed = new HashMap<>();

    private ReloadableServerResources(ICondition.IContext conditions) { this.conditions = conditions; }

    public static ReloadableServerResources current() { return HighwayResourceReload.serverResources(); }
    public ICondition.IContext getConditionContext() { return conditions; }

    @SuppressWarnings("unchecked")
    public <T extends PreparableReloadListener> T getListener(ListenerKey<T> key) {
        var result = completed.get(key.getListenerId());
        if (result == null) throw new IllegalArgumentException("Missing or unfinished retained listener " + key);
        return (T) result;
    }

    public static ReloadableServerResources prepare(ResourceManager manager, ICondition.IContext conditions,
            net.neoforged.neoforge.registries.DataMapLoader maps, Consumer<net.neoforged.bus.api.Event> post,
            List<net.minecraft.core.Registry.PendingTags<?>> tags, net.minecraft.core.RegistryAccess registries,
            List<net.minecraft.core.component.DataComponentInitializers.PendingComponents<?>> components, Runnable bindDefaults,
            ReloadableServerResources previous) throws IOException {
        var next = new ReloadableServerResources(conditions);
        next.postponedTags = List.copyOf(tags);
        next.registries = registries;
        next.components = components;
        next.bindDefaults = bindDefaults;
        next.events = post;
        var retained = new HashSet<Identifier>();
        var order = AddServerReloadListenersEvent.collect(next, retained, maps, post::accept, next.trace);
        if (previous != null) {
            var live = Collections.newSetFromMap(new IdentityHashMap<PreparableReloadListener, Boolean>());
            live.addAll(previous.completed.values());
            order.forEach((id, listener) -> {
                if (live.contains(listener)) throw new IllegalArgumentException("Reused active reload listener " + id);
            });
        }
        for (var entry : order.entrySet()) {
            var id = entry.getKey();
            try {
                var listener = entry.getValue();
                if (listener instanceof ContextAwareReloadListener aware) aware.reloadWithContext(manager, conditions);
                else listener.reload(manager);
                if (retained.contains(id)) next.completed.put(id, listener);
            } catch (IOException | RuntimeException error) {
                next.completed.clear();
                throw new IOException("Reload listener " + id + " failed: " + error.getMessage(), error);
            }
        }
        return next;
    }
}
