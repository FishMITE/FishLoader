package org.lwjglx.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** Extent-owned surfaces. The single graphics queue orders reuse, including across frame slots. */
final class TerrainTargets implements AutoCloseable {
    static final int GEOMETRY = VK_FORMAT_R32G32B32A32_SFLOAT;
    static final int ENERGY = VK_FORMAT_R8G8B8A8_UNORM;
    static final int HDR = VK_FORMAT_R16G16B16A16_SFLOAT;
    private static final int HISTORY = VK_FORMAT_R32G32B32A32_UINT;
    private static final long READERS = VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT;
    private static final int SAMPLED = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
    private static final int STORAGE = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
    private final VulkanContext vk;
    private final ColorTarget[] images = {new ColorTarget(), new ColorTarget(), new ColorTarget(),
            new ColorTarget(), new ColorTarget(), new ColorTarget(), new ColorTarget()};
    private final long[] sets = new long[2];
    private long sampler, pool;
    long layout;
    private boolean initialized;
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

    void create(int width, int height, int format) {
        require(format, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BLEND_BIT);
        require(GEOMETRY, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT);
        require(ENERGY, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT);
        require(HISTORY, VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT);
        int size = VulkanContext.CINEMATIC ? 7 : 5;
        if (VulkanContext.CINEMATIC) {
            require(HDR, VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT);
            require(VK_FORMAT_R32_SFLOAT, VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT);
        }
        try (var stack = MemoryStack.stackPush()) {
            var bindings = VkDescriptorSetLayoutBinding.calloc(size, stack);
            for (int i = 0; i < size; i++) {
                boolean full = sampled(i);
                images[i].create(vk, i == 6 ? 1 : full ? width : (width + 1) / 2,
                        i == 6 ? 1 : full ? height : (height + 1) / 2,
                        i == 5 ? HDR : i == 6 ? VK_FORMAT_R32_SFLOAT : i == 0 ? GEOMETRY : full ? ENERGY : HISTORY,
                        full ? VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT : VK_IMAGE_USAGE_STORAGE_BIT,
                        i == 0 && vk.nativeRays && VulkanContext.MAC ? MetalRayScene.exportTexture(stack) : 0);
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
            var sizes = VkDescriptorPoolSize.calloc(2, stack);
            int sampledCount = VulkanContext.CINEMATIC ? 4 : 3;
            sizes.get(0).type(SAMPLED).descriptorCount(sets.length * sampledCount);
            sizes.get(1).type(STORAGE).descriptorCount(sets.length * (size - sampledCount));
            var poolInfo = VkDescriptorPoolCreateInfo.calloc(stack).sType$Default().maxSets(2).pPoolSizes(sizes);
            check(vkCreateDescriptorPool(vk.device, poolInfo, null, out), "Create terrain target pool");
            pool = out.get(0);
            var allocation = VkDescriptorSetAllocateInfo.calloc(stack).sType$Default().descriptorPool(pool)
                    .pSetLayouts(stack.longs(layout));
            for (int pair = 0; pair < 2; pair++) {
                check(vkAllocateDescriptorSets(vk.device, allocation, out), "Allocate terrain target set");
                sets[pair] = out.get(0);
                var writes = VkWriteDescriptorSet.calloc(size, stack);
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
        Frame.transition(cmd, images[6].image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                VK_IMAGE_LAYOUT_GENERAL, READERS, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
    }

    void afterMeter(VkCommandBuffer cmd) {
        Frame.transition(cmd, images[6].image, VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_GENERAL,
                VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT);
    }

    long geometry() { return images[0].image; }

    long set() { return sets[next]; }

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
        for (int i = 0; i < 3; i++)
            Frame.transition(cmd, images[i].image, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT, READERS, VK_ACCESS_2_SHADER_READ_BIT);
        for (int i = 3; i < 5; i++)
            Frame.transition(cmd, images[i].image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_GENERAL, READERS, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
    }

    void afterTrace(VkCommandBuffer cmd) {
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
        for (var image : images) image.close(vk);
    }
}
