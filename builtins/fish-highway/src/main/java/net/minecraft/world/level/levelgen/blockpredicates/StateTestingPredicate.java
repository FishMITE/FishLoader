package net.minecraft.world.level.levelgen.blockpredicates;

import com.mojang.datafixers.Products.P1;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;
import net.minecraft.world.level.block.state.BlockState;

public abstract class StateTestingPredicate implements BlockPredicate {
    protected final Vec3i offset;

    protected static <P extends StateTestingPredicate> P1<Mu<P>, Vec3i> stateTestingCodec(Instance<P> instance) {
        return instance.group(Vec3i.offsetCodec(16).optionalFieldOf("offset", Vec3i.ZERO).forGetter(c -> c.offset));
    }

    protected StateTestingPredicate(Vec3i offset) {
        this.offset = offset;
    }

    public final boolean test(RegionView<BlockState> level, BlockPos origin) {
        BlockPos pos = origin.offset(this.offset);
        return level.heights().contains(pos.getY()) && this.test(level.get(pos.getX(), pos.getY(), pos.getZ()));
    }

    protected abstract boolean test(final BlockState state);
}
