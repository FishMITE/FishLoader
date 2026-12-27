package net.minecraft.commands;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.ICommandSender;
import net.minecraft.Scoreboard;
import net.minecraft.ServerPlayer;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.WorldServer;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionSet;

public class ServerPlayerSuggestionContext implements SuggestionContext {
    @Nullable private final CommandSourceStack sourceStack;
    @Nullable private final MinecraftServer server;
    @Nullable private final WorldServer level;
    @Nullable private final Entity entity;
    private final Vec3 position;
    private final PermissionSet permissions;
    private final HolderLookup.Provider registries;

    public ServerPlayerSuggestionContext(CommandSourceStack source, HolderLookup.Provider registries) {
        this.sourceStack = source;
        this.server = source.getServer();
        this.level = source.getLevel();
        this.entity = source.getEntity();
        this.position = source.getPosition();
        this.permissions = source.permissions();
        this.registries = registries;
    }

    @Override
    @Nullable
    public CommandSourceStack commandSourceStack() {
        return this.sourceStack;
    }

    public ServerPlayerSuggestionContext(ServerPlayer player, HolderLookup.Provider registries) {
        this(CommandSourceStack.from(player.mcServer, player, false), registries);
    }

    public ServerPlayerSuggestionContext(MinecraftServer server, ICommandSender sender, boolean permissionOverride, HolderLookup.Provider registries) {
        this(CommandSourceStack.from(server, sender, permissionOverride), registries);
    }

    @Override
    public PermissionSet permissions() {
        return this.permissions;
    }

    @Override
    public HolderLookup.Provider registries() {
        return this.registries;
    }

    @Override
    public Collection<String> onlinePlayerNames() {
        if (this.server == null) return Collections.emptyList();
        String[] names = this.server.getAllUsernames();
        return names != null ? Arrays.asList(names) : Collections.emptyList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Collection<String> allTeams() {
        if (this.level == null) return Collections.emptyList();
        Scoreboard scoreboard = this.level.getScoreboard();
        return scoreboard != null ? (Collection<String>) scoreboard.func_96531_f() : Collections.emptyList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Collection<String> objectiveNames() {
        if (this.level == null) return Collections.emptyList();
        Scoreboard scoreboard = this.level.getScoreboard();
        return scoreboard != null ? (Collection<String>) scoreboard.getObjectiveNames() : Collections.emptyList();
    }

    @Override
    public Collection<Identifier> dimensionIds() {
        if (this.server == null || this.server.worldServers == null) {
            return SuggestionContext.super.dimensionIds();
        }
        LinkedHashSet<Identifier> ids = new LinkedHashSet<>();
        for (WorldServer ws : this.server.worldServers) {
            if (ws != null && ws.provider != null) {
                ids.add(DimensionArgument.fromNumericDimensionId(ws.provider.dimensionId));
            }
        }
        return ids.isEmpty() ? SuggestionContext.super.dimensionIds() : new ArrayList<>(ids);
    }

    @Override
    @Nullable
    public MinecraftServer server() {
        return this.server;
    }

    @Override
    @Nullable
    public World level() {
        return this.level;
    }

    @Override
    @Nullable
    public Entity entity() {
        return this.entity;
    }

    @Override
    public Vec3 position() {
        return this.position;
    }
}
