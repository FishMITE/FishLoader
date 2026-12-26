package smoke;

import net.minecraft.ChunkProviderGenerate;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;

import java.util.Arrays;
import org.moddedmite.fishloader.builtin.BuiltinExports;

public final class WorldgenProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.WorldgenProbe$Target", args, "server".equals(args[0]));
    }

    public static final class Target {
        public static void main(String[] args) throws ClassNotFoundException {
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else ModEntrypoints.initializeClient();

            if (System.getProperty("fabric.addMods") != null) {
                var game = Target.class.getClassLoader();
                for (var name : BuiltinExports.names()) {
                    var owner = BuiltinExports.owner(name);
                    if (!owner.module().equals("fish-worldgen")) continue;
                    ClassLoader expected = owner.parent() ? BuiltinExports.class.getClassLoader() : game;
                    if (Class.forName(name, false, game).getClassLoader() != expected) {
                        throw new AssertionError("Wrong loader for " + name);
                    }
                }
            }

            // R196 generator sample taken before fish-worldgen was added. No World or saved chunk needed.
            var generator = new ChunkProviderGenerate(null, 24680L, false);
            double[] actual = generator.noiseGen6.generateNoiseOctaves(null, -17, 0, 15, 2, 1, 3, 200, 1, 200);
            double[] expected = {1155.1672952065492, 1804.338822643219, 2336.9252201215704,
                    1484.0408127612272, 1918.5191706799103, 2634.780697750015};
            if (!Arrays.equals(actual, expected)) throw new AssertionError(Arrays.toString(actual));
            System.out.println("MITE generator sample verified");
        }
    }
}
