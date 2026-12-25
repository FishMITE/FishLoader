package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(NetClientHandler.class)
public abstract class ClientMappingMixin {
    @Shadow private WorldClient worldClient;

    @Inject(method = "handleMultiBlockChange(Lnet/minecraft/Packet97MultiBlockChange;)V",
            at = @At("HEAD"), cancellable = true)
    private void highway$changes(Packet97MultiBlockChange packet, CallbackInfo ci) {
        RegistryConnection.ids().changes(packet.getBytes(), packet.num_blocks, packet.chunk_x, packet.chunk_z,
                (x, y, z, id, metadata) -> {
                    worldClient.setBlockAndMetadataAndInvalidate(x, y, z, id, metadata);
                    if (worldClient.hasSkylight()) {
                        worldClient.getChunkFromBlockCoords(x, z).addPendingSkylightUpdate(x, y, z);
                    }
                });
        ci.cancel();
    }

    // Packet52 already packs 12 ID bits followed by 4 metadata bits in R196.
    @ModifyArg(method = "handleMultiBlockChange(Lnet/minecraft/Packet52MultiBlockChange;)V", index = 3,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/WorldClient;setBlockAndMetadataAndInvalidate(IIIII)Z"))
    private int highway$change(int slot) {
        return RegistryConnection.ids().block(slot);
    }

    // Signal payloads are polymorphic. Translate only the typed consumers, never arbitrary shorts or ints.
    @ModifyArg(method = {"handleSimpleSignal", "handleEntityFX"}, index = 0, require = 4, allow = 4,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Item;getItem(I)Lnet/minecraft/Item;"))
    private int highway$signalItem(int slot) {
        return slot <= 0 ? slot : RegistryConnection.ids().item(slot);
    }

    @ModifyArg(method = "handleSimpleSignal", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/StatList;getStat(I)Lnet/minecraft/StatBase;"))
    private int highway$achievement(int stat) {
        return RegistryConnection.ids().stat(stat);
    }

    @ModifyExpressionValue(method = "handleBlockFX", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Packet85SimpleSignal;getInteger()I"), allow = 1)
    private int highway$effectBlocks(int packed) {
        var ids = RegistryConnection.ids();
        return (packed & 0xf000f000) | ids.block(packed & 4095) | ids.block((packed >>> 16) & 4095) << 16;
    }

    @ModifyConstant(method = "handleBlockFX", constant = {@Constant(intValue = 255), @Constant(intValue = 8),
            @Constant(intValue = 12), @Constant(intValue = 20)}, require = 5, allow = 5,
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/EnumBlockFX;destroy:Lnet/minecraft/EnumBlockFX;")))
    private int highway$destroyEffect(int value) {
        return switch (value) {
            case 255 -> 4095;
            case 8 -> 12;
            case 12 -> 16;
            case 20 -> 28;
            default -> throw new AssertionError(value);
        };
    }

    @ModifyArg(method = "handleEntityMetadata", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/DataWatcher;updateWatchedObjectsFromList(Ljava/util/List;)V"))
    private List<?> highway$metadata(List<?> entries, @Local(index = 2) Entity entity) {
        return RegistryConnection.ids().metadata(entity, entries);
    }

    @ModifyArg(method = "handleMobSpawn", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/DataWatcher;updateWatchedObjectsFromList(Ljava/util/List;)V"))
    private List<?> highway$spawn(List<?> entries, @Local(index = 10) EntityLiving entity) {
        return RegistryConnection.ids().metadata(entity, entries);
    }
}
