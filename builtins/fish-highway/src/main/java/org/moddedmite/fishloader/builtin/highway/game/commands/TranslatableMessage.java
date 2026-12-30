package org.moddedmite.fishloader.builtin.highway.game.commands;

import com.mojang.brigadier.Message;
import net.minecraft.ChatMessageComponent;
import net.minecraft.I18n;

/**
 * Brigadier {@link Message} backed by a translation key with a plain-text fallback
 * so headless tests and server logs do not require client {@code StatCollector}/{@code I18n}.
 */
public final class TranslatableMessage implements Message {
    private static final Object[] NO_ARGS = new Object[0];
    private final String key;
    private final Object[] args;
    private final String fallback;

    private TranslatableMessage(String key, String fallback, Object[] args) {
        this.key = key;
        this.fallback = fallback;
        this.args = args;
    }

    public static TranslatableMessage of(String key, String fallback) {
        return new TranslatableMessage(key, fallback, NO_ARGS);
    }

    public static TranslatableMessage of(String key, String fallback, Object... args) {
        return new TranslatableMessage(key, fallback, args == null || args.length == 0 ? NO_ARGS : args.clone());
    }

    public String key() {
        return this.key;
    }

    @Override
    public String getString() {
        return this.fallback;
    }

    public ChatMessageComponent toComponent() {
        return this.args.length == 0
                ? ChatMessageComponent.createFromTranslationKey(this.key)
                : ChatMessageComponent.createFromTranslationWithSubstitutions(this.key, this.args);
    }

    public String translateClient() {
        try {
            String translated = this.args.length == 0
                    ? I18n.getString(this.key)
                    : I18n.getStringParams(this.key, this.args);
            if (translated != null && !translated.equals(this.key) && !translated.startsWith("Format error:")) {
                return translated;
            }
        } catch (Throwable ignored) {
        }
        return this.fallback;
    }

    public static ChatMessageComponent toComponent(Message message) {
        return message instanceof TranslatableMessage translatable
                ? translatable.toComponent()
                : ChatMessageComponent.createFromText(message.getString());
    }

    public static String formatClient(Message message) {
        return message instanceof TranslatableMessage translatable
                ? translatable.translateClient()
                : message.getString();
    }
}
