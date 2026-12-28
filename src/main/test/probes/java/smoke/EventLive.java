package smoke;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.*;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Runs against a real server, including the save reopen and two-player probes. */
public final class EventLive {
    private static int ticks, ends, levels, levelEnds, changes, clones, respawns;
    private static final Set<String> online = new HashSet<>();
    private static boolean deny;
    private static int denied;
    private static int hits, deaths, drops;
    private static float lost;

    public static void install() {
        InteractionLive.install();
        List<String> lifecycle = new ArrayList<>();
        java.util.function.Consumer<ServerLifecycleEvent> trace = event -> {
            lifecycle.add(event.getClass().getSimpleName());
            if (event instanceof ServerStoppedEvent) {
                if (!lifecycle.equals(List.of("ServerAboutToStartEvent", "ServerStartingEvent", "ServerStartedEvent",
                        "ServerStoppingEvent", "ServerStoppedEvent")) || ticks == 0 || ticks != ends
                        || levels == 0 || levels != levelEnds)
                    throw new AssertionError(lifecycle + " ticks " + ticks + "/" + ends + " levels " + levels + "/" + levelEnds);
                if (System.getProperty("probe.liveDir") == null) InteractionLive.verifyShutdown();
                System.out.println("Event lifecycle verified");
            }
        };
        EVENT_BUS.addListener(ServerAboutToStartEvent.class, trace::accept);
        EVENT_BUS.addListener(ServerStartingEvent.class, trace::accept);
        EVENT_BUS.addListener(ServerStartedEvent.class, trace::accept);
        EVENT_BUS.addListener(ServerStoppingEvent.class, trace::accept);
        EVENT_BUS.addListener(ServerStoppedEvent.class, trace::accept);
        EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> ticks++);
        EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> ends++);
        EVENT_BUS.addListener(LevelTickEvent.Pre.class, e -> levels++);
        EVENT_BUS.addListener(LevelTickEvent.Post.class, e -> levelEnds++);
        EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            var player = e.getEntity();
            player.getEntityAttribute(DimensionLive.GUARD.get()).setAttribute(7);
            player.setData(DimensionLive.PRIVATE, 17);
            player.setData(DimensionLive.MARKER, 29);
            player.worldObj.getSessionData().setData(DimensionLive.MARKER, 91);
            player.worldObj.setData(DimensionLive.MARKER, 53);
            player.worldObj.getChunkFromChunkCoords(0, 0).setData(DimensionLive.MARKER, 62);
            if (!online.add(e.getEntity().getCommandSenderName())) throw new AssertionError("Duplicate login");
        });
        EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (!online.remove(e.getEntity().getCommandSenderName())) throw new AssertionError("Unexpected logout");
        });
        EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> changes++);
        EVENT_BUS.addListener(PlayerEvent.Clone.class, e -> clones++);
        EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> respawns++);
        EVENT_BUS.addListener(EntityTravelToDimensionEvent.class, e -> {
            if (deny) { denied++; e.setCanceled(true); }
        });
    }

    static void cancelTravel(Runnable move) {
        if (!online.contains("LampProbe")) throw new AssertionError("Missing login");
        denied = 0;
        deny = true;
        try { move.run(); } finally { deny = false; }
        if (denied != 2 || changes != 0) throw new AssertionError("Expected two canceled moves, got " + denied);
    }

    static void check(int count, int replacements) {
        if (changes != count || clones != replacements || respawns != replacements)
            throw new AssertionError("Transfers " + changes + " clones " + clones + " respawns " + respawns);
    }

    public static void combat(World world) {
        DimensionLive.fluids(world);
        EntityPig test = new EntityPig(world);
        test.setPosition(8.5, 161, 8.5);
        DamageSource melee = DamageSource.causeMobDamage(test);
        melee.damageType = "custom";
        if (!net.minecraft.world.damagesource.DamageSources.identify(melee).orElseThrow()
                .equals(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK))
            throw new AssertionError("Lost damage type after message change");
        var guard = test.getEntityAttribute(DimensionLive.GUARD.get());
        if (guard == null || guard.getAttributeValue() != 1) throw new AssertionError("Default guard");
        test.setCurrentItemOrArmor(0, new ItemStack(DimensionLive.TOKEN.get()));
        test.onUpdate();
        if (guard.getAttributeValue() != 3) throw new AssertionError("Missing equipped modifier");
        test.setCurrentItemOrArmor(0, null);
        test.onUpdate();
        if (guard.getAttributeValue() != 1) throw new AssertionError("Stale equipped modifier");
        var acid = net.minecraft.world.damagesource.DamageSources.forWorld(world)
                .source(net.minecraft.world.damagesource.DamageTypes.ACID);
        EVENT_BUS.addListener(LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() != test) return;
            if (e.getSource() == acid) {
                test.attackEntityFrom(new Damage(DamageSource.generic, 1));
                e.setAmount(3);
            } else e.setCanceled(true);
        });
        EVENT_BUS.addListener(LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() == test && (e.getContainer().getOriginalDamage() != 4 || e.getOriginalDamage() != 3
                    || e.getSource() != acid)) throw new AssertionError("Nested damage");
        });
        var hit = test.attackEntityFrom(new Damage(acid, 4));
        if (hit == null || hit.getAmountOfHealthLost() != 3) throw new AssertionError("Outer damage lost");

        EntityPig pig = new EntityPig(world);
        pig.setPosition(8.5, 161, 8.5);
        EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (e.getEntity() == pig) e.setCanceled(true);
        });
        if (world.spawnEntityInWorld(pig) || world.loadedEntityList.contains(pig))
            throw new AssertionError("Canceled entity spawn");
        pig.setHealth(4);
        EVENT_BUS.addListener(LivingHealEvent.class, e -> {
            if (e.getEntity() == pig) e.setAmount(1);
        });
        EVENT_BUS.addListener(LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() == pig && hits++ == 0) e.setCanceled(true);
        });
        EVENT_BUS.addListener(LivingDamageEvent.Pre.class, e -> {
            if (e.getEntity() == pig) e.setNewDamage(hits == 2 ? 2 : 100);
        });
        EVENT_BUS.addListener(LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() == pig) {
                if (e.getOriginalDamage() != (hits - 1) * 3) throw new AssertionError("Original damage");
                lost = e.getHealthDamage();
            }
        });
        EVENT_BUS.addListener(LivingDeathEvent.class, e -> {
            if (e.getEntity() == pig && deaths++ == 0) e.setCanceled(true);
        });
        EVENT_BUS.addListener(LivingDropsEvent.class, e -> {
            if (e.getEntity() == pig) {
                if (e.getDrops().stream().map(EntityItem::getEntityItem)
                        .filter(s -> s.getItem() == Item.stick).mapToInt(s -> s.stackSize).sum() != 2)
                    throw new AssertionError("Native pig loot " + e.getDrops());
                if (org.moddedmite.fishloader.api.Loader.getInstance().hasMod("modifier_peer")
                        && e.getDrops().stream().noneMatch(item -> item.getEntityItem().getItem() == Item.diamond))
                    throw new AssertionError("Missing second mod pig loot");
                drops++;
                e.setCanceled(true);
            }
        });
        pig.heal(3);
        pig.attackEntityFrom(new Damage(DamageSource.generic, 3));
        if (pig.getHealth() != 5 || hits != 1 || lost != 0) throw new AssertionError("Heal or cancel " + pig.getHealth());
        pig.attackEntityFrom(new Damage(DamageSource.generic, 3));
        if (pig.getHealth() != 3 || lost != 2) throw new AssertionError("Final damage " + pig.getHealth() + "/" + lost);
        pig.hurtResistantTime = 0;
        pig.attackEntityFrom(new Damage(DamageSource.generic, 6));
        if (pig.getHealth() != 1 || deaths != 1 || drops != 0) throw new AssertionError("Death veto");
        pig.hurtResistantTime = 0;
        pig.attackEntityFrom(new Damage(DamageSource.generic, 9));
        if (pig.getHealth() != 0 || deaths != 2 || drops != 1) throw new AssertionError("Death drops");
        System.out.println("Event combat verified");
    }
}
