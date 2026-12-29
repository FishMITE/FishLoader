package org.moddedmite.fishloader.builtin.highway.game.block.state;

import net.minecraft.Block;
import net.neoforged.neoforge.common.extensions.IBlockExtension;

/** Skip extra world reads on hot paths when the block uses the interface defaults. */
public record BlockOverrides(boolean appearance, boolean hiding, boolean path, boolean adjacent, boolean experience) {
    private static final ClassValue<BlockOverrides> CACHE = new ClassValue<>() {
        @Override protected BlockOverrides computeValue(Class<?> type) {
            var overrides = new java.util.HashSet<String>();
            for (var hook : IBlockExtension.class.getDeclaredMethods()) {
                if (!hook.isDefault()) continue;
                try {
                    if (type.getMethod(hook.getName(),hook.getParameterTypes()).getDeclaringClass() != IBlockExtension.class)
                        overrides.add(hook.getName());
                } catch (NoSuchMethodException e) { throw new IllegalStateException(e); }
            }
            return new BlockOverrides(overrides.contains("getAppearance"), overrides.contains("supportsExternalFaceHiding"),
                    overrides.contains("getBlockPathType"), overrides.contains("getAdjacentBlockPathType"),
                    overrides.contains("getExpDrop"));
        }
    };
    public static BlockOverrides of(Block block) { return CACHE.get(block.getClass()); }
}
