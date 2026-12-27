package org.lwjglx.vulkan;

import org.lwjglx.graphics.LightingProgram.Variant;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import static org.lwjgl.vulkan.EXTHdrMetadata.vkSetHdrMetadataEXT;
import static org.lwjgl.vulkan.VK14.*;
import static org.lwjglx.vulkan.VulkanContext.check;

/** Keep legacy GUI blending in its original color space, then encode the completed frame once. */
final class HdrOutput implements AutoCloseable {
    private final VulkanContext vk;
    private final GraphicsPipeline pipeline;
    private long layout, pool;
    private final long[] sets = new long[2];

    HdrOutput(VulkanContext vk) {
        this.vk = vk;
        pipeline = new GraphicsPipeline(vk);
    }

    void create(long chain, Frame[] frames, int w, int h, int format) {
        try (var stack = MemoryStack.stackPush()) {
            if (vk.hdrMetadata) {
                var meta = VkHdrMetadataEXT.calloc(1,stack);
                var m = meta.get(0).sType$Default().maxLuminance(1000).minLuminance(.005f)
                        .maxContentLightLevel(1000).maxFrameAverageLightLevel(400);
                m.displayPrimaryRed().set(.708f,.292f);
                m.displayPrimaryGreen().set(.170f,.797f);
                m.displayPrimaryBlue().set(.131f,.046f);
                m.whitePoint().set(.3127f,.3290f);
                vkSetHdrMetadataEXT(vk.device,stack.longs(chain),meta);
            }
            var out = stack.mallocLong(1);
            var b = VkDescriptorSetLayoutBinding.calloc(1,stack);
            b.get(0).binding(0).descriptorCount(1).descriptorType(VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE)
                    .stageFlags(VK_SHADER_STAGE_FRAGMENT_BIT);
            check(vkCreateDescriptorSetLayout(vk.device,VkDescriptorSetLayoutCreateInfo.calloc(stack).sType$Default()
                    .pBindings(b),null,out),"Create HDR output layout");
            layout = out.get(0);
            var sizes = VkDescriptorPoolSize.calloc(1,stack);
            sizes.get(0).descriptorCount(frames.length).type(VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE);
            check(vkCreateDescriptorPool(vk.device,VkDescriptorPoolCreateInfo.calloc(stack).sType$Default()
                    .maxSets(frames.length).pPoolSizes(sizes),null,out),"Create HDR output pool");
            pool = out.get(0);
            for (int i=0;i<frames.length;i++) {
                var target = frames[i].color;
                target.create(vk,w,h,TerrainTargets.HDR,VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
                        | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
                check(vkAllocateDescriptorSets(vk.device,VkDescriptorSetAllocateInfo.calloc(stack).sType$Default()
                        .descriptorPool(pool).pSetLayouts(stack.longs(layout)),out),"Allocate HDR output descriptor");
                sets[i] = out.get(0);
                var image = VkDescriptorImageInfo.calloc(1,stack);
                image.get(0).imageView(target.view).imageLayout(VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                var writes = VkWriteDescriptorSet.calloc(1,stack);
                writes.get(0).sType$Default().dstSet(sets[i]).dstBinding(0).descriptorType(VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE)
                        .descriptorCount(1).pImageInfo(image);
                vkUpdateDescriptorSets(vk.device,writes,null);
            }
            pipeline.create(format,null,null,Variant.HDR10,layout);
        }
    }

    void encode(Frame frame, int slot, long image, long view, int width, int height, boolean captured) {
        var cmd = frame.cmd;
        Frame.transition(cmd,frame.color.image,captured ? VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL : VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,captured ? VK_PIPELINE_STAGE_2_COPY_BIT : VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                captured ? VK_ACCESS_2_TRANSFER_READ_BIT : VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                VK_PIPELINE_STAGE_2_FRAGMENT_SHADER_BIT,VK_ACCESS_2_SHADER_READ_BIT);
        Frame.transition(cmd,image,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,0,
                VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT);
        GraphicsPipeline.begin(cmd,view,width,height,new org.joml.Vector4f(),false,0);
        pipeline.encode(cmd,width,height,sets[slot]);
        vkCmdEndRendering(cmd);
    }

    @Override public void close() {
        pipeline.close();
        if (pool!=0) vkDestroyDescriptorPool(vk.device,pool,null);
        if (layout!=0) vkDestroyDescriptorSetLayout(vk.device,layout,null);
    }
}
