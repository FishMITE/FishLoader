package example;

import net.minecraft.*;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.client.event.InitializeClientRegistriesEvent;
import net.neoforged.neoforge.client.registries.*;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.registries.RegistryBuilder;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class HighwayClient implements net.fabricmc.api.ClientModInitializer {
    private record CustomSource(String directory) implements SpriteSource {
        static final MapCodec<CustomSource> CODEC = com.mojang.serialization.Codec.STRING.fieldOf("directory")
                .xmap(CustomSource::new, CustomSource::directory);
        public MapCodec<CustomSource> codec() { return CODEC; }
        public void run(net.minecraft.server.packs.resources.ResourceManager manager, Output output) {
            new net.minecraft.client.renderer.texture.atlas.sources.DirectoryLister(directory, "custom/").run(manager, output);
        }
    }

    public void onInitializeClient() {
        var bus = ModEvents.get("highway_example");
        ResourceKey<Registry<String>> key = ResourceKey.createRegistryKey(
                ClientRegistries.ROOT_REGISTRY_NAME, Identifier.parse("example:visual"));
        var visuals = DeferredRegister.create(key, "example");
        var entry = visuals.register("spark", () -> "spark");
        visuals.register(bus);
        var phases = new java.util.ArrayList<String>();
        bus.addListener(NewClientRegistryEvent.class, event -> {
            phases.add("new");
            event.create(new RegistryBuilder<>(key).defaultKey(entry.getId()).onBake(registry -> {
                phases.add("bake");
                var missing = Identifier.parse("example:missing");
                if (!(registry instanceof net.minecraft.core.DefaultedRegistry<?> defaults)
                        || !defaults.getDefaultKey().equals(entry.getId())
                        || registry.getValue(missing) != entry.get() || registry.getOptional(missing).isPresent())
                    throw new AssertionError("Wrong client registry default");
            }));
        });
        bus.addListener(ModifyClientRegistriesEvent.class, event -> {
            phases.add("modify");
            if (event.getRegistry(key) != BuiltInClientRegistries.REGISTRY.getValue(key.identifier())
                    || !event.getRegistry(key).keySet().isEmpty() || entry.isBound())
                throw new AssertionError("Wrong client registry before dispatch");
        });
        bus.addListener(RegisterEvent.class, event -> {
            event.register(ClientRegistries.SPRITE_SOURCE_TYPE, Identifier.parse("example:custom"), () -> CustomSource.CODEC);
            if (event.getRegistryKey().equals(ClientRegistries.PARTICLE_PROVIDER)) {
                if (!((MappedRegistry<?>) BuiltInRegistries.ITEM).isFrozen())
                    throw new AssertionError("Client registry dispatched before common freeze");
                phases.add("particles");
            }
            if (event.getRegistryKey().equals(key)) phases.add("visual");
            if (event.getRegistryKey().equals(NeoForgeClientRegistries.Keys.UNBAKED_MODEL_LOADER)) phases.add("models");
        });
        bus.addListener(InitializeClientRegistriesEvent.class, event -> {
            var source = new CustomSource("particle");
            var json = SpriteSources.CODEC.encodeStart(JsonOps.INSTANCE, source).getOrThrow();
            if (!json.getAsJsonObject().get("type").getAsString().equals("example:custom")
                    || !source.equals(SpriteSources.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow()))
                throw new AssertionError("Sprite source dispatch " + json);
            phases.add("init");
            if (!phases.equals(java.util.List.of("new", "modify", "particles", "visual", "models", "bake", "init"))
                    || !entry.get().equals("spark") || !entry.getRegistryKey().equals(key)
                    || net.minecraft.core.HolderLookup.Provider.builtins().lookupRegistry(key).isPresent())
                throw new AssertionError("Client lifecycle " + phases);
            System.out.println("CLIENT_REGISTRIES_VERIFIED");
        });
        var entities = DependentDeferredRegister.createEntityRenderers("example");
        entities.registerRenderer(HighwayMod.shotType, ctx -> new RenderSnowball(
                BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"))));
        entities.register(bus);
        var tiles = DependentDeferredRegister.createBlockEntityRenderers("example");
        tiles.registerRenderer(HighwayMod.storageType, ctx -> new StorageRenderer());
        tiles.register(bus);
        var particles = DependentDeferredRegister.createParticleProviders("example");
        particles.registerSpriteRegistration(HighwayMod.sparks, frames -> (type, level, x, y, z, vx, vy, vz, random) ->
                frames.size() == 0 ? null : new Spark(frames, level,x,y,z,vx,vy,vz));
        particles.register(bus);
    }

    static final class Spark extends EntityFX {
        private final SpriteSet frames;
        Spark(SpriteSet frames, World level, double x,double y,double z,double vx,double vy,double vz) {
            super(level,x,y,z,vx,vy,vz);
            this.frames = frames;
            setParticleIcon(frames.first());
        }
        public int getFXLayer() { return 1; }
        public void onUpdate() {
            super.onUpdate();
            if (frames.size() == 0) setDead();
            else if (!isDead) setParticleIcon(frames.get(particleAge, particleMaxAge));
        }
    }

    static final class StorageRenderer extends TileEntitySpecialRenderer {
        public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partial) {
            var icon = BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot")).getIconFromSubtype(0);
            bindTexture(TextureMap.locationItemsTexture);
            var t = Tessellator.instance;
            t.startDrawingQuads();
            t.setNormal(0,1,0);
            t.addVertexWithUV(x+.25,y+1.002,z+.25,icon.getMinU(),icon.getMinV());
            t.addVertexWithUV(x+.25,y+1.002,z+.75,icon.getMinU(),icon.getMaxV());
            t.addVertexWithUV(x+.75,y+1.002,z+.75,icon.getMaxU(),icon.getMaxV());
            t.addVertexWithUV(x+.75,y+1.002,z+.25,icon.getMaxU(),icon.getMinV());
            t.draw();
        }
    }
}
