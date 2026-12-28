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
            for (int i = 2; i < args.length; i++) {
                String name = args[i];
                boolean batch = name.endsWith("legacy-batch.vert");
                String text = read(source.resolve(name.replace("legacy-batch.vert", "legacy.vert")));
                if (batch) text = text.replace("#version 460", "#version 460\n#define TERRAIN_BATCH");
                int stage = name.endsWith(".vert") ? shaderc_vertex_shader : shaderc_fragment_shader;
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
