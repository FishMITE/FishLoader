package org.moddedmite.fishloader.builtin.highway.game.block;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import static net.minecraft.world.item.enchantment.EnchantmentEffectComponents.BLOCK_EXPERIENCE;
import net.minecraft.*;
import java.util.function.IntSupplier;

/** Scope a replacement reward to this harvest, including nested loot calls. */
public final class HarvestExperience {
    private HarvestExperience() {}
    private static final ScopedValue<Harvest> CURRENT = ScopedValue.newInstance();
    private static final class Harvest {
        final BlockBreakInfo info;
        final boolean collect;
        int xp;
        Harvest(BlockBreakInfo info, int override) {
            this.info = info;
            collect = override < 0;
            xp = Math.max(0, override);
        }
    }

    public static boolean capture(World world, int x, int y, int z, int amount) {
        if (!CURRENT.isBound()) return false;
        var harvest = CURRENT.get();
        var info = harvest.info;
        if (info.world != world || info.x != x || info.y != y || info.z != z) return false;
        if (harvest.collect) harvest.xp = Math.clamp((long)harvest.xp + amount, 0, Integer.MAX_VALUE);
        return true;
    }

    public static int harvest(BlockBreakInfo info, int override, IntSupplier loot) {
        var tool = info.responsible_item_stack;
        if (override < 0 && !EnchantmentHooks.hasEffect(tool, BLOCK_EXPERIENCE)) return loot.getAsInt();
        // R196 awards XP per dropped stack. Transform the total once, including a zero base.
        var harvest = new Harvest(info, override);
        int count = ScopedValue.where(CURRENT, harvest).call(loot::getAsInt);
        int reward = EnchantmentHooks.itemCount(info.world, tool, tool, BLOCK_EXPERIENCE, harvest.xp);
        while (reward > 0) {
            int amount = EntityXPOrb.getXPSplit(reward);
            info.world.spawnEntityInWorld(new EntityXPOrb(info.world, info.x + .5, info.y + .5, info.z + .5, amount));
            reward -= amount;
        }
        return count;
    }
}
