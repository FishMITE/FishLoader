package net.neoforged.neoforge.fluids;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class FluidInteractionRegistry {
    public record Contact(World world, BlockPos pos, BlockPos neighbor, FluidState state, FluidState other) {}
    private record Rule(Predicate<Contact> matches, BlockState result, boolean downward) {}
    private static final Map<Fluid,List<Rule>> rules = new IdentityHashMap<>();
    private static boolean frozen;
    public static void freeze() { frozen = true; }
    public static void addInteraction(Fluid fluid, Predicate<Contact> test, BlockState result) {
        if (frozen) throw new IllegalStateException("Fluid interactions frozen");
        rules.computeIfAbsent(fluid,k -> new ArrayList<>()).add(new Rule(test,result,false));
    }
    public static void addDownwardInteraction(Fluid fluid, Predicate<Contact> test, BlockState result) {
        if (frozen) throw new IllegalStateException("Fluid interactions frozen");
        rules.computeIfAbsent(fluid,k -> new ArrayList<>()).add(new Rule(test,result,true));
    }
    public static boolean react(World w, BlockPos p, FluidState state) {
        var list = rules.get(state.getType());
        if (list == null) return false;
        var access = (WorldBlockStateAccess)w;
        for (var dir : net.minecraft.core.Direction.values()) {
            var q = p.relative(dir);
            if (!w.blockExists(q.getX(),q.getY(),q.getZ())) continue;
            var contact = new Contact(w,p,q,state,FluidState.read(w,q));
            for (var rule : list) {
                if (rule.downward && (q.getY()>=p.getY() || contact.other.isEmpty()
                        || !(w.getBlock(q.getX(),q.getY(),q.getZ()) instanceof net.minecraft.BlockFluid))) continue;
                var target = rule.downward ? q : p;
                var old = access.getBlockState(target);
                if (!rule.matches.test(contact)) continue;
                var event = new BlockEvent.FluidPlaceBlockEvent(w,target,p,old,rule.result);
                if (!NeoForge.EVENT_BUS.post(event).isCanceled() && old.equals(access.getBlockState(target))
                        && state.equals(FluidState.read(w,p)) && contact.other.equals(FluidState.read(w,q)))
                    access.setBlock(target,event.getNewState(),3);
                return true;
            }
        }
        return false;
    }
}
