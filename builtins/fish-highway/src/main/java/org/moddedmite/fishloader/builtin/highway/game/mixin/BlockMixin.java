package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Block;
import net.minecraft.EnumDirection;
import net.minecraft.Explosion;
import net.minecraft.BlockBreakInfo;
import net.minecraft.CreativeTabs;
import net.minecraft.World;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.EntityBlock;
import java.util.List;
import org.moddedmite.fishloader.builtin.highway.game.ConstructionContext;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.moddedmite.fishloader.builtin.highway.game.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.moddedmite.fishloader.builtin.highway.game.LegacyObjectSlots;

@Mixin(Block.class)
public abstract class BlockMixin implements BlockInitialization {
    @ModifyVariable(method = "<init>(ILnet/minecraft/Material;Lnet/minecraft/BlockConstants;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyBlockSlot(int requested) {
        return LegacyObjectSlots.block(requested);
    }
    @Unique private StateDefinition<?, ?> highway$stateDefinition;
    @Unique private BlockState highway$defaultState;

    @Override public void highway$stateDefinition(Property<?>... properties) {
        Block block = (Block) (Object) this;
        highway$stateDefinition = StateDefinition.builder(block).add(properties).create();
        highway$defaultState = BlockState.of(block, 0);
    }
    @Override public StateDefinition<?, ?> getStateDefinition() {
        return highway$stateDefinition;
    }
    @Override public BlockState defaultBlockState() {
        if (highway$defaultState == null) throw new IllegalStateException("Block state definition is not initialized");
        return highway$defaultState;
    }
    @Override public void registerDefaultState(BlockState state) {
        if (state == null || state.getBlock() != (Object) this) throw new IllegalArgumentException("Default state belongs to another block");
        if (highway$stateDefinition == null || state.getMetadata() >= highway$stateDefinition.getStateCount())
            throw new IllegalArgumentException("Default state is outside this block state definition");
        highway$defaultState = state;
    }
    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void highway$removeTile(World world, int x, int y, int z, int id, int meta, CallbackInfo ci) {
        if ((Object) this instanceof EntityBlock) world.removeBlockTileEntity(x, y, z);
    }

    // R196 already allocates the other block tables for all 12 bits.
    @ModifyConstant(method = {"<clinit>", "getBlock(Ljava/lang/String;)Lnet/minecraft/Block;"},
            constant = @Constant(intValue = 256), require = 5, allow = 5)
    private static int highway$blockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    @Unique
    private boolean highway$blockOnly() {
        return ConstructionContext.isBlockOnly(((Block) (Object) this).blockID);
    }

    @Inject(method = "canBeCarried", at = @At("HEAD"), cancellable = true)
    private void highway$carry(CallbackInfoReturnable<Boolean> result) {
        if (highway$blockOnly()) result.setReturnValue(false);
    }

    @Inject(method = "idPicked", at = @At("HEAD"), cancellable = true)
    private void highway$pick(World world, int x, int y, int z, CallbackInfoReturnable<Integer> result) {
        if (highway$blockOnly()) result.setReturnValue(0);
    }

    @Inject(method = "getItemStacks(ILnet/minecraft/CreativeTabs;Ljava/util/List;)V", at = @At("HEAD"), cancellable = true)
    private void highway$stacks(int id, CreativeTabs tab, List<?> stacks, CallbackInfo ci) {
        if (highway$blockOnly()) ci.cancel();
    }

    @Inject(method = {"dropBlockAsItself", "dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I"},
            at = @At("HEAD"), cancellable = true, require = 2)
    private void highway$selfDrop(BlockBreakInfo info, CallbackInfoReturnable<Integer> result) {
        if (highway$blockOnly()) result.setReturnValue(0);
    }

    @Shadow protected abstract Block setHardness(float hardness);
    @Shadow protected abstract Block setLightValue(float light);
    @Shadow protected abstract Block setTickRandomly(boolean value);
    @Unique private Float highway$resistance;

    @Override
    public void highway$properties(float hardness, float resistance, int light, boolean randomTicks) {
        if (!Float.isNaN(hardness)) setHardness(hardness);
        if (!Float.isNaN(resistance)) highway$resistance = resistance;
        if (light >= 0) setLightValue(light / 15.0F);
        if (randomTicks) setTickRandomly(true);
    }

    // R196 ignores setResistance and returns blockHardness here.
    @Inject(method = "getExplosionResistance", at = @At("HEAD"), cancellable = true)
    private void highway$explosionResistance(Explosion explosion, CallbackInfoReturnable<Float> result) {
        if (highway$resistance != null) result.setReturnValue(highway$resistance);
    }

    @Shadow @Final private boolean[] use_neighbor_brightness;
    @Shadow protected abstract void initializeBlock();
    @Shadow private boolean useNeighborBrightness(boolean[] cache, int metadata, EnumDirection direction) {
        throw new AssertionError();
    }

    @Override
    public void highway$initializeBlock() {
        initializeBlock();
    }

    @Override
    public void highway$initializeBrightness() {
        int id = ((Block) (Object) this).blockID;
        for (EnumDirection direction : EnumDirection.values()) {
            for (int metadata = 0; metadata < 16; metadata++) {
                boolean value = useNeighborBrightness(use_neighbor_brightness, metadata, direction);
                use_neighbor_brightness[direction.ordinal() * 16 + metadata] = value;
                if (value) Block.useNeighborBrightness[id] = true;
            }
        }
    }
}
