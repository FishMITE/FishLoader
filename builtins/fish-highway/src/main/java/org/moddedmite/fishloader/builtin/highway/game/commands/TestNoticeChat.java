package org.moddedmite.fishloader.builtin.highway.game.commands;

import net.minecraft.ChatClickData;
import net.minecraft.GuiNewChat;
import net.minecraft.GuiScreen;
import net.minecraft.I18n;
import net.minecraft.Minecraft;
import net.minecraft.ScaledResolution;
import net.minecraft.StringUtils;
import net.minecraft.WorldClient;
import net.xiaoyu233.fml.config.ConfigValue;
import org.moddedmite.fishloader.builtin.BuiltinSettings;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

public final class TestNoticeChat {
    private static final ConfigValue<Boolean> SHOW_NOTICE = BuiltinSettings.flag("fish-highway", "Client.showTestNotice");
    private static final URI ISSUES_URI = URI.create("https://github.com/FishMITE/FishLoader/issues");
    private static final String QQ_GROUP = "974848810";
    private static final int CHAT_LINE_ID = 0x464C544E;

    private static boolean pending;
    private static boolean active;

    private TestNoticeChat() {}

    public static void onWorldLoaded(WorldClient previous, WorldClient next) {
        if (previous == null && next != null) {
            pending = SHOW_NOTICE.get();
            active = false;
        } else if (next == null) {
            pending = false;
            active = false;
        }
    }

    public static void onClientTick(Minecraft client) {
        if (!pending || client.theWorld == null || client.thePlayer == null || client.ingameGUI == null) {
            return;
        }
        pending = false;
        if (!SHOW_NOTICE.get()) {
            return;
        }
        GuiNewChat chat = client.ingameGUI.getChatGUI();
        String message = I18n.getString("fish.test_notice.chat");
        chat.printChatMessageWithOptionalDeletion(message, CHAT_LINE_ID);
        active = true;
    }

    public static boolean handleClick(Minecraft client, ChatClickData click, int eventX, int eventY) {
        if (!active || client == null || client.ingameGUI == null) {
            return false;
        }
        GuiNewChat chat = client.ingameGUI.getChatGUI();
        if (handleToken(chat, click)) {
            return true;
        }
        // In MITE 1.6.4, the rendered chat sits ~17 scaled px higher than func_73766_a's -25px origin.
        int scale = new ScaledResolution(client.gameSettings, client.displayWidth, client.displayHeight).getScaleFactor();
        ChatClickData adjusted = chat.func_73766_a(eventX, eventY - 17 * scale);
        return handleToken(chat, adjusted);
    }

    private static boolean handleToken(GuiNewChat chat, ChatClickData click) {
        if (click == null) {
            return false;
        }
        String raw = click.getClickedUrl();
        if (raw == null || raw.isEmpty()) {
            return false;
        }
        String token = StringUtils.stripControlCodes(raw).trim();
        String issueToken = "[" + I18n.getString("fish.test_notice.issue") + "]";
        String dismissToken = "[" + I18n.getString("fish.test_notice.dont_show") + "]";

        if (token.equals(dismissToken)) {
            dismissForever(chat);
            return true;
        }
        if (token.equals(issueToken)) {
            openIssues(chat);
            return true;
        }
        if (token.equals(QQ_GROUP)) {
            GuiScreen.setClipboardString(QQ_GROUP);
            chat.printChatMessage(I18n.getString("fish.test_notice.copied"));
            return true;
        }
        return false;
    }

    private static void dismissForever(GuiNewChat chat) {
        try {
            BuiltinSettings.saveFlag("fish-highway", "Client.showTestNotice", false);
            active = false;
            chat.deleteChatLine(CHAT_LINE_ID);
            chat.printChatMessage(I18n.getString("fish.test_notice.dismissed"));
        } catch (IOException | RuntimeException ex) {
            String message = I18n.getString("fish.test_notice.save_failed");
            chat.printChatMessage(message);
            System.getLogger("fish-highway").log(System.Logger.Level.WARNING, message, ex);
        }
    }

    private static void openIssues(GuiNewChat chat) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(ISSUES_URI);
            } else {
                String tool = System.getProperty("os.name").startsWith("Mac") ? "/usr/bin/open" : "xdg-open";
                new ProcessBuilder(tool, ISSUES_URI.toASCIIString()).start();
            }
        } catch (IOException | RuntimeException ex) {
            String message = I18n.getString("fish.test_notice.open_failed");
            chat.printChatMessage(message);
            System.getLogger("fish-highway").log(System.Logger.Level.WARNING, message, ex);
        }
    }
}
