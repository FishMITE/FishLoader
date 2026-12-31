package smoke;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.TabNames;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static smoke.WorldEventChecks.shell;

final class ClientLevelChecks {
    private static final class Offline extends NetClientHandler {
        private Offline() throws IOException { super(null, (IntegratedServer)null); }
        @Override public void processReadPackets() {}
    }

    static void verify() throws Exception {
        var client = shell(Minecraft.class);
        client.gameSettings = new GameSettings();
        var previous = Minecraft.theMinecraft;
        try {
            Minecraft.theMinecraft = client;
            // loadWorld calls stopAllSounds, which needs the manager's initialized environment state.
            client.sndManager = new SoundManager(null, client.gameSettings, new java.io.File("."));
            check(client);
        } finally {
            Minecraft.theMinecraft = previous;
        }
    }

    private static void check(Minecraft client) throws Exception {
        var handler = shell(Offline.class);
        handler.mapStorage = new MapStorage(null);
        var info = NetClientHandler.class.getDeclaredField("playerInfoMap");
        info.setAccessible(true);
        info.set(handler, new java.util.HashMap<>());
        handler.playerInfoList = new ArrayList<>();
        var names = ((TabNames.Connection)(NetClientHandler)handler).highway$tabNames();
        handler.handlePlayerInfo(new Packet201PlayerInfo("Player", true, 100, 1));
        names.set("Player", "List alias");
        if (!names.format("Player", "default").equals("List alias")
                || !((GuiPlayerInfo)handler.playerInfoList.getFirst()).name.equals("Player"))
            throw new AssertionError("Tab names changed player identity");
        handler.handlePlayerInfo(new Packet201PlayerInfo("Player", false, 9999, 1));
        if (!names.format("Player", "default").equals("default") || !handler.playerInfoList.isEmpty())
            throw new AssertionError("Stale tab entry");
        var settings = new WorldSettings(196L, EnumGameType.SURVIVAL, true, false, WorldType.DEFAULT, false);
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(LevelEvent.Load.class, e -> {
            if (e.getLevel() == client.theWorld) throw new AssertionError("Load after installation");
            trace.add("load " + e.getLevel().getDimensionId());
        });
        EVENT_BUS.addListener(LevelEvent.Unload.class, e -> {
            if (e.getLevel() != client.theWorld) throw new AssertionError("Unload after replacement");
            trace.add("unload " + e.getLevel().getDimensionId());
        });
        // The Nether can tick without tracing skylight rays from a local camera.
        var first = new WorldClient(handler, settings, -1, 1, new Profiler(), null, 0, 0);
        EVENT_BUS.addListener(LevelTickEvent.Pre.class, e -> {
            if (!e.hasTime()) throw new AssertionError("Client budget");
            if (e.getLevel() == first) trace.add("pre " + first.tick_has_passed);
        });
        EVENT_BUS.addListener(LevelTickEvent.Post.class, e -> {
            if (!e.hasTime()) throw new AssertionError("Client budget");
            if (e.getLevel() == first) trace.add("post " + first.tick_has_passed);
        });
        client.loadWorld(first);
        client.loadWorld(first);
        var rejected = new EntityItem(first, 0, 50, 0, new ItemStack(Block.stone, 1, 0));
        int originalId = rejected.entityId;
        EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            if (event.getEntity() == rejected) {
                trace.add("reject " + rejected.entityId);
                event.setCanceled(true);
            }
        });
        first.addEntityToWorld(196, rejected);
        first.tick();
        if (rejected.entityId != originalId || first.loadedEntityList.contains(rejected))
            throw new AssertionError("Rejected client entity remained tracked");
        var second = new WorldClient(handler, settings, 0, 1, new Profiler(), null, 0, 0);
        client.loadWorld(second, "switch");
        client.loadWorld(null);
        client.loadWorld(null);
        if (!trace.equals(List.of("load -1", "reject 196", "pre false", "post true", "load 0", "unload -1", "unload 0")))
            throw new AssertionError("Client level lifecycle " + trace);
    }
}
