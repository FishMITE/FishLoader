package smoke;

import java.util.*;
import com.google.common.eventbus.Subscribe;
import net.xiaoyu233.fml.reload.event.HandleChatCommandEvent;
import static net.xiaoyu233.fml.reload.event.MITEEvents.MITE_EVENT_BUS;
import net.neoforged.neoforge.event.CommandEvent;
import org.moddedmite.fishloader.builtin.events.game.MetabolismEvent;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.level.block.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

public final class InteractionLive {
    private static int loads, unloads, saves, chunks, starts, detonations, pistons, growth, grown;
    private static int broken, placed, picked, clicked;

    private static boolean restored;

    static void install() {
        EVENT_BUS.addListener(ChunkDataEvent.Save.class, e -> {
            Chunk c = e.getChunk();
            if (c.xPosition == 0 && c.zPosition == 0 && e.getLevel().getDimensionId() == 3)
                e.getData().setInteger("probe:chunk_event",196);
        });
        EVENT_BUS.addListener(ChunkDataEvent.Load.class, e -> {
            Chunk c = e.getChunk();
            if (c.xPosition == 0 && c.zPosition == 0 && e.getLevel().getDimensionId() == 3)
                restored = e.getData().getInteger("probe:chunk_event") == 196;
        });
        EVENT_BUS.addListener(LevelEvent.Load.class, e -> loads++);
        EVENT_BUS.addListener(LevelEvent.Unload.class, e -> unloads++);
        EVENT_BUS.addListener(LevelEvent.Save.class, e -> saves++);
        EVENT_BUS.addListener(ChunkEvent.Load.class, e -> chunks++);
    }

    static void verifyShutdown() {
        if (Boolean.getBoolean("probe.reload") && !restored) throw new AssertionError("Chunk NBT event");
        if (loads != 6 || unloads != loads || saves == 0 || chunks == 0)
            throw new AssertionError("Level lifecycle " + loads + "/" + unloads + "/" + saves + "/" + chunks);
    }

    public static void world(WorldServer world) {
        EVENT_BUS.addListener(ExplosionEvent.Start.class, e -> {
            if (starts++ == 0) e.setCanceled(true);
        });
        EVENT_BUS.addListener(ExplosionEvent.Detonate.class, e -> {
            detonations++;
            e.getAffectedBlocks().clear();
            e.getAffectedEntities().clear();
        });
        world.setBlock(6,180,6,Block.dirt.blockID,0,2);
        world.newExplosion(null,6.5,180.5,6.5,2,2,false,true);
        if (starts != 1 || detonations != 0) throw new AssertionError("Explosion veto");
        world.newExplosion(null,6.5,180.5,6.5,2,2,false,true);
        if (starts != 2 || detonations != 1 || world.getBlock(6,180,6) != Block.dirt)
            throw new AssertionError("Explosion targets");
        EVENT_BUS.addListener(PistonEvent.Pre.class, e -> {
            pistons++;
            e.setCanceled(true);
        });
        world.setBlock(6,180,6,Block.pistonBase.blockID,5,2);
        if (Block.pistonBase.onBlockEventReceived(world,6,180,6,1,5)
                || world.getBlockMetadata(6,180,6) != 13 || pistons != 1)
            throw new AssertionError("Piston veto");
        world.setBlock(6,180,6,Block.tilledField.blockID,7,2);
        world.setBlock(6,181,6,Block.crops.blockID,0,2);
        EVENT_BUS.addListener(CropGrowEvent.Pre.class, e -> {
            if (growth++ == 0) e.setCanceled(true);
        });
        EVENT_BUS.addListener(CropGrowEvent.Post.class, e -> grown++);
        var random = new Random(196) {
            @Override public int nextInt(int bound) { return 0; }
            @Override public float nextFloat() { return 0.95f; }
        };
        Block.crops.updateTick(world,6,181,6,random);
        if (growth != 1 || grown != 0 || world.getBlockMetadata(6,181,6) != 0)
            throw new AssertionError("Growth veto " + growth + "/" + grown);
        Block.crops.updateTick(world,6,181,6,random);
        if (growth != 2 || grown != 1 || world.getBlockMetadata(6,181,6) == 0)
            throw new AssertionError("Growth result");
        world.setBlock(6,181,6,0,0,2);
        world.setBlock(6,180,6,0,0,2);
        System.out.println("World events verified");
    }

    static void player(ServerPlayer player) {
        var food = player.getFoodStats();
        int nutrition = food.getNutrition();
        float hunger = food.getHunger();
        EVENT_BUS.addListener(MetabolismEvent.Change.class, e -> {
            if (e.getEntity() == player && e.getValue() == 196) e.setValue(2);
        });
        EVENT_BUS.addListener(MetabolismEvent.Hunger.class, e -> {
            if (e.getEntity() == player && e.getAmount() == 196F) e.setCanceled(true);
        });
        food.setNutrition(196, false);
        food.addHungerServerSide(196F);
        if (food.getNutrition() != 2 || food.getHunger() != hunger) throw new AssertionError("Metabolism");
        food.setNutrition(nutrition, false);
        EVENT_BUS.addListener(CommandEvent.class, e -> {
            if (e.getCommand().equals("probe196")) {
                e.setResult(196);
                e.setCanceled(true);
            }
        });
        var legacy = new Object() {
            int calls;
            @Subscribe public void command(HandleChatCommandEvent e) {
                calls++;
                e.setExecuteSuccess(true);
            }
        };
        MITE_EVENT_BUS.register(legacy);
        try {
            var handler = new CommandHandler();
            if (handler.executeCommand(player, "probe196", false) != 196 || legacy.calls != 0)
                throw new AssertionError("Command veto");
            if (handler.executeCommand(player, "probelegacy", false) != 1 || legacy.calls != 1)
                throw new AssertionError("Legacy command fallback");
        } finally {
            MITE_EVENT_BUS.unregister(legacy);
        }
        var world = player.worldObj;
        world.setBlock(6,160,8,Block.stone.blockID,0,2);
        EVENT_BUS.addListener(BreakBlockEvent.class, e -> {
            if (e.getPlayer() == player) { broken++; e.setCanceled(true); }
        });
        EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, e -> {
            if (e.getEntity() == player) { placed++; e.setCanceled(true); }
        });
        EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
            if (e.getEntity() == player) { clicked++; e.setCanceled(true); }
        });
        if (player.theItemInWorldManager.tryHarvestBlock(6,160,8)
                || world.getBlock(6,160,8) != Block.stone || broken != 1) throw new AssertionError("Harvest veto");
        if (Block.stone.tryPlaceBlock(world,6,161,8,EnumFace.TOP,0,player,false,false,false)
                || world.getBlockId(6,161,8) != 0 || placed != 1) throw new AssertionError("Placement veto " + placed);
        if (!player.onPlayerRightClickChecked(null,new RightClickFilter(),1,false).allowsNoActions()
                || clicked != 1) throw new AssertionError("Use veto");
        var item = new EntityItem(world,player.posX,player.posY,player.posZ,new ItemStack(Block.dirt,2));
        EVENT_BUS.addListener(ItemEntityPickupEvent.Pre.class, e -> {
            if (e.getItemEntity() == item) { picked++; e.setCanceled(true); }
        });
        item.onCollideWithPlayer(player);
        if (picked != 1 || item.getEntityItem().stackSize != 2 || item.isDead)
            throw new AssertionError("Pickup veto " + picked);
        System.out.println("Player interactions verified");
    }
}
