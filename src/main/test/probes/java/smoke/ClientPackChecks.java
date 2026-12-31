package smoke;

import com.mojang.serialization.Codec;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.AtlasSprites;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;

final class ClientPackChecks {
    static void verify() throws Exception {
        var previous = Minecraft.theMinecraft;
        var previousPack = Minecraft.MITE_resource_pack;
        var client = WorldEventChecks.shell(Minecraft.class);
        var log = Minecraft.class.getDeclaredField("mcLogAgent");
        log.setAccessible(true);
        log.set(client, Proxy.newProxyInstance(ILogAgent.class.getClassLoader(), new Class<?>[]{ILogAgent.class},
                (proxy, method, args) -> null));
        try {
            Minecraft.theMinecraft = client;
            Minecraft.MITE_resource_pack = null;
            var root = Files.createTempDirectory(Path.of("."), "client-packs");
            try {
                check(client, root);
            } finally {
                try (var files = Files.walk(root)) {
                    for (var path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
                }
            }
        } finally {
            Minecraft.theMinecraft = previous;
            Minecraft.MITE_resource_pack = previousPack;
        }
    }

    private static void check(Minecraft client, Path root) throws Exception {
        var folder = root.resolve("base");
        var dir = Files.createDirectories(folder.resolve("assets/example/textures"));
        Files.writeString(dir.resolve("spark.png"), "base");
        Files.writeString(dir.resolve("hidden.png"), "hidden");
        var archive = root.resolve("override.zip");
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            for (var entry : Map.of(
                    "assets/example/textures/spark.png", "override",
                    "assets/example/textures/spark.png.mcmeta", "{\"probe\":7}",
                    "assets/example/textures/../bad.png", "unsafe",
                    "pack.mcmeta", "{\"filter\":{\"block\":[{\"namespace\":\"example\",\"path\":\"textures/hidden.png\"}]}}"
            ).entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        var manager = new SimpleReloadableResourceManager(null);
        var spark = Identifier.parse("example:textures/spark.png");
        var hidden = Identifier.parse("example:textures/hidden.png");
        manager.reloadResourcePack(new FolderResourcePack(folder.toFile()));
        var base = ClientResources.of(manager);
        if (!base.getResourceOrThrow(spark).readAllAsString().equals("base") || base != ClientResources.of(manager))
            throw new AssertionError("Initial client pack view");
        try (var overlay = new FileResourcePack(archive.toFile())) {
            manager.reloadResourcePack(overlay);
            var view = ClientResources.of(manager);
            var listed = view.listResourceStacks("textures", id -> true);
            for (var stack : List.of(view.getResourceStack(spark), listed.get(spark))) {
                if (stack.size() != 2 || !stack.getFirst().sourcePackId().equals("base")
                        || !stack.getLast().sourcePackId().equals("override.zip")
                        || !stack.getFirst().readAllAsString().equals("base")
                        || !stack.getLast().readAllAsString().equals("override"))
                    throw new AssertionError("Wrong layer order " + stack);
            }
            var files = view.listResources("textures", id -> true);
            var metadata = new MetadataSectionType<>("probe", Codec.INT);
            if (files.size() != 1 || listed.size() != 1 || !files.get(spark).readAllAsString().equals("override")
                    || view.getResourceOrThrow(spark).metadata().getSection(metadata).orElseThrow() != 7
                    || view.getResource(hidden).isPresent() || !view.getResourceStack(hidden).isEmpty()
                    || view.getResource(Identifier.parse("example:textures/../bad.png")).isPresent())
                throw new AssertionError("Client resource filtering or metadata");
            var filter = Files.createDirectory(root.resolve("filter"));
            Files.writeString(filter.resolve("pack.mcmeta"), """
                    {"filter":{"block":[{"namespace":"example","path":"textures/spark.png"}]}}
                    """);
            manager.reloadResourcePack(new FolderResourcePack(filter.toFile()));
            var filtered = ClientResources.of(manager);
            if (filtered.getResource(spark).isPresent() || !filtered.getResourceStack(spark).isEmpty()
                    || filtered.listResources("textures", spark::equals).containsKey(spark)
                    || filtered.listResourceStacks("textures", spark::equals).containsKey(spark))
                throw new AssertionError("Filter-only pack leaked a lower layer");
            client.mcDefaultResourcePack = new DefaultResourcePack(Files.createDirectory(root.resolve("external")).toFile());
            var external = Identifier.parse("minecraft:textures/external.png");
            client.mcDefaultResourcePack.addResourceFile(external.toString(), dir.resolve("spark.png").toFile());
            manager.reloadResources(new ArrayList<>());
            var reloaded = ClientResources.of(manager);
            var vanilla = reloaded.listResources("textures", external::equals).get(external);
            if (vanilla == null || !vanilla.knownPackInfo().orElseThrow().isVanilla()
                    || !vanilla.readAllAsString().equals("base")) throw new AssertionError("External vanilla texture");
            if (reloaded == filtered || reloaded.getResource(spark).isPresent()
                    || !reloaded.listResources("textures", spark::equals).isEmpty()
                    || reloaded.getResource(Identifier.parse("example:sounds.json")).isEmpty()
                    || !reloaded.listResources("textures", id -> true).containsKey(Identifier.parse("example:textures/item/copper_ingot.png")))
                throw new AssertionError("Removed ZIP or mounted Mod resources after reload");
            checkAtlas(manager, root);
            ParticleChecks.verify(manager, root);
            ModelChecks.verify(manager, root);
        }
    }

    private static void checkAtlas(SimpleReloadableResourceManager manager, Path root) throws Exception {
        String particle = "example:__fish_particle/";
        var items = new AtlasSprites(ClientResources.of(manager), false, java.util.Set.of());
        if (items.get("example:copper_ingot") == null) throw new AssertionError("Base item directory");
        var base = new AtlasSprites(ClientResources.of(manager), true, java.util.Set.of());
        if (base.get("example:copper_ore") == null) throw new AssertionError("Base block directory");
        var spark = base.get(particle + "copper_spark");
        var alias = base.get(particle + "spark_alias");
        if (spark == null || alias == null || !java.util.Arrays.equals(spark.getFrameTextureData(0), alias.getFrameTextureData(0))
                || base.get(particle + "disabled") != null)
            throw new AssertionError("Generated particle sources " + base.sprites());

        var pack = root.resolve("atlas");
        var atlas = Files.createDirectories(pack.resolve("assets/minecraft/atlases"));
        var textures = Files.createDirectories(pack.resolve("assets/x/textures"));
        Files.createDirectories(textures.resolve("palettes"));
        png(textures.resolve("sheet.png"), 0xffff0000, 0xff0000ff);
        png(textures.resolve("palettes/base.png"), 0xffff0000);
        png(textures.resolve("palettes/green.png"), 0x8000ff00);
        Files.writeString(textures.resolve("sheet.png.mcmeta"), """
                {"animation":{"width":1,"height":1,"frames":[{"index":1,"time":3},0]}}
                """);
        Files.writeString(atlas.resolve("particles.json"), """
                {"sources":[
                    {"type":"filter","pattern":{"namespace":"example","path":"^spark_alias$"}},
                    {"type":"example:custom","directory":"particle"},
                    {"type":"single","resource":"x:sheet","sprite":"x:animation"},
                    {"type":"unstitch","resource":"x:sheet","divisor_x":2,"regions":[
                        {"sprite":"x:left","x":0,"y":0,"width":1,"height":1},
                        {"sprite":"x:right","x":1,"y":0,"width":1,"height":1}]},
                    {"type":"filter","pattern":{"path":"^left$"}},
                    {"type":"paletted_permutations","textures":["x:sheet"],"palette_key":"x:base",
                     "permutations":{"green":"x:green"}}]}
                """);
        manager.reloadResourcePack(new FolderResourcePack(pack.toFile()));
        var result = new AtlasSprites(ClientResources.of(manager), true, java.util.Set.of("example:copper_ore"));
        var animated = result.get("x:__fish_particle/animation");
        if (result.get(particle + "spark_alias") != null
                || result.get(particle + "copper_spark") == null || result.get(particle + "custom/copper_spark") == null
                || result.get("example:copper_ore") != null || result.get("x:__fish_particle/left") != null
                || result.get("x:__fish_particle/right").getFrameTextureData(0)[0] != 0xff0000ff
                || !java.util.Arrays.equals(result.get("x:__fish_particle/sheet_green").getFrameTextureData(0),
                        new int[]{0x8000ff00, 0xff0000ff})
                || !animated.hasAnimationMetadata() || animated.getFrameCount() != 2
                || animated.getFrameTextureData(0)[0] != 0xff0000ff || animated.getFrameTextureData(1)[0] != 0xffff0000)
            throw new AssertionError("Atlas pack stack " + result.sprites());
        var stitcher = new Stitcher(2048, 2048, true);
        result.sprites().forEach(stitcher::addSprite);
        stitcher.doStitch();
        List<?> slots = stitcher.getStichSlots();
        if (!slots.containsAll(result.sprites())) throw new AssertionError("R196 stitch lost sprites");
        manager.reloadResources(new ArrayList<>());
        if (new AtlasSprites(ClientResources.of(manager), true, java.util.Set.of()).get(particle + "spark_alias") == null)
            throw new AssertionError("Atlas alias not restored after removing overlay");
    }

    private static void png(Path file, int... colors) throws Exception {
        var image = new java.awt.image.BufferedImage(colors.length, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, colors.length, 1, colors, 0, colors.length);
        javax.imageio.ImageIO.write(image, "png", file.toFile());
    }
}
