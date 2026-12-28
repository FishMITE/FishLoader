package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.ExtendedBlockStorage;
import net.minecraft.Block;
import org.moddedmite.fishloader.builtin.highway.game.block.BlockDiagnostics;
import org.moddedmite.fishloader.builtin.highway.game.serialization.palette.SectionIntStorage;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExtendedBlockStorage.class)
public abstract class ExtendedBlockStorageMixin implements WideSection {
    @Shadow private int blockRefCount;
    @Shadow private int tickRefCount;
    @Shadow public abstract int getExtBlockID(int x, int y, int z);
    @Unique private SectionIntStorage highway$wide;
    @Unique private SectionIntStorage highway$extensions;

    @Override public boolean highway$hasPalette() {
        return highway$wide != null || highway$extensions != null;
    }

    @Override public BlockDiagnostics.Section highway$layout() {
        var section = (ExtendedBlockStorage) (Object) this;
        String nativeLayout = section.getBlockMSBArray() == null ? "legacy/8" : "legacy/12";
        return new BlockDiagnostics.Section(highway$wide == null ? nativeLayout : highway$wide.layout(),
                highway$extensions == null ? "none" : highway$extensions.layout(), highway$payloadBytes());
    }

    @Override public int highway$payloadBytes() {
        return (highway$wide == null ? 0 : highway$wide.payloadBytes())
                + (highway$extensions == null ? 0 : highway$extensions.payloadBytes());
    }

    @Override public int[] highway$blocks() {
        return highway$wide == null ? null : highway$wide.snapshot();
    }

    @Override public int[] highway$extensions() {
        return highway$extensions == null ? null : highway$extensions.snapshot();
    }

    @Override public int highway$extension(int index) {
        return highway$extensions == null ? 0 : highway$extensions.get(index);
    }

    @Override public void highway$extension(int index, int encoded) {
        if (highway$extensions == null) {
            if (encoded == 0) return;
            highway$extensions = new SectionIntStorage(0);
        }
        highway$extensions.set(index, encoded);
        if (highway$extensions.uniformZero()) highway$extensions = null;
    }

    @Override public void highway$reset() {
        highway$wide = null;
        highway$extensions = null;
    }

    @Override public void highway$load(int[] blocks) {
        if (blocks.length != 4096) throw new IllegalArgumentException("Invalid section size");
        int count = 0, ticking = 0;
        for (int id : blocks) {
            if (id == 0) continue;
            if (id < 0 || id >= Block.blocksList.length || Block.blocksList[id] == null)
                throw new IllegalArgumentException("Unknown block " + id);
            count++;
            if (Block.blocksList[id].getTickRandomly()) ticking++;
        }
        highway$wide = SectionIntStorage.copyOf(blocks);
        blockRefCount = count;
        tickRefCount = ticking;
    }

    @Inject(method = "getExtBlockID", at = @At("HEAD"), cancellable = true)
    private void highway$read(int x, int y, int z, CallbackInfoReturnable<Integer> result) {
        if (highway$wide != null) result.setReturnValue(highway$wide.get(y << 8 | z << 4 | x));
    }

    @Inject(method = "removeInvalidBlocks", at = @At("HEAD"), cancellable = true)
    private void highway$recount(CallbackInfo ci) {
        if (highway$wide != null) {
            highway$load(highway$wide.snapshot());
            ci.cancel();
        }
    }

    @Inject(method = "setExtBlockID", at = @At("HEAD"), cancellable = true)
    private void highway$checkSlot(int x, int y, int z, int slot, CallbackInfo ci) {
        if (slot < 0 || slot >= Block.blocksList.length || (slot > 4095 && Block.blocksList[slot] == null)) {
            throw new IllegalArgumentException("Invalid section block slot " + slot);
        }
        if (highway$extensions != null && getExtBlockID(x, y, z) != slot)
            highway$extension(y << 8 | z << 4 | x, 0);
        if (highway$wide == null) {
            if (slot <= 4095) return;
            int[] blocks = new int[4096];
            for (int i = 0; i < blocks.length; i++) blocks[i] = getExtBlockID(i & 15, i >>> 8, i >> 4 & 15);
            highway$load(blocks);
        }
        int index = y << 8 | z << 4 | x;
        int old = highway$wide.get(index);
        if (slot != 0 && Block.blocksList[slot] == null) throw new IllegalArgumentException("Unknown block " + slot);
        if (old != 0) {
            blockRefCount--;
            if (Block.blocksList[old].getTickRandomly()) tickRefCount--;
        }
        if (slot != 0) {
            blockRefCount++;
            if (Block.blocksList[slot].getTickRandomly()) tickRefCount++;
        }
        highway$wide.set(index, slot);
        ci.cancel();
    }

    // R196 reports each use of the optional high nibble as an error.
    @Redirect(method = "setExtBlockID", require = 3, allow = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Debug;setErrorMessage(Ljava/lang/String;)V"))
    private void highway$allowHighBits(String message) {}
}
