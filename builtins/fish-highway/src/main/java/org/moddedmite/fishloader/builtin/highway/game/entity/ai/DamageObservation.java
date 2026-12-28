package org.moddedmite.fishloader.builtin.highway.game.entity.ai;

import net.minecraft.DamageSource;
import net.minecraft.WorldServer;

public record DamageObservation(WorldServer world, long time, DamageSource source) {}
