package net.neoforged.neoforge.client.extensions.common;

import java.util.IdentityHashMap;
import net.minecraft.world.level.material.FlowingFluid;

public interface IClientFluidExtensions {
    default String getStillTexture(FlowingFluid f) { return f.block().still; }
    default String getFlowingTexture(FlowingFluid f) { return f.block().flowing; }
    default int getTintColor(FlowingFluid f) { return f.block().tint; }
    default int getFogColor(FlowingFluid f) { return getTintColor(f); }
    default boolean renderOverlay() { return true; }

    static IClientFluidExtensions of(FlowingFluid fluid) {
        return Entries.values.getOrDefault(fluid,Entries.defaults);
    }
    static void register(FlowingFluid fluid,IClientFluidExtensions extensions) {
        if (Entries.values.putIfAbsent(java.util.Objects.requireNonNull(fluid),
                java.util.Objects.requireNonNull(extensions))!=null)
            throw new IllegalArgumentException("Duplicate client fluid extensions");
    }
    final class Entries {
        private static final IClientFluidExtensions defaults=new IClientFluidExtensions(){};
        private static final IdentityHashMap<FlowingFluid,IClientFluidExtensions> values=new IdentityHashMap<>();
        private Entries() {}
    }
}
