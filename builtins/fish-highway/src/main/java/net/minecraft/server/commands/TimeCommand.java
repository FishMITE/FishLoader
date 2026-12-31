package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Optional;
import net.minecraft.ChatMessageComponent;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.ResourceKeyArgument;
import net.minecraft.commands.arguments.TimeArgument;
import net.minecraft.commands.suggestions.ClockTimeMarkerSuggestions;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.clock.ClockTimeMarker;
import net.minecraft.world.clock.WorldClock;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;

public final class TimeCommand {
    private static final Identifier OVERWORLD_CLOCK = Identifier.withDefaultNamespace("overworld");

    private TimeCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("time")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS));
        buildClockSubcommands(root, false);
        var ofClock = Commands.argument("clock", ResourceKeyArgument.key(Registries.WORLD_CLOCK));
        buildClockSubcommands(ofClock, true);
        root.then(Commands.literal("of").then(ofClock));
        dispatcher.register(root);
    }

    private static <T extends com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, T>> void buildClockSubcommands(
            T node, boolean hasClockArg) {
        node.then(Commands.literal("set")
                        .then(Commands.argument("time", TimeArgument.time())
                                .executes(ctx -> setTime(ctx.getSource(), resolveClock(ctx, hasClockArg),
                                        TimeArgument.getTime(ctx, "time"), hasClockArg)))
                        .then(Commands.argument("marker", IdentifierArgument.id())
                                .suggests(ClockTimeMarkerSuggestions.INSTANCE.toBrigadier())
                                .executes(ctx -> setMarker(ctx.getSource(), resolveClock(ctx, hasClockArg),
                                        IdentifierArgument.getId(ctx, "marker"), hasClockArg))))
                .then(Commands.literal("add")
                        .then(Commands.argument("time", TimeArgument.time())
                                .executes(ctx -> addTime(ctx.getSource(), resolveClock(ctx, hasClockArg),
                                        TimeArgument.getTime(ctx, "time"), hasClockArg))))
                .then(Commands.literal("query")
                        .then(Commands.literal("daytime")
                                .executes(ctx -> queryTime(ctx.getSource(), resolveClock(ctx, hasClockArg), QueryType.DAYTIME)))
                        .then(Commands.literal("gametime")
                                .executes(ctx -> queryTime(ctx.getSource(), resolveClock(ctx, hasClockArg), QueryType.GAMETIME)))
                        .then(Commands.literal("day")
                                .executes(ctx -> queryTime(ctx.getSource(), resolveClock(ctx, hasClockArg), QueryType.DAY)))
                        .then(Commands.argument("marker", IdentifierArgument.id())
                                .suggests(ClockTimeMarkerSuggestions.INSTANCE.toBrigadier())
                                .executes(ctx -> queryMarker(ctx.getSource(), resolveClock(ctx, hasClockArg),
                                        IdentifierArgument.getId(ctx, "marker")))))
                .then(Commands.literal("pause")
                        .executes(ctx -> setPaused(ctx.getSource(), resolveClock(ctx, hasClockArg), true)))
                .then(Commands.literal("resume")
                        .executes(ctx -> setPaused(ctx.getSource(), resolveClock(ctx, hasClockArg), false)))
                .then(Commands.literal("rate")
                        .then(Commands.argument("rate", FloatArgument.floatArg(0.0F, 1000.0F))
                                .executes(ctx -> setRate(ctx.getSource(), resolveClock(ctx, hasClockArg),
                                        FloatArgument.getFloat(ctx, "rate")))));
    }

    private enum QueryType {
        DAYTIME, GAMETIME, DAY
    }

    private static Identifier resolveClock(CommandContext<CommandSourceStack> ctx, boolean hasClockArg)
            throws CommandSyntaxException {
        if (hasClockArg) {
            return ResourceKeyArgument.<WorldClock>getRegistryKey(ctx, "clock", Registries.WORLD_CLOCK).identifier();
        }
        WorldServer level = ctx.getSource().getLevel();
        if (level instanceof TimelineReload.Access access) {
            return access.highway$timelines().defaultClock().orElse(OVERWORLD_CLOCK);
        }
        return OVERWORLD_CLOCK;
    }

    private static HolderLookup.Provider registries(CommandSourceStack source) {
        return HighwayResourceReload.currentRegistries();
    }

    private static boolean validateClock(CommandSourceStack source, Identifier clockId, boolean explicit) {
        if (!explicit) return true;
        var clocks = registries(source).lookupRegistry(Registries.WORLD_CLOCK);
        if (clocks.isEmpty() || clocks.get().get(clockId).isEmpty()) {
            source.sendFailure(ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.unknown_clock", clockId.toString()));
            return false;
        }
        return true;
    }

    private static Optional<ClockTimeMarker> findMarker(CommandSourceStack source, Identifier clockId, Identifier markerId) {
        var timelines = registries(source).lookupRegistry(Registries.TIMELINE);
        if (timelines.isEmpty()) return Optional.empty();
        ClockTimeMarker[] found = new ClockTimeMarker[1];
        for (var timeline : timelines.get()) {
            timeline.registerTimeMarkers((key, marker) -> {
                if (found[0] != null) return;
                if (!key.identifier().equals(markerId)) return;
                if (marker.clock().unwrapKey().map(k -> k.identifier().equals(clockId)).orElse(false)) {
                    found[0] = marker;
                }
            });
            if (found[0] != null) return Optional.of(found[0]);
        }
        return Optional.empty();
    }

    private static long currentTicks(WorldServer level, Identifier clockId) {
        if (level instanceof TimelineReload.Access access) {
            return access.highway$timelines().clock(clockId).totalTicks();
        }
        return level.getTotalWorldTime();
    }

    private static boolean isHostDefaultClock(WorldServer level, Identifier clockId) {
        if (!(level instanceof TimelineReload.Access access)) return true;
        var timelines = access.highway$timelines();
        return !timelines.hasCustomClock(clockId) && timelines.defaultClock().map(clockId::equals).orElse(false);
    }

    private static int setMarker(CommandSourceStack source, Identifier clockId, Identifier markerId, boolean explicit) {
        if (!validateClock(source, clockId, explicit)) return 0;
        var marker = findMarker(source, clockId, markerId);
        if (marker.isEmpty()) {
            source.sendFailure(ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.unknown_marker", markerId.toString(), clockId.toString()));
            return 0;
        }
        WorldServer level = source.getLevel();
        if (level == null) {
            source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
            return 0;
        }
        long target = marker.get().resolveTimeToMoveTo(currentTicks(level, clockId));
        return setTime(source, clockId, target, explicit);
    }

    private static int setTime(CommandSourceStack source, Identifier clockId, long time, boolean explicit) {
        if (!validateClock(source, clockId, explicit)) return 0;
        MinecraftServer server = source.getServer();
        WorldServer level = source.getLevel();
        if (explicit) {
            if (level == null) {
                source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
                return 0;
            }
            if (level instanceof TimelineReload.Access access && access.highway$timelines().hasCustomClock(clockId)) {
                access.highway$timelines().setClockTime(clockId, time);
            } else if (isHostDefaultClock(level, clockId)) {
                setWorldsTime(server, level, time, clockId);
            } else if (level instanceof TimelineReload.Access access) {
                access.highway$timelines().setClockTime(clockId, time);
            }
            source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.set.clock", clockId.toString(), time), true);
        } else {
            setWorldsTime(server, level, time, clockId);
            source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.set", time), true);
        }
        return (int) Math.floorMod(time, Integer.MAX_VALUE);
    }

    private static void setWorldsTime(MinecraftServer server, WorldServer fallback, long time, Identifier clockId) {
        if (server != null && server.worldServers != null) {
            for (WorldServer world : server.worldServers) {
                if (world == null) continue;
                if (world instanceof TimelineReload.Access access && access.highway$timelines().hasCustomClock(clockId)) {
                    access.highway$timelines().setClockTime(clockId, time);
                } else {
                    world.setTotalWorldTime(time, true);
                }
            }
        } else if (fallback != null) {
            if (fallback instanceof TimelineReload.Access access && access.highway$timelines().hasCustomClock(clockId)) {
                access.highway$timelines().setClockTime(clockId, time);
            } else {
                fallback.setTotalWorldTime(time, true);
            }
        }
    }

    private static int addTime(CommandSourceStack source, Identifier clockId, long delta, boolean explicit) {
        if (!validateClock(source, clockId, explicit)) return 0;
        long resulting = 0L;
        MinecraftServer server = source.getServer();
        WorldServer level = source.getLevel();
        if (explicit) {
            if (level == null) {
                source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
                return 0;
            }
            if (level instanceof TimelineReload.Access access && access.highway$timelines().hasCustomClock(clockId)) {
                resulting = access.highway$timelines().addClockTime(clockId, delta);
            } else if (isHostDefaultClock(level, clockId)) {
                resulting = addWorldsTime(server, level, delta, clockId);
            } else if (level instanceof TimelineReload.Access access) {
                resulting = access.highway$timelines().addClockTime(clockId, delta);
            }
            source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.added.clock", delta, clockId.toString()), true);
        } else {
            resulting = addWorldsTime(server, level, delta, clockId);
            source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.added", delta), true);
        }
        return (int) Math.floorMod(resulting, Integer.MAX_VALUE);
    }

    private static long addWorldsTime(MinecraftServer server, WorldServer fallback, long delta, Identifier clockId) {
        long resulting = 0L;
        if (server != null && server.worldServers != null) {
            for (WorldServer world : server.worldServers) {
                if (world == null) continue;
                if (world instanceof TimelineReload.Access access && access.highway$timelines().hasCustomClock(clockId)) {
                    resulting = access.highway$timelines().addClockTime(clockId, delta);
                } else {
                    long next = world.getTotalWorldTime() + delta;
                    world.setTotalWorldTime(next, true);
                    resulting = next;
                }
            }
        } else if (fallback != null) {
            if (fallback instanceof TimelineReload.Access access && access.highway$timelines().hasCustomClock(clockId)) {
                resulting = access.highway$timelines().addClockTime(clockId, delta);
            } else {
                resulting = fallback.getTotalWorldTime() + delta;
                fallback.setTotalWorldTime(resulting, true);
            }
        }
        return resulting;
    }

    private static int queryTime(CommandSourceStack source, Identifier clockId, QueryType type) {
        WorldServer level = source.getLevel();
        if (level == null) {
            source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
            return 0;
        }
        if (!validateClock(source, clockId, true)) return 0;
        boolean hostDefault = isHostDefaultClock(level, clockId);
        long ticks = currentTicks(level, clockId);
        int result = switch (type) {
            case DAYTIME -> hostDefault ? level.getTimeOfDay() : (int) Math.floorMod(ticks, 24000L);
            case GAMETIME -> (int) Math.floorMod(ticks, Integer.MAX_VALUE);
            case DAY -> hostDefault ? level.getDayOfWorld() : (int) Math.floorDiv(ticks, 24000L);
        };
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.query", result), false);
        return result;
    }

    private static int queryMarker(CommandSourceStack source, Identifier clockId, Identifier markerId) {
        WorldServer level = source.getLevel();
        if (level == null) {
            source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
            return 0;
        }
        if (!validateClock(source, clockId, true)) return 0;
        var marker = findMarker(source, clockId, markerId);
        if (marker.isEmpty()) {
            source.sendFailure(ChatMessageComponent.createFromTranslationWithSubstitutions(
                    "commands.time.unknown_marker", markerId.toString(), clockId.toString()));
            return 0;
        }
        int result = (int) marker.get().getRepetitionCount(currentTicks(level, clockId));
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.query", result), false);
        return result;
    }

    private static int setPaused(CommandSourceStack source, Identifier clockId, boolean paused) {
        WorldServer level = source.getLevel();
        if (level == null) {
            source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
            return 0;
        }
        if (!validateClock(source, clockId, true)) return 0;
        if (level instanceof TimelineReload.Access access) {
            access.highway$timelines().setClockPaused(clockId, paused);
        }
        String key = paused ? "commands.time.paused" : "commands.time.resumed";
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions(key, clockId.toString()), true);
        return 1;
    }

    private static int setRate(CommandSourceStack source, Identifier clockId, float rate) {
        WorldServer level = source.getLevel();
        if (level == null) {
            source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
            return 0;
        }
        if (!validateClock(source, clockId, true)) return 0;
        if (level instanceof TimelineReload.Access access) {
            access.highway$timelines().setClockRate(clockId, rate);
        }
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                "commands.time.rate", clockId.toString(), rate), true);
        return 1;
    }
}
