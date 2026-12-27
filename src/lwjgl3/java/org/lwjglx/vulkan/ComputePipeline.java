package org.lwjglx.vulkan;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** Shadows, optional diffuse bounce and reprojection share a dispatch and a pair of history images. */
final class ComputePipeline implements AutoCloseable {
    private final VulkanContext vk;
    final TerrainTargets targets;
    private final GraphicsPipeline composite, finalPass;
    // Extent at 96, probe flags at 104/108, then the atmosphere vector at 112.
    static final int LIGHT_PUSH_SIZE = VulkanContext.CINEMATIC ? 128 : 96;
    private long layout, pipeline, meter, probes, shafts, diffuseFilter;
    static final boolean EXPOSURE_RAMP = !"false".equalsIgnoreCase(System.getProperty("fish.rt.exposureRamp"));
    private static final boolean FIXED_EXPOSURE = Boolean.getBoolean("fish.rt.fixedExposure")
            || (VulkanContext.RTX && Boolean.getBoolean("fish.rtx.fixedExposure"));
    private static final boolean AUTO_EXPOSURE = !"false".equalsIgnoreCase(System.getProperty("fish.rtx.autoExposure"));
    private boolean previousProbes;
    private final Matrix4f inverseClip = new Matrix4f();
    private long lastExposure;
    private boolean srgb;
    private static final boolean COMPRESS_HIGHLIGHTS =
            !"false".equalsIgnoreCase(System.getProperty("fish.rt.highlightCompression"));
    private final Matrix4f previousClip = new Matrix4f();
    private final Matrix4f previousColorClip = new Matrix4f();
    private final Matrix4f reprojection = new Matrix4f();
    private final Vector4f previousEye = new Vector4f();
    private boolean temporalView, previousTemporal, previousJittered;
    float jitterX, jitterY;
    private float shiftX, shiftY;
    private int stillFrames;
    int lightingPhase;
    private float previousPhase;
    private final Vector4f previousEnvironment = new Vector4f();
    private final Vector4f sun = new Vector4f();
    private final float[] lights = new float[32];
    private long session, revision, environmentRevision;
    private boolean spatial;
    private int sequence;
    private double x, y, z;
    boolean usedHistory, usedNative;
    private NativeSun nativeSun;
    private RtxPathTracer rtx;
    private long reflectionSet;

    void prepareRtxWater(boolean available) {
        if (rtx != null) rtx.prepareWater(available);
    }

    boolean tracesWater() { return rtx != null && rtx.water; }

    NativeWater water() { return nativeSun == null ? null : nativeSun.water(); }

    GraphicsPipeline reflection(Frame frame, LegacyScene.Style style) {
        return water().select(frame, style, reflectionSet);
    }

    ComputePipeline(VulkanContext vk) {
        this.vk = vk;
        targets = new TerrainTargets(vk);
        composite = new GraphicsPipeline(vk);
        finalPass = VulkanContext.GI ? new GraphicsPipeline(vk) : null;
    }

