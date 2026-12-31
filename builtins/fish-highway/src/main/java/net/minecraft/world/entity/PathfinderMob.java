package net.minecraft.world.entity;

import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.phys.Vec3;

public abstract class PathfinderMob extends Mob {
    protected PathfinderMob(World world) { super(world); }

    /** Keep the memory if its world or chunk is unavailable so a later tick can release the ticket. */
    public boolean releasePoi(MemoryModuleType<GlobalPos> memory) {
        var target = Brain.of(this).getMemory(memory).orElse(null);
        if (target == null) return true;
        if (!(worldObj instanceof net.minecraft.WorldServer server)) return false;
        World level = worldObj;
        if (!target.dimension().equals(GlobalPos.dimensionOf(level))) {
            level = java.util.Arrays.stream(server.getMinecraftServer().worldServers)
                    .filter(other -> other != null && GlobalPos.dimensionOf(other).equals(target.dimension()))
                    .findFirst().orElse(null);
        }
        var pos = target.pos();
        if (level == null || level.getChunkProvider().getChunkIfItExists(pos.getX() >> 4, pos.getZ() >> 4) == null) return false;
        var manager = PoiManager.of(level);
        if (manager.getType(pos).isPresent()) manager.release(pos);
        return true;
    }

    public float getWalkTargetValue(BlockPos pos) {
        return getBlockPathWeight(pos.getX(), pos.getY(), pos.getZ());
    }

    public BlockPos homePosition() {
        var home = getHomePosition();
        return new BlockPos(home.posX, home.posY, home.posZ);
    }

    public boolean isWithinHome(BlockPos pos) {
        return func_110176_b(pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean isWithinHome(Vec3 pos) { return isWithinHome(BlockPos.containing(pos)); }
}
