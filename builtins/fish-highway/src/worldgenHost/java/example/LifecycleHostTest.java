package example;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.EntityDimensions;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

final class LifecycleHostTest {
    private static final class Mob extends EntityLiving {
        Mob(World world) { super(world); }
        void resize() { setSize(.4F, 1.1F); }
        void leap() { jump(); }
    }

    private static void check(boolean passed, String detail) {
        if (!passed) throw new AssertionError(detail);
    }

    static void verify(WorldServer world, ServerPlayer player) {
        entity(world, player);
        player(world, player);
        blocks(world, player);
        spawns(world);
        smith(world, player);
        System.out.println("Lifecycle event hooks verified");
    }

    private static void entity(WorldServer world, ServerPlayer player) {
        var created = new ArrayList<Entity>();
        var initialSizes = new ArrayList<Entity>();
        EVENT_BUS.addListener(EntityEvent.Size.class, e -> {
            if (e.getEntity() instanceof Mob && created.isEmpty()) initialSizes.add(e.getEntity());
        });
        EVENT_BUS.addListener(EntityEvent.EntityConstructing.class, e -> {
            if (e.getEntity() instanceof Mob) created.add(e.getEntity());
        });
        var observer = new Mob(world);
        check(created.equals(List.of(observer)) && initialSizes.equals(created), "base construction");
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(EntityEvent.Size.class, e -> {
            if (e.getEntity() == observer) {
                trace.add("size");
                e.setNewSize(new EntityDimensions(.25F, 1.25F));
            }
        });
        EVENT_BUS.addListener(LivingEvent.LivingJumpEvent.class, e -> {
            if (e.getEntity() == observer && observer.motionY > 0) trace.add("jump");
        });
        observer.resize();
        check(observer.width == .25F && observer.height == 1.25F
                && observer.boundingBox.maxY - observer.boundingBox.minY == 1.25, "entity bounds");
        observer.leap();
        observer.setPosition(11, 180, 8);
        EVENT_BUS.addListener(LivingEvent.LivingVisibilityEvent.class, e -> {
            if (e.getEntity() == player && e.getLookingEntity() == observer) {
                trace.add("seen");
                e.modifyVisibility(.1);
            }
        });
        check(world.getClosestVulnerablePlayer(observer, 10, false) == null
                && trace.equals(List.of("size", "jump", "seen")), "visibility " + trace);

        var moves = new ArrayList<EntityEvent.EnteringSection>();
        EVENT_BUS.addListener(EntityEvent.EnteringSection.class, e -> {
            if (e.getEntity() == observer) moves.add(e);
        });
        var first = world.getChunkFromChunkCoords(0, 0);
        first.addEntity(observer);
        try {
            observer.setPosition(11, 204, 8);
            world.updateEntityWithOptionalForce(observer, false);
            observer.setPosition(-1, 204, 8);
            observer.transferToChunk(world.getChunkFromChunkCoords(-1, 0));
            check(moves.size() == 2 && !moves.getFirst().didChunkChange() && moves.getLast().didChunkChange()
                    && moves.getFirst().getOldPos().equals(SectionPos.of(0, 11, 0))
                    && moves.getLast().getNewPos().equals(SectionPos.of(-1, 12, 0)), "section changes " + moves);
        } finally {
            if (observer.isAddedToAChunk()) observer.removeFromChunk();
        }
    }

    private static void player(WorldServer world, ServerPlayer player) {
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(PlayerEvent.NameFormat.class, e -> {
            if (e.getEntity() == player) e.setDisplayname("custom");
        });
        check(player.getTranslatedEntityName().equals("custom") && player.getCommandSenderName().equals("EventProbe"),
                "display name changed identity");
        EVENT_BUS.addListener(PlayerEvent.TabListNameFormat.class, e -> {
            if (e.getEntity() == player) {
                e.setDisplayName("list name");
                trace.add("tab");
            }
        });
        world.getMinecraftServer().getConfigurationManager().sendPlayerInfoToAllPlayers(true);
        EVENT_BUS.addListener(PlayerEvent.PlayerChangeGameModeEvent.class, e -> {
            if (e.getEntity() != player) return;
            trace.add("mode");
            if (trace.size() == 2) e.setCanceled(true);
            else e.setNewGameMode(e.getCurrentGameMode());
        });
        var before = player.theItemInWorldManager.getGameType();
        var mode = before == EnumGameType.CREATIVE ? EnumGameType.SURVIVAL : EnumGameType.CREATIVE;
        player.setGameType(mode);
        player.setGameType(mode);
        check(before == player.theItemInWorldManager.getGameType() && trace.equals(List.of("tab", "mode", "mode")),
                "mode veto / tab list " + trace);
        var files = (IPlayerFileData)world.getSaveHandler();
        EVENT_BUS.addListener(PlayerEvent.SaveToFile.class, e -> {
            if (e.getEntity() != player) return;
            check(new java.io.File(e.getPlayerDirectory(), "EventProbe.dat").isFile(), "save before commit");
            try {
                e.getPlayerFile("dat");
                throw new AssertionError("reserved player data suffix");
            } catch (IllegalArgumentException expected) {}
            trace.add(e.getPlayerFile("test").toString());
        });
        var copy = new ServerPlayer(world.getMinecraftServer(), world, "EventProbe", new ItemInWorldManager(world));
        EVENT_BUS.addListener(PlayerEvent.LoadFromFile.class, e -> {
            if (e.getEntity() == copy) trace.add(e.getPlayerFile("test").toString());
        });
        files.writePlayerData(player);
        files.readPlayerData(copy);
        check(trace.size() == 5 && trace.get(3).equals(trace.get(4)), "player file events " + trace);
    }

