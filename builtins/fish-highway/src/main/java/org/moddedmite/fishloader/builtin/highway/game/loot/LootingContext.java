package org.moddedmite.fishloader.builtin.highway.game.loot;

import net.minecraft.DamageSource;
import net.minecraft.EntityLivingBase;

/** Only scope looting queries to dropFewItems, never to the separate equipment roll. */
public record LootingContext(EntityLivingBase victim, DamageSource source) {
    private static final ThreadLocal<LootingContext> CURRENT = new ThreadLocal<>();

    public static LootingContext current() { return CURRENT.get(); }

    public static void run(LootingContext scope,Runnable action) {
        var previous = CURRENT.get();
        CURRENT.set(scope);
        try { action.run(); }
        finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
    }
}
