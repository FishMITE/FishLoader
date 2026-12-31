package net.minecraft.world.level.material;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

public record FluidState(Fluid getType, int metadata) implements net.minecraft.core.TypedInstance<Fluid> {
    @Override public net.minecraft.core.Holder<Fluid> typeHolder() {
        return net.minecraft.core.registries.BuiltInRegistries.FLUID.wrapAsHolder(getType);
    }


    public record Flow(double x,double z) {}
    public Flow getFlow(IBlockAccess world,BlockPos p) {
        double x=level(world,p.offset(-1,0,0))-level(world,p.offset(1,0,0));
        double z=level(world,p.offset(0,0,-1))-level(world,p.offset(0,0,1));
        double len=Math.max(1,Math.hypot(x,z));
        return new Flow(x/len,z/len);
    }
    private int level(IBlockAccess world,BlockPos pos) {
        var neighbor=read(world,pos);
        if (neighbor.getType.isSame(getType)) return neighbor.getAmount();
        if (neighbor.isEmpty() && read(world,pos.below()).getType.isSame(getType)) return -1;
        return getAmount();
    }

    public FluidState {
        if (getType == null || (metadata & ~15) != 0) throw new IllegalArgumentException();
    }
    public boolean isEmpty() { return getType.isEmpty(); }
    public boolean is(Fluid fluid) { return getType == fluid; }
    public boolean isSource() { return !isEmpty() && metadata == 0; }
    public boolean isFalling() { return metadata >= 8; }
    public int getAmount() { return isEmpty() ? 0 : isFalling() ? 8 : 8-metadata; }
    public float getOwnHeight() { return getAmount()/9f; }
    public float getHeight(IBlockAccess world, BlockPos pos) {
        return !isEmpty() && read(world,pos.above()).getType.isSame(getType) ? 1 : getOwnHeight();
    }
    public static FluidState of(Block block, int meta) {
        if (block instanceof LiquidBlock liquid) return liquid.fluid.state(meta);
        if (block == Block.waterMoving || block == Block.waterStill) return Fluids.WATER.state(meta);
        if (block == Block.lavaMoving || block == Block.lavaStill) return Fluids.LAVA.state(meta);
        return Fluids.EMPTY.defaultFluidState();
    }
    public static FluidState read(IBlockAccess world, BlockPos pos) {
        int x=pos.getX(), y=pos.getY(), z=pos.getZ();
        if (world instanceof World level && !level.blockExists(x,y,z)) return Fluids.EMPTY.defaultFluidState();
        return Highway.getBlockState(world,x,y,z).getFluidState();
    }
    public BlockState createLegacyBlock() {
        if (isEmpty()) return BlockState.AIR;
        if (getType.isSame(Fluids.WATER)) return BlockState.of(Block.waterMoving,metadata);
        if (getType.isSame(Fluids.LAVA)) return BlockState.of(Block.lavaMoving,metadata);
        if (getType instanceof FlowingFluid f) return BlockState.of(f.block(),metadata);
        throw new IllegalStateException("Storage-only fluid");
    }
}
