package smoke;

import java.io.*;
import net.neoforged.neoforge.common.world.chunk.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.attachment.AttachmentType;
import com.mojang.serialization.Codec;
import net.neoforged.neoforge.registries.DeferredItem;
import org.moddedmite.fishloader.api.event.ModEvents;
import net.minecraft.*;
import net.minecraft.world.inventory.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.PacketFlow;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.neoforged.neoforge.common.extensions.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.fluid.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.worldgen.game.*;
import org.moddedmite.fishloader.builtin.dimensions.game.*;
import org.moddedmite.fishloader.builtin.highway.game.TerrainPass;

public final class DimensionLive implements ModInitializer {
    private static final DeferredRegister<net.minecraft.world.level.material.Fluid> LIQUIDS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.FLUID,"dimension_live");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("dimension_live");
    private static final java.util.function.Supplier<net.neoforged.neoforge.fluids.BaseFlowingFluid> ACID =
            LIQUIDS.register("acid", () -> new net.neoforged.neoforge.fluids.BaseFlowingFluid(
                    net.minecraft.world.level.material.Fluid.Properties.of(),DimensionLive::acidBlock));
    private static final java.util.function.Supplier<net.minecraft.world.level.block.LiquidBlock> LIQUID =
            BLOCKS.register("acid", () -> new net.minecraft.world.level.block.LiquidBlock(ACID.get()));
    static net.minecraft.world.level.block.LiquidBlock acidBlock() { return LIQUID.get(); }

    static void fluids(World world) {
        var tank=new FluidStacksResourceHandler(1,1000);
        var resource=FluidResource.of(ACID.get());
        var p=new BlockPos(8,215,8);
        tank.set(0,resource,999);
        if (FluidUtil.tryPlaceFluid(tank,world,p,ACID.get())) throw new AssertionError("Partial bucket");
        tank.set(0,resource,1000);
        if (!FluidUtil.tryPlaceFluid(tank,world,p,ACID.get())) throw new AssertionError("Liquid placement");
        var block=acidBlock();
        block.updateTick(world,8,215,8,world.rand);
        if (world.getBlock(8,214,8)!=block || world.getBlockMetadata(8,214,8)!=8
                || FluidUtil.tryPickupFluid(tank,world,p.below())) throw new AssertionError("Falling column");
        if (!FluidUtil.tryPickupFluid(tank,world,p) || tank.getAmountAsInt(0)!=1000)
            throw new AssertionError("Recover liquid");
        block.updateTick(world,8,214,8,world.rand);
        if (!world.isAirBlock(8,214,8)) throw new AssertionError("Liquid decay");
        world.setBlock(8,214,8,Block.stone.blockID,0,3);
        if (!FluidUtil.tryPlaceFluid(tank,world,p,ACID.get())) throw new AssertionError("Second source");
        block.updateTick(world,8,215,8,world.rand);
        world.setBlock(10,215,8,Block.obsidian.blockID,0,3);
        for (var q : List.of(p.offset(1,0,0),p.offset(-1,0,0),p.offset(0,0,1),p.offset(0,0,-1))) {
            if (world.getBlock(q.getX(),215,q.getZ())!=block || world.getBlockMetadata(q.getX(),215,q.getZ())!=1)
                throw new AssertionError("Horizontal flow "+q);
        }
        block.updateTick(world,9,215,8,world.rand);
        if (world.getBlock(9,215,8)!=Block.cobblestone) throw new AssertionError("Contact conversion");
        if (!FluidUtil.tryPickupFluid(tank,world,p)) throw new AssertionError("Source after reaction");
        for (var q : List.of(p.offset(1,0,0),p.offset(-1,0,0),p.offset(0,0,1),p.offset(0,0,-1)))
            world.setBlockToAir(q.getX(),215,q.getZ());
        world.setBlockToAir(10,215,8);
        world.setBlockToAir(8,214,8);
        world.setBlock(8,215,8,block.blockID,ACID.get().getPour().metadata(),3);
        tank.set(0,resource,0);
        if (FluidUtil.tryPickupFluid(tank,world,p)) throw new AssertionError("Collectible temporary pour");
        block.updateTick(world,8,215,8,world.rand);
        block.updateTick(world,8,215,8,world.rand);
        if (!world.isAirBlock(8,215,8)) throw new AssertionError("Temporary pour persisted");
        world.setBlockToAir(8,214,8);
        System.out.println("Liquid column verified");
    }

    private static final DeferredRegister<Attribute> STATS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.ATTRIBUTE, "dimension_live");
    public static final net.neoforged.neoforge.registries.DeferredHolder<Attribute, Attribute> GUARD =
            STATS.register("guard", id -> new RangedAttribute(id.toString(), 0, 0, 16).setShouldWatch(true));
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("dimension_live");
    public static final DeferredItem<Item> TOKEN = ITEMS.registerSimpleItem("token", p -> p.stacksTo(16));
    private static final Map<Identifier,NoiseBasedChunkGenerator<BlockState>> generators = new HashMap<>();

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "dimension_live");
    public static final java.util.function.Supplier<AttachmentType<Integer>> MARKER =
            TYPES.register("marker", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("value")).copyOnDeath()
                    .sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    public static final java.util.function.Supplier<AttachmentType<Integer>> PRIVATE =
            TYPES.register("private", () -> AttachmentType.builder(() -> 0)
                    .sync((holder, player) -> holder == player, net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());
    private static final java.util.function.Supplier<AttachmentType<Integer>> TEMP =
            TYPES.register("temporary", () -> AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT.fieldOf("value")).build());

    private static final java.util.function.Supplier<AttachmentType<SimpleEnergyHandler>> BATTERY =
            TYPES.register("battery", () -> AttachmentType.serializable(() -> new SimpleEnergyHandler(1000)).build());
    private static final java.util.function.Supplier<AttachmentType<FluidStacksResourceHandler>> TANKS =
            TYPES.register("tanks", () -> AttachmentType.serializable(() -> new FluidStacksResourceHandler(2, 2000)).build());
    private static final java.util.function.Supplier<AttachmentType<ItemStacksResourceHandler>> INVENTORY =
            TYPES.register("inventory", () -> AttachmentType.serializable(() -> new ItemStacksResourceHandler(4)).build());

    private static final EntityCapability<Integer, Void> PLAYER_MARKER =
            EntityCapability.createVoid(Identifier.parse("dimension_live:marker"), Integer.class);
    private static final BlockCapability<String, Direction> FURNACE_SIDE =
            BlockCapability.createSided(Identifier.parse("dimension_live:side"), String.class);

    private static int queries;
    private static final ItemStacksResourceHandler machine = new ItemStacksResourceHandler(1);

    private static void transfers(World world, ServerPlayer player) {
        var level = (ILevelExtension) world;
        var item = ItemResource.of(Item.ingotCopper);
        var slot = new ResourceHandlerSlot(machine, 0, 8, 18);
        var menu = new Container(player) {
            { addSlotToContainer(slot); }
            public boolean canInteractWith(EntityPlayer who) { return who == player; }
        };
        slot.setLocked(true);
        if (!menu.slot_was_locked_this_tick || slot.canTakeStack(player) || slot.isItemValid(item.toStack())
                || slot.decrStackSize(1) != null) throw new AssertionError("Locked menu slot");
        slot.setLocked(false);
        var playerView = Capabilities.Item.ENTITY.getCapability(player, null);
        if (playerView.size() != player.inventory.getSizeInventory()
                || Capabilities.Item.ENTITY_AUTOMATION.getCapability(player, Direction.DOWN) != null)
            throw new AssertionError("Player automation");
        var cart = new EntityMinecartChest(world);
        if (Capabilities.Item.ENTITY_AUTOMATION.getCapability(cart, Direction.UP).size() != cart.getSizeInventory())
            throw new AssertionError("Cart automation");
        var pos = new BlockPos(8, 192, 8);
        world.setBlock(8, 192, 8, Block.chest.blockID, 0, 2);
        var chest = level.getCapability(Capabilities.Item.BLOCK, pos, Direction.UP);
        int single = chest.size();
        world.setBlock(9, 192, 8, Block.chest.blockID, 0, 2);
        if (single == 0 || chest.size() != single * 2) throw new AssertionError("Double chest");
        try (var tx = Transaction.openRoot()) {
            var other = level.getCapability(Capabilities.Item.BLOCK, pos.offset(1,0,0), Direction.DOWN);
            if (chest.insert(item, 1, tx) != 1 || other.extract(item, 1, tx) != 1)
                throw new AssertionError("Shared chest journals");
        }
        world.setBlock(9, 192, 8, 0, 0, 2);
        if (chest.size() != single) throw new AssertionError("Chest split");
        world.setBlock(8, 192, 8, Block.furnaceIdle.blockID, 2, 2);
        var bottom = level.getCapability(Capabilities.Item.BLOCK, pos, Direction.DOWN);
        var furnace = (TileEntityFurnace) world.getBlockTileEntity(8,192,8);
        furnace.setInventorySlotContents(2, item.toStack(2));
        try (var tx = Transaction.openRoot()) {
            if (bottom.extract(item, 1, tx) != 1 || furnace.getStackInSlot(2).stackSize != 2
                    || bottom.insert(0, item, 1, tx) != 0) throw new AssertionError("Furnace simulation");
        }
        if (bottom.getAmountAsInt(0) != 2) throw new AssertionError("Furnace rollback");
        world.setBlock(8, 191, 8, Block.hopperBlock.blockID, 0, 2);
        var hopper = (TileEntityHopper) world.getBlockTileEntity(8,191,8);
        var xpBox = AxisAlignedBB.getAABBPool().getAABB(8,192,7,9,193,8);
        int priorOrbs = world.getEntitiesWithinAABB(EntityXPOrb.class, xpBox).size();
        if (!hopper.updateHopper() || !hopper.isCoolingDown() || hopper.updateHopper()
                || bottom.getAmountAsInt(0) != 1 || !item.matches(hopper.getStackInSlot(0)))
            throw new AssertionError("Hopper pull");
        if (world.getEntitiesWithinAABB(EntityXPOrb.class, xpBox).size() != priorOrbs + 1)
            throw new AssertionError("Expected one furnace XP orb");
        furnace.setInventorySlotContents(2, null);
        world.setBlock(8, 192, 8, 0, 0, 2);
        world.setBlock(8, 190, 8, Block.stone.blockID, 0, 2);
        hopper.setTransferCooldown(0);
        if (!hopper.updateHopper() || machine.getAmountAsInt(0) != 1 || hopper.getStackInSlot(0) != null)
            throw new AssertionError("Hopper to capability " + machine.getAmountAsInt(0) + " " + hopper.getStackInSlot(0));
        int before = queries;
        hopper.setTransferCooldown(0);
        hopper.updateHopper();
        if (before != 1 || queries != before) throw new AssertionError("Hopper cache " + queries);
        level.invalidateCapabilities(new BlockPos(8,190,8));
        hopper.updateHopper();
        if (queries != before + 1) throw new AssertionError("Hopper invalidation");
        world.setBlock(8, 191, 8, Block.dropper.blockID, 0, 2);
        var dropper = (TileEntityDispenser) world.getBlockTileEntity(8,191,8);
        dropper.setInventorySlotContents(0, item.toStack());
        world.setBlockMetadataWithNotify(8,191,8,0,2);
        Block.dropper.updateTick(world,8,191,8, world.rand);
        if (machine.getAmountAsInt(0) != 2 || dropper.getStackInSlot(0) != null)
            throw new AssertionError("Dropper to capability");
        world.setBlock(8,190,8,Block.dispenser.blockID,2,2);
        dropper.setInventorySlotContents(0, item.toStack());
        Block.dropper.updateTick(world,8,191,8,world.rand);
        if (!item.matches(dropper.getStackInSlot(0))
                || ((IInventory) world.getBlockTileEntity(8,190,8)).getStackInSlot(0) != null)
            throw new AssertionError("Denied transfer bypassed via legacy inventory");
        dropper.setInventorySlotContents(0, null);
        world.setBlock(8,191,8,0,0,2);
        world.setBlock(8,190,8,0,0,2);
    }

    public static void clones(net.minecraft.server.MinecraftServer server) {
        var world = server.worldServerForDimension(0);
        var local = new org.moddedmite.fishloader.builtin.highway.game.ClientAttachmentFile();
        local.bind(java.nio.file.Path.of("."), "probe");
        local.get().setData(MARKER, 77);
        local.get().setData(TEMP, 33);
        local.close();
        var reopened = new org.moddedmite.fishloader.builtin.highway.game.ClientAttachmentFile();
        reopened.bind(java.nio.file.Path.of("."), "probe");
        if (reopened.get().hasData(MARKER) || reopened.get().getData(TEMP) != 33)
            throw new AssertionError("Client session filtering");
        reopened.close();
        var original = new ServerPlayer(server, world, "AttachProbe", new ItemInWorldManager(world));
        if (Boolean.getBoolean("probe.craftingReload")) checkCraftingReload(original);
        checkMemoryPayload(original);
        gameplay(world,original);
        original.setData(MARKER, 7);
        original.setData(TEMP, 8);
        if (!Integer.valueOf(7).equals(((IEntityExtension) (Object) original).getCapability(PLAYER_MARKER)))
            throw new AssertionError("Player capability");
        transfers(world, original);
        world.setBlock(8, 199, 8, Block.sand.blockID, 0, 2);
        var info = new BlockBreakInfo(world, 8, 199, 8);
        var before = new java.util.HashSet<>(world.loadedEntityList);
        Block.dropBlockAsEntityItem(Block.sand, info);
        int sticks = 0;
        for (Object entity : world.loadedEntityList) {
            if (before.contains(entity) || !(entity instanceof EntityItem drop)) continue;
            if (drop.getEntityItem().getItem() != Item.stick) throw new AssertionError("Original sand leaked");
            sticks += drop.getEntityItem().stackSize;
            drop.setDead();
        }
        world.setBlockToAir(8, 199, 8);
        if (sticks != 1) throw new AssertionError("Native sand replacement " + sticks);
        System.out.println("Native loot modifiers verified");
        var level = (ILevelExtension) world;
        var pos = new BlockPos(8, 190, 8);
        int[] notices = {0};
        var far = new BlockPos(-160000, 64, 160000);
        var unloaded = BlockCapabilityCache.create(FURNACE_SIDE, world, far, Direction.NORTH);
        if (unloaded.getCapability() != null || world.blockExists(far.getX(), far.getY(), far.getZ()))
            throw new AssertionError("Cache loaded remote chunk");
        var once = BlockCapabilityCache.create(FURNACE_SIDE, world, pos, Direction.DOWN,
                () -> false, () -> { throw new AssertionError("Invalid listener received notification"); });
        once.getCapability();
        level.invalidateCapabilities(pos);
        try {
            once.getCapability();
            throw new AssertionError("Invalid cache accepted query");
        } catch (IllegalStateException expected) {}
        var cache = BlockCapabilityCache.create(FURNACE_SIDE, world, pos, Direction.UP,
                () -> true, () -> notices[0]++);
        world.getChunkFromChunkCoords(0, 0);
        if (cache.getCapability() != null) throw new AssertionError("Expected empty cache");
        world.setBlock(8, 190, 8, Block.furnaceIdle.blockID, 0, 2);
        if (!"UP".equals(level.getCapability(FURNACE_SIDE, pos, Direction.UP))
                || !"DOWN".equals(level.getCapability(FURNACE_SIDE, pos,
                        BlockState.of(Block.furnaceIdle, 0), world.getBlockTileEntity(8, 190, 8), Direction.DOWN)))
            throw new AssertionError("Furnace capability");
        if (notices[0] != 1 || !"UP".equals(cache.getCapability())) throw new AssertionError("Placement cache");
        level.invalidateCapabilities(pos);
        level.invalidateCapabilities(pos);
        if (notices[0] != 2 || !"UP".equals(cache.getCapability())) throw new AssertionError("Manual invalidation");
        world.setBlockMetadataWithNotify(8, 190, 8, world.getBlockMetadata(8, 190, 8) ^ 1, 2);
        if (notices[0] != 3 || !"UP".equals(cache.getCapability())) throw new AssertionError("Metadata cache");
        world.setBlockTileEntity(8, 190, 8, new TileEntityFurnace());
        if (notices[0] != 4 || !"UP".equals(cache.getCapability())) throw new AssertionError("Tile cache");
        world.setBlock(8, 190, 8, 0, 0, 2);
        if (notices[0] != 5 || cache.getCapability() != null) throw new AssertionError("Removal cache");
        if (level.getCapability(FURNACE_SIDE, pos, Direction.UP) != null)
            throw new AssertionError("Removed furnace capability");
        for (boolean keep : new boolean[]{false, true}) {
            var next = new ServerPlayer(server, world, "AttachProbe", new ItemInWorldManager(world));
            next.clonePlayer(original, keep);
            if (next.getData(MARKER) != 7 || next.hasData(TEMP) != keep || keep && next.getData(TEMP) != 8)
                throw new AssertionError("Attachment clone keep=" + keep);
        }
    }

    private static void gameplay(World world,ServerPlayer player) {
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        var stand = new TileEntityBrewingStand();
        stand.setWorldObj(world);
        int[] attempts = {0};
        bus.addListener(net.neoforged.neoforge.event.brewing.PotionBrewEvent.Pre.class, e -> {
            if (e.getStand() == stand && attempts[0]++ == 0) e.setCanceled(true);
        });
        stand.setInventorySlotContents(0,new ItemStack(Item.potion,1,0));
        stand.setInventorySlotContents(3,new ItemStack(Item.stick));
        for (int i=0;i<7;i++) stand.updateEntity();
        if (attempts[0]!=1 || stand.getStackInSlot(3)==null || stand.getStackInSlot(0).getItem()!=Item.potion)
            throw new AssertionError("Cancelled brew consumed inputs or looped "+attempts[0]);
        stand.setInventorySlotContents(1,new ItemStack(Item.potion,1,0));
        for (int i=0;i<3;i++) stand.updateEntity();
        if (attempts[0]!=2 || stand.getStackInSlot(3)!=null || stand.getStackInSlot(0).getItem()!=Item.ingotIron
                || stand.getStackInSlot(1).getItem()!=Item.ingotIron) throw new AssertionError("Brew batch");

        world.setBlock(8,200,8,Block.stone.blockID,0,2);
        world.setBlock(8,201,8,Block.anvil.blockID,0,2);
        player.setPosition(8,201,9);
        var connection = new MemoryConnection(null,null);
        connection.pairWith(new MemoryConnection(null,new NetHandler() {
            public boolean isServerHandler() { return false; }
            public INetworkManager getNetManager() { return connection.getPairedConnection(); }
        }));
        player.playerNetServerHandler = new NetServerHandler(player.mcServer,connection,player);
        var vanilla = new TileEntityBrewingStand();
        vanilla.setWorldObj(world);
        vanilla.setInventorySlotContents(0,new ItemStack(Item.potion,1,0));
        vanilla.setInventorySlotContents(3,new ItemStack(Item.netherStalkSeeds));
        vanilla.updateEntity();
        vanilla.setInventorySlotContents(1,new ItemStack(Item.potion,1,0));
        vanilla.updateEntity();
        if (vanilla.getBrewTime()!=399) throw new AssertionError("Refill reset "+vanilla.getBrewTime());

        var running = new TileEntityBrewingStand();
        running.setWorldObj(world);
        running.setInventorySlotContents(0,new ItemStack(Item.potion,1,0));
        running.setInventorySlotContents(3,new ItemStack(Item.stick));
        running.updateEntity();
        running.updateEntity();
        var inProgress = new NBTTagCompound();
        running.writeToNBT(inProgress);
        var resumed = new TileEntityBrewingStand();
        resumed.readFromNBT(inProgress);
        resumed.setWorldObj(world);
        resumed.updateEntity();
        if (resumed.getStackInSlot(0).getItem()!=Item.ingotIron) throw new AssertionError("Brew resume");
        var tag = new NBTTagCompound();
        stand.writeToNBT(tag);
        var restored = new TileEntityBrewingStand();
        restored.readFromNBT(tag);
        restored.setWorldObj(world);
        int[] claims = {0}, posts = {0};
        bus.addListener(net.neoforged.neoforge.event.brewing.PlayerBrewedPotionEvent.class,e -> {
            if (e.getEntity()==player) claims[0]++;
        });
        var bottles = new ContainerBrewingStand(player,restored);
        player.openContainer = bottles;
        bottles.transferStackInSlot(player,0);
        restored.decrStackSize(1,1);
        restored.setInventorySlotContents(1,new ItemStack(Item.ingotIron));
        bottles.transferStackInSlot(player,1);
        if (claims[0]!=1) throw new AssertionError("Brew claim count "+claims[0]);
        var menu = new ContainerRepair(player,8,201,8);
        int xp = player.experience;
        bus.addListener(net.neoforged.neoforge.event.entity.player.AnvilCraftEvent.Post.class,e -> {
            if (e.getEntity()==player && e.getMaterialCost()==1) posts[0]++;
        });
        player.openContainer = menu;
        bus.addListener(net.neoforged.neoforge.event.AnvilUpdateEvent.class,e -> {
            if (e.getEntity()!=player || e.getRight()==null || e.getRight().getItem()!=Item.ingotIron) return;
            e.setOutput(e.getLeft().copy().setItemDamage(0));
            e.setMaterialCost(1);
            e.setRemainder(new ItemStack(Item.glassBottle));
        });
        bus.addListener(net.neoforged.neoforge.event.entity.player.AnvilCraftEvent.class,e -> {
            if (e.getEntity()==player && attempts[0]++==2) e.setCanceled(true);
        });
        menu.getSlot(0).putStack(new ItemStack(Item.fishingRodIron).setItemDamage(1));
        menu.getSlot(1).putStack(stand.getStackInSlot(0));
        menu.updateRepairOutput();
        menu.slotClick(2,0,0,false,player);
        if (menu.getSlot(2).getStack()==null || player.inventory.getItemStack()!=null || attempts[0]!=3)
            throw new AssertionError("Anvil cancellation "+attempts[0]);
        menu.slotClick(2,0,0,false,player);
        if (menu.getSlot(0).getStack()!=null || menu.getSlot(1).getStack().getItem()!=Item.glassBottle
                || player.inventory.getItemStack().getItemDamage()!=0) throw new AssertionError("Anvil commit");
        player.inventory.setItemStack(null);
        menu.getSlot(1).putStack(null);
        menu.getSlot(0).putStack(new ItemStack(Item.fishingRodIron).setItemDamage(1));
        menu.getSlot(1).putStack(new ItemStack(Item.ingotIron));
        menu.updateRepairOutput();
        var inventory = player.inventory.mainInventory.clone();
        for (int i=0;i<inventory.length;i++) player.inventory.mainInventory[i] = new ItemStack(Item.stick,64);
        if (menu.transferStackInSlot(player,2)!=null || menu.getSlot(0).getStack()==null || posts[0]!=1)
            throw new AssertionError("Full inventory anvil");
        System.arraycopy(inventory,0,player.inventory.mainInventory,0,inventory.length);
        menu.slotClick(2,0,1,false,player);
        if (posts[0]!=2 || player.experience!=xp || menu.getSlot(0).getStack()!=null
                || menu.getSlot(1).getStack().getItem()!=Item.glassBottle) throw new AssertionError("Anvil shift "+posts[0]);
        menu.getSlot(1).putStack(null);
        player.openContainer = player.inventoryContainer;
        player.setHeldItemStack(new ItemStack(Item.fishingRodIron));
        var hook = new EntityFishHook(world,player);
        bus.addListener(net.neoforged.neoforge.event.entity.player.ItemFishedEvent.class,e -> {
            if (e.getHookEntity()==hook) { e.setRodDamage(4); e.setCanceled(true); }
        });
        try {
            var bite = EntityFishHook.class.getDeclaredField("ticksCatchable");
            bite.setAccessible(true);
            bite.setInt(hook,10);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        if (hook.catchFish()!=4 || player.fishEntity!=null) throw new AssertionError("Fish cancellation");
        var replacement = new EntityFishHook(world,player);
        bus.addListener(net.neoforged.neoforge.event.entity.player.ItemFishedEvent.class,e -> {
            if (e.getHookEntity()!=replacement) return;
            e.getDrops().clear();
            e.getDrops().add(new ItemStack(Item.stick));
            e.damageRodBy(3);
            e.setExperience(0);
        });
        try {
            var bite = EntityFishHook.class.getDeclaredField("ticksCatchable");
            bite.setAccessible(true);
            bite.setInt(replacement,10);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        if (replacement.catchFish()!=3 || player.fishEntity!=null) throw new AssertionError("Fish replacement");
        player.setHeldItemStack(null);
        player.playerNetServerHandler = null;
        world.setBlockToAir(8,201,8);
        world.setBlockToAir(8,200,8);
        System.out.println("Gameplay brew and anvil verified");
    }

    private static void checkCraftingReload(ServerPlayer player) {
        var server = player.mcServer;
        var players = server.getConfigurationManager().playerEntityList;
        var menu = (MITEContainerCrafting)player.inventoryContainer;
        var slot = (SlotCrafting)menu.getSlot(0);
        var token = (org.moddedmite.fishloader.builtin.highway.game.NativeRecipes.Access)TOKEN.get();
        float difficulty = token.highway$difficulty();
        try {
            TOKEN.get().setCraftingDifficultyAsComponent(2.0F);
            var root = java.nio.file.Path.of(server.getFolderName(), "datapacks", "crafting", "data", "dimension_live", "recipe");
            var recipe = java.nio.file.Files.createDirectories(root).resolve("probe.json");
            menu.craft_matrix.setInventorySlotContents(0, new ItemStack(TOKEN.get()));
            if (slot.getStack() != null) throw new AssertionError("Unexpected initial result");
            players.add(player);
            java.nio.file.Files.writeString(recipe, """
                    {"type":"minecraft:crafting_shapeless","ingredients":["dimension_live:token"],
                     "result":{"id":"minecraft:stick"}}
                    """);
            ReloadChecks.reload(server);
            if (slot.getStack() == null || slot.getStack().getItem() != Item.stick || slot.crafting_result == null)
                throw new AssertionError("Open crafting window did not refresh");
            var cached = slot.crafting_result.recipe;
            var detached = new ContainerPlayer(player);
            detached.craft_matrix.setInventorySlotContents(0, new ItemStack(TOKEN.get()));
            var stale = (SlotCrafting)detached.getSlot(0);
            if (stale.crafting_result == null) throw new AssertionError("Missing detached result");
            ReloadChecks.reload(server);
            if (slot.crafting_result.recipe != cached) throw new AssertionError("Rebuilt unchanged recipe");
            java.nio.file.Files.writeString(recipe, """
                    {"type":"minecraft:crafting_shaped","pattern":["T"],"key":{"T":"dimension_live:token"},
                     "result":{"id":"minecraft:stick"}}
                    """);
            ReloadChecks.reload(server);
            if (slot.crafting_result.recipe == cached || slot.crafting_result.recipe != menu.getRecipe())
                throw new AssertionError("Kept stale recipe with an equivalent output");
            if (stale.canTakeStack(player)) throw new AssertionError("Accepted stale crafting version");
            java.nio.file.Files.delete(recipe);
            ReloadChecks.reload(server);
            if (slot.getStack() != null || slot.crafting_result != null || menu.getRecipe() != null)
                throw new AssertionError("Deleted recipe left a crafting result");
            menu.craft_matrix.setInventorySlotContents(0, null);
            System.out.println("Open crafting menu reload verified");
        } catch (Exception error) {
            throw new AssertionError("Crafting reload", error);
        } finally {
            players.remove(player);
            token.highway$restore(token.highway$product(), difficulty);
        }
    }

    public static void structureModifiers(World world, int y) {
        var provider = world.getChunkProvider();
        for (int x : new int[]{15,16}) {
            var animals = provider.getPossibleCreatures(EnumCreatureType.animal,x,y,8);
            if (animals.size() != 1 || !(animals.getFirst() instanceof SpawnListEntry e)
                    || e.entityClass != EntityCow.class || e.minGroupCount != 3 || e.maxGroupCount != 4)
                throw new AssertionError("Structure override " + x + " " + animals);
            if (!provider.getPossibleCreatures(EnumCreatureType.ambient,x,y,8).isEmpty())
                throw new AssertionError("Empty override fell back to biome");
            if (!provider.getPossibleCreatures(EnumCreatureType.monster,x,y,8)
                    .equals(BiomeGenBase.plains.getSpawnableList(EnumCreatureType.monster)))
                throw new AssertionError("Clear did not restore biome");
            if (!provider.getPossibleCreatures(EnumCreatureType.animal,x,y+1,8).stream()
                    .anyMatch(v -> ((SpawnListEntry)v).entityClass == EntityPig.class))
                throw new AssertionError("Structure override leaked outside bounds");
        }
        int loaded = provider.getLoadedChunkCount();
        provider.getPossibleCreatures(EnumCreatureType.animal,90000,y,90000);
        if (provider.getLoadedChunkCount() != loaded) throw new AssertionError("Spawn lookup generated a chunk");
        System.out.println("Structure modifiers verified " + world.getDimensionId() + " y=" + y);
    }

    public static void biomeModifiers(World world) {
        boolean nativeWorld = world.getDimensionId() == 0;
        boolean pig = false, cow = false;
        for (Object candidate : world.getChunkProvider().getPossibleCreatures(EnumCreatureType.animal, 8, 75, 8)) {
            var entry = (SpawnListEntry)candidate;
            if (entry.entityClass == EntityPig.class && entry.minGroupCount == 6 && entry.maxGroupCount == 7) pig = true;
            if (entry.entityClass == EntityCow.class && (!nativeWorld || entry.minGroupCount == 9)) cow = true;
        }
        if (pig == nativeWorld || cow != nativeWorld) throw new AssertionError("Biome spawn isolation " + world.getDimensionId());
        if (nativeWorld) {
            var hut = List.of(new SpawnListEntry(EntityWitch.class,1,1,1));
            if (!org.moddedmite.fishloader.builtin.highway.game.StructureRules.hut(BiomeGenBase.swampland,hut).isEmpty())
                throw new AssertionError("Swamp hut removal");
            for (int x = 0; x <= 1; x++) for (int z = 0; z <= 1; z++)
                world.getChunkFromChunkCoords(x,z);
            if (!world.getChunkFromChunkCoords(0,0).isTerrainPopulated) throw new AssertionError("Undecorated chunk");
            int gold = 0;
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
                for (int y = 16; y <= 28; y++) if (world.getBlockId(x,y,z) == Block.blockGold.blockID) gold++;
            if (gold == 0) throw new AssertionError("Missing native ore");
            System.out.println("Native ore verified " + gold);
        }
        System.out.println("Biome modifiers verified " + world.getDimensionId());
    }

    private static final BlockPos MACHINE = new BlockPos(-8, 180, 8);
    private static final TicketController LOADER = new TicketController(Identifier.parse("dimension_live:machine"),
            (level, helper) -> helper.removeAllTickets(MACHINE.above()));

    private static void tickets(WorldServer level, boolean reload) {
        if (ForcedChunkManager.requests(level).size() != (reload ? 1 : 0)) throw new AssertionError("Restored tickets");
        if (LOADER.forceChunk(level, MACHINE, -1, 0, true, false) == reload
                || LOADER.forceChunk(level, MACHINE, -1, 0, true, false)) throw new AssertionError("Duplicate ticket");
        LOADER.forceChunk(level, MACHINE.above(), -1, 0, true, true);
        try (var lease = LOADER.acquire(level, 0, 0, 0, false)) {
            if (ForcedChunkManager.residentCount(level) != 30 || ForcedChunkManager.targets(level,true).size() != 1)
                throw new AssertionError("Overlapping tickets");
        }
        if (ForcedChunkManager.residentCount(level) != 25) throw new AssertionError("Lease close");
        int online = level.playerEntities.size();
        var player = FakePlayerFactory.getMinecraft(level);
        if (!player.isFakePlayer() || player != FakePlayerFactory.getMinecraft(level) || level.playerEntities.size() != online)
            throw new AssertionError("Fake player identity");
        player.setPosition(-8,181,8);
        level.setBlock(-8,180,8,Block.dirt.blockID,0,2);
        if (!player.harvest(MACHINE) || !level.isAirBlock(-8,180,8)) throw new AssertionError("Fake harvest");
        int[] breaks = {0};
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.level.block.BreakBlockEvent.class, event -> {
            if (event.getPlayer() == player) { breaks[0]++; event.setCanceled(true); }
        });
        level.setBlock(-8,180,8,Block.dirt.blockID,0,2);
        var returned = new ArrayList<ItemStack>();
        if (player.operate(MACHINE.above(), new ItemStack(Item.ingotCopper), p -> p.harvest(MACHINE), returned::add)
                || breaks[0] != 1 || level.isAirBlock(-8,180,8) || returned.size() != 1 || player.getHeldItemStack() != null)
            throw new AssertionError("Cancelled machine harvest");
        level.setBlockToAir(-8,180,8);
        if (reload) {
            LOADER.forceChunk(level, MACHINE, -1, 0, false, false);
            LOADER.forceChunk(level, MACHINE.above(), -1, 0, false, true);
            if (ForcedChunkManager.hasForcedChunks(level)) throw new AssertionError("Leaked tickets");
        } else LOADER.acquire(level, -1, 0, 0, false);
        System.out.println("Ticket probe verified reload=" + reload);
    }

    public static void compare(World world, Chunk chunk, boolean reload) {
        if (world.getDimensionId() == 3) tickets((WorldServer)world, reload);
        int id = world.getDimensionId();
        if (!reload) {
            try (var tx = Transaction.openRoot()) {
                world.getData(BATTERY).insert(id * 10, tx);
                world.getData(TANKS).insert(1, FluidResource.of(Fluids.WATER), id * 100, tx);
                chunk.getData(INVENTORY).insert(2, ItemResource.of(Item.ingotCopper), id, tx);
                tx.commit();
            }
        }
        if (world.getData(BATTERY).getAmountAsInt() != id * 10
                || world.getData(TANKS).getAmountAsInt(1) != id * 100
                || !world.getData(TANKS).getResource(1).is(Fluids.WATER)
                || chunk.getData(INVENTORY).getAmountAsInt(2) != id
                || !chunk.getData(INVENTORY).getResource(2).is(Item.ingotCopper))
            throw new AssertionError("Transfer attachment persistence " + id);
        if (!reload && id == 3) world.getSessionData().setData(MARKER, 91);
        if (world.getSessionData().getData(MARKER) != 91) throw new AssertionError("Session persistence");
        if (reload) {
            if (world.getData(MARKER) != id || chunk.getData(MARKER) != id + 10)
                throw new AssertionError("Attachment reload " + id);
        } else {
            if (world.hasData(MARKER) || chunk.hasData(MARKER)) throw new AssertionError("Shared attachments");
            world.setData(MARKER, id);
            chunk.setData(MARKER, id + 10);
        }
        var key = Dimensions.layout().keys().get(world.getDimensionId());
        var generator = generators.get(key);
        var expected = new BlockState[65536];
        Arrays.fill(expected,BlockState.AIR);
        generator.generate(0,0,(x,y,z,state) -> expected[(z*16+x)*256+y] = state);
        var terrain = new TerrainPass.Terrain(chunk);
        for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
            int top = 0;
            for (int y=0;y<256;y++) {
                var state = expected[(z*16+x)*256+y];
                if (reload && x==8 && z==8 && y==160) { top=161; continue; }
                if (!terrain.get(x,y,z).equals(state))
                    throw new AssertionError("Block mismatch "+key+" "+x+","+y+","+z);
                if (!state.isAir()) top=y+1;
            }
            if (chunk.getHeightValue(x,z)!=top) throw new AssertionError("Height "+key+" "+chunk.getHeightValue(x,z)+" expected "+top);
            if (chunk.getSavedLightValue(EnumSkyBlock.Sky,x,200,z)!=15) throw new AssertionError("Skylight "+key);
            if ((chunk.getBiomeArray()[z*16+x]&255)!=BiomeGenBase.plains.biomeID) throw new AssertionError("Biome "+key);
        }
        System.out.println("Dimension comparison "+key+" "+generator.lastGeneration().orElseThrow());
    }

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(
            net.minecraft.core.registries.Registries.MENU, "dimension_live");
    static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<ProbeMenu>> MENU =
            MENUS.register("probe", () -> IMenuTypeExtension.create((id, inv, buf) -> {
                if (buf.readVarInt() != -37) throw new AssertionError("Extra menu data");
                return new ProbeMenu(id, inv);
            }));
    public static final class ProbeMenu extends AbstractContainerMenu {
        public final DataSlot value = addDataSlot(DataSlot.standalone());
        ProbeMenu(int id, InventoryPlayer inv) {
            super(MENU.get(), id, inv);
            addSlot(new Slot(new InventoryBasic("probe", false, 1), 0, 8, 8));
            if (inv.player instanceof ServerPlayer) {
                getSlot(0).putStack(new ItemStack(TOKEN.get()));
                value.set(70000);
            }
        }
        public boolean stillValid(EntityPlayer viewer) { return true; }
        public ItemStack quickMoveStack(EntityPlayer viewer, int index) { return null; }
        public boolean clickMenuButton(EntityPlayer viewer, int button) {
            if (button != 17 || value.get() != 70000) throw new AssertionError("Menu button");
            value.set(-1);
            return true;
        }
    }
    private static boolean openedMenus;
    private static boolean reloaded;
    private static int stage = Boolean.getBoolean("probe.reload") ? 3 : 0;
    public static void travel(net.minecraft.server.MinecraftServer server) {
        var dir = java.nio.file.Path.of(System.getProperty("probe.liveDir"));
        if (java.nio.file.Files.exists(dir.resolve("stop"))) { server.initiateShutdown(); return; }
        if (java.nio.file.Files.exists(dir.resolve("missing"))) return;
        var manager = server.getConfigurationManager();
        if (manager.playerEntityList.isEmpty() || stage>=4) return;
        var player = manager.getPlayerForUsername("LampProbe");
        if (player==null) return;
        if (stage==0 && !java.nio.file.Files.exists(dir.resolve("together"))) return;
        if (stage==1 && !java.nio.file.Files.exists(dir.resolve("separated"))) return;
        if (!java.nio.file.Files.exists(dir.resolve("seen-"+stage))) return;
        var ridge = Identifier.parse("probe:ridge");
        var basin = Identifier.parse("probe:basin");
        java.util.function.BiPredicate<ServerPlayer,Identifier> allow = (p,k) -> true;
        var at = new PlayerTravel.Position(8.5,161,8.5);
        var previous = player.worldObj;
        if (stage==0) {
            var level = (WorldServer) previous;
            var observer = manager.getPlayerForUsername("BasinProbe");
            if (!openedMenus) {
                for (var viewer : List.of(player, observer))
                    ((IPlayerExtension)(Object)viewer).openMenu(new net.minecraft.world.MenuProvider() {
                        public String getDisplayName() { return "Probe"; }
                        public ProbeMenu createMenu(int id, InventoryPlayer inv, EntityPlayer user) {
                            return new ProbeMenu(id, inv);
                        }
                        public void writeClientSideData(AbstractContainerMenu menu, net.minecraft.network.RegistryFriendlyByteBuf buf)
                                throws IOException { buf.writeVarInt(-37); }
                    }).orElseThrow();
                openedMenus = true;
                return;
            }
            if (player.openContainer instanceof ProbeMenu || observer.openContainer instanceof ProbeMenu) return;
            if (!reloaded) {
                try {
                    var data = java.nio.file.Path.of(server.getFolderName(),"datapacks","reload","data","dimension_live");
                    java.nio.file.Files.writeString(java.nio.file.Files.createDirectories(data.resolve("tags/item")).resolve("live.json"),
                            "{\"values\":[\"mite:copper_ingot\"]}");
                    java.nio.file.Files.writeString(java.nio.file.Files.createDirectories(data.resolve("recipe")).resolve("live.json"), """
                            {"type":"minecraft:crafting_shapeless","ingredients":[{
                                "fish:ingredient_type":"fish:difference",
                                "base":"#dimension_live:live","subtracted":"minecraft:iron_ingot"}],
                             "result":{"id":"minecraft:stick"}}
                            """);
                } catch (IOException e) { throw new UncheckedIOException(e); }
                cost.set(3);
                duration.set(100);
                cost.save();
                for (String command : List.of("fish config list", "fish config inspect dimension_live", "reload","fish reload packs","fish reload listeners",
                        "fish reload explain recipe dimension_live:live","fish reload dump"))
                    if (server.getCommandManager().executeCommand(server, command, false) <= 0)
                        throw new AssertionError("Reload command failed " + command);
                reloaded = true;
                return;
            }
            if (org.moddedmite.fishloader.builtin.highway.game.ReloadSync.waiting(player.playerNetServerHandler.netManager)
                    || org.moddedmite.fishloader.builtin.highway.game.ReloadSync.waiting(observer.playerNetServerHandler.netManager)) return;
            var peerId = PayloadPeer.Notice.TYPE.id();
            if (!NetworkRegistry.hasChannel(player.playerNetServerHandler.netManager, peerId)
                    || NetworkRegistry.hasChannel(observer.playerNetServerHandler.netManager, peerId))
                throw new AssertionError("Optional channel leaked across sessions");
            PacketDistributor.sendToAllPlayers(new PayloadPeer.Notice(721));
            for (var command : List.of("connection LampProbe", "connection BasinProbe", "dump"))
                if (server.getCommandManager().executeCommand(server, "fish payload " + command, false) <= 0)
                    throw new AssertionError("Payload diagnostics failed " + command);
            PacketDistributor.sendToAllPlayers(new Notice("all"));
            PacketDistributor.sendToPlayersNear(level, player, 8, 161, 8, 64, new Notice("near"));
            PacketDistributor.sendToPlayersTrackingEntity(player, new Notice("tracking"));
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Notice("self"));
            PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkCoordIntPair(0, 0), new Notice("chunk"));
            if (PlayerTravel.scaled(player,ridge,(p,k)->false)!=PlayerTravel.Result.DENIED
                    || PlayerTravel.teleport(player,ridge,new PlayerTravel.Position(Double.NaN,161,8),allow)!=PlayerTravel.Result.OUTSIDE
                    || PlayerTravel.teleport(player,ridge,at,allow)!=PlayerTravel.Result.UNSAFE
                    || player.dimension!=3 || player.worldObj!=previous) throw new AssertionError("Preflight");
            player.inventory.setInventorySlotContents(5,new ItemStack(Block.brick,3));
            player.inventory.setInventorySlotContents(6,TOKEN.toStack(2));
            for (int x=3;x<=4;x++) for (int z=3;z<=4;z++)
                server.worldServerForDimension(4).setBlock(x,160,z,Block.stone.blockID,0,2);
            InteractionLive.player(player);
            var dimension = net.minecraft.commands.arguments.DimensionArgument.toNumericDimensionId(ridge);
            if (!Integer.valueOf(4).equals(dimension)
                    || !ridge.equals(net.minecraft.commands.arguments.DimensionArgument.fromNumericDimensionId(4)))
                throw new AssertionError("Custom dimension name " + ridge);
            EventLive.cancelTravel(() -> {
                double x = player.posX, y = player.posY, z = player.posZ;
                if (server.getCommandManager().executeCommand(player, "tp 4.25 161 4.25 in " + ridge, true) != 0
                        || player.worldObj != previous || player.posX != x || player.posY != y || player.posZ != z)
                    throw new AssertionError("Canceled dimension command");
                if (PlayerTravel.scaled(player,ridge,allow) != PlayerTravel.Result.DENIED || player.worldObj != previous)
                    throw new AssertionError("Canceled travel");
            });
            var result = PlayerTravel.scaled(player,ridge,allow);
            if (result!=PlayerTravel.Result.MOVED || player.posX!=4.25 || player.posZ!=4.25 || player.posY!=161)
                throw new AssertionError("Scale "+result+" "+player.posX+","+player.posY+","+player.posZ);
        } else if (stage==1 || stage==2) {
            if (stage==1) {
                PacketDistributor.sendToPlayersInDimension((WorldServer) previous, new Notice("dimension"));
                var home = server.worldServerForDimension(0);
                var spawn = home.getSpawnPoint();
                home.setBlock(spawn.posX,160,spawn.posZ,Block.planks.blockID,0,2);
                at = new PlayerTravel.Position(spawn.posX+.5,161,spawn.posZ+.5);
                try { java.nio.file.Files.writeString(dir.resolve("spawn"),spawn.posX+" "+spawn.posZ); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            }
            if (stage == 1) {
                if (PlayerTravel.teleport(player, PlayerTravel.OVERWORLD, at, allow) != PlayerTravel.Result.MOVED)
                    throw new AssertionError("Explicit home");
            } else if (server.getCommandManager().executeCommand(player, "tp 8.5 161 8.5 in " + basin, true) != 1
                    || player.dimension != 3) {
                throw new AssertionError("Named dimension teleport");
            }
            if (player.posX!=at.x() || player.posZ!=at.z() || player.posY!=161)
                throw new AssertionError("Explicit position");
        } else {
            var token = player.inventory.getInventorySlotContents(6);
            if (token == null || token.getItem() != TOKEN.get() || token.stackSize != 2)
                throw new AssertionError("Deferred item lost on server restart");
            System.out.println("Deferred item restored");
            player.setHealth(0);
            var replacement = manager.respawnPlayer(player,3,false);
            EventLive.check(0,1);
            replacement.playerNetServerHandler.playerEntity = replacement;
            if (replacement.dimension!=0 || replacement.worldObj!=server.worldServerForDimension(0))
                throw new AssertionError("Respawn");
            stage++;
            return;
        }
        if (previous.playerEntities.contains(player) || !player.worldObj.playerEntities.contains(player)
                || player.inventory.getInventorySlotContents(5).stackSize!=3) throw new AssertionError("Transfer state");
        EventLive.check(stage+1,0);
        System.out.println("Transfer verified "+stage++);
    }

    public static void verifyLogin() {
        try {
            var out = new ByteArrayOutputStream();
            var table = DimensionLogin.snapshot();
            table.write(new DataOutputStream(out));
            byte[] data = out.toByteArray();
            if (data.length!=table.size()) throw new AssertionError();
            DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(data)));
            for (int index : new int[]{0,1,2,data.length-1,data.length-19,data.length-18,data.length-22-"probe:ridge".length()}) {
                byte[] bad = data.clone();
                bad[index] = (byte)(index==data.length-22-"probe:ridge".length()?3:255);
                try {
                    DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(bad)));
                    throw new AssertionError("Accepted bad login "+index);
                } catch (IOException expected) {}
            }
            try {
                DimensionLogin.read(new DataInputStream(new ByteArrayInputStream(data,0,data.length-1)));
                throw new AssertionError("Accepted truncated login");
            } catch (IOException expected) {}
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static WorldgenPacks.Snapshot<BlockState> load(WorldgenPacks<BlockState>.Session session,
                                                            List<WorldgenPacks.Pack> roots, boolean missing) throws IOException {
        // Simulate an absent optional mod through the same filtering path as a normal reload.
        if (missing) return session.load(roots, net.neoforged.neoforge.common.conditions.ICondition.IContext.EMPTY,
                candidate -> {}).snapshot();
        return session.load(roots, candidate -> {}).snapshot();
    }

    private static net.neoforged.neoforge.network.handling.IPayloadContext memoryContext;

    private static void checkMemoryPayload(ServerPlayer player) {
        class Endpoint extends NetHandler {
            final MemoryConnection connection = new MemoryConnection(null, this);
            final boolean server;
            int replies;
            boolean configuring = true;

            Endpoint(boolean server) {
                this.server = server;

            }

            public boolean isServerHandler() { return server; }
            public INetworkManager getNetManager() { return connection; }
            public void handleCustomPayload(Packet250CustomPayload packet) {
                if (!PayloadSession.CHANNEL.equals(packet.channel)) throw new AssertionError(packet.channel);
                if (server) {
                    PayloadSession.of(connection).receive(packet.data, PacketFlow.SERVERBOUND, player,
                            reason -> { throw new AssertionError(reason); });
                } else if (configuring) {
                    PayloadSession.of(connection).receive(packet.data, PacketFlow.CLIENTBOUND, null,
                            reason -> { throw new AssertionError(reason); }, this);
                } else replies++;
            }
        }
        var client = new Endpoint(false);
        var server = new Endpoint(true);
        var login = new org.moddedmite.fishloader.builtin.highway.game.network.MemoryLogin(server.connection, client.connection);
        int ticks = 0;
        while (!login.ready()) {
            if (login.failed() || ++ticks > 10) throw new AssertionError("Memory configuration failed");
            client.connection.processReadPackets();
        }
        if (ticks < 3) throw new AssertionError("Skipped configuration tasks");
        server.connection.setNetHandler(server);
        client.configuring = false;
        var session = PayloadSession.of(client.connection);
        session.activate();
        session.send(PacketFlow.SERVERBOUND, new Echo(312));
        server.connection.processReadPackets();
        client.connection.processReadPackets();
        if (client.replies != 1) throw new AssertionError("Memory connection lost payload reply");
        var pending = java.util.concurrent.CompletableFuture.supplyAsync(() ->
                memoryContext.enqueueWork(() -> { throw new AssertionError("Stale payload work ran"); })).join();
        server.connection.closeConnections();
        if (!pending.isCancelled()) throw new AssertionError("Pending payload work survived disconnect");
        memoryContext = null;
        client.connection.closeConnections();
        try {
            session.send(PacketFlow.SERVERBOUND, new Echo(312));
            throw new AssertionError("Closed connection accepted payload");
        } catch (IllegalStateException expected) {}
    }

    public record Echo(int value) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
        public static final Type<Echo> TYPE = new Type<>(Identifier.parse("dimension_live:payload_round_trip"));
        public Type<Echo> type() { return TYPE; }
    }

    public record Notice(String text) implements net.minecraft.network.protocol.common.custom.CustomPacketPayload {
        public static final Type<Notice> TYPE = new Type<>(Identifier.parse("dimension_live:notice"));
        public Type<Notice> type() { return TYPE; }
    }

    private record Setup(int step) implements net.neoforged.neoforge.network.configuration.ICustomConfigurationTask {
        public net.minecraft.server.network.ConfigurationTask.Type type() {
            return new net.minecraft.server.network.ConfigurationTask.Type("dimension_live:setup_" + step);
        }

        public void run(java.util.function.Consumer<net.minecraft.network.protocol.common.custom.CustomPacketPayload> sender) {
            sender.accept(new Echo(step));
        }
    }

    private static net.neoforged.neoforge.common.ModConfigSpec.IntValue cost, duration;
    private static int unloaded;

    public static void verifyConfigClosed() {
        if (unloaded != 1) throw new AssertionError("Missing config unload");
        try {
            cost.get();
            throw new AssertionError("Leaked connection config");
        } catch (IllegalStateException expected) {}
        System.out.println("Remote config unloaded");
    }

    public void onInitialize() {
        org.moddedmite.fishloader.builtin.highway.game.CraftingPacks.enable("dimension_live");
        var attributeBus = ModEvents.get("dimension_live");
        attributeBus.addListener(RegisterTicketControllersEvent.class, e -> e.register(LOADER));
        STATS.register(attributeBus);
        attributeBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class,
                event -> net.neoforged.neoforge.fluids.FluidInteractionRegistry.addInteraction(ACID.get(),
                        c -> c.world().getBlock(c.neighbor().getX(),c.neighbor().getY(),c.neighbor().getZ())==Block.obsidian,
                        BlockState.of(Block.cobblestone,0)));
        LIQUIDS.register(attributeBus);
        BLOCKS.register(attributeBus);
        attributeBus.addListener(net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent.class, e -> {
            e.add(EntityTypes.PLAYER, GUARD);
            e.add(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValueOrThrow(Identifier.parse("minecraft:pig")), GUARD, 1);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.event.ItemAttributeModifierEvent.class, e -> {
                    if (e.getItemStack().getItem() == TOKEN.get())
                        e.addModifier(new net.minecraft.world.item.component.ItemAttributeModifiers.Entry(GUARD,
                                Identifier.parse("dimension_live:probe"), 2,
                                net.minecraft.world.item.component.ItemAttributeModifiers.Operation.ADD_VALUE,
                                net.minecraft.world.entity.EquipmentSlot.MAINHAND));
                });
        MENUS.register(ModEvents.get("dimension_live"));
        var configBuilder = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
        cost = configBuilder.defineInRange("cutting.cost", 2, 1, 64);
        duration = configBuilder.worldRestart().defineInRange("cutting.ticks", 80, 1, 1200);
        var spec = configBuilder.build();
        var container = ModEvents.container("dimension_live");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SYNCED, spec);
        container.getEventBus().addListener(net.neoforged.fml.event.config.ModConfigEvent.Unloading.class, e -> {
            if (e.getConfig().getSpec() == spec && spec.isLoaded()) unloaded++;
        });
        container.getEventBus().addListener(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class, e -> {
            if (e.getConfig().getSpec() != spec || e.getConfig().getFullPath() != null) return;
            if (cost.get() != 3 || duration.get() != 80) throw new AssertionError("Wrong effective config");
            try {
                cost.set(4);
                throw new AssertionError("Writable remote config");
            } catch (IllegalStateException expected) {}
            System.out.println("Remote config verified");
        });
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent.class, event -> {
                    event.register(new Setup(1));
                    event.register(new Setup(2));
                });
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, event ->
                event.registrar("1").configurationBidirectional(Echo.TYPE,
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT.map(Echo::new, Echo::value), (msg, ctx) -> {
                    ctx.finishCurrentTask(new Setup(msg.value()).type());
                    System.out.println("Configuration verified " + msg.value());
                }, (msg, ctx) -> {
                    if (cost.get() < 1 || duration.get() < 1) throw new AssertionError("Missing initial config");
                    if (ctx.protocol() != net.minecraft.network.ConnectionProtocol.CONFIGURATION)
                        throw new AssertionError("Wrong phase");
                    try {
                        ctx.player();
                        throw new AssertionError("Player exposed before login");
                    } catch (UnsupportedOperationException expected) {}
                    ctx.reply(new Echo(msg.value()));
                }));
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, event ->
                event.registrar("1").largeClientbound().playToClient(Notice.TYPE,
                        net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8.map(Notice::new, Notice::text)));
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, event ->
                event.registrar("1").playBidirectional(Echo.TYPE, net.minecraft.network.codec.StreamCodec.composite(
                        net.minecraft.network.codec.ByteBufCodecs.VAR_INT, Echo::value, Echo::new), (msg, ctx) -> {
                    if (msg.value() == 313) {
                        var player = (ServerPlayer) ctx.player();
                        if (!NetworkRegistry.hasChannel(player.playerNetServerHandler.netManager, Notice.TYPE.id()))
                            throw new AssertionError("Missing negotiated notice");
                        PacketDistributor.sendToPlayer(player, new Notice("雪".repeat(32000)));
                    } else if (!ctx.flow().isServerbound() || msg.value() != 312) throw new AssertionError("Bad request");
                    if (msg.value() == 312) memoryContext = ctx;
                    ctx.enqueueWork(() -> ctx.reply(new Echo(ctx.player().entityId))).join();
                }));
        ModEvents.get("dimension_live").addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerBlock(Capabilities.Item.BLOCK, (world, pos, state, tile, side) -> {
                if (side != Direction.UP || !pos.equals(new BlockPos(8,190,8))) return null;
                queries++;
                return machine;
            }, Block.stone);
            event.registerBlock(Capabilities.Item.BLOCK, (world, pos, state, tile, side) ->
                    pos.equals(new BlockPos(8,190,8)) ? net.neoforged.neoforge.transfer.EmptyResourceHandler.instance()
                            : null, Block.dispenser);
            event.registerEntity(PLAYER_MARKER, EntityTypes.PLAYER, (player, ignored) -> player.getData(MARKER));
            var furnace = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE
                    .getValueOrThrow(Identifier.parse("minecraft:furnace"));
            event.registerBlockEntity(FURNACE_SIDE, furnace, (tile, side) -> side.name());
        });
        TYPES.register(ModEvents.get("dimension_live"));
        ITEMS.register(ModEvents.get("dimension_live"));
        var material = net.minecraft.resources.ResourceKey.<Integer>createRegistryKey(Identifier.parse("probe:material"));
        var hidden = net.minecraft.resources.ResourceKey.<Integer>createRegistryKey(Identifier.parse("probe:hidden"));
        var number = com.mojang.serialization.Codec.INT;
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.registries.NewDatapackRegistryEvent.class, e -> {
                    e.worldRegistry(material, number, number.xmap(value -> value, value -> value % 100));
                    e.reloadableRegistry(hidden, number);
                });
        var tint = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                Identifier.parse("probe:tint"), material, number).synced(number, true).build();
        var firstMaterial = new java.util.concurrent.atomic.AtomicReference<net.minecraft.core.Holder<Integer>>();
        var signal = net.neoforged.neoforge.registries.datamaps.DataMapType.builder(
                Identifier.parse("probe:signal"), net.minecraft.core.registries.Registries.ITEM,
                com.mojang.serialization.Codec.INT).synced(com.mojang.serialization.Codec.INT, true).build();
        ModEvents.get("dimension_live").addListener(
                net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent.class, e -> { e.register(signal); e.register(tint); });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent.class, e -> {
                    if (e.getCause() == net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC)
                        e.ifRegistry(net.minecraft.core.registries.Registries.ITEM, items -> {
                            if (!Integer.valueOf(42).equals(TOKEN.getData(signal))) throw new AssertionError("Missing signal");
                            var view = net.neoforged.neoforge.registries.RegistryManager.clientRegistries();
                            var damage = net.minecraft.core.registries.Registries.DAMAGE_TYPE;
                            if (!view.registryOrThrow(damage).getHolderOrThrow(net.minecraft.world.damagesource.DamageTypes.ARROW)
                                    .is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE))
                                throw new AssertionError("Missing synchronized damage tags");
                            var entry = view.registryOrThrow(material).getHolder(Identifier.parse("probe:copper")).orElseThrow();
                            firstMaterial.compareAndSet(null, entry);
                            if (entry != firstMaterial.get() || entry.value() != 23 || view.lookupRegistry(hidden).isPresent()
                                    || !entry.is(net.minecraft.tags.TagKey.create(material, Identifier.parse("probe:metals")))
                                    || !Integer.valueOf(71).equals(entry.getData(tint)))
                                throw new AssertionError("Invalid world registry sync");
                            System.out.println("Remote world registry verified");
                            System.out.println("Data map sync verified");
                            if (org.moddedmite.fishloader.builtin.highway.game.CraftingPacks.result(Identifier.parse("dimension_live:live")) == Item.stick)
                                System.out.println("Remote recipe verified");
                        });
                });
        EventLive.install();
        Dimensions.reserve(2);
        var data = Loader.getInstance().getModContainer("dimension_live").orElseThrow().findPath("data").orElseThrow();
        var roots = WorldgenPacks.discover(Map.of("dimension_live",List.of(data)),Set.of("dimension_live"),List.of());
        Dimensions.register(save -> {
            var states = List.of(BlockState.AIR,BlockState.of(Block.stone,0),BlockState.of(Block.bedrock,0),
                    BlockState.of(Block.waterStill,0),BlockState.of(Block.lavaStill,0),
                    BlockState.of(Block.planks,2),BlockState.of(Block.brick,0),BlockState.of(Block.dirt,0));
            var palette = new ChunkTerrainBuilder.Palette<>(states.get(0),states.get(3),states.get(4),states.get(1),
                    s -> !s.isAir() && s != states.get(3) && s != states.get(4),states.get(2)::equals);
            var names = List.of("air","rock","base","water","lava","plank","brick","dirt");
            var packs = new WorldgenPacks<BlockState>(id -> switch (id.toString()) {
                case "minecraft:stone" -> states.get(1);
                case "minecraft:gold_block" -> BlockState.of(Block.blockGold,0);
                default -> states.get(names.indexOf(id.getPath()));
            },DensityTypes::new);
            String live = System.getProperty("probe.liveDir");
            boolean missing = live != null && java.nio.file.Files.exists(java.nio.file.Path.of(live, "missing"));
            Map<Identifier,Dimensions.Factory> factories = new HashMap<>();
            try (var session = packs.session(0,WorldgenRandom.Algorithm.LEGACY)) {
                var snapshot = load(session, roots, missing);
                var settings = snapshot.biomes().settings(Identifier.parse("probe:plain"));
                if (!settings.features().getFirst().equals(List.of(Identifier.parse("probe:marker")))
                        || !settings.features().get(9).isEmpty()) throw new AssertionError("Biome step filtering");
                if (!settings.carvers().equals(List.of(Identifier.parse("probe:cave")))
                        || snapshot.biomeCarvers().get(Identifier.parse("probe:plain")).size() != 1)
                    throw new AssertionError("Missing biome carver");
                for (var key : snapshot.lookup().registryOrThrow(WorldgenRegistries.LEVEL_STEM.key()).keySet()) {
                    factories.put(key,new GeneratedTerrain<BlockState,Identifier>(seed -> {
                        try (var bound = packs.session(seed,WorldgenRandom.Algorithm.LEGACY)) {
                            var generator = new NoiseBasedChunkGenerator<>(load(bound, roots, missing),key,states,palette,-8);
                            generators.put(key,generator);
                            return generator;
                        } catch (IOException e) { throw new UncheckedIOException(e); }
                    },Map.of(Identifier.parse("probe:plain"),BiomeGenBase.plains),
                            chunk -> new TerrainPass.Terrain(chunk)::set));
                }
            }
            return factories;
        });
    }
}
