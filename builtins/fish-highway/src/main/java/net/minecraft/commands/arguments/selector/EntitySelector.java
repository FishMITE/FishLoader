package net.minecraft.commands.arguments.selector;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.ServerPlayer;
import net.minecraft.Vec3;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.RangeArgument;
import net.minecraft.server.MinecraftServer;

public final class EntitySelector {
    public static final SimpleCommandExceptionType NO_ENTITIES_FOUND =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.notfound.entity", "No entity was found"));
    public static final SimpleCommandExceptionType NO_PLAYERS_FOUND =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.notfound.player", "No player was found"));
    public static final SimpleCommandExceptionType ERROR_NOT_SINGLE_ENTITY =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "argument.entity.toomany",
                    "Only one entity is allowed, but the provided selector allows more than one"
            ));
    public static final SimpleCommandExceptionType ERROR_NOT_SINGLE_PLAYER =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "argument.player.toomany",
                    "Only one player is allowed, but the provided selector allows more than one"
            ));
    public static final SimpleCommandExceptionType ERROR_ONLY_PLAYERS_ALLOWED =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "argument.player.entities",
                    "Only players may be affected by this command, but the provided selector includes entities"
            ));

    public enum SortOrder {
        ARBITRARY, NEAREST, FURTHEST, RANDOM
    }

    private final int maxResults;
    private final boolean includesEntities;
    private final boolean worldLimited;
    private final boolean currentEntity;
    @Nullable private final String playerName;
    @Nullable private final String entityType;
    private final boolean invertEntityType;
    @Nullable private final String nameFilter;
    private final boolean invertNameFilter;
    private final RangeArgument.DoubleRange distance;
    @Nullable private final Double x;
    @Nullable private final Double y;
    @Nullable private final Double z;
    private final SortOrder sortOrder;

    public EntitySelector(
            int maxResults,
            boolean includesEntities,
            boolean worldLimited,
            boolean currentEntity,
            @Nullable String playerName,
            @Nullable String entityType,
            boolean invertEntityType,
            @Nullable String nameFilter,
            boolean invertNameFilter,
            RangeArgument.DoubleRange distance,
            @Nullable Double x,
            @Nullable Double y,
            @Nullable Double z,
            SortOrder sortOrder
    ) {
        this.maxResults = maxResults;
        this.includesEntities = includesEntities;
        this.worldLimited = worldLimited;
        this.currentEntity = currentEntity;
        this.playerName = playerName;
        this.entityType = entityType;
        this.invertEntityType = invertEntityType;
        this.nameFilter = nameFilter;
        this.invertNameFilter = invertNameFilter;
        this.distance = distance;
        this.x = x;
        this.y = y;
        this.z = z;
        this.sortOrder = sortOrder;
    }

    public int getMaxResults() {
        return this.maxResults;
    }

    public boolean includesEntities() {
        return this.includesEntities;
    }

    public boolean isSelfSelector() {
        return this.currentEntity;
    }

    public boolean isWorldLimited() {
        return this.worldLimited;
    }

    @Nullable
    public String getPlayerName() {
        return this.playerName;
    }

    public Entity findSingleEntity(CommandSourceStack source) throws CommandSyntaxException {
        List<? extends Entity> list = this.findEntities(source);
        if (list.isEmpty()) {
            throw NO_ENTITIES_FOUND.create();
        }
        if (list.size() > 1) {
            throw ERROR_NOT_SINGLE_ENTITY.create();
        }
        return list.getFirst();
    }

    public List<? extends Entity> findEntities(CommandSourceStack source) throws CommandSyntaxException {
        if (!this.includesEntities) {
            return this.findPlayers(source);
        }
        if (this.playerName != null) {
            ServerPlayer player = findPlayerByName(source.getServer(), this.playerName);
            return player == null ? List.of() : List.of(player);
        }
        Vec3 origin = origin(source);
        Predicate<Entity> predicate = buildPredicate(origin);
        if (this.currentEntity) {
            Entity self = source.getEntity();
            return self != null && predicate.test(self) ? List.of(self) : List.of();
        }
        List<Entity> candidates = new ArrayList<>();
        if (this.worldLimited) {
            WorldServer level = source.getLevel();
            if (level != null) {
                collectEntities(level, predicate, candidates);
            }
        } else if (source.getServer() != null && source.getServer().worldServers != null) {
            for (WorldServer level : source.getServer().worldServers) {
                if (level != null) {
                    collectEntities(level, predicate, candidates);
                }
            }
        } else if (source.getLevel() != null) {
            collectEntities(source.getLevel(), predicate, candidates);
        }
        return sortAndLimit(origin, candidates);
    }

    public ServerPlayer findSinglePlayer(CommandSourceStack source) throws CommandSyntaxException {
        List<ServerPlayer> list = this.findPlayers(source);
        if (list.size() != 1) {
            throw NO_PLAYERS_FOUND.create();
        }
        return list.getFirst();
    }

    public List<ServerPlayer> findPlayers(CommandSourceStack source) throws CommandSyntaxException {
        if (this.playerName != null) {
            ServerPlayer player = findPlayerByName(source.getServer(), this.playerName);
            return player == null ? List.of() : List.of(player);
        }
        Vec3 origin = origin(source);
        Predicate<Entity> predicate = buildPredicate(origin);
        if (this.currentEntity) {
            ServerPlayer self = source.getPlayer();
            return self != null && predicate.test(self) ? List.of(self) : List.of();
        }
        List<ServerPlayer> players = new ArrayList<>();
        if (this.worldLimited) {
            WorldServer level = source.getLevel();
            if (level != null) {
                for (Object obj : level.playerEntities) {
                    if (obj instanceof ServerPlayer sp && predicate.test(sp)) {
                        players.add(sp);
                    }
                }
            }
        } else if (source.getServer() != null && source.getServer().getConfigurationManager() != null) {
            for (Object obj : source.getServer().getConfigurationManager().playerEntityList) {
                if (obj instanceof ServerPlayer sp && predicate.test(sp)) {
                    players.add(sp);
                }
            }
        }
        return sortAndLimit(origin, players);
    }

    @Nullable
    private static ServerPlayer findPlayerByName(@Nullable MinecraftServer server, String name) {
        if (server == null || server.getConfigurationManager() == null) {
            return null;
        }
        return server.getConfigurationManager().getPlayerForUsername(name);
    }

    private Vec3 origin(CommandSourceStack source) {
        Vec3 base = source.getPosition();
        return Vec3.createVectorHelper(
                this.x != null ? this.x : base.xCoord,
                this.y != null ? this.y : base.yCoord,
                this.z != null ? this.z : base.zCoord
        );
    }

    private Predicate<Entity> buildPredicate(Vec3 origin) {
        return entity -> {
            if (this.distance.min() != null || this.distance.max() != null) {
                double dx = entity.posX - origin.xCoord;
                double dy = entity.posY - origin.yCoord;
                double dz = entity.posZ - origin.zCoord;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (!this.distance.matches(dist)) {
                    return false;
                }
            }
            if (this.nameFilter != null) {
                boolean matches = this.nameFilter.equals(entity.getEntityName());
                if (this.invertNameFilter ? matches : !matches) {
                    return false;
                }
            }
            if (this.entityType != null) {
                String actual = entity instanceof ServerPlayer ? "player" : EntityList.getEntityString(entity);
                boolean matches = actual != null && matchesType(this.entityType, actual);
                if (this.invertEntityType ? matches : !matches) {
                    return false;
                }
            }
            return true;
        };
    }

    private static boolean matchesType(String filter, String actual) {
        String normalizedFilter = stripDefaultNamespace(filter).toLowerCase(java.util.Locale.ROOT);
        String normalizedActual = stripDefaultNamespace(actual).toLowerCase(java.util.Locale.ROOT);
        return normalizedFilter.equals(normalizedActual);
    }

    private static String stripDefaultNamespace(String raw) {
        return raw.startsWith("minecraft:") ? raw.substring("minecraft:".length()) : raw;
    }

    private static void collectEntities(WorldServer level, Predicate<Entity> predicate, List<Entity> out) {
        for (Object obj : level.loadedEntityList) {
            if (obj instanceof Entity entity && predicate.test(entity)) {
                out.add(entity);
            }
        }
    }

    private <T extends Entity> List<T> sortAndLimit(Vec3 origin, List<T> list) {
        if (list.size() > 1) {
            switch (this.sortOrder) {
                case NEAREST -> list.sort(Comparator.comparingDouble(e -> distanceSq(e, origin)));
                case FURTHEST -> list.sort(Comparator.comparingDouble((T e) -> distanceSq(e, origin)).reversed());
                case RANDOM -> Collections.shuffle(list);
                case ARBITRARY -> {}
            }
        }
        return list.size() > this.maxResults ? List.copyOf(list.subList(0, this.maxResults)) : List.copyOf(list);
    }

    private static double distanceSq(Entity e, Vec3 origin) {
        double dx = e.posX - origin.xCoord;
        double dy = e.posY - origin.yCoord;
        double dz = e.posZ - origin.zCoord;
        return dx * dx + dy * dy + dz * dz;
    }
}
