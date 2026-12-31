package example;

import java.util.Set;
import net.minecraft.Block;
import net.minecraft.EntityCreature;
import net.minecraft.SharedMonsterAttributes;
import net.minecraft.WorldServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.*;

final class NavigationHostTest {
    private static final class Walker extends EntityCreature implements PathNavigation.Owner {
        private final GroundPathNavigation navigation;

        Walker(WorldServer world) {
            super(world);
            setEntityAttribute(SharedMonsterAttributes.movementSpeed, 0.25);
            navigation = new GroundPathNavigation(this, world);
        }

        public GroundPathNavigation getNavigation() { return navigation; }
        protected boolean isAIEnabled() { return true; }
        protected boolean canDespawn() { return false; }
        void step() { updateAITasks(); }
    }

    static void verify(WorldServer world) throws java.io.IOException {
        var walker = new Walker(world);
        walker.setPosition(-475.5, 143, 663.5);
        walker.onGround = true;
        var nav = walker.getNavigation();
        var goal = new BlockPos(-470, 143, 663);
        var barrier = new BlockPos(-473, 143, 663);
        var region = new PathNavigationRegion(world);
        try {
            for (int y = 143; y <= 145; y++) world.setBlock(-473, y, 663, Block.stone.blockID, 0, 0);
            var route = nav.createPath(Set.of(goal, barrier), 0);
            check(route != null && route.canReach() && route.getTarget().equals(goal), "multi-target detour");
            for (int i = 0; i < route.getNodeCount(); i++)
                check(!route.getNodePos(i).equals(barrier), "solid obstruction");
            var partial = nav.createPath(Set.of(barrier), 0);
            check(partial != null && !partial.canReach(), "partial path");
            check(nav.moveTo(route, 1), "install");
            walker.step();
            check(route.getNextNodeIndex() == 1 && walker.getNavigator().noPath(), "independent navigation tick");
            nav.stop();
            walker.setPathfindingMalus(PathType.WATER, -1);
            check(new Walker(world).getPathfindingMalus(PathType.WATER) == 8, "isolated malus");
            var airborne = new FlyingPathNavigation(walker, world).createPath(goal.above(4), 0);
            check(airborne != null && airborne.canReach(), "flight");
            var amphibious = new AmphibiousPathNavigation(walker, world).createPath(goal, 0);
            check(amphibious != null && amphibious.canReach() && walker.getPathfindingMalus(PathType.WATER) == -1,
                    "amphibious costs");
            check(new WallClimberNavigation(walker, world).createPath(goal, 0).canReach(), "climbing route");
            for (int x = -476; x <= -470; x++) for (int y = 143; y <= 144; y++)
                world.setBlock(x, y, 663, Block.waterStill.blockID, 0, 0);
            var swim = new PathFinder(new SwimNodeEvaluator(false), 128);
            swim.setCaptureDebug(() -> true);
            check(!swim.findPath(region, walker, Set.of(goal), 16, 0, 1).canReach(), "water malus");
            walker.setPathfindingMalus(PathType.WATER, 0);
            var water = swim.findPath(region, walker, Set.of(goal), 16, 0, 1);
            check(water.canReach() && water.getEndNode().type == PathType.WATER, "swim");
            var bytes = new java.io.ByteArrayOutputStream();
            Path.DEBUG_STREAM_CODEC.encode(net.minecraft.network.codec.StreamCodec.IO.writing(
                    new java.io.DataOutputStream(bytes)), water);
            var decoded = Path.DEBUG_STREAM_CODEC.decode(net.minecraft.network.codec.StreamCodec.IO.reading(
                    new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))));
            check(decoded.sameAs(water) && decoded.debugData().targetNodes().size() == 1, "path debug codec");
        } finally {
            for (int x = -476; x <= -470; x++) for (int y = 143; y <= 145; y++)
                world.setBlock(x, y, 663, 0, 0, 0);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError("Navigation: " + message);
    }
}
