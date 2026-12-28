package smoke.dimensions;

import net.minecraft.server.MinecraftServer;
import net.minecraft.Block;
import net.minecraft.BiomeGenBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public class ServerProbe {
    private int dimensions$ticks;

    @Inject(method="tick",at=@At("RETURN"))
    private void verify(CallbackInfo ci) {
        if (System.getProperty("probe.liveDir") != null) {
            smoke.DimensionLive.travel((MinecraftServer)(Object)this);
            return;
        }
        if (++dimensions$ticks != 25) return;
        var server = (MinecraftServer)(Object)this;
        smoke.DimensionLive.verifyLogin();
        smoke.DimensionLive.clones(server);
        smoke.InteractionLive.world(server.worldServerForDimension(0));
        smoke.EventLive.combat(server.worldServerForDimension(0));

        if (server.worldServers.length != 6) throw new AssertionError("Expected six worlds");
        try {
            server.worldServerForDimension(127);
            throw new AssertionError("Unknown dimension returned a world");
        } catch (IllegalArgumentException expected) {
            // Never alias an unknown ID to the overworld.
        }
        int[] ids = {0,-1,1,-2,3,4};
        boolean reload = Boolean.getBoolean("probe.reload");
        for (int i=0;i<ids.length;i++) {
            var world = server.worldServerForDimension(ids[i]);
            if (world != server.worldServers[i] || world.getDimensionId()!=ids[i])
                throw new AssertionError("Misrouted "+ids[i]);
            if (i>0 && i<4) continue;
            if (i>=4 && world.getTotalWorldTime() < (reload ? 50 : 25)) throw new AssertionError("World clock "+ids[i]+" "+world.getTotalWorldTime());
            int marker = i == 0 ? 1 : i == 4 ? 4 : 5;
            int x = 8, z = 8;
            var center = world.getChunkFromChunkCoords(0,0);
            smoke.DimensionLive.biomeModifiers(world);
            if (i>=4) {
                if (world.getBlockId(x,0,z) != Block.bedrock.blockID) throw new AssertionError("Base");
                if (world.getBlockId(x,58,z) != (i==4 ? 0 : Block.stone.blockID)) throw new AssertionError("Relief "+ids[i]);
                if (world.getBlockId(0,12,0) != Block.planks.blockID || world.getBlockMetadata(0,12,0)!=2)
                    throw new AssertionError("Placed feature "+ids[i]);
                if (world.getBiomeGenForCoords(x,z)!=BiomeGenBase.plains) throw new AssertionError("Biome");
                world.getChunkFromChunkCoords(1,0);
                smoke.DimensionLive.compare(world,center,reload);
                if (!center.isTerrainPopulated) throw new AssertionError("Missing population flag");
                int bridges = 0;
                for (int y=1;y<120;y++)
                    if (world.getBlockId(15,y,8)==Block.brick.blockID && world.getBlockId(16,y,8)==Block.brick.blockID) {
                        smoke.DimensionLive.structureModifiers(world,y);
                        bridges++;
                    }
                if (bridges!=1) throw new AssertionError("Structure across chunk boundary "+ids[i]);
            }
            if (!reload) world.setBlock(x,160,z,marker,0,2);
            if (world.getBlockId(x,160,z)!=marker) throw new AssertionError("Marker "+ids[i]);
        }
        for (String action : new String[]{"list", "inspect session", "inspect level", "inspect chunk 0 0", "dump"}) {
            if (server.getCommandManager().executeCommand(server, "fish attachments " + action, false) <= 0)
                throw new AssertionError("Attachment command failed " + action);
        }
        for (String action : new String[]{"list", "providers dimension_live:side", "inspect block 8 160 8", "dump"}) {
            if (server.getCommandManager().executeCommand(server, "fish capabilities " + action, false) <= 0)
                throw new AssertionError("Capability command failed " + action);
        }
        for (String action : new String[]{"inspect block 8 190 8", "dump"}) {
            if (server.getCommandManager().executeCommand(server, "fish transfer " + action, false) <= 0)
                throw new AssertionError("Transfer command failed " + action);
        }
        for (String action : new String[]{"list", "inspect dimension_live:payload_round_trip", "dump"}) {
            if (server.getCommandManager().executeCommand(server, "fish payload " + action, false) <= 0)
                throw new AssertionError("Payload command failed " + action);
        }
        for (String action : new String[]{"list", "inspect probe:bridge", "explain probe:span",
                "explain probe:plain", "explain minecraft:pig", "dump"}) {
            if (server.getCommandManager().executeCommand(server, "fish modifier " + action, false) <= 0)
                throw new AssertionError("Modifier command failed " + action);
        }
        System.out.println("Dimension probe verified reload="+reload);
        server.initiateShutdown();
    }
}
