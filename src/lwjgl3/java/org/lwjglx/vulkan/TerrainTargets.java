package org.lwjglx.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** Extent-owned surfaces. The single graphics queue orders reuse, including across frame slots. */
public final class TerrainTargets implements AutoCloseable {
    public static final int GEOMETRY = VK_FORMAT_R32G32B32A32_SFLOAT;
    static final int ENERGY = VK_FORMAT_R8G8B8A8_UNORM;
    static final int HDR = VK_FORMAT_R16G16B16A16_SFLOAT;
    private static final int HISTORY = VK_FORMAT_R32G32B32A32_UINT;
    private static final long READERS = VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT;
    private static final int SAMPLED = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
    private static final int STORAGE = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
    private final VulkanContext vk;
    private final ColorTarget[] images = {new ColorTarget(), new ColorTarget(), new ColorTarget(),
            new ColorTarget(), new ColorTarget(), new ColorTarget(), new ColorTarget(), new ColorTarget()};
    static final float SCALE = VulkanContext.CINEMATIC && !VulkanContext.RTX ? scale(System.getProperty("fish.rt.renderScale", "1")) : 1;
    int lightWidth, lightHeight;

    static float scale(String value) {
        try {
            float scale = Float.parseFloat(value);
            if (scale >= .5f && scale <= 1) return scale;
        } catch (NumberFormatException ignored) {}
        System.err.println("FishLoader ignoring fish.rt.renderScale=" + value + " (expected 0.5 to 1.0)");
        return 1;
    }

    static final boolean TAA = VulkanContext.CINEMATIC && !VulkanContext.RTX && Boolean.getBoolean("fish.rt.taa");
    static final boolean TEMPORAL_UPSCALE = TAA && SCALE < 1 && Boolean.getBoolean("fish.rt.temporalUpscale");
    // Read one resolved color/depth texture and write the other in the tone map pass.
    private final ColorTarget[] temporal = {new ColorTarget(), new ColorTarget()};
    final LightingCache cache = new LightingCache();
    private final long[] sets = new long[2];
    private long sampler, pool;
    long layout;
    private boolean initialized;
    // Binding 7 holds one or two specular planes and optionally two local-light
    // planes. Sharing R32_UINT keeps the storage image count at four.
    private int reflectionRows;
    boolean splitDenoise;
    static final boolean SUN_SHAFTS = VulkanContext.CINEMATIC && !"false".equalsIgnoreCase(System.getProperty("fish.rt.sunShafts"));
    static final int SHAFT_TILE = 8;

    int reflectionOffset() { return next * reflectionRows; }
    private int next;

    TerrainTargets(VulkanContext vk) { this.vk = vk; }

    private void require(int format, int flags) {
        try (var stack = MemoryStack.stackPush()) {
            var properties = VkFormatProperties.malloc(stack);
            vkGetPhysicalDeviceFormatProperties(vk.physical, format, properties);
            if ((properties.optimalTilingFeatures() & flags) != flags)
                throw new IllegalStateException("Missing terrain image support for format " + format);
        }
    }

    boolean rtxStorage;

