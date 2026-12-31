package smoke;

import java.util.*;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import static net.minecraft.core.registries.BuiltInRegistries.*;

final class ModelChecks {
    private static FolderResourcePack overlay(Path root, Map<String,String> files) throws Exception {
        var folder = Files.createTempDirectory(root, "models");
        for (var entry : files.entrySet()) {
            var id = Identifier.parse(entry.getKey().contains(":") ? entry.getKey() : "example:" + entry.getKey());
            var file = folder.resolve("assets").resolve(id.getNamespace()).resolve(id.getPath());
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
        }
        return new FolderResourcePack(folder.toFile());
    }

    static void verify(SimpleReloadableResourceManager manager, Path root) throws Exception {
        Class.forName("net.minecraft.TextureMap", false, ModelChecks.class.getClassLoader());
        var icons = new HashMap<String, Icon>();
        IconRegister atlas = name -> icons.computeIfAbsent(name, key -> new TextureAtlasSprite(key) {});
        // The model lookup can only see sprites supplied by the completed atlas.
        for (var path : List.of("copper_ore", "copper_ore_active", "copper_ingot", "front", "side", "top",
                "base", "middle", "plate", "trim", "a", "b", "wave"))
            atlas.registerIcon("example:" + path);
        var ore = BLOCK.getValueOrThrow(Identifier.parse("example:copper_ore"));
        var ingot = ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"));
        var definition = net.minecraft.world.level.block.state.StateDefinition.forBlock(ore);
        var states = definition.getPossibleStates();
        if (states.size() != 4 || states.get(2) != definition.getPossibleStates().get(2)
                || definition.getProperty("lit") != definition.getProperties().get(1)
                || definition.getProperty("absent") != null)
            throw new AssertionError("Copper state properties");
        for (int i = 0; i < states.size(); i++) {
            var row = states.get(i);
            if (row.getStateIndex() != i || row.metadata() != i / 2 || row.extension() != i % 2)
                throw new AssertionError("Incomplete copper state index " + row);
        }
        var original = ore.getIcon(2, 0);
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        ClientModels.prepare(manager, false, atlas, icons::get).run();
        var stack = new ItemStack(ingot);
        if (!ingot.getIconIndex(stack).getIconName().equals("example:copper_ingot")
                || ingot.getIconFromSubtypeForRenderPass(0, 0) != ingot.getIconIndex(stack))
            throw new AssertionError("Flat item inventory and hand");
        var state = new BlockState(ore, 0, 0);
        var placed = BlockItemState.capture(new ItemStack(ore), new BlockState(ore, 1, 1));
        var lit = BlockItemState.restore(ore, placed, 0);
        if (lit.metadata() != state.metadata() || lit.extension() != 1) throw new AssertionError("Placement state");
        var tile = ((ITileEntityProvider)ore).createNewTileEntity(null);
        ((net.neoforged.neoforge.common.extensions.IBlockEntityExtension)tile).getPersistentData().setBoolean("active", true);
        var view = (IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(ModelChecks.class.getClassLoader(),
                new Class<?>[]{IBlockAccess.class, Highway.CachedStates.class}, (proxy, method, args) -> {
                    if (method.getName().equals("highway$cachedState")) return (int)args[0] == 1 ? lit : state;
                    if (method.getName().equals("getBlockTileEntity")) return (int)args[0] == 2 ? tile : null;
                    throw new AssertionError(method);
                });
        for (int face = 0; face < 6; face++) {
            if (!ore.getIcon(face, 0).getIconName().equals("example:copper_ore")
                    || ore.getBlockTexture(view, 0, 0, 0, face) != ore.getIcon(face, 0)
                    || ore.getBlockTexture(view, 2, 0, 0, face) != ore.getBlockTexture(view, 1, 0, 0, face)
                    || !ore.getBlockTexture(view, 1, 0, 0, face).getIconName().equals("example:copper_ore_active"))
                throw new AssertionError("World and inventory cube " + face);
        }
        manager.reloadResourcePack(overlay(root, Map.of(
                "blockstates/unknown.json", "unknown block definitions are ignored",
                "blockstates/copper_ore.json", """
                    {"variants":{"lit=invalid":{"model":"example:block/copper_ore"},
                                 "lit=true":{"model":"example:block/overlay"}}}
                    """,
                "models/block/overlay.json", """
                    {"parent":"minecraft:block/cube_all","textures":{"all":"example:block/a"}}
                    """,
                "items/alternate.json", """
                    {"model":{"type":"minecraft:model","model":"example:item/alternate"}}
                    """,
                "models/item/alternate.json", """
                    {"parent":"minecraft:item/generated","textures":{"layer0":"example:item/wave"}}
                    """)));
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        ClientModels.prepare(manager, false, atlas, icons::get).run();
        if (ore.getBlockTexture(view, 1, 0, 0, 2) != icons.get("example:a")
                || ore.getBlockTexture(view, 0, 0, 0, 2) != icons.get("example:copper_ore"))
            throw new AssertionError("Partial state override lost the lower layer");
        var alternate = new ItemStack(ingot);
        alternate.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, Identifier.parse("example:alternate"));
        if (!ClientModels.selected(alternate, null, "gui").equals(List.of(icons.get("example:wave"))))
            throw new AssertionError("Unregistered item model id");
        manager.reloadResourcePack(overlay(root, Map.of("blockstates/copper_ore.json", """
                {"variants":{"lit=true":{"model":"example:block/copper_ore_active"}},
                 "multipart":[{"when":{"AND":[{"OR":[{"lit":"!true|false"},{"lit":true}]}]},
                               "apply":{"model":"example:block/overlay"}}]}
                """)));
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        if (ore.getBlockTexture(view, 1, 0, 0, 2) != icons.get("example:copper_ore_active")
                || ore.getBlockTexture(view, 0, 0, 0, 2) != icons.get("example:a"))
            throw new AssertionError("Variants must take precedence over multipart");
        manager.reloadResources(new ArrayList<>());
        ClientModels.prepare(manager, false, atlas, icons::get).run();
        if (ClientModels.selected(alternate, null, "gui").contains(icons.get("example:wave")))
            throw new AssertionError("Stale independent item model");
        manager.reloadResourcePack(overlay(root, Map.of(
                "blockstates/copper_ore.json", """
                    {"variants":{"":{"model":"example:block/copper_ore","y":90}}}
                    """,
                "models/block/copper_ore.json", """
                    {"parent":"minecraft:block/orientable","textures":{"front":"#alias","alias":"example:block/front",
                    "side":"example:block/side","top":"example:block/top"}}
                    """)));
        var publish = ClientModels.prepare(manager, true, atlas, icons::get);
        if (ore.getIcon(2, 0) == icons.get("example:front")) throw new AssertionError("Published before stitch");
        publish.run();
        if (ore.getBlockTexture(view, 1, 0, 0, 5) != icons.get("example:front")
                || ore.getBlockTexture(view, 1, 0, 0, 2) != icons.get("example:side")
                || ore.getIcon(2, 0) != icons.get("example:front")) throw new AssertionError("Rotation or pack priority");
        manager.reloadResourcePack(overlay(root, Map.of(
                "models/block/copper_ore.json", """
                    {"parent":"minecraft:block/orientable","textures":{"glass":"#window",
                     "window":{"sprite":"example:block/side","force_translucent":true},
                     "side":"example:block/side","top":"example:block/top"}}
                    """,
                "minecraft:models/block/orientable.json", """
                    {"parent":"minecraft:block/cube","textures":{"north":"#glass","glass":"example:block/a",
                     "south":"#side","east":"#side","west":"#side","up":"#top","down":"#top"}}
                    """)));
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        var faces = ClientModels.geometry(state, false).quads(state, net.neoforged.neoforge.model.data.ModelData.EMPTY, false);
        var transparent = faces.stream().filter(q -> q.material().translucent(0)).toList();
        if (transparent.size() != 1 || transparent.getFirst().cullFace() != 5)
            throw new AssertionError("Material alias lost the translucent pass or leaked to another slot");
        manager.reloadResourcePack(overlay(root, Map.of(
                "models/item/copper_ingot.json", """
                    {"parent":"minecraft:item/generated","textures":{"layer0":"example:item/base",
                     "layer1":"example:item/middle","layer2":"example:item/top","layer4":"example:item/wave"}}
                    """,
                "minecraft:models/item/generated.json", """
                    {"parent":"minecraft:builtin/generated","textures":{"layer0":"example:item/wave"}}
                    """,
                "models/block/copper_ore.json", """
                    {"loader":"neoforge:composite","children":{
                      "plate":{"ambientocclusion":false,"light_emission":3,"elements":[{"from":[0,0,0],"to":[16,4,16],"faces":{
                        "north":{"texture":"example:block/plate","render_type":"translucent","alpha":0.45,"light_emission":12,"double_sided":true,"cullface":"north","rotation":90}}}]},
                      "trim":{"elements":[{"from":[4,4,4],"to":[12,6,12],"faces":{
                        "up":{"texture":"example:block/trim","tintindex":1}}}]}
                    },"item_render_order":["trim","plate"]}
                    """)));
        ClientModels.prepare(manager, false, atlas, icons::get).run();
        if (ClientModels.layers(ingot).size() != 3 || ingot.getIconFromSubtypeForRenderPass(0, 2) != icons.get("example:top"))
            throw new AssertionError("Generated layers");
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        var empty = net.neoforged.neoforge.model.data.ModelData.EMPTY;
        var mesh = ClientModels.geometry(state, false).quads(state, empty, false);
        var inventory = ClientModels.geometry(state, true).quads(state, empty, true);
        var glass=mesh.getFirst().material();
        if (!glass.equals(inventory.getLast().material()) || glass.ambientOcclusion() || glass.alpha()!=.45f
                || !glass.doubleSided() || glass.emission()!=12 || !glass.translucent(0)
                || mesh.getLast().material().translucent(0)) throw new AssertionError("Per-face render material");
        if (mesh.size() != 2 || mesh.getFirst().cullFace() != 5 || mesh.getFirst().vertices().getFirst().x() != 16
                || inventory.getFirst().texture() != 1 || inventory.getFirst().tint() != 1 || inventory.getLast().cullFace() != 2)
            throw new AssertionError("Rotated composite and inventory order");
        manager.reloadResourcePack(overlay(root, Map.of(
                "blockstates/copper_ore.json", """
                  {"multipart":[{"apply":[{"model":"example:block/alt","weight":2},
                    {"model":"example:block/random","weight":1,"y":90,"uvlock":true}]}]}
                  """,
                "models/block/alt.json", """
                  {"parent":"minecraft:block/cube_all","textures":{"all":"example:block/a"}}
                  """,
                "models/block/random.json", """
                  {"parent":"minecraft:block/cube_all","textures":{"all":"example:block/b"}}
                  """,
                "items/copper_ingot.json", """
                  {"model":{"type":"minecraft:select","property":"minecraft:display_context","cases":[
                    {"when":"gui","model":{"type":"minecraft:range_dispatch","property":"minecraft:count",
                     "normalize":false,"entries":[{"threshold":2,"model":{"type":"minecraft:model","model":"example:item/test"}}],
                     "fallback":{"type":"minecraft:empty"}}}],
                    "fallback":{"type":"minecraft:model","model":"example:item/copper_ingot"}}}
                  """,
                "models/item/test.json", """
                  {"loader":"neoforge:conditional","neoforge:conditions":[{"type":"neoforge:never"}],
                   "model":"example:item/no_such_file","fallback":"example:item/mesh"}
                  """,
                "models/item/mesh.json", """
                  {"loader":"neoforge:obj","model":"example:models/probe.obj","display":{"gui":{"scale":[1,1,1]}}}
                  """,
                "models/probe.obj", """
                  mtllib test.mtl
                  usemtl copper
                  v 0 0 0
                  v 0 1 0
                  v 1 0 0
                  vt 0 0
                  vt 0 1
                  vt 1 0
                  vn 0 0 -1
                  f -3/1/1 -2/2/1 -1/3/1
                  """,
                "models/test.mtl", """
                  newmtl copper
                  map_Kd example:item/wave
                  """)));
        ClientModels.prepare(manager,true,atlas,icons::get).run();
        ClientModels.prepare(manager,false,atlas,icons::get).run();
        var seen=new HashSet<Icon>();
        for (int x=3;x<80;x++) {
            var icon=ore.getBlockTexture(view,x,0,0,0);
            seen.add(icon);
            for (int side=1;side<6;side++)
                if (ore.getBlockTexture(view,x,0,0,side)!=icon) throw new AssertionError("Unstable weighted variant");
        }
        if (seen.size()!=2 || !seen.contains(icons.get("example:a")) || !seen.contains(icons.get("example:b")))
            throw new AssertionError("Weighted multipart "+seen);
        stack.stackSize=1;
        if (!ClientModels.selected(stack,null,"gui").isEmpty()) throw new AssertionError("Empty item branch");
        stack.stackSize=2;
        if (!ClientModels.selected(stack,null,"gui").equals(List.of(icons.get("example:wave")))
                || ClientModels.selected(stack,null,"ground").size()!=3)
            throw new AssertionError("Conditional OBJ or item selection");
        var obj=ModelEvent.getItemParts(new ModelEvent.ItemContext(stack,null,"gui")).getFirst();
        var face=obj.geometry().quads(BlockState.AIR,empty,true).getFirst();
        if (face.cullFace()!=2 || face.vertices().get(2).x()!=16 || face.vertices().get(2).u()!=16)
            throw new AssertionError("OBJ positions, normal or texture coordinates");
        ClientModels.prepare(manager, true, atlas, name -> null).run();
        if (ClientModels.geometry(state, false) != null) throw new AssertionError("Stale geometry");
        if (ore.getIcon(2, 0) != original) throw new AssertionError("Missing sprite fallback");
        manager.reloadResourcePack(overlay(root, Map.of("blockstates/copper_ore.json",
                "{\"variants\":{\"\":{},\"\":{}}}")));
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        if (!seen.contains(ore.getBlockTexture(view, 0, 0, 0, 2)))
            throw new AssertionError("Broken overlay discarded valid lower blockstates");
    }

