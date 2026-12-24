import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.util.shaderc.Shaderc.*;

/** Build-time compiler. Keep host paths and native compiler dependencies out of the bridge. */
public final class ShaderCompiler {
    private static String read(Path path) throws java.io.IOException {
        return Files.readString(path).replace("\r\n", "\n");
    }

    public static void main(String[] args) throws Exception {
        Path source = Path.of(args[0]), output = Path.of(args[1]);
        long compiler = shaderc_compiler_initialize();
        long options = shaderc_compile_options_initialize();
        try {
            if (compiler == 0 || options == 0) throw new IllegalStateException("Cannot initialize shaderc");
            shaderc_compile_options_set_target_env(options, shaderc_target_env_vulkan, shaderc_env_version_vulkan_1_4);
            shaderc_compile_options_set_target_spirv(options, shaderc_spirv_version_1_6);
            Path module = Path.of(args[2]);
            if (args.length == 3) {
                String reference = read(module.resolve("voxel.glsl"))
                        .replace("set = GRID_SET, binding = 0", "set = 0, binding = 5")
                        + "\n" + read(module.resolve("dda.glsl"));
                try (var files = Files.newDirectoryStream(source, "*.comp")) {
                    for (var file : files) compile(compiler, options,
                            read(file).replace("// REFERENCE_DDA", reference), shaderc_compute_shader,
                            file.getFileName().toString(), output);
                }
                return;
            }
            String voxel = read(module.resolve("voxel.glsl"))
                    .replace("// FOLIAGE_SOURCE", read(module.resolve("foliage.glsl")));
            String shadows = read(module.resolve("dda.glsl")) + "\n" + read(module.resolve("sun_shadow.glsl"));
            String shapes = read(module.resolve("shapes.glsl")) + "\n";
            String albedo = read(module.resolve("albedo.glsl")) + "\n";
            String nativeSource = read(module.resolve("native.glsl")) + "\n";
            String reflections = nativeSource + albedo + read(module.resolve("water.glsl"));
            String indirect = albedo + read(module.resolve("indirect.glsl"));
            String transport = read(module.resolve("atmosphere.glsl")) + "\n" + read(module.resolve("skylight.glsl")) + "\n";
            String history = read(module.resolve("history.glsl"));
            String emission = read(module.resolve("emission.glsl"));
            for (int i = 3; i < args.length; i++) {
                String name = args[i];
                boolean batch = name.replace("-cinematic.", ".").endsWith("-batch.vert");
                boolean cinematic = name.contains("-cinematic.");
                boolean gbuffer = name.contains("/legacy-gbuffer");
                boolean compute = name.endsWith(".comp");
                boolean quality = cinematic || name.contains("-quality.");
                boolean gi = name.contains("/shadow-gi") || name.endsWith("/shadow-quality.comp") || (cinematic && compute);
                boolean water = name.contains("/legacy-water");
                boolean detailed = water || gbuffer || compute || name.endsWith("/legacy-lighting.frag");
                boolean grid = detailed || name.contains("/legacy-grid");
                String input = name.contains("/shadow") ? "shadow.comp" : name
                        .replace("-subcell-cinematic.", ".").replace("-ao-cinematic.", ".").replace("-near-cinematic.", ".").replace("-cinematic.", ".")
                        .replace("-quality.", ".").replace("diffuse_filter-split.", "diffuse_filter.")
                        .replace("-scaled.frag", ".frag").replace("tonemap-taa.frag", "tonemap.frag")
                        .replaceAll("legacy-water(-metal|-khr|-position)?", "legacy").replace("legacy-gbuffer", "legacy").replace("legacy-lighting", "legacy").replace("legacy-grid", "legacy")
                        .replace("rtx-sdk.comp", "rtx.comp").replace("legacy-batch.vert", "legacy.vert");
                String filename = Path.of(input).getFileName().toString();
                Path path = Files.isRegularFile(module.resolve(filename)) ? module.resolve(filename) : source.resolve(input);
                String text = read(path).replace("// HISTORY_SOURCE", history).replace("// NATIVE_SOURCE", nativeSource);
                if (name.endsWith("/rtx-sdk.comp"))
                    text = text.replace("#version 460", "#version 460\n#define RTX_SDK");
                if (cinematic && water)
                    text = text.replace("#version 460", "#version 460\n#define HDR_WATER")
                            .replace("// WATER_ATMOSPHERE", read(module.resolve("atmosphere.glsl")))
                            .replace("// WATER_OPTICS", read(module.resolve("water_optics.glsl")));
                if (name.endsWith("-scaled.frag"))
                    text = text.replace("#version 460", "#version 460\n#define SCALED")
                            .replace("// UPSCALE", read(module.resolve("upscale.glsl")));
                if (name.contains("/tonemap-taa"))
                    text = text.replace("#version 460", "#version 460\n#define TEMPORAL\n#define CINEMATIC\n#define DETAILED\n#define TRACE_COMPOSITE")
                            .replace("// TEMPORAL_SOURCE", voxel + "\n" + read(module.resolve("temporal.glsl")));
                if (filename.equals("tonemap.frag") || (cinematic && water))
                    text = text.replace("// FILMIC", read(module.resolve("filmic.glsl")));
                if (filename.equals("relight.frag") || filename.equals("shafts.comp"))
                    text = text.replace("// SHAFT_SOURCE", read(module.resolve("shafts.glsl")));
                if (filename.equals("rtx.comp"))
                    text = text.replace("// RTX_DYNAMIC", read(module.resolve("rtx_dynamic.glsl")))
                            .replace("// RTX_MATERIAL", read(module.resolve("rtx_material.glsl")))
                            .replace("// RTX_REUSE", read(module.resolve("rtx_reuse.glsl")))
                            .replace("// RTX_VISIBILITY", read(module.resolve("rtx_visibility.glsl")))
                            .replace("// RTX_WEATHER", read(module.resolve("rtx_weather.glsl")))
                            .replace("// RTX_MOTION", read(module.resolve("rtx_motion.glsl")))
                            .replace("// RTX_DIRECT", read(module.resolve("rtx_direct.glsl")))
                            .replace("// RTX_AIR", read(module.resolve("rtx_air.glsl")))
                            .replace("// RTX_WATER", read(module.resolve("rtx_water.glsl")));
                if (filename.equals("relight.frag") || filename.equals("rtx.comp"))
                    text = text.replace("// VOXEL_SOURCE", voxel).replace("// ATMOSPHERE", read(module.resolve("atmosphere.glsl")));
                if (cinematic) text = text.replace("#version 460", "#version 460\n#define CINEMATIC")
                        .replace("// RECEIVER", gbuffer ? read(module.resolve("receiver.glsl")) : "");
                if (name.contains("/shadow-split-") || name.endsWith("/diffuse_filter-split.comp"))
                    text = text.replace("#version 460", "#version 460\n#define SPLIT_DENOISE")
                            .replace("// LOCAL_HISTORY", read(module.resolve("local_history.glsl")));
                boolean subcell = name.endsWith("-subcell-cinematic.comp");
                if (subcell) text = text.replace("#version 460", "#version 460\n#define SUBCELL_PROBES");
                if (subcell || name.endsWith("-ao-cinematic.comp"))
                    text = text.replace("#version 460", "#version 460\n#define NEAR_AO")
                            .replace("// NEAR_OCCLUSION", read(module.resolve("near_occlusion.glsl")));
                if (subcell || name.endsWith("-near-cinematic.comp") || name.endsWith("-ao-cinematic.comp"))
                    text = text.replace("#version 460", "#version 460\n#define NEAR_PROBES");
                if (cinematic && gi) text = text.replace("// CACHE_SOURCE", read(module.resolve("cache.glsl")));
                if (cinematic && (gbuffer || gi))
                    text = text.replace("// LOCAL_LIGHTS", read(module.resolve("direct.glsl")))
                            .replace("// RESERVOIR_SOURCE", read(module.resolve("reservoir.glsl")));
                text = text.replace("// EMISSION", emission);
                if ((cinematic && gi) || filename.equals("relight.frag") || filename.equals("rtx.comp"))
                    text = text.replace("// MATERIAL_SOURCE", read(module.resolve("material.glsl")));
                if (quality) text = text.replace("#version 460", "#version 460\n#define QUALITY");
                if (name.endsWith("/legacy-water-position.frag")) text = text.replace("#version 460", "#version 460\n#define WATER_POSITION");
                if (name.contains("-metal.")) text = text.replace("#version 460",
                        "#version 460\n#define NATIVE_METAL");
                if (name.contains("-khr.")) text = text.replace("#version 460",
                        "#version 460\n#extension GL_EXT_ray_query : require\n#define NATIVE_KHR");
                if (gi) text = text.replace("#version 460", "#version 460\n#define GI")
                        .replace("// GI_SOURCE", cinematic ? transport + indirect : indirect);
                if (water) text = text.replace("#version 460", "#version 460\n#define WATER")
                        .replace("// WATER_SOURCE", reflections);
                if (gbuffer) text = text.replace("#version 460", "#version 460\n#define GBUFFER");
                if (detailed) text = text.replace("#version 460", "#version 460\n#define DETAILED");
                if (grid) text = text.replace("#version 460", "#version 460\n#define VOXEL_GRID")
                        .replace("// VOXEL_SOURCE", voxel).replace("// SHADOW_SOURCE", detailed ? shapes + shadows : shadows);
                if (text.contains("// RESOLUTION"))
                    text = text.replace("// RESOLUTION", read(module.resolve("resolution.glsl")));
                if (batch) text = text.replace("#version 460", "#version 460\n#define TERRAIN_BATCH");
                int stage = compute ? shaderc_compute_shader : name.endsWith(".vert") ? shaderc_vertex_shader : shaderc_fragment_shader;
                compile(compiler, options, text, stage, name, output);
            }
        } finally {
            if (options != 0) shaderc_compile_options_release(options);
            if (compiler != 0) shaderc_compiler_release(compiler);
        }
    }

    private static void compile(long compiler, long options, String text, int stage, String name, Path output)
            throws java.io.IOException {
        // Expanded cinematic shaders can exceed LWJGL's thread stack.
        long result;
        var source = MemoryUtil.memUTF8(text, false);
        try (var stack = MemoryStack.stackPush()) {
            result = shaderc_compile_into_spv(compiler, source, stage, stack.UTF8(name), stack.UTF8("main"), options);
        } finally {
            MemoryUtil.memFree(source);
        }
        if (result == 0) throw new IllegalStateException("No output for " + name);
        try {
            if (shaderc_result_get_compilation_status(result) != shaderc_compilation_status_success)
                throw new IllegalStateException(shaderc_result_get_error_message(result));
            var code = shaderc_result_get_bytes(result);
            byte[] bytes = new byte[code.remaining()];
            code.get(bytes);
            Path file = output.resolve(name + ".spv");
            Files.createDirectories(file.getParent());
            Files.write(file, bytes);
        } finally {
            shaderc_result_release(result);
        }
    }
}
