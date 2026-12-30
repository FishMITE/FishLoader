/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.client.registries;

import java.util.LinkedHashSet;
import java.util.SequencedSet;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.RegistryManager;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class ClientRegistryManager extends RegistryManager {
    public static final ClientRegistryManager INSTANCE = new ClientRegistryManager();

    private ClientRegistryManager() {}

    @Override
    public void postNewRegistryEvent() {
        super.postNewRegistryEvent();
        var event = new NewClientRegistryEvent();
        event.register(NeoForgeClientRegistries.UNBAKED_MODEL_LOADER);
        ModEvents.broadcast(() -> event);
        registerRegistries(event);
        registerClientRegistries(BuiltInClientRegistries.REGISTRY);
        ModEvents.broadcast(ModifyClientRegistriesEvent::new);
    }

    @SuppressWarnings("unchecked")
    private static void registerRegistries(NewClientRegistryEvent event) {
        var root = (Registry<Registry<?>>) BuiltInClientRegistries.REGISTRY;
        for (var registry : event.registries) {
            var name = registry.key().identifier();
            if (root.containsKey(name)) throw new IllegalStateException("Duplicate client registry " + name);
            Registry.register(root, name, registry);
        }
        root.freeze();
    }

    @Override
    public void postRegisterEvents() {
        super.postRegisterEvents();
        var root = BuiltInClientRegistries.REGISTRY;
        for (Identifier name : getRegistrationOrder()) postRegisterEvent(root.getValueOrThrow(name));
        BuiltInClientRegistries.validate();
        for (var registry : root) {
            if (registry instanceof MappedRegistry<?> mapped) mapped.bindAllTagsToEmpty();
            registry.freeze();
            validateDefault(registry);
        }
    }

    @Override
    protected String getNewRegistryEventNames() {
        return "NewRegistryEvent or NewClientRegistryEvent";
    }

    public static SequencedSet<Identifier> getRegistrationOrder() {
        var ordered = new LinkedHashSet<>(BuiltInClientRegistries.getVanillaRegistrationOrder());
        BuiltInClientRegistries.REGISTRY.keySet().stream().sorted(Identifier::compareNamespaced).forEach(ordered::add);
        return ordered;
    }
}
