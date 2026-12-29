package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(World.class)
public abstract class HeightWorldMixin {
    @Inject(method="isWithinBlockBounds",at=@At("HEAD"),cancellable=true)
    private void highway$bounds(int x,int y,int z,CallbackInfoReturnable<Boolean> ci) {
        var world = (World)(Object)this;
        var layout = ExtendedChunk.layout(world);
        if (layout!=null) ci.setReturnValue(layout.physical().contains(y) && world.isWithinBlockDomain(x,z));
    }

    @Inject(method={"getHeight","getActualHeight"},at=@At("HEAD"),cancellable=true)
    private void highway$height(CallbackInfoReturnable<Integer> ci) {
        var layout = ExtendedChunk.layout((World)(Object)this);
        if (layout!=null) ci.setReturnValue(layout.physical().height());
    }

    // Match only the implicit zero in the Y comparison. Literal zeros include list indices and return values.
    @ModifyConstant(method={"getBlockTileEntity","setBlockMetadataWithNotify","getBlockLightValue_do",
            "blockExists","checkChunksExist(IIIIIIZ)Z"},
            constant=@Constant(expandZeroConditions=Constant.Condition.LESS_THAN_ZERO),require=5,allow=5)
    private int highway$min(int original) {
        var layout = ExtendedChunk.layout((World)(Object)this);
        return layout==null ? original : layout.physical().minY();
    }

    @ModifyConstant(method={"getBlockTileEntity","setBlockMetadataWithNotify","getBlockLightValue_do",
            "blockExists","checkChunksExist(IIIIIIZ)Z"},constant=@Constant(intValue=256),require=5)
    private int highway$end(int original) {
        var layout = ExtendedChunk.layout((World)(Object)this);
        return layout==null ? original : layout.physical().endY();
    }

    @ModifyConstant(method="getBlockLightValue_do",constant=@Constant(intValue=255))
    private int highway$max(int original) {
        var layout = ExtendedChunk.layout((World)(Object)this);
        return layout==null ? original : layout.physical().getMaxY();
    }

    @Inject(method="getBlockId",at=@At("HEAD"),cancellable=true)
    private void highway$block(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        var world = (World)(Object)this;
        if (ExtendedChunk.layout(world)!=null) ci.setReturnValue(world.isWithinBlockBounds(x,y,z)
                ? world.getChunkFromChunkCoords(x>>4,z>>4).getBlockID(x&15,y,z&15) : 0);
    }

    @Inject(method="hasSkylight",at=@At("HEAD"),cancellable=true)
    private void highway$hasSky(CallbackInfoReturnable<Boolean> ci) {
        var layout = ExtendedChunk.layout((World)(Object)this);
        if (layout!=null) ci.setReturnValue(layout.hasSkyLight());
    }

    @Inject(method="getFullBlockLightValue",at=@At("HEAD"),cancellable=true)
    private void highway$fullLight(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (ExtendedChunk.layout((World)(Object)this)!=null)
            ci.setReturnValue(Math.max(highway$read(false,x,y,z),highway$read(true,x,y,z)));
    }

    @Inject(method="getSavedLightValueMITE",at=@At("HEAD"),cancellable=true)
    private void highway$cached(EnumSkyBlock type,int x,int y,int z,Chunk chunk,CallbackInfoReturnable<Integer> ci) {
        var data=ExtendedChunk.of(chunk);
        if (data!=null) ci.setReturnValue(data.light(type==EnumSkyBlock.Sky,x,y,z));
    }

    @Inject(method="getSavedBlocklightValueMITE",at=@At("HEAD"),cancellable=true)
    private void highway$cachedBlock(int x,int y,int z,Chunk chunk,CallbackInfoReturnable<Integer> ci) {
        var data=ExtendedChunk.of(chunk);
        if (data!=null) ci.setReturnValue(data.light(false,x,y,z));
    }

    @Inject(method="getSavedSkylightValueMITE",at=@At("HEAD"),cancellable=true)
    private void highway$cachedSky(int x,int y,int z,Chunk chunk,CallbackInfoReturnable<Integer> ci) {
        var data=ExtendedChunk.of(chunk);
        if (data!=null) ci.setReturnValue(data.light(true,x,y,z));
    }

    @Unique private int highway$read(boolean sky,int x,int y,int z) {
        var world = (World)(Object)this;
        var data = ExtendedChunk.of(world.getChunkProvider().getChunkIfItExists(x>>4,z>>4));
        return data==null ? 0 : data.light(sky,x,y,z);
    }

    @Inject(method={"getSavedLightValue","getSkyBlockTypeBrightness"},at=@At("HEAD"),cancellable=true)
    private void highway$light(EnumSkyBlock type,int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (ExtendedChunk.layout((World)(Object)this)!=null) ci.setReturnValue(highway$read(type==EnumSkyBlock.Sky,x,y,z));
    }

    @Inject(method="getSavedSkylightValue",at=@At("HEAD"),cancellable=true)
    private void highway$sky(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (ExtendedChunk.layout((World)(Object)this)!=null) ci.setReturnValue(highway$read(true,x,y,z));
    }

    @Inject(method="getSavedBlocklightValue",at=@At("HEAD"),cancellable=true)
    private void highway$blockLight(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (ExtendedChunk.layout((World)(Object)this)!=null) ci.setReturnValue(highway$read(false,x,y,z));
    }

    @Inject(method={"updateAllLightTypes","propagateBlocklight","propagateSkylight","updateLightByType"},
            at=@At("HEAD"),cancellable=true)
    private void highway$skipLegacyLight(CallbackInfo ci) {
        if (ExtendedChunk.layout((World)(Object)this)!=null) ci.cancel();
    }
}
