package org.moddedmite.fishloader.builtin.resource.game.mixin;

import java.util.HashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import net.minecraft.Language;
import net.minecraft.LanguageManager;
import net.minecraft.ResourceManager;
import org.moddedmite.fishloader.builtin.resource.game.language.LanguageMetadataSection;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;
import org.moddedmite.fishloader.builtin.resource.game.ClientPackResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LanguageManager.class)
public abstract class LanguageManagerMixin {
    @Shadow private Map<String, Language> languageMap;
    @Shadow private String currentLanguage;

    // The R196 pre-scan runs before Mod and MITE packs are mounted. Use the final selection.
    @Inject(method = "onResourceManagerReload", at = @At("HEAD"), require = 1)
    private void fishloader$extractLanguages(ResourceManager manager, CallbackInfo ci) {
        if (!(manager instanceof ClientPackSource source)) return;
        var languages = new HashMap<String, Language>();
        source.fishloader$clientResources().listPacks().forEach(pack -> {
            try {
                var metadata = pack.getMetadataSection(LanguageMetadataSection.TYPE);
                if (metadata == null) return;
                metadata.languages().forEach((code, info) -> {
                    String key = ClientPackResources.legacyCode(code.toLowerCase(Locale.ROOT));
                    languages.putIfAbsent(key, new Language(key, info.region(), info.name(), info.bidirectional()));
                });
            } catch (Exception ex) {
                System.getLogger("fish-resource").log(System.Logger.Level.WARNING,
                        "Unable to parse language metadata from " + pack.packId(), ex);
            }
        });
        languages.putIfAbsent("en_US", new Language("en_US", "US", "English", false));
        languageMap = languages;
        currentLanguage = ClientPackResources.legacyCode(currentLanguage.toLowerCase(Locale.ROOT));
    }

    // A removed language must not continue to contribute stale translations from other packs.
    @ModifyArg(method = "onResourceManagerReload", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Locale;loadLocaleDataFiles(Lnet/minecraft/ResourceManager;Ljava/util/List;)V"),
            index = 1, require = 1)
    private List<String> fishloader$languageStack(List<String> stack) {
        return languageMap.containsKey(currentLanguage) ? stack : List.of("en_US", "MITE");
    }
}
