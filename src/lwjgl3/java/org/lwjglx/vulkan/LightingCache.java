package org.lwjglx.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import static org.lwjgl.util.vma.Vma.*;
import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** Device-local history for cinematic lighting. Layout matches cache.glsl. */
final class LightingCache {
    static final int SIDE = 16, FACES = 6;
    private static final long PROBE_BYTES = SIDE * SIDE * SIDE * FACES * 32L;
    private static final long ACCESS = VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT;
    private long buffer, allocation, bytes;
    boolean reservoirs, probes, nearProbes, nearAO, fastProbes, subcellProbes, adaptiveProbes;

    // One coarse grid plus either one or four grids on exposed faces.
    int layers() {
        return subcellProbes ? 5 : nearProbes ? 2 : 1;
    }

    void create(VulkanContext vk, MemoryStack stack, int width, int height) {
        long tiles = ((width + 1L) / 2) * ((height + 1L) / 2);
        boolean spatial = !"false".equalsIgnoreCase(System.getProperty("fish.rt.spatialLights"));
        probes = spatial && !"false".equalsIgnoreCase(System.getProperty("fish.rt.probes"));
        nearProbes = probes && TerrainLightingData.SKY_TRANSPORT && Boolean.getBoolean("fish.rt.nearProbes")
                && 2 * PROBE_BYTES <= vk.maxStorageBufferRange;
        nearAO = nearProbes && Boolean.getBoolean("fish.rt.nearAO");
        fastProbes = probes && TerrainLightingData.SKY_TRANSPORT && Boolean.getBoolean("fish.rt.fastProbes");
        subcellProbes = nearAO && Boolean.getBoolean("fish.rt.subcellProbes")
                && 5 * PROBE_BYTES <= vk.maxStorageBufferRange;
        adaptiveProbes = subcellProbes && Boolean.getBoolean("fish.rt.adaptiveProbes");
        // The shader's fixed site array precedes the variable reservoir slabs.
        long siteBytes = layers() * PROBE_BYTES;
        // Reusing correlated light samples can increase flicker in dense indoor scenes.
        reservoirs = spatial && Boolean.getBoolean("fish.rt.reservoirs")
                && tiles * 16 + siteBytes <= vk.maxStorageBufferRange;
        // The descriptor remains valid even when the two runtime branches are disabled.
        bytes = reservoirs ? siteBytes + tiles * 16 : probes ? siteBytes : 16;
        var info = VkBufferCreateInfo.calloc(stack).sType$Default().size(bytes).usage(VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
        var request = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
        var out = stack.mallocLong(1);
        var ptr = stack.mallocPointer(1);
        check(vmaCreateBuffer(vk.allocator, info, request, out, ptr, null), "Allocate lighting cache");
        buffer = out.get(0);
        allocation = ptr.get(0);
        System.out.println("FishLoader cinematic reservoirs=" + reservoirs + " probes=" + probes
                + " nearProbes=" + nearProbes + " nearAO=" + nearAO
                + " thirdBounce=" + (probes && TerrainLightingData.THIRD_BOUNCE)
                + " deepBounce=" + (probes && TerrainLightingData.DEEP_BOUNCE)
                + " fastProbes=" + fastProbes + " subcellProbes=" + subcellProbes
                + " adaptiveProbes=" + adaptiveProbes + " bytes=" + bytes);
    }

    void bind(MemoryStack stack, VkWriteDescriptorSet write, long set) {
        var info = VkDescriptorBufferInfo.calloc(1, stack);
        info.get(0).buffer(buffer).range(bytes);
        write.sType$Default().dstSet(set).dstBinding(8).descriptorCount(1)
                .descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).pBufferInfo(info);
    }

    // All slots share one graphics queue. Order the previous frame before probe updates
    // and reservoir swaps, then make new probes visible to the receiver dispatch.
    static void barrier(VkCommandBuffer cmd, MemoryStack stack) {
        var memory = VkMemoryBarrier2.calloc(1, stack);
        memory.get(0).sType$Default().srcStageMask(VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT).srcAccessMask(ACCESS)
                .dstStageMask(VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT).dstAccessMask(ACCESS);
        vkCmdPipelineBarrier2(cmd, VkDependencyInfo.calloc(stack).sType$Default().pMemoryBarriers(memory));
    }

    void close(VulkanContext vk) {
        if (buffer != 0) vmaDestroyBuffer(vk.allocator, buffer, allocation);
        buffer = 0;
    }
}
