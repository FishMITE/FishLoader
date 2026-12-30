/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.world;

import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeMap;

public final class EnvironmentAttributeMapBuilder extends EnvironmentAttributeMap.Builder {
    public static EnvironmentAttributeMapBuilder copyOf(EnvironmentAttributeMap map) {
        EnvironmentAttributeMapBuilder builder = new EnvironmentAttributeMapBuilder();
        builder.putAll(map);
        return builder;
    }

    private EnvironmentAttributeMapBuilder() {}

    @SuppressWarnings("unchecked")
    public <V> EnvironmentAttributeMap.Entry<V, ?> get(EnvironmentAttribute<V> attribute) {
        return (EnvironmentAttributeMap.Entry<V, ?>) entries.get(attribute);
    }
}
