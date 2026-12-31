package example;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.core.component.DataComponents;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.*;

final class CombatHostTest {
    private static final class Target extends EntityLiving {
        Target(World level) { super(level); }
        @Override public float getNaturalDefense(DamageSource source) { return 1; }
        @Override public float getProtectionFromArmor(DamageSource source, boolean enchanted) { return enchanted ? 5 : 3; }
        @Override public float getTotalProtectionOfPotionEffects(DamageSource source) { return 2; }
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    static void verify(WorldServer level, ServerPlayer player) {
        tracking(level, player);
        knockback(level, player);
        damage(level);
        cooldown(level);
        nested(level);
        shield(level);
        equipment(level, player);
    }

    private static void tracking(WorldServer level, ServerPlayer player) {
        var item = new EntityItem(level, 8, 180, 8, new ItemStack(Block.stone,1,0));
        var entry = new EntityTrackerEntry(item, 32, 3, true);
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(PlayerEvent.StartTracking.class, event -> {
            if (event.getTarget() != item) return;
            check(event.getEntity() == player && entry.trackingPlayers.contains(player), "start before pairing");
            trace.add("+");
        });
        EVENT_BUS.addListener(PlayerEvent.StopTracking.class, event -> {
            if (event.getTarget() != item) return;
            check(event.getEntity() == player && !entry.trackingPlayers.contains(player), "stop before removal");
            trace.add("-");
        });
        entry.tryStartWachingThis(player);
        check(trace.isEmpty(), "unwatched chunk");
        item.forceSpawn = true;
        entry.tryStartWachingThis(player);
        entry.tryStartWachingThis(player);
        player.setPosition(128,180,128);
        entry.tryStartWachingThis(player);
        player.setPosition(8.5,180,8.5);
        entry.tryStartWachingThis(player);
        entry.removeFromWatchingList(player);
        entry.removeFromWatchingList(player);
        entry.tryStartWachingThis(player);
        entry.removePlayerFromTracker(player);
        entry.tryStartWachingThis(player);
        entry.informAllAssociatedPlayersOfItemDestruction();
        entry.informAllAssociatedPlayersOfItemDestruction();
        check(trace.equals(List.of("+","-","+","-","+","-","+","-")), "tracking " + trace);
    }

    private static void knockback(WorldServer level, ServerPlayer attacker) {
        var target = new Target(level);
        target.setPosition(7.5,180,8.5);
        var events = new ArrayList<LivingKnockBackEvent>();
        EVENT_BUS.addListener(LivingKnockBackEvent.class, event -> {
            if (event.getEntity() != target) return;
            events.add(event);
            if (events.size() == 1) event.setCanceled(true);
            else {
                event.setStrength(0.5F);
                event.setRatioX(0);
                event.setRatioZ(events.size() == 2 ? 1 : 0);
            }
        });
        target.attackedAtYaw = 45;
        check(!target.knockBack(attacker,1) && target.attackedAtYaw == 45 && target.motionY == 0, "knockback veto");
        check(target.knockBack(attacker,1) && target.motionX == 0 && Math.abs(target.motionZ + 0.16) < 0.0001,
                "knockback direction " + target.motionZ);
        double z = target.motionZ;
        target.knockBack(attacker, 2, 1, 0);
        check(events.size() == 3 && events.get(1).getOriginalRatioX() == 1
                && events.get(1).getOriginalRatioZ() == 0 && target.motionZ == z, "zero vector or duplicate event");
    }

