package net.minecraft.world.entity.ai.sensing;

import java.util.Set;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

/** Revalidate remembered sites before scanning a bounded area of loaded terrain. */
public final class VillageSensor extends Sensor<EntityVillager> {
    public VillageSensor() { super(80); }
    public Set<MemoryModuleType<?>> requires() { return Set.of(HOME, JOB_SITE, MEETING_POINT); }

    private static boolean matches(int id, boolean home) {
        return home ? id == Block.bed.blockID : id == Block.workbench.blockID || id == Block.anvil.blockID
                || id == Block.brewingStand.blockID || id == Block.bookShelf.blockID || id == Block.furnaceIdle.blockID
                || id == Block.furnaceBurning.blockID;
    }

    private static boolean retain(World world, EntityVillager mob, GlobalPos site, boolean home) {
        if (site == null || !site.dimension().equals(GlobalPos.dimensionOf(world))) return false;
        var p = site.pos();
        var sites = PoiManager.of(world);
        if (world.blockExists(p.getX(), p.getY(), p.getZ()) &&
                !matches(world.getBlockId(p.getX(), p.getY(), p.getZ()), home)) {
            sites.release(p, mob);
            return false;
        }
        return sites.take(p, mob);
    }

    protected void doTick(WorldServer world, EntityVillager mob) {
        var brain = Brain.of(mob);
        int x = (int)Math.floor(mob.posX), y = (int)Math.floor(mob.posY), z = (int)Math.floor(mob.posZ);
        var village = world.villageCollectionObj.findNearestVillage(x, y, z, 32);
        if (village != null) {
            var c = village.getCenter();
            brain.setMemory(MEETING_POINT, GlobalPos.of(world, new BlockPos(c.posX, c.posY, c.posZ)));
        } else brain.eraseMemory(MEETING_POINT);

        var sites = PoiManager.of(world);
        boolean home = !retain(world, mob, brain.getMemory(HOME).orElse(null), true);
        boolean work = !mob.isChild() && !retain(world, mob, brain.getMemory(JOB_SITE).orElse(null), false);
        if (!home && !work) return;
        BlockPos bed = null, job = null;
        int bestBed = Integer.MAX_VALUE, bestJob = Integer.MAX_VALUE;
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            if (!world.blockExists(x + dx, y, z + dz)) continue;
            for (int dy = -2; dy <= 2; dy++) {
                int dist = dx * dx + dy * dy + dz * dz;
                int id = world.getBlockId(x + dx, y + dy, z + dz);
                if (home && dist < bestBed && matches(id, true)
                        && BlockBed.isBlockHeadOfBed(world.getBlockMetadata(x + dx, y + dy, z + dz))
                        && sites.available(new BlockPos(x + dx, y + dy, z + dz), mob)) {
                    bed = new BlockPos(x + dx, y + dy, z + dz);
                    bestBed = dist;
                }
                if (work && dist < bestJob && matches(id, false)
                        && sites.available(new BlockPos(x + dx, y + dy, z + dz), mob)) {
                    job = new BlockPos(x + dx, y + dy, z + dz);
                    bestJob = dist;
                }
            }
        }
        if (bed != null) sites.take(bed, mob);
        if (job != null) sites.take(job, mob);
        if (home) brain.setMemory(HOME, java.util.Optional.ofNullable(bed).map(p -> GlobalPos.of(world, p)));
        if (work) brain.setMemory(JOB_SITE, java.util.Optional.ofNullable(job).map(p -> GlobalPos.of(world, p)));
    }
}
