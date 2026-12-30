package net.minecraft.client.multiplayer;

import org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.GuiPlayerInfo;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;
import net.minecraft.RaycastCollision;
import net.minecraft.Scoreboard;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionLogin;
import net.minecraft.server.permissions.PermissionSet;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ClientCommandState;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

public class ClientSuggestionContext implements SuggestionContext {
    private final NetClientHandler connection;
    private final Minecraft minecraft;
    private final HolderLookup.Provider registries;
    private final PermissionSet permissions;

    public ClientSuggestionContext(NetClientHandler connection, Minecraft minecraft) {
        this(connection, minecraft, resolveClientRegistries(), SuggestionBox.ALLOW_RESTRICTED_COMMANDS);
    }

    private static HolderLookup.Provider resolveClientRegistries() {
        try {
            HolderLookup.Provider registries = HighwayResourceReload.clientRegistries();
            if (registries != null) {
                return registries;
            }
        } catch (RuntimeException ignored) {
        }
        return CommandBuildContext.builtin().registries();
    }

    public ClientSuggestionContext(
            NetClientHandler connection,
            Minecraft minecraft,
            HolderLookup.Provider registries,
            PermissionSet permissions
    ) {
        this.connection = connection;
        this.minecraft = minecraft;
        this.registries = registries;
        this.permissions = permissions;
    }

    @Override
    public Collection<String> onlinePlayerNames() {
        List<?> infos = this.connection.playerInfoList;
        if (infos == null || infos.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>(infos.size());
        for (Object obj : infos) {
            if (obj instanceof GuiPlayerInfo info && info.name != null) {
                names.add(info.name);
            }
        }
        return names;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Collection<String> allTeams() {
        if (this.minecraft.theWorld == null) return Collections.emptyList();
        Scoreboard scoreboard = this.minecraft.theWorld.getScoreboard();
        return scoreboard != null ? (Collection<String>) scoreboard.func_96531_f() : Collections.emptyList();
    }

    @Override
    @SuppressWarnings("unchecked")
    public Collection<String> objectiveNames() {
        if (this.minecraft.theWorld == null) return Collections.emptyList();
        Scoreboard scoreboard = this.minecraft.theWorld.getScoreboard();
        return scoreboard != null ? (Collection<String>) scoreboard.getObjectiveNames() : Collections.emptyList();
    }

    @Override
    public Collection<Identifier> dimensionIds() {
        var ids = new ArrayList<>(SuggestionContext.super.dimensionIds());
        if (connection instanceof DimensionLogin.Access access) {
            var table = access.dimensions$table();
            if (table != null) ids.addAll(table.dimensionKeys());
        }
        return ids;
    }

    @Override
    public CompletableFuture<Suggestions> customSuggestion(CommandContext<?> context) {
        if (this.connection instanceof ClientCommandState.Holder holder) {
            return holder.fish$commandState().requestSuggestions(context.getInput(), packet -> {
                if (!(connection.getNetManager() instanceof BuiltinPayloadSender sender)
                        || !sender.highway$sendBuiltin(packet.channel, packet.data)) connection.addToSendQueue(packet);
            });
        }
        return Suggestions.empty();
    }

    @Override
    public Collection<TextCoordinates> relevantCoordinates() {
        RaycastCollision hit = this.minecraft.objectMouseOver;
        if (hit != null && hit.isBlock()) {
            return Collections.singleton(new TextCoordinates(
                    Integer.toString(hit.block_hit_x),
                    Integer.toString(hit.block_hit_y),
                    Integer.toString(hit.block_hit_z)
            ));
        }
        return SuggestionContext.super.relevantCoordinates();
    }

    @Override
    public Collection<TextCoordinates> absoluteCoordinates() {
        RaycastCollision hit = this.minecraft.objectMouseOver;
        if (hit != null && hit.isBlock() && hit.position_hit != null) {
            return Collections.singleton(new TextCoordinates(
                    formatDouble(hit.position_hit.xCoord),
                    formatDouble(hit.position_hit.yCoord),
                    formatDouble(hit.position_hit.zCoord)
            ));
        }
        return SuggestionContext.super.absoluteCoordinates();
    }

    private static String formatDouble(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    @Override
    public boolean allowsSelectors() {
        return true;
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
    @Nullable
    public MinecraftServer server() {
        return null;
    }

    @Override
    @Nullable
    public World level() {
        return this.minecraft.theWorld;
    }

    @Override
    @Nullable
    public Entity entity() {
        return this.minecraft.thePlayer;
    }

    @Override
    public Vec3 position() {
        Entity entity = this.entity();
        return entity != null ? Vec3.createVectorHelper(entity.posX, entity.posY, entity.posZ)
                : Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
    }
}
