package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Chunk.class)
public abstract class HeightChunkMixin implements ExtendedChunk.Access {
    @Shadow private List[] entityLists;
    @Unique private ExtendedChunk highway$data;
    public ExtendedChunk highway$extended() { return highway$data; }

    @Inject(method="<init>(Lnet/minecraft/World;II)V",at=@At("RETURN"))
    private void highway$allocate(World world,int x,int z,CallbackInfo ci) {
        var layout = ExtendedChunk.layout(world);
        var chunk = (Chunk)(Object)this;
        if (layout==null || chunk.isEmpty()) return;
        highway$data = new ExtendedChunk(chunk,layout);
        entityLists = new List[layout.physical().getSectionsCount()];
        for (int i=0;i<entityLists.length;i++) entityLists[i] = new ArrayList<>();
    }

    // ChunkCache passes an inclusive interval including the one-block mesh border.
    @Inject(method="getAreLevelsEmpty",at=@At("HEAD"),cancellable=true)
    private void highway$empty(int from,int to,CallbackInfoReturnable<Boolean> ci) {
        var data = highway$data;
        if (data==null) return;
        int first = Math.max(from,data.heights.minY());
        int last = Math.min(to,data.heights.getMaxY());
        if (first<=last) {
            int end = data.heights.sectionIndex(last);
            for (int i=data.heights.sectionIndex(first);i<=end;i++) {
                if (!data.chunk.storageArrays[i].isEmpty()) {
                    ci.setReturnValue(false);
                    return;
                }
            }
        }
        ci.setReturnValue(true);
    }

    @Inject(method="getBlockID",at=@At("HEAD"),cancellable=true)
    private void highway$id(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        var data = highway$data;
        if (data!=null) ci.setReturnValue(data.heights.contains(y)
                ? data.chunk.storageArrays[data.heights.sectionIndex(y)].getExtBlockID(x,y&15,z) : 0);
    }

    @Inject(method="getBlockIDOptimized",at=@At("HEAD"),cancellable=true)
    private void highway$optimized(int xz,int y,CallbackInfoReturnable<Integer> ci) {
        if (highway$data!=null) ci.setReturnValue(highway$data.chunk.getBlockID(xz&15,y,(xz>>4)&15));
    }

    @Inject(method="getBlockMetadata",at=@At("HEAD"),cancellable=true)
    private void highway$metadata(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        var data = highway$data;
        if (data!=null) ci.setReturnValue(data.heights.contains(y)
                ? data.chunk.storageArrays[data.heights.sectionIndex(y)].getExtBlockMetadata(x,y&15,z) : 0);
    }

    // Translate only the array subscript. All callbacks still receive absolute block coordinates.
    @Redirect(method={"setBlockIDWithMetadata","setBlockMetadata","setLightValue","setSkylightValue","setBlocklightValue"},
            at=@At(value="FIELD",
            target="Lnet/minecraft/Chunk;storageArrays:[Lnet/minecraft/ExtendedBlockStorage;",
            args="array=get",ordinal=0),require=5)
    private ExtendedBlockStorage highway$section(ExtendedBlockStorage[] sections,int sectionY) {
        return sections[highway$data==null ? sectionY : highway$data.heights.getSectionIndexFromSectionY(sectionY)];
    }

    @Inject(method="setBlockIDWithMetadata",at=@At("HEAD"),cancellable=true)
    private void highway$check(int x,int y,int z,int id,int meta,int old,CallbackInfoReturnable<Boolean> ci) {
        if (highway$data!=null && !highway$data.heights.contains(y)) ci.setReturnValue(false);
    }

    @Inject(method="setBlockMetadata",at=@At("HEAD"),cancellable=true)
    private void highway$checkMeta(int x,int y,int z,int meta,CallbackInfoReturnable<Boolean> ci) {
        if (highway$data!=null && !highway$data.heights.contains(y)) ci.setReturnValue(false);
    }

