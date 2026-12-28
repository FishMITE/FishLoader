package smoke;

import java.util.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.ClientModels;
import org.moddedmite.fishloader.builtin.highway.game.BlockItemState;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import static net.minecraft.core.registries.BuiltInRegistries.*;

final class ModelChecks {
    static void verify() throws Exception {
        Class.forName("net.minecraft.TextureMap", false, ModelChecks.class.getClassLoader());
        var manager = new SimpleReloadableResourceManager(null);
        var files = new HashMap<String,String>();
        for (String file : List.of("blockstates/copper_ore", "items/copper_ore", "items/copper_ingot",
                "models/block/copper_ore", "models/block/copper_ore_active", "models/item/copper_ingot")) {
            try (var input = ModelChecks.class.getClassLoader().getResourceAsStream("assets/example/" + file + ".json")) {
                files.put(file + ".json", new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        var frames = net.minecraft.client.particle.ParticleSprites.bind(Identifier.parse("example:copper_spark"));
        files.put("particles/copper_spark.json", "{\"textures\":[\"example:a\",\"example:b\"]}");
        manager.reloadResourcePack(new HighwayProbe.TestPack(files));
        var icons = new HashMap<String, Icon>();
        IconRegister atlas = name -> icons.computeIfAbsent(name, key -> new TextureAtlasSprite(key) {});
        var ore = BLOCK.getValueOrThrow(Identifier.parse("example:copper_ore"));
        var ingot = ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"));
        var original = ore.getIcon(2, 0);
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        ClientModels.prepare(manager, false, atlas, icons::get).run();
        if (frames.get(9,10) == null || frames.get(9,10) == frames.get(0,10)) throw new AssertionError("Particle frames");
        var stack = new ItemStack(ingot);
        if (!ingot.getIconIndex(stack).getIconName().equals("example:copper_ingot")
                || ingot.getIconFromSubtypeForRenderPass(0, 0) != ingot.getIconIndex(stack))
            throw new AssertionError("Flat item inventory and hand");
        var state = new BlockState(ore, 0, 0);
        var placed = BlockItemState.capture(new ItemStack(ore), new BlockState(ore, 1, 1));
        var lit = BlockItemState.restore(ore, placed, 0);
        if (lit.metadata() != state.metadata() || lit.extension() != 1) throw new AssertionError("Placement state");
        var view = (IBlockAccess) java.lang.reflect.Proxy.newProxyInstance(ModelChecks.class.getClassLoader(),
                new Class<?>[]{IBlockAccess.class, Highway.CachedStates.class}, (proxy, method, args) -> {
                    if (method.getName().equals("highway$cachedState")) return (int)args[0] == 0 ? state : lit;
                    throw new AssertionError(method);
                });
        for (int face = 0; face < 6; face++) {
            if (!ore.getIcon(face, 0).getIconName().equals("example:copper_ore")
                    || ore.getBlockTexture(view, 0, 0, 0, face) != ore.getIcon(face, 0)
                    || !ore.getBlockTexture(view, 1, 0, 0, face).getIconName().equals("example:copper_ore_active"))
                throw new AssertionError("World and inventory cube " + face);
        }
        manager.reloadResourcePack(new HighwayProbe.TestPack(Map.of(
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
        ClientModels.prepare(manager, true, atlas, name -> null).run();
        if (frames.get(0,1) != null) throw new AssertionError("Stale particle frames");
        if (ore.getIcon(2, 0) != original) throw new AssertionError("Missing sprite fallback");
        manager.reloadResourcePack(new HighwayProbe.TestPack(Map.of("blockstates/copper_ore.json",
                "{\"variants\":{\"\":{},\"\":{}}}")));
        ClientModels.prepare(manager, true, atlas, icons::get).run();
        if (ore.getIcon(2, 0) != original) throw new AssertionError("Duplicate variant fallback");
    }

    static void renderers() {
        var shot = ENTITY_TYPE.getValue(Identifier.parse("example:new_shot"));
        if (shot == null) return;
        var tile = BLOCK_ENTITY_TYPE.getValueOrThrow(Identifier.parse("example:new_storage"));
        if (!(RenderManager.instance.getEntityClassRenderObject(shot.implementation()) instanceof RenderSnowball)
                || TileEntityRenderer.instance.getSpecialRendererForClass(tile.implementation()) == null
                || !net.minecraft.client.core.registries.BuiltInClientRegistries.PARTICLE_PROVIDER
                        .containsKey(Identifier.parse("example:copper_spark")))
            throw new AssertionError("Client renderer and particle registration");
    }
}