    private static void bows() {
        var manager = new SimpleReloadableResourceManager(null);
        var icons = new HashMap<String, Icon>();
        IconRegister atlas = name -> icons.computeIfAbsent(name, key -> new TextureAtlasSprite(key) {});
        var bow = (ItemBow) ITEM.getValueOrThrow(Identifier.parse("example:river_bow"));
        var arrow = ITEM.getValueOrThrow(Identifier.parse("example:river_arrow"));
        bow.registerIcons(atlas);
        arrow.registerIcons(atlas);
        if (!icons.keySet().equals(Set.of("example:river_bow/standby", "example:river_arrow")))
            throw new AssertionError("Unexpected layered registrations " + icons.keySet());
        var old = new HashSet<String>();
        Item.bow.registerIcons(name -> { old.add(name); return atlas.registerIcon(name); });
        if (old.size() != 1 + ItemBow.bow_pull_icon_name_array.length)
            throw new AssertionError("Legacy combinations lost");
        ClientModels.prepare(manager, false, atlas, icons::get).run();
        if (ClientModels.bowStage(0) != -1 || ClientModels.bowStage(0.01F) != 0
                || ClientModels.bowStage(0.65F) != 1 || ClientModels.bowStage(0.9F) != 2)
            throw new AssertionError("Draw thresholds");
        for (int i = 0; i < 3; i++) {
            var expected = icons.get("example:river_bow/pulling_" + i);
            if (expected == null || bow.getItemIconForUseDuration(i, null) != expected
                    || ClientModels.bowFrame(Item.bow, i) != null)
                throw new AssertionError("Draw frame " + i);
        }
        ClientModels.prepare(manager, false, atlas, name -> name.endsWith("pulling_1") ? null : icons.get(name)).run();
        if (bow.getItemIconForUseDuration(2, null) != icons.get("example:river_bow/standby"))
            throw new AssertionError("Stale bow sprites after partial reload");
    }

