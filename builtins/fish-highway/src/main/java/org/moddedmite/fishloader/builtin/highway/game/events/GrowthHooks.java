package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class GrowthHooks {
    private GrowthHooks() {}

    public static CropGrowEvent.Pre.Result roll(World level, int x, int y, int z) {
        if (level.isRemote) return CropGrowEvent.Pre.Result.DEFAULT;
        return EVENT_BUS.post(new CropGrowEvent.Pre(level, new BlockPos(x,y,z),
                Highway.getBlockState(level,x,y,z))).getResult();
    }

    public static void grown(World level, int x, int y, int z, BlockState old) {
        if (level.isRemote) return;
        var state = Highway.getBlockState(level,x,y,z);
        if (!old.equals(state)) EVENT_BUS.post(new CropGrowEvent.Post(level,new BlockPos(x,y,z),old,state));
    }
}
