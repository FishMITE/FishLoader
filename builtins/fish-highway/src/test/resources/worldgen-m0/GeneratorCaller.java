import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.ticks.TickContainerAccess;
import java.util.Set;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;

public class GeneratorCaller implements ChunkGenerator<String,String,String> {
    public HeightRange getHeightAccessor() { return new HeightRange(-64,384); }
    public HeightRange getHeightAccessorForGeneration() { return getHeightAccessor(); }
    public Set<String> possibleBiomes() { return Set.of("test:deep","test:plain"); }
    public String getNoiseBiome(int x, int y, int z) { return y < 0 ? "test:deep" : "test:plain"; }
    public void buildTerrain(int cx, int cz, ChunkAccess<String,String> out) {
        out.setBlockState(3, -1, 4, "test:water");
        out.markPosForPostProcessing(3, -1, 4);
    }

    static class Sink implements ChunkAccess<String,String> {
        int writes, updates;
        public void setBlockState(int x, int y, int z, String value) {
            if (x != 3 || y != -1 || z != 4 || !value.equals("test:water")) throw new AssertionError();
            writes++;
        }
        public void markPosForPostProcessing(int x, int y, int z) {
            if (x != 3 || y != -1 || z != 4) throw new AssertionError();
            updates++;
        }
        public void addStructureBounds(String id, int[] boxes) { throw new AssertionError(); }
        public void setBlockEntityNbt(String tag) { throw new AssertionError(); }
        public void addEntity(String tag) { throw new AssertionError(); }
        public void setStartForStructure(StructureStartData start) { throw new AssertionError(); }
        public void addReferenceForStructure(String key, int x, int z) { throw new AssertionError(); }
        public TickContainerAccess getBlockTicks() { throw new AssertionError(); }
        public TickContainerAccess getFluidTicks() { throw new AssertionError(); }
    }

    public static void run() {
        ChunkGenerator<String,String,String> source = new GeneratorCaller();
        LevelHeightAccessor h = source.getHeightAccessor();
        if (h.getSectionsCount() != 24 || h.getMaxY() != 319 || h.getMinSectionY() != -4 ||
                h.getMaxSectionY() != 19 || h.isInsideBuildHeight(-65) || !h.isOutsideBuildHeight(320))
            throw new AssertionError();
        for (int y = -64; y <= 319; y++) {
            int i = h.getSectionIndex(y);
            if (i != source.getHeightAccessor().sectionIndex(y) || h.getSectionYFromSectionIndex(i) * 16 + (y & 15) != y)
                throw new AssertionError();
        }
        ChunkView.Source<String,String> view = (x,z) -> new ChunkView.Result<>(ChunkView.Status.UNLOADED, null);
        if (view.getChunkNow(0,0).status() != ChunkView.Status.UNLOADED) throw new AssertionError();
        var sink = new Sink();
        source.buildTerrain(0,0,sink);
        if (sink.writes != 1 || sink.updates != 1) throw new AssertionError();
    }
}