    void create(LegacyTextures textures, int width, int height, int format) {
        if (!vk.supportsCompute) throw new IllegalStateException("Missing compute queue, storage or independent blending");
        targets.create(width, height, format);
        if (VulkanContext.CINEMATIC) {
            srgb = format == VK_FORMAT_B8G8R8A8_SRGB || format == VK_FORMAT_R8G8B8A8_SRGB;
            composite.create(TerrainTargets.HDR, null, textures, GraphicsPipeline.Variant.RELIGHT, targets.layout);
            finalPass.create(format, null, textures, GraphicsPipeline.Variant.TONEMAP, targets.layout);
        } else {
            composite.create(format, null, textures, GraphicsPipeline.Variant.COMPOSITE, targets.layout);
            if (finalPass != null) finalPass.create(format, null, textures, GraphicsPipeline.Variant.BOUNCE, targets.layout);
        }
        try (var stack = MemoryStack.stackPush()) {
            var constants = VkPushConstantRange.calloc(1, stack);
            constants.get(0).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).size(LIGHT_PUSH_SIZE);
            var create = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pPushConstantRanges(constants)
                    .pSetLayouts(stack.longs(textures.layout, textures.stateLayout, targets.layout));
            var out = stack.mallocLong(1);
            check(vkCreatePipelineLayout(vk.device, create, null, out), "Create compute layout");
            layout = out.get(0);
            if (VulkanContext.CINEMATIC) meter = compile(vk, layout, "exposure.comp.spv");
            if (TerrainTargets.SUN_SHAFTS) shafts = compile(vk, layout, "shafts-cinematic.comp.spv");
            if (TerrainLightingData.SKY_TRANSPORT)
                diffuseFilter = compile(vk, layout, targets.splitDenoise ? "diffuse_filter-split.comp.spv" : "diffuse_filter.comp.spv");
            String variant = targets.cache.subcellProbes ? "-subcell-cinematic.comp.spv"
                    : targets.cache.nearAO ? "-ao-cinematic.comp.spv"
                    : targets.cache.nearProbes ? "-near-cinematic.comp.spv" : "-cinematic.comp.spv";
            if (targets.cache.probes) probes = compile(vk, layout, "probe" + variant);
            if (targets.splitDenoise) variant = "-split" + variant;
            pipeline = compile(vk, layout, VulkanContext.CINEMATIC ? "shadow" + variant
                    : VulkanContext.QUALITY ? "shadow-quality.comp.spv"
                    : finalPass == null ? "shadow.comp.spv" : "shadow-gi.comp.spv");
        }
        if (targets.rtxStorage) {
            var candidate = new RtxPathTracer(vk);
            try {
                candidate.create(textures, targets);
                rtx = candidate;
            } catch (Throwable failure) {
                candidate.close();
                NativeSun.disable(vk, failure);
            }
        } else if (vk.nativeRays && !VulkanContext.RTX) {
            var candidate = new NativeSun(vk);
            try {
                candidate.create(textures, targets, width, height);
                nativeSun = candidate;
            } catch (Throwable failure) {
                candidate.close();
                NativeSun.disable(vk, failure);
            }
        }
        System.out.println("FishLoader compute shadows " + (targets.lightWidth + 1) / 2 + "x" + (targets.lightHeight + 1) / 2
                + (meter != 0 ? " + cinematic HDR " + targets.lightWidth + "x" + targets.lightHeight
                + " -> " + width + "x" + height + " skyTransport=" + TerrainLightingData.SKY_TRANSPORT
                + " splitDenoise=" + targets.splitDenoise : finalPass == null ? "" : " + diffuse bounce"));
    }

    static long compile(VulkanContext vk, long layout, String name) {
        long module = GraphicsPipeline.shader(vk.device, name);
        try (var stack = MemoryStack.stackPush()) {
            var out = stack.mallocLong(1);
            var info = VkComputePipelineCreateInfo.calloc(1, stack);
            info.get(0).sType$Default().layout(layout).stage().sType$Default()
                    .stage(VK_SHADER_STAGE_COMPUTE_BIT).module(module).pName(stack.UTF8("main"));
            check(vkCreateComputePipelines(vk.device, VK_NULL_HANDLE, info, null, out), "Create shadow compute pipeline");
            return out.get(0);
        } finally {
            vkDestroyShaderModule(vk.device, module, null);
        }
    }

    private static float section(double pos) { return (float) (Math.floor(pos / 16) * 16); }
    private static float offset(double pos) { return (float) (pos - Math.floor(pos / 16) * 16); }

    void prepareTemporal(TerrainLightingData data, int width, int height) {
        temporalView = data.projectionX != 0 && data.projectionY != 0
                && !data.inspectChannels && !data.inspectProbes && !data.inspectProbePhase
                && !data.inspectReuse && !data.inspectReflection && !data.inspectBlades;
        jitterX = jitterY = 0;
        reprojection.set(previousColorClip).translate(section(data.x) - section(x),
                section(data.y) - section(y), section(data.z) - section(z));
        boolean stationary = temporalView && !data.reset && data.sessionId == session && previousTemporal
                && reprojection.equals(inverseClip.set(data.clip)
                        .translate(-offset(data.x), -offset(data.y), -offset(data.z)), 1e-5f);
        stillFrames = stationary ? Math.min(stillFrames + 1, 64) : 0;
        if (stationary && stillFrames <= 4) {
            // Rotated four-point grid, in Vulkan framebuffer pixels.
            jitterX = switch (stillFrames & 3) { case 0 -> -.375f; case 1 -> .375f; case 2 -> .125f; default -> -.125f; };
            jitterY = switch (stillFrames & 3) { case 0 -> -.125f; case 1 -> .125f; case 2 -> -.375f; default -> .375f; };
        }
        shiftX = 2 * jitterX / width;
        shiftY = -2 * jitterY / height;
    }

    void trace(Frame frame, int slot, boolean acquired, LegacyScene scene, long atlas, float alpha, boolean capture, long grid, long view, int width, int height, boolean reflect) {
        if (meter != 0) frame.lightingMarker();
        var data = scene.grid;
        targets.beforeTrace(frame.cmd);
        if (rtx != null) {
            if (vk.nativeRays && rtx.trace(frame, slot, scene.rtx, scene.actors, data, atlas, grid, targets, alpha, capture)) {
                usedNative = true;
                usedHistory = rtx.reused;
                targets.afterTrace(frame.cmd);
                frame.lightingMarker();
                cinematic(frame, data, grid, view, width, height);
                return;
            }
            rtx.invalidate();
        }
        long extra = nativeSun == null ? 0 : nativeSun.trace(frame, slot, acquired, data, sequence, reflect);
        reflectionSet = reflect ? extra : 0;
        var cmd = frame.cmd;
        boolean switched = usedNative != (extra != 0);
        usedNative = extra != 0;
        long activeLayout = usedNative ? nativeSun.layout : layout;
        usedHistory = !switched && !data.reset && data.sessionId == session && spatial == (data.emitters != null)
                && (spatial ? environmentRevision == data.environmentRevision : revision == data.revision)
                && Math.abs(x - data.x) < 4 && Math.abs(y - data.y) < 4 && Math.abs(z - data.z) < 4
                && sun.equals(data.sun, .003f) && data.sameLights(lights)
                && (!TerrainLightingData.SKY_TRANSPORT || !spatial || previousEnvironment.equals(data.environment, .025f));
        try (var stack = MemoryStack.stackPush()) {
            var constants = stack.calloc(LIGHT_PUSH_SIZE);
            if (VulkanContext.CINEMATIC) {
                constants.putInt(96, targets.lightWidth).putInt(100, targets.lightHeight);
                constants.putInt(104, targets.cache.fastProbes && data.skyTransport() ? 1 : 0);
                constants.putInt(108, targets.cache.adaptiveProbes && data.skyTransport() ? 1 : 0);
                data.environment.get(112, constants);
            }
            previousClip.get(0, constants);
            constants.putFloat(64, section(data.x) - section(x)).putFloat(68, section(data.y) - section(y))
                    .putFloat(72, section(data.z) - section(z))
                    .putFloat(76, data.inspectProbePhase ? 5 : data.inspectChannels ? 4 : data.inspectProbes ? 3
                            : data.inspectReflection ? 2 : data.inspectReuse ? 1 : 0)
                    .putInt(80, sequence & 255).putInt(84, usedHistory ? 1 : 0);
            boolean update = probes != 0 && data.emitters != null && data.indirect();
            boolean reuseLights = targets.cache.reservoirs && data.emitters != null;
            constants.putInt(88, reuseLights ? 1 : 0).putInt(92, update ? (previousProbes ? 2 : 1) : 0);
            vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, activeLayout, 0,
                    usedNative ? stack.longs(atlas, grid, targets.set(), extra) : stack.longs(atlas, grid, targets.set()), null);
            vkCmdPushConstants(cmd, activeLayout, VK_SHADER_STAGE_COMPUTE_BIT, 0, constants);
            if (reuseLights || update) LightingCache.barrier(cmd, stack);
            if (update) {
                vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, probes);
                int groups = LightingCache.SIDE / 4;
                int layers = targets.cache.layers();
                vkCmdDispatch(cmd, groups, groups, groups * LightingCache.FACES * layers);
                LightingCache.barrier(cmd, stack);
            }
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, usedNative ? nativeSun.pipeline : pipeline);
            vkCmdDispatch(cmd, (targets.lightWidth + 15) / 16, (targets.lightHeight + 15) / 16, 1);
            if (data.skyTransport()) {
                targets.beforeDiffuseFilter(cmd);
                vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, diffuseFilter);
                vkCmdDispatch(cmd, (targets.lightWidth + 15) / 16, (targets.lightHeight + 15) / 16, 1);
            }
        }
        targets.afterTrace(cmd);
        if (meter != 0) {
            frame.lightingMarker();
            cinematic(frame, data, grid, view, width, height);
            return;
        }
        GraphicsPipeline.begin(cmd, view, width, height, sun, true, 0);
        composite.composite(cmd, width, height, targets.set());
        if (data.indirect()) finalPass.composite(cmd, width, height, targets.set());
    }

    // Relight terrain and sky before entities, translucent draws, hand and GUI.
    private void cinematic(Frame frame, TerrainLightingData data, long grid, long view, int width, int height) {
        try (var stack = MemoryStack.stackPush()) {
            var cmd = frame.cmd;
            int w = targets.lightWidth, h = targets.lightHeight;
            var constants = stack.calloc(LIGHT_PUSH_SIZE);
            constants.putInt(96, w).putInt(100, h);
            data.clip.invert(inverseClip).get(0, constants);
            data.environment.get(64, constants);
            long now = System.nanoTime();
            boolean reset = lastExposure == 0 || data.reset || data.sessionId != session;
            boolean pathTraced = rtx != null && usedNative;
            boolean post = pathTraced && rtx.post != null;
            boolean sunlight = !pathTraced && shafts != 0 && data.sun.w > 0 && data.environment.y < 1 && Math.cos(data.environment.x) > 0;
            // Motion supplies the change in sample position. Once the
            // jitter sequence ends rotate receivers on the first center frame.
            int previousLightingPhase = lightingPhase;
            lightingPhase = TerrainTargets.TEMPORAL_UPSCALE && usedHistory && stillFrames >= 5
                    ? 1 + (sequence & 3) : 0;
            int flags = (COMPRESS_HIGHLIGHTS ? 1 : 0) | (sunlight ? 2 : 0) | (EXPOSURE_RAMP ? 4 : 0)
                    | (data.inspectBlades ? 8 : 0) | (lightingPhase << 4) | (post ? 132 : 0);
            constants.putFloat(80, FIXED_EXPOSURE || (pathTraced && !AUTO_EXPOSURE) ? -1 : reset ? 0 : Math.clamp((now - lastExposure) * 1e-9f, .001f, .25f))
                    .putFloat(84, srgb ? 1 : 0).putFloat(88, targets.reflectionOffset())
                    .putFloat(92, flags);
            lastExposure = now;
            targets.beforeAtmosphere(cmd);
            if (sunlight) {
                // The terrain dispatch already bound atlas, voxel grid and target set.
                vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, shafts);
                vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, constants);
                int group = TerrainTargets.SHAFT_TILE * 8;
                vkCmdDispatch(cmd, (w + group - 1) / group, (h + group - 1) / group, 1);
                targets.atmosphereReady(cmd);
            }
            if (!pathTraced) {
                GraphicsPipeline.begin(cmd, targets.beginHdr(cmd), w, h, sun, false, 0);
                composite.fullscreen(cmd, w, h, grid, targets.set(), constants);
                vkCmdEndRendering(cmd);
            }
            frame.lightingMarker();
            if (!pathTraced) targets.beforeMeter(cmd);
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, meter);
            vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, layout, 2, stack.longs(targets.set()), null);
            vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, constants);
            vkCmdDispatch(cmd, 1, 1, 1);
            frame.lightingMarker();
            if (post) rtx.post.apply(cmd, targets, srgb);
            targets.atmosphereReady(cmd);
            constants.limit(GraphicsPipeline.PUSH_SIZE);
            long history = 0;
            if (TerrainTargets.TAA) {
                history = targets.beginTemporal(cmd);
                // History stores resolved pixels on the unjittered grid. The
                // half-resolution ray histories follow the rasterized sample.
                float dx = section(data.x) - section(x), dy = section(data.y) - section(y), dz = section(data.z) - section(z);
                float phase = data.palette[63] - previousPhase;
                float wind = TerrainLightingData.WIND ? Math.abs(phase - Math.round(phase)) : 0;
                // Permit ordinary sun increments between receiver visits, but
                // invalidate interrupted cycles on time and weather jumps.
                boolean reconstruct = TerrainTargets.TEMPORAL_UPSCALE && temporalView;
                float tolerance = reconstruct ? .001f : .00001f;
                // The low three bits select the current lattice. Zero in
                // the high bits disables motion reconstruction.
                // A jittered history texel can straddle two depth layers.
                int phases = lightingPhase | (reconstruct && !previousJittered ? (previousLightingPhase + 1) << 3 : 0);
                constants = stack.calloc(112);
                reprojection.get(0, constants);
                constants.putFloat(64, previousEye.x - dx).putFloat(68, previousEye.y - dy)
                        .putFloat(72, previousEye.z - dz)
                        .putFloat(76, temporalView && previousTemporal && usedHistory ? 1 : 0)
                        .putFloat(80, wind).putFloat(84, srgb ? 1 : 0)
                        .putFloat(88, previousEnvironment.equals(data.environment, tolerance) ? 0 : 1)
                        .putFloat(92, phases)
                        .putFloat(96, jitterX).putFloat(100, jitterY)
                        .putFloat(104, stillFrames).putFloat(108, data.inspectTemporal ? 1 : 0);
            }
            GraphicsPipeline.begin(cmd, view, width, height, sun, true, 0, null, history);
            finalPass.fullscreen(cmd, width, height, grid, targets.set(), constants);
        }
    }

    void submitted(TerrainLightingData data, boolean visible) {
        targets.submitted();
        sequence++;
        session = visible ? data.sessionId : 0;
        revision = data.revision;
        environmentRevision = data.environmentRevision;
        spatial = data.emitters != null;
        // The RTX path bypasses the probe dispatch. A Cinematic fallback
        // must initialize its cache before reading from it.
        previousProbes = !(rtx != null && usedNative) && probes != 0 && spatial && data.indirect();
        data.submitted();
        x = data.x;
        y = data.y;
        z = data.z;
        previousClip.set(data.clip).translate(-offset(x), -offset(y), -offset(z));
        if (TerrainTargets.TAA) {
            previousTemporal = visible && temporalView;
            previousJittered = jitterX != 0 || jitterY != 0;
            previousPhase = data.palette[63];
            if (!usedHistory) stillFrames = 0;
            previousColorClip.set(previousClip);
            previousClip.translateLocal(shiftX, shiftY, 0);
            previousEye.set(offset(x) + data.inverse.m30(), offset(y) + data.inverse.m31(),
                    offset(z) + data.inverse.m32(), 1);
        }
        previousEnvironment.set(data.environment);
        sun.set(data.sun);
        data.copyLights(lights);
    }

    void invalidate() {
        session = 0;
        if (rtx != null) rtx.invalidate();
    }

    @Override public void close() {
        if (diffuseFilter != 0) vkDestroyPipeline(vk.device, diffuseFilter, null);
        if (probes != 0) vkDestroyPipeline(vk.device, probes, null);
        if (shafts != 0) vkDestroyPipeline(vk.device, shafts, null);
        if (meter != 0) vkDestroyPipeline(vk.device, meter, null);
        if (pipeline != 0) vkDestroyPipeline(vk.device, pipeline, null);
        if (layout != 0) vkDestroyPipelineLayout(vk.device, layout, null);
        if (finalPass != null) finalPass.close();
        composite.close();
        if (rtx != null) rtx.close();
        if (nativeSun != null) nativeSun.close();
        targets.close();
    }
}
