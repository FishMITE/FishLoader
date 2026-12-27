package example;

import net.minecraft.Block;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.testframework.*;
import net.neoforged.testframework.gametest.*;
import net.neoforged.testframework.annotation.*;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class GameTests implements net.fabricmc.api.ModInitializer {
    public void onInitialize() {
        new TestFramework("game_example").register(GameTests.class);
        var bus=ModEvents.get("game_example");
        bus.addListener(RegisterGameTestsEvent.class,e->e.registerTest(Identifier.parse("game_example:stone"),
            new TestData(GameTestTemplate.empty(3,3,3,true),40),h->{
                h.setBlock(1,1,1,Block.stone);
                h.startSequence().thenIdle(2).thenExecute(()->h.assertBlockPresent(Block.stone,1,1,1)).thenSucceed();
            }));
    }

    @TestHolder(value="harvest",groups="interaction")
    @GameTest @EmptyTemplate(floor=true)
    static void harvest(DynamicTest test) {
        test.onGameTest(h->{
            var player=h.makeMockPlayer();
            int[] breaks={0};
            h.addTemporaryListener(BreakBlockEvent.class,e->{ if(e.getPlayer()==player) breaks[0]++; });
            h.setBlock(0,0,0,Block.dirt);
            var pos=h.absolutePos(new BlockPos(0,0,0));
            h.assertTrue(player.harvest(pos) && breaks[0]==1,"Expected one harvest event");
            h.succeed();
        });
    }

    @TestHolder(value="teleport_veto",groups="interaction")
    @GameTest
    static void teleportVeto(GameTestHelper h) {
        var player = h.makeMockPlayer();
        var commands = h.getLevel().getMinecraftServer().getCommandManager();
        double x = player.posX, y = player.posY, z = player.posZ;
        int[] calls = {0, 0};
        h.addTemporaryListener(CommandEvent.class, e -> {
            if (e.getSender() != player) return;
            if (++calls[0] == 1) {
                e.setResult(196);
                e.setCanceled(true);
            }
        });
        h.addTemporaryListener(EntityTravelToDimensionEvent.class, e -> {
            if (e.getEntity() == player) {
                calls[1]++;
                e.setCanceled(true);
            }
        });
        String input = "teleport 42 75 84 in minecraft:the_nether";
        h.assertTrue(commands.executeCommand(player, input, true) == 196 && calls[1] == 0, "Command veto");
        h.assertTrue(commands.executeCommand(player, input, true) == 0 && calls[0] == 2 && calls[1] == 1, "Travel veto");
        h.assertTrue(player.worldObj == h.getLevel() && player.posX == x && player.posY == y && player.posZ == z,
                "Canceled teleport moved the player");
        h.succeed();
    }

    private static boolean leaked;
    private static int runs;
    @TestHolder(value="retry_cleanup")
    @GameTest(timeoutTicks=3,attempts=2)
    static void retry(GameTestHelper h) {
        if(++runs==1) {
            h.addTemporaryListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre.class,e->{
                if(runs>1) leaked=true;
            });
            h.runAfterDelay(4,()->leaked=true);
        } else h.startSequence().thenIdle(1).thenExecute(()->h.assertTrue(!leaked,"Leaked callback")).thenSucceed();
    }
}
