package org.lwjglx.vulkan;

import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

import java.lang.foreign.*;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static java.lang.foreign.ValueLayout.*;
import static org.lwjgl.system.MemoryUtil.memAddress;
import static org.lwjgl.vulkan.VK14.*;

/** Optional x64 Windows bridge. No vendor library is loaded on the portable path. */
final class RtxReconstruction {
    private final Map<String, MethodHandle> calls = new HashMap<>();
    private boolean streamline, nrd, ray, active, initialized, evaluated, reported, validHistory, failed;
    private int preset, support, frame;
    private boolean split, generated, lastReset;
    private static final int SPLIT = 1<<22;
    private static final boolean REFLEX = !"false".equalsIgnoreCase(System.getProperty("fish.rtx.reflex"));
    int width, height;
    final ColorTarget[] images = new ColorTarget[10];
    final UploadBuffer[] cameras = new UploadBuffer[2];
    private final Matrix4f projection = new Matrix4f(), view = new Matrix4f();
    private float jitterX, jitterY;
    private long resolve;

    private void bind(SymbolLookup dll, String name, ValueLayout result, ValueLayout... params) {
        String symbol = "fish" + name;
        MemorySegment address = dll.find(symbol).orElseThrow(() ->
                new UnsatisfiedLinkError("Missing export " + symbol + " in " + System.getProperty("fish.rtx.library")));
        calls.put(name, Linker.nativeLinker().downcallHandle(address, FunctionDescriptor.of(result, params)));
    }

    private long call(String name, Object... args) {
        try {
            return ((Number)calls.get(name).invokeWithArguments(args)).longValue();
        } catch (Throwable e) {
            throw new IllegalStateException("FishRTX " + name, e);
        }
    }

    void load() {
        String library = System.getProperty("fish.rtx.library");
        if (!VulkanContext.RTX || library == null || "photo".equalsIgnoreCase(System.getProperty("fish.rtx.preset"))) return;
        preset = switch (System.getProperty("fish.rtx.dlss", "off")) {
            case "performance" -> 1;
            case "balanced" -> 2;
            case "quality" -> 3;
            case "dlaa" -> 6;
            default -> 0;
        };
        try {
            if (!Path.of(library).isAbsolute()) throw new IllegalArgumentException("Absolute DLL path required");
            var dll = SymbolLookup.libraryLookup(Path.of(library), Arena.global());
            if (Boolean.getBoolean("fish.rtx.nrd")) {
                bind(dll, "NrdCreate", JAVA_INT, JAVA_LONG, JAVA_LONG, JAVA_INT, JAVA_INT);
                bind(dll, "NrdRun", JAVA_INT, JAVA_LONG);
                bind(dll, "NrdDestroy", JAVA_INT);
                if (!"false".equalsIgnoreCase(System.getProperty("fish.rtx.nrdSpecular"))
                        && dll.find("fishNrdCreateSplit").isPresent() && dll.find("fishNrdRunSplit").isPresent()) {
                    bind(dll,"NrdCreateSplit",JAVA_INT,JAVA_LONG,JAVA_LONG,JAVA_INT,JAVA_INT);
                    bind(dll,"NrdRunSplit",JAVA_INT,JAVA_LONG,JAVA_LONG);
                }
                nrd = true;
                if (preset != 0) System.out.println("FishLoader RTX NRD selected, DLSS disabled");
                return;
            }
            if (preset == 0) return;
            Path path = Path.of(System.getProperty("fish.rtx.streamline", ""), "sl.interposer.dll");
            if (!path.isAbsolute()) throw new IllegalArgumentException("Absolute Streamline directory required");
            bind(dll, "Init", JAVA_INT, JAVA_LONG, JAVA_INT);
            bind(dll, "Support", JAVA_INT, JAVA_LONG);
            bind(dll, "Marker", JAVA_INT, JAVA_INT);
            bind(dll, "Size", JAVA_LONG, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT);
            bind(dll, "Evaluate", JAVA_INT, JAVA_LONG);
            bind(dll, "Hudless", JAVA_INT, JAVA_LONG, JAVA_LONG, JAVA_LONG, JAVA_INT, JAVA_INT, JAVA_INT);
            bind(dll, "Release", JAVA_INT);
            bind(dll, "Shutdown", JAVA_INT);
            try (var stack = MemoryStack.stackPush()) {
                streamline = call("Init", memAddress(stack.UTF16(path.toString())),
                        REFLEX && !Boolean.getBoolean("fish.rtx.hdr10") && Boolean.getBoolean("fish.rtx.frameGeneration") ? 1 : 0) != 0;
            }
            if (streamline) org.lwjgl.system.Configuration.VULKAN_LIBRARY_NAME.set(path.toString());
            else System.err.println("FishLoader RTX Streamline initialization failed, using internal filter");
        } catch (RuntimeException | LinkageError e) {
            System.err.println("FishLoader RTX SDK unavailable " + e);
        }
    }

