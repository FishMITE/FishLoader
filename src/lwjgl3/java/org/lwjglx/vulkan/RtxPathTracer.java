package org.lwjglx.vulkan;

import org.joml.Matrix4f;
import org.lwjglx.graphics.FrameMetrics;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.KHRAccelerationStructure.VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR;
import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** A single graphics queue serializes progressive samples. Each frame fence
 * protects a separate material table and descriptor set, just like the TLAS. */
final class RtxPathTracer implements AutoCloseable {
    private static final int AS = VK_DESCRIPTOR_TYPE_ACCELERATION_STRUCTURE_KHR;
    private static final int BUFFER = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, IMAGE = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
    private int[] types = {AS, BUFFER, IMAGE, IMAGE, IMAGE, IMAGE, BUFFER, IMAGE, IMAGE};
    private boolean sdk;
    RtxPost post;
    private int width, height;
    private static final int STAGE = VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT;
    private final VulkanContext vk;
    private final RayStructures structures;
    private final ColorTarget history = new ColorTarget();
    private final ColorTarget[] filtered = {new ColorTarget(), new ColorTarget()};
    private final ColorTarget[] reservoirs = {new ColorTarget(), new ColorTarget()};
    private final Matrix4f lastView = new Matrix4f();
    private int writeBank;
    private static final int PBR = 4096, DI = 8192, GI = 16384, READ_HISTORY = 32768;
    // Camera.options bits 16..18. No new descriptors or SDK input fields.
    private static final int WET = 1 << 16, TRANSMISSION = 1 << 17, VOLUME = 1 << 18;
    private static final int MOTION = 1 << 19, PRIOR = 1 << 20, LENS = 1 << 21;
    private final RtxSceneBudget budget = new RtxSceneBudget();
    private float lastClock;
    private boolean guideHistory;
    private int sampling;
    private final Slot[] slots = {new Slot(), new Slot()};
    private final Matrix4f previousClip = new Matrix4f();
    private final Vector4f environment = new Vector4f();
    private final boolean photo = "photo".equalsIgnoreCase(System.getProperty("fish.rtx.preset", "extreme"));
    private final int depth = Math.clamp(Integer.getInteger("fish.rtx.depth", photo ? 16 : 8), 1, 16);
    private final int limit = Math.clamp(Integer.getInteger("fish.rtx.samples", photo ? 4096 : 128), 1, 4096);
    private final int captureSamples = Math.clamp(Integer.getInteger("fish.rtx.captureSamples", 256), 1, limit);
    private final int spp = Math.clamp(Integer.getInteger("fish.rtx.spp", 2), 1, 8);
    private final int debug = switch (System.getProperty("fish.rtx.debug", "")) {
        case "albedo" -> 1;
        case "normal" -> 2;
        case "coverage" -> 3;
        case "material" -> 4;
        case "lights" -> 5;
        case "actors" -> 6;
        case "pbr" -> 7;
        case "restir" -> 8;
        case "giReuse" -> 9;
        case "wetness" -> 10;
        case "transmission" -> 11;
        case "localFog" -> 12;
        case "motion" -> 13;
        case "lod" -> 14;
        default -> 0;
    };
    private final boolean weather = enabled("weather") && !photo && debug == 0;
    private final boolean parallax = enabled("parallax") && enabled("pbr");
    private final boolean motion = enabled("motion") && !photo && (debug == 0 || debug == 13);
    private final float aperture = photo && debug == 0 ? lensValue("aperture",0,0,.25f) : 0;
    private final float focus = lensValue("focus",6,.25f,256);
    private static float lensValue(String key, float fallback, float min, float max) {
        try {
            float value = Float.parseFloat(System.getProperty("fish.rtx."+key,""));
            return Float.isFinite(value) ? Math.clamp(value,min,max) : fallback;
        } catch (NumberFormatException ignored) { return fallback; }
    }
    private final boolean denoise = debug == 0 && !"false".equalsIgnoreCase(System.getProperty("fish.rtx.denoise"));
    private final boolean waterRequested = debug != 3 && !"false".equalsIgnoreCase(System.getProperty("fish.rtx.water"));
    boolean water;
    private final boolean adaptive = !"false".equalsIgnoreCase(System.getProperty("fish.rtx.adaptiveFilter"));
    private static boolean enabled(String name) {
        return !"false".equalsIgnoreCase(System.getProperty("fish.rtx." + name));
    }

