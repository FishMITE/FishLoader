package net.neoforged.neoforge.client.gui;

import java.util.List;

/** Anchors inside minecraft:hud, in the order in which the game starts them. */
public final class VanillaHudLayers {
    private VanillaHudLayers() {}

    public static final String VIGNETTE = "minecraft:vignette";
    public static final String PUMPKIN_BLUR = "minecraft:pumpkin_blur";
    public static final String VISION_DIM = "mite:vision_dim";
    public static final String RUNEGATE_EFFECT = "mite:runegate_effect";
    public static final String HOTBAR = "minecraft:hotbar";
    public static final String CROSSHAIR = "minecraft:crosshair";
    public static final String BOSS_OVERLAY = "minecraft:boss_overlay";
    public static final String ARMOR_LEVEL = "minecraft:armor_level";
    public static final String PLAYER_HEALTH = "minecraft:player_health";
    public static final String FOOD_LEVEL = "minecraft:food_level";
    public static final String VEHICLE_HEALTH = "minecraft:vehicle_health";
    public static final String AIR_LEVEL = "minecraft:air_level";
    public static final String JUMP_METER = "minecraft:jump_meter";
    public static final String EXPERIENCE_BAR = "minecraft:experience_bar";
    public static final String EXPERIENCE_LEVEL = "minecraft:experience_level";
    public static final String SCOREBOARD_SIDEBAR = "minecraft:scoreboard_sidebar";
    public static final String CHAT = "minecraft:chat";
    public static final String PLAYER_LIST = "minecraft:player_list";

    public static final List<String> ALL = List.of(VIGNETTE, PUMPKIN_BLUR, VISION_DIM, RUNEGATE_EFFECT,
            HOTBAR, CROSSHAIR, BOSS_OVERLAY, ARMOR_LEVEL, PLAYER_HEALTH, FOOD_LEVEL, VEHICLE_HEALTH,
            AIR_LEVEL, JUMP_METER, EXPERIENCE_BAR, EXPERIENCE_LEVEL, SCOREBOARD_SIDEBAR, CHAT, PLAYER_LIST);
}
