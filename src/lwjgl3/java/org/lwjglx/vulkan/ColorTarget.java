package org.lwjglx.vulkan;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.vma.VmaAllocationCreateInfo;
import org.lwjgl.vulkan.*;

import static org.lwjgl.util.vma.Vma.*;
import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** A frame-local render target. Both copy experiments use exactly the same source. */
public final class ColorTarget {
    public static long exportTexture(MemoryStack stack) {
        return VkExportMetalObjectCreateInfoEXT.calloc(stack).sType$Default()
                .exportObjectType(EXTMetalObjects.VK_EXPORT_METAL_OBJECT_TYPE_METAL_TEXTURE_BIT_EXT).address();
    }

    long image, view;
    private long allocation;

    public void create(VulkanContext vk, int width, int height, int format) {
        create(vk, width, height, format, VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
    }

    public void create(VulkanContext vk, int width, int height, int format, int usage) {
        create(vk, width, height, format, usage, 0);
    }

    public void create(VulkanContext vk, int width, int height, int format, int usage, long next) {
        try (var stack = MemoryStack.stackPush()) {
            var info = VkImageCreateInfo.calloc(stack).sType$Default().imageType(VK_IMAGE_TYPE_2D)
                    .format(format).mipLevels(1).arrayLayers(1).samples(VK_SAMPLE_COUNT_1_BIT)
                    .usage(usage).pNext(next);
            info.extent().set(width, height, 1);
            var request = VmaAllocationCreateInfo.calloc(stack).usage(VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE);
            var out = stack.mallocLong(1);
            var pointer = stack.mallocPointer(1);
            check(vmaCreateImage(vk.allocator, info, request, out, pointer, null), "Allocate color buffer");
            image = out.get(0);
            allocation = pointer.get(0);
            var descriptor = VkImageViewCreateInfo.calloc(stack).sType$Default().image(image)
                    .viewType(VK_IMAGE_VIEW_TYPE_2D).format(format);
            descriptor.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
            check(vkCreateImageView(vk.device, descriptor, null, out), "Create color view");
            view = out.get(0);
        }
    }

    void copy(VkCommandBuffer cmd, long destination, int width, int height, boolean captured) {
        try (var stack = MemoryStack.stackPush()) {
            if (!captured) Frame.transition(cmd, image, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT, VK_PIPELINE_STAGE_2_COPY_BIT, VK_ACCESS_2_TRANSFER_READ_BIT);
            Frame.transition(cmd, destination, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    VK_PIPELINE_STAGE_2_COPY_BIT, 0, VK_PIPELINE_STAGE_2_COPY_BIT, VK_ACCESS_2_TRANSFER_WRITE_BIT);
            var copy = VkImageCopy.calloc(1, stack);
            copy.get(0).srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            copy.get(0).dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            copy.get(0).extent().set(width, height, 1);
            vkCmdCopyImage(cmd, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, destination,
                    VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, copy);
        }
    }

    public void close(VulkanContext vk) {
        if (view != 0) vkDestroyImageView(vk.device, view, null);
        if (image != 0) vmaDestroyImage(vk.allocator, image, allocation);
        view = image = allocation = 0;
    }

    public long image() { return image; }
    public long view() { return view; }
}