    private static void buckets() {
        var bucket = (net.neoforged.neoforge.fluids.SharedBucketItem)
                ITEM.getValueOrThrow(Identifier.parse("example:copper_fluid_bucket"));
        var fluid = (net.minecraft.world.level.material.FlowingFluid)
                FLUID.getValueOrThrow(Identifier.parse("example:etchant"));
        var icons = new HashMap<String, Icon>();
        IconRegister atlas = name -> icons.computeIfAbsent(name, key -> new TextureAtlasSprite(key) {});
        Item.bucketCopperEmpty.registerIcons(atlas);
        bucket.registerIcons(atlas);
        var stack = new ItemStack(bucket);
        bucket.setFluid(stack, fluid);
        if (!bucket.requiresMultipleRenderPasses() || bucket.getIconFromSubtypeForRenderPass(0,0) == null
                || bucket.getIconFromSubtypeForRenderPass(0,0) != Item.bucketCopperEmpty.getIconFromSubtype(0)
                || !icons.containsKey("example:bucket_surface")
                || bucket.getIconFromSubtypeForRenderPass(0,1) != icons.get("example:bucket_surface")
                || bucket.getColorFromItemStack(stack,0) != 0xffffff
                || bucket.getColorFromItemStack(stack,1) != 0x95df31)
            throw new AssertionError("Shared bucket layers " + icons.keySet());
    }

    static void renderers() {
        var shot = ENTITY_TYPE.getValue(Identifier.parse("example:new_shot"));
        if (shot == null) return;
        bows();
        buckets();
        var tile = BLOCK_ENTITY_TYPE.getValueOrThrow(Identifier.parse("example:new_storage"));
        if (!(RenderManager.instance.getEntityClassRenderObject(shot.implementation()) instanceof RenderSnowball)
                || TileEntityRenderer.instance.getSpecialRendererForClass(tile.implementation()) == null
                || !net.minecraft.client.core.registries.BuiltInClientRegistries.PARTICLE_PROVIDER
                        .containsKey(Identifier.parse("example:copper_spark")))
            throw new AssertionError("Client renderer and particle registration");
    }
}
