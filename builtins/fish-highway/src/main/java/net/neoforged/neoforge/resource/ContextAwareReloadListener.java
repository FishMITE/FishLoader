package net.neoforged.neoforge.resource;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;

/** The pending lookup is scoped to this listener's synchronous reload call. */
public abstract class ContextAwareReloadListener implements PreparableReloadListener {
    private final ScopedValue<ICondition.IContext> context = ScopedValue.newInstance();

    public final void reloadWithContext(ResourceManager manager, ICondition.IContext conditions) throws IOException {
        ScopedValue.where(context, conditions).call(() -> {
            reload(manager);
            return null;
        });
    }

    protected final ICondition.IContext getContext() { return context.orElse(ICondition.IContext.EMPTY); }
    protected final HolderLookup.Provider getRegistryLookup() { return (HolderLookup.Provider) getContext().registries(); }

    protected final ConditionalOps<JsonElement> makeConditionalOps() {
        return makeConditionalOps(JsonOps.INSTANCE);
    }

    protected final ConditionalOps<JsonElement> makeConditionalOps(DynamicOps<JsonElement> ops) {
        if (ops instanceof ConditionalOps<JsonElement> conditional) return conditional;
        return new ConditionalOps<>(ops, getRegistryLookup(), getContext());
    }
}
