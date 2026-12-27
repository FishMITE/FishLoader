package org.lwjglx.vulkan;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import static org.lwjgl.vulkan.VK14.*;

/** A compute pass tied to one swapchain. The caller closes it before retiring its targets. */
public interface PostPass extends AutoCloseable {
    void create(Context context);
    void apply(VkCommandBuffer cmd, boolean srgb);
    @Override void close();

    /** Borrowed images remain owned by the renderer. Storage allocations last until close. */
    final class Context implements AutoCloseable {
        private final VulkanContext vk;
        private final TerrainTargets targets;
        private final ArrayList<ColorTarget> images = new ArrayList<>();
        private final ArrayList<UploadBuffer> uploads = new ArrayList<>();

        public Context(VulkanContext vk, TerrainTargets targets) {
            this.vk = vk;
            this.targets = targets;
        }

        public VkDevice device() { return vk.device; }
        public boolean hdr10() { return vk.hdr10; }
        public int width() { return targets.lightWidth; }
        public int height() { return targets.lightHeight; }
        public long hdrView() { return targets.hdrView(); }
        public long exposureView() { return targets.exposureView(); }
        public long compile(long layout, String shader) { return ComputePipeline.compile(vk, layout, shader); }
        public static void check(int result, String operation) { VulkanContext.check(result, operation); }

        public long storageImage(int width, int height) {
            var target = new ColorTarget();
            images.add(target);
            target.create(vk, width, height, TerrainTargets.HDR, VK_IMAGE_USAGE_STORAGE_BIT);
            return target.view;
        }

        public long storageBuffer(int bytes, java.util.function.Consumer<ByteBuffer> fill) {
            var buffer = new UploadBuffer(vk, bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
            uploads.add(buffer);
            fill.accept(buffer.data);
            buffer.flush(bytes);
            return buffer.buffer;
        }

        public void begin(VkCommandBuffer cmd) {
            targets.editRtx(cmd);
            for (var level : images)
                Frame.transition(cmd,level.image,VK_IMAGE_LAYOUT_UNDEFINED,VK_IMAGE_LAYOUT_GENERAL,
                        VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT,VK_ACCESS_2_SHADER_READ_BIT,
                        VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT,VK_ACCESS_2_SHADER_WRITE_BIT);
        }

        public void barrier(VkCommandBuffer cmd) { Frame.barrier(cmd); }
        public void end(VkCommandBuffer cmd) { targets.endRtx(cmd); }

        @Override public void close() {
            for (var buffer : uploads) buffer.close();
            for (var image : images) image.close(vk);
            uploads.clear();
            images.clear();
        }
    }
}