    private static void blocks(WorldServer world, ServerPlayer player) {
        var pos = new BlockPos(5, 180, 5);
        var sides = new ArrayList<EnumSet<EnumFace>>();
        EVENT_BUS.addListener(BlockEvent.NeighborNotifyEvent.class, e -> {
            if (!e.getPos().equals(pos)) return;
            sides.add(e.getNotifiedSides());
            e.setCanceled(true);
        });
        world.notifyBlocksOfNeighborChange(5, 180, 5, 0);
        world.notifyBlocksOfNeighborChange(5, 180, 5, 0, 4);
        check(sides.size() == 2 && sides.getFirst().size() == 6 && sides.getLast().size() == 5
                && !sides.getLast().contains(EnumFace.WEST), "neighbor notification " + sides);
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(BlockEvent.FarmlandTrampleEvent.class, e -> {
            if (e.getEntity() == player && e.getFallDistance() == 3) {
                e.setCanceled(true);
                trace.add("soil");
            }
        });
        world.setBlock(5, 180, 5, Block.tilledField.blockID, 0, 0);
        Block.tilledField.onFallenUpon(world, 5, 180, 5, player, 3);
        check(world.getBlock(5, 180, 5) == Block.tilledField, "soil veto");
        world.setBlock(5, 180, 5, 0, 0, 0);
        EVENT_BUS.addListener(BlockEvent.PortalSpawnEvent.class, e -> {
            if (!e.getPos().equals(pos)) return;
            check(e.getPortalSize().rightDir() == EnumFace.EAST, "portal direction");
            e.setCanceled(true);
            trace.add("portal");
        });
        for (int x = 4; x <= 7; x++) for (int y = 179; y <= 183; y++)
            world.setBlock(x, y, 5, x == 4 || x == 7 || y == 179 || y == 183 ? Block.obsidian.blockID : 0, 0, 0);
        try {
            check(!Block.portal.tryToCreatePortal(world, 6, 180, 5) && trace.equals(List.of("soil", "portal")),
                    "portal veto " + trace);
            for (int x = 5; x <= 6; x++) for (int y = 180; y <= 182; y++)
                check(world.isAirBlock(x, y, 5), "partial portal");
        } finally {
            for (int x = 4; x <= 7; x++) for (int y = 179; y <= 183; y++) world.setBlock(x, y, 5, 0, 0, 0);
        }
    }

    private static void spawns(WorldServer world) {
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(LevelEvent.PotentialSpawns.class, e -> {
            if (!e.getPos().equals(new BlockPos(5, 180, 5))) return;
            trace.add("choices");
            if (trace.size() == 1) e.setCanceled(true);
            else {
                for (var entry : List.copyOf(e.getSpawnerDataList())) e.removeSpawnerData(entry);
                e.addSpawnerData(new SpawnListEntry(EntityPig.class, 1, 1, 1));
            }
        });
        check(world.getSuitableCreature(EnumCreatureType.animal, 5, 180, 5) == null
                && world.getSuitableCreature(EnumCreatureType.animal, 5, 180, 5) == EntityPig.class
                && trace.size() == 2, "potential spawns " + trace);
        EVENT_BUS.addListener(LevelEvent.CreateSpawnPosition.class, e -> {
            if (e.getSettings() == world.getWorldInfo()) {
                trace.add("spawn");
                e.setCanceled(true);
            }
        });
        try {
            var create = WorldServer.class.getDeclaredMethod("createSpawnPosition", WorldSettings.class);
            create.setAccessible(true);
            create.invoke(world, new Object[]{null});
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        check(trace.size() == 3, "spawn position veto");
    }

    private static void smith(WorldServer world, ServerPlayer player) {
        var trace = new ArrayList<ItemStack>();
        EVENT_BUS.addListener(AnvilUpdateEvent.class, e -> {
            if (e.getEntity() == player && e.getRight() != null && e.getRight().getItem() == Item.stick) {
                e.setOutput(new ItemStack(Item.diamond));
                e.setMaterialCost(1);
            }
        });
        EVENT_BUS.addListener(PlayerEvent.ItemSmithedEvent.class, e -> {
            if (e.getEntity() != player) return;
            check(e.getInputs().getStackInSlot(1) != null, "smith inputs consumed too early");
            trace.add(e.getResult());
        });
        var previous = player.openContainer;
        world.setBlock(9, 179, 8, Block.anvil.blockID, 0, 0);
        try {
            var menu = new ContainerRepair(player, 9, 179, 8);
            player.openContainer = menu;
            menu.getSlot(0).putStack(new ItemStack(Item.stick));
            menu.getSlot(1).putStack(new ItemStack(Item.stick));
            menu.transferStackInSlot(player, 2);
            check(trace.size() == 1 && trace.getFirst().getItem() == Item.diamond && menu.getSlot(1).getStack() == null,
                    "smith take " + trace);
        } finally {
            player.openContainer = previous;
            world.setBlock(9, 179, 8, 0, 0, 0);
        }
    }
}