    void create(int outputWidth, int outputHeight, int format) {
        // Raster coverage, depth and temporal history stay on the swapchain grid.
        lightWidth = Math.round(outputWidth * SCALE);
        lightHeight = Math.round(outputHeight * SCALE);
        require(format, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BLEND_BIT);
        require(GEOMETRY, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT);
        require(ENERGY, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT);
        require(HISTORY, VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT);
        int size = VulkanContext.CINEMATIC ? 8 : 5;
        if (VulkanContext.CINEMATIC) {
            int rows = (lightHeight + 1) / 2;
            if (TerrainLightingData.REFLECTION_HISTORY && rows * 2 <= vk.maxTextureSize)
                reflectionRows = rows;
            splitDenoise = TerrainLightingData.SKY_TRANSPORT && Boolean.getBoolean("fish.rt.splitDenoise")
                    && !"false".equalsIgnoreCase(System.getProperty("fish.rt.spatialLights"))
                    && rows * 3 + reflectionRows <= vk.maxTextureSize;
            require(HDR, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT);
            require(VK_FORMAT_R32_SFLOAT, VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT);
            require(VK_FORMAT_R32_UINT, VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT);
        }
        try (var stack = MemoryStack.stackPush()) {
            if (VulkanContext.RTX && vk.nativeRays) {
                var properties = VkFormatProperties.malloc(stack);
                vkGetPhysicalDeviceFormatProperties(vk.physical, HDR, properties);
                rtxStorage = (properties.optimalTilingFeatures() & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) != 0;
                if (!rtxStorage) System.err.println("FishLoader RTX requires HDR storage images, using Cinematic");
            }
            int count = size + (VulkanContext.CINEMATIC ? 1 : 0) + (TAA ? 1 : 0);
            var bindings = VkDescriptorSetLayoutBinding.calloc(count, stack);
            if (VulkanContext.CINEMATIC) {
                cache.create(vk, stack, lightWidth, lightHeight);
                bindings.get(8).binding(8).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                        .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            }
            if (TAA) {
                bindings.get(9).binding(9).descriptorCount(1).descriptorType(SAMPLED)
                        .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT);
                for (var target : temporal)
                    target.create(vk, outputWidth, outputHeight, HDR, VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
            }
            for (int i = 0; i < size; i++) {
                boolean full = sampled(i);
                // Keep exposure at (0,0). The following columns hold the sun visibility masks.
                int w = i < 3 ? outputWidth : i == 5 ? lightWidth : (lightWidth + 1) / 2;
                int h = i < 3 ? outputHeight : i == 5 ? lightHeight : (lightHeight + 1) / 2;
                if (i == 7) h += reflectionRows + (splitDenoise ? 2 * h : 0);
                if (i == 6) {
                    w = SUN_SHAFTS ? 1 + (lightWidth + SHAFT_TILE - 1) / SHAFT_TILE : 1;
                    h = SUN_SHAFTS ? (lightHeight + SHAFT_TILE - 1) / SHAFT_TILE : 1;
                }
                images[i].create(vk, w, h,
                        i == 5 ? HDR : i == 6 ? VK_FORMAT_R32_SFLOAT : i == 7 ? VK_FORMAT_R32_UINT
                                : i == 0 ? GEOMETRY : full ? ENERGY : HISTORY,
                        full ? VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT
                                | (i == 5 && rtxStorage ? VK_IMAGE_USAGE_STORAGE_BIT : 0) : VK_IMAGE_USAGE_STORAGE_BIT,
                        i == 0 && vk.nativeRays && VulkanContext.MAC ? ColorTarget.exportTexture(stack) : 0);
                bindings.get(i).binding(i).descriptorCount(1).descriptorType(full ? SAMPLED : STORAGE)
                        .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT | VK_SHADER_STAGE_FRAGMENT_BIT);
            }
            var out = stack.mallocLong(1);
            var layoutInfo = VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default().pBindings(bindings);
            check(vkCreateDescriptorSetLayout(vk.device, layoutInfo, null, out), "Create terrain target layout");
            layout = out.get(0);
            var samplerInfo = VkSamplerCreateInfo.calloc(stack).sType$Default();
            check(vkCreateSampler(vk.device, samplerInfo, null, out), "Create terrain target sampler");
            sampler = out.get(0);
            var sizes = VkDescriptorPoolSize.calloc(VulkanContext.CINEMATIC ? 3 : 2, stack);
            if (VulkanContext.CINEMATIC) sizes.get(2).type(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(sets.length);
            int sampledCount = VulkanContext.CINEMATIC ? 4 : 3;
            sizes.get(0).type(SAMPLED).descriptorCount(sets.length * (sampledCount + (TAA ? 1 : 0)));
            sizes.get(1).type(STORAGE).descriptorCount(sets.length * (size - sampledCount));
            var poolInfo = VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(2).pPoolSizes(sizes);
            check(vkCreateDescriptorPool(vk.device, poolInfo, null, out), "Create terrain target pool");
            pool = out.get(0);
            var allocation = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool)
                    .pSetLayouts(stack.longs(layout));
            for (int pair = 0; pair < 2; pair++) {
                check(vkAllocateDescriptorSets(vk.device, allocation, out), "Allocate terrain target set");
                sets[pair] = out.get(0);
                var writes = VkWriteDescriptorSet.calloc(count, stack);
                if (TAA) {
                    var info = VkDescriptorImageInfo.calloc(1, stack);
                    info.get(0).imageView(temporal[pair ^ 1].view).sampler(sampler)
                            .imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                    writes.get(9).sType$Default().dstSet(sets[pair]).dstBinding(9).descriptorCount(1)
                            .descriptorType(SAMPLED).pImageInfo(info);
                }
                if (VulkanContext.CINEMATIC) cache.bind(stack, writes.get(8), sets[pair]);
                for (int i = 0; i < size; i++) {
                    var info = VkDescriptorImageInfo.calloc(1, stack);
                    int index = pair == 1 && (i == 3 || i == 4) ? 7 - i : i;
                    info.get(0).imageView(images[index].view).sampler(sampled(i) ? sampler : 0)
                            .imageLayout(sampled(i) ? VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL : VK_IMAGE_LAYOUT_GENERAL);
                    writes.get(i).sType$Default().dstSet(sets[pair]).dstBinding(i).descriptorCount(1)
                            .descriptorType(sampled(i) ? SAMPLED : STORAGE).pImageInfo(info);
                }
                vkUpdateDescriptorSets(vk.device, writes, null);
            }
        }
    }

    // Bindings 0..2 (G-buffer) and 5 (HDR) are sampled. Only histories 3/4 swap.
    private static boolean sampled(int i) { return i < 3 || i == 5; }

    long beginTemporal(VkCommandBuffer cmd) {
        // Transition even on the first frame. The descriptor is statically used,
        // but the shader skips history reads until a visible frame was submitted.
        Frame.transition(cmd, temporal[next ^ 1].image,
                initialized ? VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL : VK_IMAGE_LAYOUT_UNDEFINED,
                VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT, VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT,
                VK_ACCESS_2_SHADER_READ_BIT);
        Frame.transition(cmd, temporal[next].image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT,
                VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT, VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT);
        return temporal[next].view;
    }

    long exposureView() { return images[6].view; }

    void editRtx(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[5].image, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_IMAGE_LAYOUT_GENERAL,
                READERS, VK_ACCESS_2_SHADER_READ_BIT, VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT,
                VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
    }

    public long hdrView() { return images[5].view; }

    public void beginRtx(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[5].image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_GENERAL,
                READERS, VK_ACCESS_2_SHADER_READ_BIT, VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT);
    }

    public void endRtx(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[5].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT, READERS, VK_ACCESS_2_SHADER_READ_BIT);
    }

    long beginHdr(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[5].image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                READERS, VK_ACCESS_2_SHADER_READ_BIT, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT);
        return images[5].view;
    }

    void beforeMeter(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[5].image, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT, READERS, VK_ACCESS_2_SHADER_READ_BIT);
    }

    void beforeAtmosphere(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[6].image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                VK_IMAGE_LAYOUT_GENERAL, READERS, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
    }

    void atmosphereReady(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[6].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
    }

    public long geometry() { return images[0].image; }

    public long set() { return sets[next]; }

    void attach(VkCommandBuffer cmd, VkRenderingAttachmentInfo.Buffer attachments) {
        for (int i = 0; i < 3; i++) {
            Frame.transition(cmd, images[i].image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    READERS, VK_ACCESS_2_SHADER_READ_BIT, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT);
            attachments.get(i + 1).sType$Default().imageView(images[i].view)
                    .imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR).storeOp(VK_ATTACHMENT_STORE_OP_STORE);
        }
    }

    void beforeTrace(VkCommandBuffer cmd) {
        // Read the last submitted half and overwrite the other, including background.
        if (VulkanContext.CINEMATIC)
            Frame.transition(cmd, images[7].image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_GENERAL, READERS, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
        for (int i = 0; i < 3; i++)
            Frame.transition(cmd, images[i].image, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT, READERS, VK_ACCESS_2_SHADER_READ_BIT);
        for (int i = 3; i < 5; i++)
            Frame.transition(cmd, images[i].image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_GENERAL, READERS, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
    }

    void beforeDiffuseFilter(VkCommandBuffer cmd) {
        if (splitDenoise)
            Frame.transition(cmd, images[7].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
        // The old samples have all been read. The new history becomes the filter input.
        Frame.transition(cmd, images[3 + next].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT);
        Frame.transition(cmd, images[4 - next].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
    }

    void afterTrace(VkCommandBuffer cmd) {
        if (TerrainLightingData.SKY_TRANSPORT)
            Frame.transition(cmd, images[3 + next].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
        if (VulkanContext.CINEMATIC)
            Frame.transition(cmd, images[7].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
        Frame.transition(cmd, images[4 - next].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
    }

    void submitted() {
        initialized = true;
        next ^= 1;
    }

    @Override public void close() {
        if (pool != 0) vkDestroyDescriptorPool(vk.device, pool, null);
        if (sampler != 0) vkDestroySampler(vk.device, sampler, null);
        if (layout != 0) vkDestroyDescriptorSetLayout(vk.device, layout, null);
        cache.close(vk);
        for (var image : images) image.close(vk);
        for (var image : temporal) image.close(vk);
    }

    public int lightWidth() { return lightWidth; }
    public int lightHeight() { return lightHeight; }
    public long layout() { return layout; }
}
