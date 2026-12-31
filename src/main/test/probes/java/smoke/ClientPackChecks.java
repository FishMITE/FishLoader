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
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.ResourcePackStore;
import org.moddedmite.fishloader.builtin.highway.game.client.model.AtlasSprites;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;
import org.moddedmite.fishloader.builtin.resource.game.AtlasTextures;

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
                checkSelection(client, root);
                checkLanguages(root);
                checkNativeTextures(client, root);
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
        if (Boolean.getBoolean("probe.filterOnly")) {
            var mounted = new SimpleReloadableResourceManager(null);
            var packs = org.moddedmite.fishloader.builtin.resource.game.ClientPacks.resolve(
                    new FolderResourcePack(folder.toFile()), null, List.of());
            for (var pack : packs) mounted.reloadResourcePack(pack);
            var filtered = ClientResources.of(mounted);
            if (filtered.getResource(hidden).isPresent() || filtered.getResource(spark).isEmpty()
                    || filtered.listPacks().noneMatch(pack -> pack.packId().equals("filter_only")))
                throw new AssertionError("Metadata-only mod filter");
        }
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

    private static void checkNativeTextures(Minecraft client, Path root) throws Exception {
        var serializer = new MetadataSerializer();
        serializer.registerMetadataSectionType(new AnimationMetadataSectionSerializer(), AnimationMetadataSection.class);
        var manager = new SimpleReloadableResourceManager(serializer);
        var field = Minecraft.class.getDeclaredField("mcResourceManager");
        field.setAccessible(true);
        field.set(client, manager);
        var base = root.resolve("native-base");
        var images = Files.createDirectories(base.resolve("assets/minecraft/textures/item"));
        Files.writeString(images.resolve("sample.png"), "modern");
        Files.writeString(images.resolve("sample.png.mcmeta"), """
                {"animation":{"frametime":2}}
                """);
        var legacy = Files.createDirectories(base.resolve("assets/minecraft/textures/items"));
        Files.writeString(legacy.resolve("sample.png"), "legacy");
        manager.reloadResourcePack(new FolderResourcePack(base.toFile()));
        var original = new ResourceLocation("minecraft", "textures/items/sample.png", false);
        var modern = AtlasTextures.resolve(manager, original);
        if (!modern.getResourcePath().equals("textures/item/sample.png") || !modern.exists())
            throw new AssertionError("Modern Minecraft sprite missing");
        var overlay = root.resolve("native-overlay");
        var metadata = Files.createDirectories(overlay.resolve("assets/minecraft/textures/item"));
        Files.writeString(metadata.resolve("sample.png.mcmeta"), """
                {"animation":{"frametime":7}}
                """);
        manager.reloadResourcePack(new FolderResourcePack(overlay.toFile()));
        var sprite = manager.getResource(modern);
        try (var stream = sprite.getInputStream()) {
            if (stream.read() != 'm' || ((AnimationMetadataSection) sprite.getMetadata("animation")).getFrameTime() != 7)
                throw new AssertionError("Higher metadata-only layer ignored");
        }
        var stack = manager.getAllResources(modern);
        var layer = (Resource) stack.get(0);
        try (var stream = layer.getInputStream()) {
            if (stack.size() != 1 || stream.read() != 'm' || ((AnimationMetadataSection) layer.getMetadata("animation")).getFrameTime() != 2)
                throw new AssertionError("Stack entry lost its own metadata");
        }
        var metadataFilter = Files.createDirectory(root.resolve("metadata-filter"));
        Files.writeString(metadataFilter.resolve("pack.mcmeta"), """
                {"filter":{"block":[{"namespace":"minecraft","path":"textures/item/sample[.]png[.]mcmeta"}]}}
                """);
        manager.reloadResourcePack(new FolderResourcePack(metadataFilter.toFile()));
        var still = manager.getResource(modern);
        try (var stream = still.getInputStream()) {
            if (stream.read() != 'm' || still.hasMetadata() || still.getMetadata("animation") != null)
                throw new AssertionError("Filtered animation metadata survived or removed the image");
        }
        var filter = Files.createDirectory(root.resolve("native-filter"));
        Files.writeString(filter.resolve("pack.mcmeta"), """
                {"filter":{"block":[{"namespace":"minecraft","path":"textures/item/.*"}]}}
                """);
        manager.reloadResourcePack(new FolderResourcePack(filter.toFile()));
        var selected = AtlasTextures.resolve(manager, original);
        if (modern.exists() || !original.exists() || !selected.equals(original))
            throw new AssertionError("Filtered texture leaked into native verification");
        try (var input = manager.getResource(selected).getInputStream()) {
            if (input.read() != 'l') throw new AssertionError("Legacy fallback missing");
        }
        try {
            manager.getResource(modern);
            throw new AssertionError("Filtered resource returned by native lookup");
        } catch (java.io.FileNotFoundException expected) {}
        try {
            manager.getAllResources(modern);
            throw new AssertionError("Filtered stack returned by native lookup");
        } catch (java.io.FileNotFoundException expected) {}
    }

    private static void checkLanguages(Path root) throws Exception {
        var lower = root.resolve("language-base");
        var lang = Files.createDirectories(lower.resolve("assets/example/lang"));
        Files.writeString(lang.resolve("en_us.json"), """
                {"probe.english":"fallback","probe.filtered":"lost"}
                """);
        Files.writeString(lang.resolve("zh_CN.lang"), "probe.legacy=old\n");
        Files.writeString(lang.resolve("zh_cn.json"), """
                {"probe.filtered":"中文","probe.local":"removed"}
                """);
        Files.writeString(lower.resolve("pack.mcmeta"), """
                {"language":{"xx_yy":{"name":"First","region":"Test","bidirectional":true}}}
                """);
        var upper = root.resolve("language-overlay");
        Files.createDirectories(upper.resolve("assets/example/lang"));
        Files.writeString(upper.resolve("pack.mcmeta"), """
                {"filter":{"block":[{"namespace":"example","path":"lang/zh_cn[.].*"}]},
                 "language":{"xx_YY":{"name":"Later","region":"Test"}}}
                """);
        Files.writeString(upper.resolve("assets/example/lang/zh_cn.json"), """
                {"probe.upper":"winner"}
                """);
        var manager = new SimpleReloadableResourceManager(null);
        manager.reloadResourcePack(new FolderResourcePack(lower.toFile()));
        manager.reloadResourcePack(new FolderResourcePack(upper.toFile()));
        var languages = new LanguageManager(null, "xx_yy");
        languages.onResourceManagerReload(manager);
        if (!languages.isCurrentLanguageBidirectional() || !"xx_YY".equals(languages.getCurrentLanguage().getLanguageCode()))
            throw new AssertionError("Language metadata order or casing");
        var table = new java.util.HashMap<String, String>();
        org.moddedmite.fishloader.builtin.resource.game.language.LanguageLoader.load(manager, List.of("en_US", "zh_CN"), table);
        if (!"fallback".equals(table.get("probe.english")) || !"lost".equals(table.get("probe.filtered"))
                || !"winner".equals(table.get("probe.upper")) || table.containsKey("probe.local") || table.containsKey("probe.legacy"))
            throw new AssertionError("Language pack filters or fallback");
        manager.reloadResources(new ArrayList<>());
        manager.reloadResourcePack(new HighwayProbe.TestPack(Map.of("lang/xx_yy.json", """
                {"probe.undeclared":"still loaded"}
                """)));
        languages.onResourceManagerReload(manager);
        if (StatCollector.func_94522_b("probe.undeclared")) throw new AssertionError("Undeclared locale loaded");
        if (!"en_US".equals(languages.getCurrentLanguage().getLanguageCode()) || languages.getLanguages().size() < 2)
            throw new AssertionError("Removed language retained or vanilla metadata missing");
    }

    // Exercise the repository and Minecraft.refreshResources, not just individual pack mounts.
    private static void checkSelection(Minecraft client, Path root) throws Exception {
        var packs = Files.createDirectory(root.resolve("resourcepacks"));
        var config = Files.createDirectory(root.resolve("config"));
        Files.writeString(config.resolve("fish-resourcepacks.json"), """
                {"selected":["lower","upper.zip"]}
                """);
        var metadata = """
                {"pack":{"pack_format":1,"description":"Selection probe"}}
                """;
        var path = "assets/example/selection.txt";
        var lower = Files.createDirectory(packs.resolve("lower"));
        Files.createDirectories(lower.resolve(path).getParent());
        Files.writeString(lower.resolve(path), "lower");
        Files.writeString(lower.resolve("assets/example/folder_only.txt"), "folder");
        Files.writeString(lower.resolve("pack.mcmeta"), metadata);
        var icon = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", icon);
        Files.write(lower.resolve("pack.png"), icon.toByteArray());
        writeSelectionZip(packs.resolve("upper.zip"), lower, path, "upper");
        var mite = Files.createDirectory(packs.resolve("MITE Resource Pack 1.6.4"));
        Files.copy(lower.resolve("pack.mcmeta"), mite.resolve("pack.mcmeta"));
        Files.copy(lower.resolve("pack.png"), mite.resolve("pack.png"));
        Files.createDirectories(mite.resolve(path).getParent());
        Files.writeString(mite.resolve(path), "mite");
        Minecraft.MITE_resource_pack = new FolderResourcePack(mite.toFile());
        var serializer = new MetadataSerializer();
        serializer.registerMetadataSectionType(new PackMetadataSectionSerializer(), PackMetadataSection.class);
        serializer.registerMetadataSectionType(new LanguageMetadataSectionSerializer(), LanguageMetadataSection.class);
        var repository = new ResourcePackRepository(packs.toFile(), client.mcDefaultResourcePack,
                serializer, WorldEventChecks.shell(GameSettings.class));
        var manager = new SimpleReloadableResourceManager(serializer);
        for (var entry : Map.<String, Object>of(
                "defaultResourcePacks", List.of(client.mcDefaultResourcePack),
                "mcResourcePackRepository", repository, "mcResourceManager", manager,
                "mcLanguageManager", new LanguageManager(serializer, "en_US")).entrySet()) {
            var field = Minecraft.class.getDeclaredField(entry.getKey());
            field.setAccessible(true);
            field.set(client, entry.getValue());
        }
        try {
            var selected = repository.getRepositoryEntries();
            if (selected.size() != 2) throw new AssertionError("Missing saved resource packs: " + selected);
            var first = (ResourcePackRepositoryEntry) selected.get(0);
            var folderOnly = new ResourceLocation("example", "folder_only.txt", false);
            var zipOnly = new ResourceLocation("example", "zip_only.txt", false);
            client.refreshResources();
            checkMounted(manager, "upper", 3);
            if (!folderOnly.exists() || !zipOnly.exists()) throw new AssertionError("User pack verification");
            var draft = ResourcePackStore.selection(repository);
            var model = new PackSelectionModel(ignored -> {}, draft, packsToApply -> {
                try {
                    ResourcePackStore.apply(repository, packsToApply, client::refreshResources);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
            var entries = model.getSelected().toList();
            if (!entries.stream().map(PackSelectionModel.Entry::getId).toList().equals(
                    List.of("file/upper.zip", "file/lower", "mite", "mod_resources", "vanilla"))
                    || model.getUnselected().findAny().isPresent() || entries.get(1).canMoveDown()
                    || entries.stream().skip(2).anyMatch(e -> e.canMoveUp() || e.canMoveDown() || e.canUnselect()))
                throw new AssertionError("Wrong fixed pack order or duplicate MITE");
            var selectionFile = config.resolve("fish-resourcepacks.json");
            var original = Files.readString(selectionFile);
            entries.getFirst().moveDown();
            model.findNewPacks();
            if (repository.getRepositoryEntries().getFirst() != first || !Files.readString(selectionFile).equals(original))
                throw new AssertionError("Draft changed active selection");
            model.commit();
            checkMounted(manager, "lower", 3);
            var persisted = Files.readString(selectionFile);
            if (persisted.indexOf("upper.zip") > persisted.indexOf("lower") || persisted.contains("mite"))
                throw new AssertionError("Saved order or built-in leaked into file selection");
            model.getSelected().findFirst().orElseThrow().unselect();
            int[] attempts = {0};
            try {
                ResourcePackStore.apply(repository, draft, () -> {
                    client.refreshResources();
                    if (++attempts[0] == 1) throw new IllegalStateException("probe reload failure");
                });
                throw new AssertionError("Failed selection was accepted");
            } catch (IllegalStateException expected) {
                if (attempts[0] != 2 || !Files.readString(selectionFile).equals(persisted)) throw expected;
            }
            checkMounted(manager, "lower", 3);
            model.commit();
            checkMounted(manager, "upper", 2);
            var replacement = root.resolve("replacement.zip");
            writeSelectionZip(replacement, lower, path, "replacement");
            Files.move(replacement, packs.resolve("upper.zip"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            repository.updateRepositoryEntriesAll();
            model.findNewPacks();
            model.commit();
            checkMounted(manager, "replacement", 2);
            model.getSelected().findFirst().orElseThrow().unselect();
            model.commit();
            checkMounted(manager, "mite", 1);
            if (folderOnly.exists() || zipOnly.exists()) throw new AssertionError("Stale user pack verification");
            model.getUnselected().filter(e -> e.getId().equals("file/lower")).findFirst().orElseThrow().select();
            if (!model.getSelected().findFirst().orElseThrow().getId().equals("file/lower")
                    || !repository.getRepositoryEntries().isEmpty()) throw new AssertionError("Uncommitted pack was mounted");
            checkMounted(manager, "mite", 1);
            Minecraft.MITE_resource_pack = null;
            var withoutMite = ResourcePackStore.selection(repository);
            if (!withoutMite.isAvailable("file/MITE Resource Pack 1.6.4") || withoutMite.isAvailable("mite"))
                throw new AssertionError("A file name alone cannot mark a pack as built-in");
            withoutMite.setSelected(List.of("file/upper.zip"));
            ResourcePackStore.apply(repository, withoutMite, client::refreshResources);
            checkMounted(manager, "replacement", 1);
        } finally {
            for (var entry : repository.getRepositoryEntriesAll()) ((ResourcePackRepositoryEntry) entry).closeResourcePack();
        }
    }

    private static void writeSelectionZip(Path target, Path lower, String path, String content) throws Exception {
        try (var zip = new ZipOutputStream(Files.newOutputStream(target))) {
            for (var file : List.of("pack.mcmeta", "pack.png", path)) {
                zip.putNextEntry(new ZipEntry(file));
                if (file.equals(path)) zip.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                else Files.copy(lower.resolve(file), zip);
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("assets/example/zip_only.txt"));
            zip.write(1);
            zip.closeEntry();
        }
    }

    private static void checkMounted(SimpleReloadableResourceManager manager, String expected, int layers) throws Exception {
        var view = ClientResources.of(manager);
        var id = Identifier.parse("example:selection.txt");
        if (view.getResourceStack(id).size() != layers || !view.getResourceOrThrow(id).readAllAsString().equals(expected)
                || view.getResource(Identifier.parse("example:sounds.json")).isEmpty()
                || view.getResource(Identifier.parse("fishloader:icon.png")).isEmpty()
                || view.listPacks().filter(pack -> pack.knownPackInfo().map(info -> info.isVanilla()).orElse(false)).count() != 1)
            throw new AssertionError("Wrong resource pack stack for " + expected + ": " + view.listPacks().toList());
        try (var stream = manager.getResource(new ResourceLocation("example", "selection.txt", false)).getInputStream()) {
            if (!new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).equals(expected))
                throw new AssertionError("Native pack priority for " + expected);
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
