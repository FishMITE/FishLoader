package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.moddedmite.fishloader.builtin.highway.game.block.state.BlockOverrides;
import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.ItemStack;
import net.minecraft.Entity;
import net.minecraft.EnumFace;
import net.minecraft.core.BlockPos;
import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.block.state.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import java.util.Arrays;
import org.spongepowered.asm.mixin.Mutable;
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
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.moddedmite.fishloader.builtin.highway.game.registry.LegacyObjectSlots;

@Mixin(Block.class)
public abstract class BlockMixin implements BlockInitialization {
    @ModifyVariable(method = "<init>(ILnet/minecraft/Material;Lnet/minecraft/BlockConstants;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyBlockSlot(int requested) {
        return LegacyObjectSlots.block(requested);
    }
    @Unique private StateDefinition<?, ?> highway$stateDefinition;
    @Unique private BlockState highway$defaultState;

    @Override public void highway$stateDefinition(Property<?>[] properties, Property<?>[] extended) {
        Block block = (Block) (Object) this;
        highway$stateDefinition = StateDefinition.builder(block).add(properties).addExtended(extended).create();
        if (block.blockID != 0) highway$defaultState = BlockState.fromIndex(block, 0);
    }
    // R196 checks this before deriving the item subtype, including during creative pick.
    @Inject(method = "isValidMetadata", at = @At("HEAD"), cancellable = true)
    private void highway$validMetadata(int metadata, CallbackInfoReturnable<Boolean> cir) {
        var definition = highway$stateDefinition;
        if (definition != null && !definition.getProperties().isEmpty())
            cir.setReturnValue(metadata >= 0 && metadata < definition.getStateCount() / definition.getExtensionCount());
    }

