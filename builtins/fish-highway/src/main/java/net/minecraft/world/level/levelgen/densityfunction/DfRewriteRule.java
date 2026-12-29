package net.minecraft.world.level.levelgen.densityfunction;

import net.minecraft.world.level.levelgen.densityfunction.op.SliceFunction;

/** Compile-time density graph rewrite pass aligned to 26.4 DfRewriteRule. */
@FunctionalInterface
public interface DfRewriteRule {
    DfRewriteRule SLICE_UNIFORM_AXES = new SliceUniformAxes(DensityFunction.ALL_AXES);

    static DfRewriteRule sequence(DfRewriteRule... rules) {
        return function -> {
            for (DfRewriteRule rule : rules) {
                function = rule.rewrite(function);
            }
            return function;
        };
    }

    DensityFunction rewrite(DensityFunction function);

    record SliceUniformAxes(int parentDomainAxes) implements DfRewriteRule {
        @Override
        public DensityFunction rewrite(DensityFunction function) {
            if (shouldSkip(function)) {
                return function;
            }
            int domainAxes = function.domainAxes();
            if (this.parentDomainAxes == domainAxes) {
                return function.rewriteChildren(this);
            }
            DensityFunction rewritten = function.rewriteChildren(new SliceUniformAxes(domainAxes));
            int removedAxes = this.parentDomainAxes & ~domainAxes;
            return removeAxes(rewritten, removedAxes);
        }

        private static DensityFunction removeAxes(DensityFunction function, int axes) {
            int filtered = axes & ~getExistingRemovedAxes(function);
            if ((filtered & DensityFunction.AXIS_X) != 0) {
                function = new SliceFunction(DensityFunctions.Axis.X, 0, function);
            }
            if ((filtered & DensityFunction.AXIS_Z) != 0) {
                function = new SliceFunction(DensityFunctions.Axis.Z, 0, function);
            }
            if ((filtered & DensityFunction.AXIS_Y) != 0) {
                function = new SliceFunction(DensityFunctions.Axis.Y, 0, function);
            }
            return function;
        }

        private static int getExistingRemovedAxes(DensityFunction function) {
            int axes = 0;
            while (function instanceof SliceFunction slice) {
                axes |= DensityFunction.axesFrom(slice.axis());
                function = slice.input();
            }
            return axes;
        }

        private static boolean shouldSkip(DensityFunction function) {
            return function instanceof DensityFunction.Leaf(DensityFunctions.Constant ignored);
        }
    }
}
