package net.minecraft.world.level.levelgen.densityfunction;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.world.level.levelgen.densityfunction.op.CacheFunction;

/** Compiles DensityFunction graphs with 26.4 cache deduplication, uniform-axis slicing, and pooled volume evaluation. */
public final class DensityFunctionCompiler {
    private static final int MAX_POOL_AGE = 16;

    private final SamplerContext.Inputs inputs;
    private final boolean enableCaches;
    private final Map<DensityFunction, CompiledSampler> compiled = new ConcurrentHashMap<>();
    private final Map<DensityFunction, PreparedCache> preparedCaches = new HashMap<>();
    private final ReentrantLock compileLock = new ReentrantLock();
    private final ThreadLocal<DensityBufferPool> bufferPools = ThreadLocal.withInitial(() -> new DensityBufferPool(MAX_POOL_AGE));
    private final DfRewriteRule optimizerRule = DfRewriteRule.sequence(new DfRewriteRule() {
        @Override
        public DensityFunction rewrite(DensityFunction function) {
            return function instanceof CacheFunction cache
                    ? DensityFunctionCompiler.this.reuseOrPrepareCache(cache)
                    : function.rewriteChildren(this);
        }
    }, DfRewriteRule.SLICE_UNIFORM_AXES);
    private int nextCacheId;

    public DensityFunctionCompiler(SamplerContext.Inputs inputs, boolean enableCaches) {
        this.inputs = Objects.requireNonNull(inputs);
        this.enableCaches = enableCaches;
    }

    public DensityFunctionCompiler() {
        this(SamplerContext.Inputs.EMPTY, true);
    }

    public SamplerContext.Inputs inputs() {
        return this.inputs;
    }

    public boolean enableCaches() {
        return this.enableCaches;
    }

    private DensityFunction reuseOrPrepareCache(CacheFunction cache) {
        DensityFunction rewrittenInput = this.optimizerRule.rewrite(cache.input());
        PreparedCache prepared = this.preparedCaches.get(rewrittenInput);
        if (prepared == null) {
            int id = this.nextCacheId++;
            CompiledSampler cachingSampler = new CachingDensitySampler(id, rewrittenInput.compileSampler(this::compileNode));
            prepared = new PreparedCache(id, rewrittenInput.domainAxes(), cachingSampler);
            this.preparedCaches.put(rewrittenInput, prepared);
        }
        return prepared;
    }

    private CompiledSampler compileNode(DensityFunction function) {
        return function.compileSampler(this::compileNode);
    }

    private CompiledSampler optimizeAndCompile(DensityFunction function) {
        this.compileLock.lock();
        try {
            DensityFunction optimized = this.optimizerRule.rewrite(function);
            return optimized.compileSampler(this::compileNode);
        } finally {
            this.compileLock.unlock();
        }
    }

    public CompiledSampler getCompiledSampler(DensityFunction function) {
        return this.compiled.computeIfAbsent(function, this::optimizeAndCompile);
    }

    public DensitySampler getSampler(DensityFunction function) {
        if (function instanceof DensityFunction.Leaf leaf) {
            return leaf.sampler();
        }
        CompiledSampler target = getCompiledSampler(function);
        return new DensitySampler() {
            @Override
            public float sampleValue(int x, int y, int z) {
                DensityBufferPool pool = bufferPools.get();
                SamplerContext ctx = new SamplerContext(inputs, pool, enableCaches);
                try {
                    return target.sampleValue(ctx, x, y, z);
                } finally {
                    ctx.clearCaches();
                    pool.garbageCollect();
                }
            }

            @Override
            public void sampleVolume(DensityVolume volume, float[] output) {
                if (output.length < volume.size()) {
                    throw new IllegalArgumentException("Output buffer too small");
                }
                DensityBufferPool pool = bufferPools.get();
                SamplerContext ctx = new SamplerContext(inputs, pool, enableCaches);
                try {
                    target.sampleVolume(ctx, DensityBuffer.wrap(output, volume.size()), volume);
                } finally {
                    ctx.clearCaches();
                    pool.garbageCollect();
                }
            }
        };
    }

    private record PreparedCache(int id, int domainAxes, CompiledSampler cachingSampler) implements DensityFunction {
        @Override
        public CompiledSampler compileSampler(CompileContext context) {
            return this.cachingSampler;
        }

        @Override
        public DensityFunction rewriteChildren(DfRewriteRule rule) {
            return this;
        }

        @Override
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            return this.cachingSampler.sampleValue(context, x, y, z);
        }
    }
}
