package net.minecraft.world.level.pathfinder;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.Block;
import net.minecraft.EntityLiving;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;

public abstract class NodeEvaluator {
    protected static final java.util.List<Direction> HORIZONTAL =
            java.util.List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    protected PathfindingContext currentContext;
    protected EntityLiving mob;
    protected final Long2ObjectMap<Node> nodes = new Long2ObjectOpenHashMap<>();
    protected int entityWidth;
    protected int entityHeight;
    protected int entityDepth;
    protected boolean canPassDoors = true;
    protected boolean canOpenDoors;
    protected boolean canFloat;
    protected boolean canWalkOverFences;

    public void prepare(PathNavigationRegion level, EntityLiving entity) {
        this.currentContext = new PathfindingContext(level, entity);
        this.mob = entity;
        this.nodes.clear();
        this.entityWidth = Mth.floor(entity.width + 1.0F);
        this.entityHeight = Mth.floor(entity.height + 1.0F);
        this.entityDepth = Mth.floor(entity.width + 1.0F);
    }

    public void done() {
        this.nodes.clear();
        this.currentContext = null;
        this.mob = null;
    }

    protected Node getNode(BlockPos pos) {
        return this.getNode(pos.getX(), pos.getY(), pos.getZ());
    }

    protected Node getNode(int x, int y, int z) {
        return this.nodes.computeIfAbsent(BlockPos.asLong(x, y, z), k -> new Node(x, y, z));
    }

    public abstract Node getStart();

    public abstract Target getTarget(double x, double y, double z);

    protected Target getTargetNodeAt(double x, double y, double z) {
        return new Target(this.getNode(Mth.floor(x), Mth.floor(y), Mth.floor(z)));
    }

    public abstract int getNeighbors(Node[] neighbors, Node pos);

    public abstract PathType getPathTypeOfMob(PathfindingContext context, int x, int y, int z, EntityLiving mob);

    public abstract PathType getPathType(PathfindingContext context, int x, int y, int z);

    public PathType getPathType(EntityLiving mob, BlockPos pos) {
        return this.getPathType(new PathfindingContext(new PathNavigationRegion(mob.worldObj), mob), pos.getX(), pos.getY(), pos.getZ());
    }

    public void setCanPassDoors(boolean canPassDoors) {
        this.canPassDoors = canPassDoors;
    }

    public void setCanOpenDoors(boolean canOpenDoors) {
        this.canOpenDoors = canOpenDoors;
    }

    public void setCanFloat(boolean canFloat) {
        this.canFloat = canFloat;
    }

    public void setCanWalkOverFences(boolean canWalkOverFences) {
        this.canWalkOverFences = canWalkOverFences;
    }

    public boolean canPassDoors() {
        return this.canPassDoors;
    }

    public boolean canOpenDoors() {
        return this.canOpenDoors;
    }

    public boolean canFloat() {
        return this.canFloat;
    }

    public boolean canWalkOverFences() {
        return this.canWalkOverFences;
    }

    protected float getPathfindingMalus(PathType type) {
        return mob instanceof PathNavigation.Owner owner ? owner.getPathfindingMalus(type) : type.getMalus();
    }

    public static boolean isBurningBlock(BlockState blockState) {
        return blockState.getBlock() == Block.fire || blockState.getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
    }
}
