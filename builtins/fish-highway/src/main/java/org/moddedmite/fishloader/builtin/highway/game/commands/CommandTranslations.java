package org.moddedmite.fishloader.builtin.highway.game.commands;

import java.util.Map;
import org.moddedmite.fishloader.builtin.mite.api.LanguageReloadListener;

/** Default en_US / zh_CN translations for Brigadier commands, errors, and selector tooltips. */
public final class CommandTranslations implements LanguageReloadListener {
    @Override
    public void reload(Map<String, String> translations, String language) {
        if (!language.equalsIgnoreCase("en_US") && !language.equalsIgnoreCase("zh_CN")) {
            return;
        }
        populate(translations, language.equalsIgnoreCase("zh_CN"));
    }

    public static void populate(Map<String, String> translations, boolean zh) {
        // Context & generic
        translations.put("command.context.here", zh ? "<--[此处]" : "<--[HERE]");
        translations.put("command.context.parse_error", zh ? "%s，位于位置 %s：%s" : "%s at position %s: %s");
        translations.put("command.failed", zh ? "命令执行失败：%s" : "Command failed: %s");
        translations.put("permissions.requires.player", zh ? "该命令需要由玩家执行" : "This command requires a player");
        translations.put("permissions.requires.entity", zh ? "该命令需要由实体执行" : "This command requires an entity");
        translations.put("commands.fish.config.reload.denied",
                zh ? "只有控制台或局域网主机可以重载配置" : "Only the console or local host may reload configs");
        translations.put("commands.fish.config.none", zh ? "未找到匹配的配置" : "No matching config");

        // Builtin command feedback & exceptions
        translations.put("commands.help.failed",
                zh ? "未知命令或权限不足" : "Unknown command or insufficient permissions");
        translations.put("commands.setblock.failed", zh ? "无法放置该方块" : "Could not set the block");
        translations.put("commands.setblock.success",
                zh ? "已将 %s, %s, %s 处的方块更改为 %s" : "Changed the block at %s, %s, %s to %s");
        translations.put("commands.summon.failed", zh ? "无法召唤实体" : "Unable to summon entity");
        translations.put("commands.summon.success", zh ? "已召唤新的 %s" : "Summoned new %s");
        translations.put("commands.time.no_world", zh ? "没有可用的世界" : "No world available");
        translations.put("commands.time.query", zh ? "当前时间为 %s" : "The time is %s");
        translations.put("commands.time.set.clock", zh ? "已将时钟 %s 设置为 %s" : "Set %s clock to %s");
        translations.put("commands.time.added.clock", zh ? "已增加 %s 刻至时钟 %s" : "Added %s ticks to %s");
        translations.put("commands.time.paused", zh ? "已暂停时钟 %s" : "Paused %s clock");
        translations.put("commands.time.resumed", zh ? "已恢复时钟 %s" : "Resumed %s clock");
        translations.put("commands.time.rate", zh ? "已将时钟 %s 的速率设置为 %s" : "Set %s clock rate to %s");
        translations.put("commands.time.unknown_clock", zh ? "未知时钟“%s”" : "Unknown clock '%s'");
        translations.put("commands.time.unknown_marker", zh ? "未知时间标记“%s”（时钟“%s”）" : "Unknown time marker '%s' for clock '%s'");
        translations.put("commands.kill.success.single", zh ? "已杀死 %s" : "Killed %s");
        translations.put("commands.kill.success.multiple", zh ? "已杀死 %s 个实体" : "Killed %s entities");
        translations.put("commands.effect.give.failed",
                zh ? "无法施加该效果（目标免疫效果，或已有更强的效果）"
                        : "Unable to apply this effect (the target is either immune to effects, or has something stronger)");
        translations.put("commands.effect.give.success.multiple",
                zh ? "已将效果 %s 施加给 %s 个目标" : "Applied effect %s to %s targets");
        translations.put("commands.effect.clear.everything.failed",
                zh ? "目标没有任何可移除的效果" : "Target has no effects to remove");
        translations.put("commands.effect.clear.everything.success.multiple",
                zh ? "已移除 %s 个目标的所有效果" : "Removed every effect from %s targets");
        translations.put("commands.effect.clear.specific.failed",
                zh ? "目标没有指定的效果" : "Target doesn't have the requested effect");
        translations.put("commands.effect.clear.specific.success.multiple",
                zh ? "已从 %2$s 个目标移除效果 %1$s" : "Removed effect %1$s from %2$s targets");
        translations.put("commands.enchant.failed.level",
                zh ? "%s 高于该附魔支持的最大等级 %s" : "%s is higher than the maximum level of %s supported by that enchantment");
        translations.put("commands.enchant.failed.unknown", zh ? "未知附魔 %s" : "Unknown enchantment %s");
        translations.put("commands.enchant.failed",
                zh ? "没有变化。目标未持有物品，或无法应用该附魔"
                        : "Nothing changed. The target is either not holding an item or the enchantment cannot be applied");
        translations.put("commands.teleport.success.entity.multiple",
                zh ? "已将 %s 个实体传送至 %s" : "Teleported %s entities to %s");
        translations.put("commands.teleport.success.location.multiple",
                zh ? "已将 %s 个实体传送至 %s" : "Teleported %s entities to %s");
        translations.put("commands.teleport.transfer.preparing",
                zh ? "正在为 %s 准备跨维度传送" : "Preparing transfer for %s");
        translations.put("commands.teleport.transfer.success", zh ? "已将 %s 传送至 %s" : "Teleported %s to %s");
        translations.put("commands.teleport.transfer.failed", zh ? "无法将 %s 传送至 %s" : "Could not transfer %s to %s");
        translations.put("commands.teleport.transfer.failed.reason",
                zh ? "无法传送 %s（%s）" : "Could not transfer %s (%s)");

        // Argument & SNBT parse errors + selector tooltips
        translations.put("argument.color.invalid", zh ? "未知颜色“%s”" : "Unknown color '%s'");
        translations.put("argument.dimension.invalid", zh ? "未知维度“%s”" : "Unknown dimension '%s'");
        translations.put("argument.gamemode.invalid", zh ? "无效的游戏模式“%s”" : "Invalid game mode '%s'");
        translations.put("argument.id.invalid", zh ? "无效的标识符" : "Invalid identifier");
        translations.put("argument.pattern.invalid", zh ? "无效的正则表达式：%s" : "Invalid regex pattern: %s");
        translations.put("argument.range.empty", zh ? "需要数值或数值范围" : "Expected value or range of values");
        translations.put("argument.range.swapped", zh ? "最小值不能大于最大值" : "Min cannot be bigger than max");
        translations.put("argument.resource.not_found",
                zh ? "注册表“%2$s”中不存在元素“%1$s”" : "Unknown element '%1$s' for registry '%2$s'");
        translations.put("argument.resource.invalid_key",
                zh ? "键“%1$s”不属于注册表“%2$s”" : "Key '%1$s' does not belong to registry '%2$s'");
        translations.put("argument.resource.invalid_key_or_tag",
                zh ? "“%1$s”不属于注册表“%2$s”" : "'%1$s' does not belong to registry '%2$s'");
        translations.put("argument.resource_tag.not_found",
                zh ? "注册表“%2$s”中不存在标签“#%1$s”" : "Unknown tag '#%1$s' for registry '%2$s'");
        translations.put("argument.string_representable.invalid", zh ? "无效的值“%s”" : "Invalid value '%s'");
        translations.put("argument.enum.invalid",
                zh ? "无效的枚举值“%s”，应为以下之一：%s" : "Invalid enum value '%s', expected one of: %s");
        translations.put("argument.time.invalid_unit", zh ? "无效的时间单位" : "Invalid unit");
        translations.put("argument.time.tick_count_too_low",
                zh ? "刻数不能小于 %s，实际为 %s" : "Tick count must not be less than %s, found %s");
        translations.put("argument.uuid.invalid", zh ? "无效的 UUID" : "Invalid UUID");
        translations.put("argument.block.id.invalid", zh ? "未知方块“%s”" : "Unknown block '%s'");
        translations.put("argument.pos.unloaded", zh ? "该位置尚未加载" : "That position is not loaded");
        translations.put("argument.rotation.incomplete",
                zh ? "不完整（需要 2 个旋转角度）" : "Incomplete (expected 2 rotation angles)");
        translations.put("argument.pos2d.incomplete",
                zh ? "不完整（需要 2 个坐标）" : "Incomplete (expected 2 coordinates)");
        translations.put("argument.pos.incomplete",
                zh ? "不完整（需要 3 个坐标）" : "Incomplete (expected 3 coordinates)");
        translations.put("argument.pos.mixed",
                zh ? "不能混用世界坐标与局部坐标" : "Cannot mix world & local coordinates");
        translations.put("argument.pos.missing.double", zh ? "需要浮点数坐标" : "Expected double coordinate");
        translations.put("argument.pos.missing.int", zh ? "需要整数坐标" : "Expected integer coordinate");
        translations.put("argument.item.id.invalid", zh ? "未知物品“%s”" : "Unknown item '%s'");
        translations.put("argument.item.component.unknown", zh ? "未知组件“%s”" : "Unknown component '%s'");
        translations.put("argument.item.component.transient",
                zh ? "组件“%s”是临时组件，无法在命令中指定"
                        : "Component '%s' is transient and cannot be specified in commands");
        translations.put("argument.item.component.duplicate", zh ? "重复的组件“%s”" : "Duplicate component '%s'");
        translations.put("argument.item.component.malformed",
                zh ? "组件“%s”的值无效：%s" : "Invalid value for component '%s': %s");
        translations.put("argument.entity.notfound.entity", zh ? "未找到实体" : "No entity was found");
        translations.put("argument.entity.notfound.player", zh ? "未找到玩家" : "No player was found");
        translations.put("argument.entity.toomany",
                zh ? "只允许选择一个实体，但当前选择器允许多个实体"
                        : "Only one entity is allowed, but the provided selector allows more than one");
        translations.put("argument.player.toomany",
                zh ? "只允许选择一名玩家，但当前选择器允许多名玩家"
                        : "Only one player is allowed, but the provided selector allows more than one");
        translations.put("argument.player.entities",
                zh ? "该命令只能作用于玩家，但当前选择器包含非玩家实体"
                        : "Only players may be affected by this command, but the provided selector includes entities");
        translations.put("argument.entity.invalid", zh ? "无效的名称或 UUID" : "Invalid name or UUID");
        translations.put("argument.entity.selector.unknown",
                zh ? "未知选择器类型“%s”" : "Unknown selector type '%s'");
        translations.put("argument.entity.selector.not_allowed", zh ? "不允许使用选择器" : "Selector not allowed");
        translations.put("argument.entity.selector.missing", zh ? "缺少选择器类型" : "Missing selector type");
        translations.put("argument.entity.options.unterminated",
                zh ? "缺少选择器选项的结束符" : "Expected end of options");
        translations.put("argument.entity.options.unknown", zh ? "未知选择器选项“%s”" : "Unknown option '%s'");
        translations.put("argument.entity.options.limit.toosmall",
                zh ? "数量限制必须至少为 1" : "Limit must be at least 1");
        translations.put("argument.entity.selector.nearestPlayer", zh ? "最近的玩家" : "Nearest player");
        translations.put("argument.entity.selector.allPlayers", zh ? "所有玩家" : "All players");
        translations.put("argument.entity.selector.randomPlayer", zh ? "随机玩家" : "Random player");
        translations.put("argument.entity.selector.self", zh ? "当前实体" : "Current entity");
        translations.put("argument.entity.selector.allEntities", zh ? "所有实体" : "All entities");
        translations.put("argument.nbt.expected.key", zh ? "需要键名" : "Expected key");
        translations.put("argument.nbt.expected.value", zh ? "需要值" : "Expected value");
        translations.put("argument.nbt.unterminated.string",
                zh ? "未闭合的引号字符串" : "Unterminated quoted string");
        translations.put("argument.nbt.trailing", zh ? "意外的多余数据" : "Unexpected trailing data");
        translations.put("argument.nbt.array.invalid", zh ? "%s 数组中存在无效值" : "Invalid value for %s array");
        translations.put("argument.nbt.list.mixed", zh ? "列表元素无效：%s" : "Invalid list element: %s");
    }
}
