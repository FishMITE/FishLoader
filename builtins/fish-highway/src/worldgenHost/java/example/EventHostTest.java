package example;

import java.lang.reflect.Proxy;
import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.common.extensions.IItemEntityExtension;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Exercise native R196 entry points on the server thread, with an in-memory connection. */
final class EventHostTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    // R196 compares entities by numeric ID, which is reused across a respawn.
    private static boolean containsInstance(List<?> players, Entity player) {
        return players.stream().anyMatch(candidate -> candidate == player);
    }

    static void verify(WorldServer level) {
        var server = level.getMinecraftServer();
        var manager = server.getConfigurationManager();
        var login = new ServerPlayer(server, level, "DeniedLogin", new ItemInWorldManager(level));
        var packets = new ArrayList<String>();
        var connection = (INetworkManager)Proxy.newProxyInstance(EventHostTest.class.getClassLoader(),
                new Class<?>[]{INetworkManager.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "addToSendQueue" -> packets.add(args[0].getClass().getSimpleName());
                        case "serverShutdown" -> packets.add("shutdown");
                        default -> throw new AssertionError(method);
                    }
                    return null;
                });
        EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            if (event.getEntity() == login) event.setCanceled(true);
        });
        manager.initializeConnectionToPlayer(connection, login);
        check(packets.equals(List.of("Packet255KickDisconnect", "shutdown"))
                && !containsInstance(manager.playerEntityList, login) && !containsInstance(level.playerEntities, login), "login " + packets);

        var player = new ServerPlayer(server, level, "EventProbe", new ItemInWorldManager(level));
        var sessions = new PayloadSession[1];
        var network = (INetworkManager)Proxy.newProxyInstance(EventHostTest.class.getClassLoader(),
                new Class<?>[]{INetworkManager.class, PayloadSession.Access.class,
                        org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender.class}, (proxy, method, args) ->
                        switch (method.getName()) {
                            case "highway$payloads" -> sessions[0];
                            case "highway$sendBuiltin" -> org.moddedmite.fishloader.builtin.highway.game.network.BuiltinPayload.send(sessions[0], (String)args[0], (byte[])args[1]);
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            case "toString" -> "event test connection";
                            case "addToSendQueue", "setNetHandler" -> null;
                            default -> throw new AssertionError(method);
                        });
        sessions[0] = new PayloadSession(network);
        var handler = new NetServerHandler(server, network, player);
        player.setPosition(8.5, 180, 8.5);
        check(level.spawnEntityInWorld(player), "initial entry");
        manager.playerEntityList.add(player);
        try {
            extensions(level, player);
            var inventory = PlayerInventoryWrapper.of(player);
            var sticks = ItemResource.of(Item.stick);
            try (var tx = Transaction.openRoot()) {
                check(inventory.insert(0,sticks,1,tx)==1 && inventory.insert(2,sticks,1,tx)==1,"hotbar setup");
                player.inventory.currentItem = 2;
                check(inventory.insert(sticks,1,tx)==1 && inventory.getMainHandSlot().getAmountAsInt(0)==2,"hand priority");
                inventory.drop(sticks,1,false,false,tx);
            }
            check(inventory.getMainHandSlot().getResource(0).isEmpty(),"hand rollback");
            player.inventory.currentItem = 0;
            var joins = new ArrayList<EntityJoinLevelEvent>();
            EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
                if (event.getEntity() instanceof ServerPlayer next && next.getCommandSenderName().equals("EventProbe")) {
                    joins.add(event);
                    if (joins.size() <= 3) event.setCanceled(true);
                }
            });
            var target = server.worldServerForDimension(-1);
            player.travelToDimension(-1);
            manager.transferPlayerToDimension(player, -1);
            check(joins.size() == 2 && joins.getFirst().getLevel() == target && joins.getLast().getEntity() == player
                    && player.worldObj == level && player.dimension == 0 && player.posX == 8.5
                    && !containsInstance(target.playerEntities, player), "travel rollback " + joins);
            check(manager.respawnPlayer(player, 0, false) == player && joins.size() == 3
                    && joins.getLast().getEntity() != player && handler.playerEntity == player
                    && containsInstance(manager.playerEntityList, player) && containsInstance(level.playerEntities, player)
                    && containsInstance(level.loadedEntityList, player) && !player.isDead, "respawn rollback");
            LifecycleHostTest.verify(level, player);
            CombatHostTest.verify(level, player);
            experience(player);
            items(player);
            toolPlacement(level, player);
            placement(level, player);
            growth(level);
            var replacement = manager.respawnPlayer(player, 0, false);
            try {
                check(replacement != player && joins.size() == 4 && joins.getLast().getEntity() == replacement
                        && containsInstance(level.playerEntities, replacement) && !containsInstance(level.playerEntities, player)
                        && containsInstance(manager.playerEntityList, replacement) && !containsInstance(manager.playerEntityList, player),
                        "respawn commit " + joins);
            } finally {
                level.getPlayerManager().removePlayer(replacement);
                manager.playerEntityList.remove(replacement);
                level.removePlayerEntityDangerously(replacement);
            }
        } finally {
            sessions[0].close();
            manager.playerEntityList.remove(player);
            if (containsInstance(level.playerEntities, player)) level.removePlayerEntityDangerously(player);
        }
    }

    private static void experience(ServerPlayer player) {
        var trace = new ArrayList<Integer>();
        EVENT_BUS.addListener(PlayerXpEvent.XpChange.class, event -> {
            if (event.getEntity() != player) return;
            trace.add(event.getAmount());
            if (event.getAmount() == -1) event.setAmount(-21);
        });
        EVENT_BUS.addListener(PlayerXpEvent.LevelChange.class, event -> {
            if (event.getEntity() != player) return;
            trace.add(event.getLevels());
            if (event.getLevels() < 0) event.setLevels(-1);
            else event.setCanceled(true);
        });
        var orb = new EntityXPOrb(player.worldObj, player.posX, player.posY, player.posZ, 1);
        var pickups = new ArrayList<EntityXPOrb>();
        EVENT_BUS.addListener(PlayerXpEvent.PickupXp.class, event -> {
            if (event.getEntity() != player) return;
            pickups.add(event.getOrb());
            if (pickups.size() == 1) event.setCanceled(true);
        });
        player.experience = 0;
        orb.onCollideWithPlayer(player);
        check(pickups.equals(List.of(orb)) && !orb.isDead && player.xpCooldown == 0 && trace.isEmpty(), "orb veto");
        orb.onCollideWithPlayer(player);
        check(orb.isDead && player.experience == 1 && trace.equals(List.of(1)), "orb pickup " + trace);
        trace.clear();
        player.experience = 0;
        player.addExperience(-1, false, true);
        check(player.experience == -1, "level remap " + player.experience);
        player.addExperience(1, false, true);
        check(player.experience == -1 && trace.equals(List.of(-1, -2, 1, 1)), "XP veto " + trace);
    }

    private static void items(ServerPlayer player) {
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(ItemTossEvent.class, event -> {
            if (event.getPlayer() != player) return;
            var name = ((IItemEntityExtension)event.getEntity()).getThrowerName();
            trace.add(name == null ? "toss " + event.getEntity().getEntityItem().stackSize : name);
            event.setCanceled(true);
        });
        try (var tx = Transaction.openRoot()) {
            PlayerInventoryWrapper.of(player).drop(ItemResource.of(Item.stick),1,false,true,tx);
            check(trace.isEmpty(),"premature toss");
            tx.commit();
        }
        check(trace.equals(List.of(player.getCommandSenderName())),"committed toss "+trace);
        trace.clear();
        player.setHeldItemStack(new ItemStack(Block.dirt, 3, 0));
        check(player.dropOneItem(false) == null && player.getHeldItemStack().stackSize == 2, "Q toss");
        player.inventory.setItemStack(new ItemStack(Block.dirt, 1, 0));
        player.inventoryContainer.slotClick(-999, 0, 0, false, player);
        check(player.inventory.getItemStack() == null, "cursor toss");
        var item = new EntityItem(player.worldObj, player.posX, player.posY, player.posZ, new ItemStack(Block.dirt,2,0));
        EVENT_BUS.addListener(ItemEntityPickupEvent.Pre.class, event -> {
            if (event.getItemEntity() == item) event.setCanPickup(item.delayBeforeCanPickup == 0 ? TriState.FALSE : TriState.TRUE);
        });
        EVENT_BUS.addListener(ItemEntityPickupEvent.Post.class, event -> {
            if (event.getItemEntity() == item) trace.add("pickup " + event.getOriginalStack().stackSize);
        });
        item.delayBeforeCanPickup = 0;
        item.onCollideWithPlayer(player);
        check(!item.isDead && item.getEntityItem().stackSize == 2, "pickup veto");
        item.delayBeforeCanPickup = 40;
        item.onCollideWithPlayer(player);
        check(item.isDead && trace.equals(List.of("toss 1", "toss 1", "pickup 2")), "items " + trace);
        var output = new InventoryBasic("output", false, 1);
        output.setInventorySlotContents(0, new ItemStack(Block.stone, 5, 0));
        var slot = new SlotFurnace(player, output, 0, 0, 0).setContainer(player.inventoryContainer);
        var amounts = new ArrayList<Integer>();
        EVENT_BUS.addListener(PlayerEvent.ItemSmeltedEvent.class, event -> {
            if (event.getEntity() == player) amounts.add(event.getAmountRemoved());
        });
        slot.onPickupFromSlot(player, slot.decrStackSize(2));
        check(amounts.equals(List.of(2)), "smelting " + amounts);
    }

    private static void growth(WorldServer level) {
        var pos = new BlockPos(12,180,12);
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(CropGrowEvent.Pre.class, event -> {
            if (!pos.equals(event.getPos())) return;
            event.setResult(trace.isEmpty() ? CropGrowEvent.Pre.Result.DO_NOT_GROW : CropGrowEvent.Pre.Result.GROW);
            trace.add("pre");
        });
        EVENT_BUS.addListener(CropGrowEvent.Post.class, event -> {
            if (pos.equals(event.getPos())) trace.add(event.getOriginalState().metadata() + "->" + event.getState().metadata());
        });
        level.setBlock(12,179,12,Block.sand.blockID,0,0);
        level.setBlock(12,179,13,Block.waterStill.blockID,0,0);
        level.setBlock(12,180,12,Block.reed.blockID,0,0);
        try {
            for (float roll : new float[]{0.99F, 0F}) {
                Block.reed.updateTick(level,12,180,12,new Random() {
                    int calls;
                    @Override public float nextFloat() { return calls++ == 0 ? 0 : roll; }
                });
            }
            check(trace.equals(List.of("pre","pre","0->1")), "growth decisions " + trace);
        } finally {
            level.setBlock(12,180,12,0,0,0);
            level.setBlock(12,179,12,0,0,0);
            level.setBlock(12,179,13,0,0,0);
        }
    }

    private static void placement(WorldServer world, ServerPlayer player) {
        var pos = new BlockPos(11,180,11);
        var events = new ArrayList<BlockEvent.EntityMultiPlaceEvent>();
        EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, event -> {
            if (event.getEntity() != player) return;
            check(event instanceof BlockEvent.EntityMultiPlaceEvent, "split placement");
            var multi = (BlockEvent.EntityMultiPlaceEvent)event;
            events.add(multi);
            var snapshots = multi.getReplacedBlockSnapshots();
            check(snapshots.size() == 2 && snapshots.getFirst().getPos().equals(pos)
                    && snapshots.getLast().getPos().equals(pos.above()) && snapshots.getFirst().getState().isAir()
                    && snapshots.getLast().getState().isAir() && event.getPlacedAgainst().getBlock() == Block.stone,
                    "door snapshots");
            if (events.size() == 1) event.setCanceled(true);
        });
        world.setBlock(11,179,11,Block.stone.blockID,0,0);
        // R196 requires a solid two-block hinge support for a west-facing door.
        for (int y = 180; y <= 181; y++) world.setBlock(11,y,10,Block.stone.blockID,0,0);
        Block.doorWood.is_being_placed = true;
        try {
            check(!Block.doorWood.tryPlaceBlock(world,11,180,11,EnumFace.TOP,0,player,true,true,false)
                    && world.isAirBlock(11,180,11) && world.isAirBlock(11,181,11) && events.size() == 1, "door veto " + events.size());
            check(Block.doorWood.tryPlaceBlock(world,11,180,11,EnumFace.TOP,0,player,true,true,false)
                    && world.getBlock(11,181,11) == Block.doorWood && events.size() == 2, "door commit");
        } finally {
            Block.doorWood.is_being_placed = false;
            for (int y = 180; y <= 181; y++) world.setBlock(11,y,10,0,0,0);
            for (int y = 181; y >= 179; y--) world.setBlock(11,y,11,0,0,0);
        }
    }

    private static void extensions(WorldServer level, ServerPlayer player) {
        var entity = (net.neoforged.neoforge.common.extensions.IEntityExtension)player;
        check(entity.isAddedToLevel(), "player not attached");
        var drops = new ArrayList<EntityItem>();
        var old = entity.captureDrops(drops);
        try {
            var dropped = player.dropItemStack(new ItemStack(Item.stick));
            check(drops.size() == 1 && drops.getFirst() == dropped
                    && !containsInstance(level.loadedEntityList, dropped), "drop escaped capture");
            var data = (net.neoforged.neoforge.common.extensions.IEntityExtension)dropped;
            data.getPersistentData().setInteger("test", 19);
            dropped.age = 47000;
            var tag = new NBTTagCompound();
            dropped.writeToNBT(tag);
            data.getPersistentData().setInteger("test", 20);
            var restored = new EntityItem(level);
            restored.readFromNBT(tag);
            check(restored.age == 47000 && ((net.neoforged.neoforge.common.extensions.IEntityExtension)restored)
                    .getPersistentData().getInteger("test") == 19, "item age or entity data lost");
            var tile = new TileEntityChest();
            var extension = (net.neoforged.neoforge.common.extensions.IBlockEntityExtension)tile;
            extension.getPersistentData().setInteger("test", 23);
            var saved = new NBTTagCompound();
            tile.writeToNBT(saved);
            extension.getPersistentData().setInteger("test", 24);
            extension.handleUpdateTag(saved);
            check(extension.getPersistentData().getInteger("test") == 23, "tile data lost");
        } finally {
            check(entity.captureDrops(old) == drops, "nested capture restore");
        }
    }

    private static void toolPlacement(WorldServer world, ServerPlayer player) {
        var pos = new BlockPos(9,180,8);
        var hit = new RaycastCollision(new Raycast(world),9,180,8,EnumFace.TOP,Vec3.createVectorHelper(9.5,181,8.5));
        var original = player.getHeldItemStack();
        var tool = new ItemStack(Item.flintAndSteel);
        player.setHeldItemStack(tool);
        world.setBlock(9,180,8,Block.stone.blockID,0,0);
        world.setBlock(10,180,8,Block.chest.blockID,2,0);
        var chest = (TileEntityChest)world.getBlockTileEntity(10,180,8);
        chest.setInventorySlotContents(0,new ItemStack(Item.stick,7,0));
        ((net.neoforged.neoforge.common.extensions.IBlockEntityExtension)chest).getPersistentData().setInteger("test",42);
        int[] count = {0};
        EVENT_BUS.addListener(BlockEvent.BlockToolModificationEvent.class, event -> {
            if (event.getPlayer() != player || !event.getPos().equals(pos)) return;
            check(event.getItemAbility() == net.neoforged.neoforge.common.ItemAbilities.FIRESTARTER_LIGHT, "fire action");
            if (count[0]++ == 0) { event.setCanceled(true); return; }
            if (count[0] == 2) {
                world.setBlock(10,180,8,Block.dirt.blockID,0,3);
                world.setBlock(10,181,8,Block.stone.blockID,0,2);
                world.setBlockMetadataWithNotify(10,181,8,1,3);
            }
            event.setFinalState(net.minecraft.world.level.block.state.BlockState.of(Block.dirt,0));
        });
        EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, event -> {
            if (event.getEntity() != player || !event.getPos().equals(pos.offset(1,0,0))) return;
            var snapshots = ((BlockEvent.EntityMultiPlaceEvent)event).getReplacedBlockSnapshots();
            check(snapshots.size() == 3 && snapshots.getFirst().getFlags() == 3
                    && snapshots.getFirst().getCurrentState().getBlock() == Block.dirt
                    && snapshots.getFirst().recreateBlockEntity() instanceof TileEntityChest
                    && tool.getItemDamage() == 0, "multi-place preview");
            event.setCanceled(true);
        });
        try {
            for (int i = 0; i < 3; i++) {
                var result = net.neoforged.neoforge.common.ToolUseContext.dispatch(player, hit, 1F);
                boolean commit = i == 2;
                check(count[0] == i+1 && result == (commit ? net.neoforged.neoforge.common.ToolUseResult.SUCCESS
                        : net.neoforged.neoforge.common.ToolUseResult.DENY), "tool result " + result + "/" + count[0]);
                check(world.getBlock(9,180,8) == (commit ? Block.dirt : Block.stone)
                        && world.isAirBlock(10,181,8) && player.getHeldItemStack() == tool
                        && tool.getItemDamage() == (commit ? 1 : 0), "tool state or wear");
                var restored = (TileEntityChest)world.getBlockTileEntity(10,180,8);
                check(restored.getStackInSlot(0).stackSize == 7 && world.getBlockMetadata(10,180,8) == 2
                        && ((net.neoforged.neoforge.common.extensions.IBlockEntityExtension)restored)
                        .getPersistentData().getInteger("test") == 42, "chest rollback");
            }
        } finally {
            player.setHeldItemStack(original);
            var tile = world.getBlockTileEntity(10,180,8);
            if (tile instanceof TileEntityChest c) c.setInventorySlotContents(0,null);
            world.setBlock(10,180,8,0,0,0);
            world.setBlock(10,181,8,0,0,0);
            world.setBlock(9,180,8,0,0,0);
        }
    }
}
