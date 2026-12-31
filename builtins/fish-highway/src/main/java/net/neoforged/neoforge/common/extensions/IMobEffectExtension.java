/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.neoforged.neoforge.common.extensions;

import net.minecraft.EntityLivingBase;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

public interface IMobEffectExtension {
    default int getSortOrder(MobEffectInstance instance) { return ((MobEffect)this).getColor(); }
    default boolean canAffectEntity(MobEffectInstance instance, EntityLivingBase entity) { return true; }
}