    @Override public StateDefinition<?, ?> getStateDefinition() {
        return highway$stateDefinition;
    }
    @Override public BlockState defaultBlockState() {
        if (((Block) (Object) this).blockID == 0) return BlockState.AIR;
        if (highway$defaultState == null) throw new IllegalStateException("Block state definition is not initialized");
        return highway$defaultState;
    }
    @Override public void registerDefaultState(BlockState state) {
        if (net.minecraft.core.registries.BuiltInRegistries.isFrozen())
            throw new IllegalStateException("Block states already frozen");
        if (state == null || state.getBlock() != (Object) this) throw new IllegalArgumentException("Default state belongs to another block");
        if (highway$stateDefinition == null || state.getStateIndex() >= highway$stateDefinition.getStateCount())
            throw new IllegalArgumentException("Default state is outside this block state definition");
        highway$defaultState = state;
    }
    @Redirect(method = "tryPlaceFromHeldItem(IIILnet/minecraft/EnumFace;Lnet/minecraft/ItemStack;Lnet/minecraft/EntityPlayer;FFFZZZ)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Block;tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z"))
    private boolean highway$place(Block block, World world, int x, int y, int z, EnumFace face, int meta,
                                  Entity entity, boolean a, boolean b, boolean c, @Local(argsOnly = true) ItemStack stack) {
        if (!org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.accepts(block, world, stack)) return Placement.reject(world);
        boolean placed;
        if (BlockItemState.properties(block).isEmpty()) {
            placed = block.tryPlaceBlock(world, x, y, z, face, meta, entity, a, b, c);
        } else {
            placed = highway$placeState(block, world, x, y, z, face, meta, entity, a, b, c, stack);
        }
        if (placed && !c && !world.isRemote) {
            if (world.getBlockId(x, y, z) != block.blockID) {
                if (stack.has(net.minecraft.core.component.DataComponents.CONTAINER)
                        || stack.has(net.minecraft.core.component.DataComponents.CONTAINER_LOOT)
                        || stack.has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA))
                    return Placement.reject(world);
                return true;
            }
            try {
                org.moddedmite.fishloader.builtin.highway.game.item.StackPayloads.place(world, x, y, z, stack, entity);
            } catch (IllegalArgumentException invalid) {
                return Placement.reject(world);
            }
        }
        return placed;
    }

    @org.spongepowered.asm.mixin.Unique
    private boolean highway$placeState(Block block, World world, int x, int y, int z, EnumFace face, int meta,
                                       Entity entity, boolean a, boolean b, boolean c, ItemStack stack) {
        BlockState state;
        try {
            state = BlockItemState.restore(block, stack, meta);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        return StateWrite.apply(world, new BlockPos(x, y, z), state,
                () -> block.tryPlaceBlock(world, x, y, z, face, meta, entity, a, b, c));
    }

    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void highway$removeTile(World world, int x, int y, int z, int id, int meta, CallbackInfo ci) {
        if ((Object) this instanceof EntityBlock) world.removeBlockTileEntity(x, y, z);
    }

    @Shadow @Final @Mutable public static boolean[] opaqueCubeLookup;
    @Shadow @Final @Mutable public static int[] lightOpacity;
    @Shadow @Final @Mutable public static boolean[] canHaveLightValue;
    @Shadow @Final @Mutable public static int[] lightValue;
    @Shadow public static boolean[] useNeighborBrightness;
    @Shadow @Final @Mutable public static boolean[] is_normal_cube_lookup;
    @Shadow @Final @Mutable public static Block[] blocksList;

    @Override public void highway$growBlocks(int size) {
        opaqueCubeLookup = Arrays.copyOf(opaqueCubeLookup, size);
        lightOpacity = Arrays.copyOf(lightOpacity, size);
        canHaveLightValue = Arrays.copyOf(canHaveLightValue, size);
        lightValue = Arrays.copyOf(lightValue, size);
        useNeighborBrightness = Arrays.copyOf(useNeighborBrightness, size);
        is_normal_cube_lookup = Arrays.copyOf(is_normal_cube_lookup, size);
        blocksList = Arrays.copyOf(blocksList, size);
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

    @Redirect(method = {"idPicked", "getItemStacks()Ljava/util/List;",
            "dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;Lnet/minecraft/Block;)I"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/Block;blockID:I"), require = 3)
    private int highway$formId(Block block) {
        return ConstructionContext.formId(block);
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

    @org.spongepowered.asm.mixin.injection.Redirect(method="isLegalAt", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;isLegalOn(ILnet/minecraft/Block;I)Z"))
    private boolean highway$soil(Block plant, int meta, Block soil, int soilMeta, World level,
                                 int x, int y, int z, int placedMeta) {
        if (plant instanceof net.minecraft.BlockPlant && soil != null) {
            var pos = new BlockPos(x, y - 1, z);
            var state = ((net.minecraft.world.level.WorldBlockStateAccess)level).getBlockState(pos);
            var support = state.canSustainPlant(level, pos, EnumFace.TOP, BlockState.of(plant, meta));
            if (support != net.minecraft.util.TriState.DEFAULT) return support == net.minecraft.util.TriState.TRUE;
        }
        return plant.isLegalOn(meta, soil, soilMeta);
    }

    @Inject(method="dropXpOnBlockBreak", at=@At("HEAD"), cancellable=true)
    private void highway$reward(World world, int x, int y, int z, int xp, CallbackInfo ci) {
        if (org.moddedmite.fishloader.builtin.highway.game.block.HarvestExperience.capture(world,x,y,z,xp)) ci.cancel();
    }

    @Inject(method="doesBlockHideAdjacentSide", at=@At("HEAD"), cancellable=true)
    private static void highway$hide(net.minecraft.IBlockAccess view, int x, int y, int z, Block block, int side,
                                      CallbackInfoReturnable<Boolean> result) {
        if (block == null || !BlockOverrides.of(block).hiding() || !EnumFace.isValidOrdinal(side)) return;
        var face = EnumFace.get(side).getOpposite();
        var self = Highway.getBlockState(view,face.getNeighborX(x),face.getNeighborY(y),face.getNeighborZ(z));
        if (self.block() != block || !self.supportsExternalFaceHiding()) return;
        var neighbor = Highway.getBlockState(view,x,y,z);
        if (neighbor.hidesNeighborFace(view,new BlockPos(x,y,z),self,face)) result.setReturnValue(true);
    }

    @Redirect(method = "dropBlockAsItem_do", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean highway$deliver(World world, Entity entity, @Local(argsOnly = true) BlockBreakInfo info) {
        if (org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks.capturing(world))
            return world.spawnEntityInWorld(entity);
        return org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.emit(world, entity, info);
    }

    @Redirect(method = "dropBlockAsItem_do", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;addToSpawnPendingList(Lnet/minecraft/Entity;J)V"))
    private void highway$explosionDelivery(World world, Entity entity, long tick, @Local(argsOnly = true) BlockBreakInfo info) {
        if (org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.reserved(info))
            org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.emit(world, entity, info);
        else world.addToSpawnPendingList(entity, tick);
    }
}
