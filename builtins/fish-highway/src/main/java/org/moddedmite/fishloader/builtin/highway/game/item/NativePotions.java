package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.alchemy.Potion;
import static net.minecraft.core.registries.BuiltInRegistries.POTION;

/** Only R196 bottles and the native stand know numeric formulas. */
public final class NativePotions {
    private static final Map<Integer, Identifier> IDS = new HashMap<>();
    static {
        register("water", 0);
        register("awkward", 16);
        register("thick", 32);
        register("mundane", 64);
        recipe("regeneration", 1, true, true);
        recipe("swiftness", 2, true, true);
        recipe("fire_resistance", 3, true, false);
        recipe("poison", 4, true, true);
        recipe("healing", 5, false, true);
        recipe("night_vision", 6, true, false);
        recipe("weakness", 8, true, false);
        recipe("strength", 9, true, true);
        recipe("slowness", 10, true, false);
        recipe("harming", 12, false, true);
        recipe("invisibility", 14, true, false);
    }

    private static void recipe(String name, int index, boolean extended, boolean strong) {
        register(name, 8192 + index);
        if (extended) register("long_" + name, 8256 + index);
        if (strong) register("strong_" + name, 8224 + index);
    }

    private static void register(String name, int value) {
        IDS.put(value, Identifier.parse(name));
    }

    public static Optional<Holder<Potion>> fromNative(int value) {
        if (value < 0) return Optional.empty();
        int key = (value & 0x4000) == 0 ? value : (value & 0x1fff) | 0x2000;
        return Optional.ofNullable(IDS.get(key)).map(POTION::getValue).map(POTION::wrapAsHolder);
    }

    public static Optional<Integer> formula(Holder<Potion> potion) {
        var id = POTION.getKey(potion.value());
        return IDS.entrySet().stream().filter(entry -> entry.getValue().equals(id)).map(Map.Entry::getKey).findFirst();
    }
}