    void device(VulkanContext vk, boolean storage) {
        if (streamline) support = (int)call("Support", vk.physical.address());
        if (!storage && (nrd || streamline)) {
            System.err.println("FishLoader RTX insufficient storage image capabilities");
            support = 0;
            nrd = false;
        }
    }

    void marker(int phase) {
        if (!streamline) return;
        if (phase == -1) {
            evaluated = false;
        }
        if (phase == 3 && !evaluated) call("Marker", 6);
        long status = call("Marker", phase);
        if (phase == 5 && frames()) {
            if (status == 0) support &= ~4;
            generated = status > 1;
        }
    }

    boolean frames() { return (support & 4) != 0; }

    void hudless(Frame frame, long source, int w, int h, int format) {
        if (!evaluated || !frames()) return;
        var cmd = frame.cmd;
        var dst = frame.hudless;
        try (var stack = MemoryStack.stackPush()) {
            Frame.transition(cmd, source, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                    VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT, VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COPY_BIT, VK_ACCESS_2_TRANSFER_READ_BIT);
            Frame.transition(cmd, dst.image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                    VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT, VK_ACCESS_2_MEMORY_READ_BIT,
                    VK_PIPELINE_STAGE_2_COPY_BIT, VK_ACCESS_2_TRANSFER_WRITE_BIT);
            var copy = VkImageCopy.calloc(1, stack);
            copy.get(0).srcSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            copy.get(0).dstSubresource().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1);
            copy.get(0).extent().set(w,h,1);
            vkCmdCopyImage(cmd,source,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,dst.image,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,copy);
            Frame.transition(cmd,source,VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    VK_PIPELINE_STAGE_2_COPY_BIT,VK_ACCESS_2_TRANSFER_READ_BIT,VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_READ_BIT | VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT);
            Frame.transition(cmd,dst.image,VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL,
                    VK_PIPELINE_STAGE_2_COPY_BIT,VK_ACCESS_2_TRANSFER_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT,VK_ACCESS_2_MEMORY_READ_BIT);
            if (call("Hudless",cmd.address(),dst.image,dst.view,w,h,format)==0) {
                call("Marker",6);
                generated = false;
                support &= ~4;
            }
        }
    }

    boolean create(VulkanContext vk, int w, int h) {
        width = w;
        height = h;
        if (nrd) {
            split = calls.containsKey("NrdCreateSplit")
                    && call("NrdCreateSplit",vk.physical.address(),vk.device.address(),w,h)!=0;
            if (!split && call("NrdCreate", vk.physical.address(), vk.device.address(), w, h) == 0) return false;
        } else {
            ray = (support & 2) != 0 && Boolean.getBoolean("fish.rtx.rr");
            if (!ray && (support & 1) == 0) return false;
            long size = call("Size", ray ? 1 : 0, preset, w, h);
            if ((size >>> 32) > w || (int)size > h || size >>> 32 == 0 || (int)size <= 0) return false;
            width = (int)(size >>> 32);
            height = (int)size;
        }
        active = true;
        for (int i = 0; i < images.length; i++) {
            images[i] = new ColorTarget();
            boolean dummy = i == 9 && !split;
            images[i].create(vk, dummy ? 1 : i == 1 ? w : width, dummy ? 1 : i == 1 ? h : height,
                    i == 2 || i == 7 || i == 8 ? VK_FORMAT_R32_SFLOAT : VK_FORMAT_R16G16B16A16_SFLOAT,
                    VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
        }
        for (int i = 0; i < cameras.length; i++) cameras[i] = new UploadBuffer(vk, 704, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT);
        return true;
    }

    int guideFlags() { return nrd ? 128 | (split ? SPLIT : 0) : ray ? 256 : 0; }

    String backend() {
        if (!evaluated) return "KHR raw";
        return (nrd ? split ? "NRD D+S" : "NRD D" : ray ? "DLSS RR" : "DLSS SR") + " " + width + "x" + height;
    }

    String generation() { return generated ? "FG + Reflex" : frames() ? "FG ready" : "FG off"; }

    void compile(VulkanContext vk, long layout) {
        resolve = ComputePipeline.compile(vk, layout, "rtx_resolve.comp.spv");
    }

    static float halton(int n, int base) {
        float f = 1, value = 0;
        for (; n > 0; n /= base) value += (f /= base) * (n % base);
        return value - .5f;
    }

    void prepare(VkCommandBuffer cmd, int index, TerrainLightingData data, TerrainTargets targets,
                 boolean reset, double dx, double dy, double dz) {
        ByteBuffer b = cameras[index].data;
        // Do not feed an unrelated camera cut into either vendor history.
        reset |= !initialized || !validHistory || view.m02()*data.inverse.m20() + view.m12()*data.inverse.m21()
                + view.m22()*data.inverse.m22() < .866f;
        lastReset = reset;
        b.putLong(0, cmd.address()).putInt(8, index).putInt(12, reset ? 1 : 0).putInt(16, width).putInt(20, height)
                .putInt(24, targets.lightWidth).putInt(28, targets.lightHeight);
        for (int i = 0; i < images.length; i++) {
            var t = images[i];
            if (i<9) b.putLong(32 + 8*i, t.image).putLong(104 + 8*i, t.view);
            Frame.transition(cmd, t.image, initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_GENERAL, VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT, VK_ACCESS_2_MEMORY_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COMPUTE_SHADER_BIT, VK_ACCESS_2_SHADER_READ_BIT | VK_ACCESS_2_SHADER_WRITE_BIT);
        }
        Matrix4f prevP = new Matrix4f(projection), prevV = new Matrix4f(view).translate((float)dx,(float)dy,(float)dz);
        projection.translation(0,0,.5f).scale(1,1,.5f).mul(data.clip).mul(data.inverse);
        data.inverse.invert(view);
        if (reset) {
            prevP.set(projection);
            prevV.set(view);
            frame = 0;
        }
        Matrix4f inv = projection.invert(new Matrix4f());
        Matrix4f motion = new Matrix4f(prevP).mul(prevV).mul(data.inverse).mul(inv);
        projection.get(176, b);
        inv.get(240, b);
        view.get(304, b);
        data.inverse.get(368, b);
        prevP.get(432, b);
        prevV.get(496, b);
        motion.get(560, b);
        motion.invert().get(624, b);
        int sample = frame++ % 32 + 1;
        b.putFloat(696, jitterX).putFloat(700, jitterY);
        b.putFloat(688, jitterX = nrd ? 0 : halton(sample, 2)).putFloat(692, jitterY = nrd ? 0 : halton(sample, 3));
        cameras[index].flush(704);
        initialized = true;
    }

    static void barrier(VkCommandBuffer cmd) {
        try (var stack = MemoryStack.stackPush()) {
            var b = VkMemoryBarrier2.calloc(1, stack);
            b.get(0).sType$Default().srcStageMask(VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT).srcAccessMask(VK_ACCESS_2_MEMORY_WRITE_BIT)
                    .dstStageMask(VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT).dstAccessMask(VK_ACCESS_2_MEMORY_READ_BIT | VK_ACCESS_2_MEMORY_WRITE_BIT);
            vkCmdPipelineBarrier2(cmd, VkDependencyInfo.calloc(stack).sType$Default().pMemoryBarriers(b));
        }
    }

    void run(VkCommandBuffer cmd, int index, TerrainTargets targets, long layout, long set, boolean capture) {
        barrier(cmd);
        long input = memAddress(cameras[index].data);
        boolean ok = split ? call("NrdRunSplit",input,images[9].view)!=0
                : call(nrd ? "NrdRun" : "Evaluate", input) != 0;
        validHistory = evaluated = ok;
        barrier(cmd);
        try (var stack = MemoryStack.stackPush()) {
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, resolve);
            vkCmdBindDescriptorSets(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, layout, 3, stack.longs(set), null);
            vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, stack.ints(!ok ? 0 : split ? 3 : nrd ? 2 : 1));
            vkCmdDispatch(cmd, (targets.lightWidth+7)/8, (targets.lightHeight+7)/8, 1);
        }
        if (!reported || capture || failed == ok) {
            failed = !ok;
            System.out.println("FishLoader RTX " + (nrd ? "NRD RELAX" : ray ? "DLSS RR" : "DLSS SR")
                    + " " + width + "x" + height + " -> " + targets.lightWidth + "x" + targets.lightHeight
                    + " evaluated=" + ok + " frame=" + frame + " support=" + support + " split=" + split + " reset=" + lastReset + " " + generation());
            reported = true;
        }
    }

    void release(VulkanContext vk) {
        if (!active) return;
        call(nrd ? "NrdDestroy" : "Release");
        if (resolve != 0) vkDestroyPipeline(vk.device, resolve, null);
        resolve = 0;
        for (int i=0; i<images.length; i++) {
            if (images[i] != null) images[i].close(vk);
            images[i] = null;
        }
        for (int i=0; i<cameras.length; i++) {
            if (cameras[i] != null) cameras[i].close();
            cameras[i] = null;
        }
        active = initialized = reported = validHistory = evaluated = split = generated = false;
    }

    void shutdown() {
        if (streamline) call("Shutdown");
        streamline = false;
    }
}
