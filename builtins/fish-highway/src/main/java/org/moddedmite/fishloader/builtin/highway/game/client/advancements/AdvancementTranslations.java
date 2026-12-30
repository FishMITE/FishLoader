package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import java.util.Map;
import org.moddedmite.fishloader.builtin.mite.api.LanguageReloadListener;

/** Defaults are installed before resource packs so each client can override the text. */
public final class AdvancementTranslations implements LanguageReloadListener {
    @Override public void reload(Map<String,String> translations, String language) {
        if (!language.equalsIgnoreCase("en_US") && !language.equalsIgnoreCase("zh_CN")) return;
        boolean zh = language.equalsIgnoreCase("zh_CN");
        translations.put("commands.neoforge.tags.error.unknown_registry", zh ? "未知注册表 ‘%s’" : "Unknown registry '%s'");
        translations.put("commands.neoforge.tags.error.unknown_tag", zh ? "未知标签 ‘%s’ 在注册表 ‘%s’ 中" : "Unknown tag '%s' in registry '%s'");
        translations.put("commands.neoforge.tags.error.unknown_element", zh ? "未知元素 ‘%s’ 在注册表 ‘%s’ 中" : "Unknown element '%s' in registry '%s'");
        translations.put("commands.neoforge.tags.registry_key", zh ? "%s" : "%s");
        translations.put("commands.neoforge.tags.tag_count", zh ? "标签：%s" : "Tags: %s");
        translations.put("commands.neoforge.tags.copy_tag_names", zh ? "点击复制所有标签名称到剪贴板" : "Click to copy all tag names to clipboard");
        translations.put("commands.neoforge.tags.element_count", zh ? "元素：%s" : "Elements: %s");
        translations.put("commands.neoforge.tags.copy_element_names", zh ? "点击复制所有元素名称到剪贴板" : "Click to copy all element names to clipboard");
        translations.put("commands.neoforge.tags.tag_key", zh ? "%s / %s" : "%s / %s");
        translations.put("commands.neoforge.tags.containing_tag_count", zh ? "包含标签：%s" : "Containing tags: %s");
        translations.put("commands.neoforge.tags.element", zh ? "%s：%s" : "%s : %s");
        translations.put("commands.neoforge.tags.page_info", zh ? "%s <page %s / %s>" : "%s <page %s / %s>");
        translations.put("fish.fuel.heat", zh ? "燃料热量 %1$s 级，燃烧 %2$s 刻" : "Fuel heat %1$s, burns for %2$s ticks");
        translations.put("fish.furnace.max", zh ? "最高温度 %1$s 级" : "Maximum heat %1$s");
        translations.put("fish.bench.tier", zh ? "工作台等级 %1$s，速度 +%2$s%%" : "Workbench tier %1$s, speed +%2$s%%");
        translations.put("advancements.toast.task", zh ? "取得进度！" : "Advancement Made!");
        translations.put("advancements.toast.goal", zh ? "达成目标！" : "Goal Reached!");
        translations.put("advancements.toast.challenge", zh ? "完成挑战！" : "Challenge Complete!");
        translations.put("chat.type.advancement.task", zh ? "%1$s 取得了进度 %2$s" : "%1$s has made the advancement %2$s");
        translations.put("chat.type.advancement.goal", zh ? "%1$s 达成了目标 %2$s" : "%1$s has reached the goal %2$s");
        translations.put("chat.type.advancement.challenge", zh ? "%1$s 完成了挑战 %2$s" : "%1$s has completed the challenge %2$s");
    }
}