    private final int options = (enabled("pbr") && TerrainLightingData.MATERIAL_MAPS ? PBR : 0)
            | (enabled("wetness") && TerrainLightingData.MATERIALS ? WET : 0)
            | (enabled("transmission") ? TRANSMISSION : 0)
            | (enabled("localFog") ? VOLUME : 0)
            | (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.glass")) && debug != 3 ? 2 : 0)
            | (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.lights")) ? 4 : 0)
            | (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.atmosphere")) ? 8 : 0)
            | (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.clouds")) ? 16 : 0)
            | (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.shafts")) ? 32 : 0)
            | (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.caustics")) ? 64 : 0);
    private long descriptorLayout, pool, layout, pipeline, filter;
    private int next, sequence, seed;
    private boolean filterValid;
    private int[] lastLights;
    private long lastEnvironment;
    private boolean lastWater;
    private final Vector4f previousEye = new Vector4f();
    private long lastAtlas, lastSession;
    private RtxScene.Snapshot previous;
    private double x, y, z;
    private float lastAlpha;
    private int samples;
    private boolean initialized, reported, oversized, lastDynamic;
    private final boolean diagnostics = Boolean.getBoolean("fish.rtx.dynamicStats");
    private int frames;
    boolean reused;

    static int sceneOptions(int flags, boolean water, boolean emitters, float rain) {
        if (!emitters || (flags & 12) != 12) flags &= ~VOLUME;
        if (!(rain > 0)) flags &= ~WET;
        if (!water && (flags & 2) == 0) flags &= ~TRANSMISSION;
        return flags;
    }

    RtxPathTracer(VulkanContext vk) {
        this.vk = vk;
        structures = new RayStructures(new KhrRayScene(vk));
    }

    void prepareWater(boolean available) { water = waterRequested && available; }

    void create(LegacyTextures textures, TerrainTargets targets) {
        try (var stack = MemoryStack.stackPush()) {
            var props = VkFormatProperties.calloc(stack);
            vkGetPhysicalDeviceFormatProperties(vk.physical, TerrainTargets.GEOMETRY, props);
            if ((props.optimalTilingFeatures() & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) == 0)
                throw new IllegalStateException("No RGBA32F storage image support");
            if (debug == 0 && !"false".equalsIgnoreCase(System.getProperty("fish.rtx.post"))) {
                post = new RtxPost(vk);
                post.create(targets);
            }
            sdk = !photo && debug == 0 && vk.reconstruction.create(vk, targets.lightWidth, targets.lightHeight);
            if (sdk) types = new int[]{AS, BUFFER, IMAGE, IMAGE, IMAGE, IMAGE, IMAGE, IMAGE, IMAGE, IMAGE,
                    IMAGE, IMAGE, IMAGE, IMAGE, IMAGE, BUFFER, BUFFER, IMAGE, IMAGE, IMAGE};
            width = sdk ? vk.reconstruction.width : targets.lightWidth;
            height = sdk ? vk.reconstruction.height : targets.lightHeight;
            if (!photo && (debug == 0 || debug == 8 || debug == 9) && height <= vk.maxTextureSize / 2) {
                if (enabled("restir") && (options & 4) != 0
                        && !"false".equalsIgnoreCase(System.getProperty("fish.rt.spatialLights"))) sampling |= DI;
                if (enabled("giReuse")) sampling |= GI;
            }
            // One receiver and one reservoir texel per traced pixel. Swap only after a dispatch
            // that produced samples, independently of the optional denoiser and the frame slot.
            try {
                allocateBanks();
            } catch (IllegalStateException failure) {
                if (sampling == 0 || failure instanceof VulkanContext.DeviceLost) throw failure;
                for (var bank : reservoirs) bank.close(vk);
                sampling = 0;
                System.err.println("FishLoader RTX disabling sampling history: " + failure.getMessage());
                allocateBanks();
            }
            history.create(vk, width, height, TerrainTargets.GEOMETRY, VK_IMAGE_USAGE_STORAGE_BIT);
            guideHistory = motion && (sdk || debug == 13);
            boolean full = denoise && !sdk || guideHistory;
            for (var target : filtered)
                target.create(vk, full ? width : 1, full ? height : 1,
                        VK_FORMAT_R32G32B32A32_UINT, VK_IMAGE_USAGE_STORAGE_BIT);
            var out = stack.mallocLong(1);
            var bindings = VkDescriptorSetLayoutBinding.calloc(types.length, stack);
            for (int i = 0; i < types.length; i++)
                bindings.get(i).binding(i).descriptorType(types[i]).descriptorCount(1).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            check(vkCreateDescriptorSetLayout(vk.device, VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .pBindings(bindings), null, out), "Create RTX descriptors");
            descriptorLayout = out.get(0);
            var sizes = VkDescriptorPoolSize.calloc(3, stack);
            sizes.get(0).type(AS).descriptorCount(slots.length);
            sizes.get(1).type(BUFFER).descriptorCount((sdk ? 3 : 2) * slots.length);
            sizes.get(2).type(IMAGE).descriptorCount((sdk ? 16 : 6) * slots.length);
            check(vkCreateDescriptorPool(vk.device, VkDescriptorPoolCreateInfo.calloc(stack).sType$Default()
                    .maxSets(slots.length).pPoolSizes(sizes), null, out), "Create RTX descriptor pool");
            pool = out.get(0);
            var allocate = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool)
                    .pSetLayouts(stack.longs(descriptorLayout));
            for (var slot : slots) {
                check(vkAllocateDescriptorSets(vk.device, allocate, out), "Allocate RTX descriptor");
                slot.set = out.get(0);
            }
            var push = VkPushConstantRange.calloc(1, stack);
            push.get(0).stageFlags(VK_SHADER_STAGE_COMPUTE_BIT).size(ComputePipeline.LIGHT_PUSH_SIZE);
            var info = VkPipelineLayoutCreateInfo.calloc(stack).sType$Default().pPushConstantRanges(push)
                    .pSetLayouts(stack.longs(textures.layout, textures.stateLayout, targets.layout, descriptorLayout));
            check(vkCreatePipelineLayout(vk.device, info, null, out), "Create RTX layout");
            layout = out.get(0);
            pipeline = ComputePipeline.compile(vk, layout, sdk ? "rtx-sdk.comp.spv" : "rtx.comp.spv");
            if (sdk) vk.reconstruction.compile(vk, layout);
            else if (denoise) filter = ComputePipeline.compile(vk, layout, "rtx_filter.comp.spv");
        }
    }

    private void allocateBanks() {
        for (var bank : reservoirs)
            bank.create(vk, sampling == 0 ? 1 : width, sampling == 0 ? 1 : height * 2,
                    VK_FORMAT_R32G32B32A32_UINT, VK_IMAGE_USAGE_STORAGE_BIT);
    }

    private final class Slot {
        long set;
        final RtxScene.Arena arena = new RtxScene.Arena();
        UploadBuffer attributes, dynamic;
        final RtxDynamicScene.Upload actorUpload = new RtxDynamicScene.Upload();
        int used, underused;
        RtxScene.Snapshot uploaded;

        void bind(int index, long top, RtxScene.Snapshot scene, RtxDynamicScene actors, long hdr) {
            int bytes = Math.toIntExact(scene.words() * 4);
            // A long stay in a small area should release a large travel arena after its fence.
            underused = attributes != null && attributes.data.capacity() > Math.max(4L << 20, bytes * 4L)
                    ? underused + 1 : 0;
            if (uploaded != scene || underused >= 120) {
                boolean resize = attributes == null || attributes.data.capacity() < bytes || underused >= 120;
                if (resize) {
                    underused = 0;
                    int capacity = (int)Math.min(Math.min(vk.maxStorageBufferRange, Integer.MAX_VALUE),
                            Math.max(4L << 20, bytes * 3L / 2));
                    var next = new UploadBuffer(vk, capacity, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
                    if (attributes != null) attributes.close();
                    attributes = next;
                }
                used = arena.update(scene, attributes.data, resize, attributes::flush);
                uploaded = scene;
            }
            int size = actors.bytes();
            boolean resized = dynamic == null || dynamic.data.capacity() < size;
            if (resized) {
                var next = new UploadBuffer(vk, Math.max(4096, size + size/4), VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
                if (dynamic != null) dynamic.close();
                dynamic = next;
            }
            var reproject = new Matrix4f(previousClip).translate((float)(scene.x() - x),
                    (float)(scene.y() - y), (float)(scene.z() - z));
            reproject.get(RtxDynamicScene.REPROJECTION * 4, dynamic.data);
            // The first light record reserves its last two words for per-frame parameters.
            actors.lens(lastClock,aperture,focus);
            // Upload.write flushes the entire header, including the matrix.
            actorUpload.write(actors, dynamic.data, scene.instances().size(), resized, dynamic::flush);
            try (var stack = MemoryStack.stackPush()) {
                var writes = VkWriteDescriptorSet.calloc(types.length, stack);
                for (int i = 0; i < types.length; i++)
                    writes.get(i).sType$Default().dstSet(set).dstBinding(i).descriptorCount(1).descriptorType(types[i]);
                writes.get(0).pNext(VkWriteDescriptorSetAccelerationStructureKHR.calloc(stack).sType$Default()
                        .pAccelerationStructures(stack.longs(top)));
                var table = VkDescriptorBufferInfo.calloc(1, stack);
                table.get(0).buffer(attributes.buffer).range(used);
                writes.get(1).pBufferInfo(table);
                var models = VkDescriptorBufferInfo.calloc(1, stack);
                models.get(0).buffer(dynamic.buffer).range(size);
                int modelBinding = sdk ? 16 : 6;
                writes.get(modelBinding).pBufferInfo(models);
                for (int i = 0; i < 2; i++) {
                    var image = VkDescriptorImageInfo.calloc(1, stack);
                    image.get(0).imageView(reservoirs[writeBank ^ (1-i)].view).imageLayout(VK_IMAGE_LAYOUT_GENERAL);
                    writes.get(modelBinding + 1 + i).pImageInfo(image);
                }
                if (sdk) {
                    var camera = VkDescriptorBufferInfo.calloc(1, stack);
                    camera.get(0).buffer(vk.reconstruction.cameras[index].buffer).range(704);
                    writes.get(15).pBufferInfo(camera);
                    var spec = VkDescriptorImageInfo.calloc(1, stack);
                    spec.get(0).imageView(vk.reconstruction.images[9].view).imageLayout(VK_IMAGE_LAYOUT_GENERAL);
                    writes.get(19).pImageInfo(spec);
                }
                for (int i = 2; i < (sdk ? 15 : 6); i++) {
                    var image = VkDescriptorImageInfo.calloc(1, stack);
                    long view = switch (i) {
                        case 2 -> history.view;
                        case 3 -> hdr;
                        case 4 -> filtered[1 - next].view;
                        case 5 -> filtered[next].view;
                        default -> vk.reconstruction.images[i-6].view;
                    };
                    image.get(0).imageView(view).imageLayout(VK_IMAGE_LAYOUT_GENERAL);
                    writes.get(i).pImageInfo(image);
                }
                vkUpdateDescriptorSets(vk.device, writes, null);
            }
        }
    }

    boolean trace(Frame frame, int index, RtxScene scene, RtxDynamicScene actors, TerrainLightingData data,
                  long atlas, long grid, TerrainTargets targets, float alpha, boolean capture) {
        var cmd = frame.cmd;
        int sx = RtxDynamicScene.origin(data.x), sy = RtxDynamicScene.origin(data.y), sz = RtxDynamicScene.origin(data.z);
        boolean stream = scene.streaming() && !photo && debug != 3;
        scene.poll(sx,sy,sz,!stream || capture);
        var snapshot = scene.snapshot(sx,sy,sz);
        if (stream) snapshot = budget.select(snapshot,structures::resident,
                Math.min(vk.maxStorageBufferRange,Integer.MAX_VALUE)/4,capture);
        structures.completed(index);
        if (actors.bytes() > vk.maxStorageBufferRange || snapshot.words() * 4 > Math.min(vk.maxStorageBufferRange, Integer.MAX_VALUE)) {
            if (!oversized) System.err.println("FishLoader RTX material buffer exceeds device limit, using Cinematic");
            oversized = true;
            return false;
        }
        var slot = slots[index];
        long started = diagnostics ? System.nanoTime() : 0;
        try {
            if (snapshot.instances().isEmpty()) {
                structures.update(index, cmd, java.util.List.of());
                previous = null;
                filterValid = false;
                return false;
            }
            var instances = actors.instances(snapshot);
            frame.markStructures(true);
            long top = structures.update(index, cmd, instances);
            frame.markStructures(false);
            if (top == 0) return false;
            slot.bind(index, top, snapshot, actors, targets.hdrView());
        } catch (Throwable failure) {
            NativeSun.disable(vk, failure);
            return false;
        }
        String streamStats = stream ? budget.stats() : "";
        if (diagnostics && (capture || frames++ % 120 == 0)) {
            long micros = (System.nanoTime() - started)/1000;
            System.out.println("FishLoader RTX dynamic" + actors.diagnostics() + " asRecordAndUploadUs=" + micros
                    + " asStorageBytes=" + structures.storageBytes() + streamStats + " pendingCpu=" + scene.pending() + " " + structures.stats());
        }
        boolean dynamic = actors.flags() != 0;
        boolean coherent = !data.reset && previous != null && lastSession == data.sessionId && lastAtlas == atlas
                && lastAlpha == alpha && lastWater == water && lastEnvironment == data.environmentRevision;
        boolean sameLights = lastLights == data.emitters;
        boolean temporal = coherent && (motion || (!dynamic && !lastDynamic && sameLights)) && filterValid && environment.equals(data.environment, .002f)
                && Math.abs(x - data.x) < 4 && Math.abs(y - data.y) < 4 && Math.abs(z - data.z) < 4;
        reused = coherent && sameLights && !dynamic && !lastDynamic && previous == snapshot
                && previousClip.equals(data.clip) && x == data.x && y == data.y && z == data.z
                && environment.equals(data.environment);
        // A changing wave or cloud phase must not be baked into the progressive mean.
        if (!photo && debug == 0 && data.palette != null && data.palette[63] != lastClock
                && (water || weather && (options & 16) != 0 && data.environment.w > .5f)) reused = false;
        boolean readHistory = sampling != 0 && coherent && sameLights && previous.x() == snapshot.x()
                && previous.y() == snapshot.y() && previous.z() == snapshot.z()
                && Math.abs(x-data.x) < 4 && Math.abs(y-data.y) < 4 && Math.abs(z-data.z) < 4
                && lastView.m20()*data.inverse.m20() + lastView.m21()*data.inverse.m21()
                    + lastView.m22()*data.inverse.m22() > .866f && environment.equals(data.environment, .002f);
        boolean reservoirDebug = debug == 8 || debug == 9;
        boolean rainJump = Math.abs(environment.y - data.environment.y) > .05f;
        boolean resetGuides = !coherent || rainJump || (!motion && (dynamic != lastDynamic || !sameLights))
                || Math.abs(x-data.x)>=4 || Math.abs(y-data.y)>=4 || Math.abs(z-data.z)>=4
                || lastView.m20()*data.inverse.m20()+lastView.m21()*data.inverse.m21()+lastView.m22()*data.inverse.m22()<.866f;
        temporal &= !resetGuides;
        if (reservoirDebug || debug == 13) reused = false;
        if (sdk) {
            reused = false;
            vk.reconstruction.prepare(cmd, index, data, targets, resetGuides, data.x-x, data.y-y, data.z-z);
        }
        if (!reused) {
            samples = 0;
            seed = photo || (debug != 0 && !reservoirDebug) ? 0 : ++sequence;
        }
        boolean exposure = photo && capture && debug == 0;
        int goal = (debug >= 8 && debug <= 11 || debug >= 13) ? 1 : exposure ? Math.max(samples, captureSamples) : Math.min(samples + spp, limit);
        int batchSize = exposure ? Math.clamp(32_000_000 / targets.lightWidth / targets.lightHeight, 1, 16) : spp;
        int before = samples;
        boolean filterFrame = denoise && !exposure && !sdk;
        long access = VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT;
        Frame.transition(cmd, history.image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                VK_IMAGE_LAYOUT_GENERAL, STAGE, access, STAGE, access);
        for (var bank : reservoirs)
            Frame.transition(cmd, bank.image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_GENERAL, STAGE, access, STAGE, access);
        for (var target : filtered)
            Frame.transition(cmd, target.image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_GENERAL, STAGE, access, STAGE, access);
        int active = sceneOptions(options, water, data.hasSpatialEmitters() || (actors.flags() & 2048) != 0,
                data.environment.y);
        targets.beginRtx(cmd);
        try (var stack = MemoryStack.stackPush()) {
            var constants = stack.calloc(ComputePipeline.LIGHT_PUSH_SIZE);
            data.clip.invert(new Matrix4f()).get(0, constants);
            data.environment.get(64, constants);
            constants.putInt(88, depth).putInt(92, debug).putFloat(96, alpha);
            int flags = active | sampling | (readHistory ? READ_HISTORY : 0) | actors.flags()
                    | (sdk ? vk.reconstruction.guideFlags() : 0) | (water ? 1 : 0);
            if (guideHistory) flags |= MOTION | (!resetGuides && filterValid ? PRIOR : 0);
            if (aperture > 0) flags |= LENS;
            if (stream && (scene.pending() != 0 || budget.partial())) flags |= 1 << 23;
            if (parallax) flags |= 1 << 24;
            if (weather) flags |= 1 << 25;
            constants.putInt(104, flags).putInt(108, seed);
            data.glass.get(112, constants);
            var sets = stack.longs(atlas, grid, targets.set(), slot.set);
            do {
                int count = Math.min(batchSize, goal - samples);
                constants.putInt(80, samples).putInt(84, count).putInt(100, !filterFrame && samples + count == goal ? 1 : 0);
                vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
                vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, sets, null);
                vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, constants);
                vkCmdDispatch(cmd, (width + 7) / 8, (height + 7) / 8, 1);
                samples += count;
                if (samples < goal) {
                    frame.flushPhoto(vk);
                    Frame.transition(cmd, history.image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                            STAGE, access, STAGE, access);
                }
            } while (samples < goal);
            if (filterFrame) {
                Frame.transition(cmd, history.image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                        STAGE, VK_ACCESS_2_SHADER_WRITE_BIT, STAGE, VK_ACCESS_2_SHADER_READ_BIT);
                int ox = snapshot.x(), oy = snapshot.y(), oz = snapshot.z();
                new Matrix4f(previousClip).translate((float)(ox - x), (float)(oy - y), (float)(oz - z)).get(0, constants);
                constants.putFloat(64, previousEye.x + (float)(x - ox)).putFloat(68, previousEye.y + (float)(y - oy))
                        .putFloat(72, previousEye.z + (float)(z - oz)).putInt(76, temporal && !reused ? 1 : 0)
                        .putInt(80, samples).putInt(84, adaptive ? 1 : 0)
                        .putInt(88, dynamic || lastDynamic || !sameLights ? 1 : 0);
                vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, filter);
                vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, constants);
                vkCmdDispatch(cmd, (targets.lightWidth + 7) / 8, (targets.lightHeight + 7) / 8, 1);
                next = 1 - next;
            }
        }
        if (sdk) vk.reconstruction.run(cmd, index, targets, layout, slot.set, capture);
        targets.endRtx(cmd);
        if (sampling != 0 && samples > before) writeBank ^= 1;
        lastView.set(data.inverse);
        initialized = true;
        if (guideHistory) next ^= 1;
        filterValid = filterFrame || guideHistory;
        lastClock = data.palette == null ? 0 : data.palette[63];
        previousEye.set(data.inverse.m30(), data.inverse.m31(), data.inverse.m32(), 1);
        actors.submitted(snapshot);
        lastDynamic = dynamic;
        lastWater = water;
        lastLights = data.emitters;
        lastEnvironment = data.environmentRevision;
        previous = snapshot;
        previousClip.set(data.clip);
        lastSession = data.sessionId;
        lastAtlas = atlas;
        lastAlpha = alpha;
        x = data.x;
        y = data.y;
        z = data.z;
        environment.set(data.environment);
        FrameMetrics.rtxBackend = sdk ? vk.reconstruction.backend() : photo ? "KHR Photo" : filterFrame ? "KHR + Filter" : "KHR";
        FrameMetrics.rtxPending = scene.pending() + (stream ? budget.queued() : 0);
        FrameMetrics.rtxTrimmed = stream ? budget.trimmed() : 0;
        FrameMetrics.rtxAs = structures.storageBytes();
        if (capture || !reported || (samples > before && (samples == 32 || samples == 128 || samples == 512 || samples == limit))) {
            System.out.println("FishLoader RTX KHR " + targets.lightWidth + "x" + targets.lightHeight
                    + " sections=" + snapshot.instances().size() + " triangles=" + (snapshot.words() - snapshot.instances().size()) / 10
                    + actors.diagnostics() + " depth=" + depth + " samples=" + samples + "/" + limit + " debug=" + debug + " capture=" + capture + " alpha=" + alpha
                    + " streaming=" + stream + streamStats + " pendingCpu=" + scene.pending()
                    + " motion=" + motion + " guideHistory=" + (guideHistory && !resetGuides)
                    + " weatherMotion=" + weather + " parallax=" + (parallax && (options & PBR)!=0)
                    + " aperture=" + aperture + " focus=" + focus
                    + " pbr=" + ((options & PBR) != 0 && data.maps != null && data.maps.length > TerrainLightingData.MAP_WORDS)
                    + " restir=" + ((sampling & DI) != 0) + " giReuse=" + ((sampling & GI) != 0)
                    + " rain=" + data.environment.y + " wetness=" + ((active & WET) != 0)
                    + " transmission=" + ((active & TRANSMISSION) != 0) + " localFog=" + ((active & VOLUME) != 0)
                    + " reservoirHistory=" + (readHistory && samples > before)
                    + " adaptive=" + (filterFrame && adaptive) + " filter=" + filterFrame + " temporal=" + (filterFrame && temporal && !reused) + " options=" + ((options & 127) | (water ? 1 : 0)));
            reported = true;
        }
        return true;
    }

    void invalidate() { previous = null; }

    @Override public void close() {
        if (post != null) post.close();
        vk.reconstruction.release(vk);
        if (filter != 0) vkDestroyPipeline(vk.device, filter, null);
        if (pipeline != 0) vkDestroyPipeline(vk.device, pipeline, null);
        if (layout != 0) vkDestroyPipelineLayout(vk.device, layout, null);
        if (pool != 0) vkDestroyDescriptorPool(vk.device, pool, null);
        if (descriptorLayout != 0) vkDestroyDescriptorSetLayout(vk.device, descriptorLayout, null);
        for (var slot : slots) {
            if (slot.attributes != null) slot.attributes.close();
            if (slot.dynamic != null) slot.dynamic.close();
        }
        structures.close();
        history.close(vk);
        for (var bank : reservoirs) bank.close(vk);
        for (var target : filtered) target.close(vk);
    }
}
