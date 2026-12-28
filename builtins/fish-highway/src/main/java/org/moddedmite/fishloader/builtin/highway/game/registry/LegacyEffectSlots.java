package org.moddedmite.fishloader.builtin.highway.game.registry;

import net.minecraft.Curse;
import net.minecraft.Enchantment;
import net.minecraft.Potion;
import net.xiaoyu233.fml.FishLoader;

/** Ignore numeric constructor IDs supplied by mod code and allocate the next MITE storage slot. */
public final class LegacyEffectSlots {
    private LegacyEffectSlots() {}

    public static int potion(int requested) {
        if (!calledByMod(Potion.class)) return requested;
        for (int id = 24; id < Potion.potionTypes.length; id++) {
            if (Potion.potionTypes[id] == null) return id;
        }
        throw new IllegalStateException("No free MITE potion slot");
    }

    public static int enchantment(int requested) {
        if (!calledByMod(Enchantment.class)) return requested;
        for (int id = Enchantment.enchantmentsList.length - 1; id >= 0; id--) {
            if (Enchantment.enchantmentsList[id] == null) return id;
        }
        throw new IllegalStateException("No free MITE enchantment slot");
    }

    public static int curse(int requested) {
        if (!calledByMod(Curse.class)) return requested;
        for (int id = 17; id < Curse.cursesList.length; id++) {
            if (Curse.cursesList[id] == null) return id;
        }
        throw new IllegalStateException("No free MITE curse slot");
    }

    private static boolean calledByMod(Class<?> base) {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> {
            var iterator = frames.iterator();
            while (iterator.hasNext()) {
                var frame = iterator.next();
                Class<?> type = frame.getDeclaringClass();
                if (type == base && frame.getMethodName().equals("<clinit>")) return false;
                if (type == LegacyEffectSlots.class || type == base
                        || type.getName().startsWith("org.moddedmite.fishloader.builtin.highway.game.mixin.")) continue;
                var mod = FishLoader.getModIdForClass(type);
                if (mod.isEmpty()) return false;
                return !java.util.Set.of("minecraft", "mite", "fish-mite", "fish-highway", "fish-legacy")
                        .contains(mod.get());
            }
            return false;
        });
    }
}
