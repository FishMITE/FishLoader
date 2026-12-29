package net.neoforged.neoforge.common.loot;

import net.minecraft.core.Registry;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Idempotent registration of NeoForge built-in GLM serializers (safe in headless datagen and runtime). */
public final class NeoForgeLootModifiers {
    private static boolean bootstrapped;
    private NeoForgeLootModifiers() {}

    public static void bootstrap() {
        if (bootstrapped) return;
        bootstrapped = true;
        if (!NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS.containsKey(
                net.minecraft.resources.Identifier.parse("neoforge:add_table"))) {
            Registry.register(NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS,
                    "neoforge:add_table", AddTableLootModifier.CODEC);
        }
    }
}