    @Inject(method={"canBlockSeeTheSky","canBlockSeeTheSkyForNonEmptyChunk"},at=@At("HEAD"),cancellable=true)
    private void highway$visible(CallbackInfoReturnable<Boolean> ci) {
        if (highway$data!=null && (!highway$data.layout.hasSkyLight() || highway$data.layout.hasCeiling()))
            ci.setReturnValue(false);
    }

    @Inject(method={"generateHeightMap","generateSkylightMap"},at=@At("HEAD"),cancellable=true)
    private void highway$rebuild(CallbackInfo ci) {
        if (highway$data!=null) {
            highway$data.relight();
            ci.cancel();
        }
    }

    // R196 encodes queued Y as an unsigned byte. Extended chunks repair from live sources immediately.
    @Inject(method={"addPendingSkylightUpdate","addPendingBlocklightUpdate"},at=@At("HEAD"),cancellable=true)
    private void highway$repair(CallbackInfo ci) {
        if (highway$data!=null) {
            highway$data.relight();
            ci.cancel();
        }
    }

    @Inject(method="relightBlock",at=@At("HEAD"),cancellable=true)
    private void highway$defer(CallbackInfo ci) {
        if (highway$data!=null) ci.cancel();
    }

    @Inject(method={"setBlockIDWithMetadata","setBlockMetadata"},at=@At("RETURN"))
    private void highway$refresh(CallbackInfoReturnable<Boolean> ci) {
        if (highway$data!=null && ci.getReturnValueZ()) highway$data.relight();
    }

    @Inject(method="onChunkLoad",at=@At("RETURN"))
    private void highway$edges(CallbackInfo ci) {
        if (highway$data!=null) {
            highway$data.relight();
            highway$data.spawnOriginalMobs();
        }
    }

    @Inject(method={"getPrecipitationHeight","getPrecipitationHeightNew"},at=@At("HEAD"),cancellable=true)
    private void highway$precipitation(int x,int z,CallbackInfoReturnable<Integer> ci) {
        if (highway$data!=null) ci.setReturnValue(highway$data.chunk.precipitationHeightMap[z*16+x]);
    }

    @Inject(method={"getSavedLightValue","getSavedLightValueForNonEmptyChunk"},at=@At("HEAD"),cancellable=true)
    private void highway$light(EnumSkyBlock type,int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (highway$data!=null) ci.setReturnValue(highway$data.light(type==EnumSkyBlock.Sky,x,y,z));
    }

    @Inject(method={"getSavedSkylightValue","getSavedSkylightValueForNonEmptyChunk"},at=@At("HEAD"),cancellable=true)
    private void highway$sky(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (highway$data!=null) ci.setReturnValue(highway$data.light(true,x,y,z));
    }

    @Inject(method={"getSavedBlocklightValue","getSavedBlocklightValueForNonEmptyChunk"},at=@At("HEAD"),cancellable=true)
    private void highway$block(int x,int y,int z,CallbackInfoReturnable<Integer> ci) {
        if (highway$data!=null) ci.setReturnValue(highway$data.light(false,x,y,z));
    }

    @Inject(method="getBlockLightValue",at=@At("HEAD"),cancellable=true)
    private void highway$combined(int x,int y,int z,int dark,CallbackInfoReturnable<Integer> ci) {
        if (highway$data!=null) ci.setReturnValue(Math.max(highway$data.light(false,x,y,z),highway$data.light(true,x,y,z)-dark));
    }

    @Redirect(method={"getEntitiesWithinAABBForEntity","getEntitiesOfTypeWithinAAAB"},
            at=@At(value="INVOKE",target="Lnet/minecraft/MathHelper;floor_double(D)I"),require=4)
    private int highway$bucket(double section) {
        return highway$data==null ? MathHelper.floor_double(section) : ExtendedChunk.bucket(highway$data.heights,section*16);
    }

    @ModifyConstant(method="removeEntityThoroughly",constant=@Constant(intValue=16))
    private int highway$bucketCount(int count) { return highway$data==null ? count : entityLists.length; }
}