    private static void damage(WorldServer level) {
        var target = new Target(level);
        target.setAbsorptionAmount(4);
        var hits = new ArrayList<DamageContainer>();
        var posts = new ArrayList<LivingDamageEvent.Post>();
        EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() != target) return;
            hits.add(event.getContainer());
            event.setInvulnerabilityTicks(0);
            if (hits.size() == 1) {
                event.addReductionModifier(ARMOR, (hit, amount) -> amount + 1);
                event.addReductionModifier(ARMOR, (hit, amount) -> amount / 2);
                event.addReductionModifier(ENCHANTMENTS, (hit, amount) -> amount / 2);
                event.addReductionModifier(ABSORPTION, (hit, amount) -> amount / 2);
            }
        });
        EVENT_BUS.addListener(LivingDamageEvent.Pre.class, event -> {
            if (event.getEntity() != target) return;
            if (event.getOriginalDamage() == 16) {
                check(event.getContainer() == hits.getFirst() && event.getNewDamage() == 10
                        && target.getAbsorptionAmount() == 4, "pre before absorption " + event.getNewDamage());
                event.setNewDamage(6);
            }
        });
        EVENT_BUS.addListener(LivingDamageEvent.Post.class, event -> {
            if (event.getEntity() == target) posts.add(event);
        });
        float initial = target.getHealth();
        target.attackEntityFrom(new Damage(DamageSource.generic, 16));
        check(posts.size() == 1 && target.getHealth() == initial - 4 && target.getAbsorptionAmount() == 2
                && target.hurtResistantTime == 0, "health and absorption " + target.getHealth());
        var post = posts.getFirst();
        check(post.getOriginalDamage() == 16 && post.getInflictedDamage() == 6 && post.getHealthDamage() == 4
                && post.getReduction(ARMOR) == 2 && post.getReduction(ENCHANTMENTS) == 1
                && post.getReduction(MOB_EFFECTS) == 2 && post.getReduction(INNATE_RESISTANCE) == 1
                && post.getReduction(ABSORPTION) == 2, "reduction breakdown");
        hits.getFirst().setNewDamage(100);
        target.attackEntityFrom(new Damage(DamageSource.generic, 10));
        check(post.getHealthDamage() == 4 && posts.size() == 2 && posts.getLast().getHealthDamage() == 0
                && target.getHealth() == initial - 4 && target.getAbsorptionAmount() == 0, "full absorption");
    }

    private static void nested(WorldServer level) {
        var target = new Target(level);
        var order = new ArrayList<String>();
        EVENT_BUS.addListener(EntityInvulnerabilityCheckEvent.class, event -> {
            if (event.getEntity() != target) return;
            order.add("check");
            if (event.getSource() == DamageSource.generic) event.setInvulnerable(true);
        });
        EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() != target) return;
            order.add("in " + event.getAmount());
            event.setInvulnerabilityTicks(0);
            if (event.getAmount() == 5) event.setCanceled(true);
            if (event.getAmount() == 2) target.attackEntityFrom(new Damage(DamageSource.absolute, 3));
        });
        EVENT_BUS.addListener(LivingDamageEvent.Post.class, event -> {
            if (event.getEntity() == target) order.add("out " + event.getHealthDamage());
        });
        float health = target.getHealth();
        target.attackEntityFrom(new Damage(DamageSource.generic, 7));
        target.attackEntityFrom(new Damage(DamageSource.absolute, 5));
        target.attackEntityFrom(new Damage(DamageSource.absolute, 2));
        check(health - target.getHealth() == 5 && order.equals(List.of("check","check","in 5.0",
                "check","in 2.0","check","in 3.0","out 3.0","out 2.0")), "nested hits " + order);
    }

    private static void shield(WorldServer level) {
        var player = new EntityPlayer(level, "BlockProbe") {
            @Override public INetworkManager getNetManager() { return null; }
            @Override public boolean isBlocking() { return true; }
            @Override public void sendChatToPlayer(ChatMessageComponent message) {}
            @Override public boolean canCommandSenderUseCommand(int level, String command) { return false; }
            @Override public ChunkCoordinates getPlayerCoordinates() { return new ChunkCoordinates(0,0,0); }
        };
        player.setHeldItemStack(new ItemStack(Item.swordIron,1,0));
        var trace = new ArrayList<LivingDamageEvent.Post>();
        EVENT_BUS.addListener(LivingShieldBlockEvent.class, event -> {
            if (event.getEntity() != player) return;
            check(event.getOriginalBlock() && event.getOriginalBlockedDamage() == 3, "native block");
            event.setBlockedDamage(6);
            event.setShieldDamage(trace.isEmpty() ? 0 : 2);
        });
        EVENT_BUS.addListener(LivingDamageEvent.Post.class, event -> {
            if (event.getEntity() == player) trace.add(event);
        });
        float health = player.getHealth();
        player.attackEntityFrom(new Damage(DamageSource.cactus, 6));
        check(trace.size() == 1 && trace.getFirst().getBlockedDamage() == 6 && trace.getFirst().getShieldDamage() == 0
                && player.getHeldItemStack().getItemDamage() == 0 && player.getHealth() == health, "shield block " + trace);
        player.hurtResistantTime = 0;
        player.attackEntityFrom(new Damage(DamageSource.cactus, 6));
        check(trace.size() == 2 && trace.getLast().getShieldDamage() == 2 && player.getHeldItemStack().getItemDamage() == 2,
                "shield wear " + player.getHeldItemStack().getItemDamage());
    }

    private static void cooldown(WorldServer level) {
        var target = new Target(level);
        var posts = new ArrayList<LivingDamageEvent.Post>();
        EVENT_BUS.addListener(LivingIncomingDamageEvent.class, event -> {
            if (event.getEntity() != target) return;
            event.setInvulnerabilityTicks(25);
            event.addReductionModifier(INVULNERABILITY, (hit, reduction) -> reduction / 2);
        });
        EVENT_BUS.addListener(LivingDamageEvent.Post.class, event -> {
            if (event.getEntity() == target) posts.add(event);
        });
        target.attackEntityFrom(new Damage(DamageSource.absolute, 4));
        check(target.hurtResistantTime == 25, "custom cooldown");
        target.hurtResistantTime = 23;
        target.attackEntityFrom(new Damage(DamageSource.absolute, 3));
        target.attackEntityFrom(new Damage(DamageSource.absolute, 6));
        check(posts.size() == 2 && posts.getLast().getReduction(INVULNERABILITY) == 2
                && posts.getLast().getHealthDamage() == 4 && !posts.getLast().shouldCauseSideEffects()
                && posts.getLast().getPostAttackInvulnerabilityTicks() == 23, "stronger follow-up " + posts);
    }

    private static void equipment(WorldServer level, ServerPlayer player) {
        var previous = player.getHeldItemStack();
        var shield = new ItemStack(Item.swordIron,1,0);
        shield.set(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(0, 1, List.of(new BlocksAttacks.DamageReduction(180, java.util.Optional.empty(), 0, 1)),
                new BlocksAttacks.ItemDamageFunction(1, 2, 0), java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty()));
        float health = player.getHealth();
        player.setHeldItemStack(shield);
        check(player.setHeldItemInUse() && player.isBlocking(), "component block start");
        player.hurtResistantTime = 0;
        player.attackEntityFrom(new Damage(DamageSource.cactus, 6));
        check(player.getHealth() == health && shield.getItemDamage() == 2, "component full block and wear");
        player.clearItemInUse();
        player.setHeldItemStack(previous);
        player.hurtResistantTime = 0;

        var target = new Target(level);
        var helmet = new ItemStack(Item.swordIron,1,0);
        helmet.set(DataComponents.EQUIPPABLE, new Equippable(EquipmentSlot.HEAD));
        target.setCurrentItemOrArmor(4, helmet);
        var charm = new ItemStack(Item.stick, 2, 0);
        charm.set(DataComponents.DEATH_PROTECTION, new DeathProtection(List.of()));
        target.setHeldItemStack(charm);
        var uses = new ArrayList<LivingUseTotemEvent>();
        EVENT_BUS.addListener(LivingUseTotemEvent.class, event -> {
            if (event.getEntity() == target) uses.add(event);
        });
        target.attackEntityFrom(new Damage(DamageSource.cactus, 100));
        check(helmet.getItemDamage() > 0, "mob component equipment wear");
        check(uses.size() == 1 && uses.getFirst().getTotem() == charm && charm.stackSize == 1
                && target.getHealth() == 1 && !target.isDead, "lethal damage protection");
    }
}
