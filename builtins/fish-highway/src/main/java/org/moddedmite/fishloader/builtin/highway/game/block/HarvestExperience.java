package org.moddedmite.fishloader.builtin.highway.game.block;

import net.minecraft.*;
import java.util.function.IntSupplier;

/** Scope a replacement reward to this harvest, including nested loot calls. */
public final class HarvestExperience {
    private HarvestExperience() {}
    private static final ScopedValue<BlockBreakInfo> OVERRIDE = ScopedValue.newInstance();

    public static boolean replaces(World world, int x, int y, int z) {
        if (!OVERRIDE.isBound()) return false;
        var info = OVERRIDE.get();
        return info.world == world && info.x == x && info.y == y && info.z == z;
    }

    public static int harvest(BlockBreakInfo info, int reward, IntSupplier loot) {
        if (reward < 0) return loot.getAsInt();
        int count = ScopedValue.where(OVERRIDE, info).call(loot::getAsInt);
        while (reward > 0) {
            int amount = EntityXPOrb.getXPSplit(reward);
            info.world.spawnEntityInWorld(new EntityXPOrb(info.world, info.x + .5, info.y + .5, info.z + .5, amount));
            reward -= amount;
        }
        return count;
    }
}
