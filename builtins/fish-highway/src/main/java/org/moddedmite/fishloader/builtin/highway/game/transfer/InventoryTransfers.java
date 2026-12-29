package org.moddedmite.fishloader.builtin.highway.game.transfer;

import org.moddedmite.fishloader.builtin.highway.game.Highway;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.item.*;

public final class InventoryTransfers {
    private InventoryTransfers() {}

    public interface CachedHopper {
        Endpoints highway$endpoints();
    }

    /** Only stationary block endpoints are cached. Entity inventories may move every tick. */
    public static final class Endpoints {
        private BlockCapabilityCache<ResourceHandler<ItemResource>, Direction> input, output;

        ResourceHandler<ItemResource> resolve(WorldServer world, BlockPos pos, Direction side, boolean pulling) {
            var cache = pulling ? input : output;
            if (cache == null || cache.level() != world || !cache.pos().equals(pos) || cache.context() != side) {
                cache = BlockCapabilityCache.create(Capabilities.Item.BLOCK, world, pos, side);
                if (pulling) input = cache;
                else output = cache;
            }
            return cache.getCapability();
        }
    }

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerEntity(Capabilities.Item.ENTITY, EntityTypes.PLAYER,
                (player, unused) -> PlayerInventoryWrapper.of(player));
        for (var cart : java.util.List.of(EntityMinecartChest.class, EntityMinecartHopper.class)) {
            var type = Highway.getEntityType(cart).orElseThrow();
            event.registerEntity(Capabilities.Item.ENTITY, type,
                    (entity, unused) -> VanillaContainerWrapper.of((IInventory) entity));
            event.registerEntity(Capabilities.Item.ENTITY_AUTOMATION, type,
                    (entity, side) -> VanillaContainerWrapper.of((IInventory) entity));
        }
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            if (type == EntityTypes.PLAYER) continue;
            event.registerEntity(Capabilities.Item.ENTITY, type, (entity, unused) -> {
                if (entity instanceof EntityHorse horse) return VanillaContainerWrapper.of(horse);
                if (!(entity instanceof EntityLivingBase living)) return null;
                return new CombinedResourceHandler<>(
                        LivingEntityEquipmentWrapper.of(living, EquipmentSlot.Type.HAND),
                        LivingEntityEquipmentWrapper.of(living, EquipmentSlot.Type.HUMANOID_ARMOR));
            });
        }
        event.registerBlock(Capabilities.Item.BLOCK, (world, pos, state, tile, side) -> {
            if (!(tile instanceof IInventory inventory)) return null;
            if (state.getBlock() instanceof BlockChest chest) {
                // Re-resolve the pair on use: a cached half can become a single chest or be obstructed.
                return new DelegatingResourceHandler<>(() -> chestView(world, pos, chest));
            }
            return inventory instanceof ISidedInventory sided ? new WorldlyContainerWrapper(sided, side)
                    : VanillaContainerWrapper.of(inventory);
        }, BLOCKS);
    }

    private static ResourceHandler<ItemResource> chestView(World world, BlockPos pos, BlockChest chest) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!world.blockExists(x, y, z) || world.getBlock(x, y, z) != chest) return EmptyResourceHandler.instance();
        var inventory = chest.getInventory(world, x, y, z);
        return inventory == null ? EmptyResourceHandler.instance() : VanillaContainerWrapper.of(inventory);
    }

    public static ResourceHandler<ItemResource> target(World world, BlockPos pos, Direction side,
                                                       double x, double y, double z, Hopper hopper, boolean pulling) {
        if (!world.blockExists(pos.getX(), pos.getY(), pos.getZ())) return null;
        var block = hopper instanceof CachedHopper cached && world instanceof WorldServer server
                ? cached.highway$endpoints().resolve(server, pos, side, pulling)
                : Capabilities.Item.BLOCK.getCapability(world, pos, null, null, side);
        if (block != null) {
            if (hopper instanceof CachedHopper cached && world instanceof WorldServer server) {
                var endpoint=cached.highway$endpoints();
                return new DelegatingResourceHandler<>(() -> {
                    var current=endpoint.resolve(server,pos,side,pulling);
                    return current==null ? EmptyResourceHandler.instance() : supported(world,hopper,current);
                });
            }
            return supported(world,hopper,block);
        }
        if (Placement.capturing(world)) {
            var tile = world.getBlockTileEntity(pos.getX(),pos.getY(),pos.getZ());
            if (tile instanceof IInventory inventory) return supported(world,hopper,
                    inventory instanceof ISidedInventory sided ? new WorldlyContainerWrapper(sided,side)
                            : VanillaContainerWrapper.of(inventory));
            return EmptyResourceHandler.instance();
        }
        // Preserve legacy inventory priority over entities in the same cell.
        if (world.getBlockTileEntity(pos.getX(), pos.getY(), pos.getZ()) instanceof IInventory) return null;
        var bounds = AxisAlignedBB.getAABBPool().getAABB(x, y, z, x + 1, y + 1, z + 1);
        var entities = world.getEntitiesWithinAABBExcludingEntity(hopper instanceof Entity e ? e : null, bounds);
        int start = entities.size() > 1 ? world.rand.nextInt(entities.size()) : 0;
        for (int i = 0; i < entities.size(); i++) {
            var entity = (Entity) entities.get((start + i) % entities.size());
            var view = Capabilities.Item.ENTITY_AUTOMATION.getCapability(entity, side);
            if (view != null) return view;
        }
        return null;
    }

    private static ResourceHandler<ItemResource> supported(World world,Hopper hopper,ResourceHandler<ItemResource> view) {
        if (Placement.capturing(world) && (hopper instanceof Entity || !view.supportsWorldTransaction()))
            return EmptyResourceHandler.instance();
        return view;
    }

    public static ResourceHandler<ItemResource> output(World world, BlockPos origin, int facing, Hopper hopper) {
        Direction direction = Direction.values()[facing];
        var pos = origin.relative(direction);
        return target(world, pos, direction.getOpposite(), pos.getX(), pos.getY(), pos.getZ(), hopper, false);
    }

    public static void reward(World world, BlockPos pos, ItemResource item) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!(world.getBlock(x, y, z) instanceof BlockFurnace furnace)) return;
        int xp = item.toStack().getExperienceReward(1);
        if (xp <= 0) return;
        var facing = furnace.getDirectionFacing(world.getBlockMetadata(x, y, z));
        var exit = facing == null ? pos.above() : pos.relative(facing);
        var orb = new EntityXPOrb(world, exit.getX() + .5, exit.getY() + .5, exit.getZ() + .5, xp);
        orb.motionX *= .2F;
        orb.motionY *= .2F;
        orb.motionZ *= .2F;
        Placement.afterCommit(world,() -> world.spawnEntityInWorld(orb));
    }

    private static final Block[] BLOCKS = {
        Block.dispenser,
        Block.chest,
        Block.furnaceIdle,
        Block.furnaceBurning,
        Block.brewingStand,
        Block.chestTrapped,
        Block.hopperBlock,
        Block.dropper,
        Block.furnaceClayIdle,
        Block.furnaceClayBurning,
        Block.furnaceSandstoneIdle,
        Block.furnaceSandstoneBurning,
        Block.furnaceObsidianIdle,
        Block.furnaceObsidianBurning,
        Block.furnaceNetherrackIdle,
        Block.furnaceNetherrackBurning,
        Block.chestCopper,
        Block.chestSilver,
        Block.chestGold,
        Block.chestIron,
        Block.chestMithril,
        Block.chestAdamantium,
        Block.furnaceHardenedClayIdle,
        Block.furnaceHardenedClayBurning,
        Block.chestAncientMetal,
    };
}
