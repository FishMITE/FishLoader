package net.neoforged.neoforge.common.util;

import java.util.*;
import net.minecraft.WorldServer;
import com.mojang.authlib.GameProfile;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;

public final class FakePlayerFactory {
    private FakePlayerFactory() {}
    private static final GameProfile DEFAULT = new GameProfile(UUID.fromString("41c82c87-7afb-4024-ba57-13d2c99cae77"), "[Minecraft]");
    private static final Map<WorldServer,Map<UUID,FakePlayer>> players = new IdentityHashMap<>();
    public static FakePlayer getMinecraft(WorldServer level) { return get(level, DEFAULT); }
    public static FakePlayer get(WorldServer level, UUID id, String name) {
        return get(level, new GameProfile(id, name));
    }
    public static FakePlayer get(WorldServer level, GameProfile profile) {
        ForcedChunkManager.checkThread(level);
        if (profile.getName() == null || profile.getName().isBlank()) throw new IllegalArgumentException("Missing player name");
        var cache = players.computeIfAbsent(level, ignored -> new HashMap<>());
        var player = cache.computeIfAbsent(Objects.requireNonNull(profile.getId()), ignored -> new FakePlayer(level, profile));
        if (!profile.getName().equals(player.getGameProfile().getName())) throw new IllegalArgumentException("Conflicting fake player identity");
        return player;
    }
    public static void unloadLevel(WorldServer level) { players.remove(level); }
}
