package net.minecraft.world.entity.ai.village.poi;

import java.util.*;
import java.util.function.*;
import java.util.stream.Stream;
import net.minecraft.Chunk;
import net.minecraft.EntityLiving;
import net.minecraft.World;
import net.minecraft.WorldServer;
import net.minecraft.core.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.LegacyPoiClaims;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PoiSectionStorage;

/** Server-thread queries over resident chunks. Queries never generate terrain. */
public final class PoiManager {
    public interface Access { PoiManager highway$sites(boolean create); }
    private final World world;
    private final LegacyPoiClaims claims = new LegacyPoiClaims();

    public PoiManager(World world) { this.world = world; }
    public static PoiManager of(World world) { return ((Access)world).highway$sites(true); }

    public enum Occupancy {
        HAS_SPACE(PoiRecord::hasSpace), IS_OCCUPIED(PoiRecord::isOccupied), ANY(record -> true);
        private final Predicate<PoiRecord> test;
        Occupancy(Predicate<PoiRecord> test) { this.test = test; }
        public Predicate<PoiRecord> getTest() { return test; }
    }

    private Chunk loaded(int x, int z) {
        if (!(world instanceof WorldServer)) throw new IllegalStateException("Server POI query on client");
        var chunk = world.getChunkProvider().getChunkIfItExists(x, z);
        return chunk == null || chunk.worldObj != world || chunk.xPosition != x || chunk.zPosition != z ? null : chunk;
    }

    private PoiSection section(BlockPos pos) {
        var chunk = loaded(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        var ext = ExtendedChunk.of(chunk);
        if (ext == null ? pos.getY() < 0 || pos.getY() >= chunk.getBlockStorageArray().length * 16
                : !ext.heights.contains(pos.getY())) return null;
        return PoiSectionStorage.of(chunk).section(chunk, pos.getY() >> 4);
    }

    public Optional<Holder<PoiType>> getType(BlockPos pos) {
        var section = section(pos);
        return section == null ? Optional.empty() : section.getType(pos);
    }

    public boolean exists(BlockPos pos, Predicate<Holder<PoiType>> test) { return getType(pos).filter(test).isPresent(); }

    public Stream<PoiRecord> getInSquare(Predicate<Holder<PoiType>> type, BlockPos center, int radius, Occupancy occupancy) {
        if (radius < 0) throw new IllegalArgumentException("Negative radius");
        if (PoiTypes.isEmpty()) return Stream.empty();
        var records = new ArrayList<PoiRecord>();
        for (int x = Math.subtractExact(center.getX(), radius) >> 4; x <= Math.addExact(center.getX(), radius) >> 4; x++) {
            for (int z = Math.subtractExact(center.getZ(), radius) >> 4; z <= Math.addExact(center.getZ(), radius) >> 4; z++) {
                var chunk = loaded(x, z);
                if (chunk == null) continue;
                for (var array : chunk.getBlockStorageArray()) {
                    if (array == null || array.isEmpty()) continue;
                    var section = PoiSectionStorage.of(chunk).section(chunk, array.getYLocation() >> 4);
                    section.getRecords(t -> true, Occupancy.ANY).forEach(records::add);
                }
            }
        }
        return records.stream().filter(r -> Math.abs((long)r.getPos().getX() - center.getX()) <= radius
                && Math.abs((long)r.getPos().getZ() - center.getZ()) <= radius)
                .filter(r -> type.test(r.getPoiType())).filter(occupancy.getTest());
    }

    private static double distance(BlockPos a, BlockPos b) {
        double x = (double)a.getX() - b.getX(), y = (double)a.getY() - b.getY(), z = (double)a.getZ() - b.getZ();
        return x*x + y*y + z*z;
    }

    public Stream<PoiRecord> getInRange(Predicate<Holder<PoiType>> type, BlockPos center, int radius, Occupancy occupancy) {
        return getInSquare(type, center, radius, occupancy).filter(r -> distance(center, r.getPos()) <= (double)radius * radius);
    }

    public long getCountInRange(Predicate<Holder<PoiType>> type, BlockPos center, int radius, Occupancy occupancy) {
        return getInRange(type, center, radius, occupancy).count();
    }

    public Stream<BlockPos> findAll(Predicate<Holder<PoiType>> type, Predicate<BlockPos> filter,
            BlockPos center, int radius, Occupancy occupancy) {
        return getInRange(type, center, radius, occupancy).map(PoiRecord::getPos).filter(filter);
    }

    public Optional<BlockPos> findClosest(Predicate<Holder<PoiType>> type, BlockPos center, int radius, Occupancy occupancy) {
        return findClosest(type, p -> true, center, radius, occupancy);
    }

    public Optional<BlockPos> findClosest(Predicate<Holder<PoiType>> type, Predicate<BlockPos> filter,
            BlockPos center, int radius, Occupancy occupancy) {
        return findAll(type, filter, center, radius, occupancy).min(Comparator.comparingDouble(p -> distance(center, p)));
    }

    public Optional<BlockPos> take(Predicate<Holder<PoiType>> type, BiPredicate<Holder<PoiType>, BlockPos> filter,
            BlockPos center, int radius) {
        for (var record : getInRange(type, center, radius, Occupancy.HAS_SPACE).toList()) {
            var pos = record.getPos();
            if (!filter.test(record.getPoiType(), pos)) continue;
            var section = section(pos);
            if (section != null && section.get(pos) == record && record.acquireTicket()) return Optional.of(pos);
        }
        return Optional.empty();
    }

    public boolean release(BlockPos pos) {
        var section = section(pos);
        if (section == null) throw new IllegalStateException("No loaded POI at " + pos);
        return section.release(pos);
    }

    @Deprecated public boolean available(BlockPos pos, EntityLiving mob) {
        return mob.worldObj == world && claims.available(pos, mob);
    }
    @Deprecated public boolean take(BlockPos pos, EntityLiving mob) {
        return mob.worldObj == world && claims.take(pos, mob);
    }
    @Deprecated public void release(BlockPos pos, EntityLiving mob) { claims.release(pos, mob); }
    @Deprecated public static void leave(World world, EntityLiving mob) {
        var manager = ((Access)world).highway$sites(false);
        if (manager != null) manager.claims.leave(mob);
    }
}
