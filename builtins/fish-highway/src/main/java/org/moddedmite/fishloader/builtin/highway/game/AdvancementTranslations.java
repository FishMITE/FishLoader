package org.moddedmite.fishloader.builtin.highway.game;

import java.util.Map;
import org.moddedmite.fishloader.builtin.mite.api.LanguageReloadListener;

/** Defaults are installed before resource packs so each client can override the text. */
public final class AdvancementTranslations implements LanguageReloadListener {
    @Override public void reload(Map<String,String> translations, String language) {
        if (!language.equalsIgnoreCase("en_US") && !language.equalsIgnoreCase("zh_CN")) return;
        boolean zh = language.equalsIgnoreCase("zh_CN");
        translations.put("advancements.toast.task", zh ? "取得进度！" : "Advancement Made!");
        translations.put("advancements.toast.goal", zh ? "达成目标！" : "Goal Reached!");
        translations.put("advancements.toast.challenge", zh ? "完成挑战！" : "Challenge Complete!");
        translations.put("chat.type.advancement.task", zh ? "%1$s 取得了进度 %2$s" : "%1$s has made the advancement %2$s");
        translations.put("chat.type.advancement.goal", zh ? "%1$s 达成了目标 %2$s" : "%1$s has reached the goal %2$s");
        translations.put("chat.type.advancement.challenge", zh ? "%1$s 完成了挑战 %2$s" : "%1$s has completed the challenge %2$s");
    }
}
