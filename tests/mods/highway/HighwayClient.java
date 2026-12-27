package example;

import net.minecraft.*;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class HighwayClient implements net.fabricmc.api.ClientModInitializer {
    public void onInitializeClient() {
        var bus = ModEvents.get("highway_example");
        var entities = DependentDeferredRegister.createEntityRenderers("example");
        entities.registerRenderer(HighwayMod.shotType, ctx -> new RenderSnowball(
                BuiltInRegistries.ITEM.getValueOrThrow(Identifier.parse("example:copper_ingot"))));
        entities.register(bus);
        var tiles = DependentDeferredRegister.createBlockEntityRenderers("example");
        tiles.registerRenderer(HighwayMod.storageType, ctx -> new StorageRenderer());
        tiles.register(bus);
        var particles = DependentDeferredRegister.createParticleProviders("example");
        particles.registerSpriteRegistration(HighwayMod.sparks, frames -> (type, level, x,y,z,vx,vy,vz) ->
                frames.get(0,1) == null ? null : new Spark(frames, level,x,y,z,vx,vy,vz));
        particles.register(bus);
    }

    static final class Spark extends EntityFX {
        private final SpriteSet frames;
        Spark(SpriteSet frames, World level, double x,double y,double z,double vx,double vy,double vz) {
            super(level,x,y,z,vx,vy,vz);
            this.frames = frames;
            setParticleIcon(frames.get(0,1));
        }
        public int getFXLayer() { return 1; }
        public void onUpdate() {
            super.onUpdate();
            var frame = frames.get(particleAge,particleMaxAge);
            if (frame == null) setDead(); else setParticleIcon(frame);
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
