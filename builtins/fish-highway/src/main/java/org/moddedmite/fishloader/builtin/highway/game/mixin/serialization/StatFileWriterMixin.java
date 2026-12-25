package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.StatBase;
import net.minecraft.StatFileWriter;
import net.minecraft.StatList;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.util.Map;

@Mixin(StatFileWriter.class)
public abstract class StatFileWriterMixin {
    // R196 also relocates stats_*.dat from its input directory. Isolate both paths.
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static File highway$statsDirectory(File root) {
        File directory = new File(root, "fish-highway");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new RegistrySerializationException("Cannot create " + directory);
        }
        return directory;
    }

    @Redirect(method = "func_77441_a", at = @At(value = "INVOKE",
            target = "Ljava/lang/StringBuilder;append(I)Ljava/lang/StringBuilder;"), allow = 1)
    private static StringBuilder highway$writeStat(StringBuilder json, int id) {
        return json.append(StatSerialization.clientKey(StatList.getStat(id)));
    }

    @Redirect(method = "func_77453_b", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/lang/Integer;parseInt(Ljava/lang/String;)I"))
    private static int highway$readStat(String key) {
        return StatSerialization.clientId(key);
    }

    @Inject(method = "func_77453_b", at = @At("RETURN"))
    private static void highway$verifyChecksum(CallbackInfoReturnable<Map<?, ?>> ci) {
        if (ci.getReturnValue() == null) throw new RegistrySerializationException("Invalid client statistics checksum");
    }

    @Inject(method = "func_77453_b", at = @At(value = "INVOKE",
            target = "Largo/saj/InvalidSyntaxException;printStackTrace()V"))
    private static void highway$invalidJson(CallbackInfoReturnable<Map<?, ?>> ci) {
        throw new RegistrySerializationException("Invalid client statistics JSON");
    }

    // The original GUID is derived from the numeric slot. Keep the game's checksum algorithm.
    @Redirect(method = {"func_77441_a", "func_77453_b"}, at = @At(value = "FIELD",
            target = "Lnet/minecraft/StatBase;statGuid:Ljava/lang/String;"), require = 2, allow = 2)
    private static String highway$checksumKey(StatBase stat) {
        return StatSerialization.clientKey(stat);
    }
}
